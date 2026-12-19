package com.dannylombardo.gpstracker.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Gas prices drivers report to each other, kept in a small shared database (Firestore, in
 * Montréal). The Régie's list stays the main source; a driver's report only ever shows
 * beside it, labelled as a driver's report with its age.
 *
 * What goes online is deliberately tiny, and this file is where it's decided:
 * a report is a station (the Régie's, identified by where the Régie says it is), a fuel
 * grade, a price and the time. Nothing about the person reporting: no account, no sign-in,
 * no device id, no location of the phone, nothing from their drives. Reading works the
 * same way: every phone asks for the same recent reports, so the request doesn't say
 * where you are.
 *
 * This file is the rules and the wire format (the app talks to Firestore's plain web
 * interface, with no Google SDK inside the app); SharedPriceStore does the talking.
 * firestore.rules in the repo's root enforces the same limits on the server.
 */
object SharedPrices {
    /** The kill switch: false and nothing is ever read from or sent to the shared database. */
    const val ENABLED = true

    const val COLLECTION = "gasReports"

    /** When the report was made, stamped by the server so a phone can't backdate one. */
    const val FIELD_TIME = "ts"

    /** When the report should be deleted. Firestore's TTL policy is set on this field. */
    const val FIELD_EXPIRES = "expireAt"

    /** Reports older than this are ignored, and deleted by the server. */
    const val KEEP_MS = 7 * 24 * 60 * 60_000L

    /** A report "from the future" by more than this is a broken clock somewhere: ignored. */
    const val MAX_AHEAD_MS = 10 * 60_000L

    /** Prices travel as whole tenths of a cent per litre (159.4¢ is 1594), so there's no rounding to argue about. */
    const val MIN_PRICE = 500
    const val MAX_PRICE = 5000

    /** On the phone only: a report this far (tenths of a cent) from the Régie's price for the station is taken as a typo. */
    const val MAX_OFF_POSTED = 400

    /** Ask for reports at most this often, and never more than [READ_LIMIT] of them. */
    const val MIN_FETCH_GAP_MS = 60 * 60_000L
    const val READ_LIMIT = 300

    /** One phone, one report every two minutes at most. */
    const val MIN_REPORT_GAP_MS = 2 * 60_000L

    /** The grades the Régie lists, and so the only ones that can be reported. */
    val GRADES = listOf(FuelGrade.REGULAR, FuelGrade.PREMIUM, FuelGrade.DIESEL)

    data class Report(val stationId: String, val grade: FuelGrade, val price: Int, val time: Long) {
        val dollarsPerLitre: Double get() = price / 1000.0
    }

    /**
     * A station's id: the spot the Régie's public list gives for it, to five decimals
     * (about a metre). It's the station's location from public data, not the phone's.
     */
    fun stationId(station: QuebecGasPrices.Station): String =
        "q_${(station.latitude * 100_000).roundToInt()}_${(station.longitude * 100_000).roundToInt()}"

    /** Dollars per litre to tenths of a cent. */
    fun tenths(dollarsPerLitre: Double): Int = (dollarsPerLitre * 1000).roundToInt()

    /** What someone typed off the pump, in cents per litre ("157.9" or "157,9"), as tenths of a cent. */
    fun parseCents(text: String): Int? =
        text.trim().removeSuffix("¢").trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }?.let { (it * 10).roundToInt() }

    enum class Problem { OUT_OF_RANGE, FAR_FROM_POSTED, GRADE_NOT_LISTED }

    /** Why a report can't be sent, or null when it's fine. [posted] is the Régie's price for that station and grade. */
    fun problem(grade: FuelGrade, price: Int, posted: Double?): Problem? = when {
        grade !in GRADES -> Problem.GRADE_NOT_LISTED
        price !in MIN_PRICE..MAX_PRICE -> Problem.OUT_OF_RANGE
        posted != null && abs(price - tenths(posted)) > MAX_OFF_POSTED -> Problem.FAR_FROM_POSTED
        else -> null
    }

    /** Whether a report is still worth showing at [now]. */
    fun isCurrent(report: Report, now: Long): Boolean =
        report.price in MIN_PRICE..MAX_PRICE && now - report.time <= KEEP_MS && report.time - now <= MAX_AHEAD_MS

    /** The newest current report for a station and grade, if there is one. */
    fun latest(reports: List<Report>, stationId: String, grade: FuelGrade, now: Long): Report? =
        reports.filter { it.stationId == stationId && it.grade == grade && isCurrent(it, now) }.maxByOrNull { it.time }

    fun shouldFetch(lastAttemptAt: Long, now: Long): Boolean = now - lastAttemptAt >= MIN_FETCH_GAP_MS || now < lastAttemptAt

    fun canReport(lastReportAt: Long, now: Long): Boolean = now - lastReportAt >= MIN_REPORT_GAP_MS || now < lastReportAt

    /** "just now", "25 min ago", "3 h ago", "2 days ago". */
    fun age(time: Long, now: Long, french: Boolean): String {
        val minutes = ((now - time) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 2 -> if (french) "à l'instant" else "just now"
            minutes < 60 -> if (french) "il y a $minutes min" else "$minutes min ago"
            minutes < 48 * 60 -> if (french) "il y a ${minutes / 60} h" else "${minutes / 60} h ago"
            else -> if (french) "il y a ${minutes / 1440} jours" else "${minutes / 1440} days ago"
        }
    }

    /** The line beside a station's Régie price. Says whose number it is and how old. */
    fun label(report: Report, now: Long, french: Boolean): String {
        val cents = String.format(java.util.Locale.US, "%.1f¢", report.price / 10.0)
        return if (french) "Signalé par un conducteur ${age(report.time, now, true)} : $cents" else "Reported by a driver ${age(report.time, now, false)}: $cents"
    }

    /** The short terms shown before someone's first report. */
    fun terms(french: Boolean): List<String> = if (french) {
        listOf(
            "Signalez seulement un prix que vous venez de voir à la pompe ou sur l'enseigne de cette station.",
            "Ce qui est partagé : la station, le type de carburant, le prix et l'heure. Rien sur vous : pas de compte, pas d'identifiant d'appareil, pas votre position ni vos trajets.",
            "Les signalements sont visibles par tous les utilisateurs de Driven et supprimés après 7 jours. Ils ne peuvent pas être modifiés ni retirés une fois envoyés.",
            "Pas de faux prix ni d'envois répétés. Les prix signalés sont fournis tels quels, sans garantie.",
        )
    } else {
        listOf(
            "Only report a price you have just seen at this station's pump or sign.",
            "What's shared: the station, the fuel grade, the price and the time. Nothing about you: no account, no device id, not your location or your drives.",
            "Reports are visible to everyone using Driven and are deleted after 7 days. They can't be edited or taken back once sent.",
            "No made-up prices or repeated sending. Reported prices come as they are, with no guarantee.",
        )
    }

    // ------------------------------------------------------------ Firestore's web interface

    fun queryUrl(projectId: String, apiKey: String) =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:runQuery?key=$apiKey"

    fun commitUrl(projectId: String, apiKey: String) =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/(default)/documents:commit?key=$apiKey"

    /** Asks for the newest [READ_LIMIT] reports: the same question from every phone. */
    fun queryBody(): String = JSONObject()
        .put(
            "structuredQuery",
            JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", COLLECTION)))
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", FIELD_TIME)).put("direction", "DESCENDING")))
                .put("limit", READ_LIMIT),
        ).toString()

    /** Reads the answer to [queryBody]. Anything that isn't a well-formed report is skipped; null when it isn't a query answer at all. */
    fun parseQuery(json: String): List<Report>? {
        val rows = try {
            JSONArray(json)
        } catch (e: Exception) {
            return null
        }
        return (0 until rows.length()).mapNotNull { i ->
            runCatching {
                val fields = rows.optJSONObject(i)?.optJSONObject("document")?.optJSONObject("fields") ?: return@mapNotNull null
                val station = fields.optJSONObject("stationId")?.optString("stringValue").orEmpty()
                val grade = FuelGrade.fromName(fields.optJSONObject("grade")?.optString("stringValue"))
                // Whole numbers come back as text: {"integerValue": "1594"}.
                val price = fields.optJSONObject("price")?.optString("integerValue")?.toIntOrNull()
                val time = fields.optJSONObject(FIELD_TIME)?.optString("timestampValue")?.let { Instant.parse(it).toEpochMilli() }
                if (!validStationId(station) || grade == null || grade !in GRADES || price == null || time == null) null else Report(station, grade, price, time)
            }.getOrNull()
        }
    }

    internal fun validStationId(id: String): Boolean = Regex("^q_-?[0-9]{1,8}_-?[0-9]{1,8}$").matches(id)

    /**
     * The request that adds one report: exactly the five fields the server's rules allow.
     * The time is filled in by the server ("REQUEST_TIME"), the expiry is seven days on, and
     * "exists: false" means a report can only ever be created, never overwritten.
     * [documentId] is a random name for the report, see [documentId].
     */
    fun commitBody(projectId: String, documentId: String, stationId: String, grade: FuelGrade, price: Int, now: Long): String {
        val fields = JSONObject()
            .put("stationId", JSONObject().put("stringValue", stationId))
            .put("grade", JSONObject().put("stringValue", grade.name))
            .put("price", JSONObject().put("integerValue", price.toString()))
            .put(FIELD_EXPIRES, JSONObject().put("timestampValue", Instant.ofEpochMilli(now + KEEP_MS).toString()))
        val write = JSONObject()
            .put("update", JSONObject().put("name", "projects/$projectId/databases/(default)/documents/$COLLECTION/$documentId").put("fields", fields))
            .put("currentDocument", JSONObject().put("exists", false))
            .put("updateTransforms", JSONArray().put(JSONObject().put("fieldPath", FIELD_TIME).put("setToServerValue", "REQUEST_TIME")))
        return JSONObject().put("writes", JSONArray().put(write)).toString()
    }

    /** Twenty random letters and digits, made fresh for each report so it says nothing about the phone. */
    fun documentId(random: java.util.Random): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        return (1..20).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
    }

    /** Reports as saved on the phone between fetches. */
    fun encode(reports: List<Report>): String =
        JSONArray(reports.map { JSONObject().put("s", it.stationId).put("g", it.grade.name).put("p", it.price).put("t", it.time) }).toString()

    fun decode(text: String?): List<Report> = runCatching {
        val rows = JSONArray(text ?: return emptyList())
        (0 until rows.length()).mapNotNull { i ->
            val o = rows.optJSONObject(i) ?: return@mapNotNull null
            val grade = FuelGrade.fromName(o.optString("g")) ?: return@mapNotNull null
            Report(o.optString("s"), grade, o.optInt("p"), o.optLong("t"))
        }
    }.getOrDefault(emptyList())
}
