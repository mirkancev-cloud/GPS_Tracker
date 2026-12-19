package com.dannylombardo.gpstracker.data

import android.annotation.SuppressLint
import android.content.Context
import com.dannylombardo.gpstracker.AppLanguage
import com.dannylombardo.gpstracker.AppText
import java.util.concurrent.ConcurrentHashMap

/**
 * Plugs the app's string resources into [Words], so the plain-Kotlin logic speaks the
 * phone's language. Done once when the app starts (from [UnitPrefs.load]).
 *
 * Resources are found by name, because the logic only knows keys. Looking a name up is
 * slow the first time, so the ids are remembered. res/raw/keep.xml tells the release
 * build not to strip these strings as "unused".
 */
object WordsAndroid {
    fun install(context: Context) {
        val app = context.applicationContext
        val strings = ConcurrentHashMap<String, Int>()
        val plurals = ConcurrentHashMap<String, Int>()

        @SuppressLint("DiscouragedApi")
        fun id(key: String, type: String, cache: ConcurrentHashMap<String, Int>): Int =
            cache.getOrPut(key) { app.resources.getIdentifier(key, type, app.packageName) }

        // The language picked inside the app, not only the phone's: on Android 10 to 12 the app's own
        // resources stay in the phone's language, so ask the same place the screens ask (AppText).
        // Looked up on every call, because the pick can change while the app runs.
        fun words() = AppText.resources ?: AppLanguage.localized(app).resources

        Words.install(
            object : Words.Lookup {
                override fun text(key: String, args: Array<out Any?>): String? {
                    val id = id(key, "string", strings)
                    return if (id == 0) null else if (args.isEmpty()) words().getString(id) else words().getString(id, *args)
                }

                override fun quantity(key: String, count: Int, args: Array<out Any?>): String? {
                    val id = id(key, "plurals", plurals)
                    return if (id == 0) null else words().getQuantityString(id, count, *args)
                }
            },
        )
    }
}
