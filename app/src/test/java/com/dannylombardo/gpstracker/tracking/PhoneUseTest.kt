package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneUseTest {
    private val en = TestWords.english

    @Test
    fun screenOnThenUnlockIsOnePickup() {
        val counter = PhoneUseCounter()
        counter.onScreenEvent(10_000, moving = true)
        counter.onScreenEvent(12_000, moving = true)
        assertEquals(1, counter.pickups)
        counter.onScreenEvent(60_000, moving = true)
        assertEquals(2, counter.pickups)
    }

    @Test
    fun standingStillDoesNotCount() {
        val counter = PhoneUseCounter()
        counter.onScreenEvent(10_000, moving = false)
        assertEquals(0, counter.pickups)
        // Unlocked at the light, then the car pulls away with the phone still awake.
        counter.onScreenEvent(14_000, moving = true)
        assertEquals(0, counter.pickups)
        counter.onScreenEvent(90_000, moving = true)
        assertEquals(1, counter.pickups)
    }

    @Test
    fun movingNeedsAFreshSpeedReading() {
        assertTrue(PhoneUseCounter.isMoving(8.0, lastFixTime = 95_000, now = 100_000))
        assertFalse(PhoneUseCounter.isMoving(8.0, lastFixTime = 50_000, now = 100_000))
        assertFalse(PhoneUseCounter.isMoving(0.5, lastFixTime = 99_000, now = 100_000))
        assertFalse(PhoneUseCounter.isMoving(null, lastFixTime = 99_000, now = 100_000))
    }

    @Test
    fun theScoreIsOnlyTouchedLightly() {
        assertEquals(0, PhoneUseScore.penalty(0))
        assertEquals(4, PhoneUseScore.penalty(2))
        assertEquals(PhoneUseScore.MAX_PENALTY, PhoneUseScore.penalty(40))
        assertEquals(86, PhoneUseScore.adjusted(90, 2))
        assertEquals(0, PhoneUseScore.adjusted(5, 40))
        assertEquals("Phone picked up once while moving", PhoneUseScore.describe(1, en))
        assertEquals("Phone picked up 3 times while moving", PhoneUseScore.describe(3, en))
    }
}
