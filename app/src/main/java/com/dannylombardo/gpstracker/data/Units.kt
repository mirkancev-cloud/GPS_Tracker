package com.dannylombardo.gpstracker.data

import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale

/** How distances and fuel economy are shown. Everything is stored in metric whatever is picked. */
enum class UnitSystem(val label: String, val detail: String) {
    METRIC("Kilometres", "km, km/h, litres, L/100km"),
    US("Miles (US)", "mi, mph, US gallons, mpg"),
    UK("Miles (UK)", "mi, mph, litres, mpg (imperial gallon)"),
    ;

    val usesMiles: Boolean get() = this != METRIC

    companion object {
        fun fromName(name: String?): UnitSystem = entries.firstOrNull { it.name == name } ?: METRIC
    }
}

/**
 * Turns the metric numbers the app stores into the units picked in Settings, and names
 * those units. The screens' formatters (ui/Format.kt) all go through here, so one setting
 * changes every screen. [system] and [currencySymbol] are loaded when the app starts
 * (UnitPrefs) and changed from Settings.
 *
 * mpg is the other way up from L/100km (bigger is better), and a UK gallon is a fifth
 * bigger than a US one, which is why the two mile settings differ. In the UK fuel is sold
 * by the litre, so UK keeps litres for volumes and prices.
 */
object Units {
    const val KM_PER_MILE = 1.609344
    const val LITRES_PER_US_GALLON = 3.785411784
    const val LITRES_PER_UK_GALLON = 4.54609

    @Volatile
    var system: UnitSystem = UnitSystem.METRIC

    /** The symbol money is shown with, or null for the phone's own currency. */
    @Volatile
    var currencySymbol: String? = null

    /** Kilometres or miles. */
    fun distance(meters: Double, system: UnitSystem = this.system): Double =
        if (system.usesMiles) meters / 1000 / KM_PER_MILE else meters / 1000

    /** The other way, for a distance someone typed in their own units. */
    fun metersFrom(distance: Double, system: UnitSystem = this.system): Double =
        if (system.usesMiles) distance * KM_PER_MILE * 1000 else distance * 1000

    /** km/h or mph. */
    fun speed(metersPerSecond: Double, system: UnitSystem = this.system): Double =
        distance(metersPerSecond * 3600, system)

    /** L/100km as it is, or miles per (US or UK) gallon. */
    fun consumption(litresPer100Km: Double, system: UnitSystem = this.system): Double = when (system) {
        UnitSystem.METRIC -> litresPer100Km
        UnitSystem.US -> if (litresPer100Km > 0) 100 / KM_PER_MILE * LITRES_PER_US_GALLON / litresPer100Km else 0.0
        UnitSystem.UK -> if (litresPer100Km > 0) 100 / KM_PER_MILE * LITRES_PER_UK_GALLON / litresPer100Km else 0.0
    }

    /** Litres, or US gallons. (The UK buys fuel in litres.) */
    fun volume(litres: Double, system: UnitSystem = this.system): Double =
        if (system == UnitSystem.US) litres / LITRES_PER_US_GALLON else litres

    /** Price per litre, or per US gallon. */
    fun pricePerVolume(pricePerLitre: Double, system: UnitSystem = this.system): Double =
        if (system == UnitSystem.US) pricePerLitre * LITRES_PER_US_GALLON else pricePerLitre

    /** Cost per km, or per mile. */
    fun costPerDistance(costPerKm: Double, system: UnitSystem = this.system): Double =
        if (system.usesMiles) costPerKm * KM_PER_MILE else costPerKm

    fun distanceUnit(system: UnitSystem = this.system) = if (system.usesMiles) "mi" else "km"

    fun speedUnit(system: UnitSystem = this.system) = if (system.usesMiles) "mph" else "km/h"

    fun consumptionUnit(system: UnitSystem = this.system) = if (system == UnitSystem.METRIC) "L/100km" else "mpg"

    fun volumeUnit(system: UnitSystem = this.system) = if (system == UnitSystem.US) "gal" else "L"

    /**
     * Money in [locale]'s usual layout, with [symbol] in place of its currency sign when one
     * is given ("€", "£", "CHF"). Only the sign changes: amounts are never converted.
     */
    fun money(amount: Double, locale: Locale, symbol: String? = currencySymbol, maxDecimals: Int? = null): String {
        val format = NumberFormat.getCurrencyInstance(locale)
        if (maxDecimals != null) format.maximumFractionDigits = maxDecimals
        if (!symbol.isNullOrBlank() && format is DecimalFormat) {
            format.decimalFormatSymbols = format.decimalFormatSymbols.apply { currencySymbol = symbol.trim() }
        }
        return format.format(amount)
    }
}
