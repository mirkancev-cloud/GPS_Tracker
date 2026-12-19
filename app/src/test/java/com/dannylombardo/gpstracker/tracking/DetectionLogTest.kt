package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.tracking.DetectionEntry.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionLogTest {
    private val en = TestWords.english
    private val hour = 60 * 60_000L
    private val now = 1_000 * hour
    private val fine = DetectionLog.PhoneState(
        autoTrack = true, location = true, backgroundLocation = true, activityRecognition = true,
        batteryUnrestricted = true, carBluetoothWanted = true, bluetoothAllowed = true,
    )

    private fun entry(event: Event, hoursAgo: Long, detail: String? = null) = DetectionEntry(now - hoursAgo * hour, event, detail)

    @Test
    fun settingsProblemsComeFirst() {
        val log = listOf(entry(Event.NOT_CONFIRMED, 1, "NO_GPS"))
        assertEquals(DetectionLog.Fix.TURN_ON, DetectionLog.diagnose(log, fine.copy(autoTrack = false), now, en).fix)
        assertEquals(DetectionLog.Fix.PERMISSIONS, DetectionLog.diagnose(log, fine.copy(location = false), now, en).fix)
        assertEquals(DetectionLog.Fix.PERMISSIONS, DetectionLog.diagnose(log, fine.copy(activityRecognition = false), now, en).fix)
        assertEquals(DetectionLog.Fix.PERMISSIONS, DetectionLog.diagnose(log, fine.copy(backgroundLocation = false), now, en).fix)
    }

    @Test
    fun aRefusedStartPointsAtBatteryRestrictions() {
        val log = listOf(entry(Event.TRIGGER, 2), entry(Event.START_REFUSED, 2))
        val restricted = DetectionLog.diagnose(log, fine.copy(batteryUnrestricted = false), now, en)
        assertEquals(DetectionLog.Fix.BATTERY, restricted.fix)
        assertEquals(DetectionLog.Fix.PERMISSIONS, DetectionLog.diagnose(log, fine, now, en).fix)
    }

    @Test
    fun explainsWhyGpsDidNotConfirm() {
        fun title(reason: DriveConfirmation.NotConfirmed) =
            DetectionLog.diagnose(listOf(entry(Event.TRIGGER, 1), entry(Event.NOT_CONFIRMED, 1, reason.name)), fine, now, en).title
        assertEquals("GPS never got a position", title(DriveConfirmation.NotConfirmed.NO_GPS))
        assertEquals("The car didn't move in time", title(DriveConfirmation.NotConfirmed.NEVER_MOVED))
        assertEquals("It looked like walking", title(DriveConfirmation.NotConfirmed.WALKING_PACE))
        assertEquals("It looked like cycling or walking", title(DriveConfirmation.NotConfirmed.LOOKED_LIKE_CYCLING_OR_WALKING))
        assertEquals("It didn't look like a car", title(DriveConfirmation.NotConfirmed.NOT_CAR_LIKE))
    }

    @Test
    fun anOldProblemIsForgottenOnceADriveRecorded() {
        val log = listOf(entry(Event.NOT_CONFIRMED, 30, "NO_GPS"), entry(Event.TRIGGER, 2), entry(Event.CONFIRMED, 2))
        val diagnosis = DetectionLog.diagnose(log, fine, now, en)
        assertEquals("Nothing is blocking drive tracking", diagnosis.title)
        assertEquals(DetectionLog.Fix.NONE, diagnosis.fix)
    }

    @Test
    fun noEventsAtAllPointsAtBatteryThenBluetoothThenTheSensors() {
        assertEquals(DetectionLog.Fix.BATTERY, DetectionLog.diagnose(emptyList(), fine.copy(batteryUnrestricted = false), now, en).fix)
        assertEquals(DetectionLog.Fix.BLUETOOTH, DetectionLog.diagnose(emptyList(), fine.copy(bluetoothAllowed = false), now, en).fix)
        assertEquals("The phone hasn't reported a drive lately", DetectionLog.diagnose(emptyList(), fine, now, en).title)
        // A trigger from two weeks ago doesn't count as lately.
        assertEquals("The phone hasn't reported a drive lately", DetectionLog.diagnose(listOf(entry(Event.TRIGGER, 24 * 14)), fine, now, en).title)
    }

    @Test
    fun keepsOnlyTheNewestEntriesAndRoundTrips() {
        var log = emptyList<DetectionEntry>()
        for (i in 1..80) log = DetectionLog.add(log, DetectionEntry(i.toLong(), Event.TRIGGER, "ACTIVITY"))
        assertEquals(DetectionLog.MAX_ENTRIES, log.size)
        assertEquals(21L, log.first().timeMillis)
        val mixed = log.takeLast(2) + entry(Event.NOT_CONFIRMED, 1, "NO_GPS") + entry(Event.CONFIRMED, 0)
        assertEquals(mixed, DetectionLog.decode(DetectionLog.encode(mixed)))
        assertTrue(DetectionLog.decode("nonsense").isEmpty())
        assertTrue(DetectionLog.decode("[{\"t\":1,\"e\":\"GONE\"}]").isEmpty())
    }

    @Test
    fun describesEventsInPlainWords() {
        assertEquals("Car Bluetooth connected", DetectionLog.describe(entry(Event.TRIGGER, 1, "BLUETOOTH"), en))
        assertEquals("Motion sensors noticed a possible drive", DetectionLog.describe(entry(Event.TRIGGER, 1, "READING"), en))
        assertEquals("Not a drive: it looked like walking", DetectionLog.describe(entry(Event.NOT_CONFIRMED, 1, "WALKING_PACE"), en))
    }
}
