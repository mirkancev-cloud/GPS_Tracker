package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyFactsTest {

    @Test
    fun confirmationNeedsTheExactWord() {
        assertTrue(PrivacyFacts.confirmMatches("DELETE"))
        assertTrue(PrivacyFacts.confirmMatches("  delete "))
        assertFalse(PrivacyFacts.confirmMatches(""))
        assertFalse(PrivacyFacts.confirmMatches("DELET"))
        assertFalse(PrivacyFacts.confirmMatches("delete everything"))
    }

    @Test
    fun countsReadNaturally() {
        assertEquals("1 drive", PrivacyFacts.plural(1, "drive"))
        assertEquals("0 drives", PrivacyFacts.plural(0, "drive"))
        assertEquals("12 fill-ups", PrivacyFacts.plural(12, "fill-up"))
    }

    @Test
    fun listsEveryKindOfStoredDataWithItsCount() {
        val stored = PrivacyFacts.stored(PrivacyFacts.Counts(drives = 3, routePoints = 900, fillUps = 1, cars = 2, places = 4))
        assertEquals(listOf("Drives and routes", "Fill-ups", "Cars", "Places", "Maintenance", "Racing"), stored.map { it.title })
        assertEquals("3 drives, 900 GPS points", stored[0].amount)
        assertEquals("1 fill-up", stored[1].amount)
        assertEquals("4 saved places", stored[3].amount)
    }

    @Test
    fun permissionsShowWhatIsAllowedAndWhy() {
        val uses = PrivacyFacts.permissions(
            PrivacyFacts.Granted(
                location = true,
                backgroundLocation = false,
                activityRecognition = true,
                notifications = true,
                bluetooth = false,
                batteryUnrestricted = false,
            ),
        )
        assertEquals(6, uses.size)
        assertTrue(uses.first { it.name == "Location" }.allowed)
        assertFalse(uses.first { it.name == "Location all the time" }.allowed)
        assertTrue(uses.all { it.why.isNotBlank() })
    }
}
