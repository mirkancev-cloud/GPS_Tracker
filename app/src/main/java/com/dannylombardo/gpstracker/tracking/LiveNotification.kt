package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.Units
import java.util.Locale
import kotlin.math.abs

/**
 * What the "Recording drive" notification says, and when it's worth redrawing it.
 * Pure Kotlin so it can be tested; [DriveTrackingService] posts it.
 *
 * Redrawing a notification wakes the screen's notification shade and costs a little battery,
 * so it's only redrawn when something you'd notice changed (another 0.1 km, another minute,
 * the speed moving by a few km/h, or the car stopping), and never more often than every
 * [MIN_GAP_MS].
 */
object LiveNotification {
    /** At most one redraw this often. */
    const val MIN_GAP_MS = 5_000L

    /** How often the service checks, so the minutes and "stopped" show even with no new GPS fix. */
    const val TICK_MS = 10_000L

    /** No GPS fix for this long means the car is standing still (no point is recorded while parked). */
    const val STALE_SPEED_MS = 20_000L

    /** Speed changes smaller than this aren't worth a redraw. */
    const val SPEED_STEP_KMH = 3

    /** The numbers a notification shows; two equal ones look the same. */
    data class Shown(
        val distanceTenths: Long,
        val minutes: Long,
        /** Current speed in whole km/h, or null when the car is stopped or GPS has no speed. */
        val speedKmh: Int?,
        val averageKmh: Int?,
        val topKmh: Int?,
    ) {
        fun title(words: Words): String =
            if (speedKmh != null) words.get(R.string.drv_live_title_speed, speedKmh, Units.speedUnit()) else words.get(R.string.drv_live_title_stopped)

        fun text(words: Words): String = listOfNotNull(
            Units.distanceText(distanceTenths * 100.0, words.locale),
            formatMinutes(minutes, words),
            averageKmh?.let { words.get(R.string.drv_live_average, it, Units.speedUnit()) },
            topKmh?.let { words.get(R.string.drv_live_top, it, Units.speedUnit()) },
        ).joinToString(" · ")
    }

    fun shown(
        distanceMeters: Double,
        startTime: Long,
        now: Long,
        speedMetersPerSecond: Double?,
        lastFixTime: Long?,
        averageMetersPerSecond: Double?,
        topMetersPerSecond: Double?,
    ): Shown {
        val fresh = lastFixTime != null && now - lastFixTime <= STALE_SPEED_MS
        return Shown(
            distanceTenths = (distanceMeters / 100).toLong(),
            minutes = ((now - startTime).coerceAtLeast(0) / 60_000L),
            speedKmh = speedMetersPerSecond?.takeIf { fresh }?.let { Units.speed(it.toDouble()).toInt() },
            averageKmh = averageMetersPerSecond?.let { Units.speed(it.toDouble()).toInt() },
            topKmh = topMetersPerSecond?.takeIf { it > 0 }?.let { Units.speed(it.toDouble()).toInt() },
        )
    }

    /** Whether [next] should replace [last] (shown at [lastAt]) now. */
    fun shouldUpdate(last: Shown?, lastAt: Long, next: Shown, now: Long): Boolean {
        if (last == null) return true
        if (now - lastAt < MIN_GAP_MS) return false
        if (next.distanceTenths != last.distanceTenths || next.minutes != last.minutes) return true
        val speedNow = next.speedKmh
        val speedBefore = last.speedKmh
        if ((speedNow == null) != (speedBefore == null)) return true
        return speedNow != null && speedBefore != null && abs(speedNow - speedBefore) >= SPEED_STEP_KMH
    }

    fun formatMinutes(minutes: Long, words: Words): String =
        if (minutes < 60) words.get(R.string.drv_minutes, minutes) else words.get(R.string.drv_hours_minutes, minutes / 60, minutes % 60)
}
