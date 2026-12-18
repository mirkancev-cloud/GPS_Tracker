package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class WeeklyDigestTest {

    private val zone = ZoneId.of("America/Toronto")

    // Monday.
    private val week = LocalDate.of(2026, 12, 7)

    private fun trip(id: Long, day: Int, km: Double, isMine: Boolean? = null): Trip {
        val start = LocalDateTime.of(2026, 12, day, 9, 0).atZone(zone).toInstant().toEpochMilli()
        return Trip(id = id, startTime = start, endTime = start + 20 * 60_000, distanceMeters = km * 1000, isMine = isMine)
    }

    private fun fill(day: Int, litres: Double, price: Double) =
        FuelUp(time = LocalDateTime.of(2026, 12, day, 18, 0).atZone(zone).toInstant().toEpochMilli(), litres = litres, pricePerLitre = price)

    @Test
    fun saysDistanceDrivesAndFuel() {
        val trips = (1L..9L).map { trip(it, 7 + (it % 7).toInt(), 34.6667) }
        val summary = WeeklySummary.of(trips, week, zone, listOf(fill(9, 36.0, 1.6)))
        assertEquals("Last week: 312 km, 9 drives, $58 on fuel", WeeklyDigest.text(summary, Locale.US))
    }

    @Test
    fun leavesFuelOutWithoutFillUps() {
        val summary = WeeklySummary.of(listOf(trip(1, 8, 12.4)), week, zone)
        assertEquals("Last week: 12 km, 1 drive", WeeklyDigest.text(summary, Locale.US))
    }

    @Test
    fun shortWeeksKeepADecimal() {
        val summary = WeeklySummary.of(listOf(trip(1, 8, 0.8), trip(2, 9, 1.5)), week, zone)
        assertEquals("Last week: 2.3 km, 2 drives", WeeklyDigest.text(summary, Locale.US))
    }

    @Test
    fun nothingForAWeekWithoutYourDrives() {
        assertNull(WeeklyDigest.text(WeeklySummary.of(emptyList(), week, zone, listOf(fill(9, 30.0, 1.5))), Locale.US))
        // Only someone else drove: nothing of yours to report.
        assertNull(WeeklyDigest.text(WeeklySummary.of(listOf(trip(1, 8, 40.0, isMine = false)), week, zone), Locale.US))
    }

    @Test
    fun reportsTheWeekBeforeThisOne() {
        assertEquals(LocalDate.of(2026, 12, 7), WeeklyDigest.weekToReport(LocalDate.of(2026, 12, 14)))
        // A late alarm on Tuesday still reports the same week.
        assertEquals(LocalDate.of(2026, 12, 7), WeeklyDigest.weekToReport(LocalDate.of(2026, 12, 15)))
    }

    @Test
    fun nextSendIsTheComingMondayMorning() {
        fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min).atZone(zone)
        // Thursday evening: next Monday 8:00.
        assertEquals(at(2026, 12, 21, 8), WeeklyDigest.nextSendTime(at(2026, 12, 17, 20)))
        // Monday before 8: later that morning.
        assertEquals(at(2026, 12, 21, 8), WeeklyDigest.nextSendTime(at(2026, 12, 21, 7, 59)))
        // Monday at or after 8: the Monday after.
        assertEquals(at(2026, 12, 28, 8), WeeklyDigest.nextSendTime(at(2026, 12, 21, 8)))
        // Sunday night.
        assertEquals(at(2026, 12, 21, 8), WeeklyDigest.nextSendTime(at(2026, 12, 20, 23, 30)))
    }

    @Test
    fun nextSendStaysAtEightAcrossTheClockChange() {
        // Clocks go forward on Sunday 8 March 2026 in Toronto.
        val saturday = LocalDateTime.of(2026, 3, 7, 12, 0).atZone(zone)
        assertEquals(LocalDateTime.of(2026, 3, 9, 8, 0), WeeklyDigest.nextSendTime(saturday).toLocalDateTime())
    }
}
