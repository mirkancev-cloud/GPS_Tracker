package com.dannylombardo.gpstracker.tracking

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One thing that happened while the app was deciding whether a drive had started. */
data class DetectionEntry(val timeMillis: Long, val event: Event, val detail: String? = null) {
    enum class Event {
        /** Something suggested a drive: the motion sensors or the car's Bluetooth. */
        TRIGGER,

        /** GPS agreed and the drive was recorded. */
        CONFIRMED,

        /** GPS looked for a while and didn't see a drive; [detail] is a [DriveConfirmation.NotConfirmed] name. */
        NOT_CONFIRMED,

        /** Android refused to let tracking start in the background. */
        START_REFUSED,

        /** Location access was missing when GPS was needed. */
        LOCATION_DENIED,
    }
}

/**
 * A short on-phone diary of drive detection, and the plain-words answer to "why was my drive
 * missed?" worked out from it and from the phone's current settings. Nothing here leaves the
 * phone. Pure Kotlin so it can be tested; [DetectionLogStore] keeps it.
 */
object DetectionLog {
    const val MAX_ENTRIES = 60
    private const val WEEK_MS = 7 * 24 * 60 * 60_000L

    fun add(log: List<DetectionEntry>, entry: DetectionEntry): List<DetectionEntry> = (log + entry).takeLast(MAX_ENTRIES)

    /** The phone settings that decide whether drives can be noticed at all. */
    data class PhoneState(
        val autoTrack: Boolean,
        val location: Boolean,
        val backgroundLocation: Boolean,
        val activityRecognition: Boolean,
        val batteryUnrestricted: Boolean,
        val carBluetoothWanted: Boolean,
        val bluetoothAllowed: Boolean,
    )

    /** What the page's button does. */
    enum class Fix(val label: String?) {
        NONE(null),
        TURN_ON("Open Settings"),
        PERMISSIONS("Open permissions"),
        BATTERY("Allow background use"),
        BLUETOOTH("Allow Nearby devices"),
    }

    data class Diagnosis(val title: String, val text: String, val fix: Fix)

    /** The most likely reason the last drive was missed, most certain causes first. */
    fun diagnose(log: List<DetectionEntry>, state: PhoneState, now: Long): Diagnosis {
        if (!state.autoTrack) {
            return Diagnosis("Automatic tracking is off", "Drives only record when you start them yourself. Turn on Auto-detect drives in Settings, under Tracking.", Fix.TURN_ON)
        }
        if (!state.location) {
            return Diagnosis("Location isn't allowed", "Without location the app can't measure a drive. Allow Location for Driven, set to \"Allow all the time\".", Fix.PERMISSIONS)
        }
        if (!state.activityRecognition) {
            return Diagnosis("Physical activity isn't allowed", "The phone's motion sensors are how the app knows you got into a car. Allow Physical activity for Driven.", Fix.PERMISSIONS)
        }
        if (!state.backgroundLocation) {
            return Diagnosis("Location is only allowed while the app is open", "A drive starts while the app is closed, so location must be set to \"Allow all the time\".", Fix.PERMISSIONS)
        }
        val lastProblem = log.lastOrNull { it.event != DetectionEntry.Event.TRIGGER && it.event != DetectionEntry.Event.CONFIRMED }
        val lastConfirmed = log.lastOrNull { it.event == DetectionEntry.Event.CONFIRMED }
        val problemIsLatest = lastProblem != null && (lastConfirmed == null || lastProblem.timeMillis > lastConfirmed.timeMillis)
        if (problemIsLatest && lastProblem != null) {
            when (lastProblem.event) {
                DetectionEntry.Event.START_REFUSED -> return Diagnosis(
                    "Android stopped tracking from starting",
                    "The phone noticed a possible drive but didn't let Driven turn GPS on in the background." +
                        if (state.batteryUnrestricted) " Check that location is set to \"Allow all the time\"." else " Letting Driven run without battery restrictions fixes this on most phones.",
                    if (state.batteryUnrestricted) Fix.PERMISSIONS else Fix.BATTERY,
                )
                DetectionEntry.Event.LOCATION_DENIED -> return Diagnosis("Location wasn't available", "A possible drive was noticed, but location access was missing at that moment.", Fix.PERMISSIONS)
                DetectionEntry.Event.NOT_CONFIRMED -> return notConfirmed(lastProblem.detail, state)
                else -> Unit
            }
        }
        val sawTriggerLately = log.any { it.event == DetectionEntry.Event.TRIGGER && now - it.timeMillis <= WEEK_MS }
        if (!state.batteryUnrestricted) {
            return Diagnosis(
                "Your phone may be putting Driven to sleep",
                (if (sawTriggerLately) "" else "No possible drive was noticed in the last week. ") +
                    "Battery optimisation lets the phone stop the app in the background, and then drives aren't noticed. Let Driven run without battery restrictions.",
                Fix.BATTERY,
            )
        }
        if (state.carBluetoothWanted && !state.bluetoothAllowed) {
            return Diagnosis(
                "Drives may be starting late",
                "The motion sensors can take a minute or two to notice a drive, and a very short one can be over by then. Allow Nearby devices and drives start the moment your car's Bluetooth connects.",
                Fix.BLUETOOTH,
            )
        }
        if (!sawTriggerLately) {
            return Diagnosis(
                "The phone hasn't reported a drive lately",
                "Everything is set up correctly, but the motion sensors haven't said \"in a vehicle\" in the last week. A phone in a bag or mount can be slow to notice; start a drive by hand from the Drives tab when that happens.",
                Fix.NONE,
            )
        }
        return Diagnosis("Nothing is blocking drive tracking", "The last possible drive was checked and recorded normally. If one is missing, look in Recently deleted, or add it by hand from the Drives tab.", Fix.NONE)
    }

