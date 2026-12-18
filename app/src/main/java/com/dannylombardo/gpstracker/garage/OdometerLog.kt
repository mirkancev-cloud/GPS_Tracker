package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.OdometerReading
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Odometer readings around New Year, for the logbook's start and end of year. One reading
 * taken between mid-December and the end of January serves both: the end of the old year
 * and the start of the new one, so the app only ever asks once per car per New Year.
 */
object OdometerLog {

    /** The New Year a reading taken on [date] would count for: the year that starts then. */
    private fun window(year: Int, zone: ZoneId): LongRange {
        val from = LocalDate.of(year - 1, 12, 15).atStartOfDay(zone).toInstant().toEpochMilli()
        val until = LocalDate.of(year, 2, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from until until
    }

    /** The car's reading closest to 1 January of [year], if one was taken around then. */
    fun startOf(year: Int, carId: Long?, readings: List<OdometerReading>, zone: ZoneId): OdometerReading? {
        if (carId == null) return null
        val newYear = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val window = window(year, zone)
        return readings.filter { it.carId == carId && it.time in window }.minByOrNull { abs(it.time - newYear) }
    }

    /** The car's reading at the end of [year]: the one around the following New Year. */
    fun endOf(year: Int, carId: Long?, readings: List<OdometerReading>, zone: ZoneId): OdometerReading? =
        startOf(year + 1, carId, readings, zone)

    /**
     * The New Year (as the year starting) to ask [carId]'s odometer for on [today], or null.
     * Asked from 31 December (or the first time the app is opened after) to the end of
     * January, once the car has been driven, unless there's a reading for it already or you
     * said "Not now" for that New Year.
     */
    fun promptFor(
        today: LocalDate,
        carId: Long,
        readings: List<OdometerReading>,
        hasDrives: Boolean,
        dismissedYear: Int?,
        zone: ZoneId,
    ): Int? {
        val year = when {
            today.monthValue == 12 && today.dayOfMonth == 31 -> today.year + 1
            today.monthValue == 1 -> today.year
            else -> return null
        }
        if (!hasDrives || dismissedYear == year) return null
        return year.takeIf { startOf(it, carId, readings, zone) == null }
    }
}
