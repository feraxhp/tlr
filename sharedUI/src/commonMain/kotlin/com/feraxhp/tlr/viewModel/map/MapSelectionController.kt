package com.feraxhp.tlr.viewModel.map

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

import com.feraxhp.tlr.viewModel.MAX_SITP_DESTINATION_RADIUS_METERS
import com.feraxhp.tlr.transit.realtime.ApproachingLegTarget
import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg
import com.feraxhp.tlr.transit.DEFAULT_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.TransitSelectionEngine
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.PointSearchInput
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.PointAnchor
import com.feraxhp.tlr.transit.isTmStopKey


/**
 * Internal mutable state snapshot driving [TransitSelectionEngine] computation across
 * station-to-station selection, route detail inspection, active journeys, and point search.
 */
internal data class SelectionInput(
    val selectedStopKeys: List<String>           = emptyList(),
    val pinnedRouteIds: Set<String>              = emptySet(),
    val showAllSingleStopRoutes: Boolean         = false,
    val selectedJourneyIds: Set<String>          = emptySet(),
    val activeJourneyId: String?                 = null,
    val activeJourneyLegRoutes: Map<Int, String> = emptyMap(),
    val savedJourneyLegs: List<SavedJourneyLeg>  = emptyList(),
    val inspectedRouteId: String?                = null,
    val sitpDestinationRadiusMeters: Int         = 0,
    val pointSearchActive: Boolean               = false,
    val originPoint: PointAnchor?                = null,
    val destinationPoint: PointAnchor?           = null,
    val originRadiusMeters: Int                  = DEFAULT_POINT_RADIUS_METERS,
    val destinationRadiusMeters: Int             = DEFAULT_POINT_RADIUS_METERS,
    val activePickingRole: PointSearchRole?      = null,
    val usesMyLocationForOrigin: Boolean         = false,
    val isSheetDismissed: Boolean                = false,
)

/**
 * Manages ordered stop selection, route pinning/inspection, two-step journey selection,
 * sheet visibility, derived selection GeoJSON, and live-bus tracking targets.
 */
