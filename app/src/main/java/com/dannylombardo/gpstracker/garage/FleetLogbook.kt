package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * Sharing a business logbook inside a small fleet without any server or account. A driver
 * turns their own business drives for a period into one file, signs it off, and sends it
 * with whatever app they like; the owner or bookkeeper opens several drivers' files on the
 * Fleet page, which totals them, points out gaps and overlaps and makes one combined
 * spreadsheet or PDF.
 *
 * The file holds only what the printed logbook holds: business drives (date and times,
 * vehicle, from and to as the logbook prints them, the reason, kilometres, tolls and
 * parking) and each vehicle's odometer readings and total kilometres for the business
 * share. No routes, no personal drives.
 *
 * The sign-off is the driver's own statement, and the checksum only catches a file that was
 * damaged or edited by accident. Neither is a cryptographic signature: nothing here proves
 * who made a file.
 */
object FleetLogbook {
    const val FORMAT = "driven-fleet-logbook"
    const val VERSION = 1
    const val FILE_SUFFIX = ".driven-logbook.json"

    /** More than this is not a year of one person's driving; refuse rather than choke. */
    const val MAX_DRIVES = 20_000
    const val MAX_FILE_BYTES = 8 * 1024 * 1024

    data class Vehicle(val name: String, val odometerStart: Double?, val odometerEnd: Double?, val totalKm: Double)

    data class Drive(
        val start: LocalDateTime,
        val end: LocalDateTime,
        val vehicle: String,
        val km: Double,
        val reason: String?,
        val from: String?,
        val to: String?,
        val tolls: Double?,
        val parking: Double?,
    )

    data class File(
        val driver: String,
        val from: LocalDate,
        /** The day after the last day covered. */
        val until: LocalDate,
        val createdAt: Long,
        val signedBy: String,
        val signedAt: Long,
        val vehicles: List<Vehicle>,
        val drives: List<Drive>,
    ) {
        val businessKm: Double get() = drives.sumOf { it.km }
        val tolls: Double get() = drives.sumOf { it.tolls ?: 0.0 }
        val parking: Double get() = drives.sumOf { it.parking ?: 0.0 }

        /** Identifies the file's contents: the same logbook imported twice has the same one. */
        val checksum: String get() = checksum(this)
    }

