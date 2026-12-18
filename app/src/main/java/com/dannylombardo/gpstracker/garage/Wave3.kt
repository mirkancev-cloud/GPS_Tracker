package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The extra spec-sheet details for the car card: the things you get asked for at the
 * parts counter. The spec table can't take new columns without a database change, so
 * these live in prefs, one short line per car.
 */
data class SpecExtras(
    val vin: String = "",
    val tireSize: String = "",
    val oilGrade: String = "",
    val oilCapacityLitres: String = "",
    val wiperDriver: String = "",
    val wiperPassenger: String = "",
    val wiperRear: String = "",
) {
    val isEmpty: Boolean get() = this == SpecExtras()
}

object SpecCard {
    /** The card's rows, top to bottom, leaving out whatever isn't filled in. */
    fun rows(carName: String, spec: CarSpec?, extras: SpecExtras): List<Pair<String, String>> = buildList {
        add("Car" to (spec?.title ?: carName))
        fun row(label: String, value: String?) {
            if (!value.isNullOrBlank()) add(label to value.trim())
        }
        row("Plate", spec?.plate)
        row("VIN", extras.vin.uppercase())
        row("Engine", spec?.engine)
        row("Tires", extras.tireSize)
        row("Oil", listOf(extras.oilGrade.trim(), extras.oilCapacityLitres.trim().takeIf { it.isNotEmpty() }?.let { "$it L" }.orEmpty()).filter { it.isNotEmpty() }.joinToString(", "))
        val wipers = listOfNotNull(
            extras.wiperDriver.trim().takeIf { it.isNotEmpty() }?.let { "driver $it" },
            extras.wiperPassenger.trim().takeIf { it.isNotEmpty() }?.let { "passenger $it" },
            extras.wiperRear.trim().takeIf { it.isNotEmpty() }?.let { "rear $it" },
        )
        row("Wipers", wipers.joinToString(", "))
        row("Fuel tank", spec?.fuelTankLitres?.let { String.format(Locale.US, "%.0f L", it) })
    }

    /** The card as plain text, for a message to a garage or a parts shop. */
    fun text(carName: String, spec: CarSpec?, extras: SpecExtras): String =
        rows(carName, spec, extras).joinToString("\n") { (label, value) -> "$label: $value" }

    /** A VIN is 17 letters and digits and never uses I, O or Q. Null when it's fine or empty. */
    fun vinProblem(vin: String): String? {
        val v = vin.trim().uppercase()
        return when {
            v.isEmpty() -> null
            v.any { it in "IOQ" } -> "A VIN never has I, O or Q (they look like 1 and 0)"
            !v.all { it.isLetterOrDigit() } -> "Letters and digits only"
            v.length != 17 -> "A VIN has 17 characters; this has ${v.length}"
            else -> null
        }
    }

    // Tab-separated, since none of these fields would hold a tab.
    fun encode(e: SpecExtras): String =
        listOf(e.vin, e.tireSize, e.oilGrade, e.oilCapacityLitres, e.wiperDriver, e.wiperPassenger, e.wiperRear).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ').trim() }

    fun decode(text: String?): SpecExtras {
        val f = text.orEmpty().split('\t')
        fun at(i: Int) = f.getOrNull(i).orEmpty()
        return SpecExtras(at(0), at(1), at(2), at(3), at(4), at(5), at(6))
    }
}

object SpecExtrasPrefs {
    private const val FILE = "spec_extras"

    fun load(context: android.content.Context, carId: Long): SpecExtras =
        SpecCard.decode(context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).getString("car_$carId", null))

    fun save(context: android.content.Context, carId: Long, extras: SpecExtras) {
        context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE).edit().putString("car_$carId", SpecCard.encode(extras)).apply()
    }
}

/**
 * "One year ago today": a drive of yours from this date in an earlier year, for a small
 * card on the Garage tab. It only shows on days that have one, which keeps it occasional.
 *
 * - The most recent anniversary wins (one year ago before two), and that day's longest drive.
 * - Only your own finished drives of [MIN_KM] or more: a hop to the corner isn't a memory.
 * - While the app has less than a year of drives, the same day last month is used instead.
 *   Only the same day number counts, so March 31 doesn't borrow February 28.
 */
object OnThisDay {
    const val MIN_KM = 2.0

    data class Memory(val tripId: Long, /** 0 when it was a month ago. */ val yearsAgo: Int, val km: Double, val place: String?) {
        val headline: String
            get() = when (yearsAgo) {
                0 -> "One month ago today"
                1 -> "One year ago today"
                else -> "$yearsAgo years ago today"
            }

        val detail: String get() = "${km.roundToInt().coerceAtLeast(1)} km" + (place?.let { " to $it" } ?: "")
    }

