package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.OdometerReading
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
 *
 * Each car's odometer at the start and end of the year comes from the readings you typed
 * in around New Year ([OdometerLog]); tolls and parking on business drives are listed and
 * totalled, since they can be claimed on top of the per-km amount.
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

    data class CarYear(
        val car: Car?,
        val totalKm: Double,
        val businessKm: Double,
        val odometerStart: Double? = null,
        val odometerEnd: Double? = null,
    ) {
        val businessShare: Double get() = if (totalKm > 0) businessKm / totalKm else 0.0

        /** The year's kilometres by the odometer, when both readings are in. */
        val odometerKm: Double?
            get() = if (odometerStart != null && odometerEnd != null && odometerEnd >= odometerStart) odometerEnd - odometerStart else null
    }

    data class Year(val year: Int, val businessTrips: List<Trip>, val cars: List<CarYear>, val rates: Rates) {
        val businessKm: Double get() = cars.sumOf { it.businessKm }
        val value: Double get() = allowanceValue(businessKm, rates)
        val tolls: Double get() = businessTrips.sumOf { it.tollCost ?: 0.0 }
        val parking: Double get() = businessTrips.sumOf { it.parkingCost ?: 0.0 }
    }

    fun isBusiness(trip: Trip) = trip.countsAsMine && trip.tripPurpose == TripPurpose.BUSINESS

    fun year(
        year: Int,
        trips: List<Trip>,
        cars: List<Car>,
        zone: ZoneId,
        readings: List<OdometerReading> = emptyList(),
    ): Year {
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
                odometerStart = OdometerLog.startOf(year, carId, readings, zone)?.km,
                odometerEnd = OdometerLog.endOf(year, carId, readings, zone)?.km,
            )
        }.sortedByDescending { it.totalKm }
        return Year(year, business, carYears, ratesFor(year))
    }

    /**
     * The logbook as a spreadsheet: one row per business drive, then each car's totals.
     * [placeOf] names where a drive started and ended ("Home", "Client site", or coordinates).
     */
    /**
     * Whether the logbook is written in miles. In Canada it's always kilometres, which is
     * what the CRA asks for, whatever units the app shows; elsewhere it follows the app.
     */
    fun inMiles(country: String, units: com.dannylombardo.gpstracker.data.UnitSystem): Boolean =
        !country.equals("CA", ignoreCase = true) && units.usesMiles

    fun csv(y: Year, cars: List<Car>, zone: ZoneId, miles: Boolean = false, placeOf: (Trip) -> Pair<String?, String?>): String {
        // Kilometres as stored, or miles for a logbook kept outside Canada.
        val unit = if (miles) "mi" else "km"
        fun dist(km: Double) = if (miles) km / com.dannylombardo.gpstracker.data.Units.KM_PER_MILE else km
        val names = cars.associate { it.id to it.name }
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val time = DateTimeFormatter.ofPattern("HH:mm")
        fun num(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v)
        fun row(vararg cells: String?) = cells.joinToString(",") { CsvExport.escape(it) }
        val lines = mutableListOf(
            row(Words.get("lg_logbook_title", y.year)),
            row(Words.get("lg_col_date"), Words.get("lg_col_start"), Words.get("lg_col_end"), Words.get("lg_col_car"), Words.get("lg_col_from"), Words.get("lg_col_to"), Words.get("lg_col_reason"), Words.get("lg_col_distance", unit), Words.get("lg_col_tolls"), Words.get("lg_col_parking")),
        )
        y.businessTrips.forEach { t ->
            val s = Instant.ofEpochMilli(t.startTime).atZone(zone)
            val e = Instant.ofEpochMilli(t.endTime!!).atZone(zone)
            val (from, to) = placeOf(t)
            lines += row(
                date.format(s), time.format(s), time.format(e), t.carId?.let { names[it] },
                from, to, t.purposeNote, num(dist(t.distanceMeters / 1000), 2),
                t.tollCost?.let { num(it, 2) }, t.parkingCost?.let { num(it, 2) },
            )
        }
        if (y.tolls > 0 || y.parking > 0) {
            lines += row(Words.get("lg_col_total"), null, null, null, null, null, null, null, num(y.tolls, 2), num(y.parking, 2))
        }
        lines += ""
        lines += row(
            Words.get("lg_col_car"), Words.get("lg_logbook_total_unit", unit), Words.get("lg_logbook_business_unit", unit), Words.get("lg_logbook_business_use", "%"),
            Words.get("lg_logbook_odo_jan"), Words.get("lg_logbook_odo_dec"), if (miles) Words.get("lg_logbook_miles_by_odo") else Words.get("lg_logbook_km_by_odo"),
        )
        y.cars.forEach { c ->
            lines += row(
                c.car?.name ?: Words.get("lg_no_car"), num(dist(c.totalKm)), num(dist(c.businessKm)), num(c.businessShare * 100),
                c.odometerStart?.let { num(dist(it), 0) }, c.odometerEnd?.let { num(dist(it), 0) }, c.odometerKm?.let { num(dist(it), 0) },
            )
        }
        lines += ""
        lines += row(
            Words.get("lg_logbook_cra", num(y.rates.first5000 * 100, 0), num(y.rates.after * 100, 0)),
            String.format(Locale.US, "$%.2f", y.value),
        )
        if (y.tolls > 0 || y.parking > 0) {
            lines += row(
                Words.get("lg_logbook_tolls"),
                String.format(Locale.US, "$%.2f", y.tolls + y.parking),
            )
        }
        if (!miles) lines += row(Words.get("lg_logbook_km_note"))
        val missing = y.cars.filter { it.odometerKm == null }.map { it.car?.name ?: Words.get("lg_no_car") }
        lines += row(
            if (missing.isEmpty()) {
                Words.get("lg_logbook_estimate")
            } else {
                Words.get("lg_logbook_estimate_missing", missing.joinToString(", "))
            },
        )
        return lines.joinToString("\r\n") + "\r\n"
    }
}
