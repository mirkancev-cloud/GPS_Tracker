package com.dannylombardo.gpstracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * English (res/values) and Quebec French (res/values-fr) must say the same things:
 * every key in both, the same placeholders in both, and no French string that is just
 * the English one copied over (unless it is on the short list of words that really are
 * the same in both languages).
 *
 * [everyFileHasItsFrenchTwin] covers every strings*.xml file, so a new file is checked
 * without anyone adding it here.
 */
class StringsParityTest {
    // Unit tests run from the app module's folder.
    private val english = File("src/main/res/values")
    private val french = File("src/main/res/values-fr")

    /** A string, or one quantity of a plural, by "key" or "key#quantity". */
    private fun read(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
        val out = LinkedHashMap<String, String>()
        val strings = root.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val node = strings.item(i)
            out[node.attributes.getNamedItem("name").nodeValue] = node.textContent
        }
        val plurals = root.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val node = plurals.item(i)
            val name = node.attributes.getNamedItem("name").nodeValue
            val items = (node as org.w3c.dom.Element).getElementsByTagName("item")
            for (j in 0 until items.length) {
                val item = items.item(j)
                out["$name#${item.attributes.getNamedItem("quantity").nodeValue}"] = item.textContent
            }
        }
        return out
    }

    /** The placeholders in a string, sorted: "%1$s", "%2$d", "%d"... */
    private fun placeholders(text: String) = Regex("%(\\d+\\$)?[-+,0-9.]*[sdfx]").findAll(text).map { it.value }.sorted().toList()

    private fun problemsIn(name: String): List<String> {
        val en = read(File(english, name))
        val fr = read(File(french, name))
        val problems = ArrayList<String>()
        for ((key, text) in en) {
            val twin = fr[key]
            if (twin == null) {
                problems += "$name: $key has no French"
                continue
            }
            if (placeholders(text) != placeholders(twin)) problems += "$name: $key placeholders differ: ${placeholders(text)} vs ${placeholders(twin)}"
            // The same text in both is fine for numbers, units and symbols; anything with a real word needs a reason.
            val hasWord = Regex("\\p{L}{4,}").containsMatchIn(text)
            if (hasWord && text == twin && key.substringBefore('#') !in SAME_IN_BOTH && !sharedWordsOnly(text)) {
                problems += "$name: $key is the same in French as in English: \"$text\""
            }
        }
        val plurals = en.keys.filter { '#' in it }.map { it.substringBefore('#') }.toSet()
        for (key in fr.keys) {
            // French has a plural form English doesn't ("many", for millions), so that one may be extra.
            val frenchOnlyForm = key.endsWith("#many") && key.substringBefore('#') in plurals
            if (key !in en && !frenchOnlyForm) problems += "$name: $key is in French but not in English"
        }
        return problems
    }

    /** True when every real word in [text] is one that French and English spell the same ("Distance", "Total"). */
    private fun sharedWordsOnly(text: String): Boolean =
        Regex("\\p{L}{4,}").findAll(text).all { it.value.lowercase() in SAME_WORDS }

    private fun check(files: List<String>) {
        val problems = files.flatMap(::problemsIn)
        assertEquals("${problems.size} problems:\n" + problems.joinToString("\n"), 0, problems.size)
    }

    @Test
    fun theAppAndRacingFilesHaveTheirFrenchTwin() {
        val mine = listOf("strings.xml", "strings_app.xml", "strings_racing.xml").filter { File(english, it).exists() }
        assertTrue("strings.xml and strings_app.xml should exist", mine.size >= 2)
        check(mine)
    }

    @Test
    fun everyFileHasItsFrenchTwin() {
        val all = english.listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }.orEmpty().map { it.name }.sorted()
        check(all)
    }

    @Test
    fun theCheckItselfCatchesMistakes() {
        assertEquals(listOf("%1\$s", "%2\$d"), placeholders("%2\$d of %1\$s"))
        assertEquals(listOf("%d"), placeholders("%d jours"))
        assertEquals(emptyList<String>(), placeholders("100% sure"))
        assertTrue(sharedWordsOnly("Distance (%1\$s)"))
        assertFalse(sharedWordsOnly("Distance driven today"))
    }

    private companion object {
        /** Keys whose French really is the same as the English: names, and words both languages share. */
        val SAME_IN_BOTH = setOf(
            "app_name", "app_tab_garage", "app_set_notifications", "app_set_version", "app_set_pro",
            "app_set_language_english", "app_set_language_french",
            // An example car name, and a word both languages spell the same.
            "app_onb_car_example", "app_distance",
            // Look-and-feel names that are the same word in French, or Italian colour names kept as they are.
            "app_th_compact", "app_th_standard", "app_th_cockpit", "app_th_minimal", "app_th_original", "app_th_nature",
            "app_th_rosso", "app_th_verde_mantis", "app_th_giallo", "app_th_rose", "app_th_cobalt", "app_th_violet",
            "app_th_lime", "app_th_graphite", "app_th_espresso",
            "race_rollout_word", "lg_pdf_footer",
        )

        /** Words spelled the same in both languages; a string made only of these may be identical. */
        val SAME_WORDS = setOf(
            "distance", "litres", "gallons", "total", "date", "station", "destination", "badges", "budget",
            "diesel", "garage", "note", "profit", "train", "notifications", "options", "excellent", "satellites",
            "signal", "page",
        )
    }
}
