package com.dannylombardo.gpstracker.racing

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The short vertical video of a saved run: what every frame shows, and where.
 *
 * Nothing here touches Android, so it is all checked by unit tests: the timing (which
 * moment of the run frame 137 shows), the gauge's scale, the positions of everything on
 * a frame, and the colour maths the video file needs. The part that turns frames into
 * an MP4 on the phone is share/RunVideoEncoder.kt.
 */
object RunVideo {
    const val FPS = 30

    /** The gauge sits still at the start for this long before the figure begins. */
    const val LEAD_IN_SECONDS = 1.0

    /** The result stays on screen this long at the end. */
    const val HOLD_SECONDS = 2.5

    /** A figure longer than this is played faster so the whole video stays around 20 seconds. */
    const val MAX_RUN_SECONDS = 16.0

    /** How long the result takes to fade in, in frames. */
    private const val RESULT_FADE_FRAMES = 10

    private const val KMH = 3.6
    private const val MPH = 2.2369362920544

    enum class Phase { Ready, Running, Result }

    /** Everything decided once for a video. Times are on the trace's own clock. */
    data class Plan(
        val def: MetricDef,
        /** The figure's time, as saved with the run: what the timer ends on. */
        val seconds: Double,
        val start: Double,
        val end: Double,
        /** 1 for real time; above 1 when a long figure is played faster. */
        val rate: Double,
        val mph: Boolean,
        /** The top of the gauge and the gap between its numbered marks, in km/h or mph. */
        val gaugeMax: Int,
        val gaugeStep: Int,
        val leadInFrames: Int,
        val runFrames: Int,
        val holdFrames: Int,
    ) {
        val frameCount: Int get() = leadInFrames + runFrames + holdFrames
        val durationSeconds: Double get() = frameCount.toDouble() / FPS

        /** Metres per second into the gauge's unit. */
        fun units(metersPerSecond: Double): Double = metersPerSecond * if (mph) MPH else KMH
    }

    /** What one frame shows. */
    data class Frame(
        val phase: Phase,
        /** Seconds on the timer. */
        val timer: Double,
        /** Speed on the gauge, in the plan's unit. */
        val speed: Double,
        /** Where the needle is along the gauge, 0 to 1. */
        val needle: Double,
        /** How far through the figure, 0 to 1. */
        val progress: Double,
        /** 0 while the result is hidden, rising to 1 as it fades in. */
        val result: Double,
    )

    /**
     * The plan for [metric] on this [trace], or null when the trace doesn't cover that figure.
     * A figure named in mph, miles or feet gets an mph gauge; others use [preferMph].
     */
    fun plan(trace: List<TracePoint>, def: MetricDef, metric: Metric, preferMph: Boolean): Plan? {
        val (start, end) = TraceTiming.window(trace, def) ?: return null
        val length = end - start
        if (length <= 0.0 || metric.seconds <= 0.0) return null
        val mph = when {
            "mph" in def.label || "mile" in def.label || def.label.endsWith(" ft") -> true
            "km/h" in def.label -> false
            else -> preferMph
        }
        val rate = (length / MAX_RUN_SECONDS).coerceAtLeast(1.0)
        val toUnits = if (mph) MPH else KMH
        // The fastest the needle will go: during the figure and the moments shown after it.
        val shownUntil = end + HOLD_SECONDS * rate
        val peak = (trace.filter { it.t in start..shownUntil }.maxOfOrNull { it.speed } ?: 0.0)
            .coerceAtLeast(maxOf(TraceTiming.speedAt(trace, start), TraceTiming.speedAt(trace, end)))
        val (max, step) = gaugeScale(peak * toUnits)
        return Plan(
            def = def,
            seconds = metric.seconds,
            start = start,
            end = end,
            rate = rate,
            mph = mph,
            gaugeMax = max,
            gaugeStep = step,
            leadInFrames = (LEAD_IN_SECONDS * FPS).roundToInt(),
            runFrames = ceil(length / rate * FPS).toInt().coerceAtLeast(1),
            holdFrames = (HOLD_SECONDS * FPS).roundToInt(),
        )
    }

    /**
     * A gauge that tops out a little above [peak], with at most eight numbered marks:
     * the top and the gap between marks.
     */
    fun gaugeScale(peak: Double): Pair<Int, Int> {
        val wanted = (peak * 1.08).coerceAtLeast(40.0)
        for (step in listOf(10, 20, 30, 40, 50, 60, 80, 100)) {
            val top = ceil(wanted / step).toInt() * step
            if (top / step <= 8) return top to step
        }
        val top = ceil(wanted / 100).toInt() * 100
        return top to top / 4
    }

