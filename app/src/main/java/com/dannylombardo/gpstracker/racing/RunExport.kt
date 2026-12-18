package com.dannylombardo.gpstracker.racing

import java.time.Instant
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

/** One recorded position: seconds since the run or lap started, where, and the GPS speed (m/s) when known. */
data class PathSample(val t: Double, val lat: Double, val lon: Double, val speed: Double? = null)

/**
 * Where a run or lap went, kept as a small text file beside the racing database (which
 * only stores a run's speed trace). Runs and laps saved before this existed have none,
 * so they export to CSV but not GPX.
 */
object RunPaths {
    fun encode(list: List<PathSample>): String = list.joinToString("\n") { p ->
        listOf(num(p.t, 3), num(p.lat, 7), num(p.lon, 7), p.speed?.let { num(it, 3) } ?: "").joinToString(",")
    }

    fun decode(text: String?): List<PathSample> = text.orEmpty().lineSequence().mapNotNull { line ->
        val f = line.split(',')
        if (f.size < 3) return@mapNotNull null
        PathSample(f[0].toDoubleOrNull() ?: return@mapNotNull null, f[1].toDoubleOrNull() ?: return@mapNotNull null, f[2].toDoubleOrNull() ?: return@mapNotNull null, f.getOrNull(3)?.toDoubleOrNull())
    }.toList()

    /** A run's fixes from the moment the clock started. */
    fun ofRun(fixes: List<Fix>, startT: Double): List<PathSample> =
        fixes.filter { it.t >= startT }.map { PathSample(it.t - startT, it.lat, it.lon, it.speed) }

    /** A lap's path (flat metres around the start line at [lat0], [lon0]) turned back into coordinates. */
    fun ofLap(path: List<PathPoint>, lat0: Double, lon0: Double): List<PathSample> {
        val ky = LocalFrame.EARTH * Math.PI / 180
        val kx = cos(Math.toRadians(lat0)) * ky
        return path.map { PathSample(it.t, lat0 + it.y / ky, lon0 + it.x / kx) }
    }

    /** Metres along the path at each sample, and the speed there (the GPS's, else from the positions). */
    fun measured(path: List<PathSample>): List<TracePoint> {
        if (path.isEmpty()) return emptyList()
        val frame = LocalFrame(path.first().lat, path.first().lon)
        var d = 0.0
        return path.mapIndexed { i, p ->
            var speed = p.speed
            if (i > 0) {
                val q = path[i - 1]
                val step = hypot(frame.x(p.lon) - frame.x(q.lon), frame.y(p.lat) - frame.y(q.lat))
                d += step
                if (speed == null) speed = if (p.t > q.t) step / (p.t - q.t) else 0.0
            }
            TracePoint(p.t, speed ?: 0.0, d)
        }.let { list ->
            // The first point has no step behind it: borrow the second one's speed.
            if (path.first().speed == null && list.size > 1) listOf(list[0].copy(speed = list[1].speed)) + list.drop(1) else list
        }
    }

    private fun num(v: Double, places: Int) = String.format(Locale.US, "%.${places}f", v).trimEnd('0').trimEnd('.').ifEmpty { "0" }

    private fun file(context: android.content.Context, key: String) = java.io.File(java.io.File(context.filesDir, "racing_paths"), "$key.csv")

    fun runKey(runId: Long) = "run-$runId"

    fun lapKey(lapId: Long) = "lap-$lapId"

    fun save(context: android.content.Context, key: String, path: List<PathSample>) {
        if (path.size < 2) return
        runCatching {
            val f = file(context, key)
            f.parentFile?.mkdirs()
            f.writeText(encode(path))
        }
    }

    fun load(context: android.content.Context, key: String): List<PathSample> =
        runCatching { file(context, key).takeIf { it.exists() }?.readText() }.getOrNull().let(::decode)

    fun delete(context: android.content.Context, key: String) {
        runCatching { file(context, key).delete() }
    }
}

