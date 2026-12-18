package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.Trip
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * The CO2 your driving puts out, worked out from fuel burned: a drive's kilometres
 * times the car's consumption gives litres, and every litre burned gives off a fixed
 * amount of CO2 (the carbon in the fuel ends up in the air).
 *
 * The consumption used, best first:
 * 1. the car's real L/100km over the full-tank-to-full-tank stretch the drive was in,
 * 2. the car's real average L/100km across every stretch ([FuelEconomy]),
 * 3. the car's rated figure, when one is known,
 * otherwise the drive is skipped rather than guessed.
 */
object Co2 {
    /** kg of CO2 from burning one litre of gasoline (Natural Resources Canada's figure). */
    const val GASOLINE_KG_PER_LITRE = 2.31

    /** kg of CO2 from burning one litre of diesel. */
    const val DIESEL_KG_PER_LITRE = 2.68

    /** How many months the monthly view shows at most. */
    const val MONTHS = 6

    enum class Fuel(val kgPerLitre: Double) {
        GASOLINE(GASOLINE_KG_PER_LITRE),
        DIESEL(DIESEL_KG_PER_LITRE),
    }

    /** Where a drive's consumption came from, best first. */
    enum class Source { STRETCH, CAR_AVERAGE, RATED }

    /** What's known about one car's fuel. */
    data class CarFuel(
        val economy: FuelEconomy.Summary?,
        val fuel: Fuel = Fuel.GASOLINE,
        /** The maker's or spec sheet's L/100km, when the app has one. */
        val ratedLitresPer100Km: Double? = null,
    )

    data class DriveCo2(val litres: Double, val kg: Double, val litresPer100Km: Double, val source: Source)

    data class Month(
        val month: YearMonth,
        val kg: Double,
        val litres: Double,
        val km: Double,
        /** Drives that month left out because their car has no consumption figure yet. */
        val skippedDrives: Int,
    )

    /**
     * The car's fuel from the free-text engine on its spec sheet. The app doesn't store a
     * fuel type, so "2.0 TDI" or "3.0L diesel" reads as diesel and anything else, or no
     * spec at all, as gasoline (by far the most common).
     */
    fun fuelOf(spec: CarSpec?): Fuel {
        val text = listOfNotNull(spec?.engine, spec?.trim, spec?.model).joinToString(" ").lowercase()
        val words = text.split(Regex("[^a-z0-9-]+")).toSet()
        val diesel = "diesel" in text || DIESEL_WORDS.any { it in words }
        return if (diesel) Fuel.DIESEL else Fuel.GASOLINE
    }

    /** Engine names that mean diesel without saying so. */
    private val DIESEL_WORDS = setOf("tdi", "crdi", "dci", "cdi", "bluetec", "ecodiesel", "duramax", "powerstroke", "cummins", "d-4d")

    /** Which consumption a drive gets, and why. Null when nothing is known. */
    fun consumptionFor(trip: Trip, car: CarFuel): Pair<Double, Source>? {
        val economy = car.economy
        // A drive belongs to the stretch in which it started, the same rule FuelEconomy uses.
        val stretch = economy?.intervals?.firstOrNull { trip.startTime >= it.startTime && trip.startTime < it.endTime }
        stretch?.litresPer100Km?.takeIf { it > 0 }?.let { return it to Source.STRETCH }
        economy?.averageLitresPer100Km?.takeIf { it > 0 }?.let { return it to Source.CAR_AVERAGE }
        car.ratedLitresPer100Km?.takeIf { it > 0 }?.let { return it to Source.RATED }
        return null
    }

    /** One drive's fuel and CO2, or null when its car has no consumption figure. */
    fun forDrive(trip: Trip, car: CarFuel?): DriveCo2? {
        if (car == null || trip.distanceMeters <= 0) return null
        val (per100, source) = consumptionFor(trip, car) ?: return null
        val litres = trip.distanceMeters / 100_000 * per100
        return DriveCo2(litres, litres * car.fuel.kgPerLitre, per100, source)
    }

    /**
     * Your own driving's CO2 by month, oldest first, the latest [MONTHS] at most. Only
     * drives that count as yours (you drove, in one of your cars) and aren't deleted;
     * each uses its own car's figure. Drives with no car or no figure are counted as
     * skipped, so the screen can say the total is missing some.
     */
    fun byMonth(trips: List<Trip>, cars: Map<Long, CarFuel>, zone: ZoneId): List<Month> =
        trips
            .filter { it.endTime != null && it.deletedAt == null && it.countsAsMine }
            .groupBy { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) }
            .toSortedMap()
            .map { (month, list) ->
                val worked = list.map { it to forDrive(it, it.carId?.let(cars::get)) }
                val counted = worked.filter { it.second != null }
                Month(
                    month = month,
                    kg = counted.sumOf { it.second!!.kg },
                    litres = counted.sumOf { it.second!!.litres },
                    km = counted.sumOf { it.first.distanceMeters } / 1000,
                    skippedDrives = worked.size - counted.size,
                )
            }
            .takeLast(MONTHS)
}
