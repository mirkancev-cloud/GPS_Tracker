package com.dannylombardo.gpstracker.obd

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** One reading of a car's codes, kept so you can see what came and went. */
data class ObdReading(
    val carId: Long,
    val timeMillis: Long,
    val milOn: Boolean?,
    val stored: List<String>,
    val pending: List<String>,
)

/**
 * The history of code readings per car. Kept as a small JSON file in the app's own storage
 * (not the database): at most [MAX_PER_CAR] readings a car, newest first. Pure Kotlin so it
 * can be tested; [ObdStore] reads and writes the file.
 */
object ObdHistory {
    const val MAX_PER_CAR = 50

    /** Adds a reading and trims each car's list. */
    fun add(history: List<ObdReading>, reading: ObdReading): List<ObdReading> =
        (history + reading)
            .sortedByDescending { it.timeMillis }
            .groupBy { it.carId }
            .flatMap { it.value.take(MAX_PER_CAR) }
            .sortedByDescending { it.timeMillis }

    fun forCar(history: List<ObdReading>, carId: Long): List<ObdReading> =
        history.filter { it.carId == carId }.sortedByDescending { it.timeMillis }

    /** Codes in [reading] that the reading before it for the same car didn't have. */
    fun newSince(previous: ObdReading?, reading: ObdReading): List<String> {
        val before = previous?.let { it.stored + it.pending }.orEmpty().toSet()
        return (reading.stored + reading.pending).distinct().filter { it !in before }
    }

    fun encode(history: List<ObdReading>): String {
        val array = JSONArray()
        for (r in history) {
            val item = JSONObject().put("car", r.carId).put("time", r.timeMillis)
                .put("stored", JSONArray(r.stored)).put("pending", JSONArray(r.pending))
            r.milOn?.let { item.put("mil", it) }
            array.put(item)
        }
        return array.toString()
    }

    fun decode(text: String?): List<ObdReading> {
        if (text.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(text)
        } catch (e: JSONException) {
            return emptyList()
        }
        fun codes(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getString(it) }.filter(DtcMeanings::isCode)
        return (0 until array.length()).mapNotNull { i ->
            try {
                val item = array.getJSONObject(i)
                ObdReading(
                    carId = item.getLong("car"),
                    timeMillis = item.getLong("time"),
                    milOn = if (item.has("mil")) item.getBoolean("mil") else null,
                    stored = codes(item.optJSONArray("stored")),
                    pending = codes(item.optJSONArray("pending")),
                )
            } catch (e: JSONException) {
                null
            }
        }
    }
}
