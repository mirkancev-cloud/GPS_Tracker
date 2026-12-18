package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.PumpReading.Field
import com.dannylombardo.gpstracker.data.PumpReading.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PumpReadingTest {

    private fun assertReads(
        reading: PumpReading.Reading,
        litres: Double?,
        total: Double?,
        price: Double?,
        confident: Boolean = true,
    ) {
        fun same(expected: Double?, actual: Double?, what: String) {
            if (expected == null) assertNull("$what in $reading", actual) else assertEquals("$what in $reading", expected, actual!!, 1e-9)
        }
        same(litres, reading.litres, "litres")
        same(total, reading.total, "total")
        same(price, reading.pricePerLitre, "price")
        assertEquals("confident in $reading", confident, reading.confident)
    }

    @Test
    fun englishLabelsOnEachLine() {
        val r = PumpReading.read(listOf("PUMP 3", "SALE $ 75.03", "LITRES 47.123", "PRICE/L 159.2 ¢"))
        assertReads(r, 47.123, 75.03, 1.592)
        assertNull(r.derived)
    }

    @Test
    fun frenchWithDecimalCommas() {
        val r = PumpReading.read(listOf("POMPE 5", "VENTE 62,45 $", "LITRES 39,281", "PRIX/L 158,9 ¢"))
        assertReads(r, 39.281, 62.45, 1.589)
    }

    @Test
    fun bilingualLabelsAboveTheDigits() {
        val r = PumpReading.read(listOf("VENTE / SALE", "$ 75.03", "LITRES", "47.123", "PRIX/L ¢", "159.2"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun labelsBelowTheDigits() {
        val r = PumpReading.read(listOf("75.03", "SALE", "47.123", "LITRES", "159.2", "¢/L"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun strayNumbersAroundStackedLabels() {
        // A bare pump number at the top and the grade button's "87" at the bottom.
        val r = PumpReading.read(listOf("03", "VENTE/SALE", "$ 31.98", "LITRES", "20.000", "PRIX/L", "159.9", "87"))
        assertReads(r, 20.0, 31.98, 1.599)
    }

    @Test
    fun dollarsPerLitre() {
        val r = PumpReading.read(listOf("SALE 48.20", "LITRES 30.125", "$/L 1.600"))
        assertReads(r, 30.125, 48.20, 1.600)
    }

    @Test
    fun missingDecimalPointInLitres() {
        val r = PumpReading.read(listOf("SALE $ 75.03", "LITRES 47123", "PRICE ¢/L 159.2"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun everyDecimalPointMissing() {
        val r = PumpReading.read(listOf("VENTE 7503", "LITRES 47123", "PRIX 1592"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun ignoresPumpNumberOctaneAndClock() {
        val r = PumpReading.read(
            listOf("POMPE/PUMP 7", "87 OCTANE ORDINAIRE", "14:32", "VENTE/SALE $ 40.00", "LITRES 24.876", "PRIX/L ¢ 160.8"),
        )
        assertReads(r, 24.876, 40.00, 1.608)
    }

    @Test
    fun dollarSignOnlyOnTheTotal() {
        val r = PumpReading.read(listOf("$ 75.03", "47.123", "159.2"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun unitsAfterTheNumbersFrenchStyle() {
        val r = PumpReading.read(listOf("75,03 $", "47,123 L", "159,2 ¢/L"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun everythingOnOneLine() {
        val r = PumpReading.read(listOf("VENTE/SALE \$75.03 LITRES 47.123", "PRIX/PRICE 159.2¢/L"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun ocrLettersInsideDigits() {
        val r = PumpReading.read(listOf("VENTE 75,O3 $", "LITRES 47.l23", "PRIX 159,2"))
        assertReads(r, 47.123, 75.03, 1.592)
    }

    @Test
    fun gradeAndItsPriceOnTheSameLineDontConfuseIt() {
        val r = PumpReading.read(listOf("REGULAR 87  159.9", "VENTE $ 31.98", "LITRES 20.000"))
        assertReads(r, 20.0, 31.98, 1.599)
    }

    @Test
    fun boxesJoinLabelsWithTheDigitsBesideThem() {
        // Shuffled, as OCR blocks often are: each label sits left of its digits.
        val lines = listOf(
            TextLine("47.123", 200f, 98f, 330f, 132f),
            TextLine("¢/L", 10f, 165f, 60f, 185f),
            TextLine("SALE $", 10f, 45f, 80f, 65f),
            TextLine("159.2", 200f, 158f, 330f, 192f),
            TextLine("LITRES", 10f, 105f, 90f, 125f),
            TextLine("75.03", 200f, 38f, 330f, 72f),
        )
        assertReads(PumpReading.readLines(lines), 47.123, 75.03, 1.592)
    }

    @Test
    fun priceWorkedOutWhenItIsMissing() {
        val r = PumpReading.read(listOf("SALE $ 52.10", "LITRES 33.400"))
        assertReads(r, 33.4, 52.10, 1.560, confident = false)
        assertEquals(Field.PRICE, r.derived)
    }

    @Test
    fun litresWorkedOutWhenTheyAreMissing() {
        val r = PumpReading.read(listOf("TOTAL $ 60.00", "PRICE/L 1.499"))
        assertReads(r, 40.027, 60.00, 1.499, confident = false)
        assertEquals(Field.LITRES, r.derived)
    }

    @Test
    fun numbersThatDontAgreeAreNotTrusted() {
        // 41.123 is a misread 47.123: nothing multiplies out, so the price is worked out instead.
        val r = PumpReading.read(listOf("SALE $ 75.03", "LITRES 41.123", "PRIX/L 159.2"))
        assertFalse(r.confident)
        assertEquals(Field.PRICE, r.derived)
        assertEquals(41.123, r.litres!!, 1e-9)
        assertEquals(75.03, r.total!!, 1e-9)
        assertTrue(abs(r.litres!! * r.pricePerLitre!! - r.total!!) < 0.05)
    }

    @Test
    fun nothingUsefulReadsAsNothing() {
        assertTrue(PumpReading.read(listOf("THANK YOU", "MERCI", "POMPE 4")).isEmpty)
        assertTrue(PumpReading.read(emptyList()).isEmpty)
        // Numbers, but none of them makes sense as a fill-up.
        assertTrue(PumpReading.read(listOf("2026-12-17", "0.5", "9999")).isEmpty)
    }

    @Test
    fun aLoneUnlabelledNumberIsNotGuessedAt() {
        assertTrue(PumpReading.read(listOf("47.123")).isEmpty)
    }

    @Test
    fun aSingleLabelledValueIsPassedOnUnconfirmed() {
        val r = PumpReading.read(listOf("LITRES 38.502"))
        assertReads(r, 38.502, null, null, confident = false)
    }
}
