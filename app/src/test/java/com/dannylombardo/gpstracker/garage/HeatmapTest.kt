package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.garage.Heatmap.Point
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeatmapTest {
    private val lat0 = 45.6
    private val lon0 = -73.7
    private val perMetreLat = 1 / 111_195.0
    private val perMetreLon = 1 / (111_195.0 * Math.cos(Math.toRadians(lat0)))

    /** A point [north] and [east] metres from the corner of a grid cell (plus a little, to stay off cell edges). */
    private fun at(north: Double, east: Double): Point {
        val grid = Heatmap.Grid(lat0)
        val base = grid.center(grid.x(lon0), grid.y(lat0))
        return Point(base.lat + north * perMetreLat, base.lon + east * perMetreLon)
    }

    /** A straight road heading east for [metres], a fix every [every] metres, [offset] metres north of the baseline. */
    private fun road(metres: Double, every: Double = 20.0, offset: Double = 0.0, from: Double = 0.0) =
        generateSequence(from) { it + every }.takeWhile { it <= from + metres }.map { at(offset, it) }.toList()

    @Test
    fun oneDriveIsOneCoolLine() {
        val r = Heatmap.of(listOf(road(600.0)))
        assertEquals(1, r.drives)
        assertEquals(1, r.busiest)
        assertEquals(listOf(0), r.lines.map { it.level })
        assertEquals(0.6, r.roadKm, 0.031)
        // 600 m of 30 m cells is 21 cells in a row.
        assertEquals(21, r.lines.single().points.size)
        assertFalse(r.isEmpty)
    }

    @Test
    fun theSameRoadGetsHotterWithEveryDrive() {
        // Different sampling (every 20 m and every 55 m) and 5 m of GPS wobble still land on the same cells.
        val r = Heatmap.of(listOf(road(600.0), road(600.0, every = 55.0, offset = 5.0), road(600.0, every = 35.0, offset = -5.0)))
        assertEquals(3, r.drives)
        assertEquals(3, r.busiest)
        assertTrue(r.lines.all { it.level == 1 })
        // The road is still only counted once.
        assertEquals(0.6, r.roadKm, 0.031)
    }

    @Test
    fun drivingBackAlongTheSameRoadIsStillOneDrive() {
        val there = road(300.0)
        val r = Heatmap.of(listOf(there + there.reversed()))
        assertEquals(1, r.busiest)
        assertEquals(0.3, r.roadKm, 0.031)
    }

    @Test
    fun aSharedStretchIsHotterThanTheBranches() {
        // Both drives share the first 300 m; one turns north after it, the other carries on east.
        val shared = road(300.0)
        val north = (1..10).map { at(it * 30.0, 300.0) }
        val east = road(300.0, from = 320.0)
        val r = Heatmap.of(listOf(shared + north, shared + east))
        assertEquals(2, r.busiest)
        assertEquals(setOf(0, 1), r.lines.map { it.level }.toSet())
        // Coolest first, so the hot shared part is drawn on top.
        assertEquals(r.lines.map { it.level }.sorted(), r.lines.map { it.level })
        val hotMetres = r.lines.filter { it.level == 1 }.sumOf { (it.points.size - 1) * Heatmap.CELL_M }
        assertEquals(300.0, hotMetres, 31.0)
        assertEquals(0.9, r.roadKm, 0.07)
    }

    @Test
    fun heatLevelsStepUpWithDrives() {
        assertEquals(listOf(0, 1, 1, 2, 2, 3, 3), listOf(1, 2, 4, 5, 14, 15, 400).map(Heatmap::levelOf))
        val fifteen = Heatmap.of(List(15) { road(200.0) })
        assertEquals(15, fifteen.busiest)
        assertTrue(fifteen.lines.all { it.level == 3 })
    }

    @Test
    fun aGpsGapIsNotDrawnAsARoad() {
        // A tunnel: fixes stop for 2 km, then carry on.
        val r = Heatmap.of(listOf(road(200.0) + road(200.0, from = 2_200.0)))
        assertEquals(2, r.lines.size)
        assertEquals(0.4, r.roadKm, 0.031)
        // Fixes 120 m apart (highway speed, slow GPS) are still joined up, cell by cell.
        val sparse = Heatmap.of(listOf(road(600.0, every = 120.0)))
        assertEquals(1, sparse.lines.size)
        assertEquals(21, sparse.lines.single().points.size)
    }

    @Test
    fun cellsAreAlwaysNeighbours() {
        val grid = Heatmap.Grid(lat0)
        val cells = Heatmap.cells(listOf(at(0.0, 0.0), at(170.0, 310.0), at(-40.0, 290.0)), grid)
        for (i in 1 until cells.size) {
            assertTrue(Math.abs(Heatmap.xOf(cells[i]) - Heatmap.xOf(cells[i - 1])) <= 1)
            assertTrue(Math.abs(Heatmap.yOf(cells[i]) - Heatmap.yOf(cells[i - 1])) <= 1)
        }
        // Keys keep negative cell numbers intact (west of Greenwich, south of the equator).
        val key = Heatmap.key(-81_234, -5)
        assertEquals(-81_234, Heatmap.xOf(key))
        assertEquals(-5, Heatmap.yOf(key))
    }

    @Test
    fun boundsWrapEverythingAndNothingDrivenIsEmpty() {
        val r = Heatmap.of(listOf(road(600.0), (0..10).map { at(it * 30.0, 0.0) }))
        assertEquals(300.0, (r.north - r.south) / perMetreLat, 1.0)
        assertEquals(600.0, (r.east - r.west) / perMetreLon, 1.0)
        assertTrue(Heatmap.of(emptyList()).isEmpty)
        // Sitting in a parking spot isn't a road.
        assertTrue(Heatmap.of(listOf(List(50) { at(1.0, 1.0) })).isEmpty)
        assertEquals(1, Heatmap.of(listOf(List(50) { at(1.0, 1.0) })).drives)
    }

    @Test
    fun sharePictureKeepsTheMapsProportions() {
        val r = Heatmap.of(listOf(road(600.0), (0..10).map { at(it * 30.0, 0.0) }))
        val (left, bottom) = Heatmap.project(Point(r.south, r.west), r, 1000f, 1000f, 100f)
        val (right, top) = Heatmap.project(Point(r.north, r.east), r, 1000f, 1000f, 100f)
        // 600 m wide fills the 800 px between the margins; 300 m tall takes half as much, centred.
        assertEquals(100f, left, 1f)
        assertEquals(900f, right, 1f)
        assertEquals(400f, bottom - top, 3f)
        assertEquals(500f, (bottom + top) / 2, 1f)
    }

    @Test
    fun periodsLookBackTheRightDistance() {
        val now = 1_800_000_000_000
        assertEquals(now - 30L * 86_400_000, Heatmap.Period.MONTH.since(now))
        assertEquals(now - 365L * 86_400_000, Heatmap.Period.YEAR.since(now))
        assertNull(Heatmap.Period.ALL.since(now))
        assertEquals(listOf("30 days", "3 months", "Year", "All time"), Heatmap.Period.entries.map { it.label })
    }
}
