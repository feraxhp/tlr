package com.feraxhp.tlr.viewModel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.loadBundledTransitRouteIndex
import com.feraxhp.tlr.transit.filterSitpStopsWithRoutes
import com.feraxhp.tlr.transit.SelectionGeoJsonBundle
import com.feraxhp.tlr.transit.TransitSelectionEngine
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitGeoJsonBundle
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.TransitGeoJson
import com.feraxhp.tlr.transit.distanceMeters
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute
import com.feraxhp.tlr.transit.isTmStopKey


const val MAX_SITP_DESTINATION_RADIUS_METERS  = 600
const val SITP_DESTINATION_RADIUS_STEP_METERS = 50

private const val MAX_SEARCH_STOPS  = 18
private const val MAX_SEARCH_ROUTES = 14
private const val MAX_NEARBY_STOPS  = 5

val LocalMapVM = staticCompositionLocalOf<MapVM> { error("MapVM has not been provided") }

/**
 * Nearby transit station or SITP stop ranked by planar walking distance from the user's
 * live GPS position, shown in the search dropdown before typing a query.
 */
@Immutable
data class NearbyStopItem(
    val stop: SelectedStop,
    val distanceMeters: Double,
)

/**
 * Live search hits matching the user's query across transit routes and stations/stops.
 */
@Immutable
data class MapSearchResults(
    val query: String              = "",
    val routes: List<TransitRoute> = emptyList(),
    val stops: List<SelectedStop>  = emptyList(),
    val isTmOnlyFiltered: Boolean  = false,
) {
    val isEmpty: Boolean get() = routes.isEmpty() && stops.isEmpty()
}

private data class SelectionInput(
    val selectedStopKeys: List<String>   = emptyList(),
    val pinnedRouteIds: Set<String>      = emptySet(),
    val showAllSingleStopRoutes: Boolean = false,
    val selectedJourneyIds: Set<String>  = emptySet(),
    val inspectedRouteId: String?        = null,
    val sitpDestinationRadiusMeters: Int = 0,
    val isSheetDismissed: Boolean        = false,
)

/**
 * Activity-scoped ViewModel managing Bogotá transit station synchronization, directional
 * multi-station and route selection state, paired transfer journey computation, live search,
 * SITP/trunk layer visibility, and GeoJSON serialization for the MapLibre overlay layers.
 */
