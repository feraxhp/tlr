package com.feraxhp.tlr.transit.realtime

import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.Test

import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant

import com.feraxhp.tlr.ui.components.map.formatInactiveLiveRoutesLabel
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.RouteVariantGeometry
import com.feraxhp.tlr.transit.TimeWindowMinutes
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.RouteVariantKind
import com.feraxhp.tlr.transit.TransitRouteStop
import com.feraxhp.tlr.transit.RouteSchedule
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute
import com.feraxhp.tlr.transit.distanceMeters


class LiveBusTrackerTest {

    @Test
    fun resolvesRealWorldBogotaBusLiveriesByAgencyAndFleetPrefix() {
        val tm       = BusLiveryResolver.resolve(TransitAgency.TRANSMILENIO, "T10620")
        val dual     = BusLiveryResolver.resolve(TransitAgency.DUAL, "D2001")
        val electric = BusLiveryResolver.resolve(TransitAgency.SITP_URBANO, "Z37-1204")
        val greenMov = BusLiveryResolver.resolve(TransitAgency.SITP_URBANO, "Z67-8812")
        val euroVi   = BusLiveryResolver.resolve(TransitAgency.SITP_URBANO, "Z93-4010")
        val sitpDef  = BusLiveryResolver.resolve(TransitAgency.SITP_URBANO, "Z15-2210")

        assertEquals("#D32F2F", tm.bodyColorHex)
        assertEquals("#546E7A", dual.roofColorHex)
        assertEquals("#2E7D32", electric.bodyColorHex)
        assertEquals("#2E7D32", greenMov.bodyColorHex)
        assertEquals("#F9A825", euroVi.bodyColorHex)
        assertEquals("#1565C0", sitpDef.bodyColorHex)
    }

    @Test
    fun classifiesOfficialFeedFreshnessRangesMatchingUserSpec() {
        assertEquals(LiveFeedFreshness.LIVE,       LiveBusTracker.computeFreshness(0L,   false, false, true))
        assertEquals(LiveFeedFreshness.LIVE,       LiveBusTracker.computeFreshness(19L,  false, false, true))
        assertEquals(LiveFeedFreshness.RECENT,     LiveBusTracker.computeFreshness(20L,  false, false, true))
        assertEquals(LiveFeedFreshness.RECENT,     LiveBusTracker.computeFreshness(59L,  false, false, true))
        assertEquals(LiveFeedFreshness.STALE,      LiveBusTracker.computeFreshness(60L,  false, false, true))
        assertEquals(LiveFeedFreshness.STALE,      LiveBusTracker.computeFreshness(299L, false, false, true))
        assertEquals(LiveFeedFreshness.UNRELIABLE, LiveBusTracker.computeFreshness(300L, false, false, true))
        assertEquals(LiveFeedFreshness.UNRELIABLE, LiveBusTracker.computeFreshness(null, false, true,  false))
    }

