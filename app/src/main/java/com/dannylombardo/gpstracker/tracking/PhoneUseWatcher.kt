package com.dannylombardo.gpstracker.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * Listens during a recorded drive for the phone's screen turning on or being unlocked, and
 * keeps the count per drive (see [PhoneUseCounter]). These announcements need no permission
 * and say nothing about what was on the screen. The count stays on the phone.
 */
class PhoneUseWatcher private constructor() {
    private val counter = PhoneUseCounter()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = System.currentTimeMillis()
            val live = DriveState.live.value
            counter.onScreenEvent(now, PhoneUseCounter.isMoving(live?.speedMetersPerSecond, live?.lastFixTime, now))
        }
    }

    /** Stops listening and, for a drive that was kept, saves its count. */
    fun stop(context: Context, keptTripId: Long?) {
        runCatching { context.unregisterReceiver(receiver) }
        if (keptTripId != null) addTo(context, keptTripId, counter.pickups)
    }

    companion object {
        private const val TAG = "PhoneUse"
        private const val FILE = "phone_use"
        private const val KEY_IN_SCORE = "count_in_score"
        private const val TRIP_PREFIX = "trip_"
        private const val MAX_TRIPS = 1_000

        fun start(context: Context): PhoneUseWatcher? = try {
            PhoneUseWatcher().also { watcher ->
                val filter = IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                }
                // Not exported: only the phone's own system can send these.
                ContextCompat.registerReceiver(context, watcher.receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't watch for phone use", e)
            null
        }

        private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

        /** Added to what's there, since a drive Android interrupted is recorded in two parts. */
        private fun addTo(context: Context, tripId: Long, pickups: Int) {
            val p = prefs(context)
            val key = TRIP_PREFIX + tripId
            p.edit {
                putInt(key, p.getInt(key, 0) + pickups)
                // Keep the file small: forget the oldest drives beyond the last thousand.
                val ids = p.all.keys.filter { it.startsWith(TRIP_PREFIX) }.mapNotNull { it.removePrefix(TRIP_PREFIX).toLongOrNull() }
                if (ids.size > MAX_TRIPS) ids.sorted().take(ids.size - MAX_TRIPS).forEach { remove(TRIP_PREFIX + it) }
            }
        }

        /** Pickups counted on a drive, or null for drives from before this was counted. */
        fun pickupsFor(context: Context, tripId: Long): Int? {
            val p = prefs(context)
            val key = TRIP_PREFIX + tripId
            return if (p.contains(key)) p.getInt(key, 0) else null
        }

        /** Off unless turned on: whether phone use takes a few points off the score shown with it. */
        fun countsInScore(context: Context): Boolean = prefs(context).getBoolean(KEY_IN_SCORE, false)

        fun setCountsInScore(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_IN_SCORE, on) }
    }
}
