package com.dannylombardo.gpstracker.racing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

class TrackLibraryTest {
    // The real bundled file: unit tests run from the app module's folder.
    private val bundled = TrackLibrary.parse(File("src/main/assets/tracks/quebec.json").readText())

    private fun saved(id: Long, name: String, lat: Double, lon: Double) = RaceTrack(id = id, name = name, lat = lat, lon = lon, bearing = null, createdAt = 0)

    @Test
    fun theBundledFileHasTheFiveTracksAllMarkedToCheck() {
        assertEquals(
            listOf("ICAR Mirabel", "Calabogie Motorsports Park", "Sanair Super Speedway", "Circuit Mont-Tremblant", "Circuit Gilles-Villeneuve"),
            bundled.map { it.name },
        )
        bundled.forEach {
            assertFalse(it.name, it.verified)
            assertTrue(it.name, it.start.lat in 45.0..46.5 && it.start.lon in -77.0..-72.5)
            assertEquals(40.0, it.start.halfWidth, 1e-9)
        }
        assertEquals(5, bundled.map { it.id }.distinct().size)
    }

    @Test
    fun picksTheNearestBundledTrackWithinThreeKm() {
        // On Île Notre-Dame, about 600 m from the line.
        val pick = TrackLibrary.pick(45.5060, -73.5250, emptyList(), bundled) as TrackLibrary.Pick.Bundled
        assertEquals("gilles-villeneuve", pick.entry.id)
        assertEquals(624.0, pick.meters, 30.0)
        // Downtown Montreal is about 4 km away: too far.
        assertNull(TrackLibrary.pick(45.5017, -73.5673, emptyList(), bundled))
        // Vimont, Laval: nowhere near a track.
        assertNull(TrackLibrary.pick(45.6066, -73.7124, emptyList(), bundled))
        assertEquals("mont-tremblant", (TrackLibrary.pick(46.19, -74.61, emptyList(), bundled) as TrackLibrary.Pick.Bundled).entry.id)
    }

    @Test
    fun yourOwnSavedTrackWinsOverABundledOne() {
        val mine = saved(7, "My CGV line", 45.5012, -73.5231)
        val far = saved(8, "Autodrome", 46.9, -71.3)
        val pick = TrackLibrary.pick(45.5006, -73.5228, listOf(far, mine), bundled) as TrackLibrary.Pick.Saved
        assertEquals(7L, pick.track.id)
        // A saved track somewhere else doesn't get in the way.
        assertTrue(TrackLibrary.pick(45.5006, -73.5228, listOf(far), bundled) is TrackLibrary.Pick.Bundled)
    }

    @Test
    fun radiusIsRespected() {
        val entry = bundled.first()
        // 0.02° of latitude is about 2.2 km.
        assertNotNull(TrackLibrary.pick(entry.start.lat + 0.02, entry.start.lon, emptyList(), bundled))
        assertNull(TrackLibrary.pick(entry.start.lat + 0.02, entry.start.lon, emptyList(), bundled, maxMeters = 2_000.0))
        assertNull(TrackLibrary.pick(entry.start.lat + 0.03, entry.start.lon, emptyList(), bundled))
    }

    @Test
    fun aBundledTrackSavesLikeAnyOtherAndTimesALap() {
        val entry = bundled.first { it.id == "icar-mirabel" }
        val track = entry.toTrack(now = 123)
        assertEquals("ICAR Mirabel", track.name)
        assertEquals(40.0, track.halfWidth, 1e-9)
        assertNull(track.bearing)
        assertEquals(123L, track.createdAt)

        // Drive north through the line at 30 m/s, one fix a second: it's crossed half-way between two fixes.
        val gate = Gate(track.lat, track.lon, track.bearing, track.halfWidth)
        val timer = LapTimer(gate)
        val perMetre = 1 / (LocalFrame.EARTH * Math.PI / 180)
        fun fix(t: Double, metresNorth: Double, metresEast: Double = 0.0) =
            Fix(t, track.lat + metresNorth * perMetre, track.lon + metresEast * perMetre / Math.cos(Math.toRadians(track.lat)), 30.0)
        val (when1, bearing) = timer.crossing(gate, fix(10.0, -15.0), fix(11.0, 15.0))!!
        assertEquals(10.5, when1, 1e-6)
        assertEquals(0.0, bearing, 1e-6)
        // 30 m to the side is inside the 40 m gate; 60 m is outside it.
        assertNotNull(timer.crossing(gate, fix(10.0, -15.0, 30.0), fix(11.0, 15.0, 30.0)))
        assertNull(timer.crossing(gate, fix(10.0, -15.0, 60.0), fix(11.0, 15.0, 60.0)))
        // Not reaching the line isn't a crossing.
        assertNull(timer.crossing(gate, fix(10.0, -45.0), fix(11.0, -15.0)))
    }

