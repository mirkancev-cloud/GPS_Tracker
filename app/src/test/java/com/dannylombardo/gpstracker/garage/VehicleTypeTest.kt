package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VehicleTypeTest {

    @Test
    fun aCarKeepsTheFullStarterList() {
        assertEquals(MaintenanceKind.starters, VehicleType.CAR.starterKinds())
        assertTrue(VehicleType.CAR.hasWinterTireReminder)
        assertTrue(VehicleType.CAR.extraStarters.isEmpty())
    }

    @Test
    fun aSnowmobileHasNoTireJobsOrWinterTireReminder() {
        val sled = VehicleType.SNOWMOBILE
        assertFalse(sled.hasWinterTireReminder)
        assertFalse(sled.shows(MaintenanceKind.TIRE_SWAP))
        assertFalse(sled.shows(MaintenanceKind.TIRE_ROTATION))
        assertTrue(sled.shows(MaintenanceKind.OIL))
        assertEquals(listOf(MaintenanceKind.OIL, MaintenanceKind.AIR_FILTER), sled.starterKinds())
        assertTrue(sled.extraStarters.any { it.first.startsWith("Track") })
    }

    @Test
    fun aMotorcycleKeepsBrakesAndAddsItsChain() {
        val bike = VehicleType.MOTORCYCLE
        assertEquals(listOf(MaintenanceKind.OIL, MaintenanceKind.BRAKES, MaintenanceKind.AIR_FILTER), bike.starterKinds())
        assertFalse(bike.hasWinterTireReminder)
        assertEquals("ride", bike.tripWord)
        assertEquals(1_000, bike.extraStarters.first { it.first.startsWith("Chain clean") }.second)
    }

    @Test
    fun savedTypesReadBackAndUnknownOnesFallBackToCar() {
        val saved = mapOf(VehicleType.key(3) to "ATV", VehicleType.key(4) to "HOVERCRAFT", "other" to "ATV", "car_x" to "ATV")
        assertEquals(mapOf(3L to VehicleType.ATV), VehicleType.decode(saved))
        assertEquals(VehicleType.CAR, VehicleType.fromName(null))
        assertEquals(VehicleType.SNOWMOBILE, VehicleType.fromName("SNOWMOBILE"))
    }
}
