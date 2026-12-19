package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import com.dannylombardo.gpstracker.GpsTrackerApp
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.Driver
import com.dannylombardo.gpstracker.data.NotDrivingReason
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Keeps each trip's "I wasn't driving" reason (passenger, bus, train, rideshare) in a small
 * preferences file beside the database. The trip itself is saved as "not my car", which is
 * what leaves it out of every total; the reason is only a label on top.
 */
object NotDrivingStore {
    private const val FILE = "not_driving_reasons"
    private val _reasons = MutableStateFlow<Map<Long, NotDrivingReason>?>(null)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Every saved reason by trip id, kept up to date for the screens. */
    fun reasons(context: Context): StateFlow<Map<Long, NotDrivingReason>?> {
        if (_reasons.value == null) _reasons.value = NotDrivingReason.decode(prefs(context).all)
        return _reasons.asStateFlow()
    }

    /** Marks [tripIds] as not driven by you, for [reason]; null clears the reason but keeps the mark. */
    suspend fun mark(context: Context, tripIds: Collection<Long>, reason: NotDrivingReason?) {
        val repository = TripRepository.get(context.applicationContext)
        tripIds.forEach { id ->
            repository.setDriver(id, Driver.NOT_MY_CAR)
            DriverCheck.dismiss(context, id)
        }
        prefs(context).edit {
            tripIds.forEach { id ->
                if (reason == null) remove(NotDrivingReason.key(id)) else putString(NotDrivingReason.key(id), reason.name)
            }
        }
        _reasons.value = NotDrivingReason.decode(prefs(context).all)
    }
}

/**
 * After "Not my car" on the end-of-drive notification, asks what kind of trip it was. A
 * notification only fits three buttons, so train is picked on the drive's page (a tap away).
 */
object NotDrivingPrompt {
    internal const val ACTION = "com.dannylombardo.gpstracker.action.NOT_DRIVING_REASON"
    internal const val EXTRA_TRIP_ID = "tripId"
    internal const val EXTRA_REASON = "reason"
    private const val NOTIFICATION_ID_BASE = 2_000_000
    private val offered = listOf(NotDrivingReason.PASSENGER, NotDrivingReason.RIDESHARE, NotDrivingReason.BUS)

    private fun notificationId(tripId: Long) = NOTIFICATION_ID_BASE + (tripId % 1_000_000).toInt()

    @SuppressLint("MissingPermission")
    fun ask(context: Context, tripId: Long) {
        if (!Permissions.hasNotifications(context)) return
        val id = notificationId(tripId)
        val open = PendingIntent.getActivity(
            context,
            id,
            MainActivity.openTripIntent(context, tripId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, GpsTrackerApp.CHANNEL_DRIVER_CHECK)
            .setSmallIcon(R.drawable.ic_car)
            .setContentTitle(context.getString(R.string.drv_not_driving_title))
            .setContentText(context.getString(R.string.drv_not_driving_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(6 * 60 * 60_000L)
        offered.forEach { reason ->
            val answer = PendingIntent.getBroadcast(
                context,
                id * 4 + reason.ordinal,
                Intent(context, NotDrivingReceiver::class.java)
                    .setAction(ACTION)
                    .putExtra(EXTRA_TRIP_ID, tripId)
                    .putExtra(EXTRA_REASON, reason.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, reason.label, answer)
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    fun dismiss(context: Context, tripId: Long) = NotificationManagerCompat.from(context).cancel(notificationId(tripId))
}

/** Saves the reason picked on the follow-up notification. */
class NotDrivingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != NotDrivingPrompt.ACTION) return
        val tripId = intent.getLongExtra(NotDrivingPrompt.EXTRA_TRIP_ID, -1)
        val reason = NotDrivingReason.fromName(intent.getStringExtra(NotDrivingPrompt.EXTRA_REASON))
        if (tripId < 0 || reason == null) return
        NotDrivingPrompt.dismiss(context, tripId)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotDrivingStore.mark(context.applicationContext, listOf(tripId), reason)
            } finally {
                pending.finish()
            }
        }
    }
}
