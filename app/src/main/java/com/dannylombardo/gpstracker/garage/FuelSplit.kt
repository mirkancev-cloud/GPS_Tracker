package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import java.util.Locale
import kotlin.math.ceil

/**
 * Splitting a drive's fuel with the people in the car. The drive's fuel is its distance at
 * the car's real L/100km and the last price paid for that car's fuel; each share is rounded
 * up to the cent so the driver is never the one left short.
 */
object FuelSplit {
    const val MIN_PEOPLE = 2
    const val MAX_PEOPLE = 8

    fun driveCost(distanceMeters: Double, litresPer100Km: Double, pricePerLitre: Double): Double =
        distanceMeters / 100_000.0 * litresPer100Km * pricePerLitre

    /** One person's part of [cost] split [people] ways, rounded up to the cent. */
    fun share(cost: Double, people: Int): Double {
        val n = people.coerceAtLeast(1)
        // The small nudge keeps an exact split like 8.40 / 3 from rounding up to 2.81.
        return ceil(cost * 100 / n - 1e-6) / 100
    }

    /** What goes in the message: "Our 42 km drive used about $8.40 of fuel. Split 3 ways, that's $2.80 each." */
    fun message(distanceMeters: Double, cost: Double, people: Int, money: (Double) -> String): String {
        val km = String.format(Locale.getDefault(), "%.0f", distanceMeters / 1000)
        return Words.get("lg_fuel_split", km, money(cost), people, money(share(cost, people)))
    }
}
