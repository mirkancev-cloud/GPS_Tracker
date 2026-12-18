package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.garage.CalendarSuggestions.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarSuggestionsTest {
    private val minute = 60_000L
    private val driveStart = 1_000 * minute
    private val driveEnd = driveStart + 30 * minute

    private fun event(title: String, startAfterDriveStart: Long, minutes: Long = 60, allDay: Boolean = false) =
        Event(title, driveStart + startAfterDriveStart * minute, driveStart + (startAfterDriveStart + minutes) * minute, allDay)

    @Test
    fun aMeetingRightAfterArrivingIsSuggested() {
        val found = CalendarSuggestions.suggest(driveStart, driveEnd, listOf(event("Site visit: Acme", 40)))
        assertEquals("Site visit: Acme", found?.title)
    }

    @Test
    fun theDriveHomeAfterAMeetingIsSuggestedToo() {
        assertEquals("Client lunch", CalendarSuggestions.suggest(driveStart, driveEnd, listOf(event("Client lunch", -80)))?.title)
    }

    @Test
    fun anOverlappingEventBeatsANearbyOne() {
        val events = listOf(event("Later", 60), event("During", 10, minutes = 15))
        assertEquals("During", CalendarSuggestions.suggest(driveStart, driveEnd, events)?.title)
    }

    @Test
    fun farAwayAllDayAndUntitledEventsAreIgnored() {
        val events = listOf(event("Tomorrow's thing", 24 * 60), event("Birthday", 0, minutes = 24 * 60, allDay = true), event("   ", 35))
        assertNull(CalendarSuggestions.suggest(driveStart, driveEnd, events))
        assertNull(CalendarSuggestions.suggest(driveStart, driveEnd, listOf(event("Too late", 30 + 46))))
        assertNull(CalendarSuggestions.suggest(driveStart, driveEnd, emptyList()))
    }

    @Test
    fun theReasonIsOneTidyLine() {
        assertEquals("Quarterly review with Dana", CalendarSuggestions.reason(Event("  Quarterly   review\nwith Dana ", 0, 1)))
        assertEquals(CalendarSuggestions.MAX_TITLE, CalendarSuggestions.reason(Event("x".repeat(300), 0, 1)).length)
    }
}
