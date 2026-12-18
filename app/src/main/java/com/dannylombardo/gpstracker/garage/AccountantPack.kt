package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * One ZIP for the accountant, for one year: the business logbook, that year's fill-ups and
 * maintenance as spreadsheets, and the receipt photos of that year's fill-ups, named by date
 * and station so they line up with the fill-ups sheet. This works out what goes in it; the
 * Garage writes the file.
 */
object AccountantPack {

    sealed interface Entry {
        val path: String
    }

    data class Text(override val path: String, val content: String) : Entry

    /** A receipt photo, copied from the app's private files ([com.dannylombardo.gpstracker.data.Receipts]). */
    data class Photo(override val path: String, val receiptFile: String) : Entry

    fun fileName(year: Int) = "driven-accountant-pack-$year.zip"

    fun entries(
        year: Int,
        zone: ZoneId,
        logbookCsv: String,
        fuelUps: List<FuelUp>,
        cars: List<Car>,
        stats: Map<Long, FuelEconomy.FuelUpStats>,
        logs: List<MaintenanceLog>,
    ): List<Entry> {
        val from = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val until = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val yearFills = fuelUps.filter { it.deletedAt == null && it.time in from until until }.sortedBy { it.time }
        val yearLogs = logs.filter { it.time in from until until }
        val used = mutableSetOf<String>()
        val photos = yearFills.filter { it.receiptFile != null }.map { Photo(receiptPath(it, zone, used), it.receiptFile!!) }
        return listOf(
            Text("README.txt", readme(year, yearFills.size, yearLogs.size, photos.size)),
            Text("business-logbook-$year.csv", logbookCsv),
            Text("fill-ups-$year.csv", CsvExport.fillUps(yearFills, cars, stats, zone)),
            Text("maintenance-$year.csv", CsvExport.maintenance(yearLogs, cars, zone)),
        ) + photos
    }

    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")

    /** "receipts/2026-03-14_1432_Shell.jpg", made unique if two fill-ups share a minute and station. */
    fun receiptPath(fuelUp: FuelUp, zone: ZoneId, used: MutableSet<String>): String {
        val station = fuelUp.stationName.orEmpty()
            .replace(Regex("[^A-Za-z0-9À-ÿ]+"), "-").trim('-').take(30)
        val base = "receipts/" + stamp.format(Instant.ofEpochMilli(fuelUp.time).atZone(zone)) +
            (if (station.isNotEmpty()) "_$station" else "")
        var path = "$base.jpg"
        var n = 2
        while (!used.add(path)) path = "$base-${n++}.jpg"
        return path
    }

    private fun readme(year: Int, fills: Int, jobs: Int, photos: Int) = """
        Driven: vehicle records for $year
        
        business-logbook-$year.csv   Business drives (date, from, to, reason, km, tolls, parking),
                                    each car's total and business km, odometer readings, and the
                                    CRA per-km allowance estimate (not tax advice).
        fill-ups-$year.csv           $fills fill-ups: litres, price per litre, total, L/100km.
        maintenance-$year.csv        $jobs maintenance jobs with costs.
        receipts/                   $photos receipt photos, named by date, time and station.
        
        Made on the phone by the Driven app. Amounts are in the phone's currency.
    """.trimIndent().replace("\n", "\r\n") + "\r\n"
}
