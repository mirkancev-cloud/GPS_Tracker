package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class Co2Test {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(month: Int, day: Int, hour: Int = 12) =
        LocalDateTime.of(2026, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun trip(id: Long, start: Long, km: Double, carId: Long? = 1, isMine: Boolean? = true, deletedAt: Long? = null) =
        Trip(id = id, startTime = start, endTime = start + 1_800_000, distanceMeters = km * 1000, isMine = isMine, carId = carId, deletedAt = deletedAt)

    /** A car that used 8 L/100km from Oct 1 to Oct 15, then 10 L/100km from Oct 15 to Nov 1. */
    private fun twoStretches(): Pair<FuelEconomy.Summary, List<Trip>> {
        val trips = listOf(trip(1, at(10, 5), 500.0), trip(2, at(10, 20), 400.0))
        val fills = listOf(
            FuelUp(id = 1, time = at(10, 1), litres = 40.0, pricePerLitre = 1.5, carId = 1),
            FuelUp(id = 2, time = at(10, 15), litres = 40.0, pricePerLitre = 1.5, carId = 1),
            FuelUp(id = 3, time = at(11, 1), litres = 40.0, pricePerLitre = 1.5, carId = 1),
        )
        return FuelEconomy.summarise(fills, trips) to trips
    }

    @Test
    fun usesTheStretchTheDriveWasIn() {
        val (economy, trips) = twoStretches()
        val car = Co2.CarFuel(economy)
        val first = Co2.forDrive(trips[0], car)!!
        assertEquals(Co2.Source.STRETCH, first.source)
        assertEquals(8.0, first.litresPer100Km, 1e-9)
        assertEquals(40.0, first.litres, 1e-9)
        assertEquals(40.0 * 2.31, first.kg, 1e-9)
        assertEquals(10.0, Co2.forDrive(trips[1], car)!!.litresPer100Km, 1e-9)
    }

    @Test
    fun aDriveAfterTheLastFullTankUsesTheCarAverage() {
        val (economy, _) = twoStretches()
        val later = trip(3, at(11, 10), 100.0)
        val d = Co2.forDrive(later, Co2.CarFuel(economy))!!
        assertEquals(Co2.Source.CAR_AVERAGE, d.source)
        // 80 L over 900 km.
        assertEquals(80.0 / 9, d.litresPer100Km, 1e-9)
    }

    @Test
    fun fallsBackToTheRatedFigureThenSkips() {
        val empty = FuelEconomy.summarise(emptyList(), emptyList())
        val t = trip(1, at(10, 5), 50.0)
        val rated = Co2.forDrive(t, Co2.CarFuel(empty, ratedLitresPer100Km = 7.0))!!
        assertEquals(Co2.Source.RATED, rated.source)
        assertEquals(3.5, rated.litres, 1e-9)
        assertNull(Co2.forDrive(t, Co2.CarFuel(empty)))
        assertNull(Co2.forDrive(t, Co2.CarFuel(null)))
        assertNull(Co2.forDrive(t, null))
    }

    @Test
    fun dieselBurnsDirtierPerLitre() {
        val t = trip(1, at(10, 5), 100.0)
        val d = Co2.forDrive(t, Co2.CarFuel(null, Co2.Fuel.DIESEL, ratedLitresPer100Km = 6.0))!!
        assertEquals(6.0 * 2.68, d.kg, 1e-9)
    }

    @Test
    fun fuelTypeIsReadFromTheEngineText() {
        assertEquals(Co2.Fuel.DIESEL, Co2.fuelOf(CarSpec(carId = 1, engine = "3.0L Diesel I6")))
        assertEquals(Co2.Fuel.DIESEL, Co2.fuelOf(CarSpec(carId = 1, engine = "2.0 TDI")))
        assertEquals(Co2.Fuel.DIESEL, Co2.fuelOf(CarSpec(carId = 1, model = "Ram 1500", trim = "EcoDiesel")))
        assertEquals(Co2.Fuel.GASOLINE, Co2.fuelOf(CarSpec(carId = 1, engine = "1.5L turbo I4")))
        // "cdi" only as a whole word, not inside another one.
        assertEquals(Co2.Fuel.GASOLINE, Co2.fuelOf(CarSpec(carId = 1, model = "Accdion")))
        assertEquals(Co2.Fuel.GASOLINE, Co2.fuelOf(null))
    }

    @Test
    fun monthlyAddsUpYourOwnDrivesAndCountsTheSkippedOnes() {
        val (economy, trips) = twoStretches()
        val all = trips + listOf(
            trip(3, at(10, 21), 100.0, isMine = false), // someone else drove: not your footprint
            trip(4, at(10, 22), 100.0, deletedAt = 1L), // deleted
            trip(5, at(10, 23), 20.0, carId = 2), // a car with no figure yet
            trip(6, at(10, 24), 20.0, carId = null), // no car at all
            trip(7, at(11, 10), 100.0),
        )
        val months = Co2.byMonth(all, mapOf(1L to Co2.CarFuel(economy), 2L to Co2.CarFuel(null)), zone)
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), months.map { it.month })
        val october = months.first()
        assertEquals(80.0, october.litres, 1e-9)
        assertEquals(80.0 * 2.31, october.kg, 1e-9)
        assertEquals(900.0, october.km, 1e-9)
        assertEquals(2, october.skippedDrives)
        // November's 100 km at the car's 80 L / 900 km average.
        assertEquals(80.0 / 9 * 2.31, months.last().kg, 1e-9)
        assertEquals(0, months.last().skippedDrives)
    }

    @Test
    fun monthlyKeepsTheLatestSixMonths() {
        val car = Co2.CarFuel(null, ratedLitresPer100Km = 8.0)
        val trips = (1..8).map { m -> trip(m.toLong(), at(m, 10), 100.0) }
        val months = Co2.byMonth(trips, mapOf(1L to car), zone)
        assertEquals(Co2.MONTHS, months.size)
        assertEquals(YearMonth.of(2026, 3), months.first().month)
        assertEquals(8.0 * 2.31, months.first().kg, 1e-9)
    }
}
