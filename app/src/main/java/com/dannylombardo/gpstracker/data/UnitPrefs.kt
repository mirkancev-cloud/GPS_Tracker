package com.dannylombardo.gpstracker.data

import android.content.Context
import androidx.core.content.edit

/** Remembers the units and currency symbol picked in Settings, and hands them to [Units]. */
object UnitPrefs {
    private const val FILE = "units"
    private const val KEY_SYSTEM = "system"
    private const val KEY_CURRENCY = "currency_symbol"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Called once when the app starts. */
    fun load(context: Context) {
        // Also the moment the logic's words are hooked up to the phone's language (see Words).
        WordsAndroid.install(context)
        Units.system = UnitSystem.fromName(prefs(context).getString(KEY_SYSTEM, null))
        Units.currencySymbol = prefs(context).getString(KEY_CURRENCY, null)
    }

    fun setSystem(context: Context, system: UnitSystem) {
        prefs(context).edit { putString(KEY_SYSTEM, system.name) }
        Units.system = system
    }

    /** [symbol] null or blank goes back to the phone's own currency. */
    fun setCurrencySymbol(context: Context, symbol: String?) {
        val clean = symbol?.trim()?.take(4)?.takeIf { it.isNotEmpty() }
        prefs(context).edit { if (clean == null) remove(KEY_CURRENCY) else putString(KEY_CURRENCY, clean) }
        Units.currencySymbol = clean
    }
}
