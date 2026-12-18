package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit

/** The winter tire card's switch, and which season's card was last dismissed. */
object WinterTirePrefs {
    private const val FILE = "winter_tires"
    private const val KEY_ENABLED = "reminder_enabled"
    private const val KEY_DISMISSED_SEASON = "dismissed_season"

    /** On unless turned off in Garage > Upkeep. */
    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_ENABLED, enabled) }
    }

    /** The [WinterTires.Reminder.seasonKey] whose card was dismissed, or null. Windows never overlap, so one is enough. */
    fun dismissedSeason(context: Context): String? =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_DISMISSED_SEASON, null)

    fun setDismissedSeason(context: Context, seasonKey: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY_DISMISSED_SEASON, seasonKey) }
    }
}
