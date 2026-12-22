package com.feraxhp.tlr.viewModel

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.sync.GtfsPublishedMeta
import com.feraxhp.tlr.transit.realtime.OFFICIAL_GTFS_RT_BASE_URL
import com.feraxhp.tlr.transit.TransitServiceMode
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.map.location.UserLocation


class MapVMFavoritesSearchAndSettingsTest {

    @Test
    fun filtersOrphanSitpStopsFromCacheSummaryDirectoryAndSearch() = withMapVM {
        // Seeded 6 SITP stops, but sitp:004A00 ("Paradero Sin Rutas") serves zero GTFS routes.
        val summary = vm.transitCacheSummary.awaitMatching { it.sitpStopsCount == 5 }
        assertEquals(5, summary.tmStationsCount)
        assertEquals(5, summary.sitpStopsCount)
        assertEquals(5, summary.routesCount)
        assertTrue(summary.hasCachedData)

        assertNotNull(vm.findStopByKey("sitp:001A00"))
        assertNull(vm.findStopByKey("sitp:004A00"))

        vm.updateSearchQuery("Sin Rutas")
        val results = vm.searchResults.awaitMatching { it.query == "Sin Rutas" }
        assertTrue(results.isEmpty)
    }

    @Test
    fun searchesRoutesAndStopsAccentInsensitivelyWithRankingAndTmOnlyFilter() = withMapVM {
        // Accent-insensitive station search: "heroes" matches "Héroes", "tibanica" matches "Tibanicá Sur".
        vm.updateSearchQuery("heroes")
        val heroesHits = vm.searchResults.awaitMatching { it.query == "heroes" }
        assertEquals("Héroes", heroesHits.stops.firstOrNull()?.name)

        // Paired route alias search: "M86" matches MK86 via aliasShortNames.
        vm.updateSearchQuery("m86")
        val aliasHits = vm.searchResults.awaitMatching { it.query == "m86" }
        assertEquals("MK86", aliasHits.routes.firstOrNull()?.shortName)

        // Selecting a TM station turns on TM-only search filtering (hiding SITP stops like "Tibanicá Sur").
        vm.onStopTapped("tm:1001")
        vm.selectionState.awaitMatching { it.isTmOnlyMode }
        vm.updateSearchQuery("tibanica")
        val tmFiltered = vm.searchResults.awaitMatching { (it.query == "tibanica") && it.isTmOnlyFiltered }
        assertTrue(tmFiltered.stops.isEmpty())

        // Clearing selection restores SITP stops in search results.
        vm.clearSelection()
        vm.selectionState.awaitMatching { it.selectedStops.isEmpty() }
        val unfiltered = vm.searchResults.awaitMatching { (it.query == "tibanica") && !it.isTmOnlyFiltered }
        assertEquals("Tibanicá Sur", unfiltered.stops.firstOrNull()?.name)

        // Whitespace-only or cleared query returns empty results.
        vm.updateSearchQuery("   ")
        assertTrue(vm.searchResults.awaitMatching { it.query.isEmpty() }.isEmpty)
        vm.clearSearchQuery()
        assertEquals("", vm.searchQuery.value)
    }

    @Test
    fun ranksNearbyStopsCapsAtFiveHandlesInvalidGpsAndRespectsTmOnlyFilter() = withMapVM {
        assertTrue(vm.nearbyStops.value.isEmpty())

        // Non-finite GPS coordinates produce empty nearby stops without throwing.
        vm.updateUserLocation(UserLocation(latitude = Double.NaN, longitude = -74.0600))
        assertTrue(vm.nearbyStops.value.isEmpty())

        // Valid GPS right next to Héroes returns up to 5 stops strictly sorted by ascending distance.
        vm.updateUserLocation(UserLocation(latitude = 4.6681, longitude = -74.0601))
        val nearbyAll = vm.nearbyStops.awaitMatching { it.size == 5 }
        assertEquals("tm:1001", nearbyAll.first().stop.stopKey)
        assertTrue(nearbyAll.zipWithNext().all { (a, b) -> a.distanceMeters <= b.distanceMeters })
        assertTrue(nearbyAll.none { it.stop.stopKey == "sitp:004A00" })

        // When a TM station is selected first, nearby stops exclude SITP stops.
        vm.onStopTapped("tm:1001")
        val nearbyTmOnly = vm.nearbyStops.awaitMatching { list ->
            list.isNotEmpty() && list.all { it.stop.stopKey.startsWith("tm:") }
        }
        assertEquals(5, nearbyTmOnly.size)
        assertTrue(nearbyTmOnly.all { it.stop.stopKey.startsWith("tm:") })
    }

