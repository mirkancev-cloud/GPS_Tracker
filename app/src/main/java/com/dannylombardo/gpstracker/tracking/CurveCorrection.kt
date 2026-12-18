package com.dannylombardo.gpstracker.tracking

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Makes up for GPS cutting corners on winding roads. Distance is summed as straight lines
 * between fixes a few seconds apart, and on a bend the straight line is shorter than the
 * road. When three fixes in a row show a steady turn, the last line is treated as the chord
 * of a circular arc and lengthened to the arc's length.
 *
 * It errs on the side of adding nothing: no correction on a straight (a wobble of a few
 * degrees is GPS noise), at a street corner (a sharp turn isn't an arc), when the fixes are
 * too close together or too inaccurate to trust the direction, or across a pause. At most it
 * adds about 2.6% to one line. Pure Kotlin so it can be tested.
 */
object CurveCorrection {
    /** Smaller turns are noise, and would add less than 0.02% anyway. */
    const val MIN_TURN_DEGREES = 4.0

    /** Sharper than this between two lines is a corner, not a bend. */
    const val MAX_TURN_DEGREES = 45.0

    private const val MIN_CHORD_METERS = 20.0
    private const val MAX_GAP_MS = 30_000L

    /** Lines must be this many times longer than the fixes' error for their direction to mean something. */
    private const val CHORD_TO_ACCURACY = 2.5

    /** How much longer than the straight line from [b] to [c] the road was, given the line from [a] to [b] before it (1.0 = no longer). */
    fun factor(a: Fix?, b: Fix, c: Fix): Double {
        if (a == null) return 1.0
        if (c.timeMillis - b.timeMillis > MAX_GAP_MS || b.timeMillis - a.timeMillis > MAX_GAP_MS) return 1.0
        val first = TripDistanceTracker.distanceBetween(a, b)
        val second = TripDistanceTracker.distanceBetween(b, c)
        val shortest = minOf(first, second)
        if (shortest < MIN_CHORD_METERS) return 1.0
        val worstAccuracy = listOfNotNull(a.accuracyMeters, b.accuracyMeters, c.accuracyMeters).maxOrNull() ?: 0f
        if (shortest < worstAccuracy * CHORD_TO_ACCURACY) return 1.0

        val turn = turnDegrees(a, b, c)
        if (turn < MIN_TURN_DEGREES || turn > MAX_TURN_DEGREES) return 1.0
        // On a circle, the turn between two chords is half the angle the two arcs cover
        // together; this chord's share of that is in proportion to its length.
        val arcAngle = Math.toRadians(2 * turn * second / (first + second))
        val half = arcAngle / 2
        return if (half <= 0) 1.0 else half / sin(half)
    }

    /** How far the direction of travel changed at [b], in degrees (0 = straight on). */
    fun turnDegrees(a: Fix, b: Fix, c: Fix): Double {
        val change = abs(bearing(b, c) - bearing(a, b)) % 360
        return if (change > 180) 360 - change else change
    }

    private fun bearing(from: Fix, to: Fix): Double {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return Math.toDegrees(atan2(y, x))
    }
}
