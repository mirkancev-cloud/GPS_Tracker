package com.dannylombardo.gpstracker.data

import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToLong

/**
 * The Monday morning notification that sums up the week before: "Last week: 312 km,
 * 9 drives, $58 on fuel". Only your own drives count, as on the Drives tab, and nothing
 * is sent for a week without any.
 */
object WeeklyDigest {
    /** When on Monday it goes out, local time. */
    val SEND_AT: LocalTime = LocalTime.of(8, 0)

    /** The week the notification on [today] is about: the Monday-to-Sunday week before this one. */
    fun weekToReport(today: LocalDate): LocalDate = WeeklySummary.weekStartOf(today).minusWeeks(1)

    /** The next Monday at [SEND_AT] strictly after [now], in [now]'s time zone. */
    fun nextSendTime(now: ZonedDateTime): ZonedDateTime {
        val thisMonday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val candidate = thisMonday.atTime(SEND_AT).atZone(now.zone)
        return if (candidate.isAfter(now)) candidate else thisMonday.plusWeeks(1).atTime(SEND_AT).atZone(now.zone)
    }

    /**
     * The notification's line, or null when there's nothing to tell (no drives that week).
     * Fuel is left out for a week without fill-ups.
     */
    fun text(summary: WeeklySummary, locale: Locale = Locale.getDefault()): String? {
        if (summary.driveCount == 0) return null
        val km = summary.distanceMeters / 1000
        // Short weeks keep a decimal so "0 km" never shows for a real drive.
        val distance = if (km < 10) String.format(locale, "%.1f km", km) else NumberFormat.getIntegerInstance(locale).format(km.roundToLong()) + " km"
        val drives = if (summary.driveCount == 1) "1 drive" else "${summary.driveCount} drives"
        val parts = mutableListOf(distance, drives)
        if (summary.moneySpent > 0) {
            val money = NumberFormat.getCurrencyInstance(locale).apply { maximumFractionDigits = 0 }
            parts += "${money.format(summary.moneySpent)} on fuel"
        }
        return "Last week: " + parts.joinToString(", ")
    }
}