    @Test
    fun managesFavoritesCrudOpenRecalculateReplaceAndDeleteCleanup() = withMapVM {
        val stationFav = vm.addFavorite(
            candidate = FavoriteCandidate.Station(
                stopKey = "tm:1001",
                defaultName = "Héroes",
                zoneLetter = "B",
                isTm = true,
                subtitle = "Estación TransMilenio · Zona B",
            ),
            customName = "Mi Estación",
        )
        assertEquals("Mi Estación", stationFav.name)
        assertTrue(vm.renameFavorite(stationFav.id, "Trabajo"))
        assertEquals("Trabajo", vm.favorites.value.first { it.id == stationFav.id }.name)

        vm.openFavorite(stationFav)
        val openedStation = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1001")
        }
        assertEquals(listOf("tm:1001"), openedStation.selectedStops.map { it.stopKey })

        // Opening a favorite route with a historical/absorbed Ciclovía GTFS ID resolves to canonical MK86 (`13522`).
        val routeFav = vm.addFavorite(
            candidate = FavoriteCandidate.Route(
                routeId = "13599",
                shortName = "MK86",
                longName = "M86 Hda Santa Barbara || K86 Aeropuerto",
                colorHex = "#D32F2F",
                agencyLabel = "Dual",
            ),
        )
        vm.openFavorite(routeFav)
        val openedRoute = vm.selectionState.awaitMatching { it.inspectedRoute?.route?.id == "13522" }
        assertEquals("MK86", openedRoute.inspectedRoute?.route?.shortName)

        // Favorite Journey lifecycle: open -> recalculate -> replace -> delete clears active pointers.
        val initialJourneyCandidate = FavoriteCandidate.Journey(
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
        val journeyFav = vm.addFavorite(initialJourneyCandidate) as TransitFavorite.Journey
        assertEquals(journeyFav.id, vm.findMatchingFavorite(initialJourneyCandidate)?.id)

        vm.openFavorite(journeyFav)
        assertEquals(journeyFav.id, vm.activeFavoriteJourney.awaitMatching { it?.id == journeyFav.id }?.id)
        val openedJourney = vm.selectionState.awaitMatching { it.activeJourney?.id == "direct:101" }
        assertEquals("101", openedJourney.activeJourney?.legs?.first()?.activeRoute?.id)

        // Recalculating clears activeJourney while exposing recalculatingFavorite and preserving stops.
        vm.recalculateActiveFavoriteJourney()
        assertNull(vm.activeFavoriteJourney.awaitMatching { it == null })
        assertEquals(journeyFav.id, vm.recalculatingFavorite.awaitMatching { it?.id == journeyFav.id }?.id)
        val recalcState = vm.selectionState.awaitMatching { it.activeJourney == null }
        assertEquals(listOf("tm:1001", "tm:1003"), recalcState.selectedStops.map { it.stopKey })

        // Replacing swaps stored leg route to B75 (`102`), clears recalculating state, and reopens immediately.
        val replacement = initialJourneyCandidate.copy(
            journeyId = "direct:102",
            legs = listOf(
                initialJourneyCandidate.legs.first().copy(
                    routeId = "102",
                    routeShortName = "B75",
                ),
            ),
        )
        val replaced = vm.replaceFavoriteJourney(journeyFav.id, replacement)
        assertNotNull(replaced)
        assertNull(vm.recalculatingFavorite.awaitMatching { it == null })
        assertEquals(journeyFav.id, vm.activeFavoriteJourney.awaitMatching { it?.id == journeyFav.id }?.id)
        assertEquals(
            "102",
            vm.selectionState.awaitMatching { it.activeJourney?.id == "direct:102" }
                .activeJourney?.legs?.first()?.activeRoute?.id,
        )

        // Deleting an active favorite clears activeFavoriteJourney cleanly.
        assertTrue(vm.deleteFavorite(journeyFav.id))
        assertNull(vm.activeFavoriteJourney.awaitMatching { it == null })
        assertFalse(vm.deleteFavorite("non-existent-id"))
    }

