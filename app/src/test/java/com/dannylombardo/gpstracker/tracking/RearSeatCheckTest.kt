package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RearSeatCheckTest {

    @Test
    fun remindsOnlyWhenOnAfterARealKeptDrive() {
        assertTrue(RearSeatCheck.shouldRemind(on = true, kept = true, driveMillis = 10 * 60_000L))
        assertFalse(RearSeatCheck.shouldRemind(on = false, kept = true, driveMillis = 10 * 60_000L))
        // A false start that was thrown away.
        assertFalse(RearSeatCheck.shouldRemind(on = true, kept = false, driveMillis = 10 * 60_000L))
        // Moving the car across the driveway.
        assertFalse(RearSeatCheck.shouldRemind(on = true, kept = true, driveMillis = 60_000L))
        assertTrue(RearSeatCheck.shouldRemind(on = true, kept = true, driveMillis = RearSeatCheck.MIN_DRIVE_MS))
    }
}
