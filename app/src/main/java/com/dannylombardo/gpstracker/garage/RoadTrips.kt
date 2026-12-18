package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/** A named road trip: every drive from [startDay] to [endDay] inclusive (days since 1970, local). */
data class RoadTrip(val id: Long, val name: String, val startDay: Long, val endDay: Long)

/**
 * Road-trip mode: groups the drives of a run of days into one named trip and adds them up.
 * A road trip is only a name and two dates, kept in the app's settings; the drives themselves
 * aren't changed. Pure Kotlin so it can be tested.
 */
object RoadTrips {

    data class Summary(
        val roadTrip: RoadTrip,
        /** The trip's drives, oldest first. */
        val drives: List<Trip>,
        val distanceMeters: Double,
        val drivingMillis: Long,
        val fuelCost: Double,
        val litres: Double,
        val fillUps: Int,
        /** Places the car was parked along the way: one fewer than the number of drives. */
        val stops: Int,
        val days: Int,
    )

    /** Fixes a range picked backwards and trims the name; null when there's no name. */
    fun create(id: Long, name: String, from: LocalDate, to: LocalDate): RoadTrip? {
        val trimmed = name.trim().takeIf { it.isNotEmpty() } ?: return null
        val first = minOf(from, to)
        val last = maxOf(from, to)
        return RoadTrip(id, trimmed, first.toEpochDay(), last.toEpochDay())
    }

    fun summarise(roadTrip: RoadTrip, trips: List<Trip>, fuelUps: List<FuelUp>, zone: ZoneId): Summary {
        val start = LocalDate.ofEpochDay(roadTrip.startDay).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = LocalDate.ofEpochDay(roadTrip.endDay).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // Drives in someone else's car aren't part of your trip; ones a passenger drove in your car are.
        val drives = trips
            .filter { it.deletedAt == null && it.endTime != null && it.countsForCar && it.startTime in start until end }
            .sortedBy { it.startTime }
        val fills = fuelUps.filter { it.deletedAt == null && it.time in start until end }
        return Summary(
            roadTrip = roadTrip,
            drives = drives,
            distanceMeters = drives.sumOf { it.distanceMeters },
            drivingMillis = drives.sumOf { (it.endTime ?: it.startTime) - it.startTime },
            fuelCost = fills.sumOf { it.totalCost },
            litres = fills.sumOf { it.litres },
            fillUps = fills.size,
            stops = (drives.size - 1).coerceAtLeast(0),
            days = (roadTrip.endDay - roadTrip.startDay + 1).toInt(),
        )
    }

    fun encode(roadTrips: List<RoadTrip>): String {
        val array = JSONArray()
        for (r in roadTrips) array.put(JSONObject().put("id", r.id).put("name", r.name).put("start", r.startDay).put("end", r.endDay))
        return array.toString()
    }

    fun decode(text: String?): List<RoadTrip> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val item = array.getJSONObject(i)
                RoadTrip(item.getLong("id"), item.getString("name"), item.getLong("start"), item.getLong("end"))
            } catch (e: JSONException) {
                null
            }
        }
    }
}
