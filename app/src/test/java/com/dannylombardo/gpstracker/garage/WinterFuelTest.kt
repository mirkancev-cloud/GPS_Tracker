package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelEconomy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WinterFuelTest {
    private val zone = ZoneId.of("America/Toronto")
    private var nextId = 1L

    /** A tank that lasted [days] and [km], ending on the given day, at [litresPer100]. */
    private fun tank(year: Int, month: Int, day: Int, litresPer100: Double, km: Double = 500.0, days: Long = 10): FuelEconomy.Interval {
        val end = LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()
        return FuelEconomy.Interval(nextId++, end - days * 86_400_000L, end, litres = litresPer100 * km / 100, distanceMeters = km * 1000)
    }

    @Test
    fun comparesWinterWithSummerInLitresAndDollars() {
        val penalty = WinterFuel.penalty(
            listOf(
                tank(2026, 1, 15, 10.0),
                tank(2026, 2, 15, 10.0),
                tank(2026, 7, 15, 8.0),
                tank(2026, 8, 15, 8.0),
                tank(2026, 10, 15, 20.0),
            ),
            pricePerLitre = 1.60,
            zone = zone,
        )
        assertNotNull(penalty)
        assertEquals(10.0, penalty!!.winterLitresPer100Km, 1e-9)
        assertEquals(8.0, penalty.summerLitresPer100Km, 1e-9)
        assertEquals(25, penalty.percentMore)
        // 1,000 km in 20 days is 1,522 km a month; 2 L/100km more is 30.44 L, about $48.70.
        assertEquals(1_522.0, penalty.winterKmPerMonth, 0.5)
        assertEquals(30.44, penalty.extraLitresPerMonth, 0.01)
        assertEquals(48.70, penalty.extraCostPerMonth!!, 0.02)
    }

    @Test
    fun longTanksCountForMoreThanShortOnes() {
        val penalty = WinterFuel.penalty(
            listOf(
                tank(2026, 1, 15, 12.0, km = 100.0),
                tank(2026, 2, 15, 9.0, km = 900.0),
                tank(2026, 7, 15, 8.0),
                tank(2026, 8, 15, 8.0),
            ),
            pricePerLitre = null,
            zone = zone,
        )!!
        assertEquals(9.3, penalty.winterLitresPer100Km, 1e-9)
        assertNull(penalty.extraCostPerMonth)
    }

    @Test
    fun needsTwoFullTanksInEachSeason() {
        assertNull(WinterFuel.penalty(listOf(tank(2026, 1, 15, 10.0), tank(2026, 2, 15, 10.0), tank(2026, 7, 15, 8.0)), 1.6, zone))
        assertNull(WinterFuel.penalty(listOf(tank(2026, 4, 15, 10.0), tank(2026, 5, 15, 10.0), tank(2026, 7, 15, 8.0), tank(2026, 8, 15, 8.0)), 1.6, zone))
        assertNull(WinterFuel.penalty(emptyList(), 1.6, zone))
    }
}
