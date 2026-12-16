package com.feraxhp.tlr.transit.realtime

import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRouteStop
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
    fun disablesPredictionAndShowsOnlyRealPositionWhenMoreThanThreeBusesAreVisible() {
        val (directory, index, route) = buildNorthboundCorridorFixture()
        val tracker = LiveBusTracker()

        fun pollAt(ts: Long, latOffset: Double) {
            val vehicles = (1..4).map { idx ->
                rawVehicle(
                    vehicleId = "bus-$idx",
                    gtfsRouteId = "gtfs-b75",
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
                activeRouteIds = setOf(route.id),
                routeIndex = index,
                directory = directory,
            )
        }

        pollAt(ts = 1_000L, latOffset = 0.0)
        pollAt(ts = 1_020L, latOffset = 0.0020)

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
