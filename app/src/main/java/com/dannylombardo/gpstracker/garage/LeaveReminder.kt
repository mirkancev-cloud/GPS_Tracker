package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Works out when you usually leave on a regular route (home to work on weekdays, say), so an
 * optional reminder can say "about time to leave" with the usual travel time. Pure Kotlin so
 * it can be tested; [LeaveReminderAlarm] sets the alarm.
 */
object LeaveReminder {
    /** At least this many drives on the route at around the same time of day. */
    const val MIN_DRIVES = 4

    /** Leaving times this close to the usual one count as "the usual time". */
    const val WINDOW_MINUTES = 30

    /** The reminder comes this long before the usual leaving time. */
    const val LEAD_MINUTES = 10

    /** A drive on these days must have happened at least twice for the day to count. */
    private const val MIN_PER_DAY = 2

    data class Habit(
        val route: RouteRecords.Route,
        /** The usual leaving time, minutes after midnight. */
        val minuteOfDay: Int,
        val days: Set<DayOfWeek>,
        val usualMillis: Long,
    )

    /**
     * The strongest leaving habit across [routes]: the route with the most drives that set
     * off within [WINDOW_MINUTES] of the same time of day, or null if nothing is regular enough.
     */
    fun habit(routes: List<RouteRecords.Route>, zone: ZoneId): Habit? =
        routes.mapNotNull { habitOf(it, zone) }.maxByOrNull { it.second }?.first

    private fun habitOf(route: RouteRecords.Route, zone: ZoneId): Pair<Habit, Int>? {
        val departures = route.legs.map { Instant.ofEpochMilli(it.startTime).atZone(zone) }
        val minutes = departures.map { it.hour * 60 + it.minute }
        val usual = RouteRecords.median(minutes.map { it.toLong() }).toInt()
        val onTime = departures.filter { abs(it.hour * 60 + it.minute - usual) <= WINDOW_MINUTES }
        if (onTime.size < MIN_DRIVES) return null
        val days = onTime.groupingBy { it.dayOfWeek }.eachCount().filterValues { it >= MIN_PER_DAY }.keys
        if (days.isEmpty()) return null
        return Habit(route, usual, days, route.usualMillis) to onTime.size
    }

    /** When the next reminder is due after [now]: [LEAD_MINUTES] before the usual time, on the habit's days. */
    fun nextReminder(now: ZonedDateTime, habit: Habit): ZonedDateTime {
        val remindAt = (habit.minuteOfDay - LEAD_MINUTES).coerceAtLeast(0)
        for (ahead in 0L..7L) {
            val day = now.toLocalDate().plusDays(ahead)
            if (day.dayOfWeek !in habit.days) continue
            val at = day.atStartOfDay(now.zone).plusMinutes(remindAt.toLong())
            if (at.isAfter(now)) return at
        }
        return now.plusDays(7)
    }

    /** Whether a reminder going off at [now] is for today's habit (not a late or stray alarm). */
    fun isDue(now: ZonedDateTime, habit: Habit): Boolean {
        if (now.dayOfWeek !in habit.days) return false
        val minute = now.hour * 60 + now.minute
        return minute >= habit.minuteOfDay - LEAD_MINUTES - 5 && minute <= habit.minuteOfDay + WINDOW_MINUTES
    }

    fun text(destination: String, habit: Habit): String {
        val minutes = (habit.usualMillis / 60_000.0).let { Math.round(it) }
        return Words.get("lg_leave_text", destination, formatMinute(habit.minuteOfDay), minutes)
    }

    fun formatMinute(minute: Int): String = "%d:%02d".format(minute / 60, minute % 60)
}
