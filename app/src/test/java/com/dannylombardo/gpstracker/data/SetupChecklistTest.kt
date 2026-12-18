package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.SetupChecklist.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupChecklistTest {

    private val nothing = SetupChecklist.State(false, false, false, false, false)
    private val everything = SetupChecklist.State(true, true, true, true, true)

    @Test
    fun tracksWhichItemsAreDone() {
        assertEquals(emptySet<Item>(), SetupChecklist.done(nothing))
        assertEquals(
            setOf(Item.BATTERY, Item.FILL_UP),
            SetupChecklist.done(nothing.copy(batteryExempt = true, hasFillUp = true)),
        )
        assertEquals("2 of 5 done", SetupChecklist.progressLabel(nothing.copy(batteryExempt = true, hasFillUp = true)))
        assertEquals(Item.entries.toSet(), SetupChecklist.done(everything))
    }

    @Test
    fun goesAwayWhenDoneOrDismissed() {
        assertTrue(SetupChecklist.shouldShow(nothing, dismissed = false))
        assertTrue(SetupChecklist.shouldShow(everything.copy(bluetoothPicked = false), dismissed = false))
        assertFalse(SetupChecklist.shouldShow(everything, dismissed = false))
        assertFalse(SetupChecklist.shouldShow(nothing, dismissed = true))
    }

    @Test
    fun theStarterCarDoesNotCountAsNamed() {
        assertFalse(SetupChecklist.carNamed(listOf("My car"), "My car"))
        assertFalse(SetupChecklist.carNamed(emptyList(), "My car"))
        assertTrue(SetupChecklist.carNamed(listOf("Civic"), "My car"))
        assertTrue(SetupChecklist.carNamed(listOf("My car", "Truck"), "My car"))
    }

    @Test
    fun firstDriveIsTheOnlyRecordedOne() {
        val recorded = Trip(id = 5, startTime = 0, endTime = 1)
        val typed = Trip(id = 3, startTime = 0, endTime = 1, isManual = true)
        assertTrue(FirstDriveMoment.isFirst(listOf(recorded), 5))
        // Trips typed in by hand before it don't spoil the moment.
        assertTrue(FirstDriveMoment.isFirst(listOf(typed, recorded), 5))
        assertFalse(FirstDriveMoment.isFirst(listOf(recorded, recorded.copy(id = 6)), 6))
        assertFalse(FirstDriveMoment.isFirst(emptyList(), 5))
    }

    @Test
    fun firstDriveTextGivesDistanceAndTime() {
        assertEquals(
            "12.4 km in 18 min, logged without you touching the phone. Tap to see the route.",
            FirstDriveMoment.text(12_400.0, 18 * 60_000L),
        )
        assertTrue(FirstDriveMoment.text(90_000.0, 75 * 60_000L).startsWith("90.0 km in 1 h 15 min"))
    }
}
