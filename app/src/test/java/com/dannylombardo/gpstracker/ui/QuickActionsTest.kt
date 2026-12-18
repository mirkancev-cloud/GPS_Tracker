package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.ui.QuickActions.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickActionsTest {

    @Test
    fun startBeginsADriveOnlyWhenNoneIsGoing() {
        assertEquals(Step.START_DRIVE, QuickActions.resolve(QuickActions.ACTION_START_DRIVE, recording = false, hasLocation = true))
        // A second tap on a slow tile mustn't end the drive it just started.
        assertEquals(Step.NONE, QuickActions.resolve(QuickActions.ACTION_START_DRIVE, recording = true, hasLocation = true))
    }

    @Test
    fun endStopsOnlyARecordingDrive() {
        assertEquals(Step.END_DRIVE, QuickActions.resolve(QuickActions.ACTION_END_DRIVE, recording = true, hasLocation = true))
        assertEquals(Step.NONE, QuickActions.resolve(QuickActions.ACTION_END_DRIVE, recording = false, hasLocation = true))
    }

    @Test
    fun toggleFollowsWhatIsHappening() {
        assertEquals(Step.START_DRIVE, QuickActions.resolve(QuickActions.ACTION_TOGGLE_DRIVE, recording = false, hasLocation = true))
        assertEquals(Step.END_DRIVE, QuickActions.resolve(QuickActions.ACTION_TOGGLE_DRIVE, recording = true, hasLocation = true))
    }

    @Test
    fun withoutLocationAccessStartingAsksForItInstead() {
        assertEquals(Step.NEED_LOCATION, QuickActions.resolve(QuickActions.ACTION_START_DRIVE, recording = false, hasLocation = false))
        assertEquals(Step.NEED_LOCATION, QuickActions.resolve(QuickActions.ACTION_TOGGLE_DRIVE, recording = false, hasLocation = false))
        // Ending never needs it.
        assertEquals(Step.END_DRIVE, QuickActions.resolve(QuickActions.ACTION_END_DRIVE, recording = true, hasLocation = false))
    }

    @Test
    fun fillUpAndOtherIntents() {
        assertEquals(Step.ADD_FILL_UP, QuickActions.resolve(QuickActions.ACTION_ADD_FILL_UP, recording = true, hasLocation = false))
        assertEquals(Step.SNAP_PUMP, QuickActions.resolve(QuickActions.ACTION_SNAP_PUMP, recording = false, hasLocation = false))
        assertEquals(Step.SORT_DRIVES, QuickActions.resolve(QuickActions.ACTION_SORT_DRIVES, recording = false, hasLocation = true))
        assertNull(QuickActions.resolve(null, recording = false, hasLocation = true))
        assertNull(QuickActions.resolve("android.intent.action.MAIN", recording = false, hasLocation = true))
    }
}
