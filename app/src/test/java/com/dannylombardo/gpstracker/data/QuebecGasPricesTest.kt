package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.QuebecGasPrices.Freshness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class QuebecGasPricesTest {

    // The shape of the Régie's file as published in December 2026, cut down to four stations.
    private val sample = """
        {"type":"FeatureCollection",
         "metadata":{"generated_at":"2026-12-18T02:55:00.2515443Z","total_stations":4},
         "features":[
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-73.7000,45.5700]},
           "properties":{"Name":"9999-0001 Québec Inc.","brand":"Shell","Status":"En opération","Address":"1 boul. des Laurentides, Laval",
            "Prices":[{"GasType":"Régulier","Price":"159.4¢","IsAvailable":true},{"GasType":"Super","Price":"186.7¢","IsAvailable":true},{"GasType":"Diesel","Price":"241.6¢","IsAvailable":true}]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-73.7100,45.5750]},
           "properties":{"Name":"Dépanneur du Coin","brand":"","Status":"En opération","Address":"2 rue Test, Laval",
            "Prices":[{"GasType":"Régulier","Price":"155.9¢","IsAvailable":true},{"GasType":"Super","Price":null,"IsAvailable":false},{"GasType":"Diesel","Price":null,"IsAvailable":false}]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-71.2000,46.8000]},
           "properties":{"Name":"Loin","brand":"Ultramar","Status":"En opération","Address":"Québec",
            "Prices":[{"GasType":"Régulier","Price":"149.9¢","IsAvailable":true}]}},
          {"type":"Feature","geometry":{"type":"Point","coordinates":[-73.7050,45.5720]},
           "properties":{"Name":"Fermée","brand":"Esso","Status":"Fermé","Prices":[{"GasType":"Régulier","Price":"120.0¢","IsAvailable":true}]}},
          {"type":"Feature","geometry":null,"properties":{"Name":"No point"}}
         ]}
    """.trimIndent()

    private val feed = QuebecGasPrices.parse(sample)!!

    @Test
    fun readsStationsPricesAndTheFileTime() {
        assertEquals(Instant.parse("2026-12-18T02:55:00.2515443Z").toEpochMilli(), feed.generatedAt)
        // The closed station and the one without a point are left out.
        assertEquals(3, feed.stations.size)
        val shell = feed.stations[0]
        assertEquals("Shell", shell.title)
        assertEquals("1 boul. des Laurentides, Laval", shell.address)
        assertEquals(45.57, shell.latitude, 1e-9)
        assertEquals(-73.70, shell.longitude, 1e-9)
        assertEquals(1.594, shell.regular!!, 1e-9)
        assertEquals(1.867, shell.premium!!, 1e-9)
        assertEquals(2.416, shell.diesel!!, 1e-9)
        assertEquals(1.867, shell.price(FuelGrade.PREMIUM)!!, 1e-9)
        assertNull(shell.price(FuelGrade.MID_GRADE))
    }

    @Test
    fun unavailableFuelsHaveNoPriceAndBlankBrandFallsBackToTheName() {
        val corner = feed.stations[1]
        assertEquals("Dépanneur du Coin", corner.title)
        assertEquals(1.559, corner.regular!!, 1e-9)
        assertNull(corner.premium)
        assertNull(corner.diesel)
    }

    @Test
    fun putsUpWithOtherSpellingsOfTheSameFile() {
        val other = """
            {"generated_at":"2026-12-18T10:00:00Z","features":[
             {"geometry":{"coordinates":[-73.6,45.5]},"properties":{"name":"A","Brand":"Petro-Canada","address":"x","regular":1.629,"super":182.9,"diesel":"2,199 $"}},
             {"geometry":{"coordinates":["bad"]},"properties":{}},
             "junk"
            ]}
        """.trimIndent()
        val parsed = QuebecGasPrices.parse(other)!!
        assertEquals(Instant.parse("2026-12-18T10:00:00Z").toEpochMilli(), parsed.generatedAt)
        val station = parsed.stations.single()
        assertEquals("Petro-Canada", station.brand)
        assertEquals(1.629, station.regular!!, 1e-9)
        assertEquals(1.829, station.premium!!, 1e-9)
        assertEquals(2.199, station.diesel!!, 1e-9)
    }

    @Test
    fun somethingThatIsNotTheFileGivesNull() {
        assertNull(QuebecGasPrices.parse("<html>Access denied</html>"))
        assertNull(QuebecGasPrices.parse("{\"error\":\"nope\"}"))
        assertEquals(0, QuebecGasPrices.parse("{\"features\":[]}")!!.stations.size)
        assertNull(QuebecGasPrices.parse("{\"features\":[]}")!!.generatedAt)
    }

    @Test
    fun priceReadingDropsNonsense() {
        assertEquals(1.594, QuebecGasPrices.price("159.4¢")!!, 1e-9)
        assertEquals(1.594, QuebecGasPrices.price(159.4)!!, 1e-9)
        assertEquals(1.594, QuebecGasPrices.price("1.594")!!, 1e-9)
        assertNull(QuebecGasPrices.price("N/D"))
        assertNull(QuebecGasPrices.price(null))
        assertNull(QuebecGasPrices.price("0.0¢"))
        assertNull(QuebecGasPrices.price(9999))
    }

    @Test
    fun nearbyIsCheapestFirstForTheGradeWithinRange() {
        val regular = QuebecGasPrices.nearby(feed.stations, 45.57, -73.70, FuelGrade.REGULAR)
        // The Quebec City station is cheaper but 200 km away.
        assertEquals(listOf("Dépanneur du Coin", "Shell"), regular.map { it.station.title })
        assertEquals(0.0, regular[1].meters, 1.0)
        assertTrue(regular[0].meters in 800.0..1100.0)
        // Only stations that sell the grade.
        assertEquals(listOf("Shell"), QuebecGasPrices.nearby(feed.stations, 45.57, -73.70, FuelGrade.DIESEL).map { it.station.title })
        assertEquals(emptyList<Any>(), QuebecGasPrices.nearby(feed.stations, 45.57, -73.70, FuelGrade.MID_GRADE))
    }

    @Test
    fun matchesAFillUpToTheStationItWasAt() {
        // About 60 m north of the Shell.
        assertEquals("Shell", QuebecGasPrices.stationAt(feed.stations, 45.57054, -73.70)?.title)
        // 400 m away: nobody's forecourt.
        assertNull(QuebecGasPrices.stationAt(feed.stations, 45.5736, -73.70))
    }

    @Test
    fun freshnessGreysAfterThreeHoursAndHidesAfterADay() {
        val made = 1_000_000_000_000L
        val hour = 3_600_000L
        assertEquals(Freshness.FRESH, QuebecGasPrices.freshness(made, made + 2 * hour))
        assertEquals(Freshness.STALE, QuebecGasPrices.freshness(made, made + 4 * hour))
        assertEquals(Freshness.HIDDEN, QuebecGasPrices.freshness(made, made + 25 * hour))
        assertEquals(Freshness.HIDDEN, QuebecGasPrices.freshness(null, made))
    }

    @Test
    fun asksAtMostOnceAnHour() {
        val t = 1_000_000_000_000L
        assertTrue(QuebecGasPrices.shouldFetch(0, t))
        assertFalse(QuebecGasPrices.shouldFetch(t, t + 59 * 60_000L))
        assertTrue(QuebecGasPrices.shouldFetch(t, t + 60 * 60_000L))
        // A clock set backwards mustn't lock it out for good.
        assertTrue(QuebecGasPrices.shouldFetch(t, t - 1))
    }

    @Test
    fun attributionNeverSaysOfficial() {
        listOf(true, false).forEach { french ->
            val line = QuebecGasPrices.attribution(french)
            assertTrue("regieessencequebec.ca" in line)
            assertFalse("offici" in line.lowercase())
        }
        assertTrue(QuebecGasPrices.attribution(true).startsWith("Prix : Régie de l'énergie"))
        assertTrue(QuebecGasPrices.attribution(false).startsWith("Prices: Régie de l'énergie"))
    }
}
