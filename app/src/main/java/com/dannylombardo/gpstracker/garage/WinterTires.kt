package com.dannylombardo.gpstracker.garage

import java.time.LocalDate
import java.time.MonthDay

/**
 * Quebec's winter tire rule: every passenger vehicle registered in Quebec must have
 * winter tires from December 1 to March 15, both days included. The app shows a card
 * (no notification, nothing scheduled) in the two windows around that:
 *
 * - **Book the swap**: October 15 to November 30. Garages fill up in November, so this
 *   is the time to book. Gone on December 1, when it's simply required.
 * - **Swap back**: March 16 to April 30. March 15 is still a winter-tire day, so the
 *   card waits until the day after. Gone on May 1.
 *
 * Each window has its own season key, so dismissing the card hides it until the next
 * window and no longer.
 */
object WinterTires {
    val BOOK_FROM: MonthDay = MonthDay.of(10, 15)
    val REQUIRED_FROM: MonthDay = MonthDay.of(12, 1)
    val REQUIRED_UNTIL: MonthDay = MonthDay.of(3, 15)
    val SWAP_BACK_UNTIL: MonthDay = MonthDay.of(4, 30)

    enum class Kind { BOOK_WINTER, SWAP_TO_SUMMER }

    data class Reminder(
        val kind: Kind,
        /** "fall-2026" or "spring-2027": dismissing hides this season's card only. */
        val seasonKey: String,
        /** The day the card's message is about: when winter tires become required, or the first day they no longer are. */
        val keyDate: LocalDate,
        /** Days from today to [keyDate]; 0 or less once it has passed. */
        val daysUntilKeyDate: Long,
        val title: String,
        val detail: String,
    )

    /** The card to show on [today], or null outside both windows. */
    fun reminder(today: LocalDate): Reminder? {
        val day = MonthDay.from(today)
        return when {
            !day.isBefore(BOOK_FROM) && day.isBefore(REQUIRED_FROM) -> {
                val required = REQUIRED_FROM.atYear(today.year)
                val days = today.until(required, java.time.temporal.ChronoUnit.DAYS)
                Reminder(
                    kind = Kind.BOOK_WINTER,
                    seasonKey = "fall-${today.year}",
                    keyDate = required,
                    daysUntilKeyDate = days,
                    title = "Book your winter tire swap",
                    detail = "Winter tires are required in Quebec from December 1" +
                        (if (days == 1L) ", tomorrow." else ", in $days days.") +
                        " Garages fill up in November, so book early.",
                )
            }
            day.isAfter(REQUIRED_UNTIL) && !day.isAfter(SWAP_BACK_UNTIL) -> {
                val free = REQUIRED_UNTIL.atYear(today.year).plusDays(1)
                Reminder(
                    kind = Kind.SWAP_TO_SUMMER,
                    seasonKey = "spring-${today.year}",
                    keyDate = free,
                    daysUntilKeyDate = today.until(free, java.time.temporal.ChronoUnit.DAYS),
                    title = "You can swap back to summer tires",
                    detail = "Winter tires were required until March 15. Swapping back once it stays above 7°C saves the winter set and some fuel.",
                )
            }
            else -> null
        }
    }

    /** The card to show, unless turned off or already dismissed this season. */
    fun visible(today: LocalDate, enabled: Boolean, dismissedSeason: String?): Reminder? {
        if (!enabled) return null
        return reminder(today)?.takeIf { it.seasonKey != dismissedSeason }
    }
}
