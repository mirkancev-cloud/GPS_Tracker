package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A reminder to move the car before snow removal on the street it's parked on.
 *
 * The app doesn't look the operation up: Montréal's snow-removal data (Planif-Neige) is
 * only given out against a token that has to be requested from the city, and the other
 * cities here publish nothing a phone could read. So the time comes from you, off the
 * orange signs or the city's notice, and the app's job is to remind you in good time and
 * to drop the reminder by itself once the car has moved.
 */
object SnowRemoval {
    /** How long before the operation the reminder can come, in minutes. */
    val LEADS = listOf(30, 60, 120)
    const val DEFAULT_LEAD = 60

    /** A reminder set for the car where it's parked now. [tripId] is the drive that ended there. */
    data class Plan(val tripId: Long, val operationAt: Long, val leadMinutes: Int) {
        val remindAt: Long get() = operationAt - leadMinutes * 60_000L
    }

    /** The operation's start from a day and clock time picked on screen. */
    fun operationAt(day: LocalDate, minutesOfDay: Int, zone: ZoneId): Long =
        day.atTime(LocalTime.of(minutesOfDay.coerceIn(0, 1439) / 60, minutesOfDay.coerceIn(0, 1439) % 60)).atZone(zone).toInstant().toEpochMilli()

    /** Only an operation still ahead can be planned for; a past time is a slip of the thumb. */
    fun isValid(operationAt: Long, now: Long): Boolean = operationAt > now

    /**
     * When to ring: the lead time before the operation, or right away when that moment has
     * already gone by (set with 20 minutes to go and an hour's lead). Null once the
     * operation itself has started: too late to be useful.
     */
    fun ringAt(plan: Plan, now: Long): Long? = when {
        now >= plan.operationAt -> null
        else -> maxOf(plan.remindAt, now)
    }

    /**
     * Whether the reminder still applies when it rings: the car is still where it was
     * (no newer drive has ended) and the operation hasn't started.
     */
    fun stillApplies(plan: Plan, latestTripId: Long?, now: Long): Boolean =
        latestTripId == plan.tripId && now < plan.operationAt

    /** "Snow removal here starts at 7:00 PM (in 55 min). Time to move the car." */
    fun text(plan: Plan, now: Long, zone: ZoneId): String {
        val start = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(plan.operationAt), zone)
        val clock = start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        val minutes = ((plan.operationAt - now) / 60_000).coerceAtLeast(0)
        val left = if (minutes >= 90) Words.get("lg_snow_about_hours", (minutes + 30) / 60) else "$minutes min"
        return Words.get("lg_snow_text", clock, left)
    }

    /** One line for the card once a reminder is set. */
    fun summary(plan: Plan, zone: ZoneId, today: LocalDate): String {
        val start = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(plan.operationAt), zone)
        val day = when (start.toLocalDate()) {
            today -> Words.get("lg_today_lower")
            today.plusDays(1) -> Words.get("lg_tomorrow_lower")
            else -> start.format(DateTimeFormatter.ofPattern("EEEE"))
        }
        val lead = if (plan.leadMinutes >= 60) "${plan.leadMinutes / 60} h" else "${plan.leadMinutes} min"
        return Words.get("lg_snow_summary", day, start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)), lead)
    }
}
