package com.dannylombardo.gpstracker.garage

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/**
 * Reads calendar events around a drive, on the phone, for [CalendarSuggestions]. Off by
 * default; calendar access is only asked for when the user turns it on. Events are read
 * when a drive's page is opened and never stored or sent anywhere. Saying "No" to a
 * suggestion keeps only that drive's number, so it isn't asked again.
 */
object CalendarReader {
    private const val TAG = "CalendarReader"
    private const val FILE = "calendar_suggestions"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_DECLINED = "declined_trips"
    private const val MAX_DECLINED = 500

    fun isEnabled(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_ENABLED, on) }

    /** Drives where the suggestion was turned down, so it isn't offered again. Only the drive's number is kept. */
    fun isDeclined(context: Context, tripId: Long): Boolean =
        tripId.toString() in declined(context)

    fun decline(context: Context, tripId: Long) {
        // Newest last; the oldest are forgotten beyond a few hundred.
        val kept = (declined(context) - tripId.toString() + tripId.toString()).takeLast(MAX_DECLINED)
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY_DECLINED, kept.joinToString(",")) }
    }

    private fun declined(context: Context): List<String> =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_DECLINED, null).orEmpty().split(',').filter { it.isNotEmpty() }

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Events that touch the time from [fromMillis] to [toMillis]; empty when off, not allowed, or unreadable. */
    fun eventsBetween(context: Context, fromMillis: Long, toMillis: Long): List<CalendarSuggestions.Event> {
        if (!isEnabled(context) || !hasPermission(context)) return emptyList()
        return try {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().let {
                ContentUris.appendId(it, fromMillis)
                ContentUris.appendId(it, toMillis)
                it.build()
            }
            val columns = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
            )
            buildList {
                context.contentResolver.query(uri, columns, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        add(CalendarSuggestions.Event(c.getString(0).orEmpty(), c.getLong(1), c.getLong(2), c.getInt(3) != 0))
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read the calendar", e)
            emptyList()
        }
    }
}
