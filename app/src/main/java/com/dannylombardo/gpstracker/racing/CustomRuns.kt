package com.dannylombardo.gpstracker.racing

import com.dannylombardo.gpstracker.txtOr
import com.dannylombardo.gpstracker.R
import android.content.Context
import androidx.core.content.edit
import java.util.Locale

/**
 * Your own figures on top of the built-in ones ([Metrics.all]): any speed range, like
 * 0-130 km/h or 50-80 mph, a stop from any speed, or any distance from a standing start.
 *
 * They're timed from each run's saved speed trace (ten points a second, see [TraceTiming]),
 * so a figure added today also shows up on every run already saved.
 */
data class CustomRun(
    val kind: MetricKind,
    /** In [unit]: km/h or mph for speeds, m, ft or mi for distances. 0 for distance runs. */
    val from: Double,
    val to: Double,
    val unit: String,
) {
    val id: String get() = "custom:${kind.name}:${num(from)}-${num(to)}$unit"

    val label: String
        get() = when (kind) {
            MetricKind.Distance -> "${num(to)} $unit"
            else -> "${num(from)}-${num(to)} ${unitLabel(unit)}"
        }

    val def: MetricDef get() = MetricDef(id, label, kind, toSi(from), toSi(to))

    private fun toSi(v: Double) = when (unit) {
        KMH_UNIT -> v * KMH
        MPH_UNIT -> v * MPH
        FT_UNIT -> v * FOOT
        MI_UNIT -> v * MILE
        else -> v
    }

    companion object {
        const val KMH_UNIT = "kmh"
        const val MPH_UNIT = "mph"
        const val M_UNIT = "m"
        const val FT_UNIT = "ft"
        const val MI_UNIT = "mi"
        val speedUnits = listOf(KMH_UNIT, MPH_UNIT)
        val distanceUnits = listOf(M_UNIT, FT_UNIT, MI_UNIT)

        fun unitLabel(unit: String) = when (unit) {
            KMH_UNIT -> "km/h"
            MPH_UNIT -> "mph"
            else -> unit
        }

        internal fun num(v: Double) = String.format(Locale.US, "%.3f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }
    }
}

object CustomRuns {
    /** A speed range has to stay in this band (km/h), so typos like 0-1000 are caught. */
    private const val MAX_KMH = 400.0

    /** Longest distance run, in metres (a bit over 3 miles). */
    private const val MAX_METERS = 5_000.0

    sealed interface Built {
        data class Ok(val run: CustomRun) : Built
        data class Error(val message: String) : Built
    }

    /**
     * A speed figure from what was typed. From 0 is a standing start (like 0-100), from
     * lower to higher is a roll-on (like 80-120), and down to 0 is a stop (like 100-0).
     */
    fun speed(fromText: String, toText: String, unit: String): Built {
        val from = parse(fromText) ?: return Built.Error(txtOr("Enter a start speed (0 for a standing start)", R.string.race_err_start))
        val to = parse(toText) ?: return Built.Error(txtOr("Enter an end speed", R.string.race_err_end))
        val perKmh = if (unit == CustomRun.MPH_UNIT) MPH / KMH else 1.0
        if (from < 0 || to < 0) return Built.Error(txtOr("Speeds can't be negative", R.string.race_err_negative))
        if (maxOf(from, to) * perKmh > MAX_KMH) return Built.Error(txtOr("Keep it under %1\$s", R.string.race_err_max, if (unit == CustomRun.MPH_UNIT) "250 mph" else "400 km/h"))
        if (from == to) return Built.Error(txtOr("Start and end speed are the same", R.string.race_err_same))
        val kind = when {
            from == 0.0 -> MetricKind.Speed
            to == 0.0 -> MetricKind.Braking
            to > from -> MetricKind.Range
            else -> return Built.Error(txtOr("Slowing down only times to a full stop: make the end speed 0", R.string.race_err_slowing))
        }
        // Under 5 km/h is below where a run is even seen to start or stop.
        if (maxOf(from, to) * perKmh < 5) return Built.Error(txtOr("Make the range at least 5 km/h", R.string.race_err_range))
        return Built.Ok(CustomRun(kind, from, to, unit))
    }

    fun distance(toText: String, unit: String): Built {
        val to = parse(toText) ?: return Built.Error(txtOr("Enter a distance", R.string.race_err_distance))
        val run = CustomRun(MetricKind.Distance, 0.0, to, unit)
        val meters = run.def.to
        if (meters < 5) return Built.Error(txtOr("Make it at least 5 m", R.string.race_err_min_m))
        if (meters > MAX_METERS) return Built.Error(txtOr("Keep it under 5 km", R.string.race_err_max_km))
        return Built.Ok(run)
    }

    /** Adds [run] unless it's already there, or a built-in figure is the same thing. */
    fun add(list: List<CustomRun>, run: CustomRun): List<CustomRun> {
        val d = run.def
        val builtIn = Metrics.all.any { it.kind == d.kind && near(it.from, d.from) && near(it.to, d.to) }
        return if (builtIn || list.any { it.id == run.id }) list else list + run
    }

    /** A built-in figure, or a custom one read back from its id ("custom:Range:50-80mph"). */
    fun def(id: String): MetricDef? = Metrics.def(id) ?: fromId(id)?.def

    fun fromId(id: String): CustomRun? {
        val parts = id.split(':')
        if (parts.size != 3 || parts[0] != "custom") return null
        val kind = MetricKind.entries.firstOrNull { it.name == parts[1] } ?: return null
        val m = Regex("^([0-9.]+)-([0-9.]+)([a-z]+)$").matchEntire(parts[2]) ?: return null
        return CustomRun(kind, m.groupValues[1].toDoubleOrNull() ?: return null, m.groupValues[2].toDoubleOrNull() ?: return null, m.groupValues[3])
    }

    /**
     * Your custom figures for one saved run. Standing-start speeds and distances only make
     * sense on a run from a stop ([mode] "drag"); a roll-on's trace starts already moving.
     */
    fun timeFor(mode: String, trace: List<TracePoint>, customs: List<CustomRun>): List<Metric> =
        customs.filter { mode == "drag" || it.kind == MetricKind.Range || it.kind == MetricKind.Braking }
            .mapNotNull { TraceTiming.time(trace, it.def) }

    fun encode(list: List<CustomRun>): String =
        list.joinToString(";") { "${it.kind.name},${CustomRun.num(it.from)},${CustomRun.num(it.to)},${it.unit}" }

    fun decode(text: String?): List<CustomRun> = text.orEmpty().split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size < 4) return@mapNotNull null
        val kind = MetricKind.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
        val from = f[1].toDoubleOrNull() ?: return@mapNotNull null
        val to = f[2].toDoubleOrNull() ?: return@mapNotNull null
        if (f[3] !in CustomRun.speedUnits + CustomRun.distanceUnits) return@mapNotNull null
        CustomRun(kind, from, to, f[3])
    }.distinctBy { it.id }

    private fun parse(text: String) = text.trim().replace(',', '.').toDoubleOrNull()

    private fun near(a: Double, b: Double) = kotlin.math.abs(a - b) < 0.01
}

