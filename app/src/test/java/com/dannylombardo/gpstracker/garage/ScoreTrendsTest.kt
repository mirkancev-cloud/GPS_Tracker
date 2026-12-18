package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

class ScoreTrendsTest {
    private val zone = ZoneId.of("America/Toronto")

    // Thursday, December 17, 2026. Its week started Monday the 14th.
    private val today = LocalDate.of(2026, 12, 17)

    private fun at(date: LocalDate, hour: Int = 9) = LocalDateTime.of(date, java.time.LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    private fun drive(
        id: Long,
        date: LocalDate,
        score: Int?,
        km: Double = 10.0,
        brakes: Int = 0,
        accels: Int = 0,
        over120: Long = 0,
        night: Long = 0,
        minutes: Long = 30,
        isMine: Boolean? = true,
        deletedAt: Long? = null,
    ): Pair<Trip, DriveInsight> {
        val start = at(date)
        val trip = Trip(id = id, startTime = start, endTime = start + minutes * 60_000, distanceMeters = km * 1000, isMine = isMine, carId = 1, deletedAt = deletedAt)
        val insight = DriveInsight(tripId = id, version = DriveAnalysis.VERSION, score = score, hardBrakes = brakes, hardAccels = accels, secondsOver120 = over120, nightMillis = night)
        return trip to insight
    }

    private fun scored(vararg drives: Pair<Trip, DriveInsight>) =
        ScoreTrends.scored(drives.map { it.first }, drives.associate { it.first.id to it.second })

    @Test
    fun penaltiesAddUpToTheRealScore() {
        // The split must never drift from DriveAnalysis.score's own maths.
        val cases = listOf(
            listOf(10_000.0, 1_800_000.0, 1.0, 0.0, 0.0, 0.0),
            listOf(10_000.0, 1_800_000.0, 2.0, 3.0, 120.0, 600_000.0),
            listOf(3_000.0, 600_000.0, 5.0, 5.0, 0.0, 0.0), // hits the 40 point event cap
            listOf(80_000.0, 3_000_000.0, 0.0, 1.0, 1_500.0, 1_000_000.0), // hits the speed cap
            listOf(500.0, 120_000.0, 0.0, 1.0, 0.0, 0.0), // under 1 km counts as 1 km
        )
        for (c in cases) {
            val p = ScoreTrends.penalties(c[0], c[1].toLong(), c[2].toInt(), c[3].toInt(), c[4].toLong(), c[5].toLong())
            val score = DriveAnalysis.score(c[0], c[1].toLong(), c[2].toInt(), c[3].toInt(), c[4].toLong(), c[5].toLong())
            assertEquals("case $c", score, (100 - p.total).roundToInt().coerceIn(0, 100))
        }
    }

    @Test
    fun brakesWeighMoreThanLaunchesInTheSplit() {
        val p = ScoreTrends.penalties(100_000.0, 3_600_000, 1, 1, 0, 0)
        assertEquals(1.3, p.braking / p.launches, 1e-9)
        assertEquals(0.0, p.speed, 1e-9)
        assertEquals(0.0, p.night, 1e-9)
    }

    @Test
    fun weeklyCoversEightWeeksOldestFirstWithGaps() {
        val s = scored(
            drive(1, today, 90), // this week
            drive(2, today.minusWeeks(2), 70),
            drive(3, today.minusWeeks(7), 60), // first week shown
            drive(4, today.minusWeeks(8), 10), // too old to show
        )
        val weeks = ScoreTrends.weekly(s, today, zone)
        assertEquals(8, weeks.size)
        assertEquals(LocalDate.of(2026, 10, 26), weeks.first().weekStart)
        assertEquals(LocalDate.of(2026, 12, 14), weeks.last().weekStart)
        assertEquals(listOf(60, null, null, null, null, 70, null, 90), weeks.map { it.average })
        assertEquals(listOf(1, 0, 0, 0, 0, 1, 0, 1), weeks.map { it.drives })
        assertEquals(30, ScoreTrends.change(weeks))
    }

    @Test
    fun weekAverageIsWeightedByDistance() {
        val s = scored(drive(1, today, 100, km = 30.0), drive(2, today, 60, km = 10.0))
        assertEquals(90, ScoreTrends.weekly(s, today, zone).last().average)
    }

    @Test
    fun sundayNightAndMondayMorningLandInDifferentWeeks() {
        val sunday = LocalDate.of(2026, 12, 13)
        val late = Trip(id = 1, startTime = at(sunday, 23), endTime = at(sunday, 23) + 600_000, distanceMeters = 5_000.0, isMine = true)
        val early = Trip(id = 2, startTime = at(today.minusDays(3), 6), endTime = at(today.minusDays(3), 6) + 600_000, distanceMeters = 5_000.0, isMine = true)
        val insights = mapOf(1L to DriveInsight(1, 1, score = 50), 2L to DriveInsight(2, 1, score = 100))
        val weeks = ScoreTrends.weekly(ScoreTrends.scored(listOf(late, early), insights), today, zone)
        assertEquals(50, weeks[6].average)
        assertEquals(100, weeks[7].average)
    }

    @Test
    fun onlyYourOwnScoredDrivesCount() {
        val s = scored(
            drive(1, today, 90),
            drive(2, today, 10, isMine = false), // someone else drove
            drive(3, today, 10, deletedAt = 1L), // in Recently deleted
            drive(4, today, null), // too short to score
        )
        assertEquals(listOf(1L), s.map { it.trip.id })
        assertNull(ScoreTrends.change(ScoreTrends.weekly(s, today, zone)))
    }

    @Test
    fun tipPicksBrakingWhenThatCostsMost() {
        val recent = ScoreTrends.recent(scored(drive(1, today, 69, brakes = 2), drive(2, today.minusDays(3), 84, brakes = 1)), today, zone)
        val tip = ScoreTrends.tip(recent)!!
        assertEquals(ScoreTrends.Weakness.BRAKING, tip.weakness)
        assertTrue(tip.detail, tip.detail.startsWith("3 hard brakes in your last 20 km"))
    }

    @Test
    fun tipPicksLaunchesSpeedOrNight() {
        val launches = ScoreTrends.tip(scored(drive(1, today, 76, accels = 2)))!!
        assertEquals(ScoreTrends.Weakness.LAUNCHES, launches.weakness)
        assertTrue(launches.detail.startsWith("2 hard launches"))

        // Ten minutes of a thirty-minute drive over 120 km/h.
        val speed = ScoreTrends.tip(scored(drive(1, today, 65, brakes = 1, over120 = 600)))!!
        assertEquals(ScoreTrends.Weakness.SPEED, speed.weakness)
        assertTrue(speed.detail.startsWith("10 min over 120 km/h"))

        val night = ScoreTrends.tip(scored(drive(1, today, 92, night = 30 * 60_000)))!!
        assertEquals(ScoreTrends.Weakness.NIGHT, night.weakness)
        assertEquals(8.0, night.pointsLost, 1e-9)
    }

    @Test
    fun smoothDrivingGetsKeepItUp() {
        val tip = ScoreTrends.tip(scored(drive(1, today, 100, km = 200.0, brakes = 1)))!!
        assertNull(tip.weakness)
        assertEquals("Keep it up", tip.title)
    }

    @Test
    fun noScoredDrivesMeansNoTip() {
        assertNull(ScoreTrends.tip(emptyList()))
    }

    @Test
    fun recentFallsBackToTheLastDrivesWhenTheMonthWasQuiet() {
        val old = (1..15L).map { drive(it, today.minusDays(40 + it), 80) }.toTypedArray()
        val recent = ScoreTrends.recent(scored(*old), today, zone)
        assertEquals(ScoreTrends.FALLBACK_DRIVES, recent.size)
        assertEquals(1L, recent.first().trip.id) // newest first
        // Inside the window, only the window counts.
        val mixed = scored(drive(1, today.minusDays(27), 80), drive(2, today.minusDays(28), 80))
        assertEquals(listOf(1L), ScoreTrends.recent(mixed, today, zone).map { it.trip.id })
    }
}
