package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SortReminderTest {

    private val zone = ZoneId.of("America/Toronto")

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone)

    private fun trip(
        id: Long,
        day: Int,
        hour: Int,
        purpose: TripPurpose? = null,
        isMine: Boolean? = true,
        notMyCar: Boolean = false,
        finished: Boolean = true,
        deleted: Boolean = false,
    ): Trip {
        val start = at(day, hour).toInstant().toEpochMilli()
        return Trip(
            id = id,
            startTime = start,
            endTime = if (finished) start + 600_000 else null,
            distanceMeters = 12_400.0,
            isMine = isMine,
            notMyCar = notMyCar,
            purpose = purpose?.name,
            deletedAt = if (deleted) start else null,
        )
    }

    @Test
    fun nextSendTimeIsTonightOrTomorrow() {
        assertEquals(at(17, 19, 30), SortReminder.nextSendTime(at(17, 9), SortReminder.DEFAULT_MINUTES))
        // Exactly on time or later: tomorrow, so it never fires twice.
        assertEquals(at(18, 19, 30), SortReminder.nextSendTime(at(17, 19, 30), SortReminder.DEFAULT_MINUTES))
        assertEquals(at(18, 8, 15), SortReminder.nextSendTime(at(17, 21), 8 * 60 + 15))
    }

    @Test
    fun onlyYourOwnFinishedUnmarkedDrivesNeedSorting() {
        val trips = listOf(
            trip(1, 17, 8),
            trip(2, 17, 9, purpose = TripPurpose.BUSINESS),
            trip(3, 17, 10, purpose = TripPurpose.PERSONAL),
            trip(4, 17, 11, isMine = false),
            trip(5, 17, 12, notMyCar = true),
            trip(6, 17, 13, finished = false),
            trip(7, 17, 14, deleted = true),
            trip(8, 17, 15, isMine = null),
            trip(9, 16, 23),
        )
        assertEquals(listOf(8L, 1L), SortReminder.unsortedOn(trips, LocalDate.of(2026, 12, 17), zone).map { it.id })
        assertEquals(listOf(8L, 1L, 9L), SortReminder.unsortedSince(trips, LocalDate.of(2026, 12, 16), zone).map { it.id })
    }

    @Test
    fun textCountsDrivesAndIsNullWhenAllSorted() {
        assertNull(SortReminder.text(emptyList()))
        assertEquals(
            "1 drive today (12 km) not marked business or personal. One tap each.",
            SortReminder.text(listOf(trip(1, 17, 8))),
        )
        assertEquals(
            "2 drives today (25 km) not marked business or personal. One tap each.",
            SortReminder.text(listOf(trip(1, 17, 8), trip(2, 17, 9))),
        )
    }

    @Test
    fun clockPadsHoursAndMinutes() {
        assertEquals("19:30", SortReminder.clock(SortReminder.DEFAULT_MINUTES))
        assertEquals("08:05", SortReminder.clock(8 * 60 + 5))
    }
}
