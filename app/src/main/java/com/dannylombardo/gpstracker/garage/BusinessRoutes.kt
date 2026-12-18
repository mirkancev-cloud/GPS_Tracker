package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.TripPurpose
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Learns regular business routes. Once the same trip (same start, same end, in that
 * direction) has been marked Business [MIN_BUSINESS] times, the app offers, once, to mark it
 * by itself from then on and to sort the past drives on that route that were left unmarked.
 * Pure Kotlin so it can be tested; [BusinessRoutesStore] remembers the answers.
 */
object BusinessRoutes {
    const val MIN_BUSINESS = 3

    /** Starts (and ends) this close together count as the same place: a parking lot, a street. */
    const val RADIUS_METERS = 250.0

    /** One of your own drives, with where it started and ended. */
    data class Leg(
        val tripId: Long,
        val startLat: Double,
        val startLon: Double,
        val endLat: Double,
        val endLon: Double,
        val purpose: TripPurpose?,
        val note: String? = null,
    )

    /** A learned (or turned down) route. [note] is the reason to fill in on its business drives. */
    data class Route(val startLat: Double, val startLon: Double, val endLat: Double, val endLon: Double, val note: String? = null)

    data class Suggestion(val route: Route, val businessCount: Int, val unmarkedTripIds: List<Long>)

    fun matches(route: Route, startLat: Double, startLon: Double, endLat: Double, endLon: Double): Boolean =
        DriveAnalysis.metersBetween(route.startLat, route.startLon, startLat, startLon) <= RADIUS_METERS &&
            DriveAnalysis.metersBetween(route.endLat, route.endLon, endLat, endLon) <= RADIUS_METERS

    private fun matches(route: Route, leg: Leg) = matches(route, leg.startLat, leg.startLon, leg.endLat, leg.endLon)

    private fun matchesAny(routes: List<Route>, leg: Leg) = routes.any { matches(it, leg) }

    /**
     * The route to offer, if any: the one marked Business most often (at least [MIN_BUSINESS]
     * times) that hasn't been learned or turned down already.
     */
    fun suggestion(legs: List<Leg>, learned: List<Route>, declined: List<Route>): Suggestion? {
        val business = legs.filter { it.purpose == TripPurpose.BUSINESS && !matchesAny(learned, it) && !matchesAny(declined, it) }
        val best = business
            .map { seed ->
                val seedRoute = Route(seed.startLat, seed.startLon, seed.endLat, seed.endLon)
                business.filter { matches(seedRoute, it) }
            }
            .maxByOrNull { it.size }
            ?.takeIf { it.size >= MIN_BUSINESS } ?: return null
        val route = Route(
            startLat = best.map { it.startLat }.average(),
            startLon = best.map { it.startLon }.average(),
            endLat = best.map { it.endLat }.average(),
            endLon = best.map { it.endLon }.average(),
            // The reason typed most often, so new drives on the route aren't left without one.
            note = best.mapNotNull { it.note?.trim()?.takeIf(String::isNotEmpty) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
        )
        return Suggestion(route, best.size, legs.filter { it.purpose == null && matches(route, it) }.map { it.tripId })
    }

    /** The learned route a drive from start to end follows, or null. */
    fun learnedFor(learned: List<Route>, startLat: Double, startLon: Double, endLat: Double, endLon: Double): Route? =
        learned.firstOrNull { matches(it, startLat, startLon, endLat, endLon) }

    fun encode(routes: List<Route>): String {
        val array = JSONArray()
        for (r in routes) {
            val item = JSONObject().put("sLat", r.startLat).put("sLon", r.startLon).put("eLat", r.endLat).put("eLon", r.endLon)
            r.note?.let { item.put("note", it) }
            array.put(item)
        }
        return array.toString()
    }

    fun decode(text: String?): List<Route> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val item = array.getJSONObject(i)
                Route(item.getDouble("sLat"), item.getDouble("sLon"), item.getDouble("eLat"), item.getDouble("eLon"), if (item.has("note")) item.getString("note") else null)
            } catch (e: JSONException) {
                null
            }
        }
    }
}
