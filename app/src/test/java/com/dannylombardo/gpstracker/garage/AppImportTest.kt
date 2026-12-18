package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.AppImport.Field
import com.dannylombardo.gpstracker.garage.AppImport.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AppImportTest {

    private val zone = ZoneId.of("America/Toronto")

    private fun millis(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()

    private fun read(csv: String, source: Source? = null): Pair<AppImport.Options, AppImport.Read> {
        val rows = AppImport.parseCsv(csv)
        val table = AppImport.table(rows)!!
        val detected = source ?: AppImport.detect(table, hadSections = rows.any { it.first().startsWith("##") })
        val options = AppImport.guess(table, detected)
        return options to AppImport.read(table, options, zone)
    }

    // Sample rows written from each app's documented export columns.
    private val mileIq = """
        START_DATE*,END_DATE*,CATEGORY*,START*,STOP*,MILES*,MILES_VALUE,PARKING,TOLLS,TOTAL,VEHICLE,PURPOSE,NOTES
        03/04/2026 08:15,03/04/2026 08:47,Business,Home,"Acme Corp, Laval",12.4,8.68,0,0,8.68,Civic,Customer Visit,Quarterly review
        03/05/2026 18:02,03/05/2026 18:20,Personal,Home,Costco,5.0,0,0,0,0,Civic,,
        Totals,,,,,17.4,8.68,,,,,,
    """.trimIndent()

    @Test
    fun readsMileIq() {
        val (options, result) = read(mileIq)
        assertEquals(Source.MILEIQ, options.source)
        assertTrue(options.distanceInMiles)
        assertFalse(options.dayFirst)
        assertEquals(2, result.drives.size)
        // The "Totals" line has no date.
        assertEquals(1, result.unreadable)
        val first = result.drives[0]
        assertEquals(millis(2026, 3, 4, 8, 15), first.start)
        assertEquals(millis(2026, 3, 4, 8, 47), first.end)
        assertEquals(12.4 * 1609.344, first.meters, 0.01)
        assertEquals("Home", first.from)
        assertEquals("Acme Corp, Laval", first.to)
        assertEquals(true, first.business)
        assertEquals("Customer Visit", first.note)
        assertEquals(false, result.drives[1].business)
    }

    @Test
    fun readsDriversnote() {
        val csv = """
            Date,Start time,End time,From,To,Distance (km),Purpose,Note,Vehicle
            2026-03-04,08:15,08:47,"12 rue Principale, Laval","400 boul. Saint-Martin, Laval",19.9,Business,Client visit,Civic
            2026-03-05,,,Home,Gym,6.2,Private,,Civic
        """.trimIndent()
        val (options, result) = read(csv)
        assertEquals(Source.DRIVERSNOTE, options.source)
        assertFalse(options.distanceInMiles)
        assertEquals(2, result.drives.size)
        val first = result.drives[0]
        // The date and the times are in separate columns.
        assertEquals(millis(2026, 3, 4, 8, 15), first.start)
        assertEquals(millis(2026, 3, 4, 8, 47), first.end)
        assertEquals(19_900.0, first.meters, 0.01)
        assertEquals(true, first.business)
        assertEquals("Client visit", first.note)
        assertEquals("400 boul. Saint-Martin, Laval", first.to)
        // No times given: noon, and an end guessed from the distance.
        val second = result.drives[1]
        assertEquals(millis(2026, 3, 5, 12, 0), second.start)
        assertTrue(second.end > second.start)
        assertEquals(false, second.business)
    }

    @Test
    fun readsFuellyInGallonsAndTurnsPartialIntoNotFull() {
        val csv = """
            car_name,model,mpg,miles,gallons,price,city_percentage,fuelup_date,date_added,tags,notes,missed_fuelup,partial_fuelup,latitude,longitude,brand
            Civic,Honda Civic,32.1,321.0,10.0,3.499,40,2026-03-04,2026-03-04,,,0,0,,,Shell
            Civic,Honda Civic,0,120.0,4.0,3.599,40,2026-03-10,2026-03-10,,,0,1,,,Esso
        """.trimIndent()
        val (options, result) = read(csv)
        assertEquals(Source.FUELLY, options.source)
        assertTrue(options.volumeInUsGallons)
        assertEquals(2, result.fillUps.size)
        val first = result.fillUps[0]
        assertEquals(37.854, first.litres, 0.001)
        // $3.499 a gallon is about 92 cents a litre.
        assertEquals(0.9243, first.pricePerLitre, 0.0001)
        assertEquals("Shell", first.station)
        assertTrue(first.full)
        assertFalse(result.fillUps[1].full)
    }

    @Test
    fun readsDrivvosRefuellingSection() {
        val csv = """
            ##Vehicle
            Name,Plate
            Civic,ABC 123
            ##Refuelling
            Odometer,Date,Fuel,Price / L,Total cost,Volume,Full tank,Gas station
            45210,2026-03-04 17:32:00,Gasoline,1.659,66.36,40.0,Yes,Ultramar
            45790,2026-03-12 08:05:00,Gasoline,1.699,25.49,15.0,No,Shell
            ##Expense
            Odometer,Date,Total cost
            45300,2026-03-06,20
        """.trimIndent()
        val (options, result) = read(csv)
        assertEquals(Source.DRIVVO, options.source)
        assertFalse(options.volumeInUsGallons)
        assertEquals(2, result.fillUps.size)
        assertEquals(millis(2026, 3, 4, 17, 32), result.fillUps[0].time)
        assertEquals(40.0, result.fillUps[0].litres, 1e-9)
        assertEquals(1.659, result.fillUps[0].pricePerLitre, 1e-9)
        assertEquals("Ultramar", result.fillUps[0].station)
        assertFalse(result.fillUps[1].full)
    }

    @Test
    fun aPlainSpreadsheetWorksOnceColumnsArePicked() {
        val csv = "Quand;Trajet;Longueur;Motif\n31/12/2026 14:05;Bureau;12,5;Client\n01/02/2026;Maison;1 234,5;\n"
        val table = AppImport.table(AppImport.parseCsv(csv))!!
        val guessed = AppImport.guess(table, Source.OTHER_DRIVES)
        // Nothing matched by title, so the two needed columns are asked for.
        assertEquals(listOf(Field.START, Field.DISTANCE), AppImport.missing(guessed))
        val options = guessed.copy(columns = mapOf(Field.START to 0, Field.TO to 1, Field.DISTANCE to 2, Field.NOTE to 3), dayFirst = true)
        val result = AppImport.read(table, options, zone)
        assertEquals(2, result.drives.size)
        assertEquals(millis(2026, 12, 31, 14, 5), result.drives[0].start)
        assertEquals(12_500.0, result.drives[0].meters, 1e-6)
        assertEquals(millis(2026, 2, 1, 12, 0), result.drives[1].start)
        assertEquals(1_234_500.0, result.drives[1].meters, 1e-6)
        assertEquals("Bureau", result.drives[0].to)
    }

    @Test
    fun totalPaidGivesThePriceWhenThereIsNoUnitPrice() {
        val (options, result) = read("Date,Litres,Total\n2026-03-04,40,66.00\n")
        assertEquals(Source.OTHER_FILL_UPS, options.source)
        assertEquals(1.65, result.fillUps.single().pricePerLitre, 1e-9)
    }

    @Test
    fun datesNumbersAndQuotedCells() {
        assertEquals(LocalDateTime.of(2026, 3, 4, 14, 5), AppImport.dateTime("3/4/2026 2:05 PM", dayFirst = false))
        assertEquals(LocalDateTime.of(2026, 4, 3, 0, 5), AppImport.dateTime("3/4/2026 12:05 AM", dayFirst = true))
        // 25 can only be a day.
        assertEquals(LocalDateTime.of(2026, 12, 25, 12, 0), AppImport.dateTime("12/25/26", dayFirst = true))
        assertEquals(LocalDateTime.of(2026, 3, 4, 8, 15, 30), AppImport.dateTime("2026-03-04T08:15:30", dayFirst = true))
        assertNull(AppImport.dateTime("Totals", dayFirst = true))
        assertNull(AppImport.dateTime("31/02/2026", dayFirst = true))
        assertEquals(1234.5, AppImport.number("1,234.5 km")!!, 1e-9)
        assertEquals(1234.0, AppImport.number("1,234")!!, 1e-9)
        assertEquals(45.1, AppImport.number("$45.10")!!, 1e-9)
        assertNull(AppImport.number("n/a"))
        val rows = AppImport.parseCsv("\uFEFFa,b\r\n\"x, \"\"y\"\"\",\"two\nlines\"\r\n\r\n")
        assertEquals(listOf(listOf("a", "b"), listOf("x, \"y\"", "two\nlines")), rows)
    }

    @Test
    fun drivesAlreadyThereOrRepeatedInTheFileAreSkipped() {
        val start = millis(2026, 3, 4, 8, 15)
        val existing = listOf(Trip(id = 1, startTime = start + 60_000, endTime = start + 1_800_000, distanceMeters = 20_100.0))
        fun drive(at: Long, meters: Double) = AppImport.Drive(at, at + 600_000, meters, null, null, null, null)
        val imported = listOf(
            drive(start, 19_956.0),              // the one already in the app
            drive(start + 3_600_000, 5_000.0),   // new
            drive(start + 3_600_000, 5_000.0),   // the same line twice
            drive(start, 3_000.0),               // same minute, a very different distance: another trip
        )
        val (kept, skipped) = AppImport.newDrives(imported, existing)
        assertEquals(2, skipped)
        assertEquals(listOf(3_000.0, 5_000.0), kept.map { it.meters })
        // A drive in Recently deleted doesn't block an import.
        assertEquals(0, AppImport.newDrives(imported.take(1), existing.map { it.copy(deletedAt = 1) }).second)
    }

    @Test
    fun fillUpsAlreadyThereAreSkipped() {
        val time = millis(2026, 3, 4, 17, 30)
        val existing = listOf(FuelUp(id = 1, time = time + 3_600_000, litres = 40.02, pricePerLitre = 1.6))
        val imported = listOf(
            AppImport.FillUp(time, 40.0, 1.659, null, true),
            AppImport.FillUp(time, 12.0, 1.659, null, false),
        )
        val (kept, skipped) = AppImport.newFillUps(imported, existing)
        assertEquals(1, skipped)
        assertEquals(12.0, kept.single().litres, 1e-9)
    }

    @Test
    fun importedDrivesBecomeHandAddedTrips() {
        val trip = AppImport.toTrip(AppImport.Drive(1_000, 2_000, 5_000.0, "Home", "Client", true, "Visit"), carId = 7)
        assertTrue(trip.isManual)
        assertEquals("BUSINESS", trip.purpose)
        assertEquals("Visit", trip.purposeNote)
        assertEquals(7L, trip.carId)
        assertEquals(true, trip.isMine)
        // A note on a personal drive isn't a business reason.
        assertNull(AppImport.toTrip(AppImport.Drive(1_000, 2_000, 5_000.0, null, null, false, "Groceries"), null).purposeNote)
    }
}
