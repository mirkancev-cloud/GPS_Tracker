package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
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
    enum class Fix(private val labelId: Int?) {
        NONE(null),
        TURN_ON(R.string.drv_missed_fix_turn_on),
        PERMISSIONS(R.string.drv_missed_fix_permissions),
        BATTERY(R.string.drv_missed_fix_battery),
        BLUETOOTH(R.string.drv_missed_fix_bluetooth),
        ;

        fun label(words: Words): String? = labelId?.let { words.get(it) }

        /** The button's text in the app's language, for callers without a [Words] to hand. */
        val label: String? get() = label(Words.app)
    }

    data class Diagnosis(val title: String, val text: String, val fix: Fix)

    /** The most likely reason the last drive was missed, most certain causes first, worded by [words]. */
    fun diagnose(log: List<DetectionEntry>, state: PhoneState, now: Long, words: Words = Words.app): Diagnosis {
        if (!state.autoTrack) {
            return Diagnosis(words.get(R.string.drv_missed_off_title), words.get(R.string.drv_missed_off_text), Fix.TURN_ON)
        }
        if (!state.location) {
            return Diagnosis(words.get(R.string.drv_missed_location_title), words.get(R.string.drv_missed_location_text), Fix.PERMISSIONS)
        }
        if (!state.activityRecognition) {
            return Diagnosis(words.get(R.string.drv_missed_activity_title), words.get(R.string.drv_missed_activity_text), Fix.PERMISSIONS)
        }
        if (!state.backgroundLocation) {
            return Diagnosis(words.get(R.string.drv_missed_background_title), words.get(R.string.drv_missed_background_text), Fix.PERMISSIONS)
        }
        val lastProblem = log.lastOrNull { it.event != DetectionEntry.Event.TRIGGER && it.event != DetectionEntry.Event.CONFIRMED }
        val lastConfirmed = log.lastOrNull { it.event == DetectionEntry.Event.CONFIRMED }
        val problemIsLatest = lastProblem != null && (lastConfirmed == null || lastProblem.timeMillis > lastConfirmed.timeMillis)
        if (problemIsLatest && lastProblem != null) {
            when (lastProblem.event) {
                DetectionEntry.Event.START_REFUSED -> return Diagnosis(
                    words.get(R.string.drv_missed_refused_title),
                    if (state.batteryUnrestricted) words.get(R.string.drv_missed_refused_text_permissions) else words.get(R.string.drv_missed_refused_text_battery),
                    if (state.batteryUnrestricted) Fix.PERMISSIONS else Fix.BATTERY,
                )
                DetectionEntry.Event.LOCATION_DENIED -> return Diagnosis(words.get(R.string.drv_missed_denied_title), words.get(R.string.drv_missed_denied_text), Fix.PERMISSIONS)
                DetectionEntry.Event.NOT_CONFIRMED -> return notConfirmed(lastProblem.detail, state, words)
                else -> Unit
            }
        }
        val sawTriggerLately = log.any { it.event == DetectionEntry.Event.TRIGGER && now - it.timeMillis <= WEEK_MS }
        if (!state.batteryUnrestricted) {
            return Diagnosis(
                words.get(R.string.drv_missed_sleep_title),
                if (sawTriggerLately) words.get(R.string.drv_missed_sleep_text) else words.get(R.string.drv_missed_sleep_text_no_trigger),
                Fix.BATTERY,
            )
        }
        if (state.carBluetoothWanted && !state.bluetoothAllowed) {
            return Diagnosis(words.get(R.string.drv_missed_late_title), words.get(R.string.drv_missed_late_text), Fix.BLUETOOTH)
        }
        if (!sawTriggerLately) {
            return Diagnosis(words.get(R.string.drv_missed_quiet_title), words.get(R.string.drv_missed_quiet_text), Fix.NONE)
        }
        return Diagnosis(words.get(R.string.drv_missed_ok_title), words.get(R.string.drv_missed_ok_text), Fix.NONE)
    }

    private fun notConfirmed(detail: String?, state: PhoneState, words: Words): Diagnosis = when (detail) {
        DriveConfirmation.NotConfirmed.NO_GPS.name -> Diagnosis(
            words.get(R.string.drv_missed_no_gps_title),
            if (state.batteryUnrestricted) words.get(R.string.drv_missed_no_gps_text) else words.get(R.string.drv_missed_no_gps_text_battery),
            if (state.batteryUnrestricted) Fix.NONE else Fix.BATTERY,
        )
        DriveConfirmation.NotConfirmed.NEVER_MOVED.name -> Diagnosis(words.get(R.string.drv_missed_never_moved_title), words.get(R.string.drv_missed_never_moved_text), Fix.NONE)
        DriveConfirmation.NotConfirmed.WALKING_PACE.name -> Diagnosis(words.get(R.string.drv_missed_walking_title), words.get(R.string.drv_missed_walking_text), Fix.NONE)
        DriveConfirmation.NotConfirmed.LOOKED_LIKE_CYCLING_OR_WALKING.name -> Diagnosis(words.get(R.string.drv_missed_cycling_title), words.get(R.string.drv_missed_cycling_text), Fix.NONE)
        else -> Diagnosis(
            words.get(R.string.drv_missed_not_car_title),
            words.get(R.string.drv_missed_not_car_text),
            if (state.carBluetoothWanted && !state.bluetoothAllowed) Fix.BLUETOOTH else Fix.NONE,
        )
    }

    /** One diary line in plain words, for the list under the answer. */
    fun describe(entry: DetectionEntry, words: Words = Words.app): String = when (entry.event) {
        DetectionEntry.Event.TRIGGER -> when (entry.detail) {
            DriveTrigger.BLUETOOTH.name -> words.get(R.string.drv_missed_event_bluetooth)
            DriveTrigger.MANUAL.name -> words.get(R.string.drv_missed_event_manual)
            else -> words.get(R.string.drv_missed_event_sensors)
        }
        DetectionEntry.Event.CONFIRMED -> words.get(R.string.drv_missed_event_confirmed)
        DetectionEntry.Event.NOT_CONFIRMED ->
            words.get(R.string.drv_missed_event_not_confirmed, notConfirmed(entry.detail, ALL_FINE, words).title.replaceFirstChar { it.lowercase(words.locale) })
        DetectionEntry.Event.START_REFUSED -> words.get(R.string.drv_missed_event_refused)
        DetectionEntry.Event.LOCATION_DENIED -> words.get(R.string.drv_missed_event_denied)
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
