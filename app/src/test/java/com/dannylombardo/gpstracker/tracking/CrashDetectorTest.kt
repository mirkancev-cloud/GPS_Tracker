package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/** Made-up accelerometer and GPS traces: 50 readings a second, a fix every 2 s while moving. */
class CrashDetectorTest {
    private val en = TestWords.english
    private val g = CrashDetector.G

    private class Trace(val detector: CrashDetector = CrashDetector()) {
        var now = 0L
        var crash: CrashDetector.Crash? = null
        private var sample = 0

        /** [seconds] of driving at [speed] m/s: road vibration on the phone, a fix every 2 s. */
        fun drive(seconds: Int, speed: Double, vibration: Double = 1.5) = run(seconds) { i ->
            if (i % 100 == 0) detector.onSpeed(now, speed)
            CrashDetector.G + vibration * sin(sample++ * 0.9)
        }

        /** Standing still: no fixes arrive, and the phone barely moves. */
        fun still(seconds: Int, tremor: Double = 0.05) = run(seconds) { CrashDetector.G + tremor * sin(sample++ * 0.7) }

        /** A jolt of [peakG] lasting a tenth of a second. */
        fun jolt(peakG: Double) {
            repeat(5) { feed(peakG * CrashDetector.G) }
        }

        private fun run(seconds: Int, magnitude: (Int) -> Double) {
            repeat(seconds * 50) { i -> feed(magnitude(i)) }
        }

        private fun feed(magnitude: Double) {
            detector.onAcceleration(now, magnitude)?.let { crash = it }
            now += 20
        }
    }

    @Test
    fun aHardImpactAtSpeedFollowedByAStandstillIsACrash() {
        val t = Trace()
        t.drive(30, speed = 14.0)
        t.jolt(7.0)
        t.still(25)
        val crash = t.crash
        assertNotNull(crash)
        assertEquals(30_000L, crash!!.impactMillis)
        assertEquals(7.0, crash.peakG, 0.01)
        assertEquals(14.0, crash.speedBeforeMetersPerSecond, 0.0)
    }

    @Test
    fun potholesAndSpeedBumpsAreNotCrashes() {
        val t = Trace()
        t.drive(20, speed = 14.0)
        repeat(6) {
            t.jolt(3.0)
            t.drive(8, speed = 14.0)
        }
        assertNull(t.crash)
    }

    @Test
    fun aPhoneDroppedInAMovingCarIsNotACrash() {
        val t = Trace()
        t.drive(20, speed = 20.0)
        t.jolt(9.0)
        // The car carries on.
        t.drive(40, speed = 20.0)
        assertNull(t.crash)
    }

    @Test
    fun aPhoneDroppedThenTheCarStopsNormallyAtALightIsNotACrash() {
        val t = Trace()
        t.drive(20, speed = 14.0)
        t.jolt(8.0)
        // Still rolling for ten seconds while braking to the light, then waiting at it.
        t.drive(4, speed = 12.0)
        t.drive(4, speed = 7.0)
        t.drive(2, speed = 3.0)
        t.still(30)
        assertNull(t.crash)
    }

    @Test
    fun aPhoneDroppedWhileParkedOrCrawlingIsNotACrash() {
        val parked = Trace()
        parked.still(30)
        parked.jolt(10.0)
        parked.still(30)
        assertNull(parked.crash)

        val crawling = Trace()
        crawling.drive(20, speed = 3.0)
        crawling.jolt(10.0)
        crawling.still(30)
        assertNull(crawling.crash)
    }

    @Test
    fun aPhoneDroppedJustAfterStoppingIsNotACrash() {
        // Braked to a stop from 50 km/h, then the phone slips off the seat ten seconds later.
        val t = Trace()
        t.drive(20, speed = 14.0)
        t.still(10)
        t.jolt(9.0)
        t.still(30)
        assertNull(t.crash)
    }

    @Test
    fun hardBrakingWithoutAnImpactIsNotACrash() {
        val t = Trace()
        t.drive(20, speed = 25.0)
        // About 1 g of braking shows as roughly 1.4 g in total.
        t.jolt(1.5)
        t.still(30)
        assertNull(t.crash)
    }

    @Test
    fun anImpactTheCarKeepsIdlingRoughlyAfterIsStillACrashOnlyIfThePhoneSettles() {
        // Engine running hard and phone still being thrown about: not judged a crash (it may miss this).
        val shaken = Trace()
        shaken.drive(20, speed = 14.0)
        shaken.jolt(7.0)
        shaken.still(25, tremor = 3.0)
        assertNull(shaken.crash)
    }

    @Test
    fun oneAlertPerIncident() {
        val t = Trace()
        t.drive(20, speed = 14.0)
        t.jolt(7.0)
        t.still(25)
        assertNotNull(t.crash)
        t.crash = null
        // Pushed off the road and bumped again within minutes: no second alarm.
        t.drive(10, speed = 8.0)
        t.jolt(7.0)
        t.still(25)
        assertNull(t.crash)
    }

    @Test
    fun theMessageSaysMayAndCarriesTheLocation() {
        val text = CrashMessage.text(45.50170, -73.56731, en)
        assertTrue(text.startsWith("I may have been in a car crash"))
        assertTrue(text.contains("https://maps.google.com/?q=45.50170,-73.56731"))
        assertTrue(CrashMessage.text(null, null, en).contains("might need help. (Sent"))
        assertEquals("45.50170, -73.56731", CrashMessage.coordinates(45.5017, -73.56731))
    }

    @Test
    fun typedPhoneNumbersAreTidied() {
        assertEquals("5145550100", CrashMessage.cleanNumber(" (514) 555-0100 "))
        assertEquals("+15145550100", CrashMessage.cleanNumber("+1 514 555 0100"))
        assertNull(CrashMessage.cleanNumber("call mom"))
        assertNull(CrashMessage.cleanNumber(""))
    }
}
