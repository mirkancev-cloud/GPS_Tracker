package com.dannylombardo.gpstracker.data

import java.util.Locale

/**
 * The words used by the app's plain-Kotlin logic (labels on enums, notification lines,
 * tips, report text), in the phone's language.
 *
 * That code has no Android Context, and it has to stay testable on a computer. So it asks
 * here by key. On a phone, [install] has plugged in the app's string resources
 * (res/values/strings_logic.xml, and the French in values-fr), so French comes out on a
 * French phone. In a plain unit test nothing is plugged in and the English from
 * [LogicStrings] comes out, which is a copy of strings_logic.xml checked by a test.
 *
 * Text in files other programs read (CSV exports, bookkeeping layouts) must not change
 * with the language: that code asks for [english] instead.
 */
object Words {
    /** Where the phone's own strings come from. Returns null for a key it doesn't know. */
    interface Lookup {
        fun text(key: String, args: Array<out Any?>): String?

        fun quantity(key: String, count: Int, args: Array<out Any?>): String?
    }

    @Volatile
    private var lookup: Lookup? = null

    fun install(lookup: Lookup?) {
        this.lookup = lookup
    }

    /** The text for [key] in the phone's language, with [args] put into its %1$s places. */
    fun get(key: String, vararg args: Any?): String =
        runCatching { lookup?.text(key, args) }.getOrNull() ?: english(key, *args)

    /**
     * The singular or plural text for [key] ("1 drive", "3 drives"), chosen by [count] the
     * way the language does it. [args] fill the placeholders; pass the count among them
     * where the text shows it.
     */
    fun count(key: String, count: Int, vararg args: Any?): String =
        runCatching { lookup?.quantity(key, count, args) }.getOrNull() ?: englishCount(key, count, *args)

    /** Always the English text, whatever the phone's language: for files other programs read. */
    fun english(key: String, vararg args: Any?): String = format(LogicStrings.english[key] ?: key, args)

    fun englishCount(key: String, count: Int, vararg args: Any?): String =
        format(LogicStrings.english[key + if (count == 1) "#one" else "#other"] ?: key, args)

    private fun format(pattern: String, args: Array<out Any?>): String =
        if (args.isEmpty()) pattern else String.format(Locale.getDefault(), pattern, *args)
}
