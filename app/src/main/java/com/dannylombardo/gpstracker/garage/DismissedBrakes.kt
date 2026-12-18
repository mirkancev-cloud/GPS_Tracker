package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit

/**
 * Hard brakes the driver marked as "not a hard brake", by drive. Kept in a small
 * preferences file (each event is known by the time it began), so the drive's saved
 * analysis can be worked out again without them, now and after any future re-analysis.
 */
object DismissedBrakes {
    private const val FILE = "dismissed_brakes"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(tripId: Long) = "trip_$tripId"

    fun forTrip(context: Context, tripId: Long): Set<Long> =
        prefs(context).getStringSet(key(tripId), null).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Dismisses the brake that began at [time], or brings it back. */
    fun set(context: Context, tripId: Long, time: Long, dismissed: Boolean) {
        val now = forTrip(context, tripId).let { if (dismissed) it + time else it - time }
        prefs(context).edit {
            if (now.isEmpty()) remove(key(tripId)) else putStringSet(key(tripId), now.map { it.toString() }.toSet())
        }
    }
}
