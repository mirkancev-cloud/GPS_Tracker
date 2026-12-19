package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.R
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * [Words] for unit tests, read straight from the app's own string files, so a test checks the
 * real wording in each language without needing a phone. English is `values`, French `values-fr`.
 */
class TestWords private constructor(override val locale: Locale, folder: String) : Words {
    private val strings = mutableMapOf<String, String>()
    private val plurals = mutableMapOf<String, Map<String, String>>()

    init {
        // Tests run from the app module's folder.
        val file = File("src/main/res/$folder/strings_drives.xml")
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val nodes = root.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
            when (node.nodeName) {
                "string" -> strings[name] = unescape(node.textContent)
                "plurals" -> {
                    val items = mutableMapOf<String, String>()
                    for (j in 0 until node.childNodes.length) {
                        val item = node.childNodes.item(j)
                        val quantity = item.attributes?.getNamedItem("quantity")?.nodeValue ?: continue
                        items[quantity] = unescape(item.textContent)
                    }
                    plurals[name] = items
                }
            }
        }
    }

    /** Every string and plural name in this language's file. */
    val names: Set<String> get() = strings.keys + plurals.keys

    fun raw(name: String): String? = strings[name]

    fun rawPlural(name: String): Map<String, String>? = plurals[name]

    override fun get(id: Int, vararg args: Any): String {
        val text = strings[nameOf(R.string::class.java, id)] ?: error("No string for id $id in $locale")
        return if (args.isEmpty()) text else String.format(locale, text, *args)
    }

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val items = plurals[nameOf(R.plurals::class.java, id)] ?: error("No plural for id $id in $locale")
        // English: one is exactly 1. French: 0 and 1 are both "one".
        val one = if (locale.language == "fr") count == 0 || count == 1 else count == 1
        val text = (if (one) items["one"] else null) ?: items.getValue("other")
        return String.format(locale, text, *args)
    }

    private fun nameOf(type: Class<*>, id: Int): String =
        type.fields.first { it.type == Int::class.javaPrimitiveType && it.getInt(null) == id }.name

    // The way Android reads a string resource: backslash escapes for quotes, apostrophes and new lines.
    private fun unescape(text: String): String =
        text.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@").replace("\\?", "?")

    companion object {
        val english: TestWords by lazy { TestWords(Locale.ENGLISH, "values") }
        val french: TestWords by lazy { TestWords(Locale.CANADA_FRENCH, "values-fr") }
    }
}
