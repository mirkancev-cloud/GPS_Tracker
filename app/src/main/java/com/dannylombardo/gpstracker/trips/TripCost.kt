package com.dannylombardo.gpstracker.trips

/**
 * What a trip will cost in fuel, before taking it: the road distance, at the car's own
 * measured L/100km and the price last paid per litre. An estimate: a highway run usually
 * comes in under it and a cold city crawl over.
 */
object TripCost {
    data class Estimate(
        val distanceMeters: Double,
        val durationMillis: Long,
        val litres: Double,
        val cost: Double,
    )

    /**
     * [oneWayMeters] and [oneWayMillis] are the route there; [roundTrip] doubles both.
     * Null without a consumption or a price to go on.
     */
    fun estimate(
        oneWayMeters: Double,
        oneWayMillis: Long,
        litresPer100Km: Double?,
        pricePerLitre: Double?,
        roundTrip: Boolean,
    ): Estimate? {
        if (litresPer100Km == null || litresPer100Km <= 0 || pricePerLitre == null || pricePerLitre <= 0 || oneWayMeters < 0) return null
        val legs = if (roundTrip) 2 else 1
        val meters = oneWayMeters * legs
        val litres = meters / 100_000 * litresPer100Km
        return Estimate(meters, oneWayMillis * legs, litres, litres * pricePerLitre)
    }
}
