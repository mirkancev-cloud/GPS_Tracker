package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.DriveState
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The optional "time to leave" reminder for your most regular route (see [LeaveReminder]).
 * Off by default. Same pattern as the other reminders: an inexact alarm, set again on boot
 * and each time the app starts; at most one notification a day, and none if you're already
 * driving.
 */
object LeaveReminderAlarm {
    const val CHANNEL = "time_to_leave"
    private const val NOTIFICATION_ID = 7_420
    private const val FILE = "leave_reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SENT_DAY = "sent_day"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ENABLED, on) }
        CoroutineScope(Dispatchers.IO).launch { runCatching { schedule(context.applicationContext) } }
    }

    /** Starts [schedule] from places that can't wait for it (app start, boot). */
    fun scheduleSoon(context: Context) {
        if (!isEnabled(context)) return
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch { runCatching { schedule(app) } }
    }

    /** Sets the alarm for the next usual leaving time, or clears it when off or there's no habit yet. */
    suspend fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val habit = if (isEnabled(context)) LeaveReminder.habit(RouteLegs.routes(context), ZoneId.systemDefault()) else null
        if (habit == null) {
            alarms.cancel(alarmIntent(context))
            return
        }
        val at = LeaveReminder.nextReminder(ZonedDateTime.now(), habit).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID,
        Intent(context, LeaveReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    suspend fun sendIfDue(context: Context) {
        if (!isEnabled(context) || DriveState.isServiceRunning) return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (prefs(context).getLong(KEY_SENT_DAY, Long.MIN_VALUE) == today.toEpochDay()) return
        val habit = LeaveReminder.habit(RouteLegs.routes(context), zone) ?: return
        if (!LeaveReminder.isDue(ZonedDateTime.now(zone), habit)) return
        val places = GarageRepository.get(context).let { runCatching { it.places.first() }.getOrDefault(emptyList()) }
        val destination = places
            .minByOrNull { DriveAnalysis.metersBetween(it.latitude, it.longitude, habit.route.endLat, habit.route.endLon) }
            ?.takeIf { DriveAnalysis.metersBetween(it.latitude, it.longitude, habit.route.endLat, habit.route.endLon) <= Places.RADIUS_M }
            ?.name ?: Words.get("lg_leave_regular")
        if (notify(context, LeaveReminder.text(destination, habit))) prefs(context).edit { putLong(KEY_SENT_DAY, today.toEpochDay()) }
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, text: String): Boolean {
        if (!Permissions.hasNotifications(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, Words.get("lg_leave_channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = Words.get("lg_leave_channel_detail")
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(Words.get("lg_leave_title"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }
}

/** The alarm going off: post the reminder if it's due, then set the next one. */
class LeaveReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { LeaveReminderAlarm.sendIfDue(app) }
                runCatching { LeaveReminderAlarm.schedule(app) }
            } finally {
                pending.finish()
            }
        }
    }
}