    @Test
    fun splitsAndBearingsParseWhenPresent() {
        val one = TrackLibrary.parse(
            """{"tracks":[{"id":"x","name":"X","lat":45.0,"lon":-73.0,"bearing":90,"verified":true,
               "splits":[{"lat":45.001,"lon":-73.001,"bearing":180},{"lat":45.002,"lon":-73.002,"bearing":null,"halfWidth":15}]}]}""",
        ).single()
        assertEquals(90.0, one.start.bearing!!, 1e-9)
        assertEquals(25.0, one.start.halfWidth, 1e-9)
        assertTrue(one.verified)
        assertEquals(listOf(180.0, null), one.splits.map { it.bearing })
        assertEquals(15.0, one.splits[1].halfWidth, 1e-9)
        assertEquals(2, RacingCodec.gates(one.toTrack(0).splits).size)
    }

    // ---------- Verified run card ----------

    private fun run(mode: String = "drag", grade: Double? = 0.4, rollout: Boolean = false) = RaceRun(
        id = 1, startedAt = 0, carId = 1, mode = mode, rollout = rollout, metrics = "", trace = "", peakSpeed = 40.0, peakG = 0.6,
        gradePercent = grade, gpsHz = 9.6, speedAccuracy = 0.25, accuracy = 3.24, satellites = 19, accelUsed = true, distance = 400.0, duration = 14.0,
    )

    @Test
    fun runCardLeadsWithTheFigurePeopleQuote() {
        val metrics = listOf(Metric("0-60mph", 5.61), Metric("0-100kmh", 5.83), Metric("60ft", 2.1), Metric("1/4mi", 14.02, 45.0), Metric("custom:Speed:0-130kmh", 9.4), Metric("1/8mi", 9.1))
        val c = RunCardContent.of(run(), metrics, "M2", "Dec 17, 2026", "Excellent", Locale.US)!!
        assertEquals("0-100 km/h", c.figure)
        assertEquals("5.83 s", c.time)
        assertEquals(listOf("0-60 mph" to "5.61 s", "60 ft" to "2.10 s", "1/4 mile" to "14.02 s", "0-130 km/h" to "9.40 s"), c.others)
        assertEquals("M2", c.car)
        assertEquals(
            listOf("Slope" to "+0.4%", "Rollout" to "off", "GPS accuracy" to "±3.2 m", "Speed accuracy" to "±0.9 km/h", "Update rate" to "10 Hz", "Satellites" to "19"),
            c.conditions,
        )

        // The same card in French: decimal commas, and a space before the percent sign.
        val fr = RunCardContent.of(run(), metrics, "M2", "17 déc. 2026", "Excellent", Locale.CANADA_FRENCH)!!
        assertEquals("5,83 s", fr.time)
        assertEquals(listOf("5,61 s", "2,10 s", "14,02 s", "9,40 s"), fr.others.map { it.second })
        assertEquals(listOf("+0,4\u00A0%", "off", "±3,2 m", "±0,9 km/h", "10 Hz", "19"), fr.conditions.map { it.second })
    }

    @Test
    fun runCardForARollOnAndWithGaps() {
        val c = RunCardContent.of(run(mode = "80-120kmh", grade = null, rollout = true), listOf(Metric("0-100kmh", 6.0), Metric("80-120kmh", 4.12)), " ", "today", "Good", Locale.US)!!
        assertEquals("80-120 km/h", c.figure)
        assertEquals("4.12 s", c.time)
        assertNull(c.car)
        assertEquals("not measured", c.conditions[0].second)
        assertEquals("1 ft", c.conditions[1].second)
        assertNull(RunCardContent.of(run(), emptyList(), null, "today", "Good"))
    }
}
