package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The business logbook the Canada Revenue Agency (and Revenu Québec) ask for: for each
 * business drive, the date, where it went, why, and the kilometres; and for the year, each
 * car's total kilometres so the business share can be worked out.
 *
 * A car's total counts every drive in it, whoever drove, since the tax rules use the car's
 * whole use. Business drives are only the ones you drove and marked business. Drives not
 * marked count as personal, so nothing is claimed by accident.
 */
object Logbook {

    /** The CRA's reasonable per-km allowance rates (provinces): first 5,000 business km, then the rest. */
    data class Rates(val first5000: Double, val after: Double)

    private val ratesByYear = mapOf(
        2025 to Rates(0.72, 0.66),
        2026 to Rates(0.73, 0.67),
    )

    /** That year's rates, or the latest known ones for a year not listed yet. */
    fun ratesFor(year: Int): Rates =
        ratesByYear[year] ?: ratesByYear.entries.filter { it.key <= year }.maxByOrNull { it.key }?.value
            ?: ratesByYear.getValue(ratesByYear.keys.min())

    /** What the business kilometres come to at the CRA allowance rates: an estimate, not tax advice. */
    fun allowanceValue(businessKm: Double, rates: Rates): Double =
        minOf(businessKm, 5000.0) * rates.first5000 + maxOf(businessKm - 5000.0, 0.0) * rates.after

    data class CarYear(val car: Car?, val totalKm: Double, val businessKm: Double) {
        val businessShare: Double get() = if (totalKm > 0) businessKm / totalKm else 0.0
    }

    data class Year(val year: Int, val businessTrips: List<Trip>, val cars: List<CarYear>, val rates: Rates) {
        val businessKm: Double get() = cars.sumOf { it.businessKm }
        val value: Double get() = allowanceValue(businessKm, rates)
    }

    fun isBusiness(trip: Trip) = trip.countsAsMine && trip.tripPurpose == TripPurpose.BUSINESS

    fun year(year: Int, trips: List<Trip>, cars: List<Car>, zone: ZoneId): Year {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val inYear = trips.filter { it.deletedAt == null && it.endTime != null && it.startTime in start until end }
        val business = inYear.filter(::isBusiness).sortedBy { it.startTime }
        val byCar = inYear.filter { it.countsForCar }.groupBy { it.carId }
        val carYears = byCar.map { (carId, list) ->
            CarYear(
                car = cars.firstOrNull { it.id == carId },
                totalKm = list.sumOf { it.distanceMeters } / 1000,
                businessKm = list.filter(::isBusiness).sumOf { it.distanceMeters } / 1000,
            )
        }.sortedByDescending { it.totalKm }
        return Year(year, business, carYears, ratesFor(year))
    }

    /**
     * The logbook as a spreadsheet: one row per business drive, then each car's totals.
     * [placeOf] names where a drive started and ended ("Home", "Client site", or coordinates).
     */
    fun csv(y: Year, cars: List<Car>, zone: ZoneId, placeOf: (Trip) -> Pair<String?, String?>): String {
        val names = cars.associate { it.id to it.name }
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val time = DateTimeFormatter.ofPattern("HH:mm")
        fun num(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v)
        fun row(vararg cells: String?) = cells.joinToString(",") { CsvExport.escape(it) }
        val lines = mutableListOf(
            row("Business logbook ${y.year}"),
            row("Date", "Start", "End", "Car", "From", "To", "Reason", "Distance (km)"),
        )
        y.businessTrips.forEach { t ->
            val s = Instant.ofEpochMilli(t.startTime).atZone(zone)
            val e = Instant.ofEpochMilli(t.endTime!!).atZone(zone)
            val (from, to) = placeOf(t)
            lines += row(
                date.format(s), time.format(s), time.format(e), t.carId?.let { names[it] },
                from, to, t.purposeNote, num(t.distanceMeters / 1000, 2),
            )
        }
        lines += ""
        lines += row("Car", "Total km", "Business km", "Business use (%)")
        y.cars.forEach { c ->
            lines += row(c.car?.name ?: "No car", num(c.totalKm), num(c.businessKm), num(c.businessShare * 100))
        }
        lines += ""
        lines += row(
            "Business km at the CRA allowance rate " +
                "(${num(y.rates.first5000 * 100, 0)}¢/km for the first 5,000, ${num(y.rates.after * 100, 0)}¢ after)",
            String.format(Locale.US, "$%.2f", y.value),
        )
        lines += row("An estimate, not tax advice. Add each car's odometer at the start and end of the year.")
        return lines.joinToString("\r\n") + "\r\n"
    }
}
