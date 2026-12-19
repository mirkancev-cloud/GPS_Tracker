package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.DriveFilter.DateRange
import com.dannylombardo.gpstracker.data.DriveFilter.PurposeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DriveFilterTest {

    private val zone = ZoneId.of("America/Toronto")

    private fun trip(
        id: Long,
        start: LocalDateTime = LocalDateTime.of(2026, 12, 10, 8, 0),
        carId: Long? = 1,
        purpose: TripPurpose? = null,
        note: String? = null,
        from: String? = null,
        to: String? = null,
        isMine: Boolean? = true,
    ): Trip {
        val startMillis = start.atZone(zone).toInstant().toEpochMilli()
        return Trip(
            id = id,
            startTime = startMillis,
            endTime = startMillis + 20 * 60_000,
            distanceMeters = 10_000.0,
            carId = carId,
            purpose = purpose?.name,
            purposeNote = note,
            fromPlace = from,
            toPlace = to,
            isManual = from != null,
            isMine = isMine,
        )
    }

    private val labels = mapOf(1L to "Home → Work", 2L to "Work → Costco Laval", 3L to "Home → Montréal-Nord")
    private val carNames = mapOf(1L to "Civic", 2L to "Mustang")

    private fun ids(filter: DriveFilter, trips: List<Trip>) = filter.apply(trips, labels, carNames, zone).map { it.id }

    @Test
    fun emptyFilterKeepsEverythingAndIsNotActive() {
        val trips = listOf(trip(1), trip(2), trip(3))
        assertFalse(DriveFilter.NONE.isActive)
        assertFalse(DriveFilter(query = "   ").isActive)
        assertEquals(listOf(1L, 2L, 3L), ids(DriveFilter.NONE, trips))
    }

    @Test
    fun findsPlaceNamesIgnoringCaseAccentsAndWordOrder() {
        val trips = listOf(trip(1), trip(2), trip(3))
        assertEquals(listOf(1L, 2L), ids(DriveFilter(query = "WORK"), trips))
        assertEquals(listOf(2L), ids(DriveFilter(query = "laval costco"), trips))
        assertEquals(listOf(3L), ids(DriveFilter(query = "montreal nord"), trips))
        // Every word has to match somewhere.
        assertEquals(emptyList<Long>(), ids(DriveFilter(query = "costco montreal"), trips))
    }

    @Test
    fun findsHandTypedPlacesNotesAndCarNames() {
        val trips = listOf(
            trip(10, from = "Home", to = "Dépanneur Chez Paul"),
            trip(11, note = "Client meeting at Acme", purpose = TripPurpose.BUSINESS),
            trip(12, carId = 2),
        )
        assertEquals(listOf(10L), ids(DriveFilter(query = "depanneur"), trips))
        assertEquals(listOf(11L), ids(DriveFilter(query = "acme"), trips))
        assertEquals(listOf(12L), ids(DriveFilter(query = "mustang"), trips))
    }

    @Test
    fun narrowsByCar() {
        val trips = listOf(trip(1, carId = 1), trip(2, carId = 2), trip(3, carId = null))
        assertEquals(listOf(2L), ids(DriveFilter(carId = 2), trips))
    }

    @Test
    fun dateRangeIncludesBothEndDaysInLocalTime() {
        val trips = listOf(
            trip(1, start = LocalDateTime.of(2026, 12, 1, 0, 5)),
            trip(2, start = LocalDateTime.of(2026, 12, 5, 23, 55)),
            trip(3, start = LocalDateTime.of(2026, 12, 6, 0, 1)),
            trip(4, start = LocalDateTime.of(2026, 11, 30, 23, 59)),
        )
        val filter = DriveFilter(from = LocalDate.of(2026, 12, 1), to = LocalDate.of(2026, 12, 5))
        assertEquals(listOf(1L, 2L), ids(filter, trips))
        // Only one end set: open on the other side.
        assertEquals(listOf(2L, 3L), ids(DriveFilter(from = LocalDate.of(2026, 12, 5)), trips))
        assertEquals(listOf(4L), ids(DriveFilter(to = LocalDate.of(2026, 11, 30)), trips))
    }

    @Test
    fun purposeFilterKeepsBusinessPersonalAndUnsortedApart() {
        val trips = listOf(
            trip(1, purpose = TripPurpose.BUSINESS),
            trip(2, purpose = TripPurpose.PERSONAL),
            trip(3, purpose = null),
            // Someone else drove: it can't be sorted, so it isn't waiting to be.
            trip(4, purpose = null, isMine = false),
        )
        assertEquals(listOf(1L), ids(DriveFilter(purpose = PurposeFilter.BUSINESS), trips))
        assertEquals(listOf(2L), ids(DriveFilter(purpose = PurposeFilter.PERSONAL), trips))
        assertEquals(listOf(3L), ids(DriveFilter(purpose = PurposeFilter.UNSORTED), trips))
    }

    @Test
    fun allPartsMustMatchTogether() {
        val trips = listOf(
            trip(1, carId = 1, purpose = TripPurpose.BUSINESS),
            trip(2, carId = 2, purpose = TripPurpose.BUSINESS),
            trip(3, carId = 1, purpose = TripPurpose.PERSONAL),
        )
        val filter = DriveFilter(query = "home", carId = 1, purpose = PurposeFilter.BUSINESS)
        assertTrue(filter.isActive)
        assertEquals(listOf(1L), ids(filter, trips))
    }

    @Test
    fun readyMadeDateRanges() {
        val today = LocalDate.of(2026, 12, 17) // a Thursday
        assertEquals(LocalDate.of(2026, 12, 14) to today, DateRange.THIS_WEEK.days(today))
        assertEquals(LocalDate.of(2026, 12, 1) to today, DateRange.THIS_MONTH.days(today))
        assertEquals(LocalDate.of(2026, 11, 18) to today, DateRange.LAST_30_DAYS.days(today))
        assertEquals(LocalDate.of(2026, 1, 1) to today, DateRange.THIS_YEAR.days(today))
        assertEquals(DateRange.THIS_MONTH, DateRange.of(LocalDate.of(2026, 12, 1), today, today))
        assertNull(DateRange.of(LocalDate.of(2026, 12, 2), today, today))
    }

    @Test
    fun normaliseDropsAccentsAndPunctuation() {
        assertEquals("home montreal nord", DriveFilter.normalise("  Home → Montréal-Nord "))
        assertEquals("st jerome", DriveFilter.normalise("St-Jérôme"))
    }

    @Test
    fun aLabelIsFoundInEitherLanguage() {
        // The label follows the app's language; someone may still type the other one.
        assertEquals(" maison travail vers", DriveFilter.otherLanguage("Home → To Work"))
        assertEquals(" home work to", DriveFilter.otherLanguage("Maison, vers Travail"))
        assertEquals(" spot from around", DriveFilter.otherLanguage("Autour de Lieu 3"))
        assertEquals("", DriveFilter.otherLanguage("Costco Laval"))
        assertEquals("", DriveFilter.otherLanguage(null))
    }

    @Test
    fun theLabelWordsAreTheOnesInTheStringFiles() {
        fun words(folder: String): Map<String, String> {
            val xml = java.io.File("src/main/res/$folder/strings_logic.xml").readText()
            return Regex("<string name=\"(lg_place_\\w+)\">([^<]*)</string>").findAll(xml)
                .associate { it.groupValues[1] to DriveFilter.normalise(it.groupValues[2].replace(Regex("%\\d\\$[sd]"), "")) }
        }
        val english = words("values")
        val french = words("values-fr")
        assertEquals(6, english.size)
        assertEquals(english.keys.map { english.getValue(it) to french.getValue(it) }.toSet(), DriveFilter.LABEL_WORDS.toSet())
    }
}
