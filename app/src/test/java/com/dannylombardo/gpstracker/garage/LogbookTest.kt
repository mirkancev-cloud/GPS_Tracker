package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LogbookTest {
    private val zone = ZoneId.of("America/Toronto")
    private val car = Car(id = 1, name = "BMW")

    private fun at(year: Int, month: Int, day: Int) =
        LocalDateTime.of(year, month, day, 9, 0).atZone(zone).toInstant().toEpochMilli()

    private fun trip(
        id: Long,
        start: Long,
        km: Double,
        purpose: TripPurpose? = null,
        note: String? = null,
        isMine: Boolean? = true,
        notMyCar: Boolean = false,
        deletedAt: Long? = null,
    ) = Trip(
        id = id, startTime = start, endTime = start + 1_800_000, distanceMeters = km * 1000,
        isMine = isMine, carId = 1, purpose = purpose?.name, purposeNote = note,
        notMyCar = notMyCar, deletedAt = deletedAt,
    )

    @Test
    fun valueUsesTheTwoCraRates() {
        val r = Logbook.ratesFor(2026)
        assertEquals(73.0, Logbook.allowanceValue(100.0, r), 1e-9)
        assertEquals(5000 * 0.73 + 1000 * 0.67, Logbook.allowanceValue(6000.0, r), 1e-9)
    }

    @Test
    fun unknownYearUsesLatestRates() {
        assertEquals(Logbook.ratesFor(2026), Logbook.ratesFor(2031))
        assertEquals(0.72, Logbook.ratesFor(2025).first5000, 1e-9)
    }

    @Test
    fun onlyYourOwnBusinessDrivesInTheYearCount() {
        val trips = listOf(
            trip(1, at(2026, 3, 1), 40.0, TripPurpose.BUSINESS, "Client visit"),
            trip(2, at(2026, 3, 2), 10.0, TripPurpose.PERSONAL),
            trip(3, at(2026, 3, 3), 20.0), // not marked: personal
            trip(4, at(2026, 3, 4), 30.0, TripPurpose.BUSINESS, isMine = false), // someone else drove
            trip(5, at(2025, 12, 31), 99.0, TripPurpose.BUSINESS), // last year
            trip(6, at(2026, 4, 1), 50.0, TripPurpose.BUSINESS, deletedAt = 1L), // deleted
            trip(7, at(2026, 4, 2), 70.0, TripPurpose.BUSINESS, notMyCar = true), // not in the car
        )
        val y = Logbook.year(2026, trips, listOf(car), zone)
        assertEquals(listOf(1L), y.businessTrips.map { it.id })
        assertEquals(40.0, y.businessKm, 1e-9)
        // The car's total counts everyone's driving in it: 40 + 10 + 20 + 30.
        assertEquals(100.0, y.cars.single().totalKm, 1e-9)
        assertEquals(0.4, y.cars.single().businessShare, 1e-9)
    }

    @Test
    fun csvListsBusinessDrivesAndTotals() {
        val trips = listOf(trip(1, at(2026, 3, 1), 40.0, TripPurpose.BUSINESS, "Client, Laval"))
        val y = Logbook.year(2026, trips, listOf(car), zone)
        val csv = Logbook.csv(y, listOf(car), zone) { "Home" to "Office" }
        assertTrue(csv.contains("2026-03-01,09:00,09:30,BMW,Home,Office,\"Client, Laval\",40.00"))
        assertTrue(csv.contains("BMW,40.0,40.0,100.0"))
        assertTrue(csv.contains("\$29.20"))
    }
}
