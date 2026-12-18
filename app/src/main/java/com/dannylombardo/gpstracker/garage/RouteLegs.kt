package com.dannylombardo.gpstracker.garage

import android.content.Context
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripRepository
import kotlinx.coroutines.flow.first

/** Turns stored drives into [RouteRecords.Leg]s: your own recorded drives that have a known start and end. */
object RouteLegs {
    fun from(trips: List<Trip>, insights: Map<Long, DriveInsight>): List<RouteRecords.Leg> =
        trips.filter { it.deletedAt == null && it.endTime != null && it.countsAsMine && !it.isManual }.mapNotNull { t ->
            val i = insights[t.id] ?: return@mapNotNull null
            RouteRecords.Leg(
                tripId = t.id,
                startLat = i.startLat ?: return@mapNotNull null,
                startLon = i.startLon ?: return@mapNotNull null,
                endLat = i.endLat ?: return@mapNotNull null,
                endLon = i.endLon ?: return@mapNotNull null,
                startTime = t.startTime,
                durationMillis = (t.endTime ?: t.startTime) - t.startTime,
                distanceMeters = t.distanceMeters,
            )
        }

    /** Every regular route, read straight from the databases (for places without a view model). */
    suspend fun routes(context: Context): List<RouteRecords.Route> {
        val trips = TripRepository.get(context).observeFinishedTrips().first()
        val insights = GarageRepository.get(context).insights.first().associateBy { it.tripId }
        return RouteRecords.routes(from(trips, insights))
    }
}
