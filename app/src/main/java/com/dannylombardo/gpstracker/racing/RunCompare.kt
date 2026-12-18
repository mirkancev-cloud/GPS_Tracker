package com.dannylombardo.gpstracker.racing

/**
 * Lines up two or three runs of the same figure so they can be drawn on one chart.
 * Each run is cut to just that figure (for 80-120, from the moment it passed 80 to the
 * moment it reached 120) and restarted at zero seconds and zero metres, so the lines
 * start together whatever happened before.
 */
object RunCompare {
    const val MAX_RUNS = 3

    data class Input(val runId: Long, val label: String, val trace: List<TracePoint>)

    data class Series(
        val runId: Long,
        val label: String,
        /** The figure's time for this run. */
        val seconds: Double,
        /** The cut and restarted trace: seconds, m/s and metres from the figure's start. */
        val points: List<TracePoint>,
        /** Seconds behind the quickest run at the finish; 0 for the quickest. */
        val gapSeconds: Double,
        /** How far back this run was at the moment the quickest finished, in metres. */
        val gapMeters: Double,
    )

    data class Result(val def: MetricDef, /** Quickest first. */ val series: List<Series>) {
        val maxSeconds: Double get() = series.maxOf { it.seconds }
        val maxMeters: Double get() = series.maxOf { it.points.last().distance }
        val maxSpeed: Double get() = series.maxOf { s -> s.points.maxOf { it.speed } }
    }

    /** Null unless at least two of [inputs] cover [def]. Runs that don't are left out. */
    fun compare(inputs: List<Input>, def: MetricDef): Result? {
        val cut = inputs.take(MAX_RUNS).mapNotNull { input ->
            val (start, end) = TraceTiming.window(input.trace, def) ?: return@mapNotNull null
            Triple(input, end - start, slice(input.trace, start, end))
        }.sortedBy { it.second }
        if (cut.size < 2) return null
        val bestSeconds = cut.first().second
        val bestDistanceAtFinish = cut.first().third.last().distance
        return Result(
            def,
            cut.map { (input, seconds, points) ->
                Series(
                    runId = input.runId,
                    label = input.label,
                    seconds = seconds,
                    points = points,
                    gapSeconds = seconds - bestSeconds,
                    gapMeters = bestDistanceAtFinish - TraceTiming.distAt(points, bestSeconds),
                )
            },
        )
    }

    /** The part of [trace] from [start] to [end], with exact interpolated ends, restarted at zero. */
    fun slice(trace: List<TracePoint>, start: Double, end: Double): List<TracePoint> {
        val d0 = TraceTiming.distAt(trace, start)
        fun at(t: Double) = TracePoint(t - start, TraceTiming.speedAt(trace, t), TraceTiming.distAt(trace, t) - d0)
        return listOf(at(start)) + trace.filter { it.t > start && it.t < end }.map { TracePoint(it.t - start, it.speed, it.distance - d0) } + at(end)
    }
}
