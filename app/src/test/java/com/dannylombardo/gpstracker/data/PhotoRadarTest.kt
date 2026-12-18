package com.dannylombardo.gpstracker.data

import com.dannylombardo.gpstracker.data.PhotoRadar.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoRadarTest {

    // The shape of the ministry's radars_photos layer as served in December 2026, cut down.
    private val sample = """
        {"type":"FeatureCollection","numberMatched":6,"name":"radars_photos","features":[
        {"type":"Feature","properties":{"region":"Montréal","municipalite":"Montréal","arrondissement":"CDN-NDG","description":"Chemin McDougall en direction est","typeAppareil":"Radar photo fixe","urlImage":"x","dateDebutService":"2011-11-01T00:00:00","dateFinService":""},"geometry":{"type":"Point","coordinates":[-73.595,45.49459]}},
        {"type":"Feature","properties":{"municipalite":"Laval","description":"Boul. des Laurentides / Saint-Martin","typeAppareil":"Appareil de surveillance au feu rouge","dateFinService":""},"geometry":{"type":"Point","coordinates":[-73.70,45.57]}},
        {"type":"Feature","properties":{"municipalite":"Québec","description":"Both","typeAppareil":"Radar photo fixe et surveillance au feu rouge","dateFinService":""},"geometry":{"type":"Point","coordinates":[-71.25,46.80]}},
        {"type":"Feature","properties":{"municipalite":"Laval","description":"Zone mobile","typeAppareil":"Radar photo mobile","dateFinService":""},"geometry":{"type":"Point","coordinates":[-73.71,45.58]}},
        {"type":"Feature","properties":{"municipalite":"Gatineau","description":"Retiré","typeAppareil":"Radar photo fixe","dateFinService":"2020-06-30T00:00:00"},"geometry":{"type":"Point","coordinates":[-75.7,45.45]}},
        {"type":"Feature","properties":{"typeAppareil":"Radar photo fixe"},"geometry":null}
        ]}
    """.trimIndent()

    private val sites = PhotoRadar.parse(sample, "2026-12-18")!!

    @Test
    fun keepsFixedAndRedLightSitesStillInService() {
        assertEquals(listOf(Kind.SPEED, Kind.RED_LIGHT, Kind.BOTH), sites.map { it.kind })
        val first = sites[0]
        assertEquals(45.49459, first.latitude, 1e-9)
        assertEquals(-73.595, first.longitude, 1e-9)
        assertEquals("Chemin McDougall en direction est", first.description)
        assertEquals("Montréal", first.municipality)
        // A site with an end date still ahead is kept.
        assertEquals(4, PhotoRadar.parse(sample, "2020-01-01")!!.size)
    }

    @Test
    fun notTheListGivesNull() {
        assertNull(PhotoRadar.parse("<html>blocked</html>", "2026-12-18"))
        assertNull(PhotoRadar.parse("{\"error\":1}", "2026-12-18"))
        assertEquals(0, PhotoRadar.parse("{\"features\":[]}", "2026-12-18")!!.size)
    }

    @Test
    fun findsTheSitesADriveWentPast() {
        // Straight up boul. des Laurentides, passing about 40 m from the Laval site.
        val route = (0..20).map { (45.56 + it * 0.001) to -73.7005 }
        assertEquals(listOf("Laval"), PhotoRadar.onRoute(sites, route).map { it.municipality })
        // A parallel street 400 m east misses it.
        assertTrue(PhotoRadar.onRoute(sites, route.map { it.first to -73.695 }).isEmpty())
        assertTrue(PhotoRadar.onRoute(sites, emptyList()).isEmpty())
    }

    @Test
    fun warnsOncePerSiteWhileMoving() {
        val laval = sites[1]
        val now = 1_000_000_000_000L
        // About 450 m south of it at 50 km/h.
        val hit = PhotoRadar.toWarn(sites, 45.566, -73.70, 13.9, now, emptyMap())!!
        assertEquals(laval, hit.first)
        assertEquals(445.0, hit.second, 10.0)
        // Just warned: quiet. A quarter of an hour on: again.
        assertNull(PhotoRadar.toWarn(sites, 45.566, -73.70, 13.9, now + 60_000, mapOf(laval to now)))
        assertEquals(laval, PhotoRadar.toWarn(sites, 45.566, -73.70, 13.9, now + 16 * 60_000, mapOf(laval to now))!!.first)
        // Crawling in traffic, or a kilometre away: nothing.
        assertNull(PhotoRadar.toWarn(sites, 45.566, -73.70, 2.0, now, emptyMap()))
        assertNull(PhotoRadar.toWarn(sites, 45.56, -73.70, 13.9, now, emptyMap()))
        // No speed reading still warns: better than silence.
        assertEquals(laval, PhotoRadar.toWarn(sites, 45.566, -73.70, null, now, emptyMap())!!.first)
    }

    @Test
    fun fetchedAtMostWeeklyAndNeverCalledOfficial() {
        val t = 1_000_000_000_000L
        assertFalse(PhotoRadar.shouldFetch(t, t + 6 * 86_400_000L))
        assertTrue(PhotoRadar.shouldFetch(t, t + 7 * 86_400_000L))
        listOf(true, false).forEach { french ->
            val line = PhotoRadar.attribution(french)
            assertTrue("Données Québec (CC BY 4.0)" in line)
            assertFalse("offici" in line.lowercase())
        }
    }
}
