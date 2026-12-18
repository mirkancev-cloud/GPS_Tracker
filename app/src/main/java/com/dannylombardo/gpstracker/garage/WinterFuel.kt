package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * The winter fuel penalty: how much more fuel this car really uses from December to March
 * than from June to September, and what that costs a month. Every car is thirstier in the
 * cold; seeing the number explains a higher winter fuel bill. Pure Kotlin so it can be tested.
 */
object WinterFuel {
    /** Full-tank readings needed in each season before the two are compared. */
    const val MIN_READINGS = 2

    val winterMonths = setOf(12, 1, 2, 3)
    val summerMonths = setOf(6, 7, 8, 9)

    private const val MONTH_MS = 30.44 * 24 * 60 * 60_000

    data class Penalty(
        val winterLitresPer100Km: Double,
        val summerLitresPer100Km: Double,
        /** How much thirstier winter is, in percent (can be zero or negative for an unusual car). */
        val percentMore: Int,
        /** Kilometres driven in a typical winter month. */
        val winterKmPerMonth: Double,
        val extraLitresPerMonth: Double,
        /** The extra in dollars a month, when a price per litre is known. */
        val extraCostPerMonth: Double?,
    )

    /** Why, in plain words. */
    val reasons: List<String> = listOf(
        "A cold engine runs rich until it warms up, and short winter trips never get there.",
        "Winter gasoline has a little less energy per litre.",
        "Winter tires, cold thick oil and slush all add drag; tire pressure drops in the cold too.",
        "Idling to warm up or defrost burns fuel without adding kilometres.",
    )

    fun penalty(intervals: List<FuelEconomy.Interval>, pricePerLitre: Double?, zone: ZoneId): Penalty? {
        // A reading belongs to the season it ended in.
        fun inSeason(months: Set<Int>) = intervals.filter {
            it.distanceMeters > 0 && Instant.ofEpochMilli(it.endTime).atZone(zone).monthValue in months
        }
        val winter = inSeason(winterMonths)
        val summer = inSeason(summerMonths)
        if (winter.size < MIN_READINGS || summer.size < MIN_READINGS) return null
        // Litres over distance for the whole season, so a long tank counts for more than a short one.
        fun litresPer100(list: List<FuelEconomy.Interval>) = list.sumOf { it.litres } / (list.sumOf { it.distanceMeters } / 100_000)
        val winterRate = litresPer100(winter)
        val summerRate = litresPer100(summer)
        val winterMillis = winter.sumOf { (it.endTime - it.startTime).coerceAtLeast(0) }
        if (summerRate <= 0 || winterMillis <= 0) return null
        val kmPerMonth = winter.sumOf { it.distanceMeters } / 1000 / (winterMillis / MONTH_MS)
        val extraLitres = (winterRate - summerRate) / 100 * kmPerMonth
        return Penalty(
            winterLitresPer100Km = winterRate,
            summerLitresPer100Km = summerRate,
            percentMore = ((winterRate / summerRate - 1) * 100).roundToInt(),
            winterKmPerMonth = kmPerMonth,
            extraLitresPerMonth = extraLitres,
            extraCostPerMonth = pricePerLitre?.takeIf { it > 0 }?.let { extraLitres * it },
        )
    }
}
