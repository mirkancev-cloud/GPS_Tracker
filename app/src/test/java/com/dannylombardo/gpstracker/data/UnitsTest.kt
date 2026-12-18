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
}