    fun pick(trips: List<Trip>, today: LocalDate, zone: ZoneId, placeOf: (Trip) -> String? = { null }): Memory? {
        val mine = trips.filter { it.endTime != null && it.deletedAt == null && it.countsAsMine && it.distanceMeters >= MIN_KM * 1000 }
        if (mine.isEmpty()) return null
        val byDate = mine.groupBy { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }
        fun memory(date: LocalDate, yearsAgo: Int): Memory? =
            byDate[date]?.maxByOrNull { it.distanceMeters }?.let { Memory(it.id, yearsAgo, it.distanceMeters / 1000, placeOf(it)) }
        val first = byDate.keys.min()
        val years = today.year - first.year
        for (n in 1..years) {
            val date = today.minusYears(n.toLong())
            // February 29 has no anniversary in a normal year; don't borrow the 28th.
            if (date.dayOfMonth != today.dayOfMonth) continue
            memory(date, n)?.let { return it }
        }
        if (first.isAfter(today.minusYears(1))) {
            val date = today.minusMonths(1)
            if (date.dayOfMonth == today.dayOfMonth) return memory(date, 0)
        }
        return null
    }

    /** Where a drive went, from its label ("Home → Work", "To Work") or a hand-typed trip's destination. */
    fun destination(trip: Trip, label: String?): String? = when {
        !trip.toPlace.isNullOrBlank() -> trip.toPlace.trim()
        label == null -> null
        "→" in label -> label.substringAfterLast("→").trim().takeIf { it.isNotEmpty() }
        label.startsWith("To ") -> label.removePrefix("To ").trim()
        else -> null
    }
}

/**
 * The numbers an insurer asks about, for a chosen period, and nothing else: no routes,
 * places, addresses or times of individual drives. From your own finished drives.
 */
object InsuranceReport {
    data class Summary(
        val from: LocalDate,
        /** The day after the last day covered. */
        val until: LocalDate,
        val drives: Int,
        val km: Double,
        val hours: Double,
        /** Share of driving time between 10 pm and 5 am, 0 to 1; null without scored drives. */
        val nightShare: Double?,
        val hardBrakes: Int,
        val hardBrakesPer100Km: Double?,
        val hardAccelsPer100Km: Double?,
        /** Minutes over 120 km/h. */
        val minutesOver120: Long,
        /** Distance-weighted average driving score out of 100. */
        val averageScore: Int?,
        /** Drives the figures above come from (the ones with a GPS analysis). */
        val analysedDrives: Int,
    )

    fun summarise(trips: List<Trip>, insights: Map<Long, DriveInsight>, from: LocalDate, until: LocalDate, zone: ZoneId): Summary {
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = until.atStartOfDay(zone).toInstant().toEpochMilli()
        val mine = trips.filter { it.endTime != null && it.deletedAt == null && it.countsAsMine && it.startTime in start until end }
        val analysed = mine.mapNotNull { t -> insights[t.id]?.let { t to it } }
        val analysedKm = analysed.sumOf { it.first.distanceMeters } / 1000
        val analysedMillis = analysed.sumOf { (it.first.endTime ?: it.first.startTime) - it.first.startTime }
        val scored = analysed.filter { it.second.score != null }
        val scoredMeters = scored.sumOf { it.first.distanceMeters }
        val brakes = analysed.sumOf { it.second.hardBrakes }
        return Summary(
            from = from,
            until = until,
            drives = mine.size,
            km = mine.sumOf { it.distanceMeters } / 1000,
            hours = mine.sumOf { (it.endTime ?: it.startTime) - it.startTime } / 3_600_000.0,
            nightShare = if (analysedMillis > 0) (analysed.sumOf { it.second.nightMillis }.toDouble() / analysedMillis).coerceIn(0.0, 1.0) else null,
            hardBrakes = brakes,
            hardBrakesPer100Km = if (analysedKm > 0) brakes / analysedKm * 100 else null,
            hardAccelsPer100Km = if (analysedKm > 0) analysed.sumOf { it.second.hardAccels } / analysedKm * 100 else null,
            minutesOver120 = analysed.sumOf { it.second.secondsOver120 } / 60,
            averageScore = if (scoredMeters > 0) (scored.sumOf { it.second.score!! * it.first.distanceMeters } / scoredMeters).roundToInt() else null,
            analysedDrives = analysed.size,
        )
    }

    /** The report's lines, label then value, shared by the PDF and the tests. */
    fun lines(s: Summary): List<Pair<String, String>> {
        fun f(v: Double, d: Int = 1) = String.format(Locale.US, "%.${d}f", v)
        return listOf(
            "Distance driven" to "${f(s.km, 0)} km",
            "Drives" to s.drives.toString(),
            "Time behind the wheel" to "${f(s.hours)} h",
            "Driving at night (10 pm to 5 am)" to (s.nightShare?.let { "${(it * 100).roundToInt()}% of driving time" } ?: "–"),
            "Hard brakes per 100 km" to (s.hardBrakesPer100Km?.let { "${f(it)} (${s.hardBrakes} in total)" } ?: "–"),
            "Hard accelerations per 100 km" to (s.hardAccelsPer100Km?.let { f(it) } ?: "–"),
            "Time over 120 km/h" to "${s.minutesOver120} min",
            "Average driving score" to (s.averageScore?.let { "$it / 100" } ?: "–"),
        )
    }
}
