package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FuelSplitTest {

    @Test
    fun driveCostIsKmAtRealConsumptionAndLastPrice() {
        // 42 km at 8.0 L/100km = 3.36 L, at $1.60 = $5.376.
        assertEquals(5.376, FuelSplit.driveCost(42_000.0, 8.0, 1.60), 1e-9)
    }

    @Test
    fun sharesRoundUpToTheCent() {
        assertEquals(2.80, FuelSplit.share(8.40, 3), 1e-9)
        assertEquals(3.34, FuelSplit.share(10.0, 3), 1e-9)
        assertEquals(2.69, FuelSplit.share(5.376, 2), 1e-9)
        assertEquals(5.0, FuelSplit.share(5.0, 1), 1e-9)
    }

    @Test
    fun messageSaysTheDriveTheTotalAndEachShare() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val text = FuelSplit.message(42_000.0, 8.40, 3) { String.format(Locale.US, "$%.2f", it) }
            assertEquals("Our 42 km drive used about $8.40 of fuel. Split 3 ways, that's $2.80 each.", text)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
