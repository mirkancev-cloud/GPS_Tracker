package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.dannylombardo.gpstracker.R

/**
 * An optional nudge when a drive ends: "check the back seat", for a child, a pet or a bag
 * left behind. Off unless turned on in Settings. It's a reminder only: the app can't know
 * what's in the car, so it must never be relied on.
 */
object RearSeatCheck {
    const val CHANNEL = "rear_seat"
    private const val NOTIFICATION_ID = 7_430
    private const val FILE = "rear_seat"
    private const val KEY_ON = "on"

    /** Shorter drives than this are too likely to be shuffling the car around. */
    const val MIN_DRIVE_MS = 2 * 60_000L

    /** The reminder clears itself after this long, so an old one doesn't sit around. */
    private const val TIMEOUT_MS = 15 * 60_000L

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isOn(context: Context) = prefs(context).getBoolean(KEY_ON, false)

    fun setOn(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_ON, on) }

    /** Only after a real drive that was kept, and only when asked for. */
    fun shouldRemind(on: Boolean, kept: Boolean, driveMillis: Long): Boolean = on && kept && driveMillis >= MIN_DRIVE_MS

    @SuppressLint("MissingPermission")
    fun afterDrive(context: Context, kept: Boolean, driveMillis: Long) {
        if (!shouldRemind(isOn(context), kept, driveMillis) || !Permissions.hasNotifications(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                // High importance: it has to be noticed as you get out, not found later.
                NotificationChannel(CHANNEL, context.getString(R.string.drv_rear_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = context.getString(R.string.drv_rear_channel_description)
                },
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(context.getString(R.string.drv_rear_title))
            .setContentText(context.getString(R.string.drv_rear_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_MS)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
