package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

class RouteRecordsTest {
    private val zone = ZoneId.of("America/Toronto")
    private val metersPerDegreeLat = 111_195.0
    private var nextId = 1L
    private val minute = 60_000L

    // December 2026: the 14th is a Monday.
    private fun at(day: Int, hour: Int, min: Int) = LocalDateTime.of(2026, 12, day, hour, min).atZone(zone).toInstant().toEpochMilli()

    private fun leg(fromNorth: Double, toNorth: Double, minutes: Long, start: Long = nextId * 86_400_000L) =
        RouteRecords.Leg(nextId++, 45.0 + fromNorth / metersPerDegreeLat, -75.0, 45.0 + toNorth / metersPerDegreeLat, -75.0, start, minutes * minute, 12_000.0)

    private fun toWork(minutes: Long, start: Long = nextId * 86_400_000L, wobble: Double = 0.0) = leg(wobble, 12_000.0 + wobble, minutes, start)

    @Test
    fun aRouteNeedsThreeDrivesBetweenTheSamePlaces() {
        assertTrue(RouteRecords.routes(listOf(toWork(25), toWork(27))).isEmpty())
        val routes = RouteRecords.routes(listOf(toWork(25, wobble = 80.0), toWork(31, wobble = -90.0), toWork(22), leg(0.0, -5_000.0, 10)))
        assertEquals(1, routes.size)
        assertEquals(3, routes.single().count)
        assertEquals(25 * minute, routes.single().usualMillis)
        assertEquals(22 * minute, routes.single().shortest.durationMillis)
    }

    @Test
    fun theWayBackIsItsOwnRouteAndLoopsAreNotRoutes() {
        val there = List(3) { toWork(25) }
        val back = List(3) { leg(12_000.0, 0.0, 30) }
        val loops = List(4) { leg(0.0, 50.0, 40) }
        val routes = RouteRecords.routes(there + back + loops)
        assertEquals(2, routes.size)
    }

    @Test
    fun comparesADriveWithUsualInNeutralWords() {
        val legs = listOf(toWork(25), toWork(26), toWork(24), toWork(33), toWork(19))
        val routes = RouteRecords.routes(legs)
        val slow = RouteRecords.forTrip(routes, 4)!!
        assertEquals("8 min longer than usual", slow.text)
        assertFalse(slow.isShortest)
        val quick = RouteRecords.forTrip(routes, 5)!!
        assertEquals("6 min shorter than usual", quick.text)
        assertTrue(quick.isShortest)
        assertEquals("About the usual time", RouteRecords.forTrip(routes, 2)!!.text)
        // Nothing in the wording rewards going faster.
        listOf(slow.text, quick.text).forEach { text -> assertFalse(Regex("fast|record|beat|quick", RegexOption.IGNORE_CASE).containsMatchIn(text)) }
        assertNull(RouteRecords.forTrip(routes, 99))
    }

    @Test
    fun findsAWeekdayLeavingHabit() {
        // Mon to Fri of one week at about 8:10, plus Monday and Tuesday of the next.
        val mornings = listOf(14 to 8, 15 to 12, 16 to 5, 17 to 15, 18 to 10, 21 to 9, 22 to 11).map { (day, min) -> toWork(25, at(day, 8, min)) }
        val odd = toWork(25, at(19, 15, 0))
        val habit = LeaveReminder.habit(RouteRecords.routes(mornings + odd), zone)!!
        assertEquals(8 * 60 + 10, habit.minuteOfDay)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), habit.days)
        assertEquals(25 * minute, habit.usualMillis)

        // Sunday evening: the next reminder is Monday at 8:00, ten minutes before.
        val sunday = LocalDateTime.of(2026, 12, 27, 20, 0).atZone(zone)
        val next = LeaveReminder.nextReminder(sunday, habit)
        assertEquals(LocalDateTime.of(2026, 12, 28, 8, 0), next.toLocalDateTime())
        // Monday 8:01: today's has passed, so Tuesday's.
        assertEquals(LocalDateTime.of(2026, 12, 29, 8, 0), LeaveReminder.nextReminder(next.plusMinutes(1), habit).toLocalDateTime())
        assertTrue(LeaveReminder.isDue(next, habit))
        assertFalse(LeaveReminder.isDue(next.plusHours(3), habit))
        assertFalse(LeaveReminder.isDue(next.plusDays(2), habit))
        assertEquals("You usually leave for Work around 8:10. The drive usually takes about 25 min.", LeaveReminder.text("Work", habit))
    }

    @Test
    fun noHabitWhenLeavingTimesAreAllOverTheDay() {
        val legs = listOf(7, 10, 13, 16, 19, 22).mapIndexed { i, hour -> toWork(25, at(14 + i, hour, 0)) }
        assertNull(LeaveReminder.habit(RouteRecords.routes(legs), zone))
    }
}
