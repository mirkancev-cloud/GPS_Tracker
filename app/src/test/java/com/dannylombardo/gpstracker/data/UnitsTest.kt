package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class UnitsTest {

    @Test
    fun distanceAndSpeed() {
        assertEquals(100.0, Units.distance(100_000.0, UnitSystem.METRIC), 1e-9)
        assertEquals(62.137, Units.distance(100_000.0, UnitSystem.US), 0.001)
        assertEquals(62.137, Units.distance(100_000.0, UnitSystem.UK), 0.001)
        // 100 km/h is 27.78 m/s is 62 mph.
        assertEquals(100.0, Units.speed(100 / 3.6, UnitSystem.METRIC), 1e-6)
        assertEquals(62.137, Units.speed(100 / 3.6, UnitSystem.US), 0.001)
        assertEquals(160_934.4, Units.metersFrom(100.0, UnitSystem.US), 1e-6)
        assertEquals(100_000.0, Units.metersFrom(100.0, UnitSystem.METRIC), 1e-6)
    }

    @Test
    fun fuelEconomyFlipsToMilesPerGallon() {
        assertEquals(8.0, Units.consumption(8.0, UnitSystem.METRIC), 1e-9)
        // The well-known pair: 8 L/100km is 29.4 mpg US and 35.3 mpg UK.
        assertEquals(29.40, Units.consumption(8.0, UnitSystem.US), 0.01)
        assertEquals(35.31, Units.consumption(8.0, UnitSystem.UK), 0.01)
        // Thirstier car, fewer miles per gallon.
        assertTrue(Units.consumption(12.0, UnitSystem.US) < Units.consumption(8.0, UnitSystem.US))
        assertEquals(0.0, Units.consumption(0.0, UnitSystem.US), 1e-9)
    }

    @Test
    fun volumesPricesAndRunningCosts() {
        assertEquals(10.567, Units.volume(40.0, UnitSystem.US), 0.001)
        // The UK buys by the litre.
        assertEquals(40.0, Units.volume(40.0, UnitSystem.UK), 1e-9)
        assertEquals(3.785, Units.pricePerVolume(1.0, UnitSystem.US), 0.001)
        assertEquals(1.0, Units.pricePerVolume(1.0, UnitSystem.UK), 1e-9)
        assertEquals(0.1609, Units.costPerDistance(0.10, UnitSystem.UK), 0.0001)
        assertEquals(0.10, Units.costPerDistance(0.10, UnitSystem.METRIC), 1e-9)
    }

    @Test
    fun unitNames() {
        assertEquals(listOf("km", "km/h", "L/100km", "L"), UnitSystem.METRIC.let { listOf(Units.distanceUnit(it), Units.speedUnit(it), Units.consumptionUnit(it), Units.volumeUnit(it)) })
        assertEquals(listOf("mi", "mph", "mpg", "gal"), UnitSystem.US.let { listOf(Units.distanceUnit(it), Units.speedUnit(it), Units.consumptionUnit(it), Units.volumeUnit(it)) })
        assertEquals(listOf("mi", "mph", "mpg", "L"), UnitSystem.UK.let { listOf(Units.distanceUnit(it), Units.speedUnit(it), Units.consumptionUnit(it), Units.volumeUnit(it)) })
        assertEquals(UnitSystem.METRIC, UnitSystem.fromName("nonsense"))
        assertEquals(UnitSystem.UK, UnitSystem.fromName("UK"))
    }

    @Test
    fun moneyKeepsTheLocalesLayoutAndSwapsOnlyTheSign() {
        assertEquals("$12.50", Units.money(12.5, Locale.US, symbol = null))
        assertEquals("€12.50", Units.money(12.5, Locale.US, symbol = "€"))
        assertEquals("£1.679", Units.money(1.679, Locale.US, symbol = " £ ", maxDecimals = 3))
        // A blank symbol means the phone's own.
        assertEquals("$12.50", Units.money(12.5, Locale.US, symbol = "  "))
    }

    @Test
    fun whatIsTypedComesBackTheSameAfterBeingStoredInMetric() {
        for (system in UnitSystem.entries) {
            // A distance, a volume and a price typed in the picked units, saved, then shown for editing again.
            assertEquals(123.4, Units.distance(Units.metersFrom(123.4, system), system), 1e-9)
            assertEquals(10.567, Units.volume(Units.litresFrom(10.567, system), system), 1e-9)
            assertEquals(3.499, Units.pricePerVolume(Units.pricePerLitreFrom(3.499, system), system), 1e-9)
            assertEquals("3.499", Units.editable(Units.pricePerVolume(Units.pricePerLitreFrom(3.499, system), system)))
            assertEquals("45210", Units.editable(Units.distance(Units.metersFrom(45_210.0, system), system), 1))
        }
        // And the stored value really is metric.
        assertEquals(37.854, Units.litresFrom(10.0, UnitSystem.US), 0.001)
        assertEquals(0.9243, Units.pricePerLitreFrom(3.499, UnitSystem.US), 0.0001)
        assertEquals(10.0, Units.litresFrom(10.0, UnitSystem.UK), 1e-9)
        assertEquals("12.5", Units.editable(12.50, 1))
        assertEquals("40", Units.editable(40.0))
    }

    @Test
    fun notificationsAndReportsFollowThePickedUnits() {
        val before = Units.system
        try {
            Units.system = UnitSystem.US
            assertEquals("62.1 mi", Units.distanceText(100_000.0, Locale.US))
            assertEquals("Miles", Units.distanceName())
            assertEquals("Gallons", Units.volumeName())
            assertEquals("Last week: 194 mi, 12 drives", WeeklyDigest.text(week(312_000.0, 12), Locale.US))
            assertEquals("7.7 mi in 18 min, logged without you touching the phone. Tap to see the route.", FirstDriveMoment.text(12_400.0, 18 * 60_000L))
            Units.system = UnitSystem.METRIC
            assertEquals("100.0 km", Units.distanceText(100_000.0, Locale.US))
            assertEquals("1,235 km", Units.distanceText(1_234_600.0, Locale.US, decimals = 0))
            assertEquals("Last week: 312 km, 12 drives", WeeklyDigest.text(week(312_000.0, 12), Locale.US))
        } finally {
            Units.system = before
        }
    }

    private fun week(meters: Double, drives: Int): WeeklySummary {
        val zone = java.time.ZoneId.of("America/Toronto")
        val monday = java.time.LocalDate.of(2026, 12, 7)
        val start = monday.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val trips = (0 until drives).map { Trip(id = it + 1L, startTime = start + it * 3_600_000L, endTime = start + it * 3_600_000L + 600_000, distanceMeters = meters / drives, isMine = true) }
        return WeeklySummary.of(trips, monday, zone)
    }
}
