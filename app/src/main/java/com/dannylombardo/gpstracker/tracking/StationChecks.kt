package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Checks a finished drive's stops for a gas station and offers to log the fill-up, without
 * losing the check when it can't be done right then. With no signal at the pump, or both
 * Overpass servers busy, the stops are kept (see [StationCheckQueue]) and tried again at the
 * end of the next drive and whenever the app is opened.
 */
object StationChecks {
    private const val TAG = "StationChecks"
    private const val FILE = "station_checks"
    private const val KEY_PENDING = "pending"

    /** Opening the app over and over while offline shouldn't fire a request every time. */
    private const val RETRY_GAP_MS = 5 * 60_000L

    // The drive service and the app's screens run in the same process, so one lock keeps
    // their reads and writes of the list from overwriting each other.
    private val lock = Mutex()

    @Volatile
    private var lastRetryAt = 0L

    /** Looks up the stops of the drive that just ended; queues them if the lookup fails. */
    suspend fun checkDrive(context: Context, tripId: Long?, stops: List<Stop>) {
        if (stops.isEmpty()) return
        val stations = withContext(Dispatchers.IO) { GasStations.fetchNear(stops) }
        if (stations == null) {
            val now = System.currentTimeMillis()
            lock.withLock { save(context, StationCheckQueue.add(load(context), PendingStationCheck(tripId, stops, now), now)) }
            Log.i(TAG, "Gas station lookup failed; kept the stops to try again later")
            return
        }
        GasStations.match(stops, stations)?.let { FuelPrompt.show(context, tripId ?: -1, it) }
        // The servers answer again, so catch up on drives they missed.
        retryPending(context, force = true)
    }

    /**
     * Tries the waiting drives again in one request, and prompts for each one that stopped at
     * a gas station. Does nothing when gas station spotting is off or nothing is waiting.
     * [force] skips the pause between attempts (used right after a lookup worked).
     */
    suspend fun retryPending(context: Context, force: Boolean = false) {
        // Drives whose speed-limit lookup failed share the same moments for another try.
        runCatching { SpeedLimitChecks.retryPending(context) }
        if (!TrackingPrefs.isStationSpottingEnabled(context)) return
        val now = System.currentTimeMillis()
        if (!force && now - lastRetryAt < RETRY_GAP_MS) return
        val queue = lock.withLock {
            val stored = load(context)
            val pruned = StationCheckQueue.prune(stored, now)
            if (pruned != stored) save(context, pruned)
            pruned
        }
        if (queue.isEmpty()) return
        lastRetryAt = now
        val stations = withContext(Dispatchers.IO) { GasStations.fetchNear(StationCheckQueue.allStops(queue)) } ?: return
        val fillUpTimes = try {
            AppDatabase.get(context).fuelUpDao().observeAll().first().map { it.time }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read fill-ups", e)
            emptyList()
        }
        for ((entry, visit) in StationCheckQueue.resolve(queue, stations)) {
            if (visit == null || StationCheckQueue.isAlreadyLogged(visit.stop.timeMillis, fillUpTimes)) continue
            FuelPrompt.show(context, entry.tripId ?: -1, visit)
        }
        // Only the entries handled here: a drive may have been queued while we were waiting.
        lock.withLock { save(context, load(context) - queue.toSet()) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun load(context: Context): List<PendingStationCheck> =
        StationCheckQueue.decode(prefs(context).getString(KEY_PENDING, null))

    private fun save(context: Context, queue: List<PendingStationCheck>) {
        prefs(context).edit {
            if (queue.isEmpty()) remove(KEY_PENDING) else putString(KEY_PENDING, StationCheckQueue.encode(queue))
        }
    }
}