    @Test
    fun roadSnapsInfersSpeedPredictsAheadAndKeepsLastCertainPointWhenThreeOrFewerBuses() {
        val (directory, index, route) = buildNorthboundCorridorFixture()
        val tracker = LiveBusTracker()

        // Poll 1 at t=1000s: slightly offset east (~30m) from corridor polyline at lat=4.602.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                vehicles = listOf(
                    rawVehicle(
                        vehicleId = "bus-1",
                        gtfsRouteId = "gtfs-b75",
                        lon = -74.0697,
                        lat = 4.6020,
                        ts = 1_000L,
                    ),
                ),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        // Poll 2 at t=1020s: moved north by ~222m in 20s (~11.1 m/s).
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_020L,
                fetchedAtEpochMillis = 1_020_000L,
                vehicles = listOf(
                    rawVehicle(
                        vehicleId = "bus-1",
                        gtfsRouteId = "gtfs-b75",
                        lon = -74.0697,
                        lat = 4.6040,
                        ts = 1_020L,
                    ),
                ),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        // Project 10 seconds after poll 2 (t=1030s).
        val state = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_030_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )

        assertTrue(state.predictionEnabled)
        assertEquals(1, state.buses.size)

        val bus = state.buses.first()
        assertTrue(bus.isSnappedToRoute)
        assertTrue(abs(bus.certainLon - (-74.0700)) < 0.0001)
        assertTrue(bus.isPredicted)
        assertTrue(bus.displayLat > bus.certainLat)
        assertTrue(bus.predictionTrailCoords.size >= 2)
        assertTrue(distanceMeters(bus.certainLon, bus.certainLat, bus.displayLon, bus.displayLat) > 80.0)
        assertEquals("tm:2", bus.nextStopKey)
        assertNotNull(bus.etaToNextStopSeconds)
        assertTrue(bus.etaToNextStopSeconds > 0)
    }

    @Test
    fun keepsPredictionEnabledWithManyBusesAcrossUpToThreeUniqueRoutes() {
        val (directory, _, baseRoute) = buildNorthboundCorridorFixture()
        val routeK86 = baseRoute.copy(id = "route-k86", gtfsRouteIds = setOf("gtfs-k86"), shortName = "K86")
        val route60  = baseRoute.copy(id = "route-60",  gtfsRouteIds = setOf("gtfs-60"),  shortName = "60")
        val routeT25 = baseRoute.copy(id = "route-t25", gtfsRouteIds = setOf("gtfs-t25"), shortName = "T25")
        val routes   = listOf(routeK86, route60, routeT25)
        val routeIds = routes.mapTo(HashSet()) { it.id }
        val index    = TransitRouteIndex(version = "test", routes = routes)
        val tracker  = LiveBusTracker()

        fun pollAt(ts: Long, latOffset: Double) {
            val vehicles = routes.flatMapIndexed { rIdx, route ->
                (1..4).map { idx ->
                    rawVehicle(
                        vehicleId = "bus-${route.shortName}-$idx",
                        gtfsRouteId = route.gtfsRouteIds.first(),
                        lon = -74.0700,
                        lat = 4.6010 + ((rIdx * 4 + idx) * 0.0005) + latOffset,
                        ts = ts,
                    )
                }
            }
            tracker.ingestPositions(
                snapshot = GtfsRtPositionsSnapshot(
                    headerTimestampSeconds = ts,
                    fetchedAtEpochMillis = ts * 1_000L,
                    vehicles = vehicles,
                ),
                activeRouteIds = routeIds,
                routeIndex = index,
                directory = directory,
            )
        }

        pollAt(ts = 1_000L, latOffset = 0.0)
        pollAt(ts = 1_020L, latOffset = 0.0020)

        val state = tracker.projectState(
            activeRouteIds = routeIds,
            nowEpochMillis = 1_030_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )

        assertTrue(state.predictionEnabled)
        assertEquals(12, state.buses.size)
        state.buses.forEach { bus ->
            assertTrue(bus.isPredicted)
            assertTrue(bus.displayLat > bus.certainLat)
            assertTrue(bus.predictionTrailCoords.size >= 2)
        }
    }

    @Test
    fun disablesPredictionAndShowsOnlyRealPositionWhenMoreThanThreeUniqueRoutesAreTracked() {
        val (directory, _, baseRoute) = buildNorthboundCorridorFixture()
        val routeK86 = baseRoute.copy(id = "route-k86", gtfsRouteIds = setOf("gtfs-k86"), shortName = "K86")
        val route60  = baseRoute.copy(id = "route-60",  gtfsRouteIds = setOf("gtfs-60"),  shortName = "60")
        val routeT25 = baseRoute.copy(id = "route-t25", gtfsRouteIds = setOf("gtfs-t25"), shortName = "T25")
        val routeB27 = baseRoute.copy(id = "route-b27", gtfsRouteIds = setOf("gtfs-b27"), shortName = "B27")
        val routes   = listOf(routeK86, route60, routeT25, routeB27)
        val routeIds = routes.mapTo(HashSet()) { it.id }
        val index    = TransitRouteIndex(version = "test", routes = routes)
        val tracker  = LiveBusTracker()

        fun pollAt(ts: Long, latOffset: Double) {
            val vehicles = routes.mapIndexed { idx, route ->
                rawVehicle(
                    vehicleId = "bus-${route.shortName}",
                    gtfsRouteId = route.gtfsRouteIds.first(),
                    lon = -74.0700,
                    lat = 4.6010 + (idx * 0.0010) + latOffset,
                    ts = ts,
                )
            }
            tracker.ingestPositions(
                snapshot = GtfsRtPositionsSnapshot(
                    headerTimestampSeconds = ts,
                    fetchedAtEpochMillis = ts * 1_000L,
                    vehicles = vehicles,
                ),
                activeRouteIds = routeIds,
                routeIndex = index,
                directory = directory,
            )
        }

        pollAt(ts = 1_000L, latOffset = 0.0)
        pollAt(ts = 1_020L, latOffset = 0.0020)

        val state = tracker.projectState(
            activeRouteIds = routeIds,
            nowEpochMillis = 1_030_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )

        assertFalse(state.predictionEnabled)
        assertEquals(4, state.buses.size)
        state.buses.forEach { bus ->
            assertFalse(bus.isPredicted)
            assertEquals(bus.certainLon, bus.displayLon)
            assertEquals(bus.certainLat, bus.displayLat)
            assertTrue(bus.predictionTrailCoords.isEmpty())
        }
    }

    @Test
    fun keepsForwardCarriagewayAndRecoversOppositeSnapOnBidirectionalCorridor() {
        val stations = listOf(
            tmStation(1, "Sur",   4.6000, -74.0700),
            tmStation(2, "Norte", 4.6200, -74.0700),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())
        // Outbound northbound at lon=-74.0700, return southbound ~22 m west at lon=-74.0702.
        val bidirectionalPolyline = encodePolyline(
            listOf(
                -74.0700 to 4.6000,
                -74.0700 to 4.6200,
                -74.0702 to 4.6200,
                -74.0702 to 4.6000,
            ),
        )
        val stops = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:2", null),
        )
        val route = TransitRoute(
            id = "route-mk86",
            gtfsRouteIds = setOf("gtfs-mk86"),
            shortName = "MK86",
            longName = "Bidirectional Corridor",
            agency = TransitAgency.DUAL,
            colorHex = "#E91E63",
            stops = stops,
            encodedPolyline = bidirectionalPolyline,
            stopKeySet = setOf("tm:1", "tm:2"),
            wagonByStopKey = emptyMap(),
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(route))
        val tracker = LiveBusTracker()

        // Poll 1: GPS drifts slightly closer to the southbound return carriageway (-74.0702)
        // even though the bus is actually traveling north.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                vehicles = listOf(rawVehicle("bus-mk", "gtfs-mk86", -74.0702, 4.6040, 1_000L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        // Poll 2: bus advanced ~222 m north; GPS still slightly closer to southbound carriageway.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_020L,
                fetchedAtEpochMillis = 1_020_000L,
                vehicles = listOf(rawVehicle("bus-mk", "gtfs-mk86", -74.07015, 4.6060, 1_020L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        val stateAfterPoll2 = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_030_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )
        val busAfterPoll2 = stateAfterPoll2.buses.single()
        assertTrue(busAfterPoll2.isSnappedToRoute)
        assertTrue(busAfterPoll2.isPredicted)
        assertTrue(busAfterPoll2.displayLat > busAfterPoll2.certainLat)
        assertTrue(abs(busAfterPoll2.certainLon - (-74.0700)) < 0.00005)

        // Poll 3: bus continues north with slight drift toward opposite carriageway; must stay northbound.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_040L,
                fetchedAtEpochMillis = 1_040_000L,
                vehicles = listOf(rawVehicle("bus-mk", "gtfs-mk86", -74.07015, 4.6080, 1_040L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        val stateAfterPoll3 = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_050_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )
        val busAfterPoll3 = stateAfterPoll3.buses.single()
        assertTrue(busAfterPoll3.isPredicted)
        assertTrue(busAfterPoll3.displayLat > busAfterPoll3.certainLat)
        assertTrue(abs(busAfterPoll3.certainLon - (-74.0700)) < 0.00005)
    }

    @Test
    fun anchorsPredictionToRecentVehicleReportTimestampWithoutResettingOnUnchangedPoll() {
        val (directory, index, route) = buildNorthboundCorridorFixture()
        val tracker = LiveBusTracker()

        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6020, 990L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )
        // Poll 2 arrives at header=1026s with a GPS fix taken at ts=1010s (16s earlier).
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_026L,
                fetchedAtEpochMillis = 1_026_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6040, 1_010L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        val stateRightAfterPoll2 = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_026_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )
        val busAfterPoll2 = stateRightAfterPoll2.buses.single()
        assertTrue(busAfterPoll2.isPredicted)
        assertTrue(busAfterPoll2.predictedOffsetMeters > 100.0)

        // Poll 3 arrives 14s later (header=1040s) before the vehicle sends a newer GPS ping (ts still 1010s).
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_040L,
                fetchedAtEpochMillis = 1_040_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6040, 1_010L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )
        val stateAfterUnchangedPoll3 = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_040_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )
        val busAfterPoll3 = stateAfterUnchangedPoll3.buses.single()
        assertTrue(busAfterPoll3.isPredicted)
        assertTrue(busAfterPoll3.predictedOffsetMeters >= busAfterPoll2.predictedOffsetMeters)
    }

    @Test
    fun attachesSignedScheduleDelayFromTripUpdates() {
        val (directory, index, route) = buildNorthboundCorridorFixture()
        val tracker = LiveBusTracker()

        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                vehicles = listOf(
                    rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6030, 1_000L),
                ),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )
        tracker.ingestTripUpdates(
            GtfsRtTripUpdatesSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                updatesByVehicleId = mapOf(
                    "bus-1" to GtfsRtTripUpdate(
                        tripId = "trip-bus-1",
                        gtfsRouteId = "gtfs-b75",
                        vehicleId = "bus-1",
                        delaySeconds = 240,
                        nextStopSequence = 2,
                        nextStopId = "2",
                        timestampSeconds = 1_000L,
                    ),
                ),
                updatesByTripId = emptyMap(),
            ),
        )

        val state = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
        )

        assertEquals(240, state.buses.first().delaySeconds)
    }

    @Test
    fun freezesPredictionWhenPausedAndEmitsSpriteKeyBearingAndSelectionInGeoJsonMarkers() {
        val (directory, index, route) = buildNorthboundCorridorFixture()
        val tracker = LiveBusTracker()

        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_000L,
                fetchedAtEpochMillis = 1_000_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6020, 1_000L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_020L,
                fetchedAtEpochMillis = 1_020_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6040, 1_020L)),
            ),
            activeRouteIds = setOf(route.id),
            routeIndex = index,
            directory = directory,
        )

        val pausedState = tracker.projectState(
            activeRouteIds = setOf(route.id),
            nowEpochMillis = 1_030_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            isPaused = true,
        )

        assertTrue(pausedState.isPaused)
        assertFalse(pausedState.predictionEnabled)
        val bus = pausedState.buses.first()
        assertFalse(bus.isPredicted)
        assertEquals(bus.certainLon, bus.displayLon)
        assertEquals(bus.certainLat, bus.displayLat)

        val bundle = LiveBusGeoJson.buildBundle(
            buses = pausedState.buses,
            selectedVehicleId = null,
            followedVehicleId = "bus-1",
        )
        assertTrue(bundle.markersJson.contains("\"bearing\":"))
        assertTrue(bundle.markersJson.contains("\"isLightBody\":false"))
        assertTrue(bundle.markersJson.contains("\"isSelected\":true"))
        assertTrue(bundle.bodiesJson.contains("\"colorHex\":\"#D32F2F\""))
        assertTrue(bundle.detailsJson.contains("\"colorHex\":\"#263238\""))
        assertTrue(bundle.detailsJson.contains("\"colorHex\":\"#ECEFF1\""))
        assertTrue(bundle.detailsJson.contains("\"colorHex\":\"#1E293B\""))
    }

    @Test
    fun buildsDashedApproachingSegmentsForFirstAndTransferStationsFromClosestUpstreamBuses() {
        val stations = listOf(
            tmStation(1, "Origen",     4.6000, -74.0700),
            tmStation(2, "Boarding",   4.6100, -74.0700),
            tmStation(3, "Transfer",   4.6200, -74.0700),
            tmStation(4, "Destino",    4.6300, -74.0700),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())

        val routeA = TransitRoute(
            id = "route-a",
            gtfsRouteIds = setOf("gtfs-a"),
            shortName = "A10",
            longName = "Transfer",
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#D32F2F",
            stops = listOf(
                TransitRouteStop("tm:1", "A"),
                TransitRouteStop("tm:2", "B"),
                TransitRouteStop("tm:3", "C"),
            ),
            encodedPolyline = encodePolyline(
                listOf(
                    -74.0700 to 4.6000,
                    -74.0700 to 4.6100,
                    -74.0700 to 4.6200,
                ),
            ),
            stopKeySet = setOf("tm:1", "tm:2", "tm:3"),
            wagonByStopKey = mapOf("tm:1" to "A", "tm:2" to "B", "tm:3" to "C"),
        )
        val routeB = TransitRoute(
            id = "route-b",
            gtfsRouteIds = setOf("gtfs-b"),
            shortName = "B20",
            longName = "Destino",
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#1565C0",
            stops = listOf(
                TransitRouteStop("tm:2", "A"),
                TransitRouteStop("tm:3", "B"),
                TransitRouteStop("tm:4", "C"),
            ),
            encodedPolyline = encodePolyline(
                listOf(
                    -74.0700 to 4.6100,
                    -74.0700 to 4.6200,
                    -74.0700 to 4.6300,
                ),
            ),
            stopKeySet = setOf("tm:2", "tm:3", "tm:4"),
            wagonByStopKey = mapOf("tm:2" to "A", "tm:3" to "B", "tm:4" to "C"),
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(routeA, routeB))
        val tracker = LiveBusTracker()

        // On route A (target tm:2 at lat=4.6100):
        // - bus-a-far is upstream at 4.6020
        // - bus-a-close is upstream at 4.6070 (closest upstream -> must win!)
        // - bus-a-past already passed tm:2 at 4.6140 (must be ignored)
        // On route B (target tm:3 at lat=4.6200):
        // - bus-b-close is upstream at 4.6150 (must win for transfer leg 1!)
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 2_000L,
                fetchedAtEpochMillis = 2_000_000L,
                vehicles = listOf(
                    rawVehicle("bus-a-far",   "gtfs-a", -74.0700, 4.6020, 2_000L),
                    rawVehicle("bus-a-close", "gtfs-a", -74.0700, 4.6070, 2_000L),
                    rawVehicle("bus-a-past",  "gtfs-a", -74.0700, 4.6140, 2_000L),
                    rawVehicle("bus-b-close", "gtfs-b", -74.0700, 4.6150, 2_000L),
                ),
            ),
            activeRouteIds = setOf(routeA.id, routeB.id),
            routeIndex = index,
            directory = directory,
        )

        val state = tracker.projectState(
            activeRouteIds = setOf(routeA.id, routeB.id),
            nowEpochMillis = 2_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            approachingTargets = listOf(
                ApproachingLegTarget(legIndex = 0, routeId = routeA.id, stopKey = "tm:2", stopName = "Boarding"),
                ApproachingLegTarget(legIndex = 1, routeId = routeB.id, stopKey = "tm:3", stopName = "Transfer"),
            ),
            routeIndex = index,
        )

        assertEquals(2, state.approachingSegments.size)

        val leg0 = state.approachingSegments.first { it.legIndex == 0 }
        assertEquals("bus-a-close", leg0.vehicleId)
        assertEquals("tm:2", leg0.stopKey)
        assertTrue(leg0.coords.size >= 2)
        assertTrue(abs(leg0.coords.first().second - 4.6070) < 0.0005)
        assertTrue(abs(leg0.coords.last().second  - 4.6100) < 0.0005)

        val leg1 = state.approachingSegments.first { it.legIndex == 1 }
        assertEquals("bus-b-close", leg1.vehicleId)
        assertEquals("tm:3", leg1.stopKey)
        assertTrue(leg1.coords.size >= 2)
        assertTrue(abs(leg1.coords.first().second - 4.6150) < 0.0005)
        assertTrue(abs(leg1.coords.last().second  - 4.6200) < 0.0005)

        val bundle = LiveBusGeoJson.buildBundle(
            buses = state.buses,
            selectedVehicleId = null,
            approachingSegments = state.approachingSegments,
        )
        assertTrue(bundle.approachingSegmentsJson.contains("\"vehicleId\":\"bus-a-close\""))
        assertTrue(bundle.approachingSegmentsJson.contains("\"vehicleId\":\"bus-b-close\""))
        assertTrue(bundle.approachingSegmentsJson.contains("\"colorHex\":\"#D32F2F\""))
        assertTrue(bundle.approachingSegmentsJson.contains("\"colorHex\":\"#1565C0\""))
    }

    @Test
    fun reportsInactiveTrackedRoutesAndFormatsStatusPillLabel() {
        val (directory, _, routeB75) = buildNorthboundCorridorFixture()
        val routeH15 = routeB75.copy(
            id = "route-h15",
            gtfsRouteIds = setOf("gtfs-h15"),
            shortName = "H15",
            longName = "Portal Tunal",
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(routeB75, routeH15))
        val tracker = LiveBusTracker()

        // Snapshot where only B75 has an active bus and H15 has none.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 3_000L,
                fetchedAtEpochMillis = 3_000_000L,
                vehicles = listOf(rawVehicle("bus-1", "gtfs-b75", -74.0700, 4.6050, 3_000L)),
            ),
            activeRouteIds = setOf(routeB75.id, routeH15.id),
            routeIndex = index,
            directory = directory,
        )

        val multiState = tracker.projectState(
            activeRouteIds = setOf(routeB75.id, routeH15.id),
            nowEpochMillis = 3_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            routeIndex = index,
        )
        assertEquals(listOf("H15"), multiState.inactiveRouteShortNames)
        assertEquals(1, multiState.inactiveRoutes.size)
        assertEquals(routeH15.id, multiState.inactiveRoutes.first().routeId)
        assertEquals(routeH15.colorHex, multiState.inactiveRoutes.first().colorHex)
        assertEquals(
            "Sin buses activos: H15",
            formatInactiveLiveRoutesLabel(
                trackedRouteCount = multiState.trackedRouteIds.size,
                inactiveRouteShortNames = multiState.inactiveRouteShortNames,
            ),
        )

        // Single tracked route with zero buses suppresses route name for a cleaner pill.
        val singleInactive = tracker.projectState(
            activeRouteIds = setOf(routeH15.id),
            nowEpochMillis = 3_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            routeIndex = index,
        )
        assertEquals(listOf("H15"), singleInactive.inactiveRouteShortNames)
        assertEquals(
            "Sin buses activos",
            formatInactiveLiveRoutesLabel(
                trackedRouteCount = singleInactive.trackedRouteIds.size,
                inactiveRouteShortNames = singleInactive.inactiveRouteShortNames,
            ),
        )

        // Loading or error states must hide inactive route pill until real data arrives.
        val loadingState = tracker.projectState(
            activeRouteIds = setOf(routeH15.id),
            nowEpochMillis = 3_005_000L,
            directory = directory,
            isLoading = true,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            routeIndex = index,
        )
        assertTrue(loadingState.inactiveRouteShortNames.isEmpty())

        // Label formatting caps visible route badges at 2 and summarizes overflow with +N.
        assertEquals(
            "Sin buses activos: A10, B20",
            formatInactiveLiveRoutesLabel(3, listOf("A10", "B20")),
        )
        assertEquals(
            "Sin buses activos: A10, B20 +2",
            formatInactiveLiveRoutesLabel(4, listOf("A10", "B20", "C30", "D40")),
        )
        assertEquals(null, formatInactiveLiveRoutesLabel(2, emptyList()))
    }

    @Test
    fun snapsCicloviaDetourBusOntoVariantPolylineAndUsesDetourStops() {
        val stations = listOf(
            tmStation(1, "Inicio",       4.6000, -74.0700),
            tmStation(2, "Cra 7 Regular", 4.6100, -74.0700),
            tmStation(3, "Desvio Cra 13", 4.6100, -74.0740), // ~444 m west of regular corridor
            tmStation(4, "Destino",      4.6200, -74.0700),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())
        val regularPoly = encodePolyline(
            listOf(
                -74.0700 to 4.6000,
                -74.0700 to 4.6100,
                -74.0700 to 4.6200,
            ),
        )
        val cicloviaPoly = encodePolyline(
            listOf(
                -74.0700 to 4.6000,
                -74.0740 to 4.6100,
                -74.0700 to 4.6200,
            ),
        )
        val regularStops = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:2", null),
            TransitRouteStop("tm:4", null),
        )
        val cicloviaStops = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:3", null),
            TransitRouteStop("tm:4", null),
        )
        val route = TransitRoute(
            id = "13179",
            gtfsRouteIds = setOf("13179", "13821"),
            shortName = "MK86",
            longName = "M86 KR 7 CLL 107A || K86 Portal ElDorado",
            agency = TransitAgency.DUAL,
            colorHex = "#E91E63",
            stops = regularStops,
            encodedPolyline = regularPoly,
            stopKeySet = regularStops.mapTo(HashSet()) { it.stopKey },
            wagonByStopKey = emptyMap(),
            aliasShortNames = setOf("M86", "K86"),
            variantGeometriesByGtfsId = mapOf(
                "13821" to RouteVariantGeometry(
                    stops = cicloviaStops,
                    encodedPolyline = cicloviaPoly,
                ),
            ),
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(route))
        val tracker = LiveBusTracker()

        // Bus is physically on the Ciclovía detour (~444 m off regular polyline) approaching tm:3.
        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_700_000_000L,
                fetchedAtEpochMillis = 1_700_000_000_000L,
                vehicles = listOf(
                    rawVehicle(
                        vehicleId = "v-ciclo",
                        gtfsRouteId = "13821",
                        lon = -74.0736,
                        lat = 4.6090,
                        ts = 1_700_000_000L,
                    ),
                ),
            ),
            activeRouteIds = setOf("13179"),
            routeIndex = index,
            directory = directory,
        )

        val stateOnDetourStop = tracker.projectState(
            activeRouteIds = setOf("13179"),
            nowEpochMillis = 1_700_000_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            boardingStopKey = "tm:3",
            boardingStopName = "Desvio Cra 13",
            routeIndex = index,
        )

        assertEquals(1, stateOnDetourStop.buses.size)
        val bus = stateOnDetourStop.buses.first()
        assertTrue(bus.isSnappedToRoute)
        assertEquals("13821", bus.gtfsRouteId)
        assertEquals("tm:3", bus.nextStopKey)
        assertEquals("Desvio Cra 13", bus.nextStopName)
        assertEquals("v-ciclo", stateOnDetourStop.upcomingBoardingArrival?.bus?.vehicleId)

        // Regular-only stop closed during Ciclovía should NOT falsely report the detoured bus arriving.
        val stateOnClosedRegularStop = tracker.projectState(
            activeRouteIds = setOf("13179"),
            nowEpochMillis = 1_700_000_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            boardingStopKey = "tm:2",
            boardingStopName = "Cra 7 Regular",
            routeIndex = index,
        )
        assertEquals(null, stateOnClosedRegularStop.upcomingBoardingArrival)
    }

    @Test
    fun flagsPostCicloviaDetourWarningOnlyWhenCicloviaModeIsOff() {
        val (directory, _, baseRoute) = buildNorthboundCorridorFixture()
        val route = baseRoute.copy(
            id = "13179",
            gtfsRouteIds = setOf("13179", "13821"),
            shortName = "MK86",
            cicloviaGtfsIds = setOf("13821"),
            variantGeometriesByGtfsId = mapOf(
                "13821" to RouteVariantGeometry(
                    stops = baseRoute.stops,
                    encodedPolyline = baseRoute.encodedPolyline,
                    kind = RouteVariantKind.CICLOVIA,
                ),
            ),
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(route))
        val tracker = LiveBusTracker()

        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = 1_700_000_000L,
                fetchedAtEpochMillis = 1_700_000_000_000L,
                vehicles = listOf(rawVehicle("v-post-ciclo", "13821", -74.0700, 4.6050, 1_700_000_000L)),
            ),
            activeRouteIds = setOf("13179"),
            routeIndex = index,
            directory = directory,
        )

        val state = tracker.projectState(
            activeRouteIds = setOf("13179"),
            nowEpochMillis = 1_700_000_005_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            routeIndex = index,
        )

        val bus = state.buses.single()
        assertTrue(bus.isCicloviaDetourBus)

        val bundleModeOff = LiveBusGeoJson.buildBundle(
            buses = state.buses,
            selectedVehicleId = null,
            isCicloviaModeActive = false,
        )
        assertTrue(bundleModeOff.markersJson.contains("\"showCicloviaWarning\":true"))

        val bundleModeOn = LiveBusGeoJson.buildBundle(
            buses = state.buses,
            selectedVehicleId = null,
            isCicloviaModeActive = true,
        )
        assertTrue(bundleModeOn.markersJson.contains("\"showCicloviaWarning\":false"))
    }

    @OptIn(ExperimentalTime::class)
    @Test
    fun marksRearmostBusAsLastBusOfDayWhenRouteIsClosingAndEmitsLastBusLabel() {
        val (directory, _, baseRoute) = buildNorthboundCorridorFixture()
        val closingRoute = baseRoute.copy(
            schedule = RouteSchedule(
                weekday = TimeWindowMinutes(startMinute = 5 * 60, endMinute = 23 * 60),
            ),
        )
        val index   = TransitRouteIndex(version = "test", routes = listOf(closingRoute))
        val tracker = LiveBusTracker()

        // Wednesday 2026-08-19 22:50 Bogotá (10 min before close -> ClosingSoon)
        val closingInstant = LocalDateTime(2026, 8, 19, 22, 50)
            .toInstant(BogotaTransitCalendar.bogotaTimeZone)
        val closingEpochSec    = closingInstant.epochSeconds
        val closingEpochMillis = closingInstant.toEpochMilliseconds()

        tracker.ingestPositions(
            snapshot = GtfsRtPositionsSnapshot(
                headerTimestampSeconds = closingEpochSec,
                fetchedAtEpochMillis = closingEpochMillis,
                vehicles = listOf(
                    rawVehicle("bus-rear",  "gtfs-b75", -74.0700, 4.6020, closingEpochSec),
                    rawVehicle("bus-front", "gtfs-b75", -74.0700, 4.6150, closingEpochSec),
                ),
            ),
            activeRouteIds = setOf(closingRoute.id),
            routeIndex = index,
            directory = directory,
        )

        val state = tracker.projectState(
            activeRouteIds = setOf(closingRoute.id),
            nowEpochMillis = closingEpochMillis + 5_000L,
            directory = directory,
            isLoading = false,
            isRefreshing = false,
            errorMessage = null,
            selectedVehicleId = null,
            isCustomServer = false,
            routeIndex = index,
        )

        assertEquals(2, state.liveBusCountByRouteId[closingRoute.id])
        val rear  = state.buses.first { it.vehicleId == "bus-rear" }
        val front = state.buses.first { it.vehicleId == "bus-front" }
        assertTrue(rear.isLastBusOfDay)
        assertFalse(front.isLastBusOfDay)

        val bundle = LiveBusGeoJson.buildBundle(
            buses = state.buses,
            selectedVehicleId = null,
        )
        assertTrue(bundle.markersJson.contains("\"isLastBusOfDay\":true"))
        assertTrue(bundle.markersJson.contains(" · Último"))
        assertTrue(bundle.bodiesJson.contains("\"isLastBusOfDay\":true"))
    }

    private fun buildNorthboundCorridorFixture(): Triple<TransitStopDirectory, TransitRouteIndex, TransitRoute> {
        val stations = listOf(
            tmStation(1, "Sur",    4.6000, -74.0700),
            tmStation(2, "Centro", 4.6100, -74.0700),
            tmStation(3, "Norte",  4.6200, -74.0700),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())
        val polyline  = encodePolyline(
            listOf(
                -74.0700 to 4.6000,
                -74.0700 to 4.6100,
                -74.0700 to 4.6200,
            ),
        )
        val stops = listOf(
            TransitRouteStop("tm:1", "A"),
            TransitRouteStop("tm:2", "B"),
            TransitRouteStop("tm:3", "C"),
        )
        val route = TransitRoute(
            id = "route-b75",
            gtfsRouteIds = setOf("gtfs-b75"),
            shortName = "B75",
            longName = "Portal Norte",
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#D32F2F",
            stops = stops,
            encodedPolyline = polyline,
            stopKeySet = stops.mapTo(HashSet()) { it.stopKey },
            wagonByStopKey = stops.associate { it.stopKey to it.wagonHint.orEmpty() },
        )
        val index = TransitRouteIndex(version = "test", routes = listOf(route))
        return Triple(directory, index, route)
    }

    private fun tmStation(
        id: Int,
        name: String,
        lat: Double,
        lon: Double,
    ) = TmStationEntity(
        objectId = id,
        stationNumber = id.toString(),
        name = name,
        trunkLine = "Caracas",
        trunkId = "A",
        address = "Cra 7",
        stationType = 2,
        wagonCount = 2,
        hasBikeParking = false,
        bikeCapacity = 0,
        hasWifi = false,
        latitude = lat,
        longitude = lon,
    )

    private fun rawVehicle(
        vehicleId: String,
        gtfsRouteId: String,
        lon: Double,
        lat: Double,
        ts: Long,
    ) = GtfsRtVehiclePosition(
        vehicleId = vehicleId,
        label = "T1001",
        licensePlate = "ABC123",
        gtfsRouteId = gtfsRouteId,
        tripId = "trip-$vehicleId",
        latitude = lat,
        longitude = lon,
        bearingDegrees = null,
        speedMetersPerSecond = null,
        currentStopSequence = null,
        stopId = null,
        timestampSeconds = ts,
    )

    private fun encodePolyline(coords: List<Pair<Double, Double>>): String {
        val sb = StringBuilder()
        var prevLat = 0
        var prevLon = 0
        coords.forEach { (lon, lat) ->
            val latE5 = (lat * 1e5).toInt()
            val lonE5 = (lon * 1e5).toInt()
            encodeSigned(latE5 - prevLat, sb)
            encodeSigned(lonE5 - prevLon, sb)
            prevLat = latE5
            prevLon = lonE5
        }
        return sb.toString()
    }

    private fun encodeSigned(delta: Int, out: StringBuilder) {
        var v = if (delta < 0) (delta shl 1).inv() else (delta shl 1)
        while (v >= 0x20) {
            out.append((((0x20 or (v and 0x1F)) + 63)).toChar())
            v = v ushr 5
        }
        out.append((v + 63).toChar())
    }
}
