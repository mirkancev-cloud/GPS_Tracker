package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class OverpassAndTokenTest {

    /** Saved as it came back from overpass.kumi.systems on 2026-12-18, with HTTP status 200. */
    private val mirrorErrorPage = javaClass.classLoader!!.getResource("overpass_mirror_error.html")!!.readText()

    @Test
    fun aRealErrorPageFromTheMirrorIsAFailureNotAnEmptyAnswer() {
        assertTrue(mirrorErrorPage.contains("runtime error"))
        assertTrue(Overpass.isErrorPage(mirrorErrorPage))
        // Read as data it would have meant "no gas stations here" and "no roads here".
        assertTrue(GasStations.parseCsv(mirrorErrorPage).isEmpty())
        assertNull(SpeedLimits.parse(mirrorErrorPage))
    }

    @Test
    fun realAnswersAreNotMistakenForErrorPages() {
        assertFalse(Overpass.isErrorPage("43.6510000\t-79.3800000\tShell Queen St\tShell\n"))
        assertFalse(Overpass.isErrorPage(""))
        assertFalse(Overpass.isErrorPage("{\n  \"version\": 0.6,\n  \"elements\": []\n}"))
        assertTrue(Overpass.isErrorPage("\n <html><body>429 Too Many Requests</body></html>"))
    }

    @Test
    fun tokensAreLongRandomAndEasyToCopy() {
        val token = AutomationToken.generate()
        assertEquals(AutomationToken.LENGTH, token.length)
        assertTrue(token.none { it in "0O1lI" })
        assertNotEquals(token, AutomationToken.generate())
        assertEquals(AutomationToken.generate(Random(7)), AutomationToken.generate(Random(7)))
    }

    @Test
    fun onlyTheExactTokenMatches() {
        val token = AutomationToken.generate(Random(1))
        assertTrue(AutomationToken.matches(token, token))
        assertFalse(AutomationToken.matches(token, token.dropLast(1)))
        assertFalse(AutomationToken.matches(token, token + "x"))
        assertFalse(AutomationToken.matches(token, token.lowercase()))
        assertFalse(AutomationToken.matches(token, null))
        assertFalse(AutomationToken.matches(token, ""))
        // No token set must never mean "anything goes".
        assertFalse(AutomationToken.matches(null, null))
        assertFalse(AutomationToken.matches("", ""))
    }
}
