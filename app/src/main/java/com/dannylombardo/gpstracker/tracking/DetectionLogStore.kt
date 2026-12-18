package com.dannylombardo.gpstracker.tracking

import android.content.Context
import androidx.core.content.edit

/** Keeps the [DetectionLog] diary on the phone (the last [DetectionLog.MAX_ENTRIES] events). */
object DetectionLogStore {
    private const val FILE = "detection_log"
    private const val KEY = "entries"

    @Synchronized
    fun record(context: Context, event: DetectionEntry.Event, detail: String? = null) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val log = DetectionLog.add(DetectionLog.decode(prefs.getString(KEY, null)), DetectionEntry(System.currentTimeMillis(), event, detail))
        prefs.edit { putString(KEY, DetectionLog.encode(log)) }
    }

    fun load(context: Context): List<DetectionEntry> =
        DetectionLog.decode(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))

    /** The settings that matter for detection, read from the phone right now. */
    fun phoneState(context: Context) = DetectionLog.PhoneState(
        autoTrack = TrackingPrefs.isAutoTrackEnabled(context),
        location = Permissions.hasLocation(context),
        backgroundLocation = Permissions.hasBackgroundLocation(context),
        activityRecognition = Permissions.hasActivityRecognition(context),
        batteryUnrestricted = BatteryOptimization.isIgnoring(context),
        carBluetoothWanted = TrackingPrefs.isCarBluetoothEnabled(context),
        bluetoothAllowed = Permissions.hasBluetooth(context),
    )
}