    /** What frame [index] (from 0) shows. Frames past either end repeat the first or last one. */
    fun frame(plan: Plan, trace: List<TracePoint>, index: Int): Frame {
        val i = index.coerceIn(0, plan.frameCount - 1)
        val length = plan.end - plan.start
        fun at(t: Double, phase: Phase, progress: Double, result: Double): Frame {
            val speed = plan.units(TraceTiming.speedAt(trace, t)).coerceAtLeast(0.0)
            return Frame(phase, progress * plan.seconds, speed, (speed / plan.gaugeMax).coerceIn(0.0, 1.0), progress, result)
        }
        return when {
            i < plan.leadInFrames -> at(plan.start, Phase.Ready, 0.0, 0.0)
            i < plan.leadInFrames + plan.runFrames -> {
                val p = (i - plan.leadInFrames).toDouble() / plan.runFrames
                at(plan.start + p * length, Phase.Running, p, 0.0)
            }
            else -> {
                // The timer has stopped; the needle carries on with what the car did next.
                val after = i - plan.leadInFrames - plan.runFrames
                val t = plan.end + after.toDouble() / FPS * plan.rate
                at(t, Phase.Result, 1.0, ((after + 1).toDouble() / RESULT_FADE_FRAMES).coerceAtMost(1.0))
            }
        }
    }

    /** The timer as written on the frame: "5.83" in English, "5,83" in French. */
    fun timerText(seconds: Double, locale: Locale): String = String.format(locale, "%.2f", seconds)

    /**
     * Where everything sits on a frame of [width] by [height] pixels. Designed on 1080 by
     * 1920 and scaled by width, so a 720 by 1280 video is the same picture, smaller.
     * Angles are in degrees, clockwise from three o'clock, as Android's Canvas counts them.
     */
    data class Layout(val width: Int, val height: Int) {
        val scale: Float = width / 1080f
        private fun px(v: Float) = v * scale

        val margin = px(80f)
        val appNameBaseline = px(170f)
        val appNameSize = px(64f)
        val carBaseline = px(250f)
        val carSize = px(46f)

        val gaugeCenterX = width / 2f
        val gaugeCenterY = px(830f)
        val gaugeRadius = px(410f)
        val gaugeStroke = px(34f)
        val gaugeStartAngle = 135f
        val gaugeSweep = 270f
        val tickLabelSize = px(40f)
        val speedBaseline = px(880f)
        val speedSize = px(190f)
        val unitBaseline = px(960f)
        val unitSize = px(44f)

        val figureBaseline = px(1400f)
        val figureSize = px(60f)
        val timerBaseline = px(1620f)
        val timerSize = px(220f)
        val progressTop = px(1690f)
        val progressHeight = px(14f)
        val footerBaseline = height - px(70f)
        val footerSize = px(28f)

        /** The needle's angle when it is [fraction] of the way round the gauge. */
        fun angle(fraction: Double): Float = gaugeStartAngle + gaugeSweep * fraction.coerceIn(0.0, 1.0).toFloat()

        /** The point [radius] pixels from the gauge's centre at [angle]. */
        fun onGauge(angle: Float, radius: Float): Pair<Float, Float> {
            val r = Math.toRadians(angle.toDouble())
            return (gaugeCenterX + radius * cos(r)).toFloat() to (gaugeCenterY + radius * sin(r)).toFloat()
        }
    }

    /**
     * Turns a frame's pixels (ARGB, row by row) into the three planes a video encoder takes:
     * brightness for every pixel, and two colour planes at half the width and height.
     * HD-video colour maths (BT.709, limited range), which is what the file says it uses.
     * [width] and [height] must be even.
     */
    fun toYuv(argb: IntArray, width: Int, height: Int, y: ByteArray, u: ByteArray, v: ByteArray) {
        require(width % 2 == 0 && height % 2 == 0) { "Video frames need an even width and height" }
        val halfWidth = width / 2
        for (row in 0 until height) {
            val line = row * width
            for (col in 0 until width) {
                val p = argb[line + col]
                val r = p shr 16 and 0xFF
                val g = p shr 8 and 0xFF
                val b = p and 0xFF
                y[line + col] = (((47 * r + 157 * g + 16 * b + 128) shr 8) + 16).toByte()
                // One colour sample for each two-by-two block, taken from its top-left pixel.
                if (row and 1 == 0 && col and 1 == 0) {
                    val c = (row / 2) * halfWidth + col / 2
                    u[c] = (((-26 * r - 87 * g + 112 * b + 128) shr 8) + 128).toByte()
                    v[c] = (((112 * r - 102 * g - 10 * b + 128) shr 8) + 128).toByte()
                }
            }
        }
    }
}
