package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AccountingExportTest {

    private val zone = ZoneId.of("America/Toronto")
    private val car = Car(id = 1, name = "BMW")

    private fun trip(id: Long, month: Int, day: Int, km: Double, note: String? = "Client, Laval") = LocalDateTime.of(2026, month, day, 9, 0).atZone(zone).toInstant().toEpochMilli().let { start ->
        Trip(id = id, startTime = start, endTime = start + 1_800_000, distanceMeters = km * 1000, isMine = true, carId = 1, purpose = TripPurpose.BUSINESS.name, purposeNote = note)
    }

    private fun year(vararg trips: Trip) = Logbook.year(2026, trips.toList(), listOf(car), zone)

    @Test
    fun quickBooksUsesTheMileIqTripLayout() {
        val csv = AccountingExport.quickBooks(year(trip(1, 3, 1, 40.0)), listOf(car), zone, miles = false) { "Home" to "Office" }
        val lines = csv.trim().split("\r\n")
        assertEquals("START_DATE*,END_DATE*,CATEGORY*,START*,STOP*,MILES*,MILES_VALUE,PARKING,TOLLS,TOTAL,VEHICLE,PURPOSE,NOTES", lines[0])
        // 40 km at 73 cents.
        assertEquals("03/01/2026 09:00,03/01/2026 09:30,Business,Home,Office,40.00,29.20,0.00,0.00,29.20,BMW,\"Client, Laval\",Distance in km", lines[1])
        val miles = AccountingExport.quickBooks(year(trip(1, 3, 1, 40.0)), listOf(car), zone, miles = true) { null to null }
        assertTrue(miles, miles.contains(",Start,End,24.85,29.20,"))
    }

    @Test
    fun waveGetsOneExpenseLinePerDrive() {
        val csv = AccountingExport.wave(year(trip(1, 3, 1, 40.0), trip(2, 3, 2, 10.0, note = null)), zone) { t -> if (t.id == 1L) "Home" to "Office" else null to null }
        val lines = csv.trim().split("\r\n")
        assertEquals("Date,Description,Amount", lines[0])
        assertEquals("2026-03-01,\"Mileage: Home to Office, Client, Laval (40.0 km)\",-29.20", lines[1])
        assertEquals("2026-03-02,Mileage: business drive (10.0 km),-7.30", lines[2])
    }

    @Test
    fun theRateDropsAfterFiveThousandBusinessKilometres() {
        val y = year(trip(1, 1, 5, 4_900.0), trip(2, 2, 5, 200.0), trip(3, 3, 5, 100.0))
        val values = AccountingExport.values(y)
        assertEquals(4_900 * 0.73, values.getValue(1), 1e-6)
        // 100 km at the first rate, 100 km at the second.
        assertEquals(100 * 0.73 + 100 * 0.67, values.getValue(2), 1e-6)
        assertEquals(100 * 0.67, values.getValue(3), 1e-6)
        // Drive by drive it adds up to the logbook's own total.
        assertEquals(y.value, values.values.sum(), 1e-6)
    }

    @Test
    fun gpxIsWellFormedAndInUtc() {
        val gpx = Gpx.write("Drive <1> & more", listOf(Gpx.Point(45.5712345, -73.7012345, 1_772_000_000_000L), Gpx.Point(45.58, -73.71, 1_772_000_005_000L)))
        assertTrue(gpx.startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"))
        assertTrue(gpx.contains("<name>Drive &lt;1&gt; &amp; more</name>"))
        assertTrue(gpx, gpx.contains("<trkpt lat=\"45.571235\" lon=\"-73.701235\"><time>2026-02-25T06:13:20Z</time></trkpt>"))
        assertEquals(2, Regex("<trkpt ").findAll(gpx).count())
        assertTrue(gpx.trimEnd().endsWith("</gpx>"))
        val start = LocalDateTime.of(2026, 3, 4, 8, 15).atZone(zone).toInstant().toEpochMilli()
        assertEquals("gpx/2026-03-04_0815_drive-12.gpx", Gpx.fileName(12, start, zone))
    }
}
