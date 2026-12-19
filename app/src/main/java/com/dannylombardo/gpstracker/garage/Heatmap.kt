package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max

/**
 * Your personal driving heatmap: every road you've driven, hotter the more drives used
 * it. Worked out on the phone from the recorded routes and nothing else.
 *
 * Each route is laid over a grid of [CELL_M] metre squares. Moving from one square to the
 * next is a "step"; a step counts once per drive, however slowly that drive crawled
 * through it, so the heat is how many drives took a road, not how long you sat on it.
 * Steps are then joined back into lines, one per heat level, for the map to draw.
 */
object Heatmap {
    /** Small enough to follow a road, big enough that GPS wobble lands two drives on the same squares. */
    const val CELL_M = 30.0

    /** A jump longer than this between two fixes is a GPS gap (a tunnel, a lost signal), not a road: it isn't drawn. */
    const val MAX_GAP_M = 400.0

    private const val METERS_PER_DEGREE = 111_195.0

    /** How far back the map looks. */
    enum class Period(private val key: String, val days: Long?) {
        MONTH("lg_heatmap_month", 30),
        QUARTER("lg_heatmap_quarter", 91),
        YEAR("lg_heatmap_year", 365),
        ALL("lg_heatmap_all", null),
        ;

        val label: String get() = Words.get(key)

        /** The earliest drive start that counts, in epoch millis, or null for everything. */
        fun since(nowMillis: Long): Long? = days?.let { nowMillis - it * 86_400_000L }
    }

    data class Point(val lat: Double, val lon: Double)

    /** How many drives a step needs for each heat level, coolest first. */
    val LEVEL_FROM = listOf(1, 2, 5, 15)

    fun levelOf(drives: Int): Int = LEVEL_FROM.indexOfLast { drives >= it }.coerceAtLeast(0)

    data class Line(val level: Int, val points: List<Point>)

    data class Result(
        /** Coolest lines first, so the hottest are drawn on top. */
        val lines: List<Line>,
        val south: Double,
        val west: Double,
        val north: Double,
        val east: Double,
        val drives: Int,
        /** The most drives any one step of road has seen. */
        val busiest: Int,
        /** Length of road covered at least once, in km (each step counted once). */
        val roadKm: Double,
    ) {
        val isEmpty: Boolean get() = lines.isEmpty()
    }

    /**
     * The grid: square cells [CELL_M] across at [refLat]. One grid is shared by every route
     * so the same road always lands on the same cells.
     */
    class Grid(refLat: Double, val cell: Double = CELL_M) {
        private val dLat = cell / METERS_PER_DEGREE
        private val dLon = cell / (METERS_PER_DEGREE * max(0.2, cos(Math.toRadians(refLat))))

        fun x(lon: Double) = floor(lon / dLon).toInt()
        fun y(lat: Double) = floor(lat / dLat).toInt()

        /** The middle of cell ([x], [y]). */
        fun center(x: Int, y: Int) = Point((y + 0.5) * dLat, (x + 0.5) * dLon)

        fun meters(ax: Int, ay: Int, bx: Int, by: Int): Double = Math.hypot((bx - ax).toDouble(), (by - ay).toDouble()) * cell
    }

    fun key(x: Int, y: Int): Long = (x.toLong() shl 32) or (y.toLong() and 0xFFFFFFFFL)
    fun xOf(key: Long): Int = (key shr 32).toInt()
    fun yOf(key: Long): Int = key.toInt()

    /**
     * The cells one route passes through, in order, with every cell next to the one before
     * it (straight, sideways or diagonal). A gap in the GPS shows as [BREAK], so no step
     * is made across it.
     */
    fun cells(route: List<Point>, grid: Grid): LongArray {
        val out = ArrayList<Long>(route.size)
        var px = 0
        var py = 0
        var has = false
        for (p in route) {
            val x = grid.x(p.lon)
            val y = grid.y(p.lat)
            if (!has) {
                out += key(x, y)
            } else if (x != px || y != py) {
                if (grid.meters(px, py, x, y) > MAX_GAP_M) {
                    out += BREAK
                    out += key(x, y)
                } else {
                    // Walk the straight line between the two cells one cell at a time.
                    val steps = max(abs(x - px), abs(y - py))
                    for (i in 1..steps) {
                        val cx = px + Math.round((x - px) * i.toDouble() / steps).toInt()
                        val cy = py + Math.round((y - py) * i.toDouble() / steps).toInt()
                        out += key(cx, cy)
                    }
                }
            }
            px = x
            py = y
            has = true
        }
        return out.toLongArray()
    }

