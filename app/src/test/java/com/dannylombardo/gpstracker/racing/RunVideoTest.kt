package com.dannylombardo.gpstracker.racing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class RunVideoTest {
    private val kmh = 1 / 3.6

    /** A car gaining [gainKmh] km/h every second from [fromKmh], sampled ten times a second for [seconds]. */
    private fun trace(seconds: Double, gainKmh: Double, fromKmh: Double = 0.0): List<TracePoint> {
        var distance = 0.0
        return (0..(seconds * 10).toInt()).map { i ->
            val t = i / 10.0
            val speed = (fromKmh + gainKmh * t) * kmh
            if (i > 0) distance += speed * 0.1
            TracePoint(t, speed, distance)
        }
    }

    private val zeroToHundred = Metrics.def("0-100kmh")!!

    /** 0-100 km/h in six seconds, then three more seconds of the car carrying on. */
    private val sixSeconds = trace(9.0, 100.0 / 6)

    @Test
    fun aSixSecondFigureMakesANineAndAHalfSecondVideo() {
        val plan = RunVideo.plan(sixSeconds, zeroToHundred, Metric("0-100kmh", 6.0), preferMph = false)!!
        assertEquals(30, plan.leadInFrames)
        assertTrue("six seconds at 30 frames a second, give or take a frame: ${plan.runFrames}", plan.runFrames in 180..181)
        assertEquals(75, plan.holdFrames)
        assertEquals(1.0, plan.rate, 0.0)
        assertEquals(9.5, plan.durationSeconds, 0.05)
        assertFalse(plan.mph)
        // 100 km/h at the finish, about 142 by the end of the hold: a gauge to 160 in steps of 20.
        assertEquals(160 to 20, plan.gaugeMax to plan.gaugeStep)
    }

    @Test
    fun theGaugeWaitsThenFollowsTheRunThenShowsTheResult() {
        val plan = RunVideo.plan(sixSeconds, zeroToHundred, Metric("0-100kmh", 6.0), preferMph = false)!!

        val first = RunVideo.frame(plan, sixSeconds, 0)
        assertEquals(RunVideo.Phase.Ready, first.phase)
        assertEquals(0.0, first.timer, 0.0)
        assertEquals(0.0, first.speed, 0.01)
        assertEquals(RunVideo.Phase.Ready, RunVideo.frame(plan, sixSeconds, 29).phase)

        val halfway = RunVideo.frame(plan, sixSeconds, plan.leadInFrames + plan.runFrames / 2)
        assertEquals(RunVideo.Phase.Running, halfway.phase)
        assertEquals(3.0, halfway.timer, 0.05)
        assertEquals(50.0, halfway.speed, 1.0)
        assertEquals(50.0 / 160, halfway.needle, 0.01)
        assertEquals(0.5, halfway.progress, 0.01)
        assertEquals(0.0, halfway.result, 0.0)

        val finish = RunVideo.frame(plan, sixSeconds, plan.leadInFrames + plan.runFrames)
        assertEquals(RunVideo.Phase.Result, finish.phase)
        assertEquals(6.0, finish.timer, 0.0)
        assertEquals(100.0, finish.speed, 0.5)
        assertEquals(1.0, finish.progress, 0.0)
        assertTrue("the result fades in rather than popping", finish.result > 0.0 && finish.result < 1.0)

        // The timer has stopped, but the needle keeps following the car.
        val last = RunVideo.frame(plan, sixSeconds, plan.frameCount - 1)
        assertEquals(6.0, last.timer, 0.0)
        assertEquals(1.0, last.result, 0.0)
        assertTrue(last.speed > 130.0)
        assertTrue(last.needle <= 1.0)
        // Asking past either end repeats the first or last frame.
        assertEquals(first, RunVideo.frame(plan, sixSeconds, -5))
        assertEquals(last, RunVideo.frame(plan, sixSeconds, plan.frameCount + 100))
    }

    @Test
    fun theTimerNeverGoesBackwardsAndEndsOnTheSavedTime() {
        // The saved time (with rollout taken off) is a little shorter than the trace's own six seconds.
        val plan = RunVideo.plan(sixSeconds, zeroToHundred, Metric("0-100kmh", 5.83), preferMph = false)!!
        var before = -1.0
        for (i in 0 until plan.frameCount) {
            val frame = RunVideo.frame(plan, sixSeconds, i)
            assertTrue("frame $i", frame.timer >= before)
            assertTrue("frame $i", frame.needle in 0.0..1.0)
            before = frame.timer
        }
        assertEquals(5.83, before, 0.0)
    }

    @Test
    fun aLongFigureIsPlayedFasterToStayUnderTwentySeconds() {
        // 0-200 km/h in 40 seconds.
        val slow = trace(45.0, 5.0)
        val plan = RunVideo.plan(slow, Metrics.def("0-200kmh")!!, Metric("0-200kmh", 40.0), preferMph = false)!!
        assertEquals(2.5, plan.rate, 0.01)
        assertTrue(plan.durationSeconds <= 19.6)
        // Halfway through the playing time is halfway through the figure: 20 seconds on the timer.
        assertEquals(20.0, RunVideo.frame(plan, slow, plan.leadInFrames + plan.runFrames / 2).timer, 0.1)
    }

    @Test
    fun aRollOnStartsWhereTheFigureStarts() {
        // From 60 km/h, gaining 10 km/h a second: 80-120 takes four seconds, starting two seconds in.
        val rolling = trace(10.0, 10.0, fromKmh = 60.0)
        val def = Metrics.def("80-120kmh")!!
        val plan = RunVideo.plan(rolling, def, Metric("80-120kmh", 4.0), preferMph = false)!!
        assertEquals(2.0, plan.start, 0.05)
        assertEquals(6.0, plan.end, 0.05)
        assertEquals(80.0, RunVideo.frame(plan, rolling, 0).speed, 0.5)
        assertEquals(120.0, RunVideo.frame(plan, rolling, plan.leadInFrames + plan.runFrames).speed, 0.5)
    }

    @Test
    fun theGaugeUnitFollowsTheFigure() {
        val fast = trace(12.0, 20.0)
        assertTrue(RunVideo.plan(fast, Metrics.def("0-60mph")!!, Metric("0-60mph", 4.8), preferMph = false)!!.mph)
        assertTrue(RunVideo.plan(fast, Metrics.def("1/4mi")!!, Metric("1/4mi", 11.0), preferMph = false)!!.mph)
        assertFalse(RunVideo.plan(fast, zeroToHundred, Metric("0-100kmh", 5.0), preferMph = true)!!.mph)
        // 60 mph is 96.6 km/h; the mph gauge reads 60 at the finish.
        val plan = RunVideo.plan(fast, Metrics.def("0-60mph")!!, Metric("0-60mph", 4.8), preferMph = false)!!
        assertEquals(60.0, RunVideo.frame(plan, fast, plan.leadInFrames + plan.runFrames).speed, 0.5)
    }

    @Test
    fun noVideoForAFigureTheTraceDoesNotCover() {
        assertNull(RunVideo.plan(sixSeconds, Metrics.def("0-200kmh")!!, Metric("0-200kmh", 20.0), preferMph = false))
        assertNull(RunVideo.plan(emptyList(), zeroToHundred, Metric("0-100kmh", 6.0), preferMph = false))
        assertNotNull(RunVideo.plan(sixSeconds, zeroToHundred, Metric("0-100kmh", 6.0), preferMph = false))
    }

    @Test
    fun gaugeScalesAreRoundWithAFewMarks() {
        assertEquals(120 to 20, RunVideo.gaugeScale(100.0))
        assertEquals(280 to 40, RunVideo.gaugeScale(250.0))
        // A very slow run still gets a sensible gauge.
        assertEquals(40 to 10, RunVideo.gaugeScale(12.0))
        for (peak in listOf(5.0, 61.0, 99.0, 143.0, 199.0, 320.0, 480.0, 900.0)) {
            val (top, step) = RunVideo.gaugeScale(peak)
            assertTrue("$peak fits under $top", top > peak)
            assertTrue("$peak: $top in steps of $step", top % step == 0 && top / step <= 8)
        }
    }

    @Test
    fun theTimerIsWrittenTheWayTheLanguageWritesNumbers() {
        assertEquals("5.83", RunVideo.timerText(5.83, Locale.US))
        assertEquals("5,83", RunVideo.timerText(5.83, Locale.CANADA_FRENCH))
        assertEquals("0.00", RunVideo.timerText(0.0, Locale.CANADA))
    }

    @Test
    fun theSmallerVideoIsTheSamePictureScaledDown() {
        val full = RunVideo.Layout(1080, 1920)
        val small = RunVideo.Layout(720, 1280)
        assertEquals(1f, full.scale, 0f)
        assertEquals(full.gaugeRadius * 2 / 3, small.gaugeRadius, 0.01f)
        assertEquals(full.timerBaseline * 2 / 3, small.timerBaseline, 0.01f)
        assertEquals(full.gaugeCenterY / 1920, small.gaugeCenterY / 1280, 0.0001f)
        for (layout in listOf(full, small)) {
            // The gauge is inside the frame, and the text runs down the page in order without leaving it.
            assertTrue(layout.gaugeCenterX - layout.gaugeRadius - layout.gaugeStroke > 0)
            assertTrue(layout.gaugeCenterX + layout.gaugeRadius + layout.gaugeStroke < layout.width)
            val downThePage = listOf(
                layout.appNameBaseline, layout.carBaseline, layout.gaugeCenterY - layout.gaugeRadius, layout.speedBaseline,
                layout.unitBaseline, layout.figureBaseline, layout.timerBaseline, layout.progressTop, layout.footerBaseline,
            )
            assertEquals(downThePage.sorted(), downThePage)
            assertTrue(layout.footerBaseline < layout.height)
            // The lowest point of the arc (its two ends) stays above the figure's name.
            assertTrue(layout.onGauge(layout.angle(0.0), layout.gaugeRadius + layout.gaugeStroke).second < layout.figureBaseline - layout.figureSize)
        }
    }

    @Test
    fun theNeedleSweepsFromLowerLeftOverTheTopToLowerRight() {
        val layout = RunVideo.Layout(1080, 1920)
        assertEquals(135f, layout.angle(0.0), 0f)
        assertEquals(270f, layout.angle(0.5), 0f)
        assertEquals(405f, layout.angle(1.0), 0f)
        assertEquals(405f, layout.angle(3.0), 0f)
        val (topX, topY) = layout.onGauge(layout.angle(0.5), layout.gaugeRadius)
        assertEquals(layout.gaugeCenterX, topX, 0.01f)
        assertEquals(layout.gaugeCenterY - layout.gaugeRadius, topY, 0.01f)
        val (startX, startY) = layout.onGauge(layout.angle(0.0), layout.gaugeRadius)
        assertTrue(startX < layout.gaugeCenterX && startY > layout.gaugeCenterY)
        val (endX, endY) = layout.onGauge(layout.angle(1.0), layout.gaugeRadius)
        assertTrue(endX > layout.gaugeCenterX && endY > layout.gaugeCenterY)
        assertEquals(startY, endY, 0.01f)
    }

    @Test
    fun coloursBecomeVideoColours() {
        fun convert(vararg argb: Int): Triple<List<Int>, Int, Int> {
            val y = ByteArray(4)
            val u = ByteArray(1)
            val v = ByteArray(1)
            RunVideo.toYuv(argb, 2, 2, y, u, v)
            return Triple(y.map { it.toInt() and 0xFF }, u[0].toInt() and 0xFF, v[0].toInt() and 0xFF)
        }
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val red = 0xFFFF0000.toInt()
        // Video white is 235 and black 16, with no colour (128) either way.
        assertEquals(Triple(listOf(235, 235, 235, 235), 128, 128), convert(white, white, white, white))
        assertEquals(Triple(listOf(16, 16, 16, 16), 128, 128), convert(black, black, black, black))
        // Brightness is kept for every pixel; colour is taken once for the block, from its first pixel.
        val (y, u, v) = convert(red, white, black, white)
        assertEquals(listOf(63, 235, 16, 235), y)
        assertEquals(240, v)
        assertEquals(102, u)
    }

    @Test(expected = IllegalArgumentException::class)
    fun oddSizedFramesAreRefused() {
        RunVideo.toYuv(IntArray(9), 3, 3, ByteArray(9), ByteArray(4), ByteArray(4))
    }
}
