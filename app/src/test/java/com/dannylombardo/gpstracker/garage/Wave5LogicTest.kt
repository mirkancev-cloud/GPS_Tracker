package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class Wave5LogicTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(y: Int, m: Int, d: Int) = LocalDateTime.of(y, m, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun drive(id: Long, time: Long, km: Double, carId: Long = 1) =
        Trip(id = id, startTime = time, endTime = time + 3_600_000, distanceMeters = km * 1000, carId = carId)

    // ---- Recalls ----

    /** Trimmed from a real answer of the Transport Canada recalls API (Honda Civic 2019). */
    private val sample = """{"ResultSet":[
        [{"Name":"Recall number","Value":{"Type":"System.String","Literal":"2020236"}},{"Name":"Manufacturer Name","Value":{"Type":"System.String","Literal":"HONDA"}},{"Name":"Model name","Value":{"Type":"System.String","Literal":"CIVIC"}},{"Name":"Make name","Value":{"Type":"System.String","Literal":"HONDA"}},{"Name":"Year","Value":{"Type":"System.Decimal","Literal":"2019"}},{"Name":"Recall date","Value":{"Type":"System.DateTime","Literal":"5/28/2020 12:00:00 AM"}}],
        [{"Name":"Recall number","Value":{"Type":"System.String","Literal":"2023679"}},{"Name":"Model name","Value":{"Type":"System.String","Literal":"CIVIC"}},{"Name":"Recall date","Value":{"Type":"System.DateTime","Literal":"12/18/2023 12:00:00 AM"}}],
        [{"Name":"Recall number","Value":{"Type":"System.String","Literal":"2020236"}},{"Name":"Model name","Value":{"Type":"System.String","Literal":"CIVIC SI"}},{"Name":"Recall date","Value":{"Type":"System.DateTime","Literal":"5/28/2020 12:00:00 AM"}}]
    ]}"""

    @Test
    fun recallAnswerIsReadNewestFirstWithoutRepeats() {
        assertEquals(
            listOf(Recalls.Recall("2023679", "2023-12-18"), Recalls.Recall("2020236", "2020-05-28")),
            Recalls.parse(sample),
        )
    }

    @Test
    fun anUnexpectedAnswerReadsAsNoRecalls() {
        assertTrue(Recalls.parse("""{"ResultSet":[]}""").isEmpty())
        assertTrue(Recalls.parse("<html>Service unavailable</html>").isEmpty())
        assertTrue(Recalls.parse("""{"ResultSet":[[{"Name":"Year","Value":{"Literal":"2019"}}]]}""").isEmpty())
    }

    @Test
    fun recallAddressNeedsMakeModelAndYear() {
        assertEquals(
            "https://data.tc.gc.ca/v1.3/api/eng/vehicle-recall-database/recall/make-name/Land%20Rover/model-name/Range%20Rover/year-range/2019-2019?format=json",
            Recalls.url(" Land Rover", "Range Rover ", 2019),
        )
        assertNull(Recalls.url("Honda", "", 2019))
        assertNull(Recalls.url("Honda", "Civic", null))
        assertNull(Recalls.url(null, "Civic", 2019))
    }

    @Test
    fun checkedAtMostDailyAndNeverWhenOffOrRefused() {
        val day = Recalls.CHECK_EVERY_MILLIS
        assertTrue(Recalls.shouldCheck(enabled = true, blocked = false, lastCheck = 0, now = day))
        assertFalse(Recalls.shouldCheck(enabled = true, blocked = false, lastCheck = 1, now = day))
        assertFalse(Recalls.shouldCheck(enabled = false, blocked = false, lastCheck = 0, now = day))
        assertFalse(Recalls.shouldCheck(enabled = true, blocked = true, lastCheck = 0, now = day))
        assertTrue(Recalls.isBlock(403) && Recalls.isBlock(429))
        assertFalse(Recalls.isBlock(500) || Recalls.isBlock(200))
    }

    @Test
    fun onlyUnseenRecallsAreNews() {
        val found = Recalls.parse(sample)
        assertEquals(listOf("2023679"), Recalls.newOnes(found, setOf("2020236")).map { it.number })
        assertTrue(Recalls.newOnes(found, setOf("2020236", "2023679")).isEmpty())
    }

    // ---- Resale report ----

    @Test
    fun resaleReportHasTheCarsRecordAndNothingPrivate() {
        val car = Car(id = 1, name = "Daily")
        val spec = CarSpec(carId = 1, make = "Honda", model = "Civic", year = 2019, plate = "ABC 123")
        val readings = listOf(OdometerReading(carId = 1, time = at(2026, 1, 2), km = 45_210.0), OdometerReading(carId = 2, time = at(2026, 1, 2), km = 9.0))
        val logs = listOf(
            MaintenanceLog(itemId = null, carId = 1, name = "Oil change", time = at(2026, 4, 1), cost = 89.0, odometerKm = 48_000.0, note = "at Joe's garage, Laval"),
            MaintenanceLog(itemId = null, carId = 2, name = "Other car's brakes", time = at(2026, 4, 2)),
        )
        val trips = listOf(
            drive(1, at(2026, 2, 1), 500.0).copy(fromPlace = "Home", toPlace = "Secret place", purposeNote = "Client X"),
            drive(2, at(2026, 2, 2), 500.0, carId = 2),
        )
        val fills = listOf(
            FuelUp(id = 1, time = at(2026, 1, 20), litres = 40.0, pricePerLitre = 1.5, carId = 1, stationName = "Shell Vimont"),
            FuelUp(id = 2, time = at(2026, 2, 20), litres = 40.0, pricePerLitre = 1.5, carId = 1),
        )
        val report = ResaleReport.build(car, spec, readings, logs, trips, FuelEconomy.summarise(fills, trips.filter { it.carId == 1L }), 49_100.0, at(2026, 6, 1), zone)
        val text = (listOf(report.title, report.footer) + report.sections.flatMap { listOf(it.heading) + it.lines }).joinToString("\n")
        assertTrue(text, text.contains("2019 Honda Civic"))
        assertTrue(text, text.contains("45,210 km") || text.contains("45 210 km") || text.contains("45210 km"))
        assertTrue(text, text.contains("Oil change"))
        assertTrue(text, text.contains("8.0 L/100km") || text.contains("8,0 L/100km"))
        assertTrue(text, text.contains("not a certified vehicle history"))
        // Nothing about where the car went, who was visited, what was paid or the plate.
        for (private in listOf("Secret place", "Home", "Client X", "Shell", "Vimont", "Joe's", "Laval", "89", "ABC 123", "Other car")) {
            assertFalse("$private leaked into: $text", text.contains(private))
        }
        assertEquals(4, report.sections.size)
    }

    @Test
    fun anEmptyCarStillMakesAnHonestReport() {
        val report = ResaleReport.build(Car(id = 1, name = "My car"), null, emptyList(), emptyList(), emptyList(), null, null, at(2026, 6, 1), zone)
        assertEquals("Vehicle history: My car", report.title)
        assertEquals(listOf("No odometer readings were entered."), report.sections[1].lines)
    }

    // ---- Driver's weekly summary ----

    @Test
    fun driverWeekCountsOnlyTheirDrivesThatWeek() {
        val monday = LocalDate.of(2026, 12, 7)
        val trips = listOf(
            drive(1, at(2026, 12, 8), 30.0).copy(isMine = false, driverId = 5),
            drive(2, at(2026, 12, 9), 10.0).copy(isMine = false, driverId = 5),
            drive(3, at(2026, 12, 9), 99.0).copy(isMine = false, driverId = 6),
            drive(4, at(2026, 12, 15), 99.0).copy(isMine = false, driverId = 5),
            drive(5, at(2026, 12, 10), 99.0).copy(isMine = true, driverId = 5),
        )
        val insights = mapOf(
            1L to DriveInsight(tripId = 1, version = 1, score = 90, hardBrakes = 1, secondsOver120 = 120),
            2L to DriveInsight(tripId = 2, version = 1, score = 70, hardAccels = 2),
        )
        val w = DriverSummary.week(5, "Sam", trips, insights, monday, zone)
        assertEquals(2, w.drives)
        assertEquals(40.0, w.km, 1e-9)
        assertEquals(85, w.score)
        assertEquals(1, w.hardBrakes)
        assertEquals(2, w.hardAccels)
        assertEquals(2L, w.minutesOver120)
        val text = DriverSummary.text(w, Locale.US)
        assertEquals(
            "Sam's week of driving, 7 Dec to 13 Dec\n40 km over 2 drives, 2 h 0 min behind the wheel\nDriving score: 85 out of 100\n" +
                "Hard brakes: 1, hard launches: 2\nMinutes over 120 km/h: 2\nShared from Driven by Sam.",
            text,
        )
    }

    @Test
    fun aWeekWithoutDrivesSaysSo() {
        val w = DriverSummary.week(5, "Sam", emptyList(), emptyMap(), LocalDate.of(2026, 12, 7), zone)
        assertEquals(listOf("Sam's week of driving, 7 Dec to 13 Dec", "No drives this week."), DriverSummary.lines(w, Locale.US))
    }

    // ---- Wave 4 gaps ----

    @Test
    fun chargingCountsAgainstTheFuelBudget() {
        val today = LocalDate.of(2026, 12, 20)
        val fuel = listOf(FuelUp(id = 1, time = at(2026, 12, 5), litres = 40.0, pricePerLitre = 1.5, carId = 1))
        val charges = listOf(
            Charge(id = 1, carId = 2, time = at(2026, 12, 6), kwh = 50.0, cost = 15.0, atHome = false, isFull = true),
            Charge(id = 2, carId = 2, time = at(2026, 11, 6), kwh = 50.0, cost = 99.0, atHome = false, isFull = true),
        )
        assertEquals(60.0, FuelPlan.budget(fuel, 200.0, today, zone).spent, 1e-9)
        assertEquals(75.0, FuelPlan.budget(fuel, 200.0, today, zone, charges).spent, 1e-9)
    }

    @Test
    fun plugInHybridKwhIsOverElectricKmOnly() {
        fun charge(id: Long, time: Long, kwh: Double) = Charge(id = id, carId = 1, time = time, kwh = kwh, cost = 1.0, atHome = true, isFull = true)
        val charges = listOf(charge(1, at(2026, 7, 1), 10.0), charge(2, at(2026, 7, 10), 30.0))
        val trips = listOf(drive(1, at(2026, 7, 2), 500.0))
        // 21 L at 7 L/100km is 300 km on gas, leaving 200 km on 30 kWh.
        val fuel = listOf(FuelUp(id = 1, time = at(2026, 7, 5), litres = 21.0, pricePerLitre = 1.5, carId = 1))
        assertEquals(6.0, ChargeEconomy.summarise(charges, trips).kwhPer100Km!!, 1e-9)
        assertEquals(15.0, ChargeEconomy.summarise(charges, trips, ChargeEconomy.gasKmFromFuel(fuel, 7.0)).kwhPer100Km!!, 1e-9)
        // More gas km than were driven: nothing left to measure, not a negative distance.
        assertNull(ChargeEconomy.summarise(charges, trips, ChargeEconomy.gasKmFromFuel(fuel, 2.0)).kwhPer100Km)
    }

    @Test
    fun backupNamesForSettingsInOtherFiles() {
        assertEquals("car_budget/car_3", BackupPrefs.name(BackupPrefs.BUDGET, "car_3"))
        assertEquals("vehicle_types" to "car_3", BackupPrefs.split("vehicle_types/car_3"))
        // The plain Garage settings have no file part and are left to GaragePrefs.
        assertNull(BackupPrefs.split("monthly_fuel_budget"))
    }
}
