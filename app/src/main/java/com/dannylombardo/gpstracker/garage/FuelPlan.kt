package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.FuelUp
import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** The monthly fuel budget, how far a tank has left, and what your own receipts say about prices. */
object FuelPlan {
    data class Budget(
        val month: YearMonth,
        val budget: Double,
        val spent: Double,
        /** Where spending lands by month end at this month's pace. */
        val projected: Double,
        val daysLeft: Int,
    ) {
        val progress: Double get() = if (budget > 0) spent / budget else 0.0
        val left: Double get() = budget - spent
        val overPace: Boolean get() = projected > budget
    }

    /** [charges] are an electric or plug-in car's fuel, so they count against the same budget. */
    fun budget(
        fuelUps: List<FuelUp>,
        monthlyBudget: Double,
        today: java.time.LocalDate,
        zone: ZoneId,
        charges: List<com.dannylombardo.gpstracker.data.Charge> = emptyList(),
    ): Budget {
        val month = YearMonth.from(today)
        val spent = fuelUps.filter { it.deletedAt == null && YearMonth.from(Instant.ofEpochMilli(it.time).atZone(zone)) == month }
            .sumOf { it.totalCost } +
            charges.filter { YearMonth.from(Instant.ofEpochMilli(it.time).atZone(zone)) == month }.sumOf { it.cost }
        val day = today.dayOfMonth
        val days = month.lengthOfMonth()
        // Early in the month one fill-up says little about pace, so don't project from it yet.
        val projected = if (day >= 7) spent / day * days else maxOf(spent, monthlyBudget * day / days)
        return Budget(month, monthlyBudget, spent, projected, days - day)
    }

    data class Range(
        val litresLeft: Double,
        val kmLeft: Double,
        val tankShare: Double,
    )

    /**
     * Roughly how much is left in the tank: a full tank, minus what the kilometres driven
     * since used at the car's usual L/100km. Null without a tank size, a full fill-up, or
     * a known consumption.
     */
    fun range(tankLitres: Double?, litresPer100Km: Double?, kmSinceLastFull: Double?, litresAddedSince: Double = 0.0): Range? {
        if (tankLitres == null || tankLitres <= 0 || litresPer100Km == null || litresPer100Km <= 0 || kmSinceLastFull == null) return null
        val used = kmSinceLastFull * litresPer100Km / 100
        // Partial fill-ups since the last full tank went back in, but a tank can't hold more than full.
        val left = (tankLitres - used + litresAddedSince).coerceIn(0.0, tankLitres)
        return Range(left, left / litresPer100Km * 100, (left / tankLitres).coerceIn(0.0, 1.0))
    }

    /** Litres put in by partial fill-ups after the last full tank: fuel the gauge has to add back. */
    fun litresAddedSinceLastFull(fuelUps: List<FuelUp>): Double {
        val live = fuelUps.filter { it.deletedAt == null }
        val lastFull = live.filter { it.isFullTank }.maxOfOrNull { it.time } ?: return 0.0
        return live.filter { !it.isFullTank && it.time > lastFull }.sumOf { it.litres }
    }

    /** Under this share of a tank, the gauge warns. */
    const val LOW_TANK_SHARE = 0.15

    /** The gauge in words, to the nearest quarter, the way you'd read a needle. */
    fun gaugeLabel(tankShare: Double): String = when {
        tankShare <= 0.02 -> Words.get("lg_gauge_empty")
        tankShare < LOW_TANK_SHARE -> Words.get("lg_gauge_nearly_empty")
        tankShare < 0.375 -> Words.get("lg_gauge_quarter")
        tankShare < 0.625 -> Words.get("lg_gauge_half")
        tankShare < 0.875 -> Words.get("lg_gauge_three_quarters")
        else -> Words.get("lg_gauge_full")
    }

    /** A tank size someone typed, if it's believable for a car (10 to 250 litres). */
    fun parseTankLitres(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 10.0..250.0 }

    data class PricePoint(val time: Long, val pricePerLitre: Double)

    data class Prices(
        val history: List<PricePoint>,
        val latest: Double?,
        val average: Double?,
        val lowest: PricePoint?,
        val highest: PricePoint?,
        /** The weekday you've paid least on, from at least two fill-ups on each day compared. */
        val cheapestDay: DayOfWeek?,
        val cheapestDaySaving: Double?,
    ) {
        /** How the last fill-up compared with your average: +0.05 is 5% dearer. */
        val latestVsAverage: Double? get() = if (latest != null && average != null && average > 0) latest / average - 1 else null
    }

    fun prices(fuelUps: List<FuelUp>, zone: ZoneId): Prices {
        val list = fuelUps.filter { it.deletedAt == null && it.pricePerLitre > 0 }.sortedBy { it.time }
        val history = list.map { PricePoint(it.time, it.pricePerLitre) }
        val litres = list.sumOf { it.litres }
        val average = if (litres > 0) list.sumOf { it.totalCost } / litres else null
        val byDay = list.groupBy { Instant.ofEpochMilli(it.time).atZone(zone).dayOfWeek }
            .filterValues { it.size >= 2 }
            .mapValues { (_, l) -> l.map { it.pricePerLitre }.average() }
        val cheapest = if (byDay.size >= 2) byDay.minByOrNull { it.value } else null
        val dearest = if (byDay.size >= 2) byDay.maxByOrNull { it.value } else null
        return Prices(
            history = history,
            latest = list.lastOrNull()?.pricePerLitre,
            average = average,
            lowest = history.minByOrNull { it.pricePerLitre },
            highest = history.maxByOrNull { it.pricePerLitre },
            cheapestDay = cheapest?.key,
            cheapestDaySaving = if (cheapest != null && dearest != null) dearest.value - cheapest.value else null,
        )
    }
}
