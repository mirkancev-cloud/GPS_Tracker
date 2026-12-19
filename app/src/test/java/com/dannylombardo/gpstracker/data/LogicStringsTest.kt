package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Keeps the three copies of the logic's words in step: the English resources, the French
 * resources, and the English copy the unit tests run on ([LogicStrings]).
 */
class LogicStringsTest {

    // Unit tests run from the app module's folder.
    private fun read(folder: String, file: String): Map<String, String> {
        val xml = File("src/main/res/$folder/$file")
        assertTrue("Missing ${xml.path}", xml.isFile)
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).documentElement
        val out = LinkedHashMap<String, String>()
        val nodes = root.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            when (node.tagName) {
                "string" -> out[node.getAttribute("name")] = unescape(node.textContent)
                "plurals" -> {
                    val items = node.getElementsByTagName("item")
                    for (j in 0 until items.length) {
                        val item = items.item(j) as Element
                        out[node.getAttribute("name") + "#" + item.getAttribute("quantity")] = unescape(item.textContent)
                    }
                }
            }
        }
        return out
    }

    /** Android's escapes (\' \" \n) back to the text the app sees. */
    private fun unescape(text: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '\\' && i + 1 < text.length) {
                out.append(when (val n = text[i + 1]) { 'n' -> '\n'; 't' -> '\t'; else -> n })
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    private fun placeholders(text: String) = Regex("%(\\d+\\$)?[sd]").findAll(text).map { it.value }.toSortedSet()

    @Test
    fun theEnglishCopyMatchesTheResources() {
        // If this fails: python3 tools/strings/gen_logic_strings.py
        assertEquals(read("values", "strings_logic.xml"), LogicStrings.english)
    }

    @Test
    fun frenchHasEveryKeyWithTheSamePlaceholders() {
        for (file in listOf("strings_logic.xml", "strings_fuel.xml")) {
            val english = read("values", file)
            val french = read("values-fr", file)
            // French has one plural form English doesn't: "many" (a million and up), always the same words as "other".
            val many = french.filterKeys { it.endsWith("#many") }
            many.forEach { (key, text) -> assertEquals(key, french.getValue(key.removeSuffix("many") + "other"), text) }
            assertEquals("Keys in $file", english.keys, french.keys - many.keys)
            assertEquals("Every French plural in $file has 'many'", english.keys.count { it.endsWith("#other") }, many.size)
            english.forEach { (key, text) ->
                assertEquals("Placeholders of $key in $file", placeholders(text), placeholders(french.getValue(key)))
            }
        }
    }

    @Test
    fun wordsFallBackToEnglishAndFillPlaceholders() {
        assertEquals("some_unknown_key", Words.get("some_unknown_key"))
        Words.install(
            object : Words.Lookup {
                override fun text(key: String, args: Array<out Any?>) = if (key == "k") "bonjour ${args.firstOrNull()}" else null

                override fun quantity(key: String, count: Int, args: Array<out Any?>): String? = null
            },
        )
        try {
            assertEquals("bonjour Miro", Words.get("k", "Miro"))
            // English on request even when the phone speaks French.
            assertEquals("k", Words.english("k"))
        } finally {
            Words.install(null)
        }
    }
}
