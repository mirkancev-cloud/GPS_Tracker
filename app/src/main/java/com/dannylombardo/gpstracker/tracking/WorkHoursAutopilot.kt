package com.dannylombardo.gpstracker.tracking

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.TripRepository
import java.time.ZoneId

/**
 * Stores the work hours and applies [WorkHoursRule] to a drive that just ended. Off by default.
 * The mark goes through the same path as choosing Business or Personal on the drive's page,
 * and can be changed there like any other.
 */
object WorkHoursAutopilot {
    private const val TAG = "WorkHoursAutopilot"
    private const val FILE = "work_hours"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_DAYS = "days"
    private const val KEY_START = "start_minute"
    private const val KEY_END = "end_minute"

    fun load(context: Context): WorkHours {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val defaults = WorkHours()
        return WorkHours(
            enabled = p.getBoolean(KEY_ENABLED, false),
            days = WorkHoursRule.decodeDays(p.getString(KEY_DAYS, null)) ?: defaults.days,
            startMinute = p.getInt(KEY_START, defaults.startMinute),
            endMinute = p.getInt(KEY_END, defaults.endMinute),
        )
    }

    fun save(context: Context, hours: WorkHours) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_ENABLED, hours.enabled)
            putString(KEY_DAYS, WorkHoursRule.encodeDays(hours.days))
            putInt(KEY_START, hours.startMinute)
            putInt(KEY_END, hours.endMinute)
        }
    }

    /** Pre-marks a finished drive, unless it already has a purpose or isn't the user's own drive. */
    suspend fun apply(context: Context, tripId: Long) {
        try {
            val hours = load(context)
            if (!hours.enabled) return
            val repository = TripRepository.get(context)
            val trip = repository.trip(tripId) ?: return
            // Only drives you drove can be business, so someone else's are left alone.
            if (!trip.countsAsMine) return
            val purpose = WorkHoursRule.purposeFor(hours, trip.startTime, ZoneId.systemDefault(), trip.tripPurpose) ?: return
            repository.setPurpose(tripId, purpose, null)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't pre-mark the drive", e)
        }
    }
}
