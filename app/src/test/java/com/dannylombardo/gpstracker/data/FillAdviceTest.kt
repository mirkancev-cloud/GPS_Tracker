package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.FillAdvice.Level
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FillAdviceTest {

    private fun near(name: String, price: Double, meters: Double) =
        QuebecGasPrices.Nearby(QuebecGasPrices.Station(name, name, null, 45.5, -73.7, price, null, null), price, meters)

    private val day = 20_000L

    @Test
    fun typicalPriceIsTheMiddleOne() {
        assertEquals(1.60, FillAdvice.typicalPrice(listOf(near("a", 1.40, 1.0), near("b", 1.60, 2.0), near("c", 1.62, 3.0)))!!, 1e-9)
        assertEquals(1.61, FillAdvice.typicalPrice(listOf(near("b", 1.60, 2.0), near("c", 1.62, 3.0)))!!, 1e-9)
        assertNull(FillAdvice.typicalPrice(emptyList()))
    }

    @Test
    fun todayIsJudgedAgainstTheLastWeekOnly() {
        val history = mapOf(day - 1 to 1.60, day - 2 to 1.62, day - 3 to 1.64, day - 30 to 1.20, day to 1.99)
        assertEquals(Level.LOW, FillAdvice.standing(1.58, day, history)!!.level)
        assertEquals(Level.HIGH, FillAdvice.standing(1.66, day, history)!!.level)
        val usual = FillAdvice.standing(1.625, day, history)!!
        assertEquals(Level.TYPICAL, usual.level)
        // The month-old price and today's own entry aren't part of the comparison.
        assertEquals(1.60, usual.weekLow, 1e-9)
        assertEquals(1.64, usual.weekHigh, 1e-9)
        assertEquals(3, usual.basedOnDays)
        assertFalse(usual.fromOwnFillUps)
    }

    @Test
    fun withTooFewDaysYourOwnFillUpsStandInOrNothingIsSaid() {
        val thin = mapOf(day - 1 to 1.60)
        assertNull(FillAdvice.standing(1.50, day, thin))
        assertNull(FillAdvice.standing(1.50, day, thin, ownPrices = listOf(1.70, 1.72)))
        val fromOwn = FillAdvice.standing(1.50, day, thin, ownPrices = listOf(1.70, 1.72, 1.68))!!
        assertTrue(fromOwn.fromOwnFillUps)
        assertEquals(Level.LOW, fromOwn.level)
    }

    @Test
    fun aCheaperStationHasToBeatTheDetour() {
        val nearest = near("Corner", 1.70, 500.0)
        // 8 cents less, 2 km further: 40 L saves $3.20, the 5.2 km detour costs about 76 cents.
        val worth = near("Costco", 1.62, 2_500.0)
        // 1 cent less, 6 km further: not worth the drive.
        val notWorth = near("Far", 1.69, 6_500.0)
        val detour = FillAdvice.bestDetour(listOf(nearest, worth, notWorth), fillLitres = 40.0, litresPer100Km = 9.0)!!
        assertEquals("Costco", detour.station.station.title)
        assertEquals(8.0, detour.centsCheaper, 1e-6)
        assertEquals(5.2, detour.extraKm, 1e-6)
        assertEquals(3.20 - 5.2 / 100 * 9.0 * 1.62, detour.netSaving, 1e-6)
        assertNull(FillAdvice.bestDetour(listOf(nearest, notWorth)))
        // The nearest already being the cheapest: nothing to suggest.
        assertNull(FillAdvice.bestDetour(listOf(near("Corner", 1.60, 500.0), near("Other", 1.70, 900.0))))
        assertNull(FillAdvice.bestDetour(emptyList()))
    }

    @Test
    fun usualFillIsTheMiddleOfRecentOnes() {
        assertEquals(42.0, FillAdvice.usualFill(listOf(38.0, 42.0, 55.0)), 1e-9)
        assertEquals(40.0, FillAdvice.usualFill(emptyList()), 1e-9)
        // A splash of a few litres isn't a usual fill.
        assertEquals(40.0, FillAdvice.usualFill(listOf(3.0)), 1e-9)
    }

    @Test
    fun wordingIsAHintNeverAPromise() {
        val history = mapOf(day - 1 to 1.60, day - 2 to 1.62, day - 3 to 1.64)
        for (price in listOf(1.50, 1.62, 1.75)) {
            for (french in listOf(false, true)) {
                val text = FillAdvice.standingText(FillAdvice.standing(price, day, history)!!, french).lowercase()
                listOf("will ", "guaranteed", "definitely", "sera ", "certain", "official", "officiel").forEach { assertFalse("$it in: $text", it in text) }
            }
        }
        val low = FillAdvice.standingText(FillAdvice.standing(1.50, day, history)!!, french = false)
        assertTrue(low, low.startsWith("Today's price looks low") && "160.0–164.0¢" in low && "nobody knows tomorrow's price" in low)
        val detour = FillAdvice.bestDetour(listOf(near("Corner", 1.70, 500.0), near("Costco", 1.62, 2_500.0)), 40.0, 9.0)!!
        assertEquals(
            "Costco is posting 8.0¢ less than the nearest station: about $2.44 saved on 40 L, even counting roughly 5 km of extra driving.",
            FillAdvice.detourText(detour, 40.0, french = false),
        )
    }
}
