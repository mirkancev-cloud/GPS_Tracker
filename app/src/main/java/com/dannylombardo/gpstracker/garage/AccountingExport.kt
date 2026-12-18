package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.Units
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * A year's business drives in the layouts two bookkeeping tools read. Both are best
 * effort: neither tool publishes a fixed file format, so check the first import.
 *
 * - QuickBooks: its mileage import reads the trip layout MileIQ exports, so that's what
 *   this writes (START_DATE*, END_DATE*, CATEGORY*, START*, STOP*, MILES*, ... NOTES).
 * - Wave has no mileage log. Its transaction import takes Date, Description and Amount,
 *   so each business drive becomes an expense line worth its kilometres at the CRA
 *   allowance rate.
 */
object AccountingExport {
    private val quickBooksTime = DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm", Locale.US)
    private val waveDate = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    private fun num(value: Double, decimals: Int = 2) = String.format(Locale.US, "%.${decimals}f", value)

    private fun row(vararg cells: String?) = cells.joinToString(",") { CsvExport.escape(it) }

    /**
     * What each business drive is worth at the CRA rates, in order through the year: the
     * higher rate until 5,000 business km have been driven, the lower one after, with a
     * drive that crosses the line split between them.
     */
    fun values(year: Logbook.Year): Map<Long, Double> {
        var soFar = 0.0
        return year.businessTrips.associate { trip ->
            val km = trip.distanceMeters / 1000
            val value = Logbook.allowanceValue(soFar + km, year.rates) - Logbook.allowanceValue(soFar, year.rates)
            soFar += km
            trip.id to value
        }
    }

    /** [miles] writes the distance column in miles; otherwise it holds kilometres. */
    fun quickBooks(year: Logbook.Year, cars: List<Car>, zone: ZoneId, miles: Boolean, placeOf: (Trip) -> Pair<String?, String?>): String {
        val names = cars.associate { it.id to it.name }
        val worth = values(year)
        val lines = mutableListOf(
            row("START_DATE*", "END_DATE*", "CATEGORY*", "START*", "STOP*", "MILES*", "MILES_VALUE", "PARKING", "TOLLS", "TOTAL", "VEHICLE", "PURPOSE", "NOTES"),
        )
        year.businessTrips.forEach { t ->
            val (from, to) = placeOf(t)
            val km = t.distanceMeters / 1000
            val value = worth[t.id] ?: 0.0
            val parking = t.parkingCost ?: 0.0
            val tolls = t.tollCost ?: 0.0
            lines += row(
                quickBooksTime.format(Instant.ofEpochMilli(t.startTime).atZone(zone)),
                quickBooksTime.format(Instant.ofEpochMilli(t.endTime ?: t.startTime).atZone(zone)),
                "Business",
                from ?: "Start",
                to ?: "End",
                num(if (miles) km / Units.KM_PER_MILE else km),
                num(value),
                num(parking),
                num(tolls),
                num(value + parking + tolls),
                t.carId?.let { names[it] },
                t.purposeNote,
                if (miles) null else "Distance in km",
            )
        }
        return lines.joinToString("\r\n") + "\r\n"
    }

    /** One expense line per business drive (amounts negative, as money out), plus its tolls and parking. */
    fun wave(year: Logbook.Year, zone: ZoneId, placeOf: (Trip) -> Pair<String?, String?>): String {
        val worth = values(year)
        val lines = mutableListOf(row("Date", "Description", "Amount"))
        year.businessTrips.forEach { t ->
            val date = waveDate.format(Instant.ofEpochMilli(t.startTime).atZone(zone))
            val (from, to) = placeOf(t)
            val route = listOfNotNull(from, to).takeIf { it.size == 2 }?.joinToString(" to ")
            val what = listOfNotNull(route, t.purposeNote).joinToString(", ")
            val km = num(t.distanceMeters / 1000, 1)
            lines += row(date, "Mileage: ${if (what.isEmpty()) "business drive" else what} ($km km)", num(-(worth[t.id] ?: 0.0)))
            t.tollCost?.takeIf { it > 0 }?.let { lines += row(date, "Tolls: ${if (what.isEmpty()) "business drive" else what}", num(-it)) }
            t.parkingCost?.takeIf { it > 0 }?.let { lines += row(date, "Parking: ${if (what.isEmpty()) "business drive" else what}", num(-it)) }
        }
        return lines.joinToString("\r\n") + "\r\n"
    }
}

/** Writes a drive's route as GPX 1.1, the open format every mapping tool reads. */
object Gpx {
    data class Point(val latitude: Double, val longitude: Double, val time: Long, val speedMetersPerSecond: Float? = null)

    fun write(name: String, points: List<Point>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"Driven\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("  <trk>\n    <name>").append(escape(name)).append("</name>\n    <trkseg>\n")
        points.forEach { p ->
            append(String.format(Locale.US, "      <trkpt lat=\"%.6f\" lon=\"%.6f\">", p.latitude, p.longitude))
            append("<time>").append(Instant.ofEpochMilli(p.time).toString()).append("</time>")
            append("</trkpt>\n")
        }
        append("    </trkseg>\n  </trk>\n</gpx>\n")
    }

    /** "gpx/2026-03-04_0815_drive-12.gpx": sorts by date in any file browser. */
    fun fileName(tripId: Long, startTime: Long, zone: ZoneId): String =
        "gpx/" + DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.US).format(Instant.ofEpochMilli(startTime).atZone(zone)) + "_drive-$tripId.gpx"

    internal fun escape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
