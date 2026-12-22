package com.feraxhp.tlr.viewModel

import kotlin.test.assertNotNull
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.realtime.GtfsRtPositionsSnapshot
import com.feraxhp.tlr.transit.realtime.GtfsRtVehiclePosition
import com.feraxhp.tlr.transit.realtime.RealtimeFetchResult
import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute

import kotlin.time.Clock


class MapVMRealtimeAlertsAndEdgeCasesTest {

    @Test
    fun hidesActiveFavoriteJourneyWhenInactiveAndClearsActiveFavoritePointer() = withMapVM {
        val candidate = FavoriteCandidate.Journey(
            journeyId = "direct:101",
            stopKeys = listOf("tm:1001", "tm:1003"),
            originName = "Héroes",
            destinationName = "Portal Norte",
            legs = listOf(
                SavedJourneyLeg(
                    fromStopKey = "tm:1001",
                    toStopKey = "tm:1003",
                    fromStopName = "Héroes",
                    toStopName = "Portal Norte",
                    routeId = "101",
                    routeShortName = "B12",
                    routeColorHex = "#1E88E5",
                ),
            ),
        )
        val fav = vm.addFavorite(candidate) as TransitFavorite.Journey
        vm.openFavorite(fav)
        vm.selectionState.awaitMatching { it.activeJourney?.id == "direct:101" }
        assertEquals(fav.id, vm.activeFavoriteJourney.awaitMatching { it?.id == fav.id }?.id)

        vm.hideInactiveRoutes(setOf("101"))
        val afterHide = vm.selectionState.awaitMatching { it.activeJourney == null }
        assertNull(afterHide.activeJourney)
        assertNull(vm.activeFavoriteJourney.awaitMatching { it == null })
    }

    @Test
    fun emitsFavoriteServiceAlertWhenCicloviaDetourAffectsSavedRoute() = withMapVM {
        val mk86Fav = vm.addFavorite(
            candidate = FavoriteCandidate.Route(
                routeId = "13522",
                shortName = "MK86",
                longName = "M86 Hda Santa Barbara || K86 Aeropuerto",
                colorHex = "#D32F2F",
                agencyLabel = "Dual",
            ),
        )

        vm.setCicloviaOverride(CicloviaOverride.FORCE_ON)
        vm.cicloviaStatus.awaitMatching { it.isEffectiveActive }

        val alerts = vm.favoriteServiceAlerts.awaitMatching { mk86Fav.id in it }
        val alert  = alerts[mk86Fav.id]
        assertNotNull(alert)
        assertTrue(alert.affectedByCiclovia)
        assertTrue(alert.hasAnyAlert)
    }

    @Test
    fun buildsSelectionGeoJsonForPointModeSitpDestinationRadiusAndTmOnlyFiltering() = withMapVM {
        // Point-to-point mode populates radius polygons and destination pin GeoJSON.
        vm.onMapPointSelected(longitude = -74.0600, latitude = 4.6680)
        vm.onMapPointSelected(longitude = -74.0460, latitude = 4.7540)
        val pointGeoJson = vm.selectionGeoJson.awaitMatching {
            it.radiusJson.contains("Polygon") && it.pinsJson.contains("Point")
        }
        assertTrue(pointGeoJson.radiusJson.contains("Polygon"))
        assertTrue(pointGeoJson.pinsJson.contains("Point"))

        // SITP mode with non-zero destination radius renders destination search circle.
        vm.clearSelection()
        vm.onStopTapped("sitp:001A00")
        vm.onStopTapped("sitp:002A00")
        vm.setSitpDestinationRadius(300)
        val sitpRadiusGeoJson = vm.selectionGeoJson.awaitMatching { it.radiusJson.contains("Polygon") }
        assertTrue(sitpRadiusGeoJson.radiusJson.contains("Polygon"))

        // TM-only mode strips SITP stops from highlighted route stops in stopsJson.
        vm.clearSelection()
        vm.onStopTapped("tm:1001")
        vm.onStopTapped("tm:1002")
        val tmOnlyGeoJson = vm.selectionGeoJson.awaitMatching {
            it.stopsJson.contains("tm:1001") && it.stopsJson.contains("tm:1002")
        }
        assertFalse(tmOnlyGeoJson.stopsJson.contains("sitp:"))
    }

