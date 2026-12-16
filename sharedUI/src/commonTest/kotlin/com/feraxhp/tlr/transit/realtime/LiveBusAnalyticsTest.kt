package com.feraxhp.tlr.transit.realtime

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.TransitRouteStop
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute


class LiveBusAnalyticsTest {

    @Test
    fun detectsBunchingStrictlyUnderHundredMetersAndFlagsLeadBusWithBusBehind() {
        val route = sampleRoute("route-5", "5", listOf("tm:1", "tm:2"))
        // ~78 m apart northbound along same corridor (0.0007 deg lat ≈ 78 m).
        val leadBus = sampleBus(
            vehicleId = "v-lead",
            route = route,
            lat = 4.6027,
            lon = -74.0700,
            bearing = 0.0,
            alongMeters = 300.0,
        )
        val trailBus = sampleBus(
            vehicleId = "v-trail",
            route = route,
            lat = 4.6020,
            lon = -74.0700,
            bearing = 5.0,
            alongMeters = 222.0,
        )
        // Farther away (~135 m behind trailBus): must NOT join the < 100 m cluster.
        val farBus = sampleBus(
            vehicleId = "v-far",
            route = route,
            lat = 4.6008,
            lon = -74.0700,
            bearing = 0.0,
            alongMeters = 87.0,
        )

        val annotated = annotateBunching(listOf(leadBus, trailBus, farBus))
        val leadOut   = annotated.first { it.vehicleId == "v-lead" }
        val trailOut  = annotated.first { it.vehicleId == "v-trail" }
        val farOut    = annotated.first { it.vehicleId == "v-far" }

        assertEquals(2, leadOut.bunchingCount)
        assertTrue(leadOut.hasBusBehind)
        assertNotNull(leadOut.trailingBusDistanceMeters)
        assertTrue(leadOut.trailingBusDistanceMeters < BUNCHING_DISTANCE_METERS)

        assertEquals(2, trailOut.bunchingCount)
        assertFalse(trailOut.hasBusBehind)

        assertEquals(1, farOut.bunchingCount)
        assertFalse(farOut.hasBusBehind)
    }

    @Test
    fun ignoresBunchingForOppositeDirectionOrDifferentRoutes() {
        val routeA = sampleRoute("route-5", "5", listOf("tm:1", "tm:2"))
        val routeB = sampleRoute("route-f19", "F19", listOf("tm:1", "tm:2"))

        val busNorth = sampleBus("v-1", routeA, lat = 4.6020, lon = -74.0700, bearing = 0.0, alongMeters = 220.0)
        val busSouth = sampleBus("v-2", routeA, lat = 4.6023, lon = -74.0700, bearing = 180.0, alongMeters = 250.0)
        val otherBus = sampleBus("v-3", routeB, lat = 4.6022, lon = -74.0700, bearing = 0.0, alongMeters = 240.0)

        val annotated = annotateBunching(listOf(busNorth, busSouth, otherBus))
        annotated.forEach { bus ->
            assertEquals(1, bus.bunchingCount)
            assertFalse(bus.hasBusBehind)
        }
    }

    @Test
    fun findsSoonestApproachingBusForBoardingStationAndIgnoresPassedBuses() {
        val route = sampleRoute("route-5", "5", listOf("tm:1", "tm:2", "tm:3"))
        // Boarding stop "tm:2" is at along = 1000 m.
        val alreadyPast = sampleBus("v-past", route, lat = 4.6110, lon = -74.0700, bearing = 0.0, alongMeters = 1_120.0, speedMps = 8.0)
        val closerBus   = sampleBus("v-near", route, lat = 4.6060, lon = -74.0700, bearing = 0.0, alongMeters = 640.0, speedMps = 6.0)
        val fartherBus  = sampleBus("v-far",  route, lat = 4.6020, lon = -74.0700, bearing = 0.0, alongMeters = 200.0, speedMps = 8.0)

        val arrival = findNextBoardingBus(
            buses = listOf(alreadyPast, closerBus, fartherBus),
            boardingStopKey = "tm:2",
            boardingStopName = "Transversal 86",
            stopAlongPositions = { _, key ->
                if (key == "tm:2") listOf(1_000.0) else emptyList()
            },
        )

        assertNotNull(arrival)
        assertEquals("v-near", arrival.bus.vehicleId)
        assertEquals("Transversal 86", arrival.boardingStopName)
        assertEquals(360.0, arrival.distanceMeters)
        assertEquals(60, arrival.etaSeconds)
    }

