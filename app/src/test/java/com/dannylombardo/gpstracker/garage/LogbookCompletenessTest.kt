package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LogbookCompletenessTest {
    private val zone = ZoneId.of("America/Toronto")
    private val cars = listOf(Car(1, "Civic"), Car(2, "Truck"))

    private fun at(year: Int, month: Int, day: Int) = LocalDateTime.of(year, month, day, 9, 0).atZone(zone).toInstant().toEpochMilli()

    private fun trip(id: Long, month: Int, purpose: String?, note: String? = null, carId: Long = 1, isMine: Boolean? = null, year: Int = 2026) =
        Trip(id = id, startTime = at(year, month, 5), endTime = at(year, month, 5) + 1_800_000, distanceMeters = 20_000.0, carId = carId, isMine = isMine, purpose = purpose, purposeNote = note)

    @Test
    fun countsDrivesWithAPurposeAndFindsTheFirstGap() {
        val trips = listOf(
            trip(1, 1, "BUSINESS", "Client"),
            trip(2, 2, null),
            trip(3, 3, "PERSONAL"),
            trip(4, 4, null),
        )
        val report = LogbookCompleteness.check(2026, trips, cars, emptyList(), zone)
        assertEquals(4, report.drives)
        assertEquals(2, report.withPurpose)
        assertEquals(50, report.percentWithPurpose)
        assertEquals(2L, report.firstUnmarkedTripId)
        assertFalse(report.isComplete)
    }

    @Test
    fun flagsBusinessDrivesWithoutAReason() {
        val trips = listOf(trip(1, 1, "BUSINESS", "Client"), trip(2, 2, "BUSINESS"), trip(3, 3, "BUSINESS", "  "))
        val report = LogbookCompleteness.check(2026, trips, cars, emptyList(), zone)
        assertEquals(2, report.businessMissingReason)
        assertEquals(2L, report.firstMissingReasonTripId)
    }

    @Test
    fun onlyBusinessCarsNeedOdometerReadingsAtBothEndsOfTheYear() {
        val trips = listOf(trip(1, 3, "BUSINESS", "Client", carId = 1), trip(2, 4, "PERSONAL", carId = 2))
        assertEquals(listOf("Civic"), LogbookCompleteness.check(2026, trips, cars, emptyList(), zone).carsMissingOdometer)
        val startOnly = listOf(OdometerReading(1, 1, at(2026, 1, 2), 50_000.0))
        assertEquals(listOf("Civic"), LogbookCompleteness.check(2026, trips, cars, startOnly, zone).carsMissingOdometer)
        val both = startOnly + OdometerReading(2, 1, at(2026, 12, 30), 70_000.0)
        val report = LogbookCompleteness.check(2026, trips, cars, both, zone)
        assertTrue(report.carsMissingOdometer.isEmpty())
        assertTrue(report.isComplete)
    }

    @Test
    fun otherYearsAndOtherDriversAreLeftOut() {
        val trips = listOf(trip(1, 1, null, year = 2025), trip(2, 2, null, isMine = false), trip(3, 3, "PERSONAL"))
        val report = LogbookCompleteness.check(2026, trips, cars, emptyList(), zone)
        assertEquals(1, report.drives)
        assertEquals(100, report.percentWithPurpose)
        assertNull(report.firstUnmarkedTripId)
    }

    @Test
    fun almostDoneNeverRoundsUpToDone() {
        val trips = (1L..300L).map { trip(it, 1 + (it % 12).toInt(), if (it == 7L) null else "PERSONAL") }
        assertEquals(99, LogbookCompleteness.check(2026, trips, cars, emptyList(), zone).percentWithPurpose)
        assertEquals(100, LogbookCompleteness.check(2026, emptyList(), cars, emptyList(), zone).percentWithPurpose)
    }
}
