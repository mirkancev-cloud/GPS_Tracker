package com.dannylombardo.gpstracker.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DtcAndHistoryTest {
    // Unit tests run from the app module's folder.
    private val english = DtcMeanings.parseTable(File("src/main/res/raw/obd_codes.tsv").readText())
    private val french = DtcMeanings.parseTable(File("src/main/res/raw-fr/obd_codes.tsv").readText())

    @Test
    fun theTwoTablesCoverTheSameCodes() {
        assertTrue(english.size > 100)
        assertEquals(english.keys, french.keys)
        assertTrue(english.keys.all { it.startsWith("P0") })
        // No French line left in English.
        assertTrue(english.none { (code, text) -> french[code] == text })
    }

    @Test
    fun listedCodesHaveAPlainMeaning() {
        assertEquals("Misfire, cylinder 1", DtcMeanings.meaning("P0301", english).text)
        assertEquals("Raté d'allumage, cylindre 1", DtcMeanings.meaning("p0301", french).text)
        assertEquals(DtcMeanings.Kind.LISTED, DtcMeanings.meaning("P0420", english).kind)
    }

    @Test
    fun unlistedCodesAreOnlyPlacedInAFamily() {
        fun kind(code: String) = DtcMeanings.meaning(code, english).also { assertNull(it.text) }.kind
        assertEquals(DtcMeanings.Kind.FUEL_AND_AIR, kind("P0199"))
        assertEquals(DtcMeanings.Kind.IGNITION, kind("P0399"))
        assertEquals(DtcMeanings.Kind.EMISSIONS, kind("P0499"))
        assertEquals(DtcMeanings.Kind.SPEED_AND_IDLE, kind("P0599"))
        assertEquals(DtcMeanings.Kind.COMPUTER, kind("P0699"))
        assertEquals(DtcMeanings.Kind.TRANSMISSION, kind("P0899"))
        assertEquals(DtcMeanings.Kind.GENERIC_OTHER, kind("P2A00"))
        assertEquals(DtcMeanings.Kind.MANUFACTURER, kind("P1234"))
        assertEquals(DtcMeanings.Kind.MANUFACTURER, kind("P3100"))
        assertEquals(DtcMeanings.Kind.BODY, kind("B1102"))
        assertEquals(DtcMeanings.Kind.CHASSIS, kind("C0035"))
        assertEquals(DtcMeanings.Kind.NETWORK, kind("U0100"))
        assertEquals(DtcMeanings.Kind.UNKNOWN, kind("hello"))
    }

    @Test
    fun brokenTableLinesAreSkipped() {
        val table = DtcMeanings.parseTable("P0301\tMisfire\nnot a line\nP03\tshort\nP0302\t\n\nP0303\tThird")
        assertEquals(setOf("P0301", "P0303"), table.keys)
    }

    private fun reading(car: Long, time: Long, stored: List<String> = emptyList(), pending: List<String> = emptyList(), mil: Boolean? = stored.isNotEmpty()) =
        ObdReading(car, time, mil, stored, pending)

    @Test
    fun historyIsKeptPerCarNewestFirstAndTrimmed() {
        var history = emptyList<ObdReading>()
        for (i in 1..60L) history = ObdHistory.add(history, reading(1, i))
        history = ObdHistory.add(history, reading(2, 5, listOf("P0420")))
        assertEquals(ObdHistory.MAX_PER_CAR, ObdHistory.forCar(history, 1).size)
        assertEquals(60L, ObdHistory.forCar(history, 1).first().timeMillis)
        assertEquals(11L, ObdHistory.forCar(history, 1).last().timeMillis)
        assertEquals(listOf("P0420"), ObdHistory.forCar(history, 2).single().stored)
    }

    @Test
    fun spotsCodesThatAreNewSinceLastTime() {
        val before = reading(1, 1, stored = listOf("P0420"), pending = listOf("P0171"))
        val now = reading(1, 2, stored = listOf("P0420", "P0171"), pending = listOf("P0301"))
        assertEquals(listOf("P0301"), ObdHistory.newSince(before, now))
        assertEquals(listOf("P0420", "P0171", "P0301"), ObdHistory.newSince(null, now))
    }

    @Test
    fun historyRoundTripsAndSurvivesDamage() {
        val history = listOf(reading(1, 20, listOf("P0301"), listOf("U0100")), reading(2, 10, mil = null))
        assertEquals(history, ObdHistory.decode(ObdHistory.encode(history)))
        assertTrue(ObdHistory.decode("garbage").isEmpty())
        assertTrue(ObdHistory.decode(null).isEmpty())
        // A code that isn't a code is dropped rather than shown.
        assertEquals(listOf("P0301"), ObdHistory.decode("""[{"car":1,"time":1,"stored":["P0301","<b>x</b>"],"pending":[]}]""").single().stored)
    }
}
