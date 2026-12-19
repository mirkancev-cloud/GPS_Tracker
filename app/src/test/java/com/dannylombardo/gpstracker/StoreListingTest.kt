package com.dannylombardo.gpstracker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Play Store listing in store/ stays inside Google Play's limits and its own honesty rules. */
class StoreListingTest {
    // Unit tests run from the app module's folder; the listing sits beside it.
    private val store = File("../store")
    private val languages = listOf("en-CA", "fr-CA")
    private val limits = mapOf("title.txt" to 30, "short-description.txt" to 80, "full-description.txt" to 4_000, "whats-new.txt" to 500)

    private fun text(language: String, file: String) = File(store, "$language/$file").readText().trim()

    @Test
    fun everyFieldIsThereAndFits() {
        for (language in languages) for ((file, limit) in limits) {
            val length = text(language, file).let { it.codePointCount(0, it.length) }
            assertTrue("$language/$file is empty", length > 0)
            assertTrue("$language/$file is $length characters, over Play's $limit", length <= limit)
        }
    }

    @Test
    fun noPromisesTheAppCannotKeep() {
        // Words the listing must never use about prices, safety or itself.
        val banned = listOf(
            "official price", "prix officiel", "live price", "prix en direct", "real-time price", "temps réel",
            "guarantee", "garanti ", "garantit", "avoid tickets", "éviter les contraventions", "lower your insurance", "baisser votre assurance",
            "#1", "best app", "meilleure appli", "most accurate", "la plus précise",
        )
        for (language in languages) for (file in limits.keys) {
            val lower = text(language, file).lowercase()
            for (phrase in banned) assertFalse("$language/$file says \"$phrase\"", phrase in lower)
        }
    }

    @Test
    fun theCarefulWordingStaysIn() {
        val en = text("en-CA", "full-description.txt")
        assertTrue(en.contains("not affiliated with the Government of Quebec"))
        assertTrue(en.contains("must never be relied on"))
        assertTrue(en.contains("not official timeslips"))
        val fr = text("fr-CA", "full-description.txt")
        assertTrue(fr.contains("n'est pas affilié au gouvernement du Québec"))
        assertTrue(fr.contains("ne faut jamais s'y fier"))
        assertTrue(fr.contains("pas des temps officiels"))
    }
}
