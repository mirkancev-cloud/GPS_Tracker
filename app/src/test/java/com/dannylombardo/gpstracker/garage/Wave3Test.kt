package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class Wave3Test {
    private val zone = ZoneId.of("America/Toronto")
    private val today = LocalDate.of(2026, 12, 17)

    private fun at(date: LocalDate, hour: Int = 9, minute: Int = 0) =
        LocalDateTime.of(date.year, date.month, date.dayOfMonth, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun trip(id: Long, date: LocalDate, km: Double, hour: Int = 9, isMine: Boolean? = true, deletedAt: Long? = null, toPlace: String? = null, minutes: Long = 30) =
        Trip(id = id, startTime = at(date, hour), endTime = at(date, hour) + minutes * 60_000, distanceMeters = km * 1000, isMine = isMine, deletedAt = deletedAt, toPlace = toPlace)

    // ---------- On this day ----------

    @Test
    fun oneYearAgoPicksThatDaysLongestDrive() {
        val trips = listOf(trip(1, today.minusYears(1), 12.0), trip(2, today.minusYears(1), 48.4, hour = 15), trip(3, today.minusYears(1).plusDays(1), 300.0))
        val m = OnThisDay.pick(trips, today, zone) { if (it.id == 2L) "Cottage" else null }!!
        assertEquals(2L, m.tripId)
        assertEquals("One year ago today", m.headline)
        assertEquals("48 km to Cottage", m.detail)
    }

    @Test
    fun theMostRecentAnniversaryWins() {
        val trips = listOf(trip(1, today.minusYears(3), 80.0), trip(2, today.minusYears(2), 20.0))
        val m = OnThisDay.pick(trips, today, zone)!!
        assertEquals(2L, m.tripId)
        assertEquals("2 years ago today", m.headline)
        assertEquals("20 km", m.detail)
    }

    @Test
    fun aMonthAgoOnlyWhileThereIsLessThanAYearOfDrives() {
        val lastMonth = trip(1, today.minusMonths(1), 30.0)
        assertEquals("One month ago today", OnThisDay.pick(listOf(lastMonth, trip(2, today.minusMonths(5), 9.0)), today, zone)!!.headline)
        // With over a year of data and nothing a year ago today, there's no card at all.
        assertNull(OnThisDay.pick(listOf(lastMonth, trip(2, today.minusMonths(14), 9.0)), today, zone))
    }

    @Test
    fun onlyRealDrivesOfYourOwnCount() {
        val day = today.minusYears(1)
        assertNull(OnThisDay.pick(listOf(trip(1, day, 1.5), trip(2, day, 50.0, isMine = false), trip(3, day, 50.0, deletedAt = 1L)), today, zone))
        assertNull(OnThisDay.pick(emptyList(), today, zone))
        // A late drive belongs to its own local date: 11:30 pm the night before isn't "today".
        assertNull(OnThisDay.pick(listOf(trip(1, day.minusDays(1), 40.0, hour = 23)), today, zone))
    }

    @Test
    fun shortMonthsAndLeapDaysDontBorrowAnotherDate() {
        // March 31: February has no 31st.
        val march31 = LocalDate.of(2026, 3, 31)
        assertNull(OnThisDay.pick(listOf(trip(1, LocalDate.of(2026, 2, 28), 40.0)), march31, zone))
        // February 29, 2028: there's no February 29, 2027.
        assertNull(OnThisDay.pick(listOf(trip(1, LocalDate.of(2027, 2, 28), 40.0)), LocalDate.of(2028, 2, 29), zone))
        // But four years back there is one.
        assertEquals("4 years ago today", OnThisDay.pick(listOf(trip(1, LocalDate.of(2024, 2, 29), 40.0)), LocalDate.of(2028, 2, 29), zone)!!.headline)
    }

    @Test
    fun destinationComesFromTheLabelOrTheTypedPlace() {
        val t = trip(1, today, 10.0)
        assertEquals("Work", OnThisDay.destination(t, "Home → Work"))
        assertEquals("Gym", OnThisDay.destination(t, "To Gym"))
        assertNull(OnThisDay.destination(t, "From Home"))
        assertNull(OnThisDay.destination(t, "Around Home"))
        assertNull(OnThisDay.destination(t, null))
        assertEquals("Québec", OnThisDay.destination(trip(2, today, 10.0, toPlace = " Québec "), "Home → Work"))
    }

    // ---------- Car spec card ----------

    @Test
    fun specCardListsWhatIsFilledIn() {
        val spec = CarSpec(carId = 1, make = "BMW", model = "M2", year = 2020, plate = "X1Y 2Z3", engine = "3.0L I6 turbo", fuelTankLitres = 52.0)
        val extras = SpecExtras(vin = "wba1j7c50kv123456", tireSize = "245/35 R19", oilGrade = "0W-30", oilCapacityLitres = "6.5", wiperDriver = "22\"", wiperPassenger = "18\"")
        assertEquals(
            "Car: 2020 BMW M2\nPlate: X1Y 2Z3\nVIN: WBA1J7C50KV123456\nEngine: 3.0L I6 turbo\nTires: 245/35 R19\nOil: 0W-30, 6.5 L\nWipers: driver 22\", passenger 18\"\nFuel tank: 52 L",
            SpecCard.text("My car", spec, extras),
        )
        assertEquals("Car: My car", SpecCard.text("My car", null, SpecExtras()))
        assertEquals(listOf("Car" to "My car", "Oil" to "5W-30"), SpecCard.rows("My car", null, SpecExtras(oilGrade = "5W-30")))
    }

    @Test
    fun vinIsChecked() {
        assertNull(SpecCard.vinProblem(""))
        assertNull(SpecCard.vinProblem("wba1j7c50kv123456"))
        assertTrue(SpecCard.vinProblem("WBA1J7C50KV12345")!!.contains("16"))
        assertTrue(SpecCard.vinProblem("WBA1J7C5OKV123456")!!.contains("I, O or Q"))
        assertTrue(SpecCard.vinProblem("WBA1J7C50KV12345-")!!.contains("Letters"))
    }

    @Test
    fun extrasRoundTripThroughPrefsText() {
        val e = SpecExtras("VIN", "225/45 R17", "5W-30", "4.2", "24", "", "12")
        assertEquals(e, SpecCard.decode(SpecCard.encode(e)))
        assertEquals(SpecExtras(), SpecCard.decode(null))
        assertTrue(SpecCard.decode("").isEmpty)
        assertEquals("a b", SpecCard.decode(SpecCard.encode(SpecExtras(tireSize = "a\tb"))).tireSize)
    }

    // ---------- Insurance report ----------

    @Test
    fun insuranceSummaryCoversOnlyYourDrivesInThePeriod() {
        val from = LocalDate.of(2026, 11, 1)
        val until = LocalDate.of(2026, 12, 1)
        val trips = listOf(
            trip(1, LocalDate.of(2026, 11, 3), 60.0, minutes = 60),
            trip(2, LocalDate.of(2026, 11, 10), 40.0, minutes = 60),
            trip(3, LocalDate.of(2026, 11, 11), 0.5, minutes = 5), // too short to analyse or score
            trip(4, LocalDate.of(2026, 11, 12), 500.0, isMine = false),
            trip(5, LocalDate.of(2026, 11, 13), 500.0, deletedAt = 1L),
            trip(6, LocalDate.of(2026, 12, 1), 500.0), // the day after the period
            trip(7, LocalDate.of(2026, 10, 31), 500.0, hour = 23), // the night before it
        )
        val insights = mapOf(
            1L to DriveInsight(1, 1, score = 90, hardBrakes = 1, hardAccels = 2, secondsOver120 = 300, nightMillis = 0),
            2L to DriveInsight(2, 1, score = 70, hardBrakes = 3, hardAccels = 0, secondsOver120 = 0, nightMillis = 30 * 60_000),
            4L to DriveInsight(4, 1, score = 10, hardBrakes = 50),
        )
        val s = InsuranceReport.summarise(trips, insights, from, until, zone)
        assertEquals(3, s.drives)
        assertEquals(100.5, s.km, 1e-9)
        assertEquals(2, s.analysedDrives)
        assertEquals(0.25, s.nightShare!!, 1e-9)
        assertEquals(4, s.hardBrakes)
        assertEquals(4.0, s.hardBrakesPer100Km!!, 1e-9)
        assertEquals(2.0, s.hardAccelsPer100Km!!, 1e-9)
        assertEquals(5L, s.minutesOver120)
        // 90 over 60 km and 70 over 40 km.
        assertEquals(82, s.averageScore)
        val lines = InsuranceReport.lines(s).toMap()
        assertEquals("101 km", lines["Distance driven"]) 
        assertEquals("25% of driving time", lines["Driving at night (10 pm to 5 am)"])
        assertEquals("4.0 (4 in total)", lines["Hard brakes per 100 km"])
        assertEquals("82 / 100", lines["Average driving score"])
    }

    @Test
    fun insuranceSummaryWithNothingAnalysedShowsDashes() {
        val s = InsuranceReport.summarise(listOf(trip(1, today, 20.0)), emptyMap(), today, today.plusDays(1), zone)
        assertEquals(1, s.drives)
        assertNull(s.nightShare)
        assertNull(s.averageScore)
        assertEquals("–", InsuranceReport.lines(s).toMap()["Hard brakes per 100 km"])
        assertEquals(0, InsuranceReport.summarise(emptyList(), emptyMap(), today, today.plusDays(1), zone).drives)
    }
}
