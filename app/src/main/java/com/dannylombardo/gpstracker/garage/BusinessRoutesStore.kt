package com.dannylombardo.gpstracker.garage

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.TripPurpose
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.tracking.Fix

/** Remembers which business routes were learned or turned down, and marks new drives on a learned one. */
object BusinessRoutesStore {
    private const val TAG = "BusinessRoutes"
    private const val FILE = "business_routes"
    private const val KEY_LEARNED = "learned"
    private const val KEY_DECLINED = "declined"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun learned(context: Context): List<BusinessRoutes.Route> = BusinessRoutes.decode(prefs(context).getString(KEY_LEARNED, null))

    fun declined(context: Context): List<BusinessRoutes.Route> = BusinessRoutes.decode(prefs(context).getString(KEY_DECLINED, null))

    fun learn(context: Context, route: BusinessRoutes.Route) =
        prefs(context).edit { putString(KEY_LEARNED, BusinessRoutes.encode(learned(context) + route)) }

    /** "Not now" is final for that route: the offer is only made once. */
    fun decline(context: Context, route: BusinessRoutes.Route) =
        prefs(context).edit { putString(KEY_DECLINED, BusinessRoutes.encode(declined(context) + route)) }

    /**
     * Marks a drive that just ended Business when it followed a learned route and has no
     * purpose yet. Runs before the work-hours autopilot, since a learned route says more
     * about a drive than the time of day does.
     */
    suspend fun applyTo(context: Context, tripId: Long, route: List<Fix>) {
        try {
            val learned = learned(context)
            if (learned.isEmpty() || route.size < 2) return
            val start = route.first()
            val end = route.last()
            val match = BusinessRoutes.learnedFor(learned, start.latitude, start.longitude, end.latitude, end.longitude) ?: return
            val repository = TripRepository.get(context)
            val trip = repository.trip(tripId) ?: return
            if (!trip.countsAsMine || trip.tripPurpose != null) return
            repository.setPurpose(tripId, TripPurpose.BUSINESS, match.note)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't mark the drive", e)
        }
    }
}
