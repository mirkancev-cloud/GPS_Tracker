package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.RoutePoint
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class DriveAnalysisTest {
    private val zone = ZoneOffset.UTC
    private val noon = 1_700_000_000_000L - (1_700_000_000_000L % 86_400_000L) + 12 * 3_600_000L

    private fun point(sec: Int, kmh: Double, lat: Double = 45.0 + sec * 0.0001) =
        RoutePoint(tripId = 1, time = noon + sec * 1000L, latitude = lat, longitude = -75.0, accuracyMeters = 5f, speedMetersPerSecond = (kmh / 3.6).toFloat())

    @Test
    fun steadyDriveScoresFull() {
        val points = (0..300 step 3).map { point(it, 60.0) }
        val trip = Trip(id = 1, startTime = noon, endTime = noon + 300_000, distanceMeters = 5_000.0)
        val insight = DriveAnalysis.analyse(trip, points, zone)
        assertEquals(100, insight.score)
        assertEquals(0, insight.hardBrakes)
        assertEquals(0, insight.hardAccels)
        assertEquals(45.0, insight.startLat!!, 1e-9)
    }

    @Test
    fun hardBrakesAreCountedOncePerStop() {
        // 80 to 0 in about 6 s: two harsh readings in a row are one brake.
        val speeds = listOf(80.0, 80.0, 80.0, 55.0, 25.0, 0.0, 0.0, 30.0, 50.0, 60.0, 60.0)
        val points = speeds.mapIndexed { i, v -> point(i * 2, v) }
        val trip = Trip(id = 1, startTime = noon, endTime = noon + 22_000, distanceMeters = 2_000.0)
        val insight = DriveAnalysis.analyse(trip, points, zone)
        assertEquals(1, insight.hardBrakes)
        assertTrue(insight.peakBrakeMs2!! > 3.5)
    }

    private fun brakes(vararg kmh: Double, stepSec: Int = 2) =
        DriveAnalysis.hardBrakeEvents(kmh.mapIndexed { i, v -> DriveAnalysis.Sample(noon + i * stepSec * 1000L, v / 3.6) })

    @Test
    fun twoSeparateStopsAreTwoBrakes() {
        // Slam, pull away past the re-arm speed, slam again.
        val events = brakes(80.0, 80.0, 50.0, 20.0, 20.0, 45.0, 70.0, 70.0, 40.0, 10.0)
        assertEquals(2, events.size)
        assertEquals(80.0, events[0].fromKmh, 0.01)
        assertEquals(50.0, events[0].toKmh, 0.01)
        assertEquals(noon + 2_000L, events[0].time)
    }

    @Test
    fun oneLongSlowDownWithAPauseIsStillOneBrake() {
        // Harsh, easing for a reading, harsh again without ever speeding back up.
        assertEquals(1, brakes(100.0, 70.0, 66.0, 38.0, 10.0, 10.0).size)
    }

    @Test
    fun brakingFromWalkingPaceDoesNotCount() {
        // 14 km/h to a stop in a second is abrupt on paper and nothing in a parking lot.
        assertEquals(0, brakes(14.0, 14.0, 0.0, 0.0, stepSec = 1).size)
    }

    @Test
    fun aSingleStrayReadingIsNotABrake() {
        // One fix reads 30 in the middle of a steady 70: the GPS, not the pedal.
        assertEquals(0, brakes(70.0, 70.0, 30.0, 70.0, 70.0).size)
        // One fix reads 110 in a steady 60, then "drops" back.
        assertEquals(0, brakes(60.0, 60.0, 110.0, 60.0, 60.0).size)
        // But a real brake followed by pulling away gently still counts.
        assertEquals(1, brakes(70.0, 70.0, 40.0, 45.0, 55.0).size)
    }

    @Test
    fun dismissedBrakesLeaveTheCountAndLiftTheScore() {
        val speeds = listOf(80.0, 80.0, 80.0, 55.0, 25.0, 0.0, 0.0, 30.0, 50.0, 60.0, 60.0)
        val points = speeds.mapIndexed { i, v -> point(i * 2, v) }
        // A long drive, so one event more or less shows in the score: on a short one the
        // penalty for events is already at its cap from the hard pull-away alone.
        val trip = Trip(id = 1, startTime = noon, endTime = noon + 22_000, distanceMeters = 50_000.0)
        val counted = DriveAnalysis.analyse(trip, points, zone)
        val event = DriveAnalysis.hardBrakeEvents(DriveAnalysis.samples(points)).single()
        val dismissed = DriveAnalysis.analyse(trip, points, zone, dismissedBrakes = setOf(event.time))
        assertEquals(1, counted.hardBrakes)
        assertEquals(0, dismissed.hardBrakes)
        assertTrue(dismissed.score!! > counted.score!!)
        // The hardest braking measured is a fact about the drive either way.
        assertEquals(counted.peakBrakeMs2!!, dismissed.peakBrakeMs2!!, 1e-9)
    }

    @Test
    fun zeroToHundredIsInterpolated() {
        // From a stop, +10 km/h per second: 100 at 10 s.
        val samples = (0..14).map { DriveAnalysis.Sample(it * 1000L, minOf(it * 10.0, 130.0) / 3.6) }
        val millis = DriveAnalysis.bestRun(samples, 0.0, 100.0)
        assertNotNull(millis)
        // Starts from the last reading under 5 km/h (0 s) and reaches 100 at 10 s.
        assertEquals(10_000L, millis!!)
        // 80 to 120 is 4 s at this pace.
        assertEquals(4_000L, DriveAnalysis.bestRun(samples, 80.0, 120.0))
    }

    @Test
    fun liftingOffBreaksTheRun() {
        val kmh = listOf(0.0, 30.0, 60.0, 40.0, 70.0, 100.0)
        val samples = kmh.mapIndexed { i, v -> DriveAnalysis.Sample(i * 2000L, v / 3.6) }
        assertNull(DriveAnalysis.bestRun(samples, 0.0, 100.0))
    }

    @Test
    fun speedingCostsPoints() {
        val calm = DriveAnalysis.score(20_000.0, 900_000, 0, 0, 0, 0)
        val fast = DriveAnalysis.score(20_000.0, 900_000, 0, 0, 300, 0)
        val rough = DriveAnalysis.score(20_000.0, 900_000, 4, 4, 0, 0)
        assertEquals(100, calm)
        assertTrue(fast < 80)
        assertTrue(rough < 90)
    }
}
