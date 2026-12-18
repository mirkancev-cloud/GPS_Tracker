package com.dannylombardo.gpstracker.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The evening "drives to sort" reminder: once a day, if any of today's drives still has no
 * business or personal mark, one notification offers to sort them. Marking drives the day
 * they happen is what keeps a tax logbook believable, and it takes one tap each.
 */
object SortReminder {
    /** 7:30 in the evening, as minutes after midnight. */
    const val DEFAULT_MINUTES = 19 * 60 + 30

    /** How far back the quick sorting list looks, so a missed evening can be caught up. */
    const val LIST_DAYS = 7L

    /** The next time the clock reads [minutesOfDay], strictly after [now], in [now]'s time zone. */
    fun nextSendTime(now: ZonedDateTime, minutesOfDay: Int): ZonedDateTime {
        val time = LocalTime.of(minutesOfDay.coerceIn(0, 1439) / 60, minutesOfDay.coerceIn(0, 1439) % 60)
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /** A finished drive of yours that's still waiting for its mark. Someone else's drives can't be business. */
    fun needsSorting(trip: Trip): Boolean =
        trip.endTime != null && trip.deletedAt == null && trip.countsAsMine && trip.tripPurpose == null

    /** Drives started on [day] that still need sorting, newest first. */
    fun unsortedOn(trips: List<Trip>, day: LocalDate, zone: ZoneId): List<Trip> =
        unsortedSince(trips, day, zone).filter { dayOf(it, zone) == day }

    /** Drives from [firstDay] on that still need sorting, newest first, for the quick list. */
    fun unsortedSince(trips: List<Trip>, firstDay: LocalDate, zone: ZoneId): List<Trip> =
        trips.filter { needsSorting(it) && dayOf(it, zone) >= firstDay }.sortedByDescending { it.startTime }

    /** The notification's line, or null when there's nothing to sort (so nothing is sent). */
    fun text(unsorted: List<Trip>): String? {
        if (unsorted.isEmpty()) return null
        val distance = Units.distanceText(unsorted.sumOf { it.distanceMeters }, decimals = 0)
        val drives = if (unsorted.size == 1) "1 drive" else "${unsorted.size} drives"
        return "$drives today ($distance) not marked business or personal. One tap each."
    }

    /** "7:30 PM"-style label left to the UI; this is the 24-hour form used in tests and logs. */
    fun clock(minutesOfDay: Int): String = "%02d:%02d".format(minutesOfDay / 60, minutesOfDay % 60)

    private fun dayOf(trip: Trip, zone: ZoneId): LocalDate = Instant.ofEpochMilli(trip.startTime).atZone(zone).toLocalDate()
}
