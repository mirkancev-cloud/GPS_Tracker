package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic walking, running, cycling and driving traces against the sensor-triggered (strict) check. */
class StrictConfirmationTest {

    private val metersPerDegreeLat = 111_195.0

    /** Feeds one fix every [stepSeconds] following [speeds] (m/s); returns true once confirmed. */
    private fun run(check: DriveConfirmation, speeds: List<Float>, stepSeconds: Long = 5): Boolean {
        var north = 0.0
        var confirmed = false
        speeds.forEachIndexed { i, speed ->
            north += speed * stepSeconds
            confirmed = check.add(
                Fix(45.0 + north / metersPerDegreeLat, -75.0, i * stepSeconds * 1000, accuracyMeters = 8f, speedMetersPerSecond = speed),
            )
        }
        return confirmed
    }

    private fun strict(hint: Boolean = false) = DriveConfirmation(strict = true, nonVehicleHint = { hint })

    @Test
    fun walkingWithGpsSpeedSpikesIsNotADrive() {
        // Ten minutes at 1.5 m/s with the odd pair of wild speed readings.
        val speeds = List(120) { i -> if (i % 30 == 10 || i % 30 == 11) 6f else 1.5f }
        val check = strict()
        assertFalse(run(check, speeds))
        assertEquals(DriveConfirmation.NotConfirmed.WALKING_PACE, check.whyNotConfirmed())
        // The basic rules alone would have been fooled.
        assertTrue(run(DriveConfirmation(), speeds))
    }

    @Test
    fun runningIsNotADrive() {
        assertFalse(run(strict(), List(120) { 3.2f }))
    }

    @Test
    fun aBikeRideIsNotADrive() {
        // Four minutes: easing up to 22 km/h over 10 s, cruising, a stop at a light, off again.
        val away = listOf(0f, 2.5f, 5f, 6f)
        val ride = away + List(20) { 6.1f } + listOf(3f, 0f, 0f, 0f) + away + List(16) { 6.3f }
        assertTrue(ride.size * 5 <= 240)
        val check = strict()
        assertFalse(run(check, ride))
        assertEquals(DriveConfirmation.NotConfirmed.NOT_CAR_LIKE, check.whyNotConfirmed())
        assertTrue(run(DriveConfirmation(), ride))
    }

    @Test
    fun aFastBikeWithTheSensorsSayingBicycleIsNotADrive() {
        // 36 km/h down a hill would pass as a car, but the sensors say "on a bicycle".
        val check = strict(hint = true)
        assertFalse(run(check, listOf(0f, 3f, 6f, 9f, 10.5f, 10.5f, 10.5f, 10.5f)))
        assertEquals(DriveConfirmation.NotConfirmed.LOOKED_LIKE_CYCLING_OR_WALKING, check.whyNotConfirmed())
    }

    @Test
    fun aShortDriveInAThirtyZoneConfirmsQuickly() {
        // Pulls away to 28 km/h in 5 s and never goes faster: a 600 m hop to the shop.
        val speeds = listOf(0f, 0f, 7.8f, 7.8f, 7.5f, 7.8f)
        val check = strict()
        var north = 0.0
        var confirmedAt = -1
        speeds.forEachIndexed { i, speed ->
            north += speed * 5
            if (check.add(Fix(45.0 + north / metersPerDegreeLat, -75.0, i * 5_000L, 8f, speed)) && confirmedAt < 0) confirmedAt = i
        }
        assertEquals(3, confirmedAt)
    }

    @Test
    fun ordinaryCityDrivingConfirmsOnSpeedAlone() {
        // A gentle driver: 0 to 40 km/h over 20 s, no hard acceleration at all.
        assertTrue(run(strict(), listOf(0f, 2.5f, 5f, 7.5f, 10f, 11f)))
    }

    @Test
    fun aRealDriveStillConfirmsWhenTheSensorsWronglySayBicycle() {
        assertTrue(run(strict(hint = true), listOf(0f, 5f, 10f, 13f, 14f)))
    }

    @Test
    fun aTrafficJamCrawlIsStillRecordedJustLater() {
        // 16 km/h without ever pulling away hard: confirmed once 1.5 km is covered.
        val check = strict()
        assertFalse(run(check, List(21) { 4.4f }))
        assertTrue(run(strict(), List(70) { 4.4f }))
    }

    @Test
    fun carBluetoothKeepsTheBasicRules() {
        assertTrue(run(DriveConfirmation(strict = false), List(21) { 4.4f }))
    }

    @Test
    fun sensorHintsNeedToBeFreshAndFirm() {
        val now = 1_000_000L
        fun reading(vehicle: Int, bike: Int, foot: Int, age: Long = 0) = ActivityHints.Reading(now - age, vehicle, bike, foot)
        assertTrue(ActivityHints.nonVehicleLikely(reading(10, 80, 5), now))
        assertTrue(ActivityHints.nonVehicleLikely(reading(20, 0, 70), now))
        assertFalse(ActivityHints.nonVehicleLikely(reading(80, 60, 5), now))
        assertFalse(ActivityHints.nonVehicleLikely(reading(10, 50, 5), now))
        assertFalse(ActivityHints.nonVehicleLikely(reading(10, 80, 5, age = ActivityHints.FRESH_MS + 1), now))
        assertFalse(ActivityHints.nonVehicleLikely(null, now))
    }
}
