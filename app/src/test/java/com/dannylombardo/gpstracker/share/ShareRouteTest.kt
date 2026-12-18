package com.dannylombardo.gpstracker.share

import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.ui.LatLon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareRouteTest {

    /** About 100 m of latitude. */
    private val step = 100.0 / 111_195.0

    /** A drive heading straight north from a spot in Laval, a point every ~100 m. */
    private fun northbound(meters: Int): List<LatLon> =
        (0..meters / 100).map { LatLon(45.57 + it * step, -73.70) }

    private fun meters(a: LatLon, b: LatLon) = DriveAnalysis.metersBetween(a.latitude, a.longitude, b.latitude, b.longitude)

    @Test
    fun cutsThreeHundredMetresOffEachEnd() {
        val route = northbound(2_000)
        val trimmed = ShareRoute.trimEnds(route)

        assertEquals(300.0, meters(route.first(), trimmed.first()), 1.0)
        assertEquals(300.0, meters(route.last(), trimmed.last()), 1.0)
        assertEquals(1_400.0, ShareRoute.lengthMeters(trimmed), 2.0)
    }

    @Test
    fun cutLandsBetweenFixesWhenTheyAreFarApart() {
        // Two fixes 1 km apart: the cut points are made up along the line between them.
        val route = listOf(LatLon(45.57, -73.70), LatLon(45.57 + 10 * step, -73.70))
        val trimmed = ShareRoute.trimEnds(route)

        assertEquals(2, trimmed.size)
        assertEquals(400.0, ShareRoute.lengthMeters(trimmed), 1.0)
        assertEquals(300.0, meters(route.first(), trimmed.first()), 1.0)
    }

    @Test
    fun shortDrivesShowNoRouteAtAll() {
        // 700 m: only 100 m would be left between the trimmed ends, too little to draw safely.
        assertEquals(emptyList<LatLon>(), ShareRoute.trimEnds(northbound(700)))
        assertEquals(emptyList<LatLon>(), ShareRoute.trimEnds(listOf(LatLon(45.57, -73.70))))
        assertEquals(emptyList<LatLon>(), ShareRoute.trimEnds(emptyList()))
    }

    @Test
    fun keepsTheOriginalPointsInTheMiddle() {
        val route = northbound(2_000)
        val trimmed = ShareRoute.trimEnds(route)
        // Fixes from 400 m to 1600 m are kept as they were.
        assertTrue(trimmed.containsAll(route.subList(4, 17)))
        assertTrue(route.first() !in trimmed && route.last() !in trimmed)
    }

    @Test
    fun projectionFitsTheBoxNorthUpAndCentred() {
        val route = northbound(2_000)
        val points = ShareRoute.project(route, width = 1000f, height = 800f, padding = 50f)

        // Heading north means going up the picture.
        assertTrue(points.first().y > points.last().y)
        // A north-south line fills the height and sits in the middle across.
        assertEquals(750f, points.first().y, 0.5f)
        assertEquals(50f, points.last().y, 0.5f)
        points.forEach { assertEquals(500f, it.x, 0.5f) }
    }

    @Test
    fun projectionKeepsTheRealShape() {
        // A square-ish loop 1 km each way: as wide as it is tall on the picture.
        val lat = 45.57
        val lonStep = 1_000.0 / (111_195.0 * Math.cos(Math.toRadians(lat + 5 * step)))
        val loop = listOf(
            LatLon(lat, -73.70),
            LatLon(lat + 10 * step, -73.70),
            LatLon(lat + 10 * step, -73.70 + lonStep),
            LatLon(lat, -73.70 + lonStep),
        )
        val points = ShareRoute.project(loop, width = 1000f, height = 600f, padding = 0f)
        val width = points.maxOf { it.x } - points.minOf { it.x }
        val height = points.maxOf { it.y } - points.minOf { it.y }

        assertEquals(600f, height, 1f)
        assertEquals(height, width, 6f)
        // Centred across the wider box.
        assertEquals(200f, points.minOf { it.x }, 3f)
    }

    @Test
    fun aSingleSpotSitsInTheMiddle() {
        val points = ShareRoute.project(listOf(LatLon(45.57, -73.70), LatLon(45.57, -73.70)), 400f, 400f, 20f)
        points.forEach {
            assertEquals(200f, it.x, 0.01f)
            assertEquals(200f, it.y, 0.01f)
        }
    }
}