internal class MapSelectionController(
    scope: CoroutineScope,
    userLocation: StateFlow<UserLocation?>,
    stopDirectory: StateFlow<TransitStopDirectory>,
    effectiveRouteIndex: StateFlow<TransitRouteIndex>,
    private val onClearFavoritePointers: () -> Unit,
    private val onClearActiveFavorite: () -> Unit,
) {
    private val _selectionInput = MutableStateFlow(SelectionInput())

    val isPointSearchActive: Boolean
        get() = _selectionInput.value.pointSearchActive

    val isTmOnlyFlow: Flow<Boolean> = _selectionInput
        .map { input -> input.selectedStopKeys.firstOrNull()?.let(::isTmStopKey) == true }
        .distinctUntilChanged()

    val selectionState: StateFlow<TransitSelectionState> = combine(
        _selectionInput,
        userLocation,
        stopDirectory,
        effectiveRouteIndex,
    ) { input, location, directory, routeIndex ->
        val pointInput = if (input.pointSearchActive) {
            val resolvedOrigin = if (input.usesMyLocationForOrigin && (location != null)) {
                PointAnchor(
                    longitude = location.longitude,
                    latitude = location.latitude,
                    label = "Mi ubicación",
                    isMyLocation = true,
                )
            } else {
                input.originPoint
            }
            PointSearchInput(
                origin = resolvedOrigin,
                destination = input.destinationPoint,
                originRadiusMeters = input.originRadiusMeters,
                destinationRadiusMeters = input.destinationRadiusMeters,
                activePickingRole = input.activePickingRole,
                usesMyLocationForOrigin = input.usesMyLocationForOrigin,
            )
        } else {
            null
        }

        TransitSelectionEngine.compute(
            selectedStopKeys = input.selectedStopKeys,
            pinnedRouteIds = input.pinnedRouteIds,
            showAllSingleStopRoutes = input.showAllSingleStopRoutes,
            selectedJourneyIds = input.selectedJourneyIds,
            inspectedRouteId = input.inspectedRouteId,
            isSheetDismissed = input.isSheetDismissed,
            directory = directory,
            routeIndex = routeIndex,
            sitpDestinationRadiusMeters = input.sitpDestinationRadiusMeters,
            pointSearchInput = pointInput,
            activeJourneyId = input.activeJourneyId,
            activeJourneyLegRouteOverrides = input.activeJourneyLegRoutes,
            savedJourneyLegs = input.savedJourneyLegs,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitSelectionState(),
        )

    val trackedLiveRouteIds: StateFlow<Set<String>> = selectionState
        .map { it.liveTrackedRouteIds }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet(),
        )

    val isActiveJourneyOpen: StateFlow<Boolean> = selectionState
        .map { it.activeJourney != null }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    val boardingStopTarget: StateFlow<Pair<String, String>?> = selectionState
        .map { state ->
            val firstLeg = state.activeJourney?.legs?.firstOrNull()
            if (firstLeg != null) {
                firstLeg.fromStopKey to firstLeg.fromStopName
            } else {
                state.selectedStops.firstOrNull()?.let { it.stopKey to it.name }
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val approachingLegTargets: StateFlow<List<ApproachingLegTarget>> = selectionState
        .map { state ->
            if (state.inspectedRoute != null) return@map emptyList()
            val journey = state.activeJourney ?: return@map emptyList()
            journey.legs.map { leg ->
                ApproachingLegTarget(
                    legIndex = leg.legIndex,
                    routeId = leg.activeRoute.id,
                    stopKey = leg.fromStopKey,
                    stopName = leg.fromStopName,
                )
            }
        }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    fun replaceInput(input: SelectionInput) {
        _selectionInput.value = input
    }

    fun updateInput(transform: (SelectionInput) -> SelectionInput) {
        _selectionInput.update(transform)
    }

    fun setSitpDestinationRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(0, MAX_SITP_DESTINATION_RADIUS_METERS)
        _selectionInput.update { current ->
            if (current.sitpDestinationRadiusMeters == clamped) {
                current
            } else {
                current.copy(sitpDestinationRadiusMeters = clamped)
            }
        }
    }

    fun onStopTappedInStationMode(stopKey: String) {
        onClearFavoritePointers()
        _selectionInput.update { current ->
            if (stopKey in current.selectedStopKeys) {
                val remaining = current.selectedStopKeys.filterNot { it == stopKey }
                current.copy(
                    selectedStopKeys = remaining,
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    savedJourneyLegs = emptyList(),
                    inspectedRouteId = null,
                    isSheetDismissed = remaining.isNotEmpty() && current.isSheetDismissed,
                )
            } else {
                val firstIsTm = current.selectedStopKeys.firstOrNull()?.let(::isTmStopKey) == true
                if (firstIsTm && !isTmStopKey(stopKey)) return@update current
                current.copy(
                    selectedStopKeys = current.selectedStopKeys + stopKey,
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    savedJourneyLegs = emptyList(),
                    inspectedRouteId = null,
                    isSheetDismissed = false,
                )
            }
        }
    }

    fun removeSelectedStop(stopKey: String) {
        onClearFavoritePointers()
        _selectionInput.update { current ->
            val remaining = current.selectedStopKeys.filterNot { it == stopKey }
            current.copy(
                selectedStopKeys = remaining,
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                savedJourneyLegs = emptyList(),
                inspectedRouteId = null,
                isSheetDismissed = remaining.isNotEmpty() && current.isSheetDismissed,
            )
        }
    }

    fun reverseStopOrder() {
        onClearFavoritePointers()
        _selectionInput.update { current ->
            if (current.selectedStopKeys.size < 2) return@update current
            current.copy(
                selectedStopKeys = current.selectedStopKeys.reversed(),
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                savedJourneyLegs = emptyList(),
                inspectedRouteId = null,
            )
        }
    }

    fun reorderSelectedStop(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        onClearFavoritePointers()
        _selectionInput.update { current ->
            if (fromIndex !in current.selectedStopKeys.indices) return@update current
            if (toIndex !in current.selectedStopKeys.indices) return@update current
            val updated = current.selectedStopKeys.toMutableList()
            val moved   = updated.removeAt(fromIndex)
            updated.add(toIndex, moved)
            current.copy(
                selectedStopKeys = updated,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                savedJourneyLegs = emptyList(),
                inspectedRouteId = null,
            )
        }
    }

    fun toggleStopPreservingInspection(stopKey: String) {
        if (stopKey.isBlank()) return
        _selectionInput.update { current ->
            val updated = if (stopKey in current.selectedStopKeys) {
                current.selectedStopKeys.filterNot { it == stopKey }
            } else {
                val firstIsTm = current.selectedStopKeys.firstOrNull()?.let(::isTmStopKey) == true
                if (firstIsTm && !isTmStopKey(stopKey)) return@update current
                current.selectedStopKeys + stopKey
            }
            current.copy(
                selectedStopKeys = updated,
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
            )
        }
    }

    fun openRouteDetail(routeId: String) {
        if (routeId.isBlank()) return
        _selectionInput.update { current ->
            current.copy(
                inspectedRouteId = routeId,
                isSheetDismissed = false,
            )
        }
    }

    fun closeRouteDetail() {
        _selectionInput.update { current ->
            if (current.inspectedRouteId == null) current else current.copy(inspectedRouteId = null)
        }
    }

    fun togglePinRoute(routeId: String) {
        _selectionInput.update { current ->
            val updated = if (routeId in current.pinnedRouteIds) {
                current.pinnedRouteIds - routeId
            } else {
                current.pinnedRouteIds + routeId
            }
            current.copy(
                pinnedRouteIds = updated,
                showAllSingleStopRoutes = false,
                isSheetDismissed = false,
            )
        }
    }

    fun toggleShowAllSingleStopRoutes() {
        _selectionInput.update { current ->
            val next = !current.showAllSingleStopRoutes
            current.copy(
                showAllSingleStopRoutes = next,
                pinnedRouteIds = if (next) emptySet() else current.pinnedRouteIds,
            )
        }
    }

    fun selectJourney(journeyId: String) {
        onClearActiveFavorite()
        _selectionInput.update { current ->
            if (current.selectedJourneyIds == setOf(journeyId)) {
                current.copy(
                    activeJourneyId = journeyId,
                    activeJourneyLegRoutes = emptyMap(),
                    savedJourneyLegs = emptyList(),
                    isSheetDismissed = false,
                )
            } else {
                current.copy(
                    selectedJourneyIds = setOf(journeyId),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    savedJourneyLegs = emptyList(),
                    isSheetDismissed = false,
                )
            }
        }
    }

    fun closeActiveJourney() {
        onClearActiveFavorite()
        _selectionInput.update { current ->
            if (current.activeJourneyId == null) {
                current
            } else {
                current.copy(
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    savedJourneyLegs = emptyList(),
                )
            }
        }
    }

    fun selectActiveJourneyLegRoute(legIndex: Int, routeId: String) {
        _selectionInput.update { current ->
            if (current.activeJourneyId == null) return@update current
            current.copy(
                activeJourneyLegRoutes = current.activeJourneyLegRoutes + (legIndex to routeId),
            )
        }
    }

    fun clearPinnedRoutes() {
        _selectionInput.update { current ->
            current.copy(
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
            )
        }
    }

    fun hideInactiveRoutes(routeIds: Set<String>) {
        if (routeIds.isEmpty()) return
        val currentState = selectionState.value
        _selectionInput.update { current ->
            when {
                (current.inspectedRouteId != null) && (current.inspectedRouteId in routeIds) -> {
                    current.copy(inspectedRouteId = null)
                }
                current.activeJourneyId != null -> {
                    onClearActiveFavorite()
                    current.copy(
                        activeJourneyId = null,
                        activeJourneyLegRoutes = emptyMap(),
                        savedJourneyLegs = emptyList(),
                    )
                }
                current.showAllSingleStopRoutes && (currentState.selectedStops.size == 1) -> {
                    val remainingActiveIds = currentState.singleStopRoutes
                        .asSequence()
                        .map { it.id }
                        .filterNot { it in routeIds }
                        .toSet()
                    current.copy(
                        showAllSingleStopRoutes = false,
                        pinnedRouteIds = remainingActiveIds,
                    )
                }
                current.pinnedRouteIds.isNotEmpty() -> {
                    current.copy(pinnedRouteIds = current.pinnedRouteIds - routeIds)
                }
                else -> current
            }
        }
    }

    fun clearSelection() {
        onClearFavoritePointers()
        _selectionInput.value = SelectionInput()
    }

    fun dismissSheet() {
        _selectionInput.update { current ->
            val hasAny = current.selectedStopKeys.isNotEmpty() ||
                current.pinnedRouteIds.isNotEmpty() ||
                (current.inspectedRouteId != null) ||
                (current.activeJourneyId != null) ||
                current.pointSearchActive
            if (!hasAny) current else current.copy(isSheetDismissed = true)
        }
    }

    fun showSheet() {
        _selectionInput.update { current ->
            if (!current.isSheetDismissed) current else current.copy(isSheetDismissed = false)
        }
    }
}
