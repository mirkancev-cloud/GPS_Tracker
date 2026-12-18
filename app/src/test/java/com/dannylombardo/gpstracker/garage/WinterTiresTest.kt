package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.garage.WinterTires.Kind.BOOK_WINTER
import com.dannylombardo.gpstracker.garage.WinterTires.Kind.SWAP_TO_SUMMER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WinterTiresTest {
    private fun day(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    private fun kind(date: LocalDate) = WinterTires.reminder(date)?.kind

    @Test
    fun fallWindowRunsOctober15ToNovember30() {
        assertNull(kind(day(2026, 10, 14)))
        assertEquals(BOOK_WINTER, kind(day(2026, 10, 15)))
        assertEquals(BOOK_WINTER, kind(day(2026, 11, 30)))
        // From December 1 they're simply required: no more "book" card.
        assertNull(kind(day(2026, 12, 1)))
        assertNull(kind(day(2026, 12, 17)))
    }

    @Test
    fun springWindowStartsTheDayAfterMarch15AndEndsWithApril() {
        // March 15 is still a winter-tire day in Quebec.
        assertNull(kind(day(2027, 3, 15)))
        assertEquals(SWAP_TO_SUMMER, kind(day(2027, 3, 16)))
        assertEquals(SWAP_TO_SUMMER, kind(day(2027, 4, 30)))
        assertNull(kind(day(2027, 5, 1)))
    }

    @Test
    fun nothingInSummerOrMidWinter() {
        listOf(day(2026, 1, 10), day(2026, 2, 28), day(2026, 7, 1), day(2026, 9, 30)).forEach { assertNull(it.toString(), kind(it)) }
    }

    @Test
    fun leapYearsDontShiftTheWindows() {
        assertNull(kind(day(2028, 3, 15)))
        assertEquals(SWAP_TO_SUMMER, kind(day(2028, 3, 16)))
        assertNull(kind(day(2028, 2, 29)))
    }

    @Test
    fun countsDownToDecember1() {
        val r = WinterTires.reminder(day(2026, 11, 20))!!
        assertEquals(day(2026, 12, 1), r.keyDate)
        assertEquals(11, r.daysUntilKeyDate)
        assertTrue(r.detail, r.detail.contains("in 11 days"))
        assertTrue(WinterTires.reminder(day(2026, 11, 30))!!.detail.contains("tomorrow"))
    }

    @Test
    fun seasonKeysAreOnePerWindow() {
        assertEquals("fall-2026", WinterTires.reminder(day(2026, 10, 15))!!.seasonKey)
        assertEquals("fall-2026", WinterTires.reminder(day(2026, 11, 30))!!.seasonKey)
        assertEquals("spring-2027", WinterTires.reminder(day(2027, 3, 16))!!.seasonKey)
        assertEquals("fall-2027", WinterTires.reminder(day(2027, 10, 15))!!.seasonKey)
        assertEquals(day(2027, 3, 16), WinterTires.reminder(day(2027, 4, 1))!!.keyDate)
    }

    @Test
    fun dismissingHidesOnlyThatSeason() {
        val fall = day(2026, 11, 1)
        assertNull(WinterTires.visible(fall, enabled = true, dismissedSeason = "fall-2026"))
        // Last year's dismissal doesn't hide this year's card, and spring's is its own season.
        assertEquals(BOOK_WINTER, WinterTires.visible(fall, enabled = true, dismissedSeason = "fall-2025")?.kind)
        assertEquals(SWAP_TO_SUMMER, WinterTires.visible(day(2027, 3, 20), enabled = true, dismissedSeason = "fall-2026")?.kind)
        assertEquals(BOOK_WINTER, WinterTires.visible(fall, enabled = true, dismissedSeason = null)?.kind)
    }

    @Test
    fun turnedOffShowsNothing() {
        assertNull(WinterTires.visible(day(2026, 11, 1), enabled = false, dismissedSeason = null))
    }
}
