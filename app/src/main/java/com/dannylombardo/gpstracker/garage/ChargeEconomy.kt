package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.Trip
import java.time.Instant
import java.time.ZoneId

/**
 * Real electricity use, measured the way fuel is: charge to full, drive, charge to full
 * again, and the kWh put in since (part charges included) are what the driving in between
 * used. For a plug-in hybrid the distance includes the kilometres driven on gas, so its
 * figure is electricity per 100 km of all driving, not of electric driving alone.
 *
 * Winter and summer are compared once there's a measured stretch in each, because cold
 * weather is the biggest swing in an electric car's range.
 */
object ChargeEconomy {

    data class Stretch(val endChargeId: Long, val endTime: Long, val kwh: Double, val cost: Double, val distanceMeters: Double) {
        val kwhPer100Km: Double? get() = if (distanceMeters > 0) kwh / (distanceMeters / 100_000) else null
    }

    data class Summary(val stretches: List<Stretch>, val charges: List<Charge>) {
        private val counted get() = stretches.filter { it.distanceMeters > 0 }

        val kwhPer100Km: Double?
            get() = counted.sumOf { it.distanceMeters }.takeIf { it > 0 }?.let { m -> counted.sumOf { it.kwh } / (m / 100_000) }

        val costPerKm: Double?
            get() = counted.sumOf { it.distanceMeters }.takeIf { it > 0 }?.let { m -> counted.sumOf { it.cost } / (m / 1000) }

        /** What a kWh has cost on average, home and public together. */
        val averagePricePerKwh: Double?
            get() = charges.sumOf { it.kwh }.takeIf { it > 0 }?.let { charges.sumOf { c -> c.cost } / it }

        val homeShare: Double?
            get() = charges.sumOf { it.kwh }.takeIf { it > 0 }?.let { charges.filter { c -> c.atHome }.sumOf { c -> c.kwh } / it }
    }

    /** A home charge's cost at the car's home rate; null when no rate is set. */
    fun homeCost(kwh: Double, homeRate: Double?): Double? = homeRate?.let { kwh * it }

    fun summarise(charges: List<Charge>, trips: List<Trip>): Summary {
        val sorted = charges.sortedWith(compareBy({ it.time }, { it.id }))
        val driven = trips.filter { it.endTime != null && it.deletedAt == null && it.countsForCar }
        val stretches = mutableListOf<Stretch>()
        var lastFull: Charge? = null
        var kwh = 0.0
        var cost = 0.0
        for (c in sorted) {
            val from = lastFull
            if (from == null) {
                if (c.isFull) lastFull = c
                continue
            }
            kwh += c.kwh
            cost += c.cost
            if (c.isFull) {
                val meters = driven.filter { it.startTime >= from.time && it.startTime < c.time }.sumOf { it.distanceMeters }
                stretches += Stretch(c.id, c.time, kwh, cost, meters)
                lastFull = c
                kwh = 0.0
                cost = 0.0
            }
        }
        return Summary(stretches, sorted)
    }

    enum class Season { WINTER, SUMMER }

    /** December to March is winter, June to September summer; the months between count for neither. */
    fun seasonOf(time: Long, zone: ZoneId): Season? = when (Instant.ofEpochMilli(time).atZone(zone).monthValue) {
        12, 1, 2, 3 -> Season.WINTER
        6, 7, 8, 9 -> Season.SUMMER
        else -> null
    }

    /** kWh/100km in winter and in summer, or null until both have a measured stretch. */
    fun seasonal(summary: Summary, zone: ZoneId): Pair<Double, Double>? {
        fun average(season: Season): Double? {
            val list = summary.stretches.filter { it.distanceMeters > 0 && seasonOf(it.endTime, zone) == season }
            val meters = list.sumOf { it.distanceMeters }
            return if (meters > 0) list.sumOf { it.kwh } / (meters / 100_000) else null
        }
        val winter = average(Season.WINTER) ?: return null
        val summer = average(Season.SUMMER) ?: return null
        return winter to summer
    }
}
