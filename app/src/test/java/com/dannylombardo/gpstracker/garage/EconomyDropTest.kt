package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EconomyDropTest {

    private val zone = ZoneId.of("America/Toronto")
    private var nextId = 1L

    /** A full-tank reading of [litresPer100] that ended on the given day. */
    private fun reading(year: Int, month: Int, day: Int, litresPer100: Double): FuelEconomy.Interval {
        val end = LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()
        return FuelEconomy.Interval(nextId++, end - 86_400_000L, end, litres = litresPer100 * 5, distanceMeters = 500_000.0)
    }

    @Test
    fun alertsWhenTheLastTwoTanksAreWorseThanTheSameSeason() {
        val alert = EconomyDrop.check(
            listOf(
                reading(2025, 12, 5, 9.0),
                reading(2026, 1, 10, 9.2),
                reading(2026, 7, 1, 7.5),
                reading(2026, 8, 1, 7.6),
                reading(2026, 12, 1, 10.4),
                reading(2026, 12, 15, 10.6),
            ),
            zone,
        )
        assertNotNull(alert)
        assertTrue(alert!!.sameSeason)
        assertEquals(9.1, alert.usualLitresPer100Km, 1e-9)
        assertEquals(10.5, alert.recentLitresPer100Km, 1e-9)
        assertEquals(15, alert.percentWorse)
    }

    @Test
    fun winterThirstIsNotADropWhenLastWinterWasTheSame() {
        // 20% worse than summer, but normal for this car in winter.
        val alert = EconomyDrop.check(
            listOf(
                reading(2025, 12, 5, 9.0),
                reading(2026, 1, 10, 9.2),
                reading(2026, 7, 1, 7.5),
                reading(2026, 8, 1, 7.6),
                reading(2026, 12, 1, 9.3),
                reading(2026, 12, 15, 9.1),
            ),
            zone,
        )
        assertNull(alert)
    }

    @Test
    fun fallsBackToTheOverallMedianWithoutSeasonHistory() {
        val alert = EconomyDrop.check(
            listOf(
                reading(2026, 6, 1, 8.0),
                reading(2026, 7, 1, 8.2),
                reading(2026, 8, 1, 7.8),
                reading(2026, 9, 1, 9.0),
                reading(2026, 9, 20, 9.4),
            ),
            zone,
        )
        assertNotNull(alert)
        assertFalse(alert!!.sameSeason)
        assertEquals(8.0, alert.usualLitresPer100Km, 1e-9)
        assertEquals(5L, alert.latestFuelUpId)
    }

    @Test
    fun oneBadTankIsNotEnough() {
        val readings = listOf(
            reading(2026, 6, 1, 8.0),
            reading(2026, 7, 1, 8.2),
            reading(2026, 8, 1, 7.8),
            reading(2026, 9, 1, 8.1),
            reading(2026, 9, 20, 9.6),
        )
        assertNull(EconomyDrop.check(readings, zone))
    }

    @Test
    fun underTenPercentIsNotADrop() {
        val readings = listOf(
            reading(2026, 6, 1, 8.0),
            reading(2026, 7, 1, 8.0),
            reading(2026, 8, 1, 8.0),
            reading(2026, 9, 1, 8.7),
            reading(2026, 9, 20, 8.7),
        )
        assertNull(EconomyDrop.check(readings, zone))
    }

    @Test
    fun needsEnoughHistoryToKnowWhatIsUsual() {
        assertNull(EconomyDrop.check(emptyList(), zone))
        assertNull(EconomyDrop.check(listOf(reading(2026, 6, 1, 8.0), reading(2026, 7, 1, 12.0), reading(2026, 8, 1, 12.0)), zone))
    }

    @Test
    fun decemberAndJanuaryAreNeighbours() {
        assertEquals(1, EconomyDrop.monthsApart(12, 1))
        assertEquals(6, EconomyDrop.monthsApart(1, 7))
        assertEquals(0, EconomyDrop.monthsApart(3, 3))
        assertEquals(8.5, EconomyDrop.median(listOf(9.0, 7.0, 8.0, 10.0)), 1e-9)
    }
}
