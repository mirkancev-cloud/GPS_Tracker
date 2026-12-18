package com.dannylombardo.gpstracker.share

import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.ui.LatLon
import kotlin.math.cos

/**
 * The route line for a shared drive picture, worked out without a map.
 *
 * Privacy first: a drive usually starts or ends at home or work, so [trimEnds] cuts about
 * [PRIVACY_TRIM_M] off both ends before anything is drawn. The picture never shows where
 * the drive really began or finished, and carries no place names or addresses.
 */
object ShareRoute {
    /** How much of the route is left off at each end. */
    const val PRIVACY_TRIM_M = 300.0

    /** Less than this left after trimming isn't worth drawing (and would point at the ends anyway). */
    const val MIN_SHOWN_M = 200.0

    /** A point on the picture, in pixels from its top left corner. */
    data class Point(val x: Float, val y: Float)

    fun lengthMeters(points: List<LatLon>): Double =
        points.zipWithNext().sumOf { (a, b) -> distance(a, b) }

    /**
     * [points] with [trimMeters] of driving cut off each end. The cut lands exactly
     * [trimMeters] along the road, between two fixes if need be, so the line doesn't stop
     * short or run on. Returns an empty list when too little would be left to show safely.
     */
    fun trimEnds(
        points: List<LatLon>,
        trimMeters: Double = PRIVACY_TRIM_M,
        minLeftMeters: Double = MIN_SHOWN_M,
    ): List<LatLon> {
        if (points.size < 2) return emptyList()
        // How far along the route each point is.
        val along = DoubleArray(points.size)
        for (i in 1 until points.size) along[i] = along[i - 1] + distance(points[i - 1], points[i])
        val total = along.last()
        val startAt = trimMeters
        val endAt = total - trimMeters
        if (endAt - startAt < minLeftMeters) return emptyList()

        fun pointAt(meters: Double): LatLon {
            val i = (1 until points.size).first { along[it] >= meters }
            val a = points[i - 1]
            val b = points[i]
            val segment = along[i] - along[i - 1]
            val f = if (segment <= 0) 0.0 else (meters - along[i - 1]) / segment
            return LatLon(a.latitude + (b.latitude - a.latitude) * f, a.longitude + (b.longitude - a.longitude) * f)
        }

        val middle = points.indices.filter { along[it] > startAt && along[it] < endAt }.map { points[it] }
        return listOf(pointAt(startAt)) + middle + pointAt(endAt)
    }

    /**
     * Fits [points] into a [width] by [height] box with [padding] on every side, north up,
     * keeping the route's real shape (one scale for both directions) and centring it.
     * Longitude is narrowed by the cosine of the latitude, so east-west distances look right.
     */
    fun project(points: List<LatLon>, width: Float, height: Float, padding: Float): List<Point> {
        if (points.isEmpty()) return emptyList()
        val meanLat = Math.toRadians(points.sumOf { it.latitude } / points.size)
        val xs = points.map { it.longitude * cos(meanLat) }
        val ys = points.map { -it.latitude }
        val minX = xs.min()
        val minY = ys.min()
        val spanX = xs.max() - minX
        val spanY = ys.max() - minY
        val roomX = (width - 2 * padding).coerceAtLeast(0f)
        val roomY = (height - 2 * padding).coerceAtLeast(0f)
        // A route that's a single spot (or a dead straight line) still gets a sensible scale.
        val scale = minOf(
            if (spanX > 0) roomX / spanX else Double.MAX_VALUE,
            if (spanY > 0) roomY / spanY else Double.MAX_VALUE,
        ).let { if (it == Double.MAX_VALUE) 0.0 else it }
        val offsetX = (width - spanX * scale) / 2
        val offsetY = (height - spanY * scale) / 2
        return points.indices.map { i ->
            Point((offsetX + (xs[i] - minX) * scale).toFloat(), (offsetY + (ys[i] - minY) * scale).toFloat())
        }
    }

    private fun distance(a: LatLon, b: LatLon): Double =
        DriveAnalysis.metersBetween(a.latitude, a.longitude, b.latitude, b.longitude)
}
