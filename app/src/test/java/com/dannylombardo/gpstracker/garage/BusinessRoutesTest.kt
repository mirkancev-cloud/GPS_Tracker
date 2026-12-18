package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.TripPurpose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessRoutesTest {

    private val metersPerDegreeLat = 111_195.0
    private var nextId = 1L

    // Home at the origin, a client 10 km north, a shop 10 km south.
    private fun leg(fromNorth: Double, toNorth: Double, purpose: TripPurpose?, note: String? = null) =
        BusinessRoutes.Leg(nextId++, 45.0 + fromNorth / metersPerDegreeLat, -75.0, 45.0 + toNorth / metersPerDegreeLat, -75.0, purpose, note)

    private fun toClient(purpose: TripPurpose? = TripPurpose.BUSINESS, note: String? = null, wobble: Double = 0.0) =
        leg(wobble, 10_000.0 + wobble, purpose, note)

    @Test
    fun offersARouteMarkedBusinessThreeTimes() {
        val legs = listOf(
            toClient(note = "Acme site", wobble = 40.0),
            toClient(note = "Acme site", wobble = -60.0),
            toClient(note = "delivery", wobble = 100.0),
            toClient(purpose = null, wobble = 20.0),
            toClient(purpose = TripPurpose.PERSONAL),
            leg(0.0, -10_000.0, null),
        )
        val suggestion = BusinessRoutes.suggestion(legs, emptyList(), emptyList())
        assertNotNull(suggestion)
        assertEquals(3, suggestion!!.businessCount)
        assertEquals("Acme site", suggestion.route.note)
        // Only the unmarked drive on that route; the one marked Personal is left alone.
        assertEquals(listOf(4L), suggestion.unmarkedTripIds)
    }

    @Test
    fun twoTimesIsNotARegularRoute() {
        assertNull(BusinessRoutes.suggestion(listOf(toClient(), toClient(), toClient(purpose = null)), emptyList(), emptyList()))
    }

    @Test
    fun theWayBackIsADifferentRoute() {
        val legs = listOf(toClient(), toClient(), leg(10_000.0, 0.0, TripPurpose.BUSINESS))
        assertNull(BusinessRoutes.suggestion(legs, emptyList(), emptyList()))
    }

    @Test
    fun nearbyButDifferentPlacesDoNotCount() {
        val legs = listOf(toClient(), toClient(), leg(0.0, 10_600.0, TripPurpose.BUSINESS))
        assertNull(BusinessRoutes.suggestion(legs, emptyList(), emptyList()))
    }

    @Test
    fun offeredOnlyOnce() {
        val legs = listOf(toClient(), toClient(), toClient(), toClient())
        val route = BusinessRoutes.suggestion(legs, emptyList(), emptyList())!!.route
        assertNull(BusinessRoutes.suggestion(legs, learned = listOf(route), declined = emptyList()))
        assertNull(BusinessRoutes.suggestion(legs, learned = emptyList(), declined = listOf(route)))
    }

    @Test
    fun aNewDriveOnALearnedRouteIsRecognised() {
        val route = BusinessRoutes.suggestion(listOf(toClient(), toClient(), toClient()), emptyList(), emptyList())!!.route
        val north = 45.0 + 10_080.0 / metersPerDegreeLat
        assertNotNull(BusinessRoutes.learnedFor(listOf(route), 45.0, -75.0, north, -75.0))
        assertNull(BusinessRoutes.learnedFor(listOf(route), north, -75.0, 45.0, -75.0))
        assertNull(BusinessRoutes.learnedFor(emptyList(), 45.0, -75.0, north, -75.0))
    }

    @Test
    fun routesRoundTripThroughStorage() {
        val routes = listOf(BusinessRoutes.Route(45.0, -75.0, 45.1, -75.2, "Acme"), BusinessRoutes.Route(1.0, 2.0, 3.0, 4.0))
        assertEquals(routes, BusinessRoutes.decode(BusinessRoutes.encode(routes)))
        assertTrue(BusinessRoutes.decode("broken").isEmpty())
        assertTrue(BusinessRoutes.decode(null).isEmpty())
    }
}
