package com.dannylombardo.gpstracker.tracking

import android.annotation.SuppressLint
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import java.util.Locale

/**
 * Where the pure Kotlin logic gets its wording from. Logic that builds a sentence (a
 * notification line, a diagnosis) asks a [Words] for each piece of text by its resource id,
 * so it never holds English itself and can still be unit-tested: the app passes
 * [ContextWords], which reads the phone's language from the string resources, and tests pass
 * one that reads the same XML files.
 */
interface Words {
    /** The language being written in, for day names and number formats. */
    val locale: Locale

    fun get(id: Int, vararg args: Any): String

    /** A string that changes with [count] ("1 drive", "3 drives"). */
    fun plural(id: Int, count: Int, vararg args: Any): String

    companion object {
        @Volatile
        private var installed: Words? = null

        /**
         * The app-wide wording, for callers that have no Context to hand (a drawing routine, a
         * screen that hasn't been updated to pass one). Set when the app starts.
         */
        val app: Words
            get() = installed ?: currentApplication()?.let { ContextWords(it).also { words -> installed = words } }
                ?: error("Words.app used before the app started; pass a Words instead")

        internal fun install(words: Words) {
            installed = words
        }

        // A fallback for the rare start-up path where WordsInstaller hasn't run (some test runners).
        @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
        private fun currentApplication(): Application? = try {
            Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Application
        } catch (e: Throwable) {
            null
        }
    }
}

/** [Words] from the app's string resources, in the phone's (or the app's chosen) language. */
class ContextWords(context: Context) : Words {
    // Always the latest resources, so a language change while the app runs is picked up.
    private val app = context.applicationContext ?: context

    override val locale: Locale get() = app.resources.configuration.locales[0]

    override fun get(id: Int, vararg args: Any): String = if (args.isEmpty()) app.getString(id) else app.getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String = app.resources.getQuantityString(id, count, *args)
}

/**
 * Sets [Words.app] as the app starts. A content provider is created before anything else in
 * the app runs, which is all this is used for; it holds no data and answers nothing.
 */
class WordsInstaller : ContentProvider() {
    override fun onCreate(): Boolean {
        context?.let { Words.install(ContextWords(it)) }
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