    @Test
    fun switchesCicloviaModesProjectsDetourGeometryAndTogglesOutOfServiceFilter() = withMapVM {
        // Force Ciclovía OFF first so test is independent of current wall-clock day/hour.
        vm.setCicloviaOverride(CicloviaOverride.FORCE_OFF)
        val offStatus = vm.cicloviaStatus.awaitMatching { !it.isEffectiveActive }
        assertEquals(TransitServiceMode.NORMAL, offStatus.effectiveMode)

        vm.openRouteDetail("13522")
        val regularDetail = vm.selectionState.awaitMatching {
            val inspected = it.inspectedRoute
            (inspected?.route?.id == "13522") &&
                inspected.stops.any { s -> s.stopKey == "sitp:001A00" }
        }
        assertTrue(regularDetail.inspectedRoute!!.stops.none { it.stopKey == "sitp:005A00" })

        // Force Ciclovía ON: MK86 projects onto detour variant `13599` (which visits sitp:005A00).
        vm.setCicloviaOverride(CicloviaOverride.FORCE_ON)
        val onStatus = vm.cicloviaStatus.awaitMatching { it.isEffectiveActive }
        assertEquals(TransitServiceMode.CICLOVIA, onStatus.effectiveMode)
        val cicloviaDetail = vm.selectionState.awaitMatching {
            it.inspectedRoute?.stops?.any { s -> s.stopKey == "sitp:005A00" } == true
        }
        assertTrue(cicloviaDetail.inspectedRoute!!.stops.any { it.stopKey == "sitp:005A00" })

        // Toggling Ciclovía off again returns from FORCE_ON -> AUTO (or FORCE_OFF if today is Sunday morning).
        vm.toggleCicloviaMode()
        vm.resetCicloviaToAuto()
        assertEquals(CicloviaOverride.AUTO, vm.cicloviaStatus.awaitMatching { it.override == CicloviaOverride.AUTO }.override)

        assertFalse(vm.hideOutOfServiceJourneys.value)
        vm.toggleHideOutOfServiceJourneys()
        assertTrue(vm.hideOutOfServiceJourneys.value)
    }

