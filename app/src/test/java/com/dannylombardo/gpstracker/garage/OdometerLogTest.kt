package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.OdometerReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class OdometerLogTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun reading(id: Long, y: Int, m: Int, d: Int, km: Double, carId: Long = 1) =
        OdometerReading(id = id, carId = carId, time = at(y, m, d), km = km)

    @Test
    fun oneNewYearReadingClosesOneYearAndOpensTheNext() {
        val r = listOf(reading(1, 2026, 1, 3, 45_210.0), reading(2, 2026, 12, 31, 61_900.0))
        assertEquals(45_210.0, OdometerLog.startOf(2026, 1, r, zone)!!.km, 0.0)
        assertEquals(61_900.0, OdometerLog.endOf(2026, 1, r, zone)!!.km, 0.0)
        assertEquals(61_900.0, OdometerLog.startOf(2027, 1, r, zone)!!.km, 0.0)
    }

    @Test
    fun theReadingClosestToNewYearWins() {
        val r = listOf(reading(1, 2025, 12, 20, 44_900.0), reading(2, 2026, 1, 2, 45_100.0), reading(3, 2026, 1, 25, 45_800.0))
        assertEquals(45_100.0, OdometerLog.startOf(2026, 1, r, zone)!!.km, 0.0)
    }

    @Test
    fun readingsOutsideTheWindowOrForAnotherCarDontCount() {
        val r = listOf(reading(1, 2026, 3, 1, 47_000.0), reading(2, 2026, 1, 2, 45_100.0, carId = 2))
        assertNull(OdometerLog.startOf(2026, 1, r, zone))
        assertNull(OdometerLog.startOf(2026, null, r, zone))
    }

    @Test
    fun askedFromNewYearsEveToTheEndOfJanuary() {
        fun prompt(date: LocalDate, readings: List<OdometerReading> = emptyList(), drives: Boolean = true, dismissed: Int? = null) =
            OdometerLog.promptFor(date, 1, readings, drives, dismissed, zone)
        assertEquals(2027, prompt(LocalDate.of(2026, 12, 31)))
        assertEquals(2027, prompt(LocalDate.of(2027, 1, 1)))
        assertEquals(2027, prompt(LocalDate.of(2027, 1, 31)))
        assertNull(prompt(LocalDate.of(2026, 12, 30)))
        assertNull(prompt(LocalDate.of(2027, 2, 1)))
        assertNull(prompt(LocalDate.of(2026, 7, 1)))
    }

    @Test
    fun notAskedAgainOnceAnsweredOrPutOff() {
        val day = LocalDate.of(2027, 1, 5)
        assertNull(OdometerLog.promptFor(day, 1, listOf(reading(1, 2026, 12, 31, 61_900.0)), true, null, zone))
        assertNull(OdometerLog.promptFor(day, 1, emptyList(), true, dismissedYear = 2027, zone = zone))
        assertEquals(2027, OdometerLog.promptFor(day, 1, emptyList(), true, dismissedYear = 2026, zone = zone))
        // A car that has never been driven isn't asked.
        assertNull(OdometerLog.promptFor(day, 1, emptyList(), false, null, zone))
    }
}
