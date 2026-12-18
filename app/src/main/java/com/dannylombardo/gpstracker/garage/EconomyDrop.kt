package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Spots a car that has started using clearly more fuel than is normal for it, which is often
 * the first sign of something cheap to fix (soft tires, a clogged air filter).
 *
 * The last two full-tank readings are compared with the car's own usual for the same time of
 * year, because winter fuel, cold starts and winter tires make every car thirstier: readings
 * from the same months (one month either side) at least half a year earlier. Without enough
 * of those, the car's overall middle value is used. One bad tank can be a headwind or a
 * roof box, so both of the last two must be [THRESHOLD] worse. Pure Kotlin so it can be tested.
 */
object EconomyDrop {
    /** 10% worse than usual. */
    const val THRESHOLD = 0.10

    private const val MIN_SEASON_READINGS = 2
    private const val MIN_OVERALL_READINGS = 3
    private const val HALF_YEAR_MS = 182L * 24 * 60 * 60_000L

    data class Alert(
        /** The average of the last two readings, L/100km. */
        val recentLitresPer100Km: Double,
        val usualLitresPer100Km: Double,
        val percentWorse: Int,
        /** True when "usual" is this car at the same time of year, false for its overall usual. */
        val sameSeason: Boolean,
        /** The fill-up that closed the latest reading; a dismissal is remembered against it. */
        val latestFuelUpId: Long,
    )

    /** Cheap things to check first, in rough order of cost. */
    val likelyCauses: List<String> = listOf(
        "Tire pressure: a few PSI low adds drag. Free to check at any gas station.",
        "Engine air filter: a clogged one makes the engine work harder. A few minutes to swap.",
        "Spark plugs: worn plugs waste fuel, mostly on older or high-mileage engines.",
        "Oxygen sensor: a tired one makes the engine run rich, often with a check-engine light.",
    )

    fun check(intervals: List<FuelEconomy.Interval>, zone: ZoneId): Alert? {
        val readings = intervals.filter { it.litresPer100Km != null }.sortedBy { it.endTime }
        if (readings.size < 2) return null
        val lastTwo = readings.takeLast(2)
        val earlier = readings.dropLast(2)
        val latest = lastTwo.last()
        val month = monthOf(latest.endTime, zone)
        val sameSeason = earlier.filter {
            latest.endTime - it.endTime >= HALF_YEAR_MS && monthsApart(monthOf(it.endTime, zone), month) <= 1
        }
        val (baseline, seasonal) = when {
            sameSeason.size >= MIN_SEASON_READINGS -> sameSeason to true
            earlier.size >= MIN_OVERALL_READINGS -> earlier to false
            else -> return null
        }
        val usual = median(baseline.mapNotNull { it.litresPer100Km })
        val recent = lastTwo.mapNotNull { it.litresPer100Km }
        if (usual <= 0 || recent.any { it < usual * (1 + THRESHOLD) }) return null
        val average = recent.average()
        return Alert(
            recentLitresPer100Km = average,
            usualLitresPer100Km = usual,
            percentWorse = ((average / usual - 1) * 100).roundToInt(),
            sameSeason = seasonal,
            latestFuelUpId = latest.endFuelUpId,
        )
    }

    private fun monthOf(timeMillis: Long, zone: ZoneId): Int = Instant.ofEpochMilli(timeMillis).atZone(zone).monthValue

    /** Months between two calendar months going round the year, so December and January are 1 apart. */
    internal fun monthsApart(a: Int, b: Int): Int = abs(a - b).let { minOf(it, 12 - it) }

    internal fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }
}
