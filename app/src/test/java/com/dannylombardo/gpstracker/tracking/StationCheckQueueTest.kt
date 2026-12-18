package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationCheckQueueTest {

    private val day = 24 * 60 * 60_000L
    private val now = 100 * day

    private fun stop(lat: Double = 45.0, end: Boolean = true, time: Long = now) = Stop(lat, -75.0, time, end)

    private fun entry(tripId: Long?, queuedAt: Long, vararg stops: Stop = arrayOf(stop())) =
        PendingStationCheck(tripId, stops.toList(), queuedAt)

    @Test
    fun addsADriveToTheEnd() {
        val queue = StationCheckQueue.add(listOf(entry(1, now - 10)), entry(2, now), now)
        assertEquals(listOf(1L, 2L), queue.map { it.tripId })
    }

    @Test
    fun aDriveAlreadyWaitingIsReplacedNotDoubled() {
        val queue = StationCheckQueue.add(listOf(entry(1, now - 10)), entry(1, now, stop(46.0)), now)
        assertEquals(1, queue.size)
        assertEquals(46.0, queue.single().stops.single().latitude, 0.0)
    }

    @Test
    fun shortHopsWithoutATripAreAllKept() {
        val queue = StationCheckQueue.add(listOf(entry(null, now - 10)), entry(null, now), now)
        assertEquals(2, queue.size)
    }

    @Test
    fun aDriveWithNoStopsIsNotQueued() {
        val queue = StationCheckQueue.add(emptyList(), PendingStationCheck(1, emptyList(), now), now)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun keepsOnlyTheNewestTwenty() {
        var queue = emptyList<PendingStationCheck>()
        for (i in 1..25) queue = StationCheckQueue.add(queue, entry(i.toLong(), now - 1_000 + i), now)
        assertEquals(StationCheckQueue.MAX_ENTRIES, queue.size)
        assertEquals((6L..25L).toList(), queue.map { it.tripId })
    }

    @Test
    fun dropsEntriesOlderThanAWeek() {
        val queue = listOf(
            entry(1, now - 8 * day),
            entry(2, now - 7 * day),
            entry(3, now - day),
        )
        assertEquals(listOf(2L, 3L), StationCheckQueue.prune(queue, now).map { it.tripId })
    }

    @Test
    fun pruneSortsOldestFirst() {
        val queue = listOf(entry(2, now - 5), entry(1, now - 50))
        assertEquals(listOf(1L, 2L), StationCheckQueue.prune(queue, now).map { it.tripId })
    }

    @Test
    fun roundTripsThroughJson() {
        val queue = listOf(
            entry(7, now - 100, stop(45.1, end = false, time = now - 500), stop(45.2, end = true, time = now - 200)),
            entry(null, now - 50),
        )
        val back = StationCheckQueue.decode(StationCheckQueue.encode(queue))
        assertEquals(queue, back)
        assertNull(back[1].tripId)
    }

    @Test
    fun unreadableStorageGivesAnEmptyList() {
        assertTrue(StationCheckQueue.decode(null).isEmpty())
        assertTrue(StationCheckQueue.decode("").isEmpty())
        assertTrue(StationCheckQueue.decode("not json").isEmpty())
    }

    @Test
    fun aBrokenEntryIsSkippedButTheRestSurvive() {
        val good = StationCheckQueue.encode(listOf(entry(3, now)))
        val mixed = "[{\"queuedAt\": 5}, " + good.removePrefix("[")
        assertEquals(listOf(3L), StationCheckQueue.decode(mixed).map { it.tripId })
    }

    @Test
    fun resolvesEachDriveAgainstOneSetOfStations() {
        val metersPerDegreeLat = 111_195.0
        val atStation = entry(1, now, stop(45.0))
        val elsewhere = entry(2, now, stop(46.0))
        val stations = listOf(GasStation("Shell", 45.0 + 30 / metersPerDegreeLat, -75.0))
        val allStops = StationCheckQueue.allStops(listOf(atStation, elsewhere))
        assertEquals(2, allStops.size)
        val resolved = StationCheckQueue.resolve(listOf(atStation, elsewhere), stations)
        assertEquals("Shell", resolved[0].second?.station?.name)
        assertNull(resolved[1].second)
    }

    @Test
    fun aFillUpLoggedAroundTheStopCountsAsAlreadyLogged() {
        val stopTime = now
        assertTrue(StationCheckQueue.isAlreadyLogged(stopTime, listOf(now + 60 * 60_000L)))
        assertFalse(StationCheckQueue.isAlreadyLogged(stopTime, listOf(now - 5 * 60 * 60_000L)))
        assertFalse(StationCheckQueue.isAlreadyLogged(stopTime, emptyList()))
    }

    @Test
    fun triesTheMainServerThenTheMirror() {
        assertEquals(
            listOf("https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"),
            GasStations.endpoints,
        )
    }
}
