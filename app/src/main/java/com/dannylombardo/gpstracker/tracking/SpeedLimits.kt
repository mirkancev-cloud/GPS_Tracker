package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.TripDistanceTracker.Companion.distanceBetween
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Speed-limit awareness: after a drive, the posted limits mapped in OpenStreetMap along the
 * route are compared with the recorded speed to estimate the time spent over the limit.
 *
 * This is a rough guide, never an official record: OpenStreetMap limits can be wrong, out
 * of date or missing, GPS speed is a few km/h off, and a road beside or above the one driven
 * can be picked by mistake. So a margin is allowed before anything counts as "over", the
 * result always says how much of the drive had a known limit, and it never changes the
 * drive's score. Pure Kotlin so it can be tested; [SpeedLimitChecks] does the lookup.
 */
object SpeedLimits {
    /** A road counts as the one driven when the car was this close to it. */
    const val MATCH_METERS = 20.0

    /** The route is thinned to about this many points for the lookup, to keep the request small. */
    const val MAX_QUERY_POINTS = 80

    /** Over the limit only beyond 10% plus 3 km/h, to allow for GPS and speedometer error. */
    const val MARGIN_SHARE = 0.10
    const val MARGIN_KMH = 3.0

    /** A gap longer than this between two points (a stop, lost signal) isn't counted as driving at that speed. */
    private const val MAX_GAP_MS = 30_000L

    /** A stretch of road with a posted limit, as mapped. */
    data class Road(val limitKmh: Double, val points: List<Pair<Double, Double>>)

    data class Result(
        /** Time driven clearly over the mapped limit. */
        val overMillis: Long,
        /** Time driven on roads whose limit is mapped. */
        val knownMillis: Long,
        /** All time between recorded points. */
        val totalMillis: Long,
    ) {
        /** Share of the drive with a known limit, 0 to 100. */
        val knownPercent: Int get() = if (totalMillis <= 0) 0 else (knownMillis * 100 / totalMillis).toInt()
    }

    /** At most [max] points, evenly spread, always keeping the first and last. */
    fun thin(route: List<Fix>, max: Int = MAX_QUERY_POINTS): List<Fix> {
        if (route.size <= max) return route
        val step = (route.size - 1).toDouble() / (max - 1)
        return (0 until max).map { route[(it * step).toInt().coerceAtMost(route.size - 1)] }.distinct()
    }

    /** Overpass QL for every road with a posted limit within [MATCH_METERS] of the route. */
    fun query(route: List<Fix>): String {
        val line = thin(route).joinToString(",") { String.format(Locale.US, "%.5f,%.5f", it.latitude, it.longitude) }
        // The thinned line cuts corners, so search a little wider than the matching distance.
        return "[out:json][timeout:15];way[highway][maxspeed](around:${(MATCH_METERS * 2).toInt()},$line);out tags geom;"
    }

    /** "50", "50 km/h" and "30 mph" give km/h; "signals", "none", "walk" and the like give null. */
    fun parseLimit(text: String?): Double? {
        val value = text?.trim()?.lowercase(Locale.US) ?: return null
        val match = Regex("""^(\d{1,3})(\s*(km/h|kmh|kph|mph))?$""").matchEntire(value) ?: return null
        val number = match.groupValues[1].toDouble()
        val kmh = if (match.groupValues[3] == "mph") number * 1.609344 else number
        return kmh.takeIf { it in 5.0..160.0 }
    }

    fun parse(json: String): List<Road>? = try {
        val elements = JSONObject(json).getJSONArray("elements")
        (0 until elements.length()).mapNotNull { i ->
            val way = elements.getJSONObject(i)
            val limit = parseLimit(way.optJSONObject("tags")?.optString("maxspeed")) ?: return@mapNotNull null
            val geometry = way.optJSONArray("geometry") ?: return@mapNotNull null
            val points = (0 until geometry.length()).map { j -> geometry.getJSONObject(j).let { it.getDouble("lat") to it.getDouble("lon") } }
            Road(limit, points).takeIf { points.isNotEmpty() }
        }
    } catch (e: JSONException) {
        null
    }

