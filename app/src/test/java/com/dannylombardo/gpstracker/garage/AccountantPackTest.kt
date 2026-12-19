package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.FuelUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AccountantPackTest {
    private val zone = ZoneId.of("America/Toronto")
    private val car = Car(id = 1, name = "BMW")

    private fun at(y: Int, m: Int, d: Int, h: Int = 14, min: Int = 32) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private fun fill(id: Long, time: Long, station: String?, receipt: String?, deletedAt: Long? = null) =
        FuelUp(id = id, time = time, litres = 40.0, pricePerLitre = 1.5, stationName = station, carId = 1, receiptFile = receipt, deletedAt = deletedAt)

    @Test
    fun packHoldsTheYearsSheetsAndReceipts() {
        val fills = listOf(
            fill(1, at(2026, 3, 14), "Shell", "receipt-1-00000001.jpg"),
            fill(2, at(2026, 5, 2), "Petro-Canada #42", null),
            fill(3, at(2025, 12, 31), "Esso", "receipt-2-00000002.jpg"),
            fill(4, at(2026, 6, 1), "Costco", "receipt-3-00000003.jpg", deletedAt = 1L),
        )
        val logs = listOf(
            MaintenanceLog(itemId = null, carId = 1, name = "Oil change", time = at(2026, 4, 1), cost = 89.0, odometerKm = null, note = null),
            MaintenanceLog(itemId = null, carId = 1, name = "Tires", time = at(2025, 11, 1), cost = 900.0, odometerKm = null, note = null),
        )
        val entries = AccountantPack.entries(2026, zone, "logbook", fills, listOf(car), emptyMap(), logs)
        assertEquals(
            listOf("README.txt", "business-logbook-2026.csv", "fill-ups-2026.csv", "maintenance-2026.csv", "receipts/2026-03-14_1432_Shell.jpg"),
            entries.map { it.path },
        )
        // The note for the accountant: word for word, columns lined up, Windows line ends.
        val readme = (entries[0] as AccountantPack.Text).content
        assertTrue(
            readme,
            readme.startsWith(
                "Driven: vehicle records for 2026\r\n\r\n" +
                    "business-logbook-2026.csv   Business drives (date, from, to, reason, km, tolls, parking),\r\n" +
                    "                            each car's total and business km, odometer readings, and the\r\n" +
                    "                            CRA per-km allowance estimate (not tax advice).\r\n" +
                    "fill-ups-2026.csv           ",
            ),
        )
        assertTrue(readme, "\r\nreceipts/                   1 receipt photos, named by date, time and station.\r\n\r\n" in readme)
        assertTrue(readme, readme.endsWith("Made on the phone by the Driven app. Amounts are in the phone's currency.\r\n"))
        val fillCsv = (entries[2] as AccountantPack.Text).content
        assertTrue(fillCsv.contains("2026-03-14"))
        assertTrue(fillCsv.contains("Petro-Canada #42"))
        assertTrue(!fillCsv.contains("2025-12-31") && !fillCsv.contains("Costco"))
        val jobs = (entries[3] as AccountantPack.Text).content
        assertTrue(jobs.contains("Oil change") && !jobs.contains("Tires"))
        assertEquals("receipt-1-00000001.jpg", (entries[4] as AccountantPack.Photo).receiptFile)
        assertTrue((entries[0] as AccountantPack.Text).content.contains("1 receipt photos"))
    }

    @Test
    fun receiptNamesAreSafeAndUnique() {
        val used = mutableSetOf<String>()
        val a = fill(1, at(2026, 3, 14), "Petro-Canada #42 / Laval", "r")
        assertEquals("receipts/2026-03-14_1432_Petro-Canada-42-Laval.jpg", AccountantPack.receiptPath(a, zone, used))
        assertEquals("receipts/2026-03-14_1432_Petro-Canada-42-Laval-2.jpg", AccountantPack.receiptPath(a, zone, used))
        assertEquals("receipts/2026-03-14_1432.jpg", AccountantPack.receiptPath(fill(2, at(2026, 3, 14), null, "r"), zone, used))
    }
}
