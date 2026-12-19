package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * How ready a year's logbook is to hand to an accountant: how many of your drives say
 * Business or Personal, which business drives lack a reason, and which cars used for business
 * lack a start-of-year or end-of-year odometer reading. Each gap comes with where to fix it.
 * Pure Kotlin so it can be tested.
 */
object LogbookCompleteness {

    data class Report(
        val year: Int,
        val drives: Int,
        val withPurpose: Int,
        /** The oldest drive not yet marked Business or Personal. */
        val firstUnmarkedTripId: Long?,
        val businessMissingReason: Int,
        val firstMissingReasonTripId: Long?,
        /** Cars with business kilometres but no reading at one end of the year. */
        val carsMissingOdometer: List<String>,
    ) {
        /** Share of the year's drives with a purpose, 0 to 100 (100 when there are none). */
        val percentWithPurpose: Int get() = if (drives == 0) 100 else (withPurpose * 100.0 / drives).roundToInt().coerceAtMost(if (withPurpose < drives) 99 else 100)

        val isComplete: Boolean get() = withPurpose == drives && businessMissingReason == 0 && carsMissingOdometer.isEmpty()
    }

    fun check(year: Int, trips: List<Trip>, cars: List<Car>, readings: List<OdometerReading>, zone: ZoneId): Report {
        val start = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        // Someone else's drives never go in your logbook, so they don't need a purpose.
        val mine = trips
            .filter { it.deletedAt == null && it.endTime != null && it.countsAsMine && it.startTime in start until end }
            .sortedBy { it.startTime }
        val unmarked = mine.filter { it.tripPurpose == null }
        val noReason = mine.filter { it.tripPurpose == TripPurpose.BUSINESS && it.purposeNote.isNullOrBlank() }
        val missingOdometer = Logbook.year(year, trips, cars, zone, readings).cars
            .filter { it.businessKm > 0 && (it.odometerStart == null || it.odometerEnd == null) }
            .map { it.car?.name ?: Words.get("lg_deleted_car") }
        return Report(
            year = year,
            drives = mine.size,
            withPurpose = mine.size - unmarked.size,
            firstUnmarkedTripId = unmarked.firstOrNull()?.id,
            businessMissingReason = noReason.size,
            firstMissingReasonTripId = noReason.firstOrNull()?.id,
            carsMissingOdometer = missingOdometer,
        )
    }
}
