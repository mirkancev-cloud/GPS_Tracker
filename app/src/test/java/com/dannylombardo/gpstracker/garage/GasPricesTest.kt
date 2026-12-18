package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.FuelUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class GasPricesTest {
    private val zone = ZoneId.of("America/Toronto")

    private fun at(month: Int, day: Int, hour: Int = 12, year: Int = 2026) =
        LocalDateTime.of(year, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private var nextId = 1L

    private fun fill(time: Long, litres: Double, price: Double, station: String? = null, deletedAt: Long? = null) =
        FuelUp(id = nextId++, time = time, litres = litres, pricePerLitre = price, stationName = station, deletedAt = deletedAt)

    @Test
    fun monthlyAveragesAreLitreWeighted() {
        val s = GasPrices.of(
            listOf(
                fill(at(10, 3), 40.0, 1.50),
                fill(at(10, 20), 10.0, 2.00),
                fill(at(11, 5), 30.0, 1.60),
            ),
            zone,
        )!!
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), s.months.map { it.month })
        val october = s.months.first()
        assertEquals((40 * 1.50 + 10 * 2.00) / 50, october.averagePrice, 1e-9)
        assertEquals(1.50, october.lowestPrice, 1e-9)
        assertEquals(2.00, october.highestPrice, 1e-9)
        assertEquals(2, october.fillUps)
        assertEquals(50.0, october.litres, 1e-9)
        assertEquals(1.60, s.months.last().averagePrice, 1e-9)
        assertEquals(1.60 - october.averagePrice, s.changeFromPreviousMonth!!, 1e-9)
        assertEquals((60.0 + 20.0 + 48.0) / 80, s.overallAverage, 1e-9)
    }

    @Test
    fun monthFollowsLocalTime() {
        // 9 PM on October 31 in Toronto is already November in UTC; it's an October fill-up.
        val s = GasPrices.of(listOf(fill(at(10, 31, 21), 40.0, 1.5)), zone)!!
        assertEquals(YearMonth.of(2026, 10), s.latest!!.month)
        assertNull(s.changeFromPreviousMonth)
    }

    @Test
    fun keepsOnlyTheLatestTwelveMonths() {
        val fills = (1..14).map { i ->
            val month = YearMonth.of(2025, 11).plusMonths(i.toLong())
            fill(LocalDateTime.of(month.year, month.month, 10, 12, 0).atZone(zone).toInstant().toEpochMilli(), 40.0, 1.0 + i / 100.0)
        }
        val s = GasPrices.of(fills, zone)!!
        assertEquals(GasPrices.MONTHS, s.months.size)
        assertEquals(YearMonth.of(2027, 1), s.months.last().month)
        assertEquals(YearMonth.of(2026, 2), s.months.first().month)
    }

    @Test
    fun cheapestStationComparesNamedStationsIgnoringCaseAndSpaces() {
        val s = GasPrices.of(
            listOf(
                fill(at(10, 1), 40.0, 1.55, "Shell Vimont"),
                fill(at(10, 8), 40.0, 1.45, "Costco Laval"),
                fill(at(10, 15), 40.0, 1.47, "costco laval "),
                fill(at(10, 22), 40.0, 1.40), // no station name: in the averages, not the stations
            ),
            zone,
        )!!
        assertEquals(2, s.stationsCompared)
        val cheapest = s.cheapestStation!!
        assertEquals("costco laval", cheapest.name.lowercase())
        assertEquals("costco laval", cheapest.name) // the latest spelling, trimmed
        assertEquals(1.46, cheapest.averagePrice, 1e-9)
        assertEquals(2, cheapest.visits)
        assertEquals((1.55 + 1.45 + 1.47 + 1.40) / 4 - 1.46, s.cheapestStationSaving!!, 1e-9)
    }

    @Test
    fun noCheapestStationWithoutTwoNamedStations() {
        val oneStation = GasPrices.of(listOf(fill(at(10, 1), 40.0, 1.5, "Esso"), fill(at(10, 9), 40.0, 1.4, "Esso")), zone)!!
        assertNull(oneStation.cheapestStation)
        assertEquals(1, oneStation.stationsCompared)
        val noNames = GasPrices.of(listOf(fill(at(10, 1), 40.0, 1.5), fill(at(10, 9), 40.0, 1.4, "  ")), zone)!!
        assertNull(noNames.cheapestStation)
        assertNull(noNames.cheapestStationSaving)
        assertEquals(0, noNames.stationsCompared)
    }

    @Test
    fun stationTieGoesToTheOneYouUseMore() {
        val s = GasPrices.of(
            listOf(fill(at(10, 1), 40.0, 1.5, "Ultramar"), fill(at(10, 2), 40.0, 1.5, "Petro-Canada"), fill(at(10, 3), 40.0, 1.5, "Petro-Canada")),
            zone,
        )!!
        assertEquals("Petro-Canada", s.cheapestStation!!.name)
    }

    @Test
    fun deletedAndUnpricedFillUpsAreLeftOut() {
        val s = GasPrices.of(
            listOf(
                fill(at(10, 1), 40.0, 1.5),
                fill(at(10, 2), 40.0, 9.9, deletedAt = 1L),
                fill(at(10, 3), 40.0, 0.0),
                fill(at(10, 4), 0.0, 1.9),
            ),
            zone,
        )!!
        assertEquals(1, s.latest!!.fillUps)
        assertEquals(1.5, s.overallAverage, 1e-9)
    }

    @Test
    fun nothingUsableIsNull() {
        assertNull(GasPrices.of(emptyList(), zone))
        assertNull(GasPrices.of(listOf(fill(at(10, 1), 40.0, 1.5, deletedAt = 1L)), zone))
    }
}
