package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import kotlin.math.sqrt

/**
 * Feeds the phone's accelerometer and the drive's GPS fixes to [CrashDetector] while a drive
 * is recorded, and starts [CrashAlert] when it reports a crash. Only runs when crash alert is
 * switched on with a contact set, so the sensor costs no battery otherwise.
 */
class CrashWatcher private constructor(private val context: Context, private val sensors: SensorManager) : SensorEventListener {
    private val detector = CrashDetector()

    @Volatile
    private var lastFix: Fix? = null

    /** Every usable GPS fix of the drive: its speed for the detector, its place for the alert. */
    fun onFix(fix: Fix) {
        lastFix = fix
        fix.speedMetersPerSecond?.let { detector.onSpeed(fix.timeMillis, it.toDouble()) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val magnitude = sqrt((x * x + y * y + z * z).toDouble())
        // Sensor times count from when the phone started; GPS fixes use the clock. Put them on the clock.
        val time = System.currentTimeMillis() - (SystemClock.elapsedRealtimeNanos() - event.timestamp) / 1_000_000
        val crash = detector.onAcceleration(time, magnitude) ?: return
        Log.i(TAG, "Possible crash: ${"%.1f".format(crash.peakG)} g")
        val where = lastFix
        CrashAlert.start(context, where?.latitude, where?.longitude)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun stop() = sensors.unregisterListener(this)

    companion object {
        private const val TAG = "CrashWatcher"

        /** About 50 readings a second: a crash jolt lasts around a tenth of a second. */
        private const val SAMPLE_MICROS = 20_000

        /** Readings may be handed over in batches up to this late, which saves battery; a crash is judged 20 s later anyway. */
        private const val MAX_DELAY_MICROS = 1_000_000

        /** Starts watching, or returns null when crash alert is off, has no contact, or the phone has no accelerometer. */
        fun start(context: Context): CrashWatcher? {
            if (!CrashAlert.settings(context).isReady) return null
            return try {
                val sensors = context.getSystemService(SensorManager::class.java) ?: return null
                val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
                CrashWatcher(context.applicationContext, sensors).takeIf {
                    sensors.registerListener(it, accelerometer, SAMPLE_MICROS, MAX_DELAY_MICROS)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't watch for crashes", e)
                null
            }
        }
    }
}
