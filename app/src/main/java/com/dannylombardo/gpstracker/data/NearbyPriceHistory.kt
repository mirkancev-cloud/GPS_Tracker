package com.dannylombardo.gpstracker.data

import android.content.Context
import androidx.core.content.edit

/**
 * One typical nearby price per day and fuel grade, as seen on this phone, kept for a month.
 * It's what lets [FillAdvice] say whether today is low or high for the week. Nothing is
 * downloaded for it: a day is only recorded when the Fuel tab was opened that day.
 */
object NearbyPriceHistory {
    private const val FILE = "nearby_price_history"
    private const val KEEP_DAYS = 30L

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun key(grade: FuelGrade, epochDay: Long) = "${grade.name}_$epochDay"

    /** Saves [price] for today (the latest reading of the day wins) and drops days older than a month. */
    fun record(context: Context, grade: FuelGrade, epochDay: Long, price: Double) {
        val prefs = prefs(context)
        prefs.edit {
            putFloat(key(grade, epochDay), price.toFloat())
            prefs.all.keys.forEach { k ->
                val day = k.substringAfterLast('_').toLongOrNull()
                if (day == null || day < epochDay - KEEP_DAYS) remove(k)
            }
        }
    }

    /** Epoch day to price for [grade]. */
    fun forGrade(context: Context, grade: FuelGrade): Map<Long, Double> =
        prefs(context).all.mapNotNull { (k, v) ->
            val day = k.substringAfterLast('_').toLongOrNull()
            if (day != null && k.startsWith(grade.name + "_") && v is Float) day to v.toDouble() else null
        }.toMap()
}
