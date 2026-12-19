package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.FleetLogbook.Problem
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class FleetLogbookTest {
    private val zone = ZoneId.of("America/Toronto")
    private val car = Car(id = 1, name = "Van 1")

    private fun at(m: Int, d: Int, h: Int = 9) = LocalDateTime.of(2026, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    private fun trip(id: Long, start: Long, km: Double, purpose: String? = "BUSINESS", note: String? = "Delivery") = Trip(
        id = id, startTime = start, endTime = start + 1_800_000, distanceMeters = km * 1000, isMine = true, carId = 1,
        purpose = purpose, purposeNote = note, fromPlace = "Secret home", toPlace = "Clinic",
    )

    private fun own(driver: String = "Sam", trips: List<Trip>, from: LocalDate = LocalDate.of(2026, 1, 1), until: LocalDate = LocalDate.of(2027, 1, 1)): FleetLogbook.File {
        val readings = listOf(OdometerReading(carId = 1, time = at(1, 2), km = 10_000.0), OdometerReading(carId = 1, time = LocalDateTime.of(2026, 12, 31, 9, 0).atZone(zone).toInstant().toEpochMilli(), km = 30_000.0))
        val year = Logbook.year(2026, trips, listOf(car), zone, readings)
        return FleetLogbook.build(driver, from, until, year, zone, now = 1_800_000_000_000) { "Depot" to "Client" }
    }

    private val trips = listOf(
        trip(1, at(3, 1), 40.0).copy(tollCost = 4.5, parkingCost = 12.0),
        trip(2, at(3, 2), 10.0, note = null),
        trip(3, at(3, 3), 99.0, purpose = "PERSONAL", note = "Doctor"),
        trip(4, at(3, 4), 77.0, purpose = null),
    )

    private fun ok(text: String) = (FleetLogbook.decode(text) as FleetLogbook.Read.Ok).file

    private fun refused(text: String) = (FleetLogbook.decode(text) as FleetLogbook.Read.Refused).problem

    @Test
    fun fileHoldsOnlyBusinessDrivesAndWhatTheLogbookPrints() {
        val file = own(trips = trips)
        assertEquals(2, file.drives.size)
        assertEquals(50.0, file.businessKm, 1e-9)
        assertEquals(4.5, file.tolls, 1e-9)
        assertEquals(12.0, file.parking, 1e-9)
        assertEquals(10_000.0, file.vehicles.single().odometerStart!!, 0.0)
        assertEquals(30_000.0, file.vehicles.single().odometerEnd!!, 0.0)
        val text = FleetLogbook.encode(file)
        // Personal and unmarked drives, and their reasons and distances, never leave the phone.
        assertFalse(text.contains("Doctor"))
        assertEquals(setOf(40.0, 10.0), file.drives.map { it.km }.toSet())
        assertFalse(text.contains("99.0") || text.contains("77.0"))
        assertFalse(text.contains("Secret home"))
        // No route data of any kind.
        assertFalse(text.contains("latitude") || text.contains("route") || text.contains("points"))
        assertTrue(text.contains("\"version\": 1"))
    }

    @Test
    fun roundTripKeepsEverything() {
        val file = own(trips = trips)
        val back = ok(FleetLogbook.encode(file))
        assertEquals(file, back)
        assertEquals(file.checksum, back.checksum)
        // And again through the copy the owner's phone saves.
        assertEquals(file, ok(FleetLogbook.encode(back)))
    }

    @Test
    fun onlyDrivesInsideThePeriodGoIn() {
        val march = own(trips = trips + trip(9, at(6, 1), 5.0), from = LocalDate.of(2026, 3, 1), until = LocalDate.of(2026, 4, 1))
        assertEquals(2, march.drives.size)
    }

    @Test
    fun malformedFilesAreRefusedWithAReason() {
        val good = FleetLogbook.encode(own(trips = trips))
        fun changed(edit: (JSONObject) -> Unit) = JSONObject(good).also(edit).toString()
        assertEquals(Problem.NOT_A_LOGBOOK, refused("not json at all"))
        assertEquals(Problem.NOT_A_LOGBOOK, refused("{}"))
        assertEquals(Problem.NOT_A_LOGBOOK, refused("""{"format":"gps-tracker-backup","version":1}"""))
        assertEquals(Problem.NOT_A_LOGBOOK, refused(changed { it.put("version", 0) }))
        assertEquals(Problem.NEWER_VERSION, refused(changed { it.put("version", 2) }))
        assertEquals(Problem.INCOMPLETE, refused(changed { it.put("driver", " ") }))
        assertEquals(Problem.INCOMPLETE, refused(changed { it.remove("signOff") }))
        assertEquals(Problem.INCOMPLETE, refused(changed { it.remove("drives") }))
        assertEquals(Problem.INCOMPLETE, refused(changed { it.getJSONArray("drives").getJSONObject(0).remove("km") }))
        assertEquals(Problem.BAD_DATES, refused(changed { it.put("from", "yesterday") }))
        assertEquals(Problem.BAD_DATES, refused(changed { it.put("until", "2025-01-01") }))
        assertEquals(Problem.BAD_DATES, refused(changed { it.getJSONArray("drives").getJSONObject(0).put("end", "2026-03-01T08:00") }))
        assertEquals(Problem.BAD_NUMBERS, refused(changed { it.getJSONArray("drives").getJSONObject(0).put("km", -5) }))
        assertEquals(Problem.BAD_NUMBERS, refused(changed { it.getJSONArray("drives").getJSONObject(0).put("km", 90000) }))
        assertEquals(Problem.BAD_NUMBERS, refused(changed { it.getJSONArray("drives").getJSONObject(0).put("tolls", "lots") }))
        assertEquals(Problem.BAD_NUMBERS, refused(changed { it.getJSONArray("vehicles").getJSONObject(0).put("totalKm", -1) }))
        assertEquals(Problem.DRIVE_OUTSIDE_PERIOD, refused(changed { it.put("from", "2026-06-01") }))
        assertEquals(Problem.TOO_BIG, refused("x".repeat(FleetLogbook.MAX_FILE_BYTES + 1)))
    }

    @Test
    fun aFileEditedAfterSigningIsRefused() {
        val good = FleetLogbook.encode(own(trips = trips))
        val moreKm = JSONObject(good).also { it.getJSONArray("drives").getJSONObject(0).put("km", 400) }.toString()
        assertEquals(Problem.CHANGED_SINCE_SIGNING, refused(moreKm))
        val otherName = JSONObject(good).also { it.put("driver", "Alex") }.toString()
        assertEquals(Problem.CHANGED_SINCE_SIGNING, refused(otherName))
        assertEquals(Problem.CHANGED_SINCE_SIGNING, refused(JSONObject(good).also { it.remove("checksum") }.toString()))
        // Re-indenting or reordering the JSON is not a change.
        assertEquals(own(trips = trips), ok(JSONObject(good).toString()))
    }

    @Test
    fun fleetTotalsPerDriverAndVehicle() {
        val sam = own("Sam", trips)
        val alex = own("Alex", listOf(trip(1, at(5, 1), 100.0), trip(2, at(5, 2), 20.0)))
        val s = FleetLogbook.summarise(listOf(sam, alex))
        assertEquals(listOf("Alex", "Sam"), s.drivers.map { it.driver })
        assertEquals(120.0, s.drivers[0].km, 1e-9)
        assertEquals(2, s.drivers[1].drives)
        assertEquals(4.5, s.drivers[1].tolls, 1e-9)
        val van = s.vehicles.single()
        assertEquals("Van 1", van.vehicle)
        assertEquals(170.0, van.businessKm, 1e-9)
        assertEquals(listOf("Alex", "Sam"), van.drivers)
        assertEquals(170.0, s.km, 1e-9)
    }

    @Test
    fun overlapsGapsAndMissingDetailsAreFlagged() {
        val sam = own("Sam", trips)
        // Alex claims the same van at the same time as Sam's 1 March drive.
        val alex = own("Alex", listOf(trip(1, at(3, 1), 15.0)))
        val flags = FleetLogbook.summarise(listOf(sam, alex)).flags
        val overlap = flags.filterIsInstance<FleetLogbook.Flag.Overlap>().single()
        assertEquals("Van 1", overlap.vehicle)
        assertEquals(setOf("Sam", "Alex"), setOf(overlap.first.first, overlap.second.first))
        // Sam's second drive has no reason.
        assertEquals(1, flags.filterIsInstance<FleetLogbook.Flag.NoReason>().single { it.driver == "Sam" }.count)

        val q1 = own("Sam", trips, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 1))
        val q3 = own("Sam", listOf(trip(8, at(8, 1), 5.0)), LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 1))
        val gap = FleetLogbook.summarise(listOf(q3, q1)).flags.filterIsInstance<FleetLogbook.Flag.PeriodGap>().single()
        assertEquals(LocalDate.of(2026, 4, 1), gap.from)
        assertEquals(LocalDate.of(2026, 7, 1), gap.until)

        val noOdometer = FleetLogbook.build("Kim", LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1), Logbook.year(2026, trips, listOf(car), zone), zone, 1) { null to null }
        assertEquals("Van 1", FleetLogbook.summarise(listOf(noOdometer)).flags.filterIsInstance<FleetLogbook.Flag.NoOdometer>().single().vehicle)
        // Back-to-back periods and tidy files raise nothing.
        val q2 = own("Sam", listOf(trip(7, at(5, 1), 5.0)), LocalDate.of(2026, 4, 1), LocalDate.of(2026, 7, 1))
        assertTrue(FleetLogbook.summarise(listOf(q2, q3)).flags.isEmpty())
    }

    @Test
    fun combinedCsvListsEveryDriveThenTheTotals() {
        val csv = FleetLogbook.csv(listOf(own("Sam", trips), own("Alex", listOf(trip(1, at(5, 1), 100.0)))))
        assertTrue(csv, csv.contains("Sam,2026-03-01,09:00,09:30,Van 1,Depot,Client,Delivery,40.00,4.50,12.00"))
        assertTrue(csv, csv.contains("Alex,2026-05-01,09:00,09:30,Van 1,Depot,Client,Delivery,100.00,,"))
        assertTrue(csv, csv.contains("Alex,1,100.0,0.00,0.00"))
        assertTrue(csv, csv.contains("Van 1,3,150.0,Alex / Sam"))
        assertTrue(csv.indexOf("Sam,2026-03-01") < csv.indexOf("Alex,2026-05-01"))
        val report = FleetLogbook.report(listOf(own("Sam", trips)))
        assertEquals(3, report.sections.size)
        assertTrue(report.sections[2].lines.first().contains("Depot → Client"))
    }
}
