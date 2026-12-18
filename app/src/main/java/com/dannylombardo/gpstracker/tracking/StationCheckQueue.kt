package com.dannylombardo.gpstracker.tracking

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.math.abs

/** A drive whose stops still need checking for a gas station, because the lookup failed at the time. */
data class PendingStationCheck(
    /** The drive the stops came from, or null for a hop too short to keep. */
    val tripId: Long?,
    val stops: List<Stop>,
    /** When the lookup first failed. */
    val queuedAt: Long,
)

/**
 * The rules for the small "check these stops later" list kept when OpenStreetMap can't be
 * reached at the end of a drive (no signal, or the servers are busy). Pure Kotlin so it can
 * be tested; [StationChecks] stores it and does the lookups.
 *
 * The list stays small and fresh: at most [MAX_ENTRIES] drives, none older than [MAX_AGE_MS].
 * A week-old "Filled up at …?" is still useful for the fuel log; anything older is likely
 * already logged by hand or forgotten.
 */
object StationCheckQueue {
    const val MAX_ENTRIES = 20
    const val MAX_AGE_MS = 7 * 24 * 60 * 60_000L

    /** A fill-up logged this close to the stop is taken to be that fill-up, so no prompt. */
    const val ALREADY_LOGGED_WINDOW_MS = 3 * 60 * 60_000L

    /** Drops entries past [MAX_AGE_MS], then keeps the newest [MAX_ENTRIES], oldest first. */
    fun prune(queue: List<PendingStationCheck>, now: Long): List<PendingStationCheck> =
        queue.filter { now - it.queuedAt <= MAX_AGE_MS }
            .sortedBy { it.queuedAt }
            .takeLast(MAX_ENTRIES)

    /** Adds a drive to the list. A drive already waiting is replaced rather than checked twice. */
    fun add(queue: List<PendingStationCheck>, entry: PendingStationCheck, now: Long): List<PendingStationCheck> {
        if (entry.stops.isEmpty()) return prune(queue, now)
        val others = if (entry.tripId == null) queue else queue.filterNot { it.tripId == entry.tripId }
        return prune(others + entry, now)
    }

    /** Every stop in the list, so one request can cover all the waiting drives. */
    fun allStops(queue: List<PendingStationCheck>): List<Stop> = queue.flatMap { it.stops }

    /** Each waiting drive with the gas station it stopped at, if any, once the lookup worked. */
    fun resolve(queue: List<PendingStationCheck>, stations: List<GasStation>): List<Pair<PendingStationCheck, StationVisit?>> =
        queue.map { it to GasStations.match(it.stops, stations) }

    /** True when a fill-up was already logged around the time of the stop (by hand, say). */
    fun isAlreadyLogged(stopTime: Long, fillUpTimes: List<Long>): Boolean =
        fillUpTimes.any { abs(it - stopTime) <= ALREADY_LOGGED_WINDOW_MS }

    fun encode(queue: List<PendingStationCheck>): String {
        val array = JSONArray()
        for (entry in queue) {
            val stops = JSONArray()
            for (stop in entry.stops) {
                stops.put(
                    JSONObject()
                        .put("lat", stop.latitude)
                        .put("lon", stop.longitude)
                        .put("time", stop.timeMillis)
                        .put("end", stop.isDriveEnd),
                )
            }
            val item = JSONObject().put("queuedAt", entry.queuedAt).put("stops", stops)
            entry.tripId?.let { item.put("tripId", it) }
            array.put(item)
        }
        return array.toString()
    }

    /** Reads the stored list; anything unreadable is skipped rather than lost with the rest. */
    fun decode(text: String?): List<PendingStationCheck> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val item = array.getJSONObject(i)
                val stopsJson = item.getJSONArray("stops")
                val stops = (0 until stopsJson.length()).map { j ->
                    val s = stopsJson.getJSONObject(j)
                    Stop(s.getDouble("lat"), s.getDouble("lon"), s.getLong("time"), s.optBoolean("end", false))
                }
                PendingStationCheck(
                    tripId = if (item.has("tripId")) item.getLong("tripId") else null,
                    stops = stops,
                    queuedAt = item.getLong("queuedAt"),
                ).takeIf { stops.isNotEmpty() }
            } catch (e: JSONException) {
                null
            }
        }
    }
}
