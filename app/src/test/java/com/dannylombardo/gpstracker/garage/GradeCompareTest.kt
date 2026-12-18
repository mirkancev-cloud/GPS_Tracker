package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelGrade
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeCompareTest {
    private val day = 86_400_000L

    private fun fill(id: Long, dayN: Int, litres: Double, price: Double, station: String?, grade: FuelGrade?, full: Boolean = true) =
        FuelUp(id = id, time = dayN * day, litres = litres, pricePerLitre = price, isFullTank = full, stationName = station, carId = 1, grade = grade?.name)

    /** One 500 km drive the day after each fill-up. */
    private fun drives(vararg days: Int) = days.map { d ->
        Trip(id = d.toLong(), startTime = d * day + 3_600_000, endTime = d * day + 7_200_000, distanceMeters = 500_000.0, carId = 1)
    }

    @Test
    fun eachStretchIsCreditedToTheTankThatStartedIt() {
        val fills = listOf(
            fill(1, 0, 40.0, 1.50, "Costco", FuelGrade.REGULAR),
            // 40 L over 500 km after Costco regular: 8.0 L/100km.
            fill(2, 2, 40.0, 1.80, "Shell", FuelGrade.PREMIUM),
            // 35 L over 500 km after Shell premium: 7.0 L/100km.
            fill(3, 4, 35.0, 1.55, "Costco", FuelGrade.REGULAR),
        )
        val rows = GradeCompare.rank(FuelEconomy.summarise(fills, drives(0, 2)))
        assertEquals(2, rows.size)
        val costco = rows.single { it.station == "Costco" }
        val shell = rows.single { it.station == "Shell" }
        assertEquals(8.0, costco.litresPer100Km, 1e-9)
        assertEquals(8.0 * 1.50, costco.costPer100Km, 1e-9)
        assertEquals(7.0, shell.litresPer100Km, 1e-9)
        assertEquals(7.0 * 1.80, shell.costPer100Km, 1e-9)
        // Costco regular burns more but still costs less per 100 km.
        assertEquals("Costco", rows.first().station)
    }

    @Test
    fun stationNamesMatchRegardlessOfCaseAndSpaces() {
        val fills = listOf(
            fill(1, 0, 40.0, 1.50, "Costco ", FuelGrade.REGULAR),
            fill(2, 2, 40.0, 1.50, "costco", FuelGrade.REGULAR),
            fill(3, 4, 40.0, 1.50, "Costco", FuelGrade.REGULAR),
        )
        val rows = GradeCompare.rank(FuelEconomy.summarise(fills, drives(0, 2)))
        assertEquals(1, rows.size)
        assertEquals(2, rows.single().tanks)
        assertEquals(1000.0, rows.single().distanceKm, 1e-9)
    }

    @Test
    fun tooLittleDrivingIsNotRanked() {
        val fills = listOf(fill(1, 0, 5.0, 1.5, "A", FuelGrade.REGULAR), fill(2, 2, 5.0, 1.5, "A", FuelGrade.REGULAR))
        val shortDrive = listOf(Trip(id = 1, startTime = day / 2, endTime = day / 2 + 1, distanceMeters = 50_000.0, carId = 1))
        assertTrue(GradeCompare.rank(FuelEconomy.summarise(fills, shortDrive)).isEmpty())
    }

    @Test
    fun newFillUpsStartWithTheCarsLastGrade() {
        val fills = listOf(
            fill(1, 0, 40.0, 1.5, null, FuelGrade.REGULAR),
            fill(2, 5, 40.0, 1.5, null, FuelGrade.PREMIUM),
            fill(3, 9, 40.0, 1.5, null, null),
            fill(4, 12, 40.0, 1.5, null, FuelGrade.DIESEL).copy(carId = 2),
            fill(5, 13, 40.0, 1.5, null, FuelGrade.MID_GRADE).copy(deletedAt = 1),
        )
        assertEquals(FuelGrade.PREMIUM, FuelGrade.lastFor(1, fills))
        assertEquals(FuelGrade.DIESEL, FuelGrade.lastFor(2, fills))
        assertNull(FuelGrade.lastFor(3, fills))
    }
}
