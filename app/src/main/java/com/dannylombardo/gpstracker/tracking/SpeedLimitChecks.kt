package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.data.toFix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs the optional speed-limit check for a drive (see [SpeedLimits]) and keeps its result on
 * the phone. Off by default. Only a thinned copy of the route's coordinates is sent to
 * OpenStreetMap's Overpass servers, with no account or key. When they can't be reached the
 * drive waits in a small queue and is tried again after the next drive and when the app opens.
 */
object SpeedLimitChecks {
    private const val TAG = "SpeedLimitChecks"
    private const val FILE = "speed_limits"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_PENDING = "pending"
    private const val TRIP_PREFIX = "trip_"
    private const val MAX_RESULTS = 1_000

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_ENABLED, on) }

    fun resultFor(context: Context, tripId: Long): SpeedLimits.Result? {
        val parts = prefs(context).getString(TRIP_PREFIX + tripId, null)?.split(',')?.mapNotNull { it.toLongOrNull() } ?: return null
        return if (parts.size == 3) SpeedLimits.Result(parts[0], parts[1], parts[2]) else null
    }

    /** Looks up one drive now. Returns its result, or null when the servers couldn't be reached (it's then queued). */
    suspend fun check(context: Context, tripId: Long): SpeedLimits.Result? {
        if (!isEnabled(context)) return null
        val route = TripRepository.get(context).routePoints(tripId).map { it.toFix() }
        if (route.size < 2) {
            // Nothing to check (a hand-typed trip, say): don't keep it waiting.
            savePending(context, pending(context).filterNot { it.first == tripId })
            return null
        }
        val roads = withContext(Dispatchers.IO) { Overpass.post(SpeedLimits.query(route))?.let(SpeedLimits::parse) }
        val now = System.currentTimeMillis()
        if (roads == null) {
            savePending(context, SpeedLimitQueue.add(pending(context), tripId, now))
            Log.i(TAG, "Speed-limit lookup failed; will try again later")
            return null
        }
        val result = withContext(Dispatchers.Default) { SpeedLimits.measure(route, roads) }
        val p = prefs(context)
        p.edit {
            putString(TRIP_PREFIX + tripId, "${result.overMillis},${result.knownMillis},${result.totalMillis}")
            val ids = p.all.keys.filter { it.startsWith(TRIP_PREFIX) }.mapNotNull { it.removePrefix(TRIP_PREFIX).toLongOrNull() }
            if (ids.size > MAX_RESULTS) ids.sorted().take(ids.size - MAX_RESULTS).forEach { remove(TRIP_PREFIX + it) }
        }
        savePending(context, pending(context).filterNot { it.first == tripId })
        return result
    }

    /** Tries the waiting drives again, stopping at the first failure (the servers are still down). */
    suspend fun retryPending(context: Context) {
        if (!isEnabled(context)) return
        val now = System.currentTimeMillis()
        val queue = SpeedLimitQueue.prune(pending(context), now)
        savePending(context, queue)
        for ((tripId, _) in queue) {
            try {
                if (TripRepository.get(context).trip(tripId) == null) {
                    savePending(context, pending(context).filterNot { it.first == tripId })
                    continue
                }
                if (check(context, tripId) == null && pending(context).any { it.first == tripId }) return
            } catch (e: Exception) {
                Log.w(TAG, "Speed-limit retry failed", e)
                return
            }
        }
    }

    private fun pending(context: Context) = SpeedLimitQueue.decode(prefs(context).getString(KEY_PENDING, null))

    private fun savePending(context: Context, queue: List<Pair<Long, Long>>) =
        prefs(context).edit { if (queue.isEmpty()) remove(KEY_PENDING) else putString(KEY_PENDING, SpeedLimitQueue.encode(queue)) }
}
