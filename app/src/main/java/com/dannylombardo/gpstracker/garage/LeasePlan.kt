package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.CarLease
import com.dannylombardo.gpstracker.data.Trip

/**
 * Where a leased car stands against its kilometre allowance: how many it should have done
 * by today at an even pace, how many it has, where it's headed by the end of the lease at
 * the pace so far, and what the extra kilometres would cost.
 */
object LeasePlan {
    private const val YEAR_MILLIS = 365.25 * 24 * 60 * 60 * 1000

    data class Status(
        val allowedKm: Double,
        val drivenKm: Double,
        /** What an even pace would have reached by now. */
        val paceKm: Double,
        val projectedKm: Double,
        val daysLeft: Long,
    ) {
        /** Over the even pace by this many km (negative: under it). */
        val aheadKm: Double get() = drivenKm - paceKm
        val projectedOverKm: Double get() = (projectedKm - allowedKm).coerceAtLeast(0.0)
        val progress: Double get() = if (allowedKm > 0) drivenKm / allowedKm else 0.0
    }

    fun overageBill(status: Status, lease: CarLease): Double = status.projectedOverKm * lease.feePerKm

    /** Kilometres a day that would land exactly on the allowance from here, or null once the lease is over. */
    fun kmPerDayLeft(status: Status): Double? =
        if (status.daysLeft > 0) ((status.allowedKm - status.drivenKm) / status.daysLeft).coerceAtLeast(0.0) else null

    /** [trips] are every drive; only this car's own kept drives since the lease began count. */
    fun status(lease: CarLease, trips: List<Trip>, now: Long): Status? {
        val length = lease.endTime - lease.startTime
        if (length <= 0 || lease.yearlyKm <= 0) return null
        val tracked = trips.filter {
            it.carId == lease.carId && it.countsForCar && it.deletedAt == null && it.endTime != null &&
                it.startTime >= lease.startTime && it.startTime < lease.endTime
        }.sumOf { it.distanceMeters } / 1000
        val driven = lease.kmAtStart + tracked
        val allowed = lease.yearlyKm * (length / YEAR_MILLIS)
        val elapsed = (now - lease.startTime).coerceIn(0, length).toDouble() / length
        // Too early to project from a day or two of driving: assume the even pace until then.
        val projected = if (elapsed >= 0.02) driven / elapsed else maxOf(driven, allowed)
        return Status(
            allowedKm = allowed,
            drivenKm = driven,
            paceKm = allowed * elapsed,
            projectedKm = projected,
            daysLeft = ((lease.endTime - now).coerceAtLeast(0) / 86_400_000L),
        )
    }
}
