package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.data.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class WorkHoursRuleTest {
    private val en = TestWords.english

    private val toronto = ZoneId.of("America/Toronto")
    private val weekdays = WorkHours(enabled = true)

    // December 2026: the 14th is a Monday, the 19th a Saturday.
    private fun at(day: Int, hour: Int, minute: Int = 0, zone: ZoneId = toronto) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun insideAndOutsideADayShift() {
        assertTrue(WorkHoursRule.isWorkTime(weekdays, at(14, 7), toronto))
        assertTrue(WorkHoursRule.isWorkTime(weekdays, at(14, 17, 59), toronto))
        assertFalse(WorkHoursRule.isWorkTime(weekdays, at(14, 18), toronto))
        assertFalse(WorkHoursRule.isWorkTime(weekdays, at(14, 6, 59), toronto))
    }

    @Test
    fun weekendsAreNotWork() {
        assertFalse(WorkHoursRule.isWorkTime(weekdays, at(19, 10), toronto))
        assertFalse(WorkHoursRule.isWorkTime(weekdays, at(20, 10), toronto))
    }

    @Test
    fun overnightShiftBelongsToTheDayItStarted() {
        val nights = WorkHours(enabled = true, days = setOf(DayOfWeek.FRIDAY), startMinute = 22 * 60, endMinute = 6 * 60)
        assertTrue(WorkHoursRule.isWorkTime(nights, at(18, 23), toronto))
        assertTrue(WorkHoursRule.isWorkTime(nights, at(19, 5, 30), toronto))
        assertFalse(WorkHoursRule.isWorkTime(nights, at(19, 6), toronto))
        assertFalse(WorkHoursRule.isWorkTime(nights, at(18, 5), toronto))
        assertFalse(WorkHoursRule.isWorkTime(nights, at(19, 23), toronto))
    }

    @Test
    fun sameStartAndEndMeansTheWholeWorkDay() {
        val allDay = WorkHours(enabled = true, days = setOf(DayOfWeek.MONDAY), startMinute = 0, endMinute = 0)
        assertTrue(WorkHoursRule.isWorkTime(allDay, at(14, 3), toronto))
        assertFalse(WorkHoursRule.isWorkTime(allDay, at(15, 3), toronto))
    }

    @Test
    fun usesTheLocalClockNotUtc() {
        // 08:00 Monday in Toronto is work time there, but 05:00 in Vancouver.
        val moment = at(14, 8)
        assertTrue(WorkHoursRule.isWorkTime(weekdays, moment, toronto))
        assertFalse(WorkHoursRule.isWorkTime(weekdays, moment, ZoneId.of("America/Vancouver")))
        // 20:00 Sunday in Toronto is already Monday morning in Tokyo.
        assertTrue(WorkHoursRule.isWorkTime(weekdays, at(13, 20), ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun preMarksOnlyUnmarkedDrivesAndOnlyWhenOn() {
        assertEquals(TripPurpose.BUSINESS, WorkHoursRule.purposeFor(weekdays, at(14, 9), toronto, null))
        assertEquals(TripPurpose.PERSONAL, WorkHoursRule.purposeFor(weekdays, at(19, 9), toronto, null))
        assertNull(WorkHoursRule.purposeFor(weekdays, at(14, 9), toronto, TripPurpose.PERSONAL))
        assertNull(WorkHoursRule.purposeFor(weekdays.copy(enabled = false), at(14, 9), toronto, null))
    }

    @Test
    fun describesAndStoresDays() {
        assertEquals("Mon to Fri", WorkHoursRule.describeDays(weekdays.days, en))
        assertEquals("Mon, Wed, Sat", WorkHoursRule.describeDays(setOf(DayOfWeek.SATURDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), en))
        assertEquals("Every day", WorkHoursRule.describeDays(DayOfWeek.entries.toSet(), en))
        assertEquals("No days", WorkHoursRule.describeDays(emptySet(), en))
        assertEquals(weekdays.days, WorkHoursRule.decodeDays(WorkHoursRule.encodeDays(weekdays.days)))
        assertEquals(emptySet<DayOfWeek>(), WorkHoursRule.decodeDays(""))
        assertNull(WorkHoursRule.decodeDays(null))
        assertEquals("07:05", WorkHoursRule.formatMinute(425))
    }
}
