package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.Units
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Reads drives and fill-ups out of the CSV files other apps export (MileIQ, Driversnote,
 * Fuelly, Drivvo), or any spreadsheet saved as CSV once its columns are matched up.
 *
 * Every app's file goes through the same steps: find which column holds what (by the
 * column titles each app uses, or the choices made on screen), read each row into metric,
 * and drop rows already in the app. Other apps change their exports now and then, so the
 * column matching is by name and forgiving, and a row that can't be read is counted and
 * skipped instead of stopping the import.
 */
object AppImport {
    enum class Kind { DRIVES, FILL_UPS }

    enum class Source(private val labelText: String, val kind: Kind) {
        MILEIQ("MileIQ", Kind.DRIVES),
        DRIVERSNOTE("Driversnote", Kind.DRIVES),
        FUELLY("Fuelly", Kind.FILL_UPS),
        DRIVVO("Drivvo", Kind.FILL_UPS),
        OTHER_DRIVES("lg_import_other_drives", Kind.DRIVES),
        OTHER_FILL_UPS("lg_import_other_fill_ups", Kind.FILL_UPS),
        ;

        /** An app's name is the same in every language; only the two "Other" choices are translated. */
        val label: String get() = if (labelText.startsWith("lg_")) Words.get(labelText) else labelText
    }

    /** What a column can hold. [aliases] are column titles, lower case with only letters and digits, best match first. */
    enum class Field(private val key: String, val kind: Kind, val required: Boolean, val aliases: List<String>) {
        START("lg_import_field_start", Kind.DRIVES, true, listOf("startdate", "startdatetime", "date", "datetime", "tripdate", "starttime", "started")),
        START_TIME("lg_import_field_start_time", Kind.DRIVES, false, listOf("starttime", "timestart", "departuretime", "time")),
        END("lg_import_field_end", Kind.DRIVES, false, listOf("enddate", "endtime", "enddatetime", "ended", "stoptime")),
        DISTANCE("lg_import_field_distance", Kind.DRIVES, true, listOf("distance", "miles", "km", "kilometers", "kilometres", "distancekm", "distancemi", "distancemiles", "mileage", "tripdistance")),
        FROM("lg_import_field_from", Kind.DRIVES, false, listOf("from", "startlocation", "startaddress", "origin", "fromaddress", "startplace", "start")),
        TO("lg_import_field_to", Kind.DRIVES, false, listOf("to", "stop", "endlocation", "endaddress", "destination", "toaddress", "endplace", "end")),
        PURPOSE("lg_import_field_purpose", Kind.DRIVES, false, listOf("category", "classification", "triptype", "type", "businesspersonal", "purpose")),
        NOTE("lg_import_field_note", Kind.DRIVES, false, listOf("purpose", "reason", "notes", "note", "description", "comment", "comments")),

        TIME("lg_import_field_time", Kind.FILL_UPS, true, listOf("fuelupdate", "date", "datetime", "filldate", "time")),
        VOLUME("lg_import_field_volume", Kind.FILL_UPS, true, listOf("litres", "liters", "gallons", "volume", "quantity", "fuelamount", "amountl", "volumel", "l", "gal")),
        PRICE("lg_import_field_price", Kind.FILL_UPS, false, listOf("price", "pricel", "priceperlitre", "priceperliter", "pricepergallon", "priceperunit", "unitprice", "pricegal")),
        TOTAL("lg_import_field_total", Kind.FILL_UPS, false, listOf("totalcost", "total", "cost", "amount", "totalprice", "value")),
        STATION("lg_import_field_station", Kind.FILL_UPS, false, listOf("station", "brand", "gasstation", "location", "place")),
        FULL("lg_import_field_full", Kind.FILL_UPS, false, listOf("fulltank", "full", "filledup", "isfull", "partialfuelup", "partial")),
        ;

        val label: String get() = Words.get(key)
    }

    /** How to read a file: whose it is, its units, and which column (by position) holds each field. */
    data class Options(
        val source: Source,
        val distanceInMiles: Boolean,
        val volumeInUsGallons: Boolean,
        /** For dates like 03/04/2026: true reads 3 April, false reads March 4. */
        val dayFirst: Boolean,
        val columns: Map<Field, Int>,
    )

    data class Drive(val start: Long, val end: Long, val meters: Double, val from: String?, val to: String?, val business: Boolean?, val note: String?)

    data class FillUp(val time: Long, val litres: Double, val pricePerLitre: Double, val station: String?, val full: Boolean)

    data class Read(val drives: List<Drive>, val fillUps: List<FillUp>, val unreadable: Int)

    /** A CSV file split into its title row and data rows. */
    data class Table(val header: List<String>, val rows: List<List<String>>)

    // ---------------------------------------------------------------- CSV text

