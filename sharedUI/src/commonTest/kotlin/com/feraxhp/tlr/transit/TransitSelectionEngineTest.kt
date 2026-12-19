package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity


class TransitSelectionEngineTest {
    @Test
    fun keepsMapCleanUntilSingleStopRouteIsPinnedOrAllShown() {
        val directory = buildSampleDirectory()
        val index     = buildSampleRouteIndex()

        val initial = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val pinned = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1"),
            pinnedRouteIds = setOf("r_direct"),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val showAll = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = true,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )

        assertTrue(initial.isTmOnlyMode)
        assertTrue(initial.activeSegments.isEmpty())
        assertTrue(initial.singleStopRoutes.isNotEmpty())
        assertEquals(listOf("r_direct"), pinned.activeSegments.map { it.route.id })
        assertEquals(initial.singleStopRoutes.size, showAll.activeSegments.size)
    }

    @Test
    fun findsDirectJourneysOnlyInSelectedTravelDirection() {
        val directory = buildSampleDirectory()
        val index     = buildSampleRouteIndex()

        val forward = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val reversed = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:3", "tm:1"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )

        assertEquals(listOf("r_direct"), forward.directJourneys.map { it.legs.first().route.id })
        assertEquals(2, forward.directJourneys.first().totalStops)
        assertTrue(reversed.directJourneys.isEmpty())
    }

    @Test
    fun groupsMultipleRoutesSharingSameTransferHubWithoutBacktracking() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                // Leg 1 options: A -> Hub -> ExtraSouth (opposite backtracking station on route 2)
                route("r1a", "A1", listOf("tm:1", "tm:2", "tm:4")),
                route("r1b", "A2", listOf("tm:1", "tm:2")),
                // Leg 2 options: ExtraSouth -> Hub -> Dest
                route("r2a", "B1", listOf("tm:4", "tm:2", "tm:3")),
                route("r2b", "B2", listOf("tm:2", "tm:3")),
            ),
        )

        val state = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )

        assertTrue(state.directJourneys.isEmpty())
        assertEquals(1, state.transferHubGroups.size)

        val hub = state.transferHubGroups.first()
        assertEquals(listOf("tm:2"), hub.transferStops.map { it.stopKey })
        assertEquals(listOf("r1a", "r1b"), hub.legGroups[0].routes.map { it.id }.sorted())
        assertEquals(listOf("r2a", "r2b"), hub.legGroups[1].routes.map { it.id }.sorted())
        // Ensure zero opposite-direction backtracking stub through tm:4.
        assertFalse("tm:4" in hub.bestJourney.legs[0].stopKeys)
        assertFalse("tm:4" in hub.bestJourney.legs[1].stopKeys)
        assertEquals(setOf("tm:2"), state.transferStopKeys)
    }

    @Test
    fun expandsSitpDestinationMatchingWithinActionRadius() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                // Stops at origin SITP S1 and nearby SITP S3 (~200 m from destination S2), not exact S2.
                route("sitp_near", "A606", listOf("sitp:S1", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
                // Transfer option reaching S3 via hub S4.
                route("sitp_t1", "C101", listOf("sitp:S1", "sitp:S4"), agency = TransitAgency.SITP_URBANO),
                route("sitp_t2", "H202", listOf("sitp:S4", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        val exactOnly = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 0,
        )
        val withinRadius = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 250,
        )

        assertFalse(exactOnly.isTmOnlyMode)
        assertTrue(exactOnly.isSitpDestinationRadiusAvailable)
        assertTrue(exactOnly.directJourneys.isEmpty())
        assertTrue(exactOnly.transferHubGroups.isEmpty())
        assertNull(exactOnly.destinationRadiusCenter)

        assertEquals(250, withinRadius.sitpDestinationRadiusMeters)
        assertNotNull(withinRadius.destinationRadiusCenter)
        assertEquals(1, withinRadius.destinationRadiusStopCount)
        assertEquals(1, withinRadius.directJourneys.size)
        val direct = withinRadius.directJourneys.first()
        assertEquals("sitp_near", direct.legs.first().route.id)
        assertTrue(direct.usesNearbyDestination)
        assertEquals("Paradero Cercano", direct.arrivalStopName)
        assertTrue(direct.arrivalWalkMeters in 170.0..230.0)
        assertEquals(1, withinRadius.transferHubGroups.size)
        assertTrue(withinRadius.transferHubGroups.first().usesNearbyDestination)
    }

    @Test
    fun ignoresDestinationActionRadiusInTmOnlyMode() {
        val directory = buildSampleDirectory()
        val index     = buildSampleRouteIndex()

        val state = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 400,
        )

        assertTrue(state.isTmOnlyMode)
        assertFalse(state.isSitpDestinationRadiusAvailable)
        assertEquals(0, state.sitpDestinationRadiusMeters)
        assertNull(state.destinationRadiusCenter)
    }

    @Test
    fun prefersExactDestinationStopOverNearbyAlternativeOnSameRoute() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route(
                    id = "sitp_both",
                    shortName = "K301",
                    stopKeys = listOf("sitp:S1", "sitp:S3", "sitp:S2"),
                    agency = TransitAgency.SITP_URBANO,
                ),
            ),
        )

        val state = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 300,
        )

        assertEquals(1, state.directJourneys.size)
        val journey = state.directJourneys.first()
        assertFalse(journey.usesNearbyDestination)
        assertEquals(0.0, journey.arrivalWalkMeters)
        assertEquals("sitp:S2", journey.legs.first().toStopKey)
    }

    @Test
    fun filtersOutSitpStopsWithoutAssignedRoutes() {
        val rawStops = listOf(
            sitpStop(101, "S1", "Paradero Activo", lon = -74.0700, lat = 4.6300),
            sitpStop(102, "S2", "Paradero Sin Rutas", lon = -74.0700, lat = 4.6100),
            sitpStop(103, "s3", "Paradero Activo 2", lon = -74.0682, lat = 4.6100),
        )
        val index = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route("sitp_r1", "A606", listOf("sitp:S1", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        val whileLoading = filterSitpStopsWithRoutes(rawStops, TransitRouteIndex.Empty)
        val filtered     = filterSitpStopsWithRoutes(rawStops, index)
        val directory    = TransitStopDirectory.build(
            tmStations = emptyList(),
            trunkLines = emptyList(),
            sitpStops = filtered,
        )

        assertTrue(whileLoading.isEmpty())
        assertEquals(listOf("S1", "s3"), filtered.map { it.cenefa })
        assertTrue("sitp:S1" in directory.sitpStopsByKey)
        assertTrue("sitp:S3" in directory.sitpStopsByKey)
        assertFalse("sitp:S2" in directory.sitpStopsByKey)
    }

    @Test
    fun preservesGtfsOnlyTransferBaysAndDeduplicatesStageRoutePills() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                // KL304 and K328 only intersect at GTFS feeder bay 212A13_TM1 (absent from ArcGIS).
                route("r1", "KL304", listOf("sitp:S1", "sitp:212A13_TM1", "sitp:S4"), agency = TransitAgency.SITP_URBANO),
                route("r2_k328", "K328", listOf("sitp:212A13_TM1", "sitp:S2"), agency = TransitAgency.SITP_URBANO),
                route("r2_reg", "H131", listOf("sitp:S4", "sitp:S2"), agency = TransitAgency.SITP_URBANO),
                route("r2_alt", "H131", listOf("sitp:S4", "sitp:S2"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        val state = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )

        val bayHub = state.transferHubGroups.firstOrNull { hub ->
            hub.transferStops.any { it.stopKey == "sitp:212A13_TM1" }
        }
        val s4Hub = state.transferHubGroups.firstOrNull { hub ->
            hub.transferStops.any { it.stopKey == "sitp:S4" }
        }

        assertNotNull(bayHub, "Expected GTFS feeder bay transfer KL304 -> K328 at 212A13_TM1 to be preserved")
        assertEquals(listOf("KL304"), bayHub.legGroups[0].routes.map { it.shortName })
        assertEquals(listOf("K328"), bayHub.legGroups[1].routes.map { it.shortName })

        assertNotNull(s4Hub)
        assertEquals(listOf("H131"), s4Hub.legGroups[1].routes.map { it.shortName })
    }

    @Test
    fun findsDirectJourneysBetweenOriginAndDestinationZonesWithWalkingConnectors() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route("r_sitp", "K304", listOf("sitp:S1", "sitp:S4", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        // Origin pin ~111 m north of S1 (GPS), destination pin ~200 m west of S3 (right at S2).
        val gpsOriginA = PointAnchor(longitude = -74.0700, latitude = 4.6310, label = "Mi ubicación", isMyLocation = true)
        val gpsOriginB = PointAnchor(longitude = -74.0701, latitude = 4.6310, label = "Mi ubicación", isMyLocation = true)
        val destPin    = PointAnchor(longitude = -74.0700, latitude = 4.6100, label = "Cerca de Paradero Destino")

        val stateA = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = gpsOriginA,
                destination = destPin,
                originRadiusMeters = 250,
                destinationRadiusMeters = 250,
                usesMyLocationForOrigin = true,
            ),
        )
        val stateB = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = gpsOriginB,
                destination = destPin,
                originRadiusMeters = 250,
                destinationRadiusMeters = 250,
                usesMyLocationForOrigin = true,
            ),
        )

        assertTrue(stateA.pointSearch.isActive)
        assertTrue(stateA.pointSearch.isReadyToRoute)
        assertEquals(1, stateA.directJourneys.size)
        val journey = stateA.directJourneys.first()
        assertEquals("K304", journey.legs.first().route.shortName)
        assertTrue(journey.usesNearbyOrigin)
        assertTrue(journey.usesNearbyDestination)
        assertTrue(journey.departureWalkMeters in 90.0..140.0)
        assertTrue(journey.arrivalWalkMeters in 170.0..230.0)
        assertEquals(setOf("sitp:S1", "sitp:S3"), stateA.activeEndpointStopKeys)
        assertEquals(2, stateA.walkingConnectors.size)
        // Minor GPS jitter must not change the camera key and fight user panning.
        assertEquals(stateA.cameraBounds?.key, stateB.cameraBounds?.key)
    }

    @Test
    fun findsTransferJourneysAcrossOriginAndDestinationRadiiAndRespectsRadiusChanges() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route("leg1", "KL304", listOf("sitp:S1", "sitp:S4"), agency = TransitAgency.SITP_URBANO),
                route("leg2", "K328", listOf("sitp:S4", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        val originPin = PointAnchor(longitude = -74.0700, latitude = 4.6305, label = "Origen A")
        val destPin   = PointAnchor(longitude = -74.0700, latitude = 4.6100, label = "Destino B")

        // Destination radius 100 m is too small to reach S3 (~200 m away).
        val tooTight = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = originPin,
                destination = destPin,
                originRadiusMeters = 200,
                destinationRadiusMeters = 100,
            ),
        )

        // Expanding destination radius to 300 m reaches S3 and unlocks KL304 -> K328 via S4.
        val expanded = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = originPin,
                destination = destPin,
                originRadiusMeters = 200,
                destinationRadiusMeters = 300,
            ),
        )

        assertTrue(tooTight.transferHubGroups.isEmpty())
        assertEquals(1, expanded.transferHubGroups.size)
        val hub = expanded.transferHubGroups.first()
        assertEquals(listOf("sitp:S4"), hub.transferStops.map { it.stopKey })
        assertEquals(listOf("KL304"), hub.legGroups[0].routes.map { it.shortName })
        assertEquals(listOf("K328"), hub.legGroups[1].routes.map { it.shortName })
        assertTrue(hub.usesNearbyOrigin)
        assertTrue(hub.usesNearbyDestination)
    }

    @Test
    fun keepsCameraAutoFitKeyStableAcrossRadiusSliderChanges() {
        val directory = buildSampleDirectory()
        val index     = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route("r_near", "K304", listOf("sitp:S1", "sitp:S3"), agency = TransitAgency.SITP_URBANO),
            ),
        )

        // SITP destination radius mode: 0 m -> 350 m must not trigger auto-zoom,
        // while fresh bounds still expand to include the larger search circle.
        val sitpZero = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 0,
        )
        val sitpExpanded = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("sitp:S1", "sitp:S2"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            sitpDestinationRadiusMeters = 350,
        )

        val sitpZeroBounds     = requireNotNull(sitpZero.cameraBounds)
        val sitpExpandedBounds = requireNotNull(sitpExpanded.cameraBounds)
        assertEquals(sitpZeroBounds.key, sitpExpandedBounds.key)
        assertTrue(sitpExpandedBounds.maxLon > sitpZeroBounds.maxLon)
        assertTrue(sitpExpandedBounds.minLat < sitpZeroBounds.minLat)

        // Point-to-point mode: expanding both origin and destination radii must keep
        // the auto-fit key stable while updating framing coordinates for on-demand recenter.
        val originPin = PointAnchor(longitude = -74.0700, latitude = 4.6305, label = "Origen A")
        val destPin   = PointAnchor(longitude = -74.0700, latitude = 4.6100, label = "Destino B")

        val pointTight = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = originPin,
                destination = destPin,
                originRadiusMeters = 150,
                destinationRadiusMeters = 100,
            ),
        )
        val pointWide = TransitSelectionEngine.compute(
            selectedStopKeys = emptyList(),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            pointSearchInput = PointSearchInput(
                origin = originPin,
                destination = destPin,
                originRadiusMeters = 600,
                destinationRadiusMeters = 500,
            ),
        )

        val pointTightBounds = requireNotNull(pointTight.cameraBounds)
        val pointWideBounds  = requireNotNull(pointWide.cameraBounds)
        assertEquals(pointTightBounds.key, pointWideBounds.key)
        assertTrue(pointWideBounds.maxLat > pointTightBounds.maxLat)
        assertTrue(pointWideBounds.minLat < pointTightBounds.minLat)
        assertTrue(pointWideBounds.maxLon > pointTightBounds.maxLon)
        assertTrue(pointWideBounds.minLon < pointTightBounds.minLon)
    }

    private fun buildSampleDirectory(): TransitStopDirectory {
        val tmStations = listOf(
            tmStation(1, "Estación Norte", lon = -74.0800, lat = 4.6200),
            tmStation(2, "Estación Hub", lon = -74.0800, lat = 4.6100),
            tmStation(3, "Estación Sur", lon = -74.0800, lat = 4.6000),
            tmStation(4, "Estación Extra", lon = -74.0800, lat = 4.6060),
        )
        val sitpStops = listOf(
            sitpStop(101, "S1", "Paradero Origen", lon = -74.0700, lat = 4.6300),
            sitpStop(102, "S2", "Paradero Destino", lon = -74.0700, lat = 4.6100),
            // ~200 m east of S2 (0.0018 deg * 110_950 m/deg ~= 199.7 m)
            sitpStop(103, "S3", "Paradero Cercano", lon = -74.0682, lat = 4.6100),
            // Midpoint hub ~1 km north of S2
            sitpStop(104, "S4", "Paradero Intermedio", lon = -74.0700, lat = 4.6200),
        )
        return TransitStopDirectory.build(
            tmStations = tmStations,
            trunkLines = emptyList(),
            sitpStops = sitpStops,
        )
    }

    private fun buildSampleRouteIndex(): TransitRouteIndex = TransitRouteIndex(
        version = "test",
        routes = listOf(
            route("r_direct", "B12", listOf("tm:1", "tm:2", "tm:3")),
            route("r_short", "H15", listOf("tm:1", "tm:2")),
        ),
    )

    private fun tmStation(
        number: Int,
        name: String,
        lon: Double,
        lat: Double,
    ): TmStationEntity = TmStationEntity(
        objectId = number,
        stationNumber = number.toString(),
        name = name,
        trunkLine = "Caracas",
        trunkId = "A",
        address = "Av. Caracas",
        stationType = 2,
        wagonCount = 2,
        hasBikeParking = false,
        bikeCapacity = 0,
        hasWifi = true,
        latitude = lat,
        longitude = lon,
    )

    private fun sitpStop(
        id: Int,
        cenefa: String,
        name: String,
        lon: Double,
        lat: Double,
    ): SitpStopEntity = SitpStopEntity(
        objectId = id,
        cenefa = cenefa,
        name = name,
        address = "Calle 26",
        locality = "Chapinero",
        zone = "A",
        latitude = lat,
        longitude = lon,
    )

    private fun route(
        id: String,
        shortName: String,
        stopKeys: List<String>,
        agency: TransitAgency = TransitAgency.TRANSMILENIO,
    ): TransitRoute = TransitRoute(
        id = id,
        gtfsRouteIds = setOf(id),
        shortName = shortName,
        longName = "Ruta $shortName",
        agency = agency,
        colorHex = "#D32F2F",
        stops = stopKeys.map { TransitRouteStop(stopKey = it, wagonHint = null) },
        encodedPolyline = "",
        stopKeySet = stopKeys.toSet(),
        wagonByStopKey = emptyMap(),
    )
}