    /**
     * The driver's own logbook for [from, until) as a file to share. [year] is the logbook
     * year already worked out ([Logbook.year]); only its business drives inside the period
     * go in. [placeOf] names a drive's ends the way the printed logbook does.
     */
    fun build(
        driver: String,
        from: LocalDate,
        until: LocalDate,
        year: Logbook.Year,
        zone: ZoneId,
        now: Long,
        placeOf: (Trip) -> Pair<String?, String?>,
    ): File {
        fun local(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().withSecond(0).withNano(0)
        val names = year.cars.associate { it.car?.id to (it.car?.name ?: "") }
        val drives = year.businessTrips.filter { local(it.startTime).toLocalDate().let { d -> d >= from && d < until } }.map { t ->
            val (a, b) = placeOf(t)
            Drive(
                start = local(t.startTime),
                end = local(t.endTime ?: t.startTime),
                vehicle = names[t.carId].orEmpty(),
                km = round(t.distanceMeters / 1000, 2),
                reason = t.purposeNote?.trim()?.takeIf { it.isNotEmpty() },
                from = a,
                to = b,
                tolls = t.tollCost,
                parking = t.parkingCost,
            )
        }
        return File(
            driver = driver.trim(),
            from = from,
            until = until,
            createdAt = now,
            signedBy = driver.trim(),
            signedAt = now,
            vehicles = year.cars.map { Vehicle(it.car?.name.orEmpty(), it.odometerStart, it.odometerEnd, round(it.totalKm, 1)) },
            drives = drives,
        )
    }

    private fun round(v: Double, d: Int): Double = java.math.BigDecimal(v.toString()).setScale(d, java.math.RoundingMode.HALF_UP).toDouble()

    private fun num(v: Double?) = v?.let { String.format(Locale.US, "%.3f", it) } ?: "-"

    /** A fingerprint of everything in the file that matters, independent of how the JSON is laid out. */
    fun checksum(f: File): String {
        val text = buildString {
            append(f.driver).append('|').append(f.from).append('|').append(f.until).append('|').append(f.signedBy).append('|').append(f.signedAt).append('\n')
            f.vehicles.forEach { append("V|${it.name}|${num(it.odometerStart)}|${num(it.odometerEnd)}|${num(it.totalKm)}\n") }
            f.drives.forEach {
                append("D|${it.start}|${it.end}|${it.vehicle}|${num(it.km)}|${it.reason.orEmpty()}|${it.from.orEmpty()}|${it.to.orEmpty()}|${num(it.tolls)}|${num(it.parking)}\n")
            }
        }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun encode(f: File): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("createdAt", f.createdAt)
        put("driver", f.driver)
        put("from", f.from.toString())
        put("until", f.until.toString())
        put("signOff", JSONObject().put("by", f.signedBy).put("at", f.signedAt))
        put("vehicles", JSONArray(f.vehicles.map { v ->
            JSONObject().put("name", v.name).put("totalKm", v.totalKm).apply {
                v.odometerStart?.let { put("odometerStart", it) }
                v.odometerEnd?.let { put("odometerEnd", it) }
            }
        }))
        put("drives", JSONArray(f.drives.map { d ->
            JSONObject().put("start", d.start.toString()).put("end", d.end.toString()).put("vehicle", d.vehicle).put("km", d.km).apply {
                d.reason?.let { put("reason", it) }
                d.from?.let { put("from", it) }
                d.to?.let { put("to", it) }
                d.tolls?.let { put("tolls", it) }
                d.parking?.let { put("parking", it) }
            }
        }))
        put("checksum", checksum(f))
    }.toString(2)

    /** Why a file was refused. The screen turns each into a sentence. */
    enum class Problem { NOT_A_LOGBOOK, NEWER_VERSION, INCOMPLETE, BAD_DATES, BAD_NUMBERS, DRIVE_OUTSIDE_PERIOD, TOO_BIG, CHANGED_SINCE_SIGNING }

    sealed interface Read {
        data class Ok(val file: File) : Read
        data class Refused(val problem: Problem) : Read
    }

    /** Reads and checks a shared file. Nothing is trusted: every field is checked before a [File] is made. */
    fun decode(text: String): Read {
        if (text.length > MAX_FILE_BYTES) return Read.Refused(Problem.TOO_BIG)
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return Read.Refused(Problem.NOT_A_LOGBOOK)
        if (json.optString("format") != FORMAT) return Read.Refused(Problem.NOT_A_LOGBOOK)
        val version = json.optInt("version", -1)
        if (version > VERSION) return Read.Refused(Problem.NEWER_VERSION)
        if (version < 1) return Read.Refused(Problem.NOT_A_LOGBOOK)
        val driver = json.optString("driver").trim()
        val sign = json.optJSONObject("signOff")
        val vehiclesJson = json.optJSONArray("vehicles")
        val drivesJson = json.optJSONArray("drives")
        if (driver.isEmpty() || sign == null || vehiclesJson == null || drivesJson == null || sign.optString("by").isBlank() || !sign.has("at")) {
            return Read.Refused(Problem.INCOMPLETE)
        }
        if (drivesJson.length() > MAX_DRIVES) return Read.Refused(Problem.TOO_BIG)
        val from = runCatching { LocalDate.parse(json.optString("from")) }.getOrNull()
        val until = runCatching { LocalDate.parse(json.optString("until")) }.getOrNull()
        if (from == null || until == null || until <= from) return Read.Refused(Problem.BAD_DATES)

        fun number(o: JSONObject, key: String): Double? = if (o.has(key) && !o.isNull(key)) o.optDouble(key, Double.NaN) else null
        fun text(o: JSONObject, key: String): String? = if (o.has(key) && !o.isNull(key)) o.optString(key).takeIf { it.isNotEmpty() } else null
        fun bad(v: Double?) = v != null && (v.isNaN() || v.isInfinite() || v < 0)

        val vehicles = (0 until vehiclesJson.length()).map { i ->
            val o = vehiclesJson.optJSONObject(i) ?: return Read.Refused(Problem.INCOMPLETE)
            val v = Vehicle(o.optString("name"), number(o, "odometerStart"), number(o, "odometerEnd"), number(o, "totalKm") ?: return Read.Refused(Problem.INCOMPLETE))
            if (bad(v.odometerStart) || bad(v.odometerEnd) || bad(v.totalKm)) return Read.Refused(Problem.BAD_NUMBERS)
            v
        }
        val drives = (0 until drivesJson.length()).map { i ->
            val o = drivesJson.optJSONObject(i) ?: return Read.Refused(Problem.INCOMPLETE)
            val start = runCatching { LocalDateTime.parse(o.optString("start")) }.getOrNull() ?: return Read.Refused(Problem.BAD_DATES)
            val end = runCatching { LocalDateTime.parse(o.optString("end")) }.getOrNull() ?: return Read.Refused(Problem.BAD_DATES)
            if (end < start) return Read.Refused(Problem.BAD_DATES)
            val d = Drive(start, end, o.optString("vehicle"), number(o, "km") ?: return Read.Refused(Problem.INCOMPLETE), text(o, "reason"), text(o, "from"), text(o, "to"), number(o, "tolls"), number(o, "parking"))
            // 5,000 km in one drive is not a drive.
            if (bad(d.km) || d.km > 5_000 || bad(d.tolls) || bad(d.parking)) return Read.Refused(Problem.BAD_NUMBERS)
            if (start.toLocalDate() < from || start.toLocalDate() >= until) return Read.Refused(Problem.DRIVE_OUTSIDE_PERIOD)
            d
        }
        val file = File(driver, from, until, json.optLong("createdAt"), sign.optString("by").trim(), sign.optLong("at"), vehicles, drives)
        if (json.optString("checksum") != checksum(file)) return Read.Refused(Problem.CHANGED_SINCE_SIGNING)
        return Read.Ok(file)
    }

    // ---- The Fleet page: several drivers' files together ----

    data class DriverTotal(val driver: String, val drives: Int, val km: Double, val tolls: Double, val parking: Double)

    data class VehicleTotal(val vehicle: String, val drives: Int, val businessKm: Double, val drivers: List<String>)

    sealed interface Flag {
        /** Two business drives in the same vehicle at the same time. */
        data class Overlap(val vehicle: String, val first: Pair<String, Drive>, val second: Pair<String, Drive>) : Flag

        /** A driver's files leave these days uncovered between them. */
        data class PeriodGap(val driver: String, val from: LocalDate, val until: LocalDate) : Flag

        /** A file has no odometer reading for a vehicle it has business drives in. */
        data class NoOdometer(val driver: String, val vehicle: String) : Flag

        /** A business drive with no reason given. */
        data class NoReason(val driver: String, val count: Int) : Flag
    }

    data class Summary(val drivers: List<DriverTotal>, val vehicles: List<VehicleTotal>, val flags: List<Flag>) {
        val km: Double get() = drivers.sumOf { it.km }
    }

    fun summarise(files: List<File>): Summary {
        val all = files.flatMap { f -> f.drives.map { f.driver to it } }
        val drivers = all.groupBy { it.first }.map { (driver, list) ->
            DriverTotal(driver, list.size, list.sumOf { it.second.km }, list.sumOf { it.second.tolls ?: 0.0 }, list.sumOf { it.second.parking ?: 0.0 })
        }.sortedByDescending { it.km }
        val vehicles = all.groupBy { it.second.vehicle }.map { (vehicle, list) ->
            VehicleTotal(vehicle, list.size, list.sumOf { it.second.km }, list.map { it.first }.distinct().sorted())
        }.sortedByDescending { it.businessKm }

        val flags = mutableListOf<Flag>()
        // Overlaps: within one vehicle, sorted by start, a drive that begins before the one before it ended.
        all.groupBy { it.second.vehicle }.forEach { (vehicle, list) ->
            val sorted = list.sortedBy { it.second.start }
            for (i in 1 until sorted.size) {
                if (sorted[i].second.start < sorted[i - 1].second.end) flags += Flag.Overlap(vehicle, sorted[i - 1], sorted[i])
            }
        }
        files.groupBy { it.driver }.forEach { (driver, list) ->
            val sorted = list.sortedBy { it.from }
            for (i in 1 until sorted.size) {
                if (sorted[i].from > sorted[i - 1].until) flags += Flag.PeriodGap(driver, sorted[i - 1].until, sorted[i].from)
            }
        }
        for (f in files) {
            val used = f.drives.map { it.vehicle }.toSet()
            f.vehicles.filter { it.name in used && (it.odometerStart == null || it.odometerEnd == null) }.forEach { flags += Flag.NoOdometer(f.driver, it.name) }
            f.drives.count { it.reason == null }.takeIf { it > 0 }?.let { flags += Flag.NoReason(f.driver, it) }
        }
        return Summary(drivers, vehicles, flags)
    }

    /** The column titles and words of the combined exports, so they can be in the reader's language. */
    data class Labels(
        val title: String,
        val driver: String,
        val date: String,
        val start: String,
        val end: String,
        val vehicle: String,
        val from: String,
        val to: String,
        val reason: String,
        val km: String,
        val tolls: String,
        val parking: String,
        val drives: String,
        val perDriver: String,
        val perVehicle: String,
        val drivers: String,
        val note: String,
    )

    val ENGLISH = Labels(
        "Fleet business logbook", "Driver", "Date", "Start", "End", "Vehicle", "From", "To", "Reason", "Distance (km)", "Tolls", "Parking",
        "Drives", "Totals per driver", "Totals per vehicle", "Drivers",
        "Combined from each driver's own signed-off logbook file. Not checked against the vehicles.",
    )

    private fun n(v: Double, d: Int = 2) = String.format(Locale.US, "%.${d}f", v)

    private fun row(vararg cells: String?) = cells.joinToString(",") { CsvExport.escape(it) }

    /** Every driver's business drives in date order, then the totals per driver and per vehicle. */
    fun csv(files: List<File>, labels: Labels = ENGLISH): String {
        val s = summarise(files)
        val lines = mutableListOf(
            row(labels.title),
            row(labels.driver, labels.date, labels.start, labels.end, labels.vehicle, labels.from, labels.to, labels.reason, labels.km, labels.tolls, labels.parking),
        )
        files.flatMap { f -> f.drives.map { f.driver to it } }.sortedBy { it.second.start }.forEach { (driver, d) ->
            lines += row(
                driver, d.start.toLocalDate().toString(), d.start.toLocalTime().toString(), d.end.toLocalTime().toString(), d.vehicle,
                d.from, d.to, d.reason, n(d.km), d.tolls?.let { n(it) }, d.parking?.let { n(it) },
            )
        }
        lines += ""
        lines += row(labels.perDriver)
        lines += row(labels.driver, labels.drives, labels.km, labels.tolls, labels.parking)
        s.drivers.forEach { lines += row(it.driver, it.drives.toString(), n(it.km, 1), n(it.tolls), n(it.parking)) }
        lines += ""
        lines += row(labels.perVehicle)
        lines += row(labels.vehicle, labels.drives, labels.km, labels.drivers)
        s.vehicles.forEach { lines += row(it.vehicle, it.drives.toString(), n(it.businessKm, 1), it.drivers.joinToString(" / ")) }
        lines += ""
        lines += row(labels.note)
        return lines.joinToString("\r\n") + "\r\n"
    }

    /** The same as a short report, for the PDF: totals first, then every drive on a line. */
    fun report(files: List<File>, labels: Labels = ENGLISH): ResaleReport.Report {
        val s = summarise(files)
        return ResaleReport.Report(
            title = labels.title,
            sections = listOf(
                ResaleReport.Section(labels.perDriver, s.drivers.map { "${it.driver}: ${it.drives} ${labels.drives.lowercase()}, ${n(it.km, 1)} km, ${labels.tolls.lowercase()} ${n(it.tolls)}, ${labels.parking.lowercase()} ${n(it.parking)}" }),
                ResaleReport.Section(labels.perVehicle, s.vehicles.map { "${it.vehicle}: ${it.drives} ${labels.drives.lowercase()}, ${n(it.businessKm, 1)} km (${it.drivers.joinToString(", ")})" }),
                ResaleReport.Section(
                    labels.drives,
                    files.flatMap { f -> f.drives.map { f.driver to it } }.sortedBy { it.second.start }.map { (driver, d) ->
                        listOfNotNull(
                            "${d.start.toLocalDate()} ${d.start.toLocalTime()}-${d.end.toLocalTime()}", driver, d.vehicle,
                            listOfNotNull(d.from, d.to).joinToString(" → ").ifEmpty { null }, d.reason, "${n(d.km)} km",
                        ).joinToString(", ")
                    },
                ),
            ),
            footer = labels.note,
        )
    }
}
