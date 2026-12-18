package com.dannylombardo.gpstracker.trips

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripCostTest {

    @Test
    fun costIsDistanceTimesConsumptionTimesPrice() {
        // 250 km at 8 L/100km is 20 L; at $1.60 that's $32.
        val oneWay = TripCost.estimate(250_000.0, 9_000_000, 8.0, 1.60, roundTrip = false)!!
        assertEquals(20.0, oneWay.litres, 1e-9)
        assertEquals(32.0, oneWay.cost, 1e-9)
        assertEquals(250_000.0, oneWay.distanceMeters, 1e-9)
    }

    @Test
    fun roundTripDoublesEverything() {
        val both = TripCost.estimate(250_000.0, 9_000_000, 8.0, 1.60, roundTrip = true)!!
        assertEquals(500_000.0, both.distanceMeters, 1e-9)
        assertEquals(18_000_000, both.durationMillis)
        assertEquals(40.0, both.litres, 1e-9)
        assertEquals(64.0, both.cost, 1e-9)
    }

    @Test
    fun needsARealConsumptionAndPrice() {
        assertNull(TripCost.estimate(10_000.0, 600_000, null, 1.60, roundTrip = false))
        assertNull(TripCost.estimate(10_000.0, 600_000, 8.0, null, roundTrip = false))
        assertNull(TripCost.estimate(10_000.0, 600_000, 0.0, 1.60, roundTrip = false))
    }
}
