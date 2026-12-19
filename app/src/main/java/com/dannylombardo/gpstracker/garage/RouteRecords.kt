package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Your regular routes: trips between the same two places, in the same direction, driven at
 * least [MIN_DRIVES] times. For each, the usual door-to-door time, the shortest one, and how
 * a given drive compared with usual.
 *
 * Only time is compared, never speed, and the wording stays neutral ("shorter", "longer"):
 * the difference is traffic and lights, not something to chase. Pure Kotlin so it can be tested.
 */
object RouteRecords {
    const val MIN_DRIVES = 3

    /** Starts (and ends) this close together count as the same place. */
    const val RADIUS_METERS = 250.0

    /** Within a minute, or 5%, of usual is "about the usual time". */
    private const val SAME_MS = 60_000L
    private const val SAME_SHARE = 0.05

    /** One of your own finished drives, with where it started and ended. */
    data class Leg(
        val tripId: Long,
        val startLat: Double,
        val startLon: Double,
        val endLat: Double,
        val endLon: Double,
        val startTime: Long,
        val durationMillis: Long,
        val distanceMeters: Double = 0.0,
    )

    data class Route(val legs: List<Leg>) {
        val startLat: Double get() = legs.first().startLat
        val startLon: Double get() = legs.first().startLon
        val endLat: Double get() = legs.first().endLat
        val endLon: Double get() = legs.first().endLon
        val count: Int get() = legs.size

        /** The middle time: half the drives took longer, half shorter, so one traffic jam doesn't skew it. */
        val usualMillis: Long get() = median(legs.map { it.durationMillis })
        val shortest: Leg get() = legs.minBy { it.durationMillis }
        val usualMeters: Double get() = legs.map { it.distanceMeters }.sorted()[legs.size / 2]
        val lastDriven: Long get() = legs.maxOf { it.startTime }
    }

    /** How one drive on a regular route compared. [differenceMillis] is positive when it took longer than usual. */
    data class Comparison(val route: Route, val thisMillis: Long, val differenceMillis: Long, val isShortest: Boolean) {
        val text: String
            get() {
                val minutes = (abs(differenceMillis) / 60_000.0).roundToLong()
                return when {
                    isAboutUsual(differenceMillis, route.usualMillis) || minutes == 0L -> Words.get("lg_route_usual")
                    differenceMillis > 0 -> Words.get("lg_route_longer", minutes)
                    else -> Words.get("lg_route_shorter", minutes)
                }
            }
    }

    fun isAboutUsual(differenceMillis: Long, usualMillis: Long): Boolean =
        abs(differenceMillis) <= maxOf(SAME_MS, (usualMillis * SAME_SHARE).toLong())

    private fun sameRoute(a: Leg, b: Leg): Boolean =
        DriveAnalysis.metersBetween(a.startLat, a.startLon, b.startLat, b.startLon) <= RADIUS_METERS &&
            DriveAnalysis.metersBetween(a.endLat, a.endLon, b.endLat, b.endLon) <= RADIUS_METERS

    /** Every regular route, most driven first. A round trip back to where it started isn't a route. */
    fun routes(legs: List<Leg>): List<Route> {
        val groups = mutableListOf<MutableList<Leg>>()
        for (leg in legs.sortedBy { it.startTime }) {
            if (leg.durationMillis <= 0) continue
            if (DriveAnalysis.metersBetween(leg.startLat, leg.startLon, leg.endLat, leg.endLon) <= RADIUS_METERS) continue
            val group = groups.firstOrNull { sameRoute(it.first(), leg) }
            if (group != null) group += leg else groups += mutableListOf(leg)
        }
        return groups.filter { it.size >= MIN_DRIVES }.map { Route(it) }.sortedByDescending { it.count }
    }

    /** How the drive [tripId] compared with its route's usual, or null when it isn't on a regular route. */
    fun forTrip(routes: List<Route>, tripId: Long): Comparison? {
        val route = routes.firstOrNull { r -> r.legs.any { it.tripId == tripId } } ?: return null
        val leg = route.legs.first { it.tripId == tripId }
        return Comparison(route, leg.durationMillis, leg.durationMillis - route.usualMillis, route.shortest.tripId == tripId)
    }

    internal fun median(values: List<Long>): Long {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }
}
