package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * What a car really costs to run: fuel, maintenance and everything else you enter
 * (insurance, payments, parking...), over the last twelve months or since its first record
 * if that's shorter, per month and per kilometre driven in the same period.
 */
object TrueCost {
    data class Summary(
        val months: Int,
        val fuel: Double,
        val maintenance: Double,
        val byCategory: Map<ExpenseCategory, Double>,
        val km: Double,
    ) {
        val other: Double get() = byCategory.values.sum()
        val total: Double get() = fuel + maintenance + other
        val perMonth: Double get() = total / months
        val perKm: Double? get() = if (km > 0) total / km else null
    }

    /**
     * How many times [expense] was paid in [from, until): once if it's a one-off inside the
     * window, or once for each month it recurred in, on the same day of the month.
     */
    fun occurrences(expense: CarExpense, from: Long, until: Long, zone: ZoneId): Int {
        if (!expense.monthly) return if (expense.time in from until until) 1 else 0
        val stop = minOf(until, expense.endTime?.plus(1) ?: Long.MAX_VALUE)
        val start = Instant.ofEpochMilli(expense.time).atZone(zone)
        var count = 0
        var n = 0L
        while (true) {
            val at = start.plusMonths(n++).toInstant().toEpochMilli()
            if (at >= stop) break
            if (at >= from) count++
        }
        return count
    }

    fun summarise(
        carId: Long,
        expenses: List<CarExpense>,
        fuelUps: List<FuelUp>,
        logs: List<MaintenanceLog>,
        trips: List<Trip>,
        now: Long,
        zone: ZoneId,
        charges: List<com.dannylombardo.gpstracker.data.Charge> = emptyList(),
    ): Summary? {
        // Charging is an electric car's fuel, so it's counted under fuel.
        val plugged = charges.filter { it.carId == carId }
        val mine = expenses.filter { it.carId == carId }
        val fills = fuelUps.filter { it.carId == carId && it.deletedAt == null }
        val jobs = logs.filter { it.carId == carId }
        val drives = trips.filter { it.carId == carId && it.countsForCar && it.deletedAt == null && it.endTime != null }
        val earliest = listOfNotNull(
            mine.minOfOrNull { it.time }, fills.minOfOrNull { it.time }, plugged.minOfOrNull { it.time }, jobs.minOfOrNull { it.time }, drives.minOfOrNull { it.startTime },
        ).minOrNull() ?: return null
        val nowAt = Instant.ofEpochMilli(now).atZone(zone)
        val yearAgo = nowAt.minusMonths(12).toInstant().toEpochMilli()
        val from = maxOf(earliest, yearAgo)
        val until = now + 1
        val months = (YearMonth.from(Instant.ofEpochMilli(from).atZone(zone)).until(YearMonth.from(nowAt), java.time.temporal.ChronoUnit.MONTHS) + 1)
            .toInt().coerceIn(1, 12)
        val byCategory = mine.groupBy { ExpenseCategory.of(it.category) }
            .mapValues { (_, list) -> list.sumOf { it.amount * occurrences(it, from, until, zone) } }
            .filterValues { it > 0 }
        return Summary(
            months = months,
            fuel = fills.filter { it.time in from until until }.sumOf { it.totalCost } +
                plugged.filter { it.time in from until until }.sumOf { it.cost },
            maintenance = jobs.filter { it.time in from until until }.sumOf { it.cost ?: 0.0 },
            byCategory = byCategory,
            km = drives.filter { it.startTime in from until until }.sumOf { it.distanceMeters } / 1000,
        )
    }
}
