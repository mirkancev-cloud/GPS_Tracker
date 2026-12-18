package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class NotDrivingReasonTest {

    @Test
    fun decodesSavedReasonsAndSkipsJunk() {
        val saved = mapOf(
            NotDrivingReason.key(12) to "BUS",
            NotDrivingReason.key(13) to "RIDESHARE",
            NotDrivingReason.key(14) to "HELICOPTER",
            "trip_x" to "BUS",
            "other" to 5,
        )
        assertEquals(
            mapOf(12L to NotDrivingReason.BUS, 13L to NotDrivingReason.RIDESHARE),
            NotDrivingReason.decode(saved),
        )
    }

    @Test
    fun reasonOnlyShowsWhileTheTripIsNotYours() {
        val reasons = mapOf(1L to NotDrivingReason.TRAIN)
        val notMine = Trip(id = 1, startTime = 0, endTime = 1).withDriver(Driver.NOT_MY_CAR)
        assertEquals(NotDrivingReason.TRAIN, NotDrivingReason.shownFor(notMine, reasons))
        assertNull(NotDrivingReason.shownFor(notMine.withDriver(Driver.ME), reasons))
        assertNull(NotDrivingReason.shownFor(Trip(id = 2, startTime = 0).withDriver(Driver.NOT_MY_CAR), reasons))
    }

    @Test
    fun aTripMarkedThisWayCountsTowardsNothing() {
        // Every reason is stored as "not my car", which is what keeps it out of totals and car stats.
        val trip = Trip(id = 1, startTime = 0, endTime = 1).withDriver(Driver.NOT_MY_CAR)
        assertFalse(trip.countsAsMine)
        assertFalse(trip.countsForCar)
    }
}
