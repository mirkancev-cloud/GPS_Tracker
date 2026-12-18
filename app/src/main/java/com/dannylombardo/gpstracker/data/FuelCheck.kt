package com.dannylombardo.gpstracker.data

/**
 * Spots fill-ups whose L/100km can't be right. A stretch far below the car's normal means
 * litres went missing: this fill wasn't really a full tank, or a fill-up before it was never
 * logged. One far above usually means the fill-up before it wasn't full. Either way the
 * fix is one tap: mark this one a part fill, or say a fill-up was missed before it.
 */
object FuelCheck {
    /** How far from the car's usual consumption counts as off: 35% either way. */
    const val OFF_BY = 0.35

    /** Fewer measured tanks than this and there's no "normal" to compare with. */
    const val MIN_TANKS = 3

    enum class Kind { TOO_LOW, TOO_HIGH }

    data class Suspect(val fuelUpId: Long, val kind: Kind, val litresPer100Km: Double, val usual: Double)

    /** Suspect fill-ups by id. Each stretch is compared with the median of the car's others. */
    fun suspects(summary: FuelEconomy.Summary): Map<Long, Suspect> {
        val measured = summary.intervals.mapNotNull { i -> i.litresPer100Km?.let { i.endFuelUpId to it } }
        if (measured.size < MIN_TANKS) return emptyMap()
        return measured.mapNotNull { (id, value) ->
            val usual = median(measured.filter { it.first != id }.map { it.second })
            when {
                value < usual * (1 - OFF_BY) -> Suspect(id, Kind.TOO_LOW, value, usual)
                value > usual * (1 + OFF_BY) -> Suspect(id, Kind.TOO_HIGH, value, usual)
                else -> null
            }
        }.associateBy { it.fuelUpId }
    }

    private fun median(values: List<Double>): Double {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }
}
