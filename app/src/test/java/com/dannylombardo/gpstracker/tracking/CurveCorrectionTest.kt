package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class CurveCorrectionTest {

    private val metersPerDegreeLat = 111_195.0
    private val metersPerDegreeLon = metersPerDegreeLat * cos(Math.toRadians(45.0))

    private fun fix(east: Double, north: Double, seconds: Double, accuracy: Float = 5f, speed: Float = 14f) =
        Fix(45.0 + north / metersPerDegreeLat, -75.0 + east / metersPerDegreeLon, (seconds * 1000).toLong(), accuracy, speed)

    /** Drives [arcMeters] round a bend of [radius], with a fix every [stepMeters] of road. */
    private fun bend(radius: Double, arcMeters: Double, stepMeters: Double, corrected: Boolean): Double {
        val tracker = TripDistanceTracker(0)
        var plain = 0.0
        var previous: Fix? = null
        var along = 0.0
        while (along <= arcMeters + 1e-6) {
            val angle = along / radius
            val f = fix(radius * (1 - cos(angle)), radius * sin(angle), along / 14.0)
            tracker.add(f)
            previous?.let { plain += TripDistanceTracker.distanceBetween(it, f) }
            previous = f
            along += stepMeters
        }
        return if (corrected) tracker.distanceMeters else plain
    }

    @Test
    fun aWindingRoadIsNoLongerCutShort() {
        // Half a circle of 80 m radius (251 m of road), a fix every 50 m of road.
        val road = 250.0
        val straightLines = bend(80.0, road, 50.0, corrected = false)
        val corrected = bend(80.0, road, 50.0, corrected = true)
        assertTrue("straight lines cut the bend short", road - straightLines > 3.5)
        // The first line has no line before it to show the bend, so a little is still missed.
        assertTrue(road - corrected < 1.2)
        assertTrue(corrected <= road + 0.1)
    }

    @Test
    fun aGentleCurveGetsAGentleCorrection() {
        val road = 600.0
        val corrected = bend(400.0, road, 60.0, corrected = true)
        assertEquals(road, corrected, 0.6)
    }

    @Test
    fun aStraightRoadIsNotInflated() {
        val tracker = TripDistanceTracker(0)
        for (i in 0..40) tracker.add(fix(0.0, i * 50.0, i * 3.5))
        assertEquals(2_000.0, tracker.distanceMeters, 0.5)
    }

    @Test
    fun gpsWobbleOnAStraightAddsAlmostNothing() {
        // 3 m of sideways noise, alternating, on 50 m lines.
        val tracker = TripDistanceTracker(0)
        var plain = 0.0
        var previous: Fix? = null
        for (i in 0..40) {
            val f = fix(if (i % 2 == 0) 1.5 else -1.5, i * 50.0, i * 3.5)
            tracker.add(f)
            previous?.let { plain += TripDistanceTracker.distanceBetween(it, f) }
            previous = f
        }
        assertTrue(tracker.distanceMeters - plain < plain * 0.001)
    }

    @Test
    fun aStreetCornerIsNotTreatedAsABend() {
        val a = fix(0.0, 0.0, 0.0)
        val b = fix(0.0, 40.0, 4.0)
        val c = fix(40.0, 40.0, 8.0)
        assertEquals(90.0, CurveCorrection.turnDegrees(a, b, c), 0.5)
        assertEquals(1.0, CurveCorrection.factor(a, b, c), 0.0)
    }

    @Test
    fun noCorrectionWithoutTrustworthyDirection() {
        val a = fix(0.0, 0.0, 0.0)
        val b = fix(5.0, 40.0, 4.0)
        val c = fix(25.0, 75.0, 8.0)
        assertTrue(CurveCorrection.factor(a, b, c) > 1.0)
        // No line before, fixes too close, poor accuracy, or a long pause in between.
        assertEquals(1.0, CurveCorrection.factor(null, b, c), 0.0)
        assertEquals(1.0, CurveCorrection.factor(a, fix(1.0, 10.0, 4.0), fix(4.0, 19.0, 8.0)), 0.0)
        assertEquals(1.0, CurveCorrection.factor(a.copy(accuracyMeters = 30f), b, c), 0.0)
        assertEquals(1.0, CurveCorrection.factor(a, b, c.copy(timeMillis = 120_000)), 0.0)
    }

    @Test
    fun theCorrectionIsCapped() {
        val a = fix(0.0, 0.0, 0.0)
        val b = fix(0.0, 50.0, 4.0)
        val turn = Math.toRadians(44.0)
        val c = fix(50 * sin(turn), 50 + 50 * cos(turn), 8.0)
        val factor = CurveCorrection.factor(a, b, c)
        assertTrue(factor > 1.02 && factor < (PI / 8) / sin(PI / 8) + 1e-9)
    }
}
