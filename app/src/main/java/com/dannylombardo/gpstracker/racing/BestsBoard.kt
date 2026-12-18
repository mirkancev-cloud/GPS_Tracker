package com.dannylombardo.gpstracker.racing

import kotlin.math.roundToInt

/**
 * The personal bests board: for one car (or all of them), the best result for each
 * figure and each track, how consistent the latest runs were, and whether a run just
 * set a new best.
 */
object BestsBoard {
    /** How many of the latest results the consistency score looks at. */
    const val CONSISTENCY_RUNS = 5

    /** One saved run's figures (built-in and custom). */
    data class Entry(val runId: Long, val carId: Long?, val at: Long, val metrics: List<Metric>)

    /**
     * How tightly the last few results sit together. [spread] is slowest minus quickest,
     * in seconds; [score] is 100 when they're identical and drops a point for every 1%
     * of the average time the spread covers (a 0.5 s spread on 10 s runs is 95).
     */
    data class Consistency(val score: Int, val spread: Double, val runs: Int)

    data class Best(val def: MetricDef, val metric: Metric, val runId: Long, val at: Long, val runs: Int, val consistency: Consistency?)

    data class TrackBest(val trackId: Long, val time: Double, val at: Long, val laps: Int, val consistency: Consistency?)

    /** A figure a run just improved, and by how many seconds. */
    data class NewBest(val def: MetricDef, val seconds: Double, val improvedBy: Double)

    /** Needs at least two results; uses the latest [CONSISTENCY_RUNS]. [newestFirst] is in seconds. */
    fun consistency(newestFirst: List<Double>): Consistency? {
        val recent = newestFirst.take(CONSISTENCY_RUNS)
        if (recent.size < 2) return null
        val mean = recent.average()
        if (mean <= 0) return null
        val spread = recent.max() - recent.min()
        return Consistency((100 - spread / mean * 100).roundToInt().coerceIn(0, 100), spread, recent.size)
    }

    /** Best of each of [defs] for [carId] (every car when null), in [defs]' order. */
    fun board(entries: List<Entry>, defs: List<MetricDef>, carId: Long?): List<Best> {
        val mine = entries.filter { carId == null || it.carId == carId }.sortedByDescending { it.at }
        return defs.mapNotNull { def ->
            val results = mine.mapNotNull { e -> e.metrics.firstOrNull { it.id == def.id }?.let { e to it } }
            val (entry, metric) = results.minByOrNull { it.second.seconds } ?: return@mapNotNull null
            Best(def, metric, entry.runId, entry.at, results.size, consistency(results.map { it.second.seconds }))
        }
    }

    /**
     * The figures [run] set a new best on, against [others] in the same car. A figure
     * only counts when there was an earlier result to beat: a first-ever time isn't a
     * "new" best, it's just the first.
     */
    fun newBests(run: Entry, others: List<Entry>, defs: List<MetricDef>): List<NewBest> {
        val earlier = others.filter { it.runId != run.runId && it.carId == run.carId }
        return defs.mapNotNull { def ->
            val now = run.metrics.firstOrNull { it.id == def.id }?.seconds ?: return@mapNotNull null
            val before = earlier.mapNotNull { e -> e.metrics.firstOrNull { it.id == def.id }?.seconds }.minOrNull() ?: return@mapNotNull null
            if (now < before) NewBest(def, now, before - now) else null
        }
    }

    /** Best lap at each track for [carId] (every car when null). A lap's car is its session's car. */
    fun trackBests(laps: List<LapRecord>, sessions: List<LapSession>, carId: Long?): List<TrackBest> {
        val carOf = sessions.associate { it.id to it.carId }
        return laps.filter { carId == null || carOf[it.sessionId] == carId }
            .groupBy { it.trackId }
            .map { (trackId, list) ->
                val best = list.minBy { it.time }
                TrackBest(trackId, best.time, best.finishedAt, list.size, consistency(list.sortedByDescending { it.finishedAt }.map { it.time }))
            }
            .sortedBy { it.trackId }
    }
}

/**
 * When the live timer should tap your hand: a light tick as each step of the staging
 * countdown lands (stopped, then armed and ready; a roll-on arming; a lap starting or
 * finishing), and a firm buzz when a launch is detected or a best lap is set. New
 * personal bests on runs get their own firm buzz from the screen, once the run is saved.
 */
object RacingHaptics {
    enum class Cue { Tick, Firm }

    fun cue(before: RacingState?, now: RacingState?): Cue? {
        if (before == null || now == null || before.mode != now.mode) return null
        now.drag?.let { d ->
            val was = before.drag?.phase ?: return null
            if (was == d.phase) return null
            return when (d.phase) {
                DragSession.Phase.Running -> Cue.Firm
                DragSession.Phase.Ready -> Cue.Tick
                DragSession.Phase.Stop -> if (was == DragSession.Phase.WaitingForGps) Cue.Tick else null
                DragSession.Phase.WaitingForGps -> null
            }
        }
        now.roll?.let { r ->
            val was = before.roll ?: return null
            return if (r.runs > was.runs || (r.armed && !was.armed)) Cue.Tick else null
        }
        now.lap?.let { l ->
            val was = before.lap ?: return null
            if (l.flash != null && l.flash != was.flash) return if (l.flash.second) Cue.Firm else Cue.Tick
            if (l.lapStartT != null && was.lapStartT == null) return Cue.Tick
        }
        return null
    }
}
