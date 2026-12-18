package com.dannylombardo.gpstracker.garage

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.data.AppDatabase
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Asks for a Play Store rating with Google's own in-app card, only right after something
 * good happened (a new personal record, finishing a recap, the first real L/100km) and only
 * when [ReviewRule] says it's fair. Never called from an error or a problem screen.
 *
 * Google decides whether the card really shows, and it only shows on copies installed from
 * the Play Store; on any other copy this quietly does nothing.
 */
object ReviewPrompt {
    private const val TAG = "ReviewPrompt"
    private const val FILE = "review"
    private const val KEY_LAST_ASKED = "last_asked_at"
    private const val KEY_BEST_PREFIX = "best_"
    private const val KEY_ECONOMY_SEEN = "economy_seen"
    private const val KEY_ECONOMY_KNOWN = "economy_known"

    // Lets the happy moment land first (the recap closing, the record showing).
    private const val SETTLE_MS = 1_200L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Call after a happy moment. Checks the rules, then hands over to Google's card. */
    fun ask(context: Context) {
        val activity = context.findActivity() ?: return
        scope.launch {
            try {
                val now = System.currentTimeMillis()
                val installedAt = activity.packageManager.getPackageInfo(activity.packageName, 0).firstInstallTime
                val lastAsked = prefs(activity).getLong(KEY_LAST_ASKED, -1).takeIf { it > 0 }
                val drives = withContext(Dispatchers.IO) {
                    AppDatabase.get(activity).openHelper.readableDatabase
                        .query("SELECT COUNT(*) FROM trips WHERE endTime IS NOT NULL AND deletedAt IS NULL")
                        .use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                }
                if (!ReviewRule.mayAsk(now, installedAt, lastAsked, drives)) return@launch
                delay(SETTLE_MS)
                if (activity.isFinishing || activity.isDestroyed) return@launch
                val manager = ReviewManagerFactory.create(activity)
                val info = manager.requestReviewFlow().await()
                // Counted as asked even if Google chooses not to show it, so we never nag.
                prefs(activity).edit { putLong(KEY_LAST_ASKED, now) }
                manager.launchReviewFlow(activity, info).await()
            } catch (e: Exception) {
                // No Play Store on this phone, or it's a copy from outside the store.
                Log.i(TAG, "Rating card not available: ${e.message}")
            }
        }
    }

    /** Remembers a personal best under [name]; true when it just beat the one remembered before. */
    fun noteBest(context: Context, name: String, best: Double?): Boolean {
        if (best == null) return false
        val key = KEY_BEST_PREFIX + name
        val p = prefs(context)
        val previous = if (p.contains(key)) p.getFloat(key, 0f).toDouble() else null
        // Stored as a float, so compare against what a float can hold.
        val value = best.toFloat().toDouble()
        if (previous == null || value > previous) p.edit { putFloat(key, best.toFloat()) }
        return ReviewRule.isNewRecord(previous, value)
    }

    /**
     * True the first time a real L/100km exists, but only if the app was seen without one
     * before, so restoring a backup full of fill-ups doesn't count as the moment.
     */
    fun noteEconomy(context: Context, hasEconomy: Boolean): Boolean {
        val p = prefs(context)
        if (!hasEconomy) {
            if (!p.getBoolean(KEY_ECONOMY_SEEN, false)) p.edit { putBoolean(KEY_ECONOMY_SEEN, true) }
            return false
        }
        if (p.getBoolean(KEY_ECONOMY_KNOWN, false)) return false
        p.edit { putBoolean(KEY_ECONOMY_KNOWN, true) }
        return p.getBoolean(KEY_ECONOMY_SEEN, false)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
