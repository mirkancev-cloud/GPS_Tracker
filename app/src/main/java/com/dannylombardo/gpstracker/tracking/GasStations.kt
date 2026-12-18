package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.tracking.TripDistanceTracker.Companion.distanceBetween
import java.util.Locale

data class GasStation(val name: String?, val latitude: Double, val longitude: Double)

/** A stop that happened at a gas station. */
data class StationVisit(val stop: Stop, val station: GasStation)

/**
 * Looks up gas stations in OpenStreetMap through the public Overpass API, which
 * needs no account or key. Only the stop coordinates are sent, once per drive.
 *
 * The main Overpass server is often busy, so a second public server is tried before
 * giving up. If both fail the stops wait in [StationChecks]' queue for a later try.
 */
object GasStations {

    /** The servers tried, in order (see [Overpass]). */
    internal val endpoints get() = Overpass.endpoints

    /** How far from a station's mapped point the car can be parked and still count as being there. */
    const val MATCH_RADIUS_METERS = 80.0

    /**
     * One request covering every stop; returns stations near any of them, or null if
     * every server failed (no network, busy, or down).
     */
    fun fetchNear(stops: List<Stop>): List<GasStation>? {
        if (stops.isEmpty()) return emptyList()
        return Overpass.post(query(stops))?.let(::parseCsv)
    }

    /**
     * Overpass QL for fuel stations around each stop, as tab-separated
     * latitude, longitude, name and brand (the centre point for station outlines).
     */
    internal fun query(stops: List<Stop>): String {
        val radius = MATCH_RADIUS_METERS.toInt()
        val around = stops.joinToString("") { stop ->
            String.format(
                Locale.US,
                "nwr[\"amenity\"=\"fuel\"](around:%d,%.6f,%.6f);",
                radius,
                stop.latitude,
                stop.longitude,
            )
        }
        return "[out:csv(::lat,::lon,name,brand;false)][timeout:15];($around);out center;"
    }

    internal fun parseCsv(text: String): List<GasStation> =
        text.lineSequence().mapNotNull { line ->
            val fields = line.split('\t')
            val latitude = fields.getOrNull(0)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
            val longitude = fields.getOrNull(1)?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
            val name = fields.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
                ?: fields.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() }
            GasStation(name, latitude, longitude)
        }.toList()

    /**
     * The stop that was at a gas station, if any. When several were, the drive's end
     * wins (that's where the fill-up usually ends a drive), then the closest match.
     */
    fun match(stops: List<Stop>, stations: List<GasStation>): StationVisit? =
        stops.flatMap { stop ->
            stations.map { station ->
                Triple(stop, station, distanceBetween(stop.toFix(), Fix(station.latitude, station.longitude, 0)))
            }
        }
            .filter { it.third <= MATCH_RADIUS_METERS }
            .minWithOrNull(compareBy({ !it.first.isDriveEnd }, { it.third }))
            ?.let { StationVisit(it.first, it.second) }

    private fun Stop.toFix() = Fix(latitude, longitude, timeMillis)
}
