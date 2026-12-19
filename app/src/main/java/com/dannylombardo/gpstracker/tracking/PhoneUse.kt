package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R

/**
 * Counts how often the phone was picked up while the car was moving during a drive.
 * It only hears the phone's own "screen turned on" and "unlocked" announcements, which need
 * no permission, and never sees what was on the screen. Pure Kotlin so it can be tested;
 * [PhoneUseWatcher] listens during a drive.
 *
 * One pickup usually announces itself twice (screen on, then unlocked), so events within
 * [SAME_PICKUP_MS] of each other count once. Events while the car is standing still (a red
 * light, parked with the engine running) aren't counted.
 */
class PhoneUseCounter {
    var pickups: Int = 0
        private set

    private var lastEventAt = Long.MIN_VALUE

    /** [moving] is whether GPS showed the car moving in the last few seconds. */
    fun onScreenEvent(timeMillis: Long, moving: Boolean) {
        val samePickup = lastEventAt != Long.MIN_VALUE && timeMillis - lastEventAt < SAME_PICKUP_MS
        // Remembered even when standing still, so unlocking at a light and driving off isn't counted late.
        lastEventAt = timeMillis
        if (!moving || samePickup) return
        pickups++
    }

    companion object {
        const val SAME_PICKUP_MS = 15_000L

        /** A speed reading this recent and this fast means "moving". */
        const val MOVING_SPEED = 2.0
        const val FRESH_SPEED_MS = 15_000L

        fun isMoving(speedMetersPerSecond: Double?, lastFixTime: Long?, now: Long): Boolean =
            speedMetersPerSecond != null && lastFixTime != null && now - lastFixTime <= FRESH_SPEED_MS && speedMetersPerSecond >= MOVING_SPEED
    }
}

/** How pickups touch a drive's score, when the user asks for that. */
object PhoneUseScore {
    const val POINTS_PER_PICKUP = 2

    /** Lightly: phone use can never take more than this off a drive. */
    const val MAX_PENALTY = 10

    fun penalty(pickups: Int): Int = (pickups.coerceAtLeast(0) * POINTS_PER_PICKUP).coerceAtMost(MAX_PENALTY)

    fun adjusted(score: Int, pickups: Int): Int = (score - penalty(pickups)).coerceAtLeast(0)

    fun describe(pickups: Int, words: Words): String = when (pickups) {
        0 -> words.get(R.string.drv_phone_none)
        1 -> words.get(R.string.drv_phone_once)
        else -> words.get(R.string.drv_phone_times, pickups)
    }
}
