package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveNotificationTest {
    private val en = TestWords.english

    private val start = 1_000_000L

    private fun shown(
        meters: Double = 12_345.0,
        now: Long = start + 18 * 60_000L,
        speed: Double? = 50 / 3.6,
        lastFix: Long? = now - 2_000,
    ) = LiveNotification.shown(meters, start, now, speed, lastFix, 40 / 3.6, 90 / 3.6)

    @Test
    fun showsDistanceTimeAndSpeed() {
        val s = shown()
        assertEquals(123L, s.distanceTenths)
        assertEquals(18L, s.minutes)
        assertEquals(50, s.speedKmh)
        assertEquals("Recording drive · 50 km/h", s.title(en))
        assertTrue(s.text(en).contains("18 min"))
        assertTrue(s.text(en).contains("avg 40 km/h"))
        assertTrue(s.text(en).contains("top 90 km/h"))
    }

    @Test
    fun anOldFixMeansStopped() {
        val now = start + 60_000L
        val s = shown(now = now, lastFix = now - LiveNotification.STALE_SPEED_MS - 1)
        assertNull(s.speedKmh)
        assertEquals("Recording drive · stopped", s.title(en))
    }

    @Test
    fun longDrivesShowHours() {
        assertEquals("1 h 5 min", LiveNotification.formatMinutes(65, en))
        assertEquals("59 min", LiveNotification.formatMinutes(59, en))
    }

    @Test
    fun firstNotificationAlwaysShows() {
        assertTrue(LiveNotification.shouldUpdate(null, 0, shown(), start))
    }

    @Test
    fun neverRedrawsFasterThanTheMinimumGap() {
        val last = shown(meters = 1_000.0)
        val next = shown(meters = 5_000.0)
        assertFalse(LiveNotification.shouldUpdate(last, start, next, start + LiveNotification.MIN_GAP_MS - 1))
        assertTrue(LiveNotification.shouldUpdate(last, start, next, start + LiveNotification.MIN_GAP_MS))
    }

    @Test
    fun skipsRedrawsNobodyWouldNotice() {
        val now = start + 60_000L
        val last = shown(now = now, speed = 50 / 3.6)
        val next = shown(now = now, speed = 51.5 / 3.6)
        assertFalse(LiveNotification.shouldUpdate(last, now - 10_000, next, now))
    }

    @Test
    fun redrawsOnAMeaningfulChange() {
        val now = start + 60_000L
        val last = shown(now = now)
        val earlier = now - 10_000
        assertTrue(LiveNotification.shouldUpdate(last, earlier, shown(now = now, speed = 60 / 3.6), now))
        assertTrue(LiveNotification.shouldUpdate(last, earlier, shown(now = now, meters = 12_400.0), now))
        assertTrue(LiveNotification.shouldUpdate(last, earlier, shown(now = now + 60_000L), now))
        assertTrue(LiveNotification.shouldUpdate(last, earlier, shown(now = now, lastFix = now - 60_000L), now))
    }
}
