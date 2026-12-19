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
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.SortReminder
import com.dannylombardo.gpstracker.tracking.Permissions
import com.dannylombardo.gpstracker.ui.AppShortcuts
import com.dannylombardo.gpstracker.ui.QuickActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Sends the evening "drives to sort" reminder ([SortReminder]), the same way as the weekly
 * summary: an inexact alarm, set again on boot and each time the app starts, each one
 * replacing the last. At most one notification a day, and none when everything's sorted.
 */
object SortReminderAlarm {
    const val CHANNEL = "drives_to_sort"
    private const val NOTIFICATION_ID = 7_410
    private const val FILE = "sort_reminder"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MINUTES = "minutes"
    private const val KEY_SENT_DAY = "sent_day"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** On unless turned off in Settings. */
    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, true)

    /** When it's sent, in minutes after midnight. */
    fun minutes(context: Context) = prefs(context).getInt(KEY_MINUTES, SortReminder.DEFAULT_MINUTES)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ENABLED, on) }
        schedule(context)
    }

    fun setMinutes(context: Context, minutes: Int) {
        prefs(context).edit { putInt(KEY_MINUTES, minutes) }
        schedule(context)
    }

    /** Sets the alarm for the next send time, or clears it when the reminder is off. */
    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (!isEnabled(context)) {
            alarms.cancel(alarmIntent(context))
            return
        }
        val at = SortReminder.nextSendTime(ZonedDateTime.now(), minutes(context)).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID,
        Intent(context, SortReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Posts the reminder if today has unsorted drives and it hasn't been sent today. */
    suspend fun sendIfDue(context: Context) {
        if (!isEnabled(context)) return
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (prefs(context).getLong(KEY_SENT_DAY, Long.MIN_VALUE) == today.toEpochDay()) return
        val trips = AppDatabase.get(context).tripDao().observeFinishedTrips().first()
        val text = SortReminder.text(SortReminder.unsortedOn(trips, today, zone)) ?: return
        if (notify(context, text)) prefs(context).edit { putLong(KEY_SENT_DAY, today.toEpochDay()) }
    }

    /** Takes the reminder down, once its drives are sorted. */
    fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, text: String): Boolean {
        if (!Permissions.hasNotifications(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, Words.get("lg_sort_channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = Words.get("lg_sort_channel_detail")
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            AppShortcuts.intent(context, QuickActions.ACTION_SORT_DRIVES),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(Words.get("lg_sort_title"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }
}

/** The evening alarm going off: post the reminder if there's anything to sort, then set tomorrow's. */
class SortReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { SortReminderAlarm.sendIfDue(app) }
            } finally {
                SortReminderAlarm.schedule(app)
                pending.finish()
            }
        }
    }
}