    @Test
    fun syncsLayerTogglesVisualSettingsRealtimePreferencesAndLiveBusSheetReopen() = withMapVM {
        // Default toggles mirror MapVisualSettings defaults.
        assertTrue(vm.showTrunkLines.value)
        assertFalse(vm.showSitpZones.value)

        vm.toggleTrunkLines()
        vm.toggleSitpZones()
        assertFalse(vm.showTrunkLines.value)
        assertTrue(vm.showSitpZones.value)

        // Updating an unrelated visual setting must NOT overwrite manual map layer toggles.
        vm.updateMapVisualSettings { it.copy(show3dBuildings = false) }
        assertFalse(vm.mapVisualSettings.value.show3dBuildings)
        assertFalse(vm.showTrunkLines.value)
        assertTrue(vm.showSitpZones.value)

        // Updating defaultShowTrunkLines / defaultShowSitpZones syncs active toggles immediately.
        vm.updateMapVisualSettings { it.copy(defaultShowTrunkLines = false, defaultShowSitpZones = true) }
        assertFalse(vm.showTrunkLines.value)
        assertTrue(vm.showSitpZones.value)

        vm.resetMapVisualSettings()
        assertTrue(vm.mapVisualSettings.value.isDefault)
        assertTrue(vm.showTrunkLines.value)
        assertFalse(vm.showSitpZones.value)

        // Realtime preferences propagate immediately into realtimeConfig.
        vm.setDataSaverMode(true)
        vm.setHeadContentLengthGuard(false)
        vm.updateCustomRealtimeServer(baseUrl = "https://proxy.example.com/", supportsRouteFiltering = true)
        val customRt = vm.realtimeConfig.value
        assertTrue(customRt.dataSaverMode)
        assertFalse(customRt.useHeadContentLengthGuard)
        assertEquals("https://proxy.example.com", customRt.baseUrl)
        assertTrue(customRt.supportsRouteFiltering)

        vm.resetRealtimeServerToOfficial()
        assertEquals(OFFICIAL_GTFS_RT_BASE_URL, vm.realtimeConfig.value.baseUrl)
        assertFalse(vm.realtimeConfig.value.supportsRouteFiltering)

        // Selecting a live bus re-opens a dismissed bottom sheet.
        vm.onStopTapped("tm:1001")
        vm.selectionState.awaitMatching { it.selectedStops.size == 1 }
        vm.dismissSheet()
        assertTrue(vm.selectionState.awaitMatching { it.isSheetDismissed }.isSheetDismissed)
        vm.selectLiveBus("BUS-42")
        assertFalse(vm.selectionState.awaitMatching { !it.isSheetDismissed }.isSheetDismissed)
        vm.clearSelectedLiveBus()
    }

    @Test
    fun syncsNewerRemoteGtfsIndexAndRestoresBundledOnClearCache() = withMapVM(
        gtfsClient = StubGtfsRemoteClient(
            publishedMeta = Result.success(
                GtfsPublishedMeta(
                    version = "20261223",
                    gtfsLastModified = "2026-12-23T05:10:00-05:00",
                    routeCount = 5,
                ),
            ),
            publishedIndexJson = Result.success(SAMPLE_NEWER_REMOTE_INDEX_JSON),
        ),
    ) {
        // Startup auto-sync upgrades to 20261223 while preserving historical MK86 ID `13522` + new `13999`.
        val syncedInfo = vm.gtfsSyncInfo.awaitMatching { it.version == "20261223" }
        assertTrue(syncedInfo.hasCachedFiles)

        vm.openRouteDetail("13999")
        val newIdDetail = vm.selectionState.awaitMatching { it.inspectedRoute?.route?.shortName == "MK86" }
        assertEquals("MK86", newIdDetail.inspectedRoute?.route?.shortName)

        // Clearing GTFS cache reverts cleanly to bundled `20261222`.
        vm.clearGtfsCache()
        val restoredInfo = vm.gtfsSyncInfo.awaitMatching {
            (it.version == "20261222") && !it.hasCachedFiles
        }
        assertEquals("20261222", restoredInfo.version)

        // Manual retry forces a bypassCache sync back to 20261223.
        vm.retryGtfsSync()
        vm.gtfsSyncInfo.awaitMatching { it.version == "20261223" }
        assertTrue(gtfsClient.lastBypassCache)
    }

    @Test
    fun buildsDerivedSelectionGeoJsonAndRouteOperatingStatuses() = withMapVM {
        val statuses = vm.routeOperatingStatuses.awaitMatching { it.size == 5 }
        assertTrue("101" in statuses)
        assertTrue("13522" in statuses)

        vm.onStopTapped("tm:1001")
        vm.onStopTapped("tm:1003")
        val geoJson = vm.selectionGeoJson.awaitMatching {
            it.stopsJson.contains("tm:1001") && it.stopsJson.contains("tm:1003")
        }
        assertTrue(geoJson.routesJson.contains("FeatureCollection"))
    }
}
