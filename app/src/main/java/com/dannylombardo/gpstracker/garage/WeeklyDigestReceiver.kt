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
import com.dannylombardo.gpstracker.data.WeeklyDigest
import com.dannylombardo.gpstracker.data.WeeklySummary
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
 * Sends the weekly summary ([WeeklyDigest]) on Monday mornings. An inexact alarm is enough
 * for a summary, costs no battery to speak of and needs no special permission. Alarms are
 * forgotten on reboot, so [schedule] runs again from the boot receiver and every time the app
 * starts; each one replaces the last, so there's only ever one waiting.
 */
object WeeklyDigestAlarm {
    const val CHANNEL = "weekly_summary"
    private const val NOTIFICATION_ID = 7_400
    private const val FILE = "weekly_summary"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SENT_WEEK = "sent_week"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** On unless turned off in Settings. */
    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ENABLED, on) }
        if (on) schedule(context) else cancel(context)
    }

    /** Sets the alarm for the coming Monday morning, or clears it when the summary is off. */
    fun schedule(context: Context) {
        if (!isEnabled(context)) {
            cancel(context)
            return
        }
        val at = WeeklyDigest.nextSendTime(ZonedDateTime.now()).toInstant().toEpochMilli()
        context.getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarmIntent(context))
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        NOTIFICATION_ID,
        Intent(context, WeeklyDigestReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Works out last week from the database and posts it, once per week and only if there were drives. */
    suspend fun sendIfDue(context: Context) {
        if (!isEnabled(context)) return
        val zone = ZoneId.systemDefault()
        val week = WeeklyDigest.weekToReport(LocalDate.now(zone))
        if (prefs(context).getLong(KEY_SENT_WEEK, Long.MIN_VALUE) == week.toEpochDay()) return
        val db = AppDatabase.get(context)
        val summary = WeeklySummary.of(
            db.tripDao().observeFinishedTrips().first(),
            week,
            zone,
            db.fuelUpDao().observeAll().first(),
        )
        val text = WeeklyDigest.text(summary) ?: return
        if (notify(context, text)) prefs(context).edit { putLong(KEY_SENT_WEEK, week.toEpochDay()) }
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, text: String): Boolean {
        if (!Permissions.hasNotifications(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, Words.get("lg_weekly_channel"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = Words.get("lg_weekly_channel_detail")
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
            .setContentTitle(Words.get("lg_weekly_title"))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return true
    }
}

/** The Monday morning alarm going off: post last week's summary, then set next Monday's. */
class WeeklyDigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching { WeeklyDigestAlarm.sendIfDue(app) }
            } finally {
                WeeklyDigestAlarm.schedule(app)
                pending.finish()
            }
        }
    }
}
