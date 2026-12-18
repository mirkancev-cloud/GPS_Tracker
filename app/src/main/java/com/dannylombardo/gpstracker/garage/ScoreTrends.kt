package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * How the driving score is moving week to week, and the one thing that would lift it most.
 *
 * Only your own finished drives that have a score count (see [DriveAnalysis.score]:
 * drives under 1 km or with too little GPS get none).
 */
object ScoreTrends {
    /** How many weeks the trend covers, this week included. */
    const val WEEKS = 8

    /** Recent driving, for the tip, is the last four weeks... */
    const val RECENT_DAYS = 28L

    /** ...or, when nothing was scored in that time, your last few scored drives. */
    const val FALLBACK_DRIVES = 10

    /** Under this many points lost on average, there's nothing worth nagging about. */
    const val GOOD_ENOUGH_PENALTY = 3.0

    /** One Monday-to-Sunday week; [average] is null when no drive was scored that week. */
    data class Week(val weekStart: LocalDate, val average: Int?, val drives: Int)

    /** The four things [DriveAnalysis.score] takes points off for. */
    enum class Weakness { BRAKING, LAUNCHES, SPEED, NIGHT }

    /** Points lost, split by cause. They add up to 100 minus the drive's score (before rounding and the 0 floor). */
    data class Penalties(val braking: Double, val launches: Double, val speed: Double, val night: Double) {
        val total: Double get() = braking + launches + speed + night

        fun of(weakness: Weakness): Double = when (weakness) {
            Weakness.BRAKING -> braking
            Weakness.LAUNCHES -> launches
            Weakness.SPEED -> speed
            Weakness.NIGHT -> night
        }
    }

    data class Tip(
        /** Null when recent driving is already smooth and there's nothing to fix. */
        val weakness: Weakness?,
        val title: String,
        val detail: String,
        /** Average points lost per drive to [weakness], distance-weighted like the score. */
        val pointsLost: Double,
    )

    /** One scored drive. */
    data class Scored(val trip: Trip, val insight: DriveInsight)

    /** Your own finished, scored drives that aren't in Recently deleted. */
    fun scored(trips: List<Trip>, insights: Map<Long, DriveInsight>): List<Scored> =
        trips.filter { it.endTime != null && it.deletedAt == null && it.countsAsMine }
            .mapNotNull { t -> insights[t.id]?.takeIf { it.score != null }?.let { Scored(t, it) } }

    /**
     * The last [WEEKS] weeks, oldest first, ending with the week [today] is in. Each week's
     * average is weighted by distance (the same way the Score page does it), so a long
     * smooth drive counts more than a short hop.
     */
    fun weekly(scored: List<Scored>, today: LocalDate, zone: ZoneId, weeks: Int = WEEKS): List<Week> {
        val thisWeek = WeeklySummary.weekStartOf(today)
        val byWeek = scored.groupBy { WeeklySummary.weekStartOf(dateOf(it.trip, zone)) }
        return (weeks - 1 downTo 0).map { back ->
            val start = thisWeek.minusWeeks(back.toLong())
            val inWeek = byWeek[start].orEmpty()
            Week(start, weightedAverage(inWeek), inWeek.size)
        }
    }

    /** Distance-weighted average score, or null without any distance. */
    fun weightedAverage(list: List<Scored>): Int? {
        val meters = list.sumOf { it.trip.distanceMeters }
        if (list.isEmpty() || meters <= 0) return null
        return (list.sumOf { it.insight.score!! * it.trip.distanceMeters } / meters).roundToInt()
    }

    /**
     * Change from the earliest to the latest week that have a score, in points, or null
     * with fewer than two such weeks.
     */
    fun change(weeks: List<Week>): Int? {
        val withScore = weeks.mapNotNull { it.average }
        return if (withScore.size >= 2) withScore.last() - withScore.first() else null
    }

    /**
     * The same maths as [DriveAnalysis.score], split into what each cause cost. The
     * hard-event penalty is shared between braking and launches in proportion to how much
     * each added (a brake weighs 1.3, a launch 1), so they still add up to the same cap.
     */
    fun penalties(distanceMeters: Double, durationMillis: Long, hardBrakes: Int, hardAccels: Int, secondsOver120: Long, nightMillis: Long): Penalties {
        val duration = durationMillis.coerceAtLeast(1)
        val km = maxOf(distanceMeters / 1000, 1.0)
        val brakeWeight = hardBrakes * 1.3
        val accelWeight = hardAccels.toDouble()
        val eventsPer100Km = (brakeWeight + accelWeight) / km * 100
        val eventPenalty = minOf(40.0, eventsPer100Km * 1.2)
        val events = brakeWeight + accelWeight
        val fastShare = (secondsOver120 * 1000.0 / duration).coerceIn(0.0, 1.0)
        val nightShare = (nightMillis.toDouble() / duration).coerceIn(0.0, 1.0)
        return Penalties(
            braking = if (events > 0) eventPenalty * brakeWeight / events else 0.0,
            launches = if (events > 0) eventPenalty * accelWeight / events else 0.0,
            speed = minOf(35.0, fastShare * 150),
            night = nightShare * 8,
        )
    }