    @Test
    fun entersPointModeDirectlyOnLongPressAndHandlesEdgeNoOpsForSwapDismissAndRecalculate() = withMapVM {
        // swapPointAnchors and recalculateActiveFavoriteJourney must be safe no-ops when inactive.
        vm.swapPointAnchors()
        vm.recalculateActiveFavoriteJourney()
        assertFalse(vm.selectionState.value.pointSearch.isActive)
        assertNull(vm.recalculatingFavorite.value)

        // Long-pressing outside point mode enters point mode directly and sets ORIGIN.
        vm.onMapPointSelected(longitude = -74.0600, latitude = 4.6680, explicitLabel = "Casa")
        val entered = vm.selectionState.awaitMatching { it.pointSearch.isActive }
        assertEquals("Casa", entered.pointSearch.origin?.label)
        assertEquals(PointSearchRole.DESTINATION, entered.pointSearch.activePickingRole)

        // dismissSheet + showSheet round-trip.
        vm.dismissSheet()
        assertTrue(vm.selectionState.awaitMatching { it.isSheetDismissed }.isSheetDismissed)
        vm.showSheet()
        assertFalse(vm.selectionState.awaitMatching { !it.isSheetDismissed }.isSheetDismissed)

        // Deleting a favorite while it is being recalculated clears recalculatingFavorite.
        val fav = vm.addFavorite(
            FavoriteCandidate.Journey(
                journeyId = "direct:101",
                stopKeys = listOf("tm:1001", "tm:1003"),
                originName = "Héroes",
                destinationName = "Portal Norte",
                legs = listOf(
                    SavedJourneyLeg(
                        fromStopKey = "tm:1001",
                        toStopKey = "tm:1003",
                        fromStopName = "Héroes",
                        toStopName = "Portal Norte",
                        routeId = "101",
                        routeShortName = "B12",
                        routeColorHex = "#1E88E5",
                    ),
                ),
            ),
        ) as TransitFavorite.Journey
        vm.openFavorite(fav)
        vm.activeFavoriteJourney.awaitMatching { it?.id == fav.id }
        vm.recalculateActiveFavoriteJourney()
        vm.recalculatingFavorite.awaitMatching { it?.id == fav.id }

        vm.dismissRecalculatingFavorite()
        assertNull(vm.recalculatingFavorite.awaitMatching { it == null })

        vm.openFavorite(fav)
        vm.activeFavoriteJourney.awaitMatching { it?.id == fav.id }
        vm.recalculateActiveFavoriteJourney()
        vm.recalculatingFavorite.awaitMatching { it?.id == fav.id }
        assertTrue(vm.deleteFavorite(fav.id))
        assertNull(vm.recalculatingFavorite.awaitMatching { it == null })
    }

