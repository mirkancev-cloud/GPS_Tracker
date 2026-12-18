package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.garage.DriveAnalysis
import org.json.JSONObject

/**
 * Quebec's fixed photo radar and red-light camera sites, from the open list the ministère
 * des Transports et de la Mobilité durable publishes on Données Québec (CC BY 4.0). These
 * are the signposted, permanent sites; the list's mobile radar zones are left out, since a
 * mobile unit may or may not be there.
 *
 * Same rules as the gas prices: the phone fetches the list itself, rarely, says honestly
 * who's asking, and stops if refused (see PhotoRadarStore). Off unless turned on.
 */
object PhotoRadar {
    /** The kill switch: false and the list is never fetched, shown or warned about. */
    const val ENABLED = true

    /** The ministry's public map service, asked for the radar layer as GeoJSON in latitude/longitude. */
    const val URL = "https://ws.mapserver.transports.gouv.qc.ca/swtq?service=wfs&version=2.0.0&request=getfeature" +
        "&typename=ms:radars_photos&srsname=EPSG:4326&outputformat=geojson"

    /** Sites change a few times a year: once a week is plenty. */
    const val MIN_FETCH_GAP_MS = 7 * 24 * 60 * 60_000L

    /** A site this close to the route counts as on it. */
    const val ON_ROUTE_M = 120.0

    /** The heads-up comes this far out. */
    const val WARN_WITHIN_M = 600.0

    /** No second heads-up for the same site within this long (waiting at its light, circling the block). */
    const val WARN_AGAIN_AFTER_MS = 15 * 60_000L

    /** Below this speed (m/s, about 20 km/h) there's nothing to warn about. */
    const val MIN_WARN_SPEED = 5.5

    enum class Kind(val label: String, val labelFr: String) {
        SPEED("Photo radar", "Radar photo"),
        RED_LIGHT("Red-light camera", "Surveillance au feu rouge"),
        BOTH("Photo radar and red-light camera", "Radar photo et feu rouge"),
    }

    data class Site(val latitude: Double, val longitude: Double, val kind: Kind, val description: String?, val municipality: String?)

    fun shouldFetch(lastAttemptAt: Long, now: Long): Boolean = now - lastAttemptAt >= MIN_FETCH_GAP_MS || now < lastAttemptAt

    /**
     * Reads the list. Kept are sites whose type says fixed radar ("fixe") or red light
     * ("feu rouge") and that haven't been taken out of service; mobile zones are dropped.
     * Field names are matched whatever their capitals and a bad entry is skipped. Null
     * when the text isn't a GeoJSON feature list at all.
     */
    fun parse(json: String, todayIso: String): List<Site>? {
        val features = try {
            JSONObject(json).optJSONArray("features")
        } catch (e: Exception) {
            null
        } ?: return null
        return (0 until features.length()).mapNotNull { i ->
            runCatching {
                val feature = features.optJSONObject(i) ?: return@mapNotNull null
                val coordinates = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@mapNotNull null
                val longitude = coordinates.optDouble(0)
                val latitude = coordinates.optDouble(1)
                if (latitude.isNaN() || longitude.isNaN() || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return@mapNotNull null
                val props = feature.optJSONObject("properties") ?: return@mapNotNull null
                fun text(name: String): String? = props.keys().asSequence().firstOrNull { it.equals(name, ignoreCase = true) }
                    ?.let { props.optString(it, "") }?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
                val type = DriveFilter.normalise(text("typeAppareil") ?: text("type") ?: "")
                val fixed = "fixe" in type
                val redLight = "feu rouge" in type
                val kind = when {
                    fixed && redLight -> Kind.BOTH
                    redLight -> Kind.RED_LIGHT
                    fixed -> Kind.SPEED
                    else -> return@mapNotNull null
                }
                // "2019-06-30T00:00:00" compares as text; an end date already past means it's gone.
                val ended = text("dateFinService")?.take(10)
                if (ended != null && ended < todayIso) return@mapNotNull null
                Site(latitude, longitude, kind, text("description"), text("municipalite"))
            }.getOrNull()
        }
    }

    /** The sites a drive went past: within [ON_ROUTE_M] of any point of [route]. */
    fun onRoute(sites: List<Site>, route: List<Pair<Double, Double>>): List<Site> {
        if (route.isEmpty()) return emptyList()
        // A quick box around the route first, so most sites never need the distance maths.
        val margin = 0.01
        val minLat = route.minOf { it.first } - margin
        val maxLat = route.maxOf { it.first } + margin
        val minLon = route.minOf { it.second } - margin
        val maxLon = route.maxOf { it.second } + margin
        return sites.filter { s ->
            s.latitude in minLat..maxLat && s.longitude in minLon..maxLon &&
                route.any { (lat, lon) -> DriveAnalysis.metersBetween(lat, lon, s.latitude, s.longitude) <= ON_ROUTE_M }
        }
    }

    /**
     * The site to give a heads-up about now, if any: the nearest one within
     * [WARN_WITHIN_M] that hasn't been warned about in the last while, when the car is
     * moving. [lastWarned] is site to the time it was last warned about.
     */
    fun toWarn(sites: List<Site>, latitude: Double, longitude: Double, speed: Double?, now: Long, lastWarned: Map<Site, Long>): Pair<Site, Double>? {
        if (speed != null && speed < MIN_WARN_SPEED) return null
        return sites.asSequence()
            .filter { kotlin.math.abs(it.latitude - latitude) < 0.01 && kotlin.math.abs(it.longitude - longitude) < 0.02 }
            .map { it to DriveAnalysis.metersBetween(latitude, longitude, it.latitude, it.longitude) }
            .filter { (site, meters) -> meters <= WARN_WITHIN_M && now - (lastWarned[site] ?: Long.MIN_VALUE / 2) >= WARN_AGAIN_AFTER_MS }
            .minByOrNull { it.second }
    }

    /** The source line shown wherever these sites are. */
    fun attribution(french: Boolean): String =
        if (french) {
            "Emplacements : ministère des Transports et de la Mobilité durable, Données Québec (CC BY 4.0). " +
                "Driven n'est pas affilié au gouvernement du Québec. La liste peut être incomplète ou avoir changé, et ne comprend pas les radars mobiles."
        } else {
            "Sites: ministère des Transports et de la Mobilité durable, Données Québec (CC BY 4.0). " +
                "Driven is not affiliated with the Government of Quebec. The list may be incomplete or out of date, and leaves out mobile radar."
        }
}
