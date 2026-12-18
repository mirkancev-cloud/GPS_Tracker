package com.dannylombardo.gpstracker.racing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomRunsTest {
    /** Ten points a second of steady 4 m/s² from a stop, up to [top] m/s, then (with [brake]) that many m/s² down to a stop. */
    private fun trace(top: Double = 50.0, accel: Double = 4.0, brake: Double? = null): List<TracePoint> {
        val out = ArrayList<TracePoint>()
        var t = 0.0
        var v = 0.0
        var d = 0.0
        val dt = 0.1
        var braking = false
        while (out.size < 5_000) {
            out += TracePoint(t, v, d)
            if (!braking && v >= top) {
                if (brake == null) break
                braking = true
            }
            val a = if (braking) -brake!! else accel
            if (braking && v + a * dt <= 0) {
                // The exact moment it stops, so the trace ends where a real stop would.
                val left = v / brake!!
                out += TracePoint(t + left, 0.0, d + v / 2 * left)
                break
            }
            val nv = v + a * dt
            d += (v + nv) / 2 * dt
            v = nv
            t += dt
        }
        return out
    }

    private fun ok(b: CustomRuns.Built) = (b as CustomRuns.Built.Ok).run

    private fun error(b: CustomRuns.Built) = (b as CustomRuns.Built.Error).message

    @Test
    fun standingStartSpeed() {
        val run = ok(CustomRuns.speed("0", "130", CustomRun.KMH_UNIT))
        assertEquals(MetricKind.Speed, run.kind)
        assertEquals("0-130 km/h", run.label)
        val m = TraceTiming.time(trace(), run.def)!!
        assertEquals(130 * KMH / 4.0, m.seconds, 0.01)
        assertEquals(run.id, m.id)
    }

    @Test
    fun rollOnInMph() {
        val run = ok(CustomRuns.speed("50", "80", CustomRun.MPH_UNIT))
        assertEquals(MetricKind.Range, run.kind)
        assertEquals("50-80 mph", run.label)
        val m = TraceTiming.time(trace(), run.def)!!
        assertEquals(30 * MPH / 4.0, m.seconds, 0.01)
        // Distance covered between 50 and 80 mph: (v1² - v0²) / 2a.
        assertEquals(((80 * MPH) * (80 * MPH) - (50 * MPH) * (50 * MPH)) / 8.0, m.meters!!, 0.2)
    }

    @Test
    fun distanceFromAStop() {
        val run = ok(CustomRuns.distance("200", CustomRun.M_UNIT))
        assertEquals("200 m", run.label)
        val m = TraceTiming.time(trace(), run.def)!!
        // d = ½at², so t = √(2d/a) = 10 s, at 40 m/s.
        assertEquals(10.0, m.seconds, 0.01)
        assertEquals(40.0, m.speed!!, 0.05)
        assertEquals(MILE, ok(CustomRuns.distance("1", CustomRun.MI_UNIT)).def.to, 1e-9)
        assertEquals(1000 * FOOT, ok(CustomRuns.distance("1000", CustomRun.FT_UNIT)).def.to, 1e-9)
    }

    @Test
    fun stopFromSpeed() {
        val run = ok(CustomRuns.speed("90", "0", CustomRun.KMH_UNIT))
        assertEquals(MetricKind.Braking, run.kind)
        val m = TraceTiming.time(trace(top = 30.0, brake = 8.0), run.def)!!
        // Like RunAnalysis, "stopped" is under 0.3 m/s.
        assertEquals((90 * KMH - 0.3) / 8.0, m.seconds, 0.01)
        assertEquals(((90 * KMH) * (90 * KMH) - 0.09) / 16.0, m.meters!!, 0.3)
    }

    @Test
    fun matchesTheBuiltInMathsOnTheSameRun() {
        val builtIn = Metrics.def("0-100kmh")!!
        assertEquals(100 * KMH / 4.0, TraceTiming.time(trace(), builtIn)!!.seconds, 0.01)
        assertEquals(40 * KMH / 4.0, TraceTiming.time(trace(), Metrics.def("80-120kmh")!!)!!.seconds, 0.01)
    }

    @Test
    fun figuresTheRunNeverReachedAreNull() {
        val short = trace(top = 20.0)
        assertNull(TraceTiming.time(short, ok(CustomRuns.speed("0", "130", CustomRun.KMH_UNIT)).def))
        assertNull(TraceTiming.time(short, ok(CustomRuns.distance("1", CustomRun.MI_UNIT)).def))
        // No stop at the end: no braking figure.
        assertNull(TraceTiming.time(short, ok(CustomRuns.speed("50", "0", CustomRun.KMH_UNIT)).def))
        // A roll-on that starts above "from" can't be timed.
        val rolling = trace().map { it.copy(speed = it.speed + 20) }
        assertNull(TraceTiming.time(rolling, ok(CustomRuns.speed("50", "80", CustomRun.KMH_UNIT)).def))
        assertNull(TraceTiming.time(listOf(TracePoint(0.0, 0.0, 0.0)), Metrics.def("0-100kmh")!!))
    }

    @Test
    fun badInputIsExplained() {
        assertTrue(error(CustomRuns.speed("", "100", CustomRun.KMH_UNIT)).contains("start speed"))
        assertTrue(error(CustomRuns.speed("0", "abc", CustomRun.KMH_UNIT)).contains("end speed"))
        assertTrue(error(CustomRuns.speed("0", "500", CustomRun.KMH_UNIT)).contains("400"))
        assertTrue(error(CustomRuns.speed("0", "260", CustomRun.MPH_UNIT)).contains("250 mph"))
        assertTrue(error(CustomRuns.speed("80", "50", CustomRun.KMH_UNIT)).contains("full stop"))
        assertTrue(error(CustomRuns.speed("60", "60", CustomRun.KMH_UNIT)).contains("same"))
        assertTrue(error(CustomRuns.speed("0", "3", CustomRun.KMH_UNIT)).contains("5 km/h"))
        assertTrue(error(CustomRuns.distance("2", CustomRun.M_UNIT)).contains("5 m"))
        assertTrue(error(CustomRuns.distance("4", CustomRun.MI_UNIT)).contains("5 km"))
        // A comma works as the decimal mark.
        assertEquals(0.5, ok(CustomRuns.distance("0,5", CustomRun.MI_UNIT)).to, 1e-9)
    }

    @Test
    fun addSkipsDuplicatesAndBuiltIns() {
        val a = ok(CustomRuns.speed("0", "130", CustomRun.KMH_UNIT))
        val list = CustomRuns.add(CustomRuns.add(emptyList(), a), a)
        assertEquals(listOf(a), list)
        // 0-100 km/h and 1/4 mile are already built in.
        assertEquals(list, CustomRuns.add(list, ok(CustomRuns.speed("0", "100", CustomRun.KMH_UNIT))))
        assertEquals(list, CustomRuns.add(list, ok(CustomRuns.distance("0.25", CustomRun.MI_UNIT))))
    }

    @Test
    fun encodeAndDecodeRoundTrip() {
        val list = listOf(
            ok(CustomRuns.speed("0", "130", CustomRun.KMH_UNIT)),
            ok(CustomRuns.speed("50", "80", CustomRun.MPH_UNIT)),
            ok(CustomRuns.speed("70", "0", CustomRun.MPH_UNIT)),
            ok(CustomRuns.distance("402.5", CustomRun.M_UNIT)),
        )
        assertEquals(list, CustomRuns.decode(CustomRuns.encode(list)))
        assertEquals(emptyList<CustomRun>(), CustomRuns.decode(null))
        // Junk is skipped, not a crash.
        assertEquals(1, CustomRuns.decode("Speed,0,130,kmh;Nope,1,2,kmh;Range,x,2,kmh;Range,1,2,furlongs").size)
    }
}
