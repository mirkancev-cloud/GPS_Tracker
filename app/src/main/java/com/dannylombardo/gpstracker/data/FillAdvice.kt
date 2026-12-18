package com.dannylombardo.gpstracker.data

import kotlin.math.roundToInt

/**
 * "Fill now or wait?" for the nearby gas prices: is today's price low or high for the
 * week, and is a cheaper station worth the extra driving?
 *
 * The week's prices are the ones this phone has seen (one typical nearby price kept per
 * day when the Fuel tab is opened); before there are enough of those, your own recent
 * fill-ups stand in. Nobody can know tomorrow's price, so everything here is a hint from
 * what's already happened, and is worded that way.
 */
object FillAdvice {
    /** A day's typical nearby price needs at least this many other days to compare with. */
    const val MIN_DAYS = 3

    /** How many days back "the week" looks. */
    const val WEEK_DAYS = 7L

    /** Prices within this much of the week's middle (dollars a litre) are just "typical". */
    const val TYPICAL_BAND = 0.015

    /** A cheaper station has to save at least this much on a fill, after the detour, to be worth a mention. */
    const val MIN_SAVING = 0.75

    /** The fill assumed when you have no fill-ups to go by. */
    const val DEFAULT_FILL_LITRES = 40.0

    /** Roads aren't straight: the drive to a station is taken as this much longer than the straight line. */
    const val ROAD_FACTOR = 1.3

    enum class Level { LOW, TYPICAL, HIGH }

    /** Where today's price sits in the week. [basedOnDays] is how many earlier days it was compared with. */
    data class Standing(val level: Level, val today: Double, val weekLow: Double, val weekHigh: Double, val basedOnDays: Int, val fromOwnFillUps: Boolean)

    /** A cheaper station and what going there is probably worth on one fill, detour paid for. */
    data class Detour(val station: QuebecGasPrices.Nearby, val centsCheaper: Double, val extraKm: Double, val netSaving: Double)

    /** The middle price of a list of nearby stations: steadier than the cheapest, which one station can skew. */
    fun typicalPrice(nearby: List<QuebecGasPrices.Nearby>): Double? {
        val prices = nearby.map { it.price }.sorted()
        if (prices.isEmpty()) return null
        return if (prices.size % 2 == 1) prices[prices.size / 2] else (prices[prices.size / 2 - 1] + prices[prices.size / 2]) / 2
    }

    /**
     * Today's typical nearby price against the earlier days in [history] (epoch day to
     * price) from the last week. With fewer than [MIN_DAYS] of those, [ownPrices] (what
     * you paid per litre lately) are used instead; with neither, null: nothing to say yet.
     */
    fun standing(today: Double, todayEpochDay: Long, history: Map<Long, Double>, ownPrices: List<Double> = emptyList()): Standing? {
        val week = history.filterKeys { it < todayEpochDay && it >= todayEpochDay - WEEK_DAYS }.values.toList()
        val fromOwn = week.size < MIN_DAYS
        val past = if (fromOwn) ownPrices.filter { it > 0 } else week
        if (past.size < MIN_DAYS) return null
        val low = past.min()
        val high = past.max()
        val middle = past.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
        val level = when {
            today <= middle - TYPICAL_BAND -> Level.LOW
            today >= middle + TYPICAL_BAND -> Level.HIGH
            else -> Level.TYPICAL
        }
        return Standing(level, today, low, high, past.size, fromOwn)
    }

    /**
     * The station most worth driving to instead of the nearest one, if any is. The saving
     * on [fillLitres] is weighed against the fuel burned on the extra distance there and
     * back (at [litresPer100Km], or 9 if the car's isn't known yet).
     */
    fun bestDetour(nearby: List<QuebecGasPrices.Nearby>, fillLitres: Double = DEFAULT_FILL_LITRES, litresPer100Km: Double? = null): Detour? {
        val nearest = nearby.minByOrNull { it.meters } ?: return null
        val per100 = litresPer100Km?.takeIf { it > 0 } ?: 9.0
        return nearby.filter { it !== nearest && it.price < nearest.price }.map { other ->
            val extraKm = (other.meters - nearest.meters).coerceAtLeast(0.0) * 2 * ROAD_FACTOR / 1000
            val detourCost = extraKm / 100 * per100 * other.price
            Detour(other, (nearest.price - other.price) * 100, extraKm, (nearest.price - other.price) * fillLitres - detourCost)
        }.filter { it.netSaving >= MIN_SAVING }.maxByOrNull { it.netSaving }
    }

    /** The size of a usual fill: the middle of your recent fill-ups, or [DEFAULT_FILL_LITRES]. */
    fun usualFill(recentLitres: List<Double>): Double {
        val sorted = recentLitres.filter { it > 5 }.sorted()
        return if (sorted.isEmpty()) DEFAULT_FILL_LITRES else sorted[sorted.size / 2]
    }

    /** The hint about today's price. Hedged on purpose: it describes the past week, it doesn't predict. */
    fun standingText(standing: Standing, french: Boolean): String {
        val cents = { price: Double -> String.format(java.util.Locale.US, "%.1f", price * 100) }
        val range = "${cents(standing.weekLow)}–${cents(standing.weekHigh)}¢"
        val basis = when {
            standing.fromOwnFillUps && french -> "vos derniers pleins ($range)"
            standing.fromOwnFillUps -> "what you paid on recent fill-ups ($range)"
            french -> "les prix vus ici ces derniers jours ($range)"
            else -> "prices seen here over the last few days ($range)"
        }
        return when (standing.level) {
            Level.LOW -> if (french) "Le prix d'aujourd'hui semble bas par rapport à $basis. Un bon moment pour faire le plein, sans garantie pour demain."
            else "Today's price looks low next to $basis. A fair time to fill up, though nobody knows tomorrow's price."
            Level.HIGH -> if (french) "Le prix d'aujourd'hui semble élevé par rapport à $basis. Si le réservoir le permet, attendre pourrait valoir la peine, sans garantie."
            else "Today's price looks high next to $basis. If the tank allows, waiting may pay off, but there's no guarantee."
            Level.TYPICAL -> if (french) "Le prix d'aujourd'hui est dans la moyenne par rapport à $basis."
            else "Today's price is about usual next to $basis."
        }
    }

    /** The hint about a cheaper station. */
    fun detourText(detour: Detour, fillLitres: Double, french: Boolean): String {
        val cents = String.format(java.util.Locale.US, "%.1f", detour.centsCheaper)
        val saving = String.format(java.util.Locale.US, "%.2f", detour.netSaving)
        val km = String.format(java.util.Locale.US, "%.0f", detour.extraKm.coerceAtLeast(1.0))
        val litres = fillLitres.roundToInt()
        return if (french) {
            "${detour.station.station.title} affiche $cents¢ de moins que la station la plus proche : environ $saving $ d'économie sur $litres L, même en comptant le détour d'environ $km km."
        } else {
            "${detour.station.station.title} is posting $cents¢ less than the nearest station: about $$saving saved on $litres L, even counting roughly $km km of extra driving."
        }
    }
}
