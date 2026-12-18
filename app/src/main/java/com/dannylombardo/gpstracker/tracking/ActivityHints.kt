package com.dannylombardo.gpstracker.tracking

/**
 * The motion sensors' latest opinion on how we're moving, kept so the GPS check for a drive
 * (see [DriveConfirmation]) can tell a bike ride or a walk from a car. Pure logic plus one
 * remembered reading; it lives only in memory, since a reading is stale within minutes.
 */
object ActivityHints {
    /** A reading older than this says nothing about now. */
    const val FRESH_MS = 90_000L

    /** How sure (0 to 100) the sensors must be of cycling or being on foot. */
    const val MIN_CONFIDENCE = 60

    data class Reading(val timeMillis: Long, val inVehicle: Int, val onBicycle: Int, val onFoot: Int)

    @Volatile
    private var latest: Reading? = null

    fun update(reading: Reading) {
        latest = reading
    }

    /** True when the sensors currently say "cycling" or "on foot" more firmly than "in a vehicle". */
    fun nonVehicleLikely(nowMillis: Long): Boolean = nonVehicleLikely(latest, nowMillis)

    fun nonVehicleLikely(reading: Reading?, nowMillis: Long): Boolean {
        if (reading == null || nowMillis - reading.timeMillis > FRESH_MS) return false
        val other = maxOf(reading.onBicycle, reading.onFoot)
        return other >= MIN_CONFIDENCE && other > reading.inVehicle
    }
}
