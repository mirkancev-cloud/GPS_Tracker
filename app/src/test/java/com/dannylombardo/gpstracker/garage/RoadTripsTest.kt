package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RoadTripsTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 7, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun drive(id: Long, day: Int, hour: Int, km: Double, hours: Long = 2, notMyCar: Boolean = false, deleted: Boolean = false) =
        Trip(id = id, startTime = at(day, hour), endTime = at(day, hour) + hours * 3_600_000, distanceMeters = km * 1000, notMyCar = notMyCar, deletedAt = if (deleted) 1L else null)

    private val gaspe = RoadTrips.create(1, "  Gaspé  ", LocalDate.of(2026, 7, 12), LocalDate.of(2026, 7, 10))!!

    @Test
    fun aBackwardsRangeIsFixedAndANameIsNeeded() {
        assertEquals("Gaspé", gaspe.name)
        assertEquals(LocalDate.of(2026, 7, 10).toEpochDay(), gaspe.startDay)
        assertEquals(LocalDate.of(2026, 7, 12).toEpochDay(), gaspe.endDay)
        assertNull(RoadTrips.create(2, "   ", LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 12)))
    }

    @Test
    fun addsUpTheDrivesAndFuelOfTheDays() {
        val trips = listOf(
            drive(1, 9, 22, 30.0),
            drive(2, 10, 8, 400.0, hours = 5),
            drive(3, 11, 9, 250.0, hours = 3),
            drive(4, 12, 23, 100.0),
            drive(5, 13, 0, 50.0),
            drive(6, 11, 12, 80.0, notMyCar = true),
            drive(7, 11, 15, 60.0, deleted = true),
        )
        val fuel = listOf(
            FuelUp(id = 1, time = at(10, 12), litres = 40.0, pricePerLitre = 1.5),
            FuelUp(id = 2, time = at(12, 10), litres = 30.0, pricePerLitre = 2.0),
            FuelUp(id = 3, time = at(14, 10), litres = 50.0, pricePerLitre = 2.0),
        )
        val summary = RoadTrips.summarise(gaspe, trips, fuel, zone)
        assertEquals(listOf(2L, 3L, 4L), summary.drives.map { it.id })
        assertEquals(750_000.0, summary.distanceMeters, 1e-6)
        assertEquals(10 * 3_600_000L, summary.drivingMillis)
        assertEquals(120.0, summary.fuelCost, 1e-9)
        assertEquals(70.0, summary.litres, 1e-9)
        assertEquals(2, summary.fillUps)
        assertEquals(2, summary.stops)
        assertEquals(3, summary.days)
    }

    @Test
    fun anEmptyTripAddsUpToNothing() {
        val summary = RoadTrips.summarise(gaspe, emptyList(), emptyList(), zone)
        assertEquals(0, summary.stops)
        assertEquals(0.0, summary.distanceMeters, 0.0)
    }

    @Test
    fun roundTripsThroughStorage() {
        val all = listOf(gaspe, RoadTrip(2, "Toronto \"long\" weekend", 100, 103))
        assertEquals(all, RoadTrips.decode(RoadTrips.encode(all)))
        assertTrue(RoadTrips.decode("oops").isEmpty())
    }
}
