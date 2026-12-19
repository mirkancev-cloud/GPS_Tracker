package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import java.util.Locale
import kotlin.math.sqrt

/**
 * Decides, from the phone's accelerometer and the drive's GPS speed, whether the car was
 * probably in a crash. Pure Kotlin so it can be tested on made-up traces; [CrashWatcher]
 * feeds it during a drive.
 *
 * A phone feels hard knocks all the time (potholes, being dropped, tossed on the seat), so
 * one big jolt is never enough. All of this must be true:
 * 1. a jolt of at least [IMPACT_G] g,
 * 2. while GPS showed the car moving at [MIN_SPEED_BEFORE] or more just before it, and
 * 3. afterwards the car stayed put: no GPS movement from [SETTLE_MS] to [DECIDE_MS] after the
 *    jolt, and the phone itself lying still for that time (a moving car always shakes it).
 * A dropped phone fails 2 or 3, a pothole fails 1 and 3, hard braking fails 1.
 *
 * It errs towards silence. It will miss crashes: a low-speed bump, a crash the car rolls on
 * from, a phone that breaks or flies out, or one whose sensor can't read hard jolts. It is
 * not an emergency service.
 */
class CrashDetector {
    /** What was seen, for the alert. */
    data class Crash(val impactMillis: Long, val peakG: Double, val speedBeforeMetersPerSecond: Double)

    private var lastSpeedAt = Long.MIN_VALUE
    private var lastSpeed = 0.0

    private var impactAt = Long.MIN_VALUE
    private var peak = 0.0
    private var speedBefore = 0.0
    private var movedAfter = false
    private var stillCount = 0
    private var stillSum = 0.0
    private var stillSumSquares = 0.0

    private var quietUntil = Long.MIN_VALUE

    /** A GPS fix's speed (m/s). Fixes only arrive while the car moves, so silence means standing still. */
    // GPS fixes and sensor readings arrive on different threads.
    @Synchronized
    fun onSpeed(timeMillis: Long, speedMetersPerSecond: Double) {
        lastSpeedAt = timeMillis
        lastSpeed = speedMetersPerSecond
        if (impactAt != Long.MIN_VALUE && timeMillis >= impactAt + SETTLE_MS && speedMetersPerSecond >= MOVING_SPEED) movedAfter = true
    }

    /**
     * One accelerometer reading: the total acceleration in m/s² (about 9.8 at rest).
     * Returns a [Crash] at the moment one is decided, otherwise null.
     */
    @Synchronized
    fun onAcceleration(timeMillis: Long, magnitude: Double): Crash? {
        if (impactAt == Long.MIN_VALUE) {
            val moving = lastSpeedAt != Long.MIN_VALUE && timeMillis - lastSpeedAt <= FRESH_SPEED_MS && lastSpeed >= MIN_SPEED_BEFORE
            if (timeMillis >= quietUntil && moving && magnitude >= IMPACT_G * G) {
                impactAt = timeMillis
                peak = magnitude
                speedBefore = lastSpeed
                movedAfter = false
                stillCount = 0
                stillSum = 0.0
                stillSumSquares = 0.0
            }
            return null
        }
        val since = timeMillis - impactAt
        if (since < SETTLE_MS) {
            // The jolt itself and the tumbling right after it.
            if (magnitude > peak) peak = magnitude
            return null
        }
        if (since < DECIDE_MS) {
            stillCount++
            stillSum += magnitude
            stillSumSquares += magnitude * magnitude
            return null
        }
        val crash = if (!movedAfter && stillCount >= MIN_STILL_SAMPLES && spread() <= STILL_SPREAD) {
            Crash(impactAt, peak / G, speedBefore)
        } else {
            null
        }
        impactAt = Long.MIN_VALUE
        // One alert per incident, and no second look at the same knocks.
        quietUntil = timeMillis + if (crash != null) QUIET_AFTER_ALERT_MS else 0
        return crash
    }

    /** How much the readings varied while waiting (standard deviation, m/s²): near zero for a phone lying still. */
    private fun spread(): Double {
        val mean = stillSum / stillCount
        return sqrt((stillSumSquares / stillCount - mean * mean).coerceAtLeast(0.0))
    }

    companion object {
        const val G = 9.80665

        /** Potholes and speed bumps reach 2 to 3 g on a phone in a holder; crashes go far beyond. */
        const val IMPACT_G = 4.0

        /** 25 km/h: slower knocks are parking bumps, and a phone dropped in a parked car doesn't count. */
        const val MIN_SPEED_BEFORE = 7.0

        /** The speed must come from a fix this recent, so "was moving" means at the jolt, not a while before. */
        const val FRESH_SPEED_MS = 6_000L

        /** A crash stops the car within seconds; ordinary braking after dropping the phone takes longer. */
        const val SETTLE_MS = 4_000L

        /** How long after the jolt the car must have stayed put before the alert. */
        const val DECIDE_MS = 20_000L

        const val MOVING_SPEED = 2.0

        /** A running engine and road keep a phone shaking by more than this. */
        const val STILL_SPREAD = 0.8

        /** Enough readings to judge stillness (about two seconds' worth at the slowest rate used). */
        const val MIN_STILL_SAMPLES = 30

        const val QUIET_AFTER_ALERT_MS = 5 * 60_000L
    }
}

/** The words for the alert: what to send, and where the car was last seen. Pure, so it can be tested. */
object CrashMessage {
    fun mapsLink(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", latitude, longitude)

    fun coordinates(latitude: Double, longitude: Double): String = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

    /** The text message offered to the user to send. It says "may", because the app can be wrong. */
    fun text(latitude: Double?, longitude: Double?, words: Words): String =
        if (latitude != null && longitude != null) {
            words.get(R.string.drv_crash_sms_with_place, mapsLink(latitude, longitude))
        } else {
            words.get(R.string.drv_crash_sms)
        }

    /** Digits and a leading plus only, so a typed "(514) 555-0100" works in the SMS and dial screens. */
    fun cleanNumber(number: String): String? {
        val trimmed = number.trim()
        val digits = trimmed.filter { it.isDigit() }
        if (digits.length < 3) return null
        return (if (trimmed.startsWith("+")) "+" else "") + digits
    }
}
