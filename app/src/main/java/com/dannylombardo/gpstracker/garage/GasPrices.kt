package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Your own gas price history, GasBuddy style but from nothing but your receipts: what a
 * litre cost you month by month, and which station has been cheapest for you.
 *
 * Fill-ups in Recently deleted, and any with no price or no litres, are left out.
 * Averages are litre-weighted (total paid over total litres), so a 50 L fill counts
 * more than a 10 L top-up, the same way [FuelPlan.prices] does it.
 */
object GasPrices {
    /** How many months the trend shows at most. */
    const val MONTHS = 12

    data class Month(
        val month: YearMonth,
        val averagePrice: Double,
        val lowestPrice: Double,
        val highestPrice: Double,
        val fillUps: Int,
        val litres: Double,
    )

    data class Station(
        /** The name as you last saw it written. */
        val name: String,
        val averagePrice: Double,
        val visits: Int,
        val litres: Double,
    )

    data class Summary(
        /** Months with fill-ups, oldest first, the latest [MONTHS] at most. */
        val months: List<Month>,
        /** Litre-weighted average over every fill-up, not just the months shown. */
        val overallAverage: Double,
        /**
         * Where you've paid least on average, or null unless at least two different
         * stations have names (one station can't be the cheapest of one).
         */
        val cheapestStation: Station?,
        /** How much less a litre costs there than your overall average. */
        val cheapestStationSaving: Double?,
        /** How many named stations were compared. */
        val stationsCompared: Int,
    ) {
        val latest: Month? get() = months.lastOrNull()

        /** The latest month's average against the month before it that has fill-ups: +0.05 is 5 cents a litre more. */
        val changeFromPreviousMonth: Double?
            get() = if (months.size >= 2) months[months.size - 1].averagePrice - months[months.size - 2].averagePrice else null
    }

    /** Null when there's no usable fill-up at all. */
    fun of(fuelUps: List<FuelUp>, zone: ZoneId): Summary? {
        val usable = fuelUps.filter { it.deletedAt == null && it.pricePerLitre > 0 && it.litres > 0 }
        if (usable.isEmpty()) return null
        val months = usable
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.time).atZone(zone)) }
            .toSortedMap()
            .map { (month, list) ->
                Month(
                    month = month,
                    averagePrice = weightedPrice(list),
                    lowestPrice = list.minOf { it.pricePerLitre },
                    highestPrice = list.maxOf { it.pricePerLitre },
                    fillUps = list.size,
                    litres = list.sumOf { it.litres },
                )
            }
            .takeLast(MONTHS)
        val overall = weightedPrice(usable)
        // "Costco Laval" and "costco laval " are the same station.
        val stations = usable
            .filter { !it.stationName.isNullOrBlank() }
            .groupBy { it.stationName!!.trim().lowercase() }
            .map { (_, list) ->
                Station(
                    name = list.maxBy { it.time }.stationName!!.trim(),
                    averagePrice = weightedPrice(list),
                    visits = list.size,
                    litres = list.sumOf { it.litres },
                )
            }
        // Ties go to the station you've used more, then the one with the earlier name.
        val cheapest = if (stations.size >= 2) {
            stations.minWith(compareBy<Station> { it.averagePrice }.thenByDescending { it.visits }.thenBy { it.name })
        } else {
            null
        }
        return Summary(
            months = months,
            overallAverage = overall,
            cheapestStation = cheapest,
            cheapestStationSaving = cheapest?.let { overall - it.averagePrice },
            stationsCompared = stations.size,
        )
    }

    private fun weightedPrice(list: List<FuelUp>): Double = list.sumOf { it.totalCost } / list.sumOf { it.litres }
}
