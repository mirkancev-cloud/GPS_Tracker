package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelCheckTest {
    private val day = 86_400_000L

    private fun fill(id: Long, dayN: Int, litres: Double, full: Boolean = true, missed: Boolean = false) =
        FuelUp(id = id, time = dayN * day, litres = litres, pricePerLitre = 1.5, isFullTank = full, carId = 1, missedBefore = missed)

    /** 500 km driven the day after each of [days]. */
    private fun drives(vararg days: Int) = days.map { d ->
        Trip(id = d.toLong(), startTime = d * day + 3_600_000, endTime = d * day + 7_200_000, distanceMeters = 500_000.0, carId = 1)
    }

    @Test
    fun aTankFarBelowTheUsualIsFlagged() {
        // 40 L per 500 km is normal; fill 4 took only 20 L (a part fill logged as full).
        val fills = listOf(fill(1, 0, 40.0), fill(2, 2, 40.0), fill(3, 4, 41.0), fill(4, 6, 20.0), fill(5, 8, 39.0))
        val s = FuelCheck.suspects(FuelEconomy.summarise(fills, drives(0, 2, 4, 6)))
        assertEquals(setOf(4L), s.keys)
        assertEquals(FuelCheck.Kind.TOO_LOW, s.getValue(4).kind)
        assertEquals(4.0, s.getValue(4).litresPer100Km, 1e-9)
    }

    @Test
    fun aTankFarAboveTheUsualIsFlagged() {
        val fills = listOf(fill(1, 0, 40.0), fill(2, 2, 40.0), fill(3, 4, 60.0), fill(4, 6, 40.0))
        val s = FuelCheck.suspects(FuelEconomy.summarise(fills, drives(0, 2, 4)))
        assertEquals(FuelCheck.Kind.TOO_HIGH, s.getValue(3).kind)
    }

    @Test
    fun tooFewTanksOrOrdinarySwingsFlagNothing() {
        assertTrue(FuelCheck.suspects(FuelEconomy.summarise(listOf(fill(1, 0, 40.0), fill(2, 2, 20.0), fill(3, 4, 40.0)), drives(0, 2))).isEmpty())
        val fills = listOf(fill(1, 0, 40.0), fill(2, 2, 36.0), fill(3, 4, 44.0), fill(4, 6, 40.0))
        assertTrue(FuelCheck.suspects(FuelEconomy.summarise(fills, drives(0, 2, 4))).isEmpty())
    }

    @Test
    fun missedFillUpStartsTheCountAgain() {
        // Between fills 2 and 3 a fill-up went unlogged: 1000 km on what looks like 40 L.
        val fills = listOf(fill(1, 0, 40.0), fill(2, 2, 40.0), fill(3, 6, 40.0, missed = true), fill(4, 8, 40.0))
        val summary = FuelEconomy.summarise(fills, drives(0, 2, 4, 6))
        assertNull(summary.stats.getValue(3).interval)
        assertEquals(listOf(2L, 4L), summary.intervals.map { it.endFuelUpId })
        assertEquals(8.0, summary.averageLitresPer100Km!!, 1e-9)
    }

    @Test
    fun markingAPartFillFoldsItIntoTheNextTank() {
        val fills = listOf(fill(1, 0, 40.0), fill(2, 2, 20.0, full = false), fill(3, 4, 60.0))
        val summary = FuelEconomy.summarise(fills, drives(0, 2))
        assertEquals(8.0, summary.intervals.single().litresPer100Km!!, 1e-9)
    }
}
