package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import java.util.Locale

/**
 * "Where did I park?": the end of the car's latest drive. Only drives the phone recorded
 * count (one typed in by hand has no real end point), and not ones in someone else's car,
 * since yours didn't move. After [MAX_AGE_MILLIS] the answer is likely stale (the car's been
 * moved by someone else, or you've stopped caring), so nothing is shown.
 */
object Parking {
    const val MAX_AGE_MILLIS = 3 * 24 * 60 * 60 * 1000L

    data class Spot(val tripId: Long, val latitude: Double, val longitude: Double, val endedAt: Long)

    /**
     * The drive whose end is where [carId] is parked, or null while a drive is [recording]
     * or when the latest one ended over [MAX_AGE_MILLIS] ago. With [carId] null any car's
     * drive counts.
     */
    fun lastDrive(trips: List<Trip>, carId: Long?, now: Long, recording: Boolean): Trip? {
        if (recording) return null
        val latest = trips
            .filter { it.endTime != null && it.deletedAt == null && !it.isManual && !it.notMyCar }
            .filter { carId == null || it.carId == null || it.carId == carId }
            .maxByOrNull { it.endTime!! }
            ?: return null
        return latest.takeIf { now - latest.endTime!! <= MAX_AGE_MILLIS }
    }

    /** Google Maps directions to the spot, which opens the Maps app when it's installed. */
    fun directionsUrl(latitude: Double, longitude: Double): String =
        String.format(Locale.US, "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f", latitude, longitude)
}
