package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/**
 * Battery optimisation is the main reason drives go missing on Samsung, Xiaomi, OnePlus and
 * similar phones: to save power they stop apps they think aren't in use, which takes the
 * motion and Bluetooth triggers down with them, so a drive never starts. Being left out of
 * battery optimisation keeps those triggers alive. GPS still only runs during a drive, so
 * the battery cost is the same.
 */
object BatteryOptimization {
    private const val TAG = "BatteryOptimization"

    /** True when the phone leaves Driven alone in the background. */
    fun isIgnoring(context: Context): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return true
        return power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * Asks Android to stop optimising Driven. The direct "Allow" dialog needs the
     * REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission, which Google allows for apps whose main
     * job is background tracking. Some phones leave that dialog out, so this falls back to the
     * full battery optimisation list, then to the app's own settings page.
     */
    // Asking for the exemption is the point here; see the KDoc for why it's allowed.
    @SuppressLint("BatteryLife")
    fun openExemptionScreen(context: Context) {
        val attempts = buildList {
            if (!isIgnoring(context)) {
                add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null)))
            }
            add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        }
        for (intent in attempts) {
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No screen for ${intent.action}", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Not allowed to open ${intent.action}", e)
            }
        }
    }
}