/** Writes runs and lap sessions as GPX (for maps and video overlays) and CSV (for spreadsheets). */
object RunExport {
    /** One GPX track segment: when its first point was recorded, and the points. */
    data class Segment(val name: String, val startMillis: Long, val path: List<PathSample>)

    /** GPX 1.1 with a time, position and speed (m/s, as a standard extension) on every point. */
    fun gpx(name: String, segments: List<Segment>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Driven\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("  <trk>\n    <name>").append(xml(name)).append("</name>\n")
        segments.filter { it.path.isNotEmpty() }.forEach { seg ->
            append("    <trkseg>\n")
            seg.path.forEach { p ->
                append("      <trkpt lat=\"").append(fixed(p.lat, 7)).append("\" lon=\"").append(fixed(p.lon, 7)).append("\">")
                append("<time>").append(Instant.ofEpochMilli(seg.startMillis + Math.round(p.t * 1000))).append("</time>")
                p.speed?.let { append("<extensions><speed>").append(fixed(it, 2)).append("</speed></extensions>") }
                append("</trkpt>\n")
            }
            append("    </trkseg>\n")
        }
        append("  </trk>\n</gpx>\n")
    }

    /** A run's trace: seconds, speed both ways, forward g and metres, ten rows a second. */
    fun runCsv(trace: List<TracePoint>): String = buildString {
        append("time_s,speed_kmh,speed_mph,g,distance_m\n")
        trace.forEachIndexed { i, p ->
            append(fixed(p.t, 2)).append(',').append(fixed(p.speed / KMH, 2)).append(',').append(fixed(p.speed / MPH, 2)).append(',')
            append(fixed(gAt(trace, i), 3)).append(',').append(fixed(p.distance, 2)).append('\n')
        }
    }

    /**
     * A lap session: one row per lap, then (for laps whose path was saved) every recorded
     * point with its time into the lap, speed, g and distance.
     */
    fun sessionCsv(laps: List<LapRecord>, paths: Map<Long, List<PathSample>>): String = buildString {
        val sectorCount = laps.maxOfOrNull { RacingCodec.numbers(it.sectors).size } ?: 0
        append("lap,time_s,top_kmh,min_kmh")
        for (i in 1..sectorCount) append(",sector").append(i).append("_s")
        append('\n')
        laps.forEach { lap ->
            append(lap.number).append(',').append(fixed(lap.time, 3)).append(',').append(fixed(lap.topSpeed / KMH, 1)).append(',').append(fixed(lap.minSpeed / KMH, 1))
            val sectors = RacingCodec.numbers(lap.sectors)
            for (i in 0 until sectorCount) append(',').append(sectors.getOrNull(i)?.let { fixed(it, 3) } ?: "")
            append('\n')
        }
        val withPath = laps.filter { !paths[it.id].isNullOrEmpty() }
        if (withPath.isNotEmpty()) {
            append("\nlap,time_s,speed_kmh,g,distance_m\n")
            withPath.forEach { lap ->
                val trace = RunPaths.measured(paths.getValue(lap.id))
                trace.forEachIndexed { i, p ->
                    append(lap.number).append(',').append(fixed(p.t, 2)).append(',').append(fixed(p.speed / KMH, 2)).append(',')
                    append(fixed(gAt(trace, i), 3)).append(',').append(fixed(p.distance, 1)).append('\n')
                }
            }
        }
    }

    /** Forward g at point [i], from the speed either side of it (negative while braking). */
    fun gAt(trace: List<TracePoint>, i: Int): Double {
        val a = trace[(i - 1).coerceAtLeast(0)]
        val b = trace[(i + 1).coerceAtMost(trace.size - 1)]
        return if (b.t > a.t) (b.speed - a.speed) / (b.t - a.t) / G else 0.0
    }

    private fun fixed(v: Double, places: Int) = String.format(Locale.US, "%.${places}f", v)

    private fun xml(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
