package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.SharedPrices.Problem
import com.dannylombardo.gpstracker.data.SharedPrices.Report
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SharedPricesTest {

    private val now = Instant.parse("2026-12-18T15:00:00Z").toEpochMilli()
    private val hour = 3_600_000L
    private val station = QuebecGasPrices.Station("Op", "Shell", "1 rue Test, Laval", 45.57, -73.70, 1.594, 1.867, null)

    @Test
    fun stationIdComesFromTheRegiesPointForTheStation() {
        assertEquals("q_4557000_-7370000", SharedPrices.stationId(station))
        assertTrue(SharedPrices.validStationId(SharedPrices.stationId(station)))
        assertFalse(SharedPrices.validStationId("q_45.57_-73.70"))
        assertFalse(SharedPrices.validStationId("anything else"))
    }

    @Test
    fun pricesTravelAsTenthsOfACent() {
        assertEquals(1594, SharedPrices.tenths(1.594))
        assertEquals(1579, SharedPrices.parseCents("157.9"))
        assertEquals(1579, SharedPrices.parseCents(" 157,9¢ "))
        assertEquals(1600, SharedPrices.parseCents("160"))
        assertNull(SharedPrices.parseCents("cheap"))
        assertEquals(1.579, Report("q_1_1", FuelGrade.REGULAR, 1579, now).dollarsPerLitre, 1e-9)
    }

    @Test
    fun sanityLimitsOnThePhone() {
        assertNull(SharedPrices.problem(FuelGrade.REGULAR, 1579, posted = 1.594))
        assertEquals(Problem.OUT_OF_RANGE, SharedPrices.problem(FuelGrade.REGULAR, 499, posted = null))
        assertEquals(Problem.OUT_OF_RANGE, SharedPrices.problem(FuelGrade.REGULAR, 5001, posted = null))
        assertNull(SharedPrices.problem(FuelGrade.REGULAR, 500, posted = null))
        assertNull(SharedPrices.problem(FuelGrade.DIESEL, 5000, posted = null))
        // 15.79 typed instead of 157.9 would be out of range; 197.9 against a posted 159.4 is a typo too.
        assertEquals(Problem.OUT_OF_RANGE, SharedPrices.problem(FuelGrade.REGULAR, SharedPrices.parseCents("15.79")!!, posted = 1.594))
        assertEquals(Problem.FAR_FROM_POSTED, SharedPrices.problem(FuelGrade.REGULAR, 1995, posted = 1.594))
        assertNull(SharedPrices.problem(FuelGrade.REGULAR, 1994, posted = 1.594))
        // The Régie has no mid-grade, so there's nothing to show a mid-grade report beside.
        assertEquals(Problem.GRADE_NOT_LISTED, SharedPrices.problem(FuelGrade.MID_GRADE, 1700, posted = null))
    }

    @Test
    fun reportsExpireAfterSevenDaysAndTheNewestWins() {
        val id = SharedPrices.stationId(station)
        val reports = listOf(
            Report(id, FuelGrade.REGULAR, 1570, now - 30 * hour),
            Report(id, FuelGrade.REGULAR, 1585, now - 2 * hour),
            Report(id, FuelGrade.REGULAR, 1400, now - 8 * 24 * hour),     // too old
            Report(id, FuelGrade.REGULAR, 1300, now + hour),              // a clock an hour ahead
            Report(id, FuelGrade.PREMIUM, 1850, now - hour),              // another grade
            Report("q_1_1", FuelGrade.REGULAR, 1500, now - hour),         // another station
            Report(id, FuelGrade.REGULAR, 99_999, now - 60_000),          // nonsense that slipped in
        )
        assertEquals(1585, SharedPrices.latest(reports, id, FuelGrade.REGULAR, now)!!.price)
        assertEquals(1850, SharedPrices.latest(reports, id, FuelGrade.PREMIUM, now)!!.price)
        assertNull(SharedPrices.latest(reports, id, FuelGrade.DIESEL, now))
        assertTrue(SharedPrices.isCurrent(Report(id, FuelGrade.REGULAR, 1500, now - 7 * 24 * hour), now))
        assertFalse(SharedPrices.isCurrent(Report(id, FuelGrade.REGULAR, 1500, now - 7 * 24 * hour - 1), now))
    }

    @Test
    fun labelSaysADriverReportedItAndHowLongAgo() {
        val report = Report("q_1_1", FuelGrade.REGULAR, 1579, now - 2 * hour)
        assertEquals("Reported by a driver 2 h ago: 157.9¢", SharedPrices.label(report, now, french = false))
        assertEquals("Signalé par un conducteur il y a 2 h : 157.9¢", SharedPrices.label(report, now, french = true))
        assertEquals("just now", SharedPrices.age(now - 30_000, now, false))
        assertEquals("25 min ago", SharedPrices.age(now - 25 * 60_000, now, false))
        assertEquals("3 days ago", SharedPrices.age(now - 3 * 24 * hour, now, false))
        listOf(true, false).forEach { fr ->
            assertFalse("offici" in SharedPrices.label(report, now, fr).lowercase())
            assertFalse(SharedPrices.terms(fr).any { "offici" in it.lowercase() })
            assertEquals(4, SharedPrices.terms(fr).size)
        }
    }

    @Test
    fun throttles() {
        assertFalse(SharedPrices.shouldFetch(now, now + 59 * 60_000))
        assertTrue(SharedPrices.shouldFetch(now, now + hour))
        assertFalse(SharedPrices.canReport(now, now + 60_000))
        assertTrue(SharedPrices.canReport(now, now + 2 * 60_000))
        assertTrue(SharedPrices.canReport(0, now))
    }

    @Test
    fun aReportOnTheWireHasExactlyTheAllowedFields() {
        val body = JSONObject(SharedPrices.commitBody("driven-test", "AbC123", "q_4557000_-7370000", FuelGrade.REGULAR, 1579, now))
        val write = body.getJSONArray("writes").getJSONObject(0)
        val update = write.getJSONObject("update")
        assertEquals("projects/driven-test/databases/(default)/documents/gasReports/AbC123", update.getString("name"))
        val fields = update.getJSONObject("fields")
        // The server adds "ts" itself; nothing else may ride along.
        assertEquals(setOf("stationId", "grade", "price", "expireAt"), fields.keys().asSequence().toSet())
        assertEquals("q_4557000_-7370000", fields.getJSONObject("stationId").getString("stringValue"))
        assertEquals("REGULAR", fields.getJSONObject("grade").getString("stringValue"))
        assertEquals("1579", fields.getJSONObject("price").getString("integerValue"))
        assertEquals("2026-12-25T15:00:00Z", fields.getJSONObject("expireAt").getString("timestampValue"))
        assertTrue(write.getJSONObject("currentDocument").getBoolean("exists").not())
        val transform = write.getJSONArray("updateTransforms").getJSONObject(0)
        assertEquals("ts", transform.getString("fieldPath"))
        assertEquals("REQUEST_TIME", transform.getString("setToServerValue"))
        assertEquals(1, body.getJSONArray("writes").length())
    }

    @Test
    fun documentNamesAreRandomAndTheQuestionIsTheSameForEveryone() {
        val a = SharedPrices.documentId(java.util.Random(1))
        val b = SharedPrices.documentId(java.util.Random(2))
        assertEquals(20, a.length)
        assertTrue(a.all { it.isLetterOrDigit() } && a != b)
        val query = JSONObject(SharedPrices.queryBody()).getJSONObject("structuredQuery")
        assertEquals("gasReports", query.getJSONArray("from").getJSONObject(0).getString("collectionId"))
        assertEquals(300, query.getInt("limit"))
        // No "where": nothing in the request depends on who or where the phone is.
        assertFalse(query.has("where"))
        assertTrue(SharedPrices.queryUrl("p", "k").endsWith("/projects/p/databases/(default)/documents:runQuery?key=k"))
    }

    @Test
    fun readsAQueryAnswerAndSkipsWhatIsNotAReport() {
        val answer = """
            [{"document":{"name":"projects/p/databases/(default)/documents/gasReports/a","fields":{
                "stationId":{"stringValue":"q_4557000_-7370000"},"grade":{"stringValue":"REGULAR"},"price":{"integerValue":"1579"},
                "ts":{"timestampValue":"2026-12-18T13:00:00.123456Z"},"expireAt":{"timestampValue":"2026-12-25T13:00:00Z"}},
              "createTime":"2026-12-18T13:00:00.2Z"},"readTime":"2026-12-18T15:00:00Z"},
             {"document":{"fields":{"stationId":{"stringValue":"not an id"},"grade":{"stringValue":"REGULAR"},"price":{"integerValue":"1500"},"ts":{"timestampValue":"2026-12-18T13:00:00Z"}}}},
             {"document":{"fields":{"stationId":{"stringValue":"q_1_1"},"grade":{"stringValue":"ROCKET"},"price":{"integerValue":"1500"},"ts":{"timestampValue":"2026-12-18T13:00:00Z"}}}},
             {"document":{"fields":{"stationId":{"stringValue":"q_1_1"},"grade":{"stringValue":"DIESEL"},"price":{"doubleValue":15.5},"ts":{"timestampValue":"2026-12-18T13:00:00Z"}}}},
             {"readTime":"2026-12-18T15:00:00Z"}]
        """.trimIndent()
        val reports = SharedPrices.parseQuery(answer)!!
        assertEquals(listOf(Report("q_4557000_-7370000", FuelGrade.REGULAR, 1579, Instant.parse("2026-12-18T13:00:00.123456Z").toEpochMilli())), reports)
        // An empty collection answers with just a read time.
        assertEquals(emptyList<Report>(), SharedPrices.parseQuery("""[{"readTime":"2026-12-18T15:00:00Z"}]"""))
        // A refusal is an object, not a list.
        assertNull(SharedPrices.parseQuery("""{"error":{"code":403,"status":"PERMISSION_DENIED"}}"""))
    }

    @Test
    fun savedReportsReadBack() {
        val reports = listOf(Report("q_1_1", FuelGrade.DIESEL, 2416, now), Report("q_2_2", FuelGrade.REGULAR, 1579, now - hour))
        assertEquals(reports, SharedPrices.decode(SharedPrices.encode(reports)))
        assertEquals(emptyList<Report>(), SharedPrices.decode(null))
        assertEquals(emptyList<Report>(), SharedPrices.decode("garbage"))
    }
}
