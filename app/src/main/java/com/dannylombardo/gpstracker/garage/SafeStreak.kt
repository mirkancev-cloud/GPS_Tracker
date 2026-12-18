package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The safe-driving streak, Duolingo style: how many smooth driving days in a row.
 *
 * The rules, in full:
 * - Only your own drives count: finished, not in Recently deleted, and counting as yours
 *   ([Trip.countsAsMine]). A drive belongs to the local date it started on, in the phone's
 *   time zone, so a drive at 11:30 PM counts for that evening, not the next day.
 * - Only drives with a score are judged. Drives under 1 km or with too little GPS get no
 *   score (see [DriveAnalysis]), so a quick hop to the corner can't make or break a day.
 * - A day is **smooth** when every scored drive that day scores [SMOOTH_SCORE] or more,
 *   and **rough** when any of them scores less.
 * - A day with no scored drives (you didn't drive, or only drove a few hundred metres)
 *   neither breaks nor extends the streak. Taking the bus on Tuesday doesn't cost you.
 * - Each smooth day adds one to the streak.
 * - A rough day ends the streak, unless the week's **freeze** is still unused: one rough
 *   day per Monday-to-Sunday week is forgiven. A forgiven day doesn't add to the streak,
 *   it just doesn't break it. The freeze is only spent when there's a streak to protect,
 *   so a rough day while the streak is already at zero doesn't waste it.
 * - Days after [today] are ignored (a phone clock that jumped ahead shouldn't count).
 */
object SafeStreak {
    /**
     * A smooth drive scores at least this. From [DriveAnalysis.score]: one hard brake on a
     * 10 km drive takes about 16 points off (84 left), two take 31 (69 left), and ten
     * minutes over 120 km/h on a 30 minute drive takes 35. So 80 allows the odd surprise
     * stop or a little night driving, but not a habit of braking late or speeding.
     */
    const val SMOOTH_SCORE = 80

    enum class DayState {
        /** Every scored drive that day was smooth: the streak grew. */
        SMOOTH,

        /** A rough day the week's freeze covered: the streak held. */
        FORGIVEN,

        /** A rough day that ended the streak (or came while it was already at zero). */
        ROUGH,
    }

    data class Day(val date: LocalDate, val state: DayState, val lowestScore: Int)

    data class Summary(
        /** The streak still going as of today. */
        val current: Int,
        /** The longest streak ever, the current one included. */
        val best: Int,
        /** Whether this week's freeze is still there to forgive a rough day. */
        val freezeLeftThisWeek: Boolean,
        /** Every judged day, oldest first. Days without a scored drive aren't in here. */
        val days: List<Day>,
    ) {
        /** The judged days in the week [today] is in, for a Monday-to-Sunday strip. */
        fun week(today: LocalDate): List<Day> {
            val start = WeeklySummary.weekStartOf(today)
            return days.filter { !it.date.isBefore(start) && !it.date.isAfter(start.plusDays(6)) }
        }
    }

    fun of(trips: List<Trip>, insights: Map<Long, DriveInsight>, zone: ZoneId, today: LocalDate): Summary {
        // The lowest score each day, which decides whether every drive that day was smooth.
        val lowestByDay = trips
            .filter { it.endTime != null && it.deletedAt == null && it.countsAsMine }
            .mapNotNull { trip -> insights[trip.id]?.score?.let { Instant.ofEpochMilli(trip.startTime).atZone(zone).toLocalDate() to it } }
            .filter { !it.first.isAfter(today) }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, scores) -> scores.min() }
        return judge(lowestByDay, today)
    }

    /** The streak from each driven day's lowest score. Split out so the rules can be tested on dates alone. */
    fun judge(lowestByDay: Map<LocalDate, Int>, today: LocalDate): Summary {
        var run = 0
        var best = 0
        val freezeUsedIn = HashSet<LocalDate>()
        val days = ArrayList<Day>(lowestByDay.size)
        for ((date, lowest) in lowestByDay.toSortedMap()) {
            val week = WeeklySummary.weekStartOf(date)
            val state = when {
                lowest >= SMOOTH_SCORE -> DayState.SMOOTH
                run > 0 && week !in freezeUsedIn -> DayState.FORGIVEN
                else -> DayState.ROUGH
            }
            when (state) {
                DayState.SMOOTH -> {
                    run++
                    best = maxOf(best, run)
                }
                DayState.FORGIVEN -> freezeUsedIn += week
                DayState.ROUGH -> run = 0
            }
            days += Day(date, state, lowest)
        }
        return Summary(
            current = run,
            best = best,
            freezeLeftThisWeek = WeeklySummary.weekStartOf(today) !in freezeUsedIn,
            days = days,
        )
    }
}