/**
 * Times any figure on a saved speed trace (seconds from the start, m/s, metres), the
 * same way [RunAnalysis] times them live: crossings are interpolated between points, so
 * at ten points a second a time is good to about a hundredth.
 */
object TraceTiming {
    private const val STOPPED = 0.3

    /** When the figure started and ended on the trace's clock, or null when the run doesn't cover it. */
    fun window(trace: List<TracePoint>, def: MetricDef): Pair<Double, Double>? {
        if (trace.size < 2) return null
        return when (def.kind) {
            MetricKind.Speed -> firstUp(trace, def.to, 0)?.let { trace.first().t to it }
            MetricKind.Distance -> distanceAt(trace, def.to)?.let { trace.first().t to it }
            MetricKind.Range -> range(trace, def)
            MetricKind.Braking -> braking(trace, def)
        }
    }

    fun time(trace: List<TracePoint>, def: MetricDef): Metric? {
        val (start, end) = window(trace, def) ?: return null
        val meters = distAt(trace, end) - distAt(trace, start)
        return when (def.kind) {
            MetricKind.Speed, MetricKind.Range -> Metric(def.id, end - start, def.to, meters)
            MetricKind.Distance -> Metric(def.id, end - start, speedAt(trace, end), def.to)
            MetricKind.Braking -> Metric(def.id, end - start, def.from, meters)
        }
    }

