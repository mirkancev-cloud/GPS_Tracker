package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit

/** Keeps the list of road trips (names and date ranges) in the app's settings. */
object RoadTripStore {
    private const val FILE = "road_trips"
    private const val KEY = "trips"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Newest trip first. */
    fun all(context: Context): List<RoadTrip> = RoadTrips.decode(prefs(context).getString(KEY, null)).sortedByDescending { it.startDay }

    fun add(context: Context, roadTrip: RoadTrip) = save(context, all(context) + roadTrip)

    fun delete(context: Context, id: Long) = save(context, all(context).filterNot { it.id == id })

    private fun save(context: Context, list: List<RoadTrip>) = prefs(context).edit { putString(KEY, RoadTrips.encode(list)) }
}
