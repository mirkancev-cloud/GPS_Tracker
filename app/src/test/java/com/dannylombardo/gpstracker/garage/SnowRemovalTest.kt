package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SnowRemovalTest {

    private val zone = ZoneId.of("America/Toronto")
    private val today = LocalDate.of(2026, 12, 18)

    private fun at(day: LocalDate, hour: Int, minute: Int = 0) = LocalDateTime.of(day.year, day.month, day.dayOfMonth, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun operationTimeComesFromTheDayAndClockPicked() {
        assertEquals(at(today.plusDays(1), 7, 0), SnowRemoval.operationAt(today.plusDays(1), 7 * 60, zone))
        assertEquals(at(today, 19, 30), SnowRemoval.operationAt(today, 19 * 60 + 30, zone))
        assertTrue(SnowRemoval.isValid(at(today, 19), now = at(today, 12)))
        assertFalse(SnowRemoval.isValid(at(today, 7), now = at(today, 12)))
    }

    @Test
    fun ringsTheLeadTimeBeforeOrAtOnceWhenThatHasPassed() {
        val plan = SnowRemoval.Plan(tripId = 5, operationAt = at(today, 19), leadMinutes = 60)
        assertEquals(at(today, 18), plan.remindAt)
        assertEquals(at(today, 18), SnowRemoval.ringAt(plan, now = at(today, 12)))
        // Set with 20 minutes to go: ring now rather than not at all.
        assertEquals(at(today, 18, 40), SnowRemoval.ringAt(plan, now = at(today, 18, 40)))
        assertNull(SnowRemoval.ringAt(plan, now = at(today, 19)))
    }

    @Test
    fun dropsItselfOnceTheCarHasMovedOrTheOperationBegan() {
        val plan = SnowRemoval.Plan(tripId = 5, operationAt = at(today, 19), leadMinutes = 60)
        assertTrue(SnowRemoval.stillApplies(plan, latestTripId = 5, now = at(today, 18)))
        // A newer drive ended somewhere else.
        assertFalse(SnowRemoval.stillApplies(plan, latestTripId = 6, now = at(today, 18)))
        assertFalse(SnowRemoval.stillApplies(plan, latestTripId = 5, now = at(today, 19, 5)))
        assertFalse(SnowRemoval.stillApplies(plan, latestTripId = null, now = at(today, 18)))
    }

    @Test
    fun wording() {
        val plan = SnowRemoval.Plan(tripId = 5, operationAt = at(today.plusDays(1), 7), leadMinutes = 120)
        val text = SnowRemoval.text(plan, now = at(today.plusDays(1), 6, 5), zone = zone)
        assertTrue(text, text.startsWith("Snow removal where you parked starts at ") && text.endsWith("(in 55 min). Time to move the car."))
        assertTrue(SnowRemoval.text(plan, now = at(today.plusDays(1), 4, 0), zone = zone).contains("(in about 3 h)"))
        val summary = SnowRemoval.summary(plan, zone, today)
        assertTrue(summary, summary.startsWith("Snow removal tomorrow at ") && summary.endsWith("· reminder 2 h before"))
        assertTrue(SnowRemoval.summary(plan.copy(operationAt = at(today, 23), leadMinutes = 30), zone, today).contains("today") )
    }
}