class MapVM(
    private val repository: TransitRepository,
) : ViewModel() {
    val syncState: StateFlow<TransitSyncState> = repository.syncState

    private val _showSitpZones = MutableStateFlow(false)
    val showSitpZones: StateFlow<Boolean> = _showSitpZones.asStateFlow()

    private val _showTrunkLines = MutableStateFlow(true)
    val showTrunkLines: StateFlow<Boolean> = _showTrunkLines.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _userLocation   = MutableStateFlow<UserLocation?>(null)
    private val _routeIndex     = MutableStateFlow(TransitRouteIndex.Empty)
    private val _selectionInput = MutableStateFlow(SelectionInput())

    private val activeSitpStops: StateFlow<List<SitpStopEntity>> = combine(
        repository.sitpStops,
        _routeIndex,
    ) { sitpStops, routeIndex ->
        filterSitpStopsWithRoutes(sitpStops = sitpStops, routeIndex = routeIndex)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val stopDirectory: StateFlow<TransitStopDirectory> = combine(
        repository.tmStations,
        repository.tmTrunkLines,
        activeSitpStops,
    ) { stations, trunkLines, sitpStops ->
        TransitStopDirectory.build(
            tmStations = stations,
            trunkLines = trunkLines,
            sitpStops = sitpStops,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitStopDirectory.Empty,
        )

    val geoJsonBundle: StateFlow<TransitGeoJsonBundle> = combine(
        repository.tmStations,
        repository.tmWagons,
        repository.tmTrunkLines,
        activeSitpStops,
        repository.sitpZones,
    ) { stations, wagons, trunkLines, sitpStops, sitpZones ->
        TransitGeoJson.buildBundle(
            stations = stations,
            wagons = wagons,
            trunkLines = trunkLines,
            sitpStops = sitpStops,
            sitpZones = sitpZones,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitGeoJsonBundle(),
        )

    val selectionState: StateFlow<TransitSelectionState> = combine(
        _selectionInput,
        stopDirectory,
        _routeIndex,
    ) { input, directory, routeIndex ->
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
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitSelectionState(),
        )

    val selectionGeoJson: StateFlow<SelectionGeoJsonBundle> = combine(
        selectionState,
        stopDirectory,
    ) { state, directory ->
        val selectedKeys      = state.selectedStops.mapTo(HashSet()) { it.stopKey }
        val visibleRouteStops = if (state.isTmOnlyMode && (state.inspectedRoute == null)) {
            state.highlightedStopKeys.filterTo(HashSet(), ::isTmStopKey)
        } else {
            state.highlightedStopKeys
        }
        val showRadius = (state.inspectedRoute == null) &&
            (state.destinationRadiusCenter != null) &&
            (state.sitpDestinationRadiusMeters > 0)
        TransitGeoJson.buildSelectionBundle(
            activeSegments = state.activeSegments,
            selectedStopKeys = selectedKeys,
            transferStopKeys = state.transferStopKeys,
            routeStopKeys = visibleRouteStops,
            stopLocations = directory.locationsByKey,
            destinationRadiusCenter = if (showRadius) state.destinationRadiusCenter else null,
            destinationRadiusMeters = if (showRadius) state.sitpDestinationRadiusMeters else 0,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SelectionGeoJsonBundle(),
        )

    val nearbyStops: StateFlow<List<NearbyStopItem>> = combine(
        _userLocation,
        _selectionInput,
        stopDirectory,
    ) { location, input, directory ->
        if (location == null) return@combine emptyList()
        val tmOnly = input.selectedStopKeys.firstOrNull()?.let(::isTmStopKey) == true
        findNearbyStops(
            location = location,
            tmOnly = tmOnly,
            directory = directory,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val searchResults: StateFlow<MapSearchResults> = combine(
        _searchQuery,
        _selectionInput,
        stopDirectory,
        _routeIndex,
    ) { rawQuery, input, directory, routeIndex ->
        val trimmed  = rawQuery.trim()
        val tmOnly   = input.selectedStopKeys.firstOrNull()?.let(::isTmStopKey) == true
        if (trimmed.isEmpty()) {
            return@combine MapSearchResults(query = "", isTmOnlyFiltered = tmOnly)
        }
        val normalized = normalizeSearchText(trimmed)
        searchTransitNetwork(
            rawQuery = trimmed,
            normalizedQuery = normalized,
            tmOnly = tmOnly,
            directory = directory,
            routeIndex = routeIndex,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MapSearchResults(),
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded()
        }
        viewModelScope.launch(Dispatchers.Default) {
            runCatching { loadBundledTransitRouteIndex() }
                .onSuccess { index -> _routeIndex.value = index }
                .onFailure { err ->
                    Logger.withTag("MapVM").e(err) { "Failed to load bundled GTFS route index" }
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearchQuery() {
        _searchQuery.value = ""
    }

    /**
     * Publishes the latest precise GPS position so the empty search state can rank
     * nearby stations and stops around the user.
     */
    fun updateUserLocation(location: UserLocation?) {
        _userLocation.value = location
    }

    /**
     * Updates the walking action radius (in meters) around the destination stop in SITP mode.
     */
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

    /**
     * Toggles [stopKey] in the ordered selection list:
     * - If already selected, removes it from the selection.
     * - If the first selected stop is a TransMilenio station, ignores SITP stop taps since
     *   trunk TransMilenio routes do not coincide with zonal SITP stops.
     * - Otherwise appends it as the next waypoint (`Origin -> ... -> Destination`) and opens
     *   the Bottom Sheet.
     */
    fun onStopTapped(stopKey: String) {
        if (stopKey.isBlank()) return
        _selectionInput.update { current ->
            if (stopKey in current.selectedStopKeys) {
                val remaining = current.selectedStopKeys.filterNot { it == stopKey }
                current.copy(
                    selectedStopKeys = remaining,
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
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
                    inspectedRouteId = null,
                    isSheetDismissed = false,
                )
            }
        }
    }

    fun removeSelectedStop(stopKey: String) {
        _selectionInput.update { current ->
            val remaining = current.selectedStopKeys.filterNot { it == stopKey }
            current.copy(
                selectedStopKeys = remaining,
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                inspectedRouteId = null,
                isSheetDismissed = remaining.isNotEmpty() && current.isSheetDismissed,
            )
        }
    }

    /**
     * Reverses the ordered stop selection (`Origin <-> Destination`) and resets active
     * journey picks so directional routes recalculate immediately.
     */
    fun reverseStopOrder() {
        _selectionInput.update { current ->
            if (current.selectedStopKeys.size < 2) return@update current
            current.copy(
                selectedStopKeys = current.selectedStopKeys.reversed(),
                selectedJourneyIds = emptySet(),
                inspectedRouteId = null,
            )
        }
    }

    /**
     * Moves the selected stop at [fromIndex] to [toIndex] during drag-to-reorder and
     * resets active journey picks so directional routes recalculate for the new order.
     */
    fun reorderSelectedStop(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        _selectionInput.update { current ->
            if (fromIndex !in current.selectedStopKeys.indices) return@update current
            if (toIndex !in current.selectedStopKeys.indices) return@update current
            val updated = current.selectedStopKeys.toMutableList()
            val moved   = updated.removeAt(fromIndex)
            updated.add(toIndex, moved)
            current.copy(
                selectedStopKeys = updated,
                selectedJourneyIds = emptySet(),
                inspectedRouteId = null,
            )
        }
    }

    /**
     * Adds or removes [stopKey] in the ordered selection list while preserving the active
     * Route Detail inspection view (used by the inline action button inside the route timeline).
     */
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
            )
        }
    }

    /**
     * Navigates the Bottom Sheet into single-route inspection mode for [routeId],
     * isolating that route on the map while preserving the previous selection for back navigation.
     */
    fun openRouteDetail(routeId: String) {
        if (routeId.isBlank()) return
        _selectionInput.update { current ->
            current.copy(
                inspectedRouteId = routeId,
                isSheetDismissed = false,
            )
        }
    }

    /**
     * Exits single-route inspection mode and restores the previous Bottom Sheet and map state.
     */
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

    /**
     * Focuses a specific direct or grouped transfer hub card on the map (or returns to the
     * Option A default when tapping the already-focused card).
     */
    fun selectJourney(journeyId: String) {
        _selectionInput.update { current ->
            val next = if (current.selectedJourneyIds == setOf(journeyId)) {
                emptySet()
            } else {
                setOf(journeyId)
            }
            current.copy(
                selectedJourneyIds = next,
                isSheetDismissed = false,
            )
        }
    }

    fun clearPinnedRoutes() {
        _selectionInput.update { current ->
            current.copy(
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
            )
        }
    }

    fun clearSelection() {
        _selectionInput.value = SelectionInput()
    }

    fun dismissSheet() {
        _selectionInput.update { current ->
            val hasAny = current.selectedStopKeys.isNotEmpty() ||
                current.pinnedRouteIds.isNotEmpty() ||
                (current.inspectedRouteId != null)
            if (!hasAny) current else current.copy(isSheetDismissed = true)
        }
    }

    fun showSheet() {
        _selectionInput.update { current ->
            current.copy(isSheetDismissed = false)
        }
    }

    fun toggleSitpZones() {
        _showSitpZones.update { !it }
    }

    fun toggleTrunkLines() {
        _showTrunkLines.update { !it }
    }

    fun forceRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded(force = true)
        }
    }

    override fun onCleared() {
        repository.close()
    }
}

private fun findNearbyStops(
    location: UserLocation,
    tmOnly: Boolean,
    directory: TransitStopDirectory,
): List<NearbyStopItem> {
    if (!location.longitude.isFinite() || !location.latitude.isFinite()) return emptyList()

    val candidates = ArrayList<NearbyStopItem>(
        directory.tmStationsByKey.size + if (tmOnly) 0 else directory.sitpStopsByKey.size,
    )

    directory.tmStationsByKey.values.forEach { stop ->
        val dist = distanceMeters(location.longitude, location.latitude, stop.longitude, stop.latitude)
        candidates.add(NearbyStopItem(stop = stop, distanceMeters = dist))
    }

    if (!tmOnly) {
        directory.sitpStopsByKey.values.forEach { stop ->
            val dist = distanceMeters(location.longitude, location.latitude, stop.longitude, stop.latitude)
            candidates.add(NearbyStopItem(stop = stop, distanceMeters = dist))
        }
    }

    if (candidates.isEmpty()) return emptyList()
    candidates.sortBy { it.distanceMeters }
    return if (candidates.size > MAX_NEARBY_STOPS) {
        candidates.subList(0, MAX_NEARBY_STOPS)
    } else {
        candidates
    }
}

private fun searchTransitNetwork(
    rawQuery: String,
    normalizedQuery: String,
    tmOnly: Boolean,
    directory: TransitStopDirectory,
    routeIndex: TransitRouteIndex,
): MapSearchResults {
    val matchedRoutes = routeIndex.routes
        .asSequence()
        .mapNotNull { route ->
            val shortNorm = normalizeSearchText(route.shortName)
            val longNorm  = normalizeSearchText(route.longName)
            val score = when {
                shortNorm == normalizedQuery        -> 0
                shortNorm.startsWith(normalizedQuery) -> 1
                shortNorm.contains(normalizedQuery) -> 2
                longNorm.startsWith(normalizedQuery) -> 3
                longNorm.contains(normalizedQuery)  -> 4
                else                                -> return@mapNotNull null
            }
            score to route
        }
        .sortedWith(
            compareBy(
                { it.first },
                { it.second.agency.sortOrder },
                { it.second.shortName.length },
                { it.second.shortName },
            ),
        )
        .take(MAX_SEARCH_ROUTES)
        .map { it.second }
        .toList()

    val scoredStops = ArrayList<Pair<Int, SelectedStop>>()

    directory.tmStationsByKey.values.forEach { stop ->
        val nameNorm = normalizeSearchText(stop.name)
        val numNorm  = normalizeSearchText(stop.station.stationNumber)
        val addrNorm = normalizeSearchText(stop.address)
        val score = when {
            nameNorm == normalizedQuery         -> 0
            numNorm == normalizedQuery          -> 0
            nameNorm.startsWith(normalizedQuery) -> 1
            nameNorm.contains(normalizedQuery)  -> 2
            numNorm.startsWith(normalizedQuery) -> 2
            addrNorm.contains(normalizedQuery)  -> 4
            else                                -> return@forEach
        }
        scoredStops.add(score to stop)
    }

    if (!tmOnly) {
        directory.sitpStopsByKey.values.forEach { stop ->
            val cenefaNorm = normalizeSearchText(stop.stop.cenefa)
            val nameNorm   = normalizeSearchText(stop.name)
            val addrNorm   = normalizeSearchText(stop.address)
            val score = when {
                cenefaNorm == normalizedQuery         -> 1
                cenefaNorm.startsWith(normalizedQuery) -> 2
                nameNorm.startsWith(normalizedQuery)  -> 3
                nameNorm.contains(normalizedQuery)    -> 5
                addrNorm.contains(normalizedQuery)    -> 6
                else                                  -> return@forEach
            }
            scoredStops.add(score to stop)
        }
    }

    val matchedStops = scoredStops
        .sortedWith(
            compareBy(
                { it.first },
                { if (it.second is SelectedStop.TransMilenio) 0 else 1 },
                { it.second.name.length },
                { it.second.name },
            ),
        )
        .take(MAX_SEARCH_STOPS)
        .map { it.second }

    return MapSearchResults(
        query = rawQuery,
        routes = matchedRoutes,
        stops = matchedStops,
        isTmOnlyFiltered = tmOnly,
    )
}

/**
 * Lowercases and strips common Spanish diacritics for fast accent-insensitive matching
 * across Kotlin Multiplatform targets (no `java.text.Normalizer` dependency).
 */
private fun normalizeSearchText(input: String): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input) {
        val mapped = when (ch.lowercaseChar()) {
            'á', 'à', 'ä', 'â' -> 'a'
            'é', 'è', 'ë', 'ê' -> 'e'
            'í', 'ì', 'ï', 'î' -> 'i'
            'ó', 'ò', 'ö', 'ô' -> 'o'
            'ú', 'ù', 'ü', 'û' -> 'u'
            'ñ'                -> 'n'
            else               -> ch.lowercaseChar()
        }
        sb.append(mapped)
    }
    return sb.toString()
}
