package com.feraxhp.tlr.viewModel

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.transit.MAX_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.MIN_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.map.location.UserLocation


class MapVMSelectionAndPointSearchTest {

    @Test
    fun togglesStopsEnforcesTmOnlyGuardAndIgnoresBlankKeys() = withMapVM {
        vm.onStopTapped("")
        vm.onStopTapped("   ")
        val initial = vm.selectionState.awaitMatching { it.selectedStops.isEmpty() }
        assertTrue(initial.selectedStops.isEmpty())

        vm.onStopTapped("tm:1001")
        val singleTm = vm.selectionState.awaitMatching { it.selectedStops.map { s -> s.stopKey } == listOf("tm:1001") }
        assertTrue(singleTm.isTmOnlyMode)

        // SITP stops must be rejected while the first anchor is a TransMilenio station.
        vm.onStopTapped("sitp:001A00")
        vm.onStopTapped("tm:1003")
        val tmPair = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1001", "tm:1003")
        }
        assertEquals(listOf("tm:1001", "tm:1003"), tmPair.selectedStops.map { it.stopKey })

        // Tapping an already selected stop removes it cleanly.
        vm.onStopTapped("tm:1001")
        val afterToggleOff = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1003")
        }
        assertEquals(listOf("tm:1003"), afterToggleOff.selectedStops.map { it.stopKey })
    }

    @Test
    fun allowsMixedSitpAndTmWhenFirstSelectedStopIsSitp() = withMapVM {
        vm.onStopTapped("sitp:001A00")
        vm.onStopTapped("tm:1002")

        val mixed = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("sitp:001A00", "tm:1002")
        }
        assertFalse(mixed.isTmOnlyMode)
    }

    @Test
    fun reversesAndReordersStopsWhileIgnoringInvalidIndices() = withMapVM {
        vm.onStopTapped("tm:1001")
        vm.reverseStopOrder()
        val unchangedSingle = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1001")
        }
        assertEquals(listOf("tm:1001"), unchangedSingle.selectedStops.map { it.stopKey })

        vm.onStopTapped("tm:1002")
        vm.onStopTapped("tm:1003")
        vm.selectionState.awaitMatching { it.selectedStops.size == 3 }

        vm.reorderSelectedStop(fromIndex = 2, toIndex = 0)
        val reordered = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1003", "tm:1001", "tm:1002")
        }
        assertEquals(listOf("tm:1003", "tm:1001", "tm:1002"), reordered.selectedStops.map { it.stopKey })

        // Out-of-bounds and no-op indices must leave the ordered list untouched.
        vm.reorderSelectedStop(fromIndex = -1, toIndex = 1)
        vm.reorderSelectedStop(fromIndex = 0, toIndex = 99)
        vm.reorderSelectedStop(fromIndex = 1, toIndex = 1)
        vm.reverseStopOrder()
        val reversed = vm.selectionState.awaitMatching {
            it.selectedStops.map { s -> s.stopKey } == listOf("tm:1002", "tm:1001", "tm:1003")
        }
        assertEquals(listOf("tm:1002", "tm:1001", "tm:1003"), reversed.selectedStops.map { it.stopKey })
    }

    @Test
    fun removesSelectedStopsAndPreservesOrClearsSheetDismissalState() = withMapVM {
        vm.dismissSheet()
        assertFalse(vm.selectionState.value.isSheetDismissed)

        vm.onStopTapped("tm:1001")
        vm.onStopTapped("tm:1002")
        vm.selectionState.awaitMatching { it.selectedStops.size == 2 }

        vm.dismissSheet()
        val dismissed = vm.selectionState.awaitMatching { it.isSheetDismissed }
        assertTrue(dismissed.isSheetDismissed)

        // Removing one stop while another remains keeps the sheet dismissed.
        vm.removeSelectedStop("tm:1002")
        val oneLeft = vm.selectionState.awaitMatching { it.selectedStops.size == 1 }
        assertTrue(oneLeft.isSheetDismissed)

        // Removing the final stop clears dismissal cleanly.
        vm.removeSelectedStop("tm:1001")
        val empty = vm.selectionState.awaitMatching { it.selectedStops.isEmpty() }
        assertFalse(empty.isSheetDismissed)
    }

    @Test
    fun clampsSitpDestinationRadiusWithinAllowedBounds() = withMapVM {
        vm.onStopTapped("sitp:001A00")
        vm.onStopTapped("sitp:002A00")
        vm.selectionState.awaitMatching { it.selectedStops.size == 2 }

        vm.setSitpDestinationRadius(-150)
        assertEquals(0, vm.selectionState.awaitMatching { it.sitpDestinationRadiusMeters == 0 }.sitpDestinationRadiusMeters)

        vm.setSitpDestinationRadius(9_999)
        assertEquals(
            MAX_SITP_DESTINATION_RADIUS_METERS,
            vm.selectionState.awaitMatching {
                it.sitpDestinationRadiusMeters == MAX_SITP_DESTINATION_RADIUS_METERS
            }.sitpDestinationRadiusMeters,
        )

        vm.setSitpDestinationRadius(250)
        assertEquals(250, vm.selectionState.awaitMatching { it.sitpDestinationRadiusMeters == 250 }.sitpDestinationRadiusMeters)
    }

    @Test
    fun opensRouteDetailPreservesStopSelectionAndSupportsInlineStopToggle() = withMapVM {
        vm.onStopTapped("tm:1001")
        vm.selectionState.awaitMatching { it.selectedStops.size == 1 }

        vm.openRouteDetail("")
        assertNull(vm.selectionState.value.inspectedRoute)

        vm.openRouteDetail("101")
        val inspected = vm.selectionState.awaitMatching { it.inspectedRoute?.route?.id == "101" }
        assertEquals("B12", inspected.inspectedRoute?.route?.shortName)

        // Inline stop toggle updates selected stops without closing Route Detail, and keeps TM-only guard.
        vm.toggleStopPreservingInspection("sitp:001A00")
        vm.toggleStopPreservingInspection("tm:1003")
        val stillInspected = vm.selectionState.awaitMatching {
            (it.inspectedRoute?.route?.id == "101") &&
                (it.selectedStops.map { s -> s.stopKey } == listOf("tm:1001", "tm:1003"))
        }
        assertNotNull(stillInspected.inspectedRoute)

        vm.closeRouteDetail()
        val restored = vm.selectionState.awaitMatching { it.inspectedRoute == null }
        assertEquals(listOf("tm:1001", "tm:1003"), restored.selectedStops.map { it.stopKey })
    }

    @Test
    fun supportsTwoStepJourneySelectionLegRouteOverrideAndClosingActiveJourney() = withMapVM {
        // tm:1001 -> tm:2002 requires transfer at tm:1002 (B12 or MK86 -> F19).
        vm.onStopTapped("tm:1001")
        vm.onStopTapped("tm:2002")
        val withJourneys = vm.selectionState.awaitMatching { it.transferHubGroups.isNotEmpty() }
        val transferHubId = withJourneys.transferHubGroups.first().id

        // Calling leg override before any Active Journey is committed must be a no-op.
        vm.selectActiveJourneyLegRoute(legIndex = 0, routeId = "13522")
        assertNull(vm.selectionState.value.activeJourney)

        // 1st tap previews the journey without entering Active Journey mode.
        vm.selectJourney(transferHubId)
        val previewed = vm.selectionState.awaitMatching {
            (transferHubId in it.selectedJourneyIds) && (it.activeJourney == null)
        }
        assertNull(previewed.activeJourney)

        // 2nd tap on the same journey commits Active Journey mode.
        vm.selectJourney(transferHubId)
        val active = vm.selectionState.awaitMatching { it.activeJourney?.id == transferHubId }
        val leg0Alternatives = active.activeJourney!!.legs.first().alternativeRoutes
        assertTrue(leg0Alternatives.isNotEmpty())
        val alternateRouteId = leg0Alternatives.first().id
        vm.selectActiveJourneyLegRoute(legIndex = 0, routeId = alternateRouteId)
        val switched = vm.selectionState.awaitMatching {
            it.activeJourney?.legs?.first()?.activeRoute?.id == alternateRouteId
        }
        assertEquals(alternateRouteId, switched.activeJourney?.legs?.first()?.activeRoute?.id)

        // Closing Active Journey returns to comparison view while keeping the journey highlighted.
        vm.closeActiveJourney()
        val afterClose = vm.selectionState.awaitMatching { it.activeJourney == null }
        assertTrue(transferHubId in afterClose.selectedJourneyIds)
    }

    @Test
    fun hidesInactiveRoutesAcrossInspectedShowAllAndPinnedModes() = withMapVM {
        vm.onStopTapped("tm:1001")
        val singleStop = vm.selectionState.awaitMatching { it.singleStopRoutes.size >= 3 }
        val allIds = singleStop.singleStopRoutes.map { it.id }

        // Mode 1: showAllSingleStopRoutes -> turns off showAll and pins only remaining active routes.
        vm.toggleShowAllSingleStopRoutes()
        vm.selectionState.awaitMatching { it.showAllSingleStopRoutes }
        vm.hideInactiveRoutes(setOf(allIds.first()))
        val afterHideFromAll = vm.selectionState.awaitMatching {
            !it.showAllSingleStopRoutes && it.pinnedRouteIds.isNotEmpty()
        }
        assertFalse(allIds.first() in afterHideFromAll.pinnedRouteIds)
        assertEquals(allIds.drop(1).toSet(), afterHideFromAll.pinnedRouteIds)

        // Mode 2: pinnedRouteIds -> subtracts inactive routes.
        val secondId = allIds[1]
        vm.hideInactiveRoutes(setOf(secondId))
        val afterHidePinned = vm.selectionState.awaitMatching { secondId !in it.pinnedRouteIds }
        assertFalse(secondId in afterHidePinned.pinnedRouteIds)

        // Mode 3: inspectedRoute -> closes inspection if that route is inactive.
        vm.openRouteDetail("101")
        vm.selectionState.awaitMatching { it.inspectedRoute?.route?.id == "101" }
        vm.hideInactiveRoutes(setOf("101"))
        val afterHideInspected = vm.selectionState.awaitMatching { it.inspectedRoute == null }
        assertNull(afterHideInspected.inspectedRoute)

        // Empty set is always a safe no-op.
        vm.togglePinRoute("102")
        vm.selectionState.awaitMatching { "102" in it.pinnedRouteIds }
        vm.hideInactiveRoutes(emptySet())
        assertTrue("102" in vm.selectionState.value.pinnedRouteIds)

        vm.clearPinnedRoutes()
        assertTrue(vm.selectionState.awaitMatching { it.pinnedRouteIds.isEmpty() }.pinnedRouteIds.isEmpty())
    }

    @Test
    fun handlesPointSearchLifecycleWithGpsFallbackNonFiniteCoordsSwapAndStopTapDelegation() = withMapVM {
        // Without GPS fix: starts picking ORIGIN.
        vm.togglePointSearchMode()
        val noGpsPoint = vm.selectionState.awaitMatching { it.pointSearch.isActive }
        assertEquals(PointSearchRole.ORIGIN, noGpsPoint.pointSearch.activePickingRole)
        assertFalse(noGpsPoint.pointSearch.usesMyLocationForOrigin)

        // Non-finite coordinates must be ignored safely.
        vm.onMapPointSelected(longitude = Double.NaN, latitude = 4.6680)
        vm.onMapPointSelected(longitude = -74.0600, latitude = Double.POSITIVE_INFINITY)
        assertNull(vm.selectionState.value.pointSearch.origin)

        // Tapping near Héroes resolves friendly "Cerca de Héroes" label and advances picking to DESTINATION.
        vm.onMapPointSelected(longitude = -74.0601, latitude = 4.6681)
        val withOrigin = vm.selectionState.awaitMatching { it.pointSearch.origin != null }
        assertEquals("Cerca de Héroes", withOrigin.pointSearch.origin?.label)
        assertEquals(PointSearchRole.DESTINATION, withOrigin.pointSearch.activePickingRole)

        // Tapping a stop while in point mode delegates to point selection with the stop's exact name.
        vm.onStopTapped("tm:1003")
        val withDest = vm.selectionState.awaitMatching { it.pointSearch.destination != null }
        assertEquals("Portal Norte", withDest.pointSearch.destination?.label)
        assertNull(withDest.pointSearch.activePickingRole)

        // Far-away point falls back to generic label.
        vm.startPickingPoint(PointSearchRole.DESTINATION)
        assertTrue(vm.selectionState.awaitMatching { it.isSheetDismissed }.isSheetDismissed)
        vm.onMapPointSelected(longitude = -74.3000, latitude = 4.4000)
        val farDest = vm.selectionState.awaitMatching { it.pointSearch.destination?.label == "Punto en el mapa" }
        assertFalse(farDest.isSheetDismissed)

        // Radii clamp strictly to [MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS].
        vm.setOriginPointRadius(10)
        vm.setDestinationPointRadius(99_999)
        val clampedRadii = vm.selectionState.awaitMatching {
            (it.pointSearch.originRadiusMeters == MIN_POINT_RADIUS_METERS) &&
                (it.pointSearch.destinationRadiusMeters == MAX_POINT_RADIUS_METERS)
        }
        assertEquals(MIN_POINT_RADIUS_METERS, clampedRadii.pointSearch.originRadiusMeters)
        assertEquals(MAX_POINT_RADIUS_METERS, clampedRadii.pointSearch.destinationRadiusMeters)

        // Switching origin to live GPS then swapping freezes GPS into a concrete destination anchor and swaps radii.
        vm.updateUserLocation(UserLocation(latitude = 4.6700, longitude = -74.0580))
        vm.useMyLocationAsOrigin()
        val gpsOrigin = vm.selectionState.awaitMatching {
            it.pointSearch.usesMyLocationForOrigin && (it.pointSearch.origin?.isMyLocation == true)
        }
        assertEquals("Mi ubicación", gpsOrigin.pointSearch.origin?.label)

        vm.swapPointAnchors()
        val swapped = vm.selectionState.awaitMatching {
            !it.pointSearch.usesMyLocationForOrigin &&
                (it.pointSearch.destination?.label == "Mi ubicación") &&
                (it.pointSearch.origin?.label == "Punto en el mapa")
        }
        assertEquals(MAX_POINT_RADIUS_METERS, swapped.pointSearch.originRadiusMeters)
        assertEquals(MIN_POINT_RADIUS_METERS, swapped.pointSearch.destinationRadiusMeters)

        // Clear anchor re-arms picking for that role; cancelPickingPoint restores sheet.
        vm.clearPointAnchor(PointSearchRole.ORIGIN)
        assertEquals(
            PointSearchRole.ORIGIN,
            vm.selectionState.awaitMatching { it.pointSearch.origin == null }.pointSearch.activePickingRole,
        )
        vm.startPickingPoint(PointSearchRole.ORIGIN)
        vm.cancelPickingPoint()
        val afterCancel = vm.selectionState.awaitMatching {
            !it.isSheetDismissed && (it.pointSearch.activePickingRole == null)
        }
        assertFalse(afterCancel.isSheetDismissed)

        // Toggling point mode off resets selection completely; toggling back on with GPS binds origin automatically.
        vm.togglePointSearchMode()
        assertFalse(vm.selectionState.awaitMatching { !it.pointSearch.isActive }.pointSearch.isActive)

        vm.togglePointSearchMode()
        val reenabledWithGps = vm.selectionState.awaitMatching { it.pointSearch.isActive }
        assertTrue(reenabledWithGps.pointSearch.usesMyLocationForOrigin)
        assertEquals(PointSearchRole.DESTINATION, reenabledWithGps.pointSearch.activePickingRole)
    }
}
