package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Income
import com.dannylombardo.gpstracker.data.Trip
import java.time.ZoneId

/**
 * What driving for money really made over a period: the income you entered, minus the
 * business share of what the cars cost in that time. The share is business kilometres over
 * all kilometres driven, applied to fuel, charging, maintenance and the other costs entered,
 * so a week that was half deliveries carries half that week's fuel.
 */
object GigProfit {
    data class Summary(
        val income: Double,
        val fuel: Double,
        val otherCosts: Double,
        val businessKm: Double,
        val businessMillis: Long,
        val byPlatform: Map<String, Double>,
    ) {
        val costs: Double get() = fuel + otherCosts
        val profit: Double get() = income - costs
        val perKm: Double? get() = if (businessKm > 0) profit / businessKm else null
        val perHour: Double? get() = if (businessMillis > 0) profit / (businessMillis / 3_600_000.0) else null
    }

    fun summarise(
        from: Long,
        until: Long,
        incomes: List<Income>,
        trips: List<Trip>,
        fuelUps: List<FuelUp>,
        charges: List<Charge>,
        logs: List<MaintenanceLog>,
        expenses: List<CarExpense>,
        zone: ZoneId,
    ): Summary {
        val window = from until until
        val driven = trips.filter { it.deletedAt == null && it.endTime != null && it.countsForCar && it.startTime in window }
        val business = driven.filter(Logbook::isBusiness)
        val totalKm = driven.sumOf { it.distanceMeters } / 1000
        val businessKm = business.sumOf { it.distanceMeters } / 1000
        val share = if (totalKm > 0) businessKm / totalKm else 0.0
        val energy = fuelUps.filter { it.deletedAt == null && it.time in window }.sumOf { it.totalCost } +
            charges.filter { it.time in window }.sumOf { it.cost }
        val other = logs.filter { it.time in window }.sumOf { it.cost ?: 0.0 } +
            expenses.sumOf { it.amount * TrueCost.occurrences(it, from, until, zone) }
        val earned = incomes.filter { it.time in window }
        return Summary(
            income = earned.sumOf { it.amount },
            fuel = energy * share,
            otherCosts = other * share,
            businessKm = businessKm,
            businessMillis = business.sumOf { (it.endTime ?: it.startTime) - it.startTime },
            byPlatform = earned.groupBy { it.platform?.trim()?.takeIf { p -> p.isNotEmpty() } ?: "Other" }
                .mapValues { (_, list) -> list.sumOf { it.amount } },
        )
    }
}
