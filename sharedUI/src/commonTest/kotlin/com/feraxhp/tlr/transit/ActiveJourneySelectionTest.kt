package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.data.entities.TmStationEntity


class ActiveJourneySelectionTest {

    @Test
    fun tracksLiveRoutesStrictlyOnInspectedPinnedShowAllOrActiveJourney() {
        val (directory, index) = buildFixture()

        val singleStopIdle = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val singleStopShowAll = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = true,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val previewingBase = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val directId = previewingBase.directJourneys.first().id
        val previewingJourney = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = setOf(directId),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val committedJourney = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:3"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = setOf(directId),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            activeJourneyId = directId,
        )

        assertTrue(singleStopIdle.liveTrackedRouteIds.isEmpty())
        assertEquals(setOf("r_direct", "r_leg1"), singleStopShowAll.liveTrackedRouteIds)
        assertNull(previewingJourney.activeJourney)
        assertTrue(previewingJourney.liveTrackedRouteIds.isEmpty())
        val active = assertNotNull(committedJourney.activeJourney)
        assertEquals(setOf("r_direct"), committedJourney.liveTrackedRouteIds)
        assertEquals(
            listOf(
                ActiveJourneyStopRole.BOARDING,
                ActiveJourneyStopRole.INTERMEDIATE,
                ActiveJourneyStopRole.ALIGHTING,
            ),
            active.legs.first().stops.map { it.role },
        )
    }

    @Test
    fun allowsSwitchingTransferLegRouteInsideActiveJourney() {
        val (directory, index) = buildFixture()

        val initial = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:4"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = emptySet(),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
        )
        val hubId = initial.transferHubGroups.first().id

        val activeDefault = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:4"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = setOf(hubId),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            activeJourneyId = hubId,
        )
        val activeSwapped = TransitSelectionEngine.compute(
            selectedStopKeys = listOf("tm:1", "tm:4"),
            pinnedRouteIds = emptySet(),
            showAllSingleStopRoutes = false,
            selectedJourneyIds = setOf(hubId),
            inspectedRouteId = null,
            isSheetDismissed = false,
            directory = directory,
            routeIndex = index,
            activeJourneyId = hubId,
            activeJourneyLegRouteOverrides = mapOf(1 to "r_leg2_alt"),
        )

        val defaultDetail = assertNotNull(activeDefault.activeJourney)
        val swappedDetail = assertNotNull(activeSwapped.activeJourney)
        assertEquals(2, defaultDetail.legs.size)
        assertEquals("r_leg2_alt", swappedDetail.legs[1].activeRoute.id)
        assertTrue("r_leg2_alt" in activeSwapped.liveTrackedRouteIds)
    }

    private fun buildFixture(): Pair<TransitStopDirectory, TransitRouteIndex> {
        fun tmStation(id: Int, name: String, lat: Double, lon: Double) = TmStationEntity(
            objectId = id,
            stationNumber = id.toString(),
            name = name,
            trunkLine = "Caracas",
            trunkId = "A",
            address = "Cll $id",
            stationType = 2,
            wagonCount = 2,
            hasBikeParking = false,
            bikeCapacity = 0,
            hasWifi = false,
            latitude = lat,
            longitude = lon,
        )

        val stations = listOf(
            tmStation(1, "Uno",    4.60, -74.07),
            tmStation(2, "Dos",    4.61, -74.07),
            tmStation(3, "Tres",   4.62, -74.07),
            tmStation(4, "Cuatro", 4.63, -74.07),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())

        fun route(id: String, shortName: String, stopKeys: List<String>) = TransitRoute(
            id = id,
            gtfsRouteIds = setOf(id),
            shortName = shortName,
            longName = shortName,
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#D32F2F",
            stops = stopKeys.map { TransitRouteStop(it, null) },
            encodedPolyline = "",
            stopKeySet = stopKeys.toSet(),
            wagonByStopKey = emptyMap(),
        )

        val index = TransitRouteIndex(
            version = "test",
            routes = listOf(
                route("r_direct",   "B10", listOf("tm:1", "tm:2", "tm:3")),
                route("r_leg1",     "B11", listOf("tm:1", "tm:2")),
                route("r_leg2",     "B20", listOf("tm:2", "tm:4")),
                route("r_leg2_alt", "B21", listOf("tm:2", "tm:3", "tm:4")),
            ),
        )
        return directory to index
    }
}