    /** The limit of the nearest mapped road within [MATCH_METERS] of [fix], or null. */
    fun limitAt(fix: Fix, roads: List<Road>): Double? {
        var best: Double? = null
        var bestMeters = MATCH_METERS
        for (road in roads) {
            val meters = metersToRoad(fix, road)
            if (meters <= bestMeters) {
                bestMeters = meters
                best = road.limitKmh
            }
        }
        return best
    }

    private fun metersToRoad(fix: Fix, road: Road): Double {
        if (road.points.size == 1) return distanceBetween(fix, Fix(road.points[0].first, road.points[0].second, 0))
        // Flat-earth metres around the fix: plenty accurate over a few dozen metres.
        val metersPerLat = 111_195.0
        val metersPerLon = metersPerLat * cos(Math.toRadians(fix.latitude))
        fun x(p: Pair<Double, Double>) = (p.second - fix.longitude) * metersPerLon
        fun y(p: Pair<Double, Double>) = (p.first - fix.latitude) * metersPerLat
        var nearest = Double.MAX_VALUE
        for (i in 0 until road.points.size - 1) {
            val ax = x(road.points[i]); val ay = y(road.points[i])
            val bx = x(road.points[i + 1]); val by = y(road.points[i + 1])
            val dx = bx - ax; val dy = by - ay
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            nearest = minOf(nearest, hypot(ax + t * dx, ay + t * dy))
        }
        return nearest
    }

    fun isOver(speedMetersPerSecond: Float, limitKmh: Double): Boolean =
        speedMetersPerSecond * 3.6 > limitKmh * (1 + MARGIN_SHARE) + MARGIN_KMH

    /** Adds up the time over the limit along [route] (points with recorded speeds, in order). */
    fun measure(route: List<Fix>, roads: List<Road>): Result {
        var over = 0L
        var known = 0L
        var total = 0L
        for (i in 0 until route.size - 1) {
            val fix = route[i]
            val gap = route[i + 1].timeMillis - fix.timeMillis
            if (gap <= 0 || gap > MAX_GAP_MS) continue
            total += gap
            val speed = fix.speedMetersPerSecond ?: continue
            val limit = limitAt(fix, roads) ?: continue
            known += gap
            if (isOver(speed, limit)) over += gap
        }
        return Result(over, known, total)
    }

    /** One plain line for the drive's page. */
    fun describe(result: Result, words: Words): String {
        val minutes = Math.round(result.overMillis / 60_000.0)
        return when {
            result.knownMillis == 0L -> words.get(R.string.drv_limits_none)
            result.overMillis < 20_000L -> words.get(R.string.drv_limits_within)
            minutes < 1 -> words.get(R.string.drv_limits_under_minute)
            else -> words.get(R.string.drv_limits_over, minutes)
        }
    }
}

/** The drives still waiting for a speed-limit lookup that failed, with the same limits as the gas station queue. */
object SpeedLimitQueue {
    fun add(queue: List<Pair<Long, Long>>, tripId: Long, now: Long): List<Pair<Long, Long>> =
        prune(queue.filterNot { it.first == tripId } + (tripId to now), now)

    fun prune(queue: List<Pair<Long, Long>>, now: Long): List<Pair<Long, Long>> =
        queue.filter { now - it.second <= StationCheckQueue.MAX_AGE_MS }.sortedBy { it.second }.takeLast(StationCheckQueue.MAX_ENTRIES)

    fun encode(queue: List<Pair<Long, Long>>): String = queue.joinToString(";") { "${it.first},${it.second}" }

    fun decode(text: String?): List<Pair<Long, Long>> = text.orEmpty().split(';').mapNotNull { item ->
        val parts = item.split(',')
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
        val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
        id to at
    }
}