    fun penalties(d: Scored): Penalties {
        val t = d.trip
        val i = d.insight
        return penalties(t.distanceMeters, (t.endTime ?: t.startTime) - t.startTime, i.hardBrakes, i.hardAccels, i.secondsOver120, i.nightMillis)
    }

    /** The drives the tip looks at: the last [RECENT_DAYS] days, or the last few scored drives. */
    fun recent(scored: List<Scored>, today: LocalDate, zone: ZoneId): List<Scored> {
        val from = today.minusDays(RECENT_DAYS - 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val inWindow = scored.filter { it.trip.startTime >= from }
        return inWindow.ifEmpty { scored.sortedByDescending { it.trip.startTime }.take(FALLBACK_DRIVES) }
    }

    /**
     * One concrete tip from the part of recent driving that cost the most points, or null
     * with no scored drives at all. Night driving only wins when nothing else costs more,
     * and the tip says so gently, since driving at night is often not a choice.
     */
    fun tip(recent: List<Scored>): Tip? {
        val meters = recent.sumOf { it.trip.distanceMeters }
        if (recent.isEmpty() || meters <= 0) return null
        // Weighted by distance, like the score itself.
        fun avg(pick: (Penalties) -> Double) = recent.sumOf { pick(penalties(it)) * it.trip.distanceMeters } / meters
        val average = Penalties(avg { it.braking }, avg { it.launches }, avg { it.speed }, avg { it.night })
        if (average.total < GOOD_ENOUGH_PENALTY) {
            return Tip(
                weakness = null,
                title = "Keep it up",
                detail = "Your recent drives are smooth: almost no hard braking or launches and little time over 120 km/h.",
                pointsLost = average.total,
            )
        }
        // Ties go to the earlier cause in this order: braking is the most fixable and the most common.
        val worst = Weakness.entries.maxWith(compareBy<Weakness> { average.of(it) }.thenByDescending { it.ordinal })
        val km = meters / 1000
        val lost = average.of(worst)
        val points = "about ${lost.roundToInt().coerceAtLeast(1)} points a drive"
        return when (worst) {
            Weakness.BRAKING -> {
                val n = recent.sumOf { it.insight.hardBrakes }
                Tip(
                    worst,
                    "Brake earlier and softer",
                    "${plural(n, "hard brake")} in your last ${kmText(km)} cost $points. " +
                        "Keep a 3-second gap, look further up the road, and lift off early when lights change.",
                    lost,
                )
            }
            Weakness.LAUNCHES -> {
                val n = recent.sumOf { it.insight.hardAccels }
                Tip(
                    worst,
                    "Roll on the throttle",
                    "${plural(n, "hard launch", "hard launches")} in your last ${kmText(km)} cost $points. " +
                        "Squeeze the pedal over two or three seconds when pulling away; it saves fuel too.",
                    lost,
                )
            }
            Weakness.SPEED -> {
                val minutes = recent.sumOf { it.insight.secondsOver120 } / 60
                Tip(
                    worst,
                    "Ease off on the highway",
                    "$minutes min over 120 km/h in your last ${kmText(km)} cost $points. " +
                        "Setting cruise control at the limit keeps the score up and the fuel bill down.",
                    lost,
                )
            }
            Weakness.NIGHT -> Tip(
                worst,
                "Take extra care at night",
                "Night driving is the only thing costing points ($points). " +
                    "When you can, drive in daylight; when you can't, slow down a little and keep a longer gap.",
                lost,
            )
        }
    }

    private fun dateOf(trip: Trip, zone: ZoneId): LocalDate = Instant.ofEpochMilli(trip.startTime).atZone(zone).toLocalDate()

    private fun plural(n: Int, one: String, many: String = one + "s") = if (n == 1) "1 $one" else "$n $many"

    private fun kmText(km: Double) = if (km >= 10) "${km.roundToInt()} km" else String.format(java.util.Locale.US, "%.1f km", km)
}
