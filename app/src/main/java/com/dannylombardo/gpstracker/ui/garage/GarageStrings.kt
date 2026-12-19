package com.dannylombardo.gpstracker.ui.garage

import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes

/**
 * How the Garage's screens read their text (res/values/strings_garage.xml, French in
 * values-fr). Garage text is built in composables, in click handlers and in the view model
 * alike, so instead of threading a Context through every helper, the screens hand their
 * resources here once and [gs] and [gq] read from them. Every way into the Garage calls
 * [attach] (the tab screens, the page overlay, the page scaffold and both view models), and
 * the activity is rebuilt when the phone's language changes, so the text follows it.
 */
internal object GarageText {
    @Volatile
    private var resources: Resources? = null

    fun attach(context: Context) {
        resources = context.resources
    }

    /**
     * The screen's resources once a Garage screen has attached them; before that (a view model
     * or background work that runs ahead of the first screen), the application's, which are
     * in the same language.
     */
    fun get(): Resources = resources
        ?: com.dannylombardo.gpstracker.AppText.resources
        ?: error("Garage text was asked for with no app running")

    /** Only for tests that need to go back to "nothing attached yet". */
    internal fun detach() {
        resources = null
    }
}

/** A Garage string, with its placeholders filled in. */
internal fun gs(@StringRes id: Int, vararg args: Any?): String =
    if (args.isEmpty()) GarageText.get().getString(id) else GarageText.get().getString(id, *args)

/** A Garage string that changes with a count ("1 jour", "3 jours"). */
internal fun gq(@PluralsRes id: Int, count: Number, vararg args: Any?): String =
    GarageText.get().getQuantityString(id, count.toInt(), *args)
