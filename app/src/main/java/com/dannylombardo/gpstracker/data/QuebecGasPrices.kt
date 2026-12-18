package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.garage.DriveAnalysis
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Pump prices across Quebec, from the open file the Régie de l'énergie publishes
 * (regieessencequebec.ca). Each phone downloads the file itself, straight from the Régie,
 * and only while a fuel screen is open; nothing goes through a server of ours.
 *
 * This file is the reading and the rules (how old is too old, which stations are near,
 * what a fill-up's station charges); the download is in QuebecGasPriceStore.
 */
object QuebecGasPrices {
    /**
     * The kill switch: set to false and the app never asks for the file or shows a price,
     * whatever the Settings switch says.
     */
    const val ENABLED = true

    const val URL = "https://regieessencequebec.ca/stations.geojson.gz"

    /** Ask for the file at most this often. */
    const val MIN_FETCH_GAP_MS = 60 * 60_000L

    /** Older than this, prices get a grey "may be out of date" note. */
    const val STALE_AFTER_MS = 3 * 60 * 60_000L

    /** Older than this, prices aren't shown at all. */
    const val HIDE_AFTER_MS = 24 * 60 * 60_000L

    /** How far around you stations are listed. */
    const val NEARBY_RADIUS_M = 10_000.0

    /** A fill-up this close to a station's point is taken to be at that station. */
    const val MATCH_RADIUS_M = 150.0

    /** A station and what it charges per litre, in dollars; a null price means that fuel isn't sold or listed. */
    data class Station(
        val name: String?,
        val brand: String?,
        val address: String?,
        val latitude: Double,
        val longitude: Double,
        val regular: Double?,
        val premium: Double?,
        val diesel: Double?,
    ) {
        /** The price for [grade]. The file has no mid-grade, so that has no price. */
        fun price(grade: FuelGrade): Double? = when (grade) {
            FuelGrade.REGULAR -> regular
            FuelGrade.PREMIUM -> premium
            FuelGrade.DIESEL -> diesel
            FuelGrade.MID_GRADE -> null
        }

        /** The brand when there is one ("Shell"), else the operator's name. */
        val title: String get() = brand?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() } ?: "Gas station"
    }

    /** The whole file: when the Régie made it, and every station in it. */
    data class Feed(val generatedAt: Long?, val stations: List<Station>)

    enum class Freshness { FRESH, STALE, HIDDEN }

    /** A nearby station with its price for the grade asked for and how far away it is. */
    data class Nearby(val station: Station, val price: Double, val meters: Double)

    /** Not before an hour has passed since the last try, whether it worked or not. */
    fun shouldFetch(lastAttemptAt: Long, now: Long): Boolean = now - lastAttemptAt >= MIN_FETCH_GAP_MS || now < lastAttemptAt

    /** How far to trust prices made at [generatedAt]. With no time on the file they can't be trusted at all. */
    fun freshness(generatedAt: Long?, now: Long): Freshness = when {
        generatedAt == null -> Freshness.HIDDEN
        now - generatedAt > HIDE_AFTER_MS -> Freshness.HIDDEN
        now - generatedAt > STALE_AFTER_MS -> Freshness.STALE
        else -> Freshness.FRESH
    }

    /** Stations within [radiusMeters] selling [grade], cheapest first (nearer first on a tie). */
    fun nearby(
        stations: List<Station>,
        latitude: Double,
        longitude: Double,
        grade: FuelGrade,
        radiusMeters: Double = NEARBY_RADIUS_M,
        limit: Int = 6,
    ): List<Nearby> = stations.mapNotNull { station ->
        val price = station.price(grade) ?: return@mapNotNull null
        val meters = DriveAnalysis.metersBetween(latitude, longitude, station.latitude, station.longitude)
        if (meters <= radiusMeters) Nearby(station, price, meters) else null
    }.sortedWith(compareBy<Nearby> { it.price }.thenBy { it.meters }).take(limit)

    /** The station a fill-up at this spot was at, if one is close enough: the nearest. */
    fun stationAt(stations: List<Station>, latitude: Double, longitude: Double): Station? =
        stations.map { it to DriveAnalysis.metersBetween(latitude, longitude, it.latitude, it.longitude) }
            .filter { it.second <= MATCH_RADIUS_M }
            .minByOrNull { it.second }?.first

    /**
     * Reads the Régie's GeoJSON. Written to put up with changes: field names are matched
     * whatever their capitals, prices may be "159.4¢" text or plain numbers (cents or
     * dollars), and a station that can't be read is skipped rather than failing the lot.
     * Returns null only when the text isn't the expected kind of file at all.
     */
    fun parse(json: String): Feed? {
        val root = try {
            JSONObject(json)
        } catch (e: Exception) {
            return null
        }
        val features = root.optJSONArray("features") ?: return null
        val generated = (root.optJSONObject("metadata")?.let { field(it, "generated_at") } ?: field(root, "generated_at")) as? String
        val generatedAt = generated?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        val stations = (0 until features.length()).mapNotNull { i ->
            runCatching { station(features.optJSONObject(i) ?: return@mapNotNull null) }.getOrNull()
        }
        return Feed(generatedAt, stations)
    }

    private fun station(feature: JSONObject): Station? {
        val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
        val longitude = coordinates.optDouble(0)
        val latitude = coordinates.optDouble(1)
        if (latitude.isNaN() || longitude.isNaN() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        val props = feature.optJSONObject("properties") ?: JSONObject()
        // A station marked closed has no prices worth showing.
        val status = (field(props, "status") as? String).orEmpty().lowercase()
        if ("ferm" in status || "closed" in status) return null
        var regular = price(field(props, "regular") ?: field(props, "regulier"))
        var premium = price(field(props, "super") ?: field(props, "premium"))
        var diesel = price(field(props, "diesel"))
        (field(props, "prices") as? JSONArray)?.let { list ->
            for (i in 0 until list.length()) {
                val entry = list.optJSONObject(i) ?: continue
                if (field(entry, "isavailable") == false) continue
                val type = DriveFilter.normalise((field(entry, "gastype") as? String).orEmpty())
                val value = price(field(entry, "price")) ?: continue
                when {
                    type.startsWith("reg") || type == "ordinaire" -> regular = value
                    type.startsWith("super") || type.startsWith("prem") -> premium = value
                    type.startsWith("diesel") -> diesel = value
                }
            }
        }
        fun text(key: String) = (field(props, key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return Station(text("name"), text("brand"), text("address"), latitude, longitude, regular, premium, diesel)
    }

    /** The value under [name], whatever capitals the file uses for it. */
    private fun field(obj: JSONObject, name: String): Any? {
        val key = obj.keys().asSequence().firstOrNull { it.equals(name, ignoreCase = true) } ?: return null
        return obj.opt(key).takeUnless { it == JSONObject.NULL }
    }

    /**
     * Dollars per litre from "159.4¢", "1.594 $", 159.4 or 1.594. Anything over 20 is taken
     * as cents. Prices outside 50¢ to $5 a litre are treated as mistakes and dropped.
     */
    internal fun price(raw: Any?): Double? {
        val number = when (raw) {
            is Number -> raw.toDouble()
            is String -> Regex("\\d+(?:[.,]\\d+)?").find(raw)?.value?.replace(',', '.')?.toDoubleOrNull()
            else -> null
        } ?: return null
        val cents = raw is String && ('¢' in raw || "cent" in raw.lowercase())
        val dollars = if (cents || number > 20) number / 100 else number
        return dollars.takeIf { it in 0.5..5.0 }?.let { Math.round(it * 1000) / 1000.0 }
    }

    /** The line that must sit under any list of these prices, in French or English. */
    fun attribution(french: Boolean): String =
        if (french) {
            "Prix : Régie de l'énergie (regieessencequebec.ca). Driven n'est pas affilié au gouvernement du Québec. Les prix peuvent avoir changé."
        } else {
            "Prices: Régie de l'énergie (regieessencequebec.ca). Driven is not affiliated with the Government of Quebec. Prices may have changed."
        }
}
