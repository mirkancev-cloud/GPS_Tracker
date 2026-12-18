package com.dannylombardo.gpstracker.garage

import android.content.Context
import android.content.Intent
import com.dannylombardo.gpstracker.ui.MainActivity

/** Extras that open the app straight onto the Garage tab, the live drive screen or the Your data page. */
object GarageIntents {
    const val EXTRA_OPEN = "openGaragePage"
    const val GARAGE = "garage"
    const val LIVE = "live"
    const val DATA = "data"

    fun openLive(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN, LIVE)

    fun openGarage(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN, GARAGE)

    /** The Your data page (export and backup), from the automatic backup's notification. */
    fun openData(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN, DATA)
}
