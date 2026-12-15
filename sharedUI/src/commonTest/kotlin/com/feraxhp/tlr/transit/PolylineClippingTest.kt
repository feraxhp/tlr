package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test


class PolylineClippingTest {
    @Test
    fun preservesCornerAlongLongSimplifiedAvenue() {
        // Long straight avenue north->south, then a 90-degree turn east onto Calle 6.
        val corner = -74.0800 to 4.6000
        val coords = listOf(
            -74.0800 to 4.6150,
            corner,
            -74.0650 to 4.6000,
        )
        val origin = stopLocation("a", lon = -74.0800, lat = 4.6080)
        val dest   = stopLocation("b", lon = -74.0720, lat = 4.6000)

        val clipped = clipPolylineBetween(coords, origin, dest)

        assertEquals(3, clipped.size)
        assertTrue(distanceMeters(clipped.first().first, clipped.first().second, origin.longitude, origin.latitude) < 10.0)
        assertTrue(distanceMeters(clipped[1].first, clipped[1].second, corner.first, corner.second) < 1.0)
        assertTrue(distanceMeters(clipped.last().first, clipped.last().second, dest.longitude, dest.latitude) < 10.0)
    }

    @Test
    fun clipsReversedPolylineWhenStopsRunOppositeToShape() {
        val corner = -74.0800 to 4.6000
        val coords = listOf(
            -74.0650 to 4.6000,
            corner,
            -74.0800 to 4.6150,
        )
        val origin = stopLocation("a", lon = -74.0800, lat = 4.6080)
        val dest   = stopLocation("b", lon = -74.0720, lat = 4.6000)

        val clipped = clipPolylineBetween(coords, origin, dest)

        assertEquals(3, clipped.size)
        assertTrue(distanceMeters(clipped.first().first, clipped.first().second, origin.longitude, origin.latitude) < 10.0)
        assertTrue(distanceMeters(clipped[1].first, clipped[1].second, corner.first, corner.second) < 1.0)
        assertTrue(distanceMeters(clipped.last().first, clipped.last().second, dest.longitude, dest.latitude) < 10.0)
    }

    @Test
    fun avoidsBoomerangDetourAndPicksDirectForwardSlice() {
        // Outbound leg runs south from 4.620 -> 4.600, U-turns, and returns north 4.600 -> 4.620.
        val coords = listOf(
            -74.0800 to 4.6200,
            -74.0800 to 4.6100,
            -74.0800 to 4.6000,
            -74.0798 to 4.6000,
            -74.0798 to 4.6100,
            -74.0798 to 4.6200,
        )
        val origin = stopLocation("north", lon = -74.0800, lat = 4.6160)
        val dest   = stopLocation("south", lon = -74.0800, lat = 4.6120)

        val clipped = clipPolylineBetween(coords, origin, dest)
        val length  = polylineLengthMeters(clipped)

        assertTrue(clipped.size >= 2)
        assertTrue(length in 400.0..520.0, "Expected direct ~445m slice, got $length m")
    }

    @Test
    fun returnsEmptyWhenStopIsFarOutsideCorridor() {
        val coords = listOf(
            -74.0800 to 4.6000,
            -74.0800 to 4.6100,
        )
        val origin = stopLocation("on_route", lon = -74.0800, lat = 4.6020)
        val farOff = stopLocation("far_off", lon = -74.0500, lat = 4.6050) // > 3 km away

        val clipped = clipPolylineBetween(coords, origin, farOff)

        assertTrue(clipped.isEmpty())
    }

    @Test
    fun clipsStreetPolylineEvenWhenEndpointStopHasNoLocation() {
        val corner = -74.0800 to 4.6000
        val coords = listOf(
            -74.0800 to 4.6150,
            corner,
            -74.0650 to 4.6000,
        )
        val locations = mapOf(
            "sitp:099A13" to stopLocation("sitp:099A13", lon = -74.0800, lat = 4.6080),
            "sitp:360A12" to stopLocation("sitp:360A12", lon = -74.0720, lat = 4.6000),
        )

        val clipped = clipSegmentPolyline(
            rawCoords = coords,
            fromStopKey = "sitp:212A13_TM1", // Missing from ArcGIS stop locations
            toStopKey = "sitp:360A12",
            stopKeys = listOf("sitp:212A13_TM1", "sitp:099A13", "sitp:360A12"),
            stopLocations = locations,
        )

        assertEquals(3, clipped.size)
        assertTrue(distanceMeters(clipped[1].first, clipped[1].second, corner.first, corner.second) < 1.0)
    }

    @Test
    fun interpolatesUnlocatedEndpointFromRouteNeighbors() {
        val corner = -74.0800 to 4.6000
        val coords = listOf(
            -74.0800 to 4.6150,
            corner,
            -74.0650 to 4.6000,
        )
        val routeStops = listOf(
            TransitRouteStop("tm:10002", null),
            TransitRouteStop("sitp:212A13_TM1", null),
            TransitRouteStop("sitp:099A13", null),
        )
        val locations = mapOf(
            "tm:10002" to stopLocation("tm:10002", lon = -74.0800, lat = 4.6120),
            "sitp:099A13" to stopLocation("sitp:099A13", lon = -74.0720, lat = 4.6000),
        )

        // Even with a 2-stop leg [missing, located], routeStops supplies the missing bay's corridor anchor.
        val clipped = clipSegmentPolyline(
            rawCoords = coords,
            fromStopKey = "sitp:212A13_TM1",
            toStopKey = "sitp:099A13",
            stopKeys = listOf("sitp:212A13_TM1", "sitp:099A13"),
            stopLocations = locations,
            routeStops = routeStops,
        )

        assertTrue(clipped.size >= 2)
        assertTrue(
            clipped.any { distanceMeters(it.first, it.second, corner.first, corner.second) < 50.0 } ||
                polylineLengthMeters(clipped) > 200.0,
            "Expected clipped street polyline using interpolated neighbor anchor, got $clipped",
        )
    }

    @Test
    fun resolvesSuffixedSitpBayToBaseCenefaLocation() {
        val baseLoc   = stopLocation("sitp:073A07", lon = -74.0800, lat = 4.6100)
        val locations = mapOf("sitp:073A07" to baseLoc)

        val resolved = resolveStopLocation("sitp:073A07_TM.", locations)

        assertEquals(baseLoc, resolved)
    }

    private fun stopLocation(
        key: String,
        lon: Double,
        lat: Double,
    ): StopLocation = StopLocation(
        stopKey = key,
        name = key,
        longitude = lon,
        latitude = lat,
        isTm = true,
    )
}
