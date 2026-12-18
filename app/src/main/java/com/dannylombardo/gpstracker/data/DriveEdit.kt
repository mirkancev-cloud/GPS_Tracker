package com.dannylombardo.gpstracker.data

import android.content.Context
import androidx.room.withTransaction
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Joining two drives that a short stop split apart, and cutting one drive in two at a stop.
 * Nothing is changed in place: the result is saved as new drives and the originals go to
 * Recently deleted, so a mistake is undone by deleting the new drive and restoring the old.
 *
 * The rules are plain functions; [DriveEditor] applies them to the database.
 */
object DriveEdit {
    /** Drives further apart than this weren't one journey with a stop in it. */
    const val MAX_GAP_MILLIS = 45 * 60_000L

    /** Whether [first] and [second] can be joined: recorded, kept, same car, back to back. */
    fun canMerge(first: Trip, second: Trip): Boolean {
        val firstEnd = first.endTime ?: return false
        if (second.endTime == null || first.id == second.id) return false
        if (first.isManual || second.isManual || first.deletedAt != null || second.deletedAt != null) return false
        if (first.carId != second.carId) return false
        return second.startTime >= firstEnd && second.startTime - firstEnd <= MAX_GAP_MILLIS
    }

    /** The drive right after [trip] that it can be joined with, if any. */
    fun nextMergeable(trip: Trip, trips: List<Trip>): Trip? =
        trips.filter { it.startTime > trip.startTime }.minByOrNull { it.startTime }?.takeIf { canMerge(trip, it) }

    /** The drive right before [trip] that it can be joined with, if any. */
    fun previousMergeable(trip: Trip, trips: List<Trip>): Trip? =
        trips.filter { it.startTime < trip.startTime }.maxByOrNull { it.startTime }?.takeIf { canMerge(it, trip) }

    /**
     * [first] and [second] as one drive: start of one to the end of the other, distances
     * added, the higher top speed. Who drove and why come from the first drive when it
     * says, otherwise the second; reasons are joined and tolls and parking added up.
     */
    fun merged(first: Trip, second: Trip): Trip = first.copy(
        id = 0,
        endTime = second.endTime,
        distanceMeters = first.distanceMeters + second.distanceMeters,
        topSpeedMetersPerSecond = listOfNotNull(first.topSpeedMetersPerSecond, second.topSpeedMetersPerSecond).maxOrNull(),
        isMine = first.isMine ?: second.isMine,
        notMyCar = first.notMyCar || second.notMyCar,
        purpose = first.purpose ?: second.purpose,
        purposeNote = listOfNotNull(first.purposeNote, second.purposeNote).map { it.trim() }.filter { it.isNotEmpty() }
            .distinct().joinToString("; ").ifEmpty { null },
        tollCost = sum(first.tollCost, second.tollCost),
        parkingCost = sum(first.parkingCost, second.parkingCost),
        deletedAt = null,
    )

    private fun sum(a: Double?, b: Double?): Double? = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)

    /** The two halves of a cut drive, with the route points each one keeps. */
    data class Halves(val first: Trip, val firstPoints: List<RoutePoint>, val second: Trip, val secondPoints: List<RoutePoint>)

    /**
     * Cuts [trip] at the stop that began at [stopTime]: the first half ends at the last point
     * up to then, the second starts at the next point (after the wait). The drive's distance
     * is shared out by how far each half's points go, so the halves still add up to it.
     * Both keep the driver, car and purpose; tolls and parking stay with the first.
     * Null when the cut would leave a half without a route.
     */
    fun split(trip: Trip, points: List<RoutePoint>, stopTime: Long): Halves? {
        if (trip.isManual || trip.endTime == null) return null
        val sorted = points.sortedBy { it.time }
        val a = sorted.filter { it.time <= stopTime }
        val b = sorted.filter { it.time > stopTime }
        if (a.size < 2 || b.size < 2) return null
        val lenA = pathMeters(a)
        val lenB = pathMeters(b)
        if (lenA <= 0 || lenB <= 0) return null
        val shareA = lenA / (lenA + lenB)
        fun top(list: List<RoutePoint>) = list.mapNotNull { it.speedMetersPerSecond?.toDouble() }.maxOrNull()
        val first = trip.copy(
            id = 0,
            endTime = a.last().time,
            distanceMeters = trip.distanceMeters * shareA,
            topSpeedMetersPerSecond = top(a) ?: trip.topSpeedMetersPerSecond,
            deletedAt = null,
        )
        val second = trip.copy(
            id = 0,
            startTime = b.first().time,
            distanceMeters = trip.distanceMeters * (1 - shareA),
            topSpeedMetersPerSecond = top(b) ?: trip.topSpeedMetersPerSecond,
            tollCost = null,
            parkingCost = null,
            deletedAt = null,
        )
        return Halves(first, a, second, b)
    }

    fun pathMeters(points: List<RoutePoint>): Double =
        points.zipWithNext().sumOf { (p, q) -> meters(p.latitude, p.longitude, q.latitude, q.longitude) }

    private fun meters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(h))
    }
}

/** Saves a merge or a split: the new drives with their routes and fill-ups, the originals to the bin, all or nothing. */
class DriveEditor(private val db: AppDatabase) {
    private val dao = db.tripDao()

    /** Joins the two drives. Returns the new drive's id, or null if they can't be joined. */
    suspend fun merge(firstId: Long, secondId: Long, now: Long): Long? = db.withTransaction {
        val first = dao.trip(firstId) ?: return@withTransaction null
        val second = dao.trip(secondId) ?: return@withTransaction null
        if (!DriveEdit.canMerge(first, second)) return@withTransaction null
        val id = dao.insertTrip(DriveEdit.merged(first, second))
        dao.insertPoints((dao.allRoutePoints(firstId) + dao.allRoutePoints(secondId)).map { it.copy(id = 0, tripId = id) })
        dao.moveFuelUps(firstId, id, Long.MIN_VALUE, Long.MAX_VALUE)
        dao.moveFuelUps(secondId, id, Long.MIN_VALUE, Long.MAX_VALUE)
        dao.setDeletedAt(firstId, now)
        dao.setDeletedAt(secondId, now)
        id
    }

    /** Cuts the drive at [stopTime]. Returns the first half's id, or null if it can't be cut there. */
    suspend fun split(tripId: Long, stopTime: Long, now: Long): Long? = db.withTransaction {
        val trip = dao.trip(tripId) ?: return@withTransaction null
        // Every saved point, including any after the drive's end, so none is lost.
        val halves = DriveEdit.split(trip, dao.allRoutePoints(tripId), stopTime) ?: return@withTransaction null
        val a = dao.insertTrip(halves.first)
        val b = dao.insertTrip(halves.second)
        dao.insertPoints(halves.firstPoints.map { it.copy(id = 0, tripId = a) })
        dao.insertPoints(halves.secondPoints.map { it.copy(id = 0, tripId = b) })
        // A fill-up at the stop itself belongs to the half that drove there.
        dao.moveFuelUps(tripId, a, Long.MIN_VALUE, halves.second.startTime)
        dao.moveFuelUps(tripId, b, halves.second.startTime, Long.MAX_VALUE)
        dao.setDeletedAt(tripId, now)
        a
    }

    companion object {
        fun get(context: Context) = DriveEditor(AppDatabase.get(context))
    }
}
