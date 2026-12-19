package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.TripPurpose
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/**
 * The user's usual work days and hours, for marking drives Business or Personal by
 * themselves. [startMinute] and [endMinute] are minutes after midnight, local time.
 */
data class WorkHours(
    val enabled: Boolean = false,
    val days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    val startMinute: Int = 7 * 60,
    val endMinute: Int = 18 * 60,
)

/**
 * Work-hours autopilot: a drive that starts inside the work hours is pre-marked Business,
 * any other drive Personal, so the tax logbook fills itself in. It never overrides a choice
 * the user made, and does nothing while switched off. Pure Kotlin so it can be tested.
 */
object WorkHoursRule {

    /**
     * Whether [timeMillis] falls in the work hours, by the clock where the phone is ([zone]).
     * A shift that ends before it starts (22:00 to 06:00) runs overnight: it belongs to the
     * work day it started on, so Friday's night shift covers early Saturday morning.
     * The same start and end time means the whole work day.
     */
    fun isWorkTime(hours: WorkHours, timeMillis: Long, zone: ZoneId): Boolean {
        val local = Instant.ofEpochMilli(timeMillis).atZone(zone)
        val minute = local.hour * 60 + local.minute
        val today = local.dayOfWeek
        return when {
            hours.startMinute == hours.endMinute -> today in hours.days
            hours.startMinute < hours.endMinute -> today in hours.days && minute >= hours.startMinute && minute < hours.endMinute
            else -> (today in hours.days && minute >= hours.startMinute) || (today.minus(1) in hours.days && minute < hours.endMinute)
        }
    }

    /** The purpose to pre-mark a drive with, or null to leave it as it is. */
    fun purposeFor(hours: WorkHours, startMillis: Long, zone: ZoneId, current: TripPurpose?): TripPurpose? {
        if (!hours.enabled || current != null) return null
        return if (isWorkTime(hours, startMillis, zone)) TripPurpose.BUSINESS else TripPurpose.PERSONAL
    }

    /** "07:00" style, for the settings rows. */
    fun formatMinute(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

    /** "Mon to Fri", "Mon, Wed, Sat", "Every day" or "No days". */
    fun describeDays(days: Set<DayOfWeek>, words: Words): String {
        val sorted = days.sortedBy { it.value }
        // "Mon" in English, "lun." in French.
        fun short(day: DayOfWeek) = day.getDisplayName(java.time.format.TextStyle.SHORT, words.locale)
        return when {
            sorted.isEmpty() -> words.get(R.string.drv_work_no_days)
            sorted.size == 7 -> words.get(R.string.drv_work_every_day)
            sorted.size >= 3 && sorted.last().value - sorted.first().value == sorted.size - 1 ->
                words.get(R.string.drv_work_day_range, short(sorted.first()), short(sorted.last()))
            else -> sorted.joinToString(", ") { short(it) }
        }
    }

    fun encodeDays(days: Set<DayOfWeek>): String = days.map { it.value }.sorted().joinToString(",")

    fun decodeDays(text: String?): Set<DayOfWeek>? =
        text?.split(',')?.mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in 1..7 }?.let(DayOfWeek::of) }?.toSet()
}
