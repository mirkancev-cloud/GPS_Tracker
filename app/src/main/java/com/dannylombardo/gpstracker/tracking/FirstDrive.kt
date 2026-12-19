package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.dannylombardo.gpstracker.GpsTrackerApp
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.FirstDriveMoment
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.flow.first

/**
 * The first automatically recorded drive is the moment the app proves itself, so it gets
 * one notification of its own, with the distance and time, that opens the drive. Checked
 * once: someone updating with drives already saved never sees it.
 */
object FirstDrive {
    private const val FILE = "first_drive"
    private const val KEY_CHECKED = "checked"
    private const val NOTIFICATION_ID = 7_420

    @SuppressLint("MissingPermission")
    suspend fun celebrateIfFirst(context: Context, tripId: Long) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_CHECKED, false)) return
        val trips = TripRepository.get(context).observeFinishedTrips().first()
        val trip = trips.firstOrNull { it.id == tripId } ?: return
        prefs.edit { putBoolean(KEY_CHECKED, true) }
        if (!FirstDriveMoment.isFirst(trips, tripId) || !Permissions.hasNotifications(context)) return
        val text = FirstDriveMoment.text(trip.distanceMeters, (trip.endTime ?: trip.startTime) - trip.startTime)
        val open = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            MainActivity.openTripIntent(context, tripId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, GpsTrackerApp.CHANNEL_DRIVER_CHECK)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(context.getString(R.string.drv_first_drive_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
