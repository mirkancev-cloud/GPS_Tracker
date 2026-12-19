package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.ui.CrashAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Crash alert: what happens after [CrashDetector] thinks there was a crash. Off by default.
 *
 * A loud alarm and a full-screen countdown start. "I'm OK" stops everything. If the
 * countdown runs out, the phone's own messaging (or dialling) screen is opened, filled in for
 * the contact the user chose, and the user sends it. The app never sends a message, never
 * places a call and never contacts 911 by itself, and it has no permission to. It can miss
 * crashes and is not an emergency service.
 */
object CrashAlert {
    private const val TAG = "CrashAlert"
    private const val FILE = "crash_alert"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_NAME = "contact_name"
    private const val KEY_NUMBER = "contact_number"
    private const val KEY_CALL = "call_instead"
    private const val CHANNEL = "crash_alert"
    private const val NOTIFICATION_ID = 7_500

    const val COUNTDOWN_SECONDS = 30

    /** The chosen emergency contact, and whether to open the dial screen instead of a text message. */
    data class Settings(val enabled: Boolean, val contactName: String, val contactNumber: String, val callInstead: Boolean) {
        val number: String? get() = CrashMessage.cleanNumber(contactNumber)

        /** Detection only runs once it's switched on and there is someone to contact. */
        val isReady: Boolean get() = enabled && number != null
    }

    sealed interface State {
        data object Idle : State

        /** The alarm is sounding; [secondsLeft] until the message screen is offered. */
        data class Counting(val secondsLeft: Int, val latitude: Double?, val longitude: Double?, val isTest: Boolean) : State

        /** Nobody pressed "I'm OK" in time. */
        data class Expired(val latitude: Double?, val longitude: Double?, val isTest: Boolean) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var countdown: Job? = null
    private var alarm: Ringtone? = null

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun settings(context: Context): Settings = prefs(context).let {
        Settings(it.getBoolean(KEY_ENABLED, false), it.getString(KEY_NAME, "").orEmpty(), it.getString(KEY_NUMBER, "").orEmpty(), it.getBoolean(KEY_CALL, false))
    }

    fun save(context: Context, settings: Settings) = prefs(context).edit {
        putBoolean(KEY_ENABLED, settings.enabled)
        putString(KEY_NAME, settings.contactName)
        putString(KEY_NUMBER, settings.contactNumber)
        putBoolean(KEY_CALL, settings.callInstead)
    }

    /** Starts the alarm and countdown. [isTest] is the "Test the alert" button in Settings. */
    fun start(context: Context, latitude: Double?, longitude: Double?, isTest: Boolean = false) {
        if (_state.value != State.Idle) return
        val app = context.applicationContext
        _state.value = State.Counting(COUNTDOWN_SECONDS, latitude, longitude, isTest)
        startAlarm(app)
        showNotification(app, expired = false)
        // Android only lets a background app open a screen through the notification above;
        // when the app is already in front, this opens it straight away.
        runCatching { app.startActivity(Intent(app, CrashAlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        countdown?.cancel()
        countdown = scope.launch {
            for (left in COUNTDOWN_SECONDS - 1 downTo 0) {
                delay(1_000)
                _state.value = State.Counting(left, latitude, longitude, isTest)
            }
            stopAlarm()
            _state.value = State.Expired(latitude, longitude, isTest)
            showNotification(app, expired = true)
        }
    }

    /** "I'm OK", or the alert screen being closed after it ran out. */
    fun dismiss(context: Context) {
        countdown?.cancel()
        countdown = null
        stopAlarm()
        _state.value = State.Idle
        NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
    }

    /** The phone's own message screen, filled in for the contact. The user presses send. */
    fun messageIntent(context: Context, latitude: Double?, longitude: Double?): Intent? {
        val number = settings(context).number ?: return null
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).putExtra("sms_body", CrashMessage.text(latitude, longitude, ContextWords(context)))
    }

    /** The phone's own dial screen with [number] typed in. The user presses call. */
    fun dialIntent(number: String): Intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))

    /** What opens when the countdown runs out: the message screen, or the dial screen if the user chose calling. */
    fun contactIntent(context: Context, latitude: Double?, longitude: Double?): Intent? {
        val settings = settings(context)
        val number = settings.number ?: return null
        return if (settings.callInstead) dialIntent(number) else messageIntent(context, latitude, longitude)
    }

    private fun startAlarm(context: Context) {
        try {
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            alarm = RingtoneManager.getRingtone(context, uri)?.apply {
                // Played as an alarm, so it's loud even when the phone is on silent.
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isLooping = true
                play()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't play the alarm", e)
        }
    }

    private fun stopAlarm() {
        runCatching { alarm?.stop() }
        alarm = null
    }

    @SuppressLint("MissingPermission")
    private fun showNotification(context: Context, expired: Boolean) {
        if (!Permissions.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.drv_crash_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.drv_crash_channel_description)
                    enableVibration(true)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, CrashAlertActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val ok = PendingIntent.getBroadcast(
            context,
            NOTIFICATION_ID,
            Intent(context, CrashAlertDismissReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contact = settings(context).contactName.ifBlank { context.getString(R.string.drv_crash_your_contact) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(if (expired) context.getString(R.string.drv_crash_notif_tap_contact, contact) else context.getString(R.string.drv_crash_question))
            .setContentText(if (expired) context.getString(R.string.drv_crash_notif_expired_text) else context.getString(R.string.drv_crash_notif_tap_ok))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            // Shows the countdown over the lock screen where Android allows it; otherwise a heads-up.
            .setFullScreenIntent(open, true)
            .addAction(0, context.getString(R.string.drv_crash_im_ok), ok)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

/** The notification's "I'm OK" button. */
class CrashAlertDismissReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = CrashAlert.dismiss(context)
}
