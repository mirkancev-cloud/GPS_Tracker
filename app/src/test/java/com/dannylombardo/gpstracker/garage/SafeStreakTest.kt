package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.SafeStreak.DayState.FORGIVEN
import com.dannylombardo.gpstracker.garage.SafeStreak.DayState.ROUGH
import com.dannylombardo.gpstracker.garage.SafeStreak.DayState.SMOOTH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SafeStreakTest {
    private val zone = ZoneId.of("America/Toronto")

    // December 2026: Monday the 7th, Monday the 14th, Sunday the 20th.
    private fun dec(day: Int) = LocalDate.of(2026, 12, day)

    private val smooth = SafeStreak.SMOOTH_SCORE
    private val rough = SafeStreak.SMOOTH_SCORE - 1

    private fun judge(vararg days: Pair<LocalDate, Int>, today: LocalDate = dec(20)) =
        SafeStreak.judge(days.toMap(), today)

    @Test
    fun smoothDaysInARowBuildTheStreak() {
        val s = judge(dec(14) to 95, dec(15) to smooth, dec(16) to 100)
        assertEquals(3, s.current)
        assertEquals(3, s.best)
        assertEquals(listOf(SMOOTH, SMOOTH, SMOOTH), s.days.map { it.state })
    }

    @Test
    fun daysWithoutDrivingNeitherBreakNorExtend() {
        // Monday, then nothing until Friday: still two in a row.
        val s = judge(dec(14) to 90, dec(18) to 90)
        assertEquals(2, s.current)
        assertEquals(2, s.days.size)
    }

    @Test
    fun streakStaysAliveWhileYouDontDrive() {
        // The last drive was weeks ago; not driving since doesn't end the streak.
        val s = judge(dec(1) to 90, dec(2) to 90, today = dec(20))
        assertEquals(2, s.current)
    }

    @Test
    fun theFreezeForgivesOneRoughDayAWeek() {
        val s = judge(dec(14) to 90, dec(15) to 50, dec(16) to 90)
        assertEquals(listOf(SMOOTH, FORGIVEN, SMOOTH), s.days.map { it.state })
        // The forgiven day doesn't count, but doesn't break the run either.
        assertEquals(2, s.current)
        assertFalse(s.freezeLeftThisWeek)
    }

    @Test
    fun aSecondRoughDayInTheSameWeekBreaksIt() {
        val s = judge(dec(14) to 90, dec(15) to 50, dec(16) to 90, dec(20) to 60)
        assertEquals(listOf(SMOOTH, FORGIVEN, SMOOTH, ROUGH), s.days.map { it.state })
        assertEquals(0, s.current)
        assertEquals(2, s.best)
    }

    @Test
    fun eachCalendarWeekGetsItsOwnFreeze() {
        // Rough on Sunday the 13th, then rough again on Monday the 14th: different weeks, both forgiven.
        val s = judge(dec(12) to 90, dec(13) to 50, dec(14) to 50, dec(15) to 90, today = dec(15))
        assertEquals(listOf(SMOOTH, FORGIVEN, FORGIVEN, SMOOTH), s.days.map { it.state })
        assertEquals(2, s.current)
        assertFalse(s.freezeLeftThisWeek)
    }

    @Test
    fun weekRunsMondayToSunday() {
        // Rough Monday the 14th and rough Sunday the 20th are the same week: the second breaks it.
        val s = judge(dec(13) to 90, dec(14) to 50, dec(17) to 90, dec(20) to 50)
        assertEquals(listOf(SMOOTH, FORGIVEN, SMOOTH, ROUGH), s.days.map { it.state })
        assertEquals(0, s.current)
    }

    @Test
    fun freezeIsNotWastedWithNoStreakToProtect() {
        // A rough day at zero is just rough; the freeze is still there for later that week.
        val s = judge(dec(14) to 50, dec(15) to 90, dec(16) to 40, dec(17) to 90)
        assertEquals(listOf(ROUGH, SMOOTH, FORGIVEN, SMOOTH), s.days.map { it.state })
        assertEquals(2, s.current)
    }

    @Test
    fun freezeLeftOnlyCountsTheCurrentWeek() {
        val s = judge(dec(7) to 90, dec(8) to 50, dec(9) to 90, today = dec(17))
        assertTrue(s.freezeLeftThisWeek)
        assertEquals(2, s.current)
    }

    @Test
    fun bestRemembersAnEarlierLongerRun() {
        val s = judge(dec(1) to 90, dec(2) to 90, dec(3) to 90, dec(4) to 90, dec(5) to 50, dec(6) to 50, dec(7) to 90)
        assertEquals(4, s.best)
        assertEquals(1, s.current)
        // The 5th used the week's freeze; the 6th (Sunday, same week) broke the run.
        assertEquals(listOf(SMOOTH, SMOOTH, SMOOTH, SMOOTH, FORGIVEN, ROUGH, SMOOTH), s.days.map { it.state })
    }

    @Test
    fun theThresholdItselfIsSmooth() {
        assertEquals(SMOOTH, judge(dec(14) to smooth).days.single().state)
        assertEquals(ROUGH, judge(dec(14) to rough).days.single().state)
    }

    @Test
    fun noDrivingAtAllIsZero() {
        val s = judge()
        assertEquals(0, s.current)
        assertEquals(0, s.best)
        assertTrue(s.freezeLeftThisWeek)
    }

    @Test
    fun weekStripShowsOnlyThisWeek() {
        val s = judge(dec(13) to 90, dec(14) to 90, dec(20) to 90, today = dec(20))
        assertEquals(listOf(dec(14), dec(20)), s.week(dec(17)).map { it.date })
    }

    // From real drives.

    private fun at(date: LocalDate, hour: Int, minute: Int = 0, z: ZoneId = zone) =
        LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, minute).atZone(z).toInstant().toEpochMilli()

    private var nextId = 1L

    private fun drive(start: Long, score: Int?, isMine: Boolean? = true, notMyCar: Boolean = false, deletedAt: Long? = null, finished: Boolean = true): Pair<Trip, DriveInsight?> {
        val id = nextId++
        val trip = Trip(
            id = id, startTime = start, endTime = if (finished) start + 1_200_000 else null, distanceMeters = 12_000.0,
            isMine = isMine, notMyCar = notMyCar, deletedAt = deletedAt,
        )
        return trip to score?.let { DriveInsight(tripId = id, version = DriveAnalysis.VERSION, score = it) }
    }

    private fun of(vararg drives: Pair<Trip, DriveInsight?>, today: LocalDate = dec(20), z: ZoneId = zone) =
        SafeStreak.of(drives.map { it.first }, drives.mapNotNull { it.second }.associateBy { it.tripId }, z, today)

    @Test
    fun everyDriveThatDayHasToBeSmooth() {
        val s = of(drive(at(dec(14), 8), 95), drive(at(dec(14), 17), 70))
        assertEquals(ROUGH, s.days.single().state)
        assertEquals(70, s.days.single().lowestScore)
    }

    @Test
    fun onlyYourOwnFinishedScoredDrivesAreJudged() {
        val s = of(
            drive(at(dec(14), 8), 90),
            drive(at(dec(14), 9), 10, isMine = false), // someone else drove
            drive(at(dec(14), 10), 10, notMyCar = true), // not in your car
            drive(at(dec(14), 11), 10, deletedAt = 1L), // in Recently deleted
            drive(at(dec(14), 12), 10, finished = false), // still going
            drive(at(dec(14), 13), null), // too short to score
            drive(at(dec(15), 8), null), // a day with only an unscored hop is like no driving
        )
        assertEquals(listOf(dec(14)), s.days.map { it.date })
        assertEquals(SMOOTH, s.days.single().state)
        assertEquals(1, s.current)
    }

    @Test
    fun aLateDriveCountsForItsOwnLocalDate() {
        // 11:30 PM in Toronto on Sunday the 13th is already Monday in UTC. It belongs to Sunday,
        // so its rough score uses the week of the 7th's freeze, not the week of the 14th's.
        val s = of(drive(at(dec(12), 9), 90), drive(at(dec(13), 23, 30), 50), today = dec(14))
        assertEquals(listOf(dec(12), dec(13)), s.days.map { it.date })
        assertEquals(FORGIVEN, s.days.last().state)
        assertTrue(s.freezeLeftThisWeek)
        // Judged in UTC instead, the same drive lands on Monday the 14th and takes that week's freeze.
        val utc = SafeStreak.of(
            listOf(drive(at(dec(12), 9), 90).first.copy(id = 100), drive(at(dec(13), 23, 30), 50).first.copy(id = 101)),
            mapOf(100L to DriveInsight(100, 1, score = 90), 101L to DriveInsight(101, 1, score = 50)),
            ZoneId.of("UTC"),
            dec(14),
        )
        assertEquals(dec(14), utc.days.last().date)
        assertFalse(utc.freezeLeftThisWeek)
    }

    @Test
    fun drivesAfterTodayAreIgnored() {
        val s = of(drive(at(dec(14), 8), 90), drive(at(dec(25), 8), 10), today = dec(17))
        assertEquals(1, s.current)
        assertEquals(1, s.days.size)
    }
}