    /** Every figure [defs] that [trace] covers. */
    fun timeAll(trace: List<TracePoint>, defs: List<MetricDef>): List<Metric> = defs.mapNotNull { time(trace, it) }

    private fun range(trace: List<TracePoint>, def: MetricDef): Pair<Double, Double>? {
        val endIdx = upIndex(trace, def.to, 0) ?: return null
        // The last time it climbed through "from" before reaching "to".
        var i = endIdx - 1
        while (i >= 0 && trace[i].speed >= def.from) i--
        if (i < 0) return null // already above "from" when the trace starts: can't time it
        val start = firstUp(trace, def.from, i) ?: return null
        val end = lerpT(trace, endIdx, def.to) { it.speed }
        return if (start > end) null else start to end
    }

    private fun braking(trace: List<TracePoint>, def: MetricDef): Pair<Double, Double>? {
        val peak = trace.indices.maxBy { trace[it].speed }
        if (trace[peak].speed < def.from) return null
        val stop = (peak until trace.size).firstOrNull { trace[it].speed < STOPPED } ?: return null
        var i = stop
        while (i > peak && trace[i].speed < def.from) i--
        val a = trace[i]
        val b = trace[i + 1]
        val f = if (a.speed == b.speed) 0.0 else ((a.speed - def.from) / (a.speed - b.speed)).coerceIn(0.0, 1.0)
        // Stopped is under 0.3 m/s, as in RunAnalysis; the moment it got there is interpolated.
        return a.t + f * (b.t - a.t) to lerpT(trace, stop, STOPPED) { it.speed }
    }

    /** Index of the first point at or after [from] where speed has just reached [v]. */
    private fun upIndex(trace: List<TracePoint>, v: Double, from: Int): Int? =
        (maxOf(1, from) until trace.size).firstOrNull { trace[it].speed >= v && trace[it - 1].speed < v }

    private fun firstUp(trace: List<TracePoint>, v: Double, from: Int): Double? =
        upIndex(trace, v, from)?.let { lerpT(trace, it, v) { p -> p.speed } }

    private fun distanceAt(trace: List<TracePoint>, d: Double): Double? =
        (1 until trace.size).firstOrNull { trace[it].distance >= d && trace[it - 1].distance < d }?.let { lerpT(trace, it, d) { p -> p.distance } }

    /** Time between point [i]-1 and [i] where [value] reaches [target]. */
    private inline fun lerpT(trace: List<TracePoint>, i: Int, target: Double, value: (TracePoint) -> Double): Double {
        val a = trace[i - 1]
        val b = trace[i]
        val va = value(a)
        val vb = value(b)
        val f = if (vb == va) 0.0 else ((target - va) / (vb - va)).coerceIn(0.0, 1.0)
        return a.t + f * (b.t - a.t)
    }

    fun speedAt(trace: List<TracePoint>, t: Double): Double = sample(trace, t) { it.speed }

    fun distAt(trace: List<TracePoint>, t: Double): Double = sample(trace, t) { it.distance }

    private inline fun sample(trace: List<TracePoint>, t: Double, value: (TracePoint) -> Double): Double {
        if (t <= trace.first().t) return value(trace.first())
        if (t >= trace.last().t) return value(trace.last())
        val i = trace.indexOfFirst { it.t >= t }
        val a = trace[i - 1]
        val b = trace[i]
        val f = if (b.t == a.t) 0.0 else (t - a.t) / (b.t - a.t)
        return value(a) + (value(b) - value(a)) * f
    }
}

/** Your custom figures, kept as short text in the racing prefs (the racing database has no migrations yet). */
object CustomRunPrefs {
    private const val FILE = "racing"
    private const val KEY = "custom_runs"

    fun load(context: Context): List<CustomRun> =
        CustomRuns.decode(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(context: Context, list: List<CustomRun>) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY, CustomRuns.encode(list)) }
}