    /**
     * Splits CSV text into rows of cells: quoted cells with commas, doubled quotes and line
     * breaks inside, a leading byte-order mark, and semicolons or tabs instead of commas
     * (whichever the first line uses most) are all handled. Blank lines are dropped.
     */
    fun parseCsv(text: String): List<List<String>> {
        val clean = text.removePrefix("\uFEFF")
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = listOf(',', ';', '\t').maxByOrNull { d -> firstLine.count { it == d } } ?: ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        fun endRow() {
            row.add(cell.toString().trim())
            cell.setLength(0)
            if (row.any { it.isNotEmpty() }) rows.add(row)
            row = ArrayList()
        }
        while (i < clean.length) {
            val c = clean[i]
            when {
                quoted && c == '"' && i + 1 < clean.length && clean[i + 1] == '"' -> {
                    cell.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                !quoted && c == delimiter -> {
                    row.add(cell.toString().trim())
                    cell.setLength(0)
                }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < clean.length && clean[i + 1] == '\n') i++
                    endRow()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    /**
     * The table to import from a file's rows. Usually that's the first row as titles. Drivvo
     * puts several tables in one file, each under a "##Name" line: the refuelling one is used.
     */
    fun table(rows: List<List<String>>): Table? {
        val marks = rows.indices.filter { rows[it].first().startsWith("##") }
        if (marks.isNotEmpty()) {
            val start = marks.firstOrNull { key(rows[it].first()).let { name -> "refuel" in name || "abastec" in name || "fuel" in name } } ?: marks.first()
            val end = marks.firstOrNull { it > start } ?: rows.size
            val body = rows.subList(start + 1, end)
            return if (body.isEmpty()) null else Table(body.first(), body.drop(1))
        }
        return if (rows.isEmpty()) null else Table(rows.first(), rows.drop(1))
    }

    /** A column title boiled down for matching: "START_DATE*" and "Start date" are both "startdate". */
    internal fun key(title: String): String = title.lowercase().filter { it.isLetterOrDigit() }

    // ---------------------------------------------------------------- whose file is it

    /** Guesses which app a file came from by its column titles. Anything unrecognised is "Other". */
    fun detect(table: Table, hadSections: Boolean = false): Source {
        val keys = table.header.map(::key).toSet()
        return when {
            hadSections -> Source.DRIVVO
            "milesvalue" in keys || ("startdate" in keys && "stop" in keys && "miles" in keys) -> Source.MILEIQ
            "fuelupdate" in keys || "missedfuelup" in keys || "partialfuelup" in keys -> Source.FUELLY
            keys.any { it in Field.VOLUME.aliases } && keys.none { it in Field.DISTANCE.aliases - "km" - "miles" } &&
                keys.any { it in Field.PRICE.aliases || it in Field.TOTAL.aliases } -> Source.OTHER_FILL_UPS
            // Driversnote's reports title their columns in words; nothing else here pairs these two.
            "from" in keys && "to" in keys && keys.any { it.startsWith("distance") } -> Source.DRIVERSNOTE
            else -> Source.OTHER_DRIVES
        }
    }

    /** The starting guess for reading [table] as [source]: columns matched by title, units read off the titles. */
    fun guess(table: Table, source: Source): Options {
        val keys = table.header.map(::key)
        val columns = LinkedHashMap<Field, Int>()
        Field.entries.filter { it.kind == source.kind }.forEach { field ->
            // Best alias first; a column already taken by an earlier field isn't used twice.
            val index = field.aliases.firstNotNullOfOrNull { alias ->
                keys.indices.firstOrNull { keys[it] == alias && it !in columns.values }
            } ?: keys.indices.firstOrNull { i -> i !in columns.values && field.aliases.take(3).any { keys[i].startsWith(it) && it.length >= 4 } }
            if (index != null) columns[field] = index
        }
        val distanceTitle = columns[Field.DISTANCE]?.let { keys[it] }.orEmpty()
        val volumeTitle = columns[Field.VOLUME]?.let { keys[it] }.orEmpty()
        return Options(
            source = source,
            distanceInMiles = when {
                "mi" in distanceTitle.removePrefix("kilo") && "km" !in distanceTitle && !distanceTitle.startsWith("kilo") -> true
                "km" in distanceTitle || distanceTitle.startsWith("kilo") -> false
                else -> source == Source.MILEIQ || keys.any { it == "miles" || it == "mpg" }
            },
            volumeInUsGallons = "gal" in volumeTitle || (volumeTitle !in listOf("litres", "liters", "l", "volumel", "amountl") && keys.any { it == "mpg" || it == "gallons" }),
            // MileIQ and Fuelly are American apps: month first. Elsewhere, day first is the safer guess.
            dayFirst = source != Source.MILEIQ && source != Source.FUELLY,
            columns = columns,
        )
    }

    /** The fields [options] still needs a column for before anything can be read. */
    fun missing(options: Options): List<Field> =
        Field.entries.filter { it.kind == options.source.kind && it.required && it !in options.columns }

    // ---------------------------------------------------------------- reading rows

    fun read(table: Table, options: Options, zone: ZoneId): Read {
        val drives = ArrayList<Drive>()
        val fillUps = ArrayList<FillUp>()
        var unreadable = 0
        if (missing(options).isNotEmpty()) return Read(emptyList(), emptyList(), table.rows.size)
        fun cell(row: List<String>, field: Field): String? = options.columns[field]?.let { row.getOrNull(it) }?.trim()?.takeIf { it.isNotEmpty() }
        for (row in table.rows) {
            if (options.source.kind == Kind.DRIVES) {
                val startText = cell(row, Field.START)
                var start = startText?.let { dateTime(it, options.dayFirst) }
                // Some apps put the date and the time in two columns.
                val separateTime = cell(row, Field.START_TIME)
                if (start != null && separateTime != null && !clock.containsMatchIn(startText.orEmpty())) {
                    start = timeOn(start.toLocalDate(), separateTime) ?: start
                }
                val distance = cell(row, Field.DISTANCE)?.let(::number)
                if (start == null || distance == null || distance <= 0) {
                    unreadable++
                    continue
                }
                val meters = Units.metersFrom(distance, if (options.distanceInMiles) com.dannylombardo.gpstracker.data.UnitSystem.US else com.dannylombardo.gpstracker.data.UnitSystem.METRIC)
                val startMillis = start.atZone(zone).toInstant().toEpochMilli()
                val endText = cell(row, Field.END)
                // An end with its own date, or just a time on the start's day; else a guess at 40 km/h.
                val end = endText?.let { dateTime(it, options.dayFirst) ?: timeOn(start.toLocalDate(), it) }
                    ?.atZone(zone)?.toInstant()?.toEpochMilli()?.takeIf { it > startMillis }
                    ?: (startMillis + (meters / (40 / 3.6) * 1000).toLong().coerceAtLeast(60_000))
                val purposeText = cell(row, Field.PURPOSE)
                drives += Drive(startMillis, end, meters, cell(row, Field.FROM), cell(row, Field.TO), business(purposeText), cell(row, Field.NOTE))
            } else {
                val time = cell(row, Field.TIME)?.let { dateTime(it, options.dayFirst) }
                val volume = cell(row, Field.VOLUME)?.let(::number)
                if (time == null || volume == null || volume <= 0) {
                    unreadable++
                    continue
                }
                val litres = if (options.volumeInUsGallons) volume * Units.LITRES_PER_US_GALLON else volume
                val unitPrice = cell(row, Field.PRICE)?.let(::number)?.takeIf { it > 0 }
                val total = cell(row, Field.TOTAL)?.let(::number)?.takeIf { it > 0 }
                val pricePerLitre = when {
                    unitPrice != null -> if (options.volumeInUsGallons) unitPrice / Units.LITRES_PER_US_GALLON else unitPrice
                    total != null -> total / litres
                    else -> 0.0
                }
                val fullTitle = options.columns[Field.FULL]?.let { key(table.header.getOrElse(it) { "" }) }.orEmpty()
                val fullCell = cell(row, Field.FULL)?.let(::yes)
                // Fuelly's column says "partial", which is the opposite question.
                val full = if ("partial" in fullTitle) fullCell != true else fullCell ?: true
                fillUps += FillUp(time.atZone(zone).toInstant().toEpochMilli(), litres, pricePerLitre, cell(row, Field.STATION), full)
            }
        }
        return Read(drives, fillUps, unreadable)
    }

    private val dateFirst = Regex("""(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""")
    private val dateLast = Regex("""(\d{1,2})[-/.](\d{1,2})[-/.](\d{2,4})""")
    private val clock = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([AaPp])?\.?[Mm]?""")

    /** A date with or without a time, in the layouts spreadsheets use. Without a time it's noon. */
    internal fun dateTime(text: String, dayFirst: Boolean): LocalDateTime? {
        val date: LocalDate
        val rest: String
        val iso = dateFirst.find(text)
        if (iso != null) {
            date = runCatching { LocalDate.of(iso.groupValues[1].toInt(), iso.groupValues[2].toInt(), iso.groupValues[3].toInt()) }.getOrNull() ?: return null
            rest = text.substring(iso.range.last + 1)
        } else {
            val m = dateLast.find(text) ?: return null
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val year = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
            // A number over 12 can only be the day, whatever the setting says.
            val (day, month) = when {
                a > 12 -> a to b
                b > 12 -> b to a
                dayFirst -> a to b
                else -> b to a
            }
            date = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
            rest = text.substring(m.range.last + 1)
        }
        return timeOn(date, rest) ?: date.atTime(12, 0)
    }

    /** [date] at the clock time written in [text] ("14:05", "2:05 PM"), or null if there isn't one. */
    internal fun timeOn(date: LocalDate, text: String): LocalDateTime? {
        val m = clock.find(text) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        when (m.groupValues[4].lowercase()) {
            "p" -> if (hour < 12) hour += 12
            "a" -> if (hour == 12) hour = 0
        }
        if (hour > 23 || minute > 59) return null
        return date.atTime(hour, minute, m.groupValues[3].toIntOrNull()?.coerceAtMost(59) ?: 0)
    }

    /** A number out of "1,234.5", "12,5", "$45.10" or "23.4 mi". */
    internal fun number(text: String): Double? {
        val digits = Regex("""-?\d[\d.,\u00A0 ]*""").find(text)?.value?.filter { it.isDigit() || it == '.' || it == ',' || it == '-' } ?: return null
        val normal = when {
            ',' in digits && '.' in digits -> if (digits.lastIndexOf(',') > digits.lastIndexOf('.')) digits.replace(".", "").replace(',', '.') else digits.replace(",", "")
            // "1,234" is a thousand and something; "12,5" is twelve and a half.
            ',' in digits -> if (Regex("""^-?\d{1,3}(,\d{3})+$""").matches(digits)) digits.replace(",", "") else digits.replace(',', '.')
            else -> digits
        }
        return normal.toDoubleOrNull()
    }

    private fun business(text: String?): Boolean? {
        val k = key(text ?: return null)
        return when {
            listOf("business", "work", "affaires", "professionnel", "travail", "commute").any { it in k } -> true
            listOf("personal", "private", "perso", "prive").any { it in k } -> false
            else -> null
        }
    }

    private fun yes(text: String): Boolean? = when (key(text)) {
        "1", "true", "yes", "y", "oui", "full", "x" -> true
        "0", "false", "no", "n", "non", "partial" -> false
        else -> null
    }

    // ---------------------------------------------------------------- duplicates

    /** Starts this close together, with about the same distance, are the same drive. */
    private const val SAME_DRIVE_MS = 2 * 60_000L

    /**
     * The drives worth adding: not already in the app (same start within two minutes and
     * the same distance within 5%), and not twice in the file. Second value: how many were skipped.
     */
    fun newDrives(imported: List<Drive>, existing: List<Trip>): Pair<List<Drive>, Int> {
        val kept = ArrayList<Drive>()
        fun same(aStart: Long, aMeters: Double, bStart: Long, bMeters: Double) =
            abs(aStart - bStart) <= SAME_DRIVE_MS && abs(aMeters - bMeters) <= maxOf(200.0, maxOf(aMeters, bMeters) * 0.05)
        for (d in imported.sortedBy { it.start }) {
            val there = existing.any { it.deletedAt == null && same(it.startTime, it.distanceMeters, d.start, d.meters) } ||
                kept.any { same(it.start, it.meters, d.start, d.meters) }
            if (!there) kept += d
        }
        return kept to imported.size - kept.size
    }

    /** Fill-ups not already there: none within twelve hours with the same litres (to a tenth). */
    fun newFillUps(imported: List<FillUp>, existing: List<FuelUp>): Pair<List<FillUp>, Int> {
        val kept = ArrayList<FillUp>()
        fun same(aTime: Long, aLitres: Double, bTime: Long, bLitres: Double) =
            abs(aTime - bTime) <= 12 * 3_600_000L && abs(aLitres - bLitres) <= 0.1
        for (f in imported.sortedBy { it.time }) {
            val there = existing.any { it.deletedAt == null && same(it.time, it.litres, f.time, f.litres) } ||
                kept.any { same(it.time, it.litres, f.time, f.litres) }
            if (!there) kept += f
        }
        return kept to imported.size - kept.size
    }

    /** An imported drive as a trip "added by hand": no route, marked yours, in [carId]. */
    fun toTrip(drive: Drive, carId: Long?): Trip = Trip(
        startTime = drive.start,
        endTime = drive.end,
        distanceMeters = drive.meters,
        isMine = true,
        carId = carId,
        isManual = true,
        fromPlace = drive.from,
        toPlace = drive.to,
        purpose = drive.business?.let { if (it) "BUSINESS" else "PERSONAL" },
        purposeNote = drive.note?.takeIf { drive.business == true },
    )

    fun toFuelUp(fillUp: FillUp, carId: Long?): FuelUp = FuelUp(
        time = fillUp.time,
        litres = fillUp.litres,
        pricePerLitre = fillUp.pricePerLitre,
        isFullTank = fillUp.full,
        stationName = fillUp.station,
        carId = carId,
    )
}
