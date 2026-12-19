package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The recall check end to end with a stand-in for the network, fed the database's real answer shape. */
class RecallCheckTest {
    private val day = Recalls.CHECK_EVERY_MILLIS
    private val now = 100 * day

    /** Shape copied from a live answer of data.tc.gc.ca for Honda Civic 2019. */
    private fun body(vararg numbers: String) = numbers.joinToString(",", prefix = """{"ResultSet":[""", postfix = "]}") { n ->
        """[{"Name":"Recall number","Value":{"Type":"System.String","Literal":"$n"}},{"Name":"Manufacturer Name","Value":{"Type":"System.String","Literal":"HONDA"}},""" +
            """{"Name":"Model name","Value":{"Type":"System.String","Literal":"CIVIC"}},{"Name":"Make name","Value":{"Type":"System.String","Literal":"HONDA"}},""" +
            """{"Name":"Year","Value":{"Type":"System.Decimal","Literal":"2019"}},{"Name":"Recall date","Value":{"Type":"System.DateTime","Literal":"5/28/2020 12:00:00 AM"}}]"""
    }

    private val on = Recalls.State(enabled = true, blocked = false, lastCheck = 0, seen = null, found = emptyList())

    private class Fake(val answer: () -> Recalls.Response) {
        val asked = mutableListOf<String>()
        val fetch: (String) -> Recalls.Response = { asked += it; answer() }
    }

    private fun run(state: Recalls.State, fake: Fake, at: Long = now, force: Boolean = false) =
        Recalls.run(state, "Honda", "Civic", 2019, at, force, fake.fetch)

    @Test
    fun firstCheckListsRecallsWithoutCallingThemNew() {
        val fake = Fake { Recalls.Response(200, body("2020236", "2023679")) }
        val (outcome, state) = run(on, fake)
        assertEquals(
            listOf("https://data.tc.gc.ca/v1.3/api/eng/vehicle-recall-database/recall/make-name/Honda/model-name/Civic/year-range/2019-2019?format=json"),
            fake.asked,
        )
        outcome as Recalls.Outcome.Found
        assertEquals(listOf("2023679", "2020236"), outcome.all.map { it.number })
        assertTrue(outcome.fresh.isEmpty())
        assertEquals(setOf("2020236", "2023679"), state.seen)
        assertEquals(now, state.lastCheck)
        assertEquals("2020-05-28", state.found.first().date)
    }

    @Test
    fun aLaterCheckReportsOnlyTheNewOne() {
        val first = run(on, Fake { Recalls.Response(200, body("2020236")) }).second
        val (outcome, state) = run(first, Fake { Recalls.Response(200, body("2020236", "2026101")) }, at = now + day)
        assertEquals(listOf("2026101"), (outcome as Recalls.Outcome.Found).fresh.map { it.number })
        assertEquals(setOf("2020236", "2026101"), state.seen)
    }

    @Test
    fun askedAtMostOnceADay() {
        val first = run(on, Fake { Recalls.Response(200, body("2020236")) }).second
        val again = Fake { Recalls.Response(200, body("2020236")) }
        assertEquals(Recalls.Outcome.Skipped, run(first, again, at = now + day - 1).first)
        assertTrue(again.asked.isEmpty())
        // A tap may ask sooner, but not within the minute.
        assertEquals(Recalls.Outcome.Skipped, run(first, again, at = now + 30_000, force = true).first)
        assertTrue(run(first, again, at = now + 61_000, force = true).first is Recalls.Outcome.Found)
        assertEquals(1, again.asked.size)
    }

    @Test
    fun neverAsksWhenOff() {
        val fake = Fake { Recalls.Response(200, body("1")) }
        assertEquals(Recalls.Outcome.Skipped, run(on.copy(enabled = false), fake).first)
        assertTrue(fake.asked.isEmpty())
    }

    @Test
    fun aRefusalStopsAllFurtherAsking() {
        for (status in listOf(401, 403, 429)) {
            val (outcome, state) = run(on, Fake { Recalls.Response(status, null) })
            assertEquals(Recalls.Outcome.Blocked, outcome)
            assertTrue(state.blocked)
            val later = Fake { Recalls.Response(200, body("1")) }
            assertEquals(Recalls.Outcome.Skipped, run(state, later, at = now + 30 * day, force = true).first)
            assertTrue(later.asked.isEmpty())
        }
    }

    @Test
    fun aServerErrorOrNoNetworkWaitsUntilTomorrow() {
        val (outcome, state) = run(on, Fake { Recalls.Response(503, null) })
        assertEquals(Recalls.Outcome.Failed, outcome)
        assertFalse(state.blocked)
        assertEquals(now, state.lastCheck)
        val (offline, after) = run(on, Fake { throw java.io.IOException("no network") })
        assertEquals(Recalls.Outcome.Failed, offline)
        assertNull(after.seen)
        // Not hammered: the failed try counts as today's.
        assertEquals(Recalls.Outcome.Skipped, run(after, Fake { Recalls.Response(200, body("1")) }, at = now + 1000).first)
    }

    @Test
    fun aPageThatIsNotTheDatabaseAnswerShowsNothingRatherThanCrashing() {
        val (outcome, _) = run(on, Fake { Recalls.Response(200, "<html>Maintenance</html>") })
        assertTrue((outcome as Recalls.Outcome.Found).all.isEmpty())
    }

    @Test
    fun withoutMakeModelAndYearNothingIsSent() {
        val fake = Fake { Recalls.Response(200, body("1")) }
        val (outcome, state) = Recalls.run(on, "Honda", null, 2019, now, false, fake.fetch)
        assertEquals(Recalls.Outcome.NeedsCarDetails, outcome)
        assertTrue(fake.asked.isEmpty())
        assertEquals(0, state.lastCheck)
    }

    @Test
    fun theRequestSaysWhoIsAsking() {
        val ua = Recalls.userAgent("1.2.3")
        assertTrue(ua.startsWith("Driven/1.2.3 "))
        assertFalse(ua.contains("Mozilla"))
    }
}