    @Test
    fun wiresRealtimeCoordinatorControlsAndTrackedGtfsIdsCorrectly() = withMapVM {
        val nowMillis  = Clock.System.now().toEpochMilliseconds()
        val nowSeconds = nowMillis / 1_000L
        realtimeApi.positionsProvider = {
            RealtimeFetchResult.Updated(
                GtfsRtPositionsSnapshot(
                    headerTimestampSeconds = nowSeconds,
                    fetchedAtEpochMillis = nowMillis,
                    vehicles = listOf(
                        GtfsRtVehiclePosition(
                            vehicleId = "VEH-99",
                            label = "K86-01",
                            licensePlate = "WXY123",
                            gtfsRouteId = "13599",
                            tripId = "trip-mk86-1",
                            latitude = 4.6685,
                            longitude = -74.0601,
                            bearingDegrees = 10f,
                            speedMetersPerSecond = 8f,
                            currentStopSequence = 1,
                            stopId = "1001",
                            timestampSeconds = nowSeconds,
                        ),
                    ),
                ),
            )
        }

        vm.setRealtimePollingActive(isForeground = true)
        vm.openRouteDetail("13522")
        vm.selectionState.awaitMatching { it.inspectedRoute?.route?.id == "13522" }

        // Wait until LiveBusCoordinator polls MK86's GTFS IDs (`13522`, `13599`) and projects VEH-99.
        val liveState = vm.liveBusState.awaitMatching { state ->
            state.buses.any { it.vehicleId == "VEH-99" }
        }
        assertTrue(realtimeApi.requestedRouteIdSets.any { ids -> ("13522" in ids) && ("13599" in ids) })
        assertEquals("13522", liveState.buses.first { it.vehicleId == "VEH-99" }.route.id)
        assertTrue(vm.liveBusGeoJson.awaitMatching { it.markersJson.contains("VEH-99") }.markersJson.contains("VEH-99"))

        vm.toggleRealtimePaused()
        assertTrue(vm.liveBusState.awaitMatching { it.isPaused }.isPaused)
        vm.toggleRealtimePaused()
        assertFalse(vm.liveBusState.awaitMatching { !it.isPaused }.isPaused)

        vm.followLiveBus("VEH-99")
        assertEquals("VEH-99", vm.liveBusState.awaitMatching { it.followedVehicleId == "VEH-99" }.followedVehicleId)
        vm.toggleFollowLiveBus("VEH-99")
        assertNull(vm.liveBusState.awaitMatching { it.followedVehicleId == null }.followedVehicleId)
        vm.followLiveBus("VEH-99")
        vm.liveBusState.awaitMatching { it.followedVehicleId == "VEH-99" }
        vm.stopFollowingLiveBus()
        assertNull(vm.liveBusState.awaitMatching { it.followedVehicleId == null }.followedVehicleId)

        vm.setRealtimePollingActive(isForeground = false)
    }

    @Test
    fun scoresRouteMatchesInStrictPriorityOrderAndSearchesByStationNumberCenefaAndAddress() = withMapVM {
        val route = TransitRoute(
            id = "900",
            gtfsRouteIds = setOf("900"),
            shortName = "MK86",
            longName = "Norte Aeropuerto El Dorado",
            agency = TransitAgency.DUAL,
            colorHex = "#D32F2F",
            stops = emptyList(),
            encodedPolyline = "",
            stopKeySet = emptySet(),
            wagonByStopKey = emptyMap(),
            aliasShortNames = setOf("M86", "K86", "Z99"),
        )

        assertEquals(0, scoreRouteSearchMatch(route, "mk86"))
        assertEquals(1, scoreRouteSearchMatch(route, "m86"))
        assertEquals(2, scoreRouteSearchMatch(route, "mk8"))
        assertEquals(3, scoreRouteSearchMatch(route, "m8"))
        assertEquals(4, scoreRouteSearchMatch(route, "86"))
        assertEquals(5, scoreRouteSearchMatch(route, "99"))
        assertEquals(6, scoreRouteSearchMatch(route, "norte"))
        assertEquals(7, scoreRouteSearchMatch(route, "dorado"))
        assertNull(scoreRouteSearchMatch(route, "zz999"))

        // Station number match (`1001` -> Héroes).
        vm.updateSearchQuery("1001")
        assertEquals("Héroes", vm.searchResults.awaitMatching { it.query == "1001" }.stops.firstOrNull()?.name)

        // SITP cenefa match (`001A00` -> Parque El Virrey).
        vm.updateSearchQuery("001a00")
        assertEquals(
            "Parque El Virrey",
            vm.searchResults.awaitMatching { it.query == "001a00" }.stops.firstOrNull()?.name,
        )

        // Address match (`Villavicencio` -> Portal Américas).
        vm.updateSearchQuery("villavicencio")
        assertEquals(
            "Portal Américas",
            vm.searchResults.awaitMatching { it.query == "villavicencio" }.stops.firstOrNull()?.name,
        )
    }
}
