package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedLimitsTest {
    private val en = TestWords.english
    private val metersPerDegreeLat = 111_195.0

    private fun lat(northMeters: Double) = 45.0 + northMeters / metersPerDegreeLat

    /** A drive due north at [kmh], one point every 5 s. */
    private fun drive(kmh: Double, points: Int, startNorth: Double = 0.0, startSeconds: Long = 0) = (0 until points).map { i ->
        Fix(lat(startNorth + i * kmh / 3.6 * 5), -75.0, (startSeconds + i * 5) * 1000, 5f, (kmh / 3.6).toFloat())
    }

    /** A straight road due north from [from] to [to] metres, [eastMeters] to the side. */
    private fun road(limit: Double, from: Double, to: Double, eastMeters: Double = 0.0) =
        SpeedLimits.Road(limit, listOf(lat(from) to -75.0 + eastMeters / 78_600.0, lat(to) to -75.0 + eastMeters / 78_600.0))

    @Test
    fun readsPostedLimits() {
        assertEquals(50.0, SpeedLimits.parseLimit("50")!!, 0.0)
        assertEquals(90.0, SpeedLimits.parseLimit(" 90 km/h ")!!, 0.0)
        assertEquals(48.28, SpeedLimits.parseLimit("30 mph")!!, 0.01)
        for (odd in listOf("signals", "none", "walk", "CA:urban", "", null, "999", "0")) assertNull(SpeedLimits.parseLimit(odd))
    }

    @Test
    fun aSmallMarginIsAllowedBeforeItCountsAsOver() {
        assertFalse(SpeedLimits.isOver((57 / 3.6).toFloat(), 50.0))
        assertTrue(SpeedLimits.isOver((60 / 3.6).toFloat(), 50.0))
    }

    @Test
    fun addsUpTimeOverTheLimit() {
        // 60 s at 50 in a 50 zone, then 60 s at 75 in the same zone.
        val calm = drive(50.0, 13)
        val quick = drive(75.0, 13, startNorth = 13 * 50 / 3.6 * 5, startSeconds = 65)
        val result = SpeedLimits.measure(calm + quick, listOf(road(50.0, -100.0, 5_000.0)))
        assertEquals(60_000L, result.overMillis)
        assertEquals(125_000L, result.totalMillis)
        assertEquals(100, result.knownPercent)
        assertEquals("About 1 min over the mapped limits", SpeedLimits.describe(result, en))
    }

    @Test
    fun onlyRoadsTheCarWasOnCount() {
        val route = drive(80.0, 13)
        // A 30 km/h street 60 m to the side must not be picked.
        val result = SpeedLimits.measure(route, listOf(road(30.0, -100.0, 5_000.0, eastMeters = 60.0)))
        assertEquals(0L, result.knownMillis)
        assertEquals("No posted limits are mapped along this drive", SpeedLimits.describe(result, en))
        // With a mapped 90 road underneath, the nearer road wins.
        val both = SpeedLimits.measure(route, listOf(road(30.0, -100.0, 5_000.0, eastMeters = 18.0), road(90.0, -100.0, 5_000.0)))
        assertEquals(0L, both.overMillis)
        assertEquals("Within the mapped limits", SpeedLimits.describe(both, en))
    }

    @Test
    fun partlyMappedDrivesSayHowMuchWasKnown() {
        val route = drive(60.0, 25)
        val result = SpeedLimits.measure(route, listOf(road(70.0, -50.0, 1_000.0)))
        assertTrue(result.knownPercent in 45..55)
    }

    @Test
    fun pausesAreNotCountedAsDriving() {
        val before = drive(80.0, 3)
        val after = drive(80.0, 3, startNorth = 400.0, startSeconds = 600)
        val result = SpeedLimits.measure(before + after, listOf(road(50.0, -100.0, 5_000.0)))
        assertEquals(20_000L, result.totalMillis)
    }

    @Test
    fun parsesOverpassJsonAndSkipsRoadsWithoutAUsableLimit() {
        val json = """{"elements":[
            {"type":"way","id":1,"tags":{"highway":"primary","maxspeed":"70"},"geometry":[{"lat":45.0,"lon":-75.0},{"lat":45.01,"lon":-75.0}]},
            {"type":"way","id":2,"tags":{"highway":"service","maxspeed":"signals"},"geometry":[{"lat":45.0,"lon":-75.0}]},
            {"type":"way","id":3,"tags":{"highway":"residential","maxspeed":"30 mph"}}
        ]}"""
        val roads = SpeedLimits.parse(json)!!
        assertEquals(1, roads.size)
        assertEquals(70.0, roads[0].limitKmh, 0.0)
        assertEquals(2, roads[0].points.size)
        assertNull(SpeedLimits.parse("<html>busy</html>"))
    }

    @Test
    fun theQueryCoversTheRouteWithFewPoints() {
        val route = drive(60.0, 500)
        val thinned = SpeedLimits.thin(route)
        assertTrue(thinned.size <= SpeedLimits.MAX_QUERY_POINTS)
        assertEquals(route.first(), thinned.first())
        assertEquals(route.last(), thinned.last())
        val query = SpeedLimits.query(route)
        assertTrue(query.startsWith("[out:json]"))
        assertTrue(query.contains("way[highway][maxspeed](around:40,45.00000,-75.00000,"))
        assertTrue(query.endsWith("out tags geom;"))
    }

    @Test
    fun failedLookupsWaitInASmallQueue() {
        val day = 24 * 60 * 60_000L
        val now = 100 * day
        var queue = emptyList<Pair<Long, Long>>()
        for (i in 1..25L) queue = SpeedLimitQueue.add(queue, i, now - 1_000 + i)
        assertEquals(StationCheckQueue.MAX_ENTRIES, queue.size)
        queue = SpeedLimitQueue.add(queue, 25, now)
        assertEquals(1, queue.count { it.first == 25L })
        assertTrue(SpeedLimitQueue.prune(listOf(1L to now - 8 * day), now).isEmpty())
        assertEquals(queue, SpeedLimitQueue.decode(SpeedLimitQueue.encode(queue)))
        assertTrue(SpeedLimitQueue.decode(null).isEmpty())
        assertTrue(SpeedLimitQueue.decode("junk;1,x").isEmpty())
    }
}
