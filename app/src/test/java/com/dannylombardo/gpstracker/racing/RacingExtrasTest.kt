package com.dannylombardo.gpstracker.racing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Export, compare, the bests board and haptic cues. */
class RacingExtrasTest {
    /** Steady [accel] m/s² from a stop for [seconds], ten points a second. */
    private fun pull(accel: Double, seconds: Double = 12.0): List<TracePoint> =
        (0..(seconds * 10).toInt()).map { i ->
            val t = i / 10.0
            TracePoint(t, accel * t, accel * t * t / 2)
        }

    // ---------- Export ----------

    @Test
    fun runCsvHasTimeSpeedGAndDistance() {
        val csv = RunExport.runCsv(pull(G, 1.0)).lines()
        assertEquals("time_s,speed_kmh,speed_mph,g,distance_m", csv[0])
        assertEquals(13, csv.size) // header, 11 rows, and the empty end after the last newline
        // Half a second in at 1 g: 4.9 m/s, 1.23 m.
        assertEquals("0.50,17.65,10.97,1.000,1.23", csv[6])
        assertEquals("0.00,0.00,0.00,1.000,0.00", csv[1])
    }

    @Test
    fun gpxHasTimePositionAndSpeed() {
        val path = listOf(PathSample(0.0, 45.6, -73.7, 0.0), PathSample(1.5, 45.6001, -73.7002, 12.345))
        val gpx = RunExport.gpx("0-100 <test> & co", listOf(RunExport.Segment("run", 1_797_000_000_000, path)))
        assertTrue(gpx.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\""))
        assertTrue(gpx.contains("<name>0-100 &lt;test&gt; &amp; co</name>"))
        assertTrue(gpx.contains("<trkpt lat=\"45.6001000\" lon=\"-73.7002000\"><time>${java.time.Instant.ofEpochMilli(1_797_000_001_500)}</time><extensions><speed>12.35</speed></extensions></trkpt>"))
        assertEquals(1, Regex("<trkseg>").findAll(gpx).count())
        assertTrue(gpx.trimEnd().endsWith("</gpx>"))
    }

    @Test
    fun pathsRoundTripAndLapPathsBecomeCoordinates() {
        val path = listOf(PathSample(0.0, 45.6, -73.7, 3.2), PathSample(0.2, 45.60001, -73.70002, null))
        assertEquals(path, RunPaths.decode(RunPaths.encode(path)))
        assertEquals(emptyList<PathSample>(), RunPaths.decode(null))
        // 111.19 m north and the same east of the start line.
        val lap = RunPaths.ofLap(listOf(PathPoint(111.19, 111.19, 2.0)), 45.0, -73.0).single()
        assertEquals(45.001, lap.lat, 1e-6)
        assertEquals(-73.0 + 0.001 / Math.cos(Math.toRadians(45.0)), lap.lon, 1e-6)
        // And back: positions one second apart measure out as speed and distance.
        val measured = RunPaths.measured(listOf(PathSample(0.0, 45.0, -73.0), lap.copy(t = 10.0)))
        assertEquals(157.25, measured.last().distance, 0.05)
        assertEquals(15.725, measured.last().speed, 0.01)
        assertEquals(15.725, measured.first().speed, 0.01)
    }

    @Test
    fun runPathStartsAtLaunch() {
        val fixes = listOf(Fix(9.0, 45.0, -73.0, 0.0), Fix(10.0, 45.0, -73.0, 1.0), Fix(11.0, 45.1, -73.0, 5.0))
        val path = RunPaths.ofRun(fixes, 10.0)
        assertEquals(listOf(0.0, 1.0), path.map { it.t })
        assertEquals(5.0, path.last().speed!!, 1e-9)
    }

    @Test
    fun sessionCsvListsLapsThenPoints() {
        val laps = listOf(
            LapRecord(id = 1, sessionId = 1, trackId = 1, number = 1, time = 62.345, sectors = "30.1;32.245", topSpeed = 40.0, minSpeed = 10.0, finishedAt = 0),
            LapRecord(id = 2, sessionId = 1, trackId = 1, number = 2, time = 61.0, sectors = "30", topSpeed = 41.0, minSpeed = 11.0, finishedAt = 0),
        )
        val noPaths = RunExport.sessionCsv(laps, emptyMap()).lines()
        assertEquals("lap,time_s,top_kmh,min_kmh,sector1_s,sector2_s", noPaths[0])
        assertEquals("1,62.345,144.0,36.0,30.100,32.245", noPaths[1])
        assertEquals("2,61.000,147.6,39.6,30.000,", noPaths[2])
        assertEquals(4, noPaths.size)
        val withPath = RunExport.sessionCsv(laps, mapOf(2L to listOf(PathSample(0.0, 45.0, -73.0, 10.0), PathSample(1.0, 45.0001, -73.0, 10.0))))
        assertTrue(withPath.contains("\nlap,time_s,speed_kmh,g,distance_m\n2,0.00,36.00,0.000,0.0\n2,1.00,36.00,0.000,11.1\n"))
    }

    // ---------- Compare ----------

    @Test
    fun compareLinesRunsUpAndGivesTheGapAtTheFinish() {
        val def = Metrics.def("0-100kmh")!!
        val r = RunCompare.compare(listOf(RunCompare.Input(1, "slow", pull(4.0)), RunCompare.Input(2, "quick", pull(5.0))), def)!!
        assertEquals(listOf(2L, 1L), r.series.map { it.runId })
        val quick = r.series[0]
        val slow = r.series[1]
        assertEquals(100 * KMH / 5, quick.seconds, 0.01)
        assertEquals(0.0, quick.gapSeconds, 1e-9)
        assertEquals(0.0, quick.gapMeters, 1e-6)
        assertEquals(100 * KMH / 4 - 100 * KMH / 5, slow.gapSeconds, 0.01)
        // When the quick run finished (5.56 s) it had gone ½·5·t², the slow one ½·4·t².
        val t = 100 * KMH / 5
        assertEquals(0.5 * t * t, slow.gapMeters, 0.1)
        assertEquals(100 * KMH, slow.points.last().speed, 0.01)
        assertEquals(slow.seconds, r.maxSeconds, 1e-9)
    }

    @Test
    fun compareRestartsARollOnAtZero() {
        val def = Metrics.def("80-120kmh")!!
        val r = RunCompare.compare(listOf(RunCompare.Input(1, "a", pull(4.0)), RunCompare.Input(2, "b", pull(3.0, 15.0))), def)!!
        r.series.forEach { s ->
            assertEquals(0.0, s.points.first().t, 1e-9)
            assertEquals(0.0, s.points.first().distance, 1e-9)
            assertEquals(80 * KMH, s.points.first().speed, 0.01)
            assertEquals(s.seconds, s.points.last().t, 1e-9)
        }
        assertEquals(40 * KMH / 4, r.series[0].seconds, 0.01)
    }

    @Test
    fun compareNeedsTwoRunsThatCoverTheFigure() {
        val def = Metrics.def("0-200kmh")!!
        assertNull(RunCompare.compare(listOf(RunCompare.Input(1, "a", pull(5.0)), RunCompare.Input(2, "short", pull(5.0, 5.0))), def))
        assertNull(RunCompare.compare(listOf(RunCompare.Input(1, "a", pull(5.0))), Metrics.def("0-100kmh")!!))
        // A fourth run is ignored: three is the most one chart takes.
        val four = (1..4L).map { RunCompare.Input(it, "r$it", pull(3.0 + it)) }
        assertEquals(3, RunCompare.compare(four, Metrics.def("0-100kmh")!!)!!.series.size)
    }

    // ---------- Bests board ----------

    private val zeroTo100 = Metrics.def("0-100kmh")!!
    private val quarter = Metrics.def("1/4mi")!!

    private fun entry(id: Long, car: Long?, at: Long, s100: Double? = null, sQuarter: Double? = null) = BestsBoard.Entry(
        id, car, at, listOfNotNull(s100?.let { Metric(zeroTo100.id, it) }, sQuarter?.let { Metric(quarter.id, it, 45.0) }),
    )

    @Test
    fun boardIsPerCarWithConsistencyFromTheLastFive() {
        val entries = listOf(
            entry(1, 1, 100, 6.0), entry(2, 1, 200, 5.5, 14.0), entry(3, 1, 300, 5.7),
            entry(4, 2, 400, 4.0), // another car
        )
        val car1 = BestsBoard.board(entries, listOf(zeroTo100, quarter), 1)
        assertEquals(listOf(zeroTo100.id, quarter.id), car1.map { it.def.id })
        assertEquals(2L, car1[0].runId)
        assertEquals(5.5, car1[0].metric.seconds, 1e-9)
        assertEquals(3, car1[0].runs)
        // Spread 0.5 s on a 5.73 s average: 91.
        assertEquals(BestsBoard.Consistency(91, 0.5, 3), car1[0].consistency!!.copy(spread = 0.5))
        assertNull(car1[1].consistency) // one quarter mile isn't enough
        assertEquals(4L, BestsBoard.board(entries, listOf(zeroTo100), null).single().runId)
        assertEquals(emptyList<BestsBoard.Best>(), BestsBoard.board(entries, listOf(zeroTo100), 9))
    }

    @Test
    fun consistencyOnlyLooksAtTheLatestFive() {
        // Newest first: five tight runs, then an old wild one that no longer counts.
        val c = BestsBoard.consistency(listOf(10.0, 10.1, 10.0, 9.9, 10.0, 20.0))!!
        assertEquals(5, c.runs)
        assertEquals(0.2, c.spread, 1e-9)
        assertEquals(98, c.score)
        assertEquals(100, BestsBoard.consistency(listOf(7.0, 7.0))!!.score)
        assertEquals(0, BestsBoard.consistency(listOf(1.0, 30.0))!!.score)
        assertNull(BestsBoard.consistency(listOf(7.0)))
    }

    @Test
    fun newBestNeedsAnEarlierTimeInTheSameCarToBeat() {
        val defs = listOf(zeroTo100, quarter)
        val earlier = listOf(entry(1, 1, 100, 6.0), entry(2, 2, 200, 4.0))
        val quicker = entry(3, 1, 300, 5.8, 14.2)
        val bests = BestsBoard.newBests(quicker, earlier + quicker, defs)
        // 0-100 beat 6.0; the quarter mile is a first time, not a new best. Car 2's 4.0 doesn't count.
        assertEquals(listOf(zeroTo100.id), bests.map { it.def.id })
        assertEquals(0.2, bests.single().improvedBy, 1e-9)
        assertEquals(emptyList<BestsBoard.NewBest>(), BestsBoard.newBests(entry(4, 1, 400, 6.0), earlier, defs))
        assertEquals(emptyList<BestsBoard.NewBest>(), BestsBoard.newBests(entry(5, 3, 500, 3.0), earlier, defs))
    }

    @Test
    fun trackBestsGoByTheSessionsCar() {
        fun lap(id: Long, session: Long, track: Long, time: Double) =
            LapRecord(id = id, sessionId = session, trackId = track, number = id.toInt(), time = time, sectors = "", topSpeed = 0.0, minSpeed = 0.0, finishedAt = id)
        val sessions = listOf(LapSession(id = 1, trackId = 7, startedAt = 0, carId = 1), LapSession(id = 2, trackId = 7, startedAt = 0, carId = 2), LapSession(id = 3, trackId = 8, startedAt = 0, carId = 1))
        val laps = listOf(lap(1, 1, 7, 62.0), lap(2, 1, 7, 61.0), lap(3, 2, 7, 55.0), lap(4, 3, 8, 90.0))
        val car1 = BestsBoard.trackBests(laps, sessions, 1)
        assertEquals(listOf(7L, 8L), car1.map { it.trackId })
        assertEquals(61.0, car1[0].time, 1e-9)
        assertEquals(2, car1[0].laps)
        assertEquals(1.0, car1[0].consistency!!.spread, 1e-9)
        assertNull(car1[1].consistency)
        assertEquals(55.0, BestsBoard.trackBests(laps, sessions, null).first().time, 1e-9)
    }

    // ---------- Custom figures on saved runs ----------

    @Test
    fun customIdsReadBackAndStandingFiguresSkipRollOns() {
        val customs = listOf(
            (CustomRuns.speed("0", "130", CustomRun.KMH_UNIT) as CustomRuns.Built.Ok).run,
            (CustomRuns.speed("50", "80", CustomRun.MPH_UNIT) as CustomRuns.Built.Ok).run,
            (CustomRuns.distance("200", CustomRun.M_UNIT) as CustomRuns.Built.Ok).run,
        )
        customs.forEach { assertEquals(it, CustomRuns.fromId(it.id)) }
        assertEquals("50-80 mph", CustomRuns.def("custom:Range:50-80mph")!!.label)
        assertEquals("0-100 km/h", CustomRuns.def("0-100kmh")!!.label)
        assertNull(CustomRuns.def("custom:Range:nonsense"))
        assertEquals(3, CustomRuns.timeFor("drag", pull(4.0), customs).size)
        assertEquals(listOf(customs[1].id), CustomRuns.timeFor("80-120kmh", pull(4.0), customs).map { it.id })
    }

    // ---------- Haptics ----------

    private fun drag(phase: DragSession.Phase) = RacingState(RacingMode.Drag, GpsStatus(), null, 0.0, 0.0, drag = DragLive(phase, null, null, null, 0))

    private fun lap(startT: Double?, flash: Pair<Int, Boolean>?) =
        RacingState(RacingMode.Laps, GpsStatus(), null, 0.0, 0.0, lap = LapLive(1, "T", true, 0, startT, emptyList(), null, null, emptyList(), emptyList(), flash))

    @Test
    fun hapticsTickThroughStagingAndBuzzOnLaunch() {
        val waiting = drag(DragSession.Phase.WaitingForGps)
        val stop = drag(DragSession.Phase.Stop)
        val ready = drag(DragSession.Phase.Ready)
        val running = drag(DragSession.Phase.Running)
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(waiting, stop))
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(stop, ready))
        assertEquals(RacingHaptics.Cue.Firm, RacingHaptics.cue(ready, running))
        assertNull(RacingHaptics.cue(ready, ready))
        assertNull(RacingHaptics.cue(running, stop)) // the run ending has its own beep
        assertNull(RacingHaptics.cue(null, ready))
        assertNull(RacingHaptics.cue(ready, null))
    }

    @Test
    fun hapticsForRollOnsAndLaps() {
        val def = Metrics.rollOn.first()
        fun roll(armed: Boolean, runs: Int) = RacingState(RacingMode.RollOn, GpsStatus(), null, 0.0, 0.0, roll = RollLive(def, armed, null, runs))
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(roll(false, 0), roll(true, 0)))
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(roll(true, 0), roll(false, 1)))
        assertNull(RacingHaptics.cue(roll(true, 1), roll(false, 1)))
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(lap(null, null), lap(5.0, null)))
        assertEquals(RacingHaptics.Cue.Firm, RacingHaptics.cue(lap(5.0, null), lap(70.0, 1 to true)))
        assertEquals(RacingHaptics.Cue.Tick, RacingHaptics.cue(lap(70.0, 1 to true), lap(130.0, 2 to false)))
        assertNull(RacingHaptics.cue(lap(70.0, 1 to true), lap(70.0, 1 to true)))
        assertNull(RacingHaptics.cue(drag(DragSession.Phase.Ready), lap(5.0, null)))
    }
}