    @Test
    fun findsUpcomingReturnPassOnCircularRouteVisitingPortalTwice() {
        val circular = sampleRoute("route-16-7", "16-7", listOf("tm:portal", "tm:mid", "tm:portal"))
        val bus = sampleBus("v-circ", circular, lat = 4.6500, lon = -74.1000, bearing = 90.0, alongMeters = 4_500.0, speedMps = 5.0)

        val arrival = findNextBoardingBus(
            buses = listOf(bus),
            boardingStopKey = "tm:portal",
            boardingStopName = "Portal Eldorado",
            stopAlongPositions = { _, key ->
                if (key == "tm:portal") listOf(0.0, 6_000.0) else emptyList()
            },
        )

        assertNotNull(arrival)
        assertEquals(1_500.0, arrival.distanceMeters)
        assertEquals(300, arrival.etaSeconds)
    }

    @Test
    fun detectsBoardedBusWhenUserMatchesProximityAndHeadingAndRejectsOppositeDirection() {
        val route    = sampleRoute("route-5", "5", listOf("tm:1", "tm:2"))
        val detector = BoardedBusDetector()
        val bus      = sampleBus("v-ride", route, lat = 4.6050, lon = -74.0700, bearing = 0.0, alongMeters = 500.0, speedMps = 8.0)

        // Co-moving user 18 m away going North at 7.5 m/s.
        val ridingUser = UserLocation(
            longitude = -74.0700,
            latitude = 4.60484,
            accuracyMeters = 10f,
            speedMetersPerSecond = 7.5f,
            bearingDegrees = 8f,
        )
        val firstMatch = detector.evaluate(
            buses = listOf(bus),
            userLocation = ridingUser,
            dismissedVehicleId = null,
            followedVehicleId = null,
        )
        assertNotNull(firstMatch)
        assertEquals("v-ride", firstMatch.bus.vehicleId)

        // Respects user dismissal and active follow.
        assertNull(
            detector.evaluate(
                buses = listOf(bus),
                userLocation = ridingUser,
                dismissedVehicleId = "v-ride",
                followedVehicleId = null,
            ),
        )
        assertNull(
            detector.evaluate(
                buses = listOf(bus),
                userLocation = ridingUser,
                dismissedVehicleId = null,
                followedVehicleId = "v-ride",
            ),
        )

        // Opposite-direction passerby must NOT trigger boarded detection.
        val oppositeDetector = BoardedBusDetector()
        val oppositeUser     = ridingUser.copy(bearingDegrees = 180f)
        assertNull(
            oppositeDetector.evaluate(
                buses = listOf(bus),
                userLocation = oppositeUser,
                dismissedVehicleId = null,
                followedVehicleId = null,
            ),
        )
    }

    private fun sampleRoute(
        id: String,
        shortName: String,
        stopKeys: List<String>,
    ) = TransitRoute(
        id = id,
        gtfsRouteIds = setOf("gtfs-$id"),
        shortName = shortName,
        longName = "Test Route $shortName",
        agency = TransitAgency.TRANSMILENIO,
        colorHex = "#D32F2F",
        stops = stopKeys.map { TransitRouteStop(it, null) },
        encodedPolyline = "",
        stopKeySet = stopKeys.toSet(),
        wagonByStopKey = emptyMap(),
    )

    private fun sampleBus(
        vehicleId: String,
        route: TransitRoute,
        lat: Double,
        lon: Double,
        bearing: Double,
        alongMeters: Double,
        speedMps: Double? = 6.0,
    ) = LiveBusState(
        vehicleId = vehicleId,
        label = "T$vehicleId",
        licensePlate = "ABC123",
        route = route,
        livery = BusLiveryResolver.TRONCAL_RED,
        displayLon = lon,
        displayLat = lat,
        certainLon = lon,
        certainLat = lat,
        bearingDegrees = bearing,
        speedMetersPerSecond = speedMps,
        isPredicted = false,
        predictedOffsetMeters = 0.0,
        isSnappedToRoute = true,
        delaySeconds = null,
        nextStopKey = null,
        nextStopName = null,
        distanceToNextStopMeters = null,
        etaToNextStopSeconds = null,
        lastReportTimestampSeconds = 1_000L,
        predictionTrailCoords = emptyList(),
        alongRouteMeters = alongMeters,
    )
}
