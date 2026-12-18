package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveEditTest {
    private val min = 60_000L

    private fun trip(id: Long, startMin: Long, endMin: Long, km: Double, carId: Long = 1) =
        Trip(id = id, startTime = startMin * min, endTime = endMin * min, distanceMeters = km * 1000, carId = carId)

    private fun point(tripId: Long, minute: Long, lat: Double, speed: Float? = 10f) =
        RoutePoint(tripId = tripId, time = minute * min, latitude = lat, longitude = -73.7, accuracyMeters = 5f, speedMetersPerSecond = speed)

    @Test
    fun backToBackDrivesInTheSameCarCanBeJoined() {
        val a = trip(1, 0, 20, 10.0)
        assertTrue(DriveEdit.canMerge(a, trip(2, 30, 50, 5.0)))
        assertFalse("too long a gap", DriveEdit.canMerge(a, trip(2, 70, 90, 5.0)))
        assertFalse("wrong order", DriveEdit.canMerge(trip(2, 30, 50, 5.0), a))
        assertFalse("another car", DriveEdit.canMerge(a, trip(2, 30, 50, 5.0, carId = 2)))
        assertFalse("typed in by hand", DriveEdit.canMerge(a, trip(2, 30, 50, 5.0).copy(isManual = true)))
        assertFalse("in the bin", DriveEdit.canMerge(a, trip(2, 30, 50, 5.0).copy(deletedAt = 1)))
        assertFalse("still recording", DriveEdit.canMerge(a, trip(2, 30, 50, 5.0).copy(endTime = null)))
    }

    @Test
    fun onlyTheNeighbouringDriveIsOffered() {
        val a = trip(1, 0, 20, 10.0)
        val b = trip(2, 30, 50, 5.0)
        val c = trip(3, 60, 80, 5.0)
        assertEquals(2L, DriveEdit.nextMergeable(a, listOf(c, b, a))?.id)
        assertEquals(2L, DriveEdit.previousMergeable(c, listOf(c, b, a))?.id)
        assertNull(DriveEdit.previousMergeable(a, listOf(c, b, a)))
    }

    @Test
    fun mergedDriveAddsUpAndKeepsTheLogbookDetails() {
        val a = trip(1, 0, 20, 10.0).copy(topSpeedMetersPerSecond = 20.0, purpose = "BUSINESS", purposeNote = "Client", tollCost = 4.0)
        val b = trip(2, 30, 50, 5.5).copy(topSpeedMetersPerSecond = 30.0, isMine = true, purposeNote = "Supplier", tollCost = 1.5, parkingCost = 8.0)
        val m = DriveEdit.merged(a, b)
        assertEquals(0L, m.id)
        assertEquals(a.startTime, m.startTime)
        assertEquals(b.endTime, m.endTime)
        assertEquals(15_500.0, m.distanceMeters, 1e-9)
        assertEquals(30.0, m.topSpeedMetersPerSecond!!, 1e-9)
        assertEquals("BUSINESS", m.purpose)
        assertEquals("Client; Supplier", m.purposeNote)
        assertEquals(5.5, m.tollCost!!, 1e-9)
        assertEquals(8.0, m.parkingCost!!, 1e-9)
        assertEquals(true, m.isMine)
    }

    @Test
    fun splitSharesTheDistanceByTheRoute() {
        val t = trip(1, 0, 60, 30.0).copy(purpose = "BUSINESS", tollCost = 3.0)
        // 0.01 degrees of latitude is about 1.1 km: 2 steps before the stop, 1 after.
        val points = listOf(
            point(1, 0, 45.00), point(1, 10, 45.01), point(1, 20, 45.02, speed = 25f),
            point(1, 40, 45.02, speed = 0f), point(1, 50, 45.03, speed = 15f),
        )
        val h = DriveEdit.split(t, points, stopTime = 20 * min)!!
        assertEquals(20 * min, h.first.endTime)
        assertEquals(40 * min, h.second.startTime)
        assertEquals(t.endTime, h.second.endTime)
        assertEquals(20_000.0, h.first.distanceMeters, 1.0)
        assertEquals(10_000.0, h.second.distanceMeters, 1.0)
        assertEquals(30_000.0, h.first.distanceMeters + h.second.distanceMeters, 1e-6)
        assertEquals(25.0, h.first.topSpeedMetersPerSecond!!, 1e-9)
        assertEquals(3, h.firstPoints.size)
        assertEquals(2, h.secondPoints.size)
        assertEquals("BUSINESS", h.second.purpose)
        assertEquals(3.0, h.first.tollCost!!, 1e-9)
        assertNull(h.second.tollCost)
    }

    @Test
    fun noSplitThatLeavesAHalfWithoutARoute() {
        val t = trip(1, 0, 60, 30.0)
        val points = listOf(point(1, 0, 45.00), point(1, 10, 45.01), point(1, 50, 45.03))
        assertNull(DriveEdit.split(t, points, stopTime = 10 * min))
        assertNull(DriveEdit.split(t.copy(isManual = true), points, stopTime = 5 * min))
    }
}