    /** Marks a GPS gap inside [cells]' output. No real cell has this key. */
    const val BREAK = Long.MIN_VALUE

    private data class Step(val a: Long, val b: Long)

    /** The same step whichever way it was driven. */
    private fun step(a: Long, b: Long) = if (a <= b) Step(a, b) else Step(b, a)

    /** Builds the heatmap from each drive's [cells]. */
    fun build(routes: List<LongArray>, grid: Grid): Result {
        val counts = HashMap<Step, Int>()
        for (route in routes) {
            val seen = HashSet<Step>()
            for (i in 1 until route.size) {
                val a = route[i - 1]
                val b = route[i]
                if (a == BREAK || b == BREAK || a == b) continue
                // Once per drive, however often it went up and down the same street.
                if (seen.add(step(a, b))) counts.merge(step(a, b), 1, Int::plus)
            }
        }
        if (counts.isEmpty()) return Result(emptyList(), 0.0, 0.0, 0.0, 0.0, routes.count { it.isNotEmpty() }, 0, 0.0)

        // Join steps back into lines: follow each route, and keep a line going while the
        // next step is new and at the same heat.
        val drawn = HashSet<Step>()
        val lines = ArrayList<Line>()
        for (route in routes) {
            var current: ArrayList<Long>? = null
            var level = -1
            fun flush() {
                current?.takeIf { it.size >= 2 }?.let { keys -> lines += Line(level, keys.map { grid.center(xOf(it), yOf(it)) }) }
                current = null
            }
            for (i in 1 until route.size) {
                val a = route[i - 1]
                val b = route[i]
                if (a == BREAK || b == BREAK || a == b) {
                    flush()
                    continue
                }
                val s = step(a, b)
                if (!drawn.add(s)) {
                    flush()
                    continue
                }
                val l = levelOf(counts.getValue(s))
                val line = current
                if (line != null && l == level && line.last() == a) {
                    line += b
                } else {
                    flush()
                    level = l
                    current = arrayListOf(a, b)
                }
            }
            flush()
        }
        var south = Double.MAX_VALUE
        var west = Double.MAX_VALUE
        var north = -Double.MAX_VALUE
        var east = -Double.MAX_VALUE
        for (line in lines) for (p in line.points) {
            south = minOf(south, p.lat)
            north = maxOf(north, p.lat)
            west = minOf(west, p.lon)
            east = maxOf(east, p.lon)
        }
        val meters = counts.keys.sumOf { grid.meters(xOf(it.a), yOf(it.a), xOf(it.b), yOf(it.b)) }
        return Result(lines.sortedBy { it.level }, south, west, north, east, routes.count { it.isNotEmpty() }, counts.values.max(), meters / 1000)
    }

    /** Convenience for small inputs and tests: routes straight to a heatmap, on a grid set at the first point. */
    fun of(routes: List<List<Point>>): Result {
        val first = routes.firstNotNullOfOrNull { it.firstOrNull() } ?: return build(emptyList(), Grid(45.0))
        val grid = Grid(first.lat)
        return build(routes.map { cells(it, grid) }, grid)
    }

    /**
     * Where [p] lands in a [width] by [height] picture that shows [r] whole with [padding]
     * around it, keeping the map's proportions (so the share picture isn't stretched).
     */
    fun project(p: Point, r: Result, width: Float, height: Float, padding: Float): Pair<Float, Float> {
        val midLat = (r.south + r.north) / 2
        val k = cos(Math.toRadians(midLat))
        val spanX = max((r.east - r.west) * k, 1e-9)
        val spanY = max(r.north - r.south, 1e-9)
        val scale = minOf((width - 2 * padding) / spanX, (height - 2 * padding) / spanY)
        val x = width / 2 + ((p.lon - (r.west + r.east) / 2) * k * scale).toFloat()
        val y = height / 2 - ((p.lat - midLat) * scale).toFloat()
        return x to y
    }
}
