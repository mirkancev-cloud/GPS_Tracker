package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.TireSet
import com.dannylombardo.gpstracker.data.TireTread
import com.dannylombardo.gpstracker.data.Trip

/**
 * How far each set of tires has gone. A set counts the car's kilometres while it's the one
 * mounted; swapping sets banks the outgoing set's kilometres and starts the incoming one
 * counting. Tread readings show how fast a set wears.
 */
object TireLog {
    /** Under this many millimetres a tire is worn out (the legal minimum in most of Canada). */
    const val MIN_TREAD_MM = 1.6

    /** Winter driving wants more than the legal minimum. */
    const val LOW_TREAD_MM = 4.0

    private fun drivenKm(carId: Long, trips: List<Trip>, from: Long, until: Long): Double =
        trips.filter {
            it.carId == carId && it.countsForCar && it.deletedAt == null && it.endTime != null && it.startTime >= from && it.startTime < until
        }.sumOf { it.distanceMeters } / 1000

    /** The set's kilometres so far: what it had before plus the car's drives since it went on. */
    fun km(set: TireSet, trips: List<Trip>, now: Long): Double =
        set.kmBefore + (set.mountedSince?.let { drivenKm(set.carId, trips, it, now + 1) } ?: 0.0)

    /**
     * [sets] after putting [setId] on its car at [now]: the set that was on has its
     * kilometres banked and comes off, the new one starts counting. Other cars' sets and
     * a set that's already on are left alone.
     */
    fun mount(sets: List<TireSet>, setId: Long, trips: List<Trip>, now: Long): List<TireSet> {
        val target = sets.firstOrNull { it.id == setId } ?: return sets
        if (target.mountedSince != null) return sets
        return sets.map { s ->
            when {
                s.id == setId -> s.copy(mountedSince = now)
                s.carId == target.carId && s.mountedSince != null -> s.copy(kmBefore = km(s, trips, now), mountedSince = null)
                else -> s
            }
        }
    }

    /** The latest tread depth for a set, if any was entered. */
    fun latestTread(setId: Long, treads: List<TireTread>): TireTread? = treads.filter { it.setId == setId }.maxByOrNull { it.time }

    /**
     * Kilometres left before the set reaches [MIN_TREAD_MM], from how fast the tread has
     * gone down between the first and latest readings. Needs two readings some distance
     * apart; [kmAt] gives the set's kilometres at a reading's time.
     */
    fun kmLeft(setId: Long, treads: List<TireTread>, kmAt: (Long) -> Double): Double? {
        val mine = treads.filter { it.setId == setId }.sortedBy { it.time }
        if (mine.size < 2) return null
        val first = mine.first()
        val last = mine.last()
        val worn = first.depthMm - last.depthMm
        val driven = kmAt(last.time) - kmAt(first.time)
        if (worn <= 0 || driven < 500) return null
        return ((last.depthMm - MIN_TREAD_MM) / (worn / driven)).coerceAtLeast(0.0)
    }

    /** The set's kilometres as of [time], for placing tread readings. */
    fun kmAt(set: TireSet, trips: List<Trip>, time: Long): Double {
        val since = set.mountedSince ?: return set.kmBefore
        return set.kmBefore + if (time > since) drivenKm(set.carId, trips, since, time + 1) else 0.0
    }
}