    private fun notConfirmed(detail: String?, state: PhoneState): Diagnosis = when (detail) {
        DriveConfirmation.NotConfirmed.NO_GPS.name -> Diagnosis(
            "GPS never got a position",
            "The phone thought a drive was starting, but GPS gave no usable position in time (indoors, an underground garage, or location switched off)." +
                if (state.batteryUnrestricted) "" else " Battery restrictions can also hold GPS back.",
            if (state.batteryUnrestricted) Fix.NONE else Fix.BATTERY,
        )
        DriveConfirmation.NotConfirmed.NEVER_MOVED.name -> Diagnosis("The car didn't move in time", "A possible drive was noticed, but GPS showed no movement before the check ended, so nothing was saved. Sitting parked for a long while before setting off does this.", Fix.NONE)
        DriveConfirmation.NotConfirmed.WALKING_PACE.name -> Diagnosis("It looked like walking", "The phone thought you were in a vehicle, but GPS showed walking pace, so it wasn't saved as a drive.", Fix.NONE)
        DriveConfirmation.NotConfirmed.LOOKED_LIKE_CYCLING_OR_WALKING.name -> Diagnosis("It looked like cycling or walking", "The motion sensors said bicycle or on foot and the speed never went clearly above that, so it wasn't saved as a drive.", Fix.NONE)
        else -> Diagnosis(
            "It didn't look like a car",
            "The movement was too slow or too gentle to tell from a bike ride before the check ended, so it wasn't saved. If this was a real drive, picking your car's Bluetooth in Settings makes it certain next time.",
            if (state.carBluetoothWanted && !state.bluetoothAllowed) Fix.BLUETOOTH else Fix.NONE,
        )
    }

    /** One diary line in plain words, for the list under the answer. */
    fun describe(entry: DetectionEntry): String = when (entry.event) {
        DetectionEntry.Event.TRIGGER -> when (entry.detail) {
            DriveTrigger.BLUETOOTH.name -> "Car Bluetooth connected"
            DriveTrigger.MANUAL.name -> "Drive started by hand"
            else -> "Motion sensors noticed a possible drive"
        }
        DetectionEntry.Event.CONFIRMED -> "GPS confirmed it: drive recorded"
        DetectionEntry.Event.NOT_CONFIRMED -> "Not a drive: " + notConfirmed(entry.detail, ALL_FINE).title.replaceFirstChar { it.lowercase() }
        DetectionEntry.Event.START_REFUSED -> "Android refused to start tracking"
        DetectionEntry.Event.LOCATION_DENIED -> "Location access was missing"
    }

    private val ALL_FINE = PhoneState(true, true, true, true, true, false, true)

    fun encode(log: List<DetectionEntry>): String {
        val array = JSONArray()
        for (entry in log) {
            val item = JSONObject().put("t", entry.timeMillis).put("e", entry.event.name)
            entry.detail?.let { item.put("d", it) }
            array.put(item)
        }
        return array.toString()
    }

    fun decode(text: String?): List<DetectionEntry> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val item = array.getJSONObject(i)
                val event = DetectionEntry.Event.entries.firstOrNull { it.name == item.getString("e") } ?: return@mapNotNull null
                DetectionEntry(item.getLong("t"), event, if (item.has("d")) item.getString("d") else null)
            } catch (e: JSONException) {
                null
            }
        }
    }
}
