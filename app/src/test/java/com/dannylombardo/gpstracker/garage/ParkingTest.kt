package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParkingTest {

    private val hour = 60 * 60 * 1000L
    private val now = 1_800_000_000_000L

    private fun trip(id: Long, endedHoursAgo: Long, carId: Long = 1, manual: Boolean = false, notMyCar: Boolean = false, binned: Boolean = false) =
        Trip(
            id = id,
            startTime = now - endedHoursAgo * hour - 30 * 60_000,
            endTime = now - endedHoursAgo * hour,
            carId = carId,
            isManual = manual,
            notMyCar = notMyCar,
            deletedAt = if (binned) now else null,
        )

    @Test
    fun picksTheDriveThatEndedLast() {
        val trips = listOf(trip(1, 30), trip(2, 2), trip(3, 10))
        assertEquals(2L, Parking.lastDrive(trips, carId = 1, now = now, recording = false)?.id)
    }

    @Test
    fun hiddenWhileRecording() {
        assertNull(Parking.lastDrive(listOf(trip(1, 2)), carId = 1, now = now, recording = true))
    }

    @Test
    fun hiddenAfterThreeDays() {
        assertEquals(1L, Parking.lastDrive(listOf(trip(1, 72)), 1, now, false)?.id)
        assertNull(Parking.lastDrive(listOf(trip(1, 73)), 1, now, false))
    }

    @Test
    fun skipsDrivesThatDontPlaceYourCar() {
        val trips = listOf(
            trip(1, 20),
            trip(2, 1, manual = true),
            trip(3, 2, notMyCar = true),
            trip(4, 3, binned = true),
            trip(5, 4, carId = 2),
        )
        assertEquals(1L, Parking.lastDrive(trips, carId = 1, now = now, recording = false)?.id)
        assertEquals(5L, Parking.lastDrive(trips, carId = 2, now = now, recording = false)?.id)
        assertEquals(5L, Parking.lastDrive(trips, carId = null, now = now, recording = false)?.id)
    }

    @Test
    fun unfinishedDrivesDontCount() {
        val open = Trip(id = 9, startTime = now - hour, endTime = null, carId = 1)
        assertEquals(1L, Parking.lastDrive(listOf(open, trip(1, 5)), 1, now, false)?.id)
    }

    @Test
    fun directionsLinkUsesDotsWhateverTheLanguage() {
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=45.598765,-73.712345",
            Parking.directionsUrl(45.5987654, -73.7123449),
        )
    }
}
