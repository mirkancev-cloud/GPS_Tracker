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
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Keeps the one snow-removal reminder ([SnowRemoval]) and rings it. An inexact alarm that
 * is allowed to fire while the phone dozes: it needs no special permission, at the price
 * of sometimes being a few minutes late, which is why the shortest lead is half an hour.
 * Set again after a reboot from the boot receiver.
 */
object SnowRemovalReminder {
    const val CHANNEL = "snow_removal"
    private const val NOTIFICATION_ID = 7_450
    private const val FILE = "snow_removal"
    private const val KEY_TRIP = "trip"
    private const val KEY_AT = "at"
    private const val KEY_LEAD = "lead"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The reminder that's set, if any. */
    fun plan(context: Context): SnowRemoval.Plan? {
        val p = prefs(context)
        val at = p.getLong(KEY_AT, 0)
        return if (at > 0) SnowRemoval.Plan(p.getLong(KEY_TRIP, -1), at, p.getInt(KEY_LEAD, SnowRemoval.DEFAULT_LEAD)) else null
    }

    fun set(context: Context, plan: SnowRemoval.Plan) {
        prefs(context).edit {
            putLong(KEY_TRIP, plan.tripId)
            putLong(KEY_AT, plan.operationAt)
            putInt(KEY_LEAD, plan.leadMinutes)
        }
        schedule(context)
    }

    fun clear(context: Context) {
        prefs(context).edit { clear() }
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
    }

    /** Sets the alarm for the saved reminder, or tidies it away once it's out of date. */
    fun schedule(context: Context) {
        val plan = plan(context) ?: return
        val at = SnowRemoval.ringAt(plan, System.currentTimeMillis())
        if (at == null) {
            clear(context)
            return
        }
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID,
        Intent(context, SnowRemovalReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** The alarm went off: remind if the car is still there, then forget the reminder either way. */
    suspend fun ring(context: Context) {
        val plan = plan(context) ?: return
        val now = System.currentTimeMillis()
        val latest = TripRepository.get(context).observeFinishedTrips().first().firstOrNull { !it.isManual && it.deletedAt == null }?.id
        if (SnowRemoval.stillApplies(plan, latest, now)) notify(context, SnowRemoval.text(plan, now, ZoneId.systemDefault()))
        clear(context)
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, text: String) {
        if (!Permissions.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, Words.get("lg_snow_channel"), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = Words.get("lg_snow_channel_detail")
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(Words.get("lg_snow_title"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}

class SnowRemovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { SnowRemovalReminder.ring(app) }
            } finally {
                pending.finish()
            }
        }
    }
}
