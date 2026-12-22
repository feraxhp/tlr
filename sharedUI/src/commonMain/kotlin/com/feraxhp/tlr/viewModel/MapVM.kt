package com.feraxhp.tlr.viewModel

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.viewModel.map.MapTransitDataController
import com.feraxhp.tlr.viewModel.map.MapPointSearchController
import com.feraxhp.tlr.viewModel.map.MapSelectionController
import com.feraxhp.tlr.viewModel.map.MapFavoritesController
import com.feraxhp.tlr.viewModel.map.FavoritePointerState
import com.feraxhp.tlr.viewModel.map.MapSearchEngine
import com.feraxhp.tlr.transit.favorites.TransitFavoritesRepository
import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.realtime.TransitRealtimePreferences
import com.feraxhp.tlr.transit.realtime.TransitRealtimeConfig
import com.feraxhp.tlr.transit.realtime.KtorTransitRealtimeApi
import com.feraxhp.tlr.transit.realtime.LiveBusGeoJsonBundle
import com.feraxhp.tlr.transit.realtime.LiveBusCoordinator
import com.feraxhp.tlr.transit.realtime.TransitRealtimeApi
import com.feraxhp.tlr.transit.realtime.LiveBusFeedState
import com.feraxhp.tlr.map.style.MapVisualPreferences
import com.feraxhp.tlr.map.style.MapVisualSettings
import com.feraxhp.tlr.transit.sync.GtfsIndexSyncService
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.sync.GtfsSyncInfo
import com.feraxhp.tlr.transit.SelectionGeoJsonBundle
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.TransitGeoJsonBundle
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.transit.CicloviaStatus
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.map.preloadMapRuntime
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


const val MAX_SITP_DESTINATION_RADIUS_METERS  = 600
const val SITP_DESTINATION_RADIUS_STEP_METERS = 50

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

/**
 * Lightweight count snapshot of locally cached transit datasets displayed in Settings.
 */
@Immutable
data class TransitCacheSummary(
    val tmStationsCount: Int   = 0,
    val tmWagonsCount: Int     = 0,
    val tmTrunkLinesCount: Int = 0,
    val sitpStopsCount: Int    = 0,
    val sitpZonesCount: Int    = 0,
    val routesCount: Int       = 0,
) {
    val hasCachedData: Boolean
        get() = (tmStationsCount > 0) || (sitpStopsCount > 0)
}

/**
 * Activity-scoped ViewModel orchestrating Bogotá transit synchronization, directional
 * selection and point-to-point search, live GTFS-RT bus tracking, user favorites, live
 * search, layer visibility, and GeoJSON serialization via cohesive collaborators under
 * `com.feraxhp.tlr.viewModel.map`.
 */
class MapVM(
    private val repository: TransitRepository,
    realtimeApi: TransitRealtimeApi = KtorTransitRealtimeApi(),
    private val realtimePreferences: TransitRealtimePreferences = TransitRealtimePreferences(),
    mapVisualPreferences: MapVisualPreferences = MapVisualPreferences(),
    favoritesRepository: TransitFavoritesRepository = TransitFavoritesRepository(),
    private val gtfsSyncService: GtfsIndexSyncService = GtfsIndexSyncService(),
) : ViewModel() {
    private val _userLocation    = MutableStateFlow<UserLocation?>(null)
    private val _routeIndex      = MutableStateFlow(TransitRouteIndex.Empty)
    private val _realtimeConfig  = MutableStateFlow(realtimePreferences.loadConfig())
    private val favoritePointers = FavoritePointerState()

    private val transitData = MapTransitDataController(
        scope = viewModelScope,
        repository = repository,
        mapVisualPreferences = mapVisualPreferences,
        baseRouteIndex = _routeIndex.asStateFlow(),
    )

    private val selection = MapSelectionController(
        scope = viewModelScope,
        userLocation = _userLocation.asStateFlow(),
        stopDirectory = transitData.stopDirectory,
        effectiveRouteIndex = transitData.effectiveRouteIndex,
        onClearFavoritePointers = favoritePointers::clearAll,
        onClearActiveFavorite = favoritePointers::clearActive,
    )

    private val pointSearch = MapPointSearchController(
        selection = selection,
        userLocation = _userLocation.asStateFlow(),
        stopDirectory = transitData.stopDirectory,
        onClearFavoritePointers = favoritePointers::clearAll,
    )

    private val searchEngine = MapSearchEngine(
        scope = viewModelScope,
        userLocation = _userLocation.asStateFlow(),
        isTmOnlyFlow = selection.isTmOnlyFlow,
        stopDirectory = transitData.stopDirectory,
        effectiveRouteIndex = transitData.effectiveRouteIndex,
    )

    private val liveBusCoordinator = LiveBusCoordinator(
        scope = viewModelScope,
        api = realtimeApi,
        preferences = realtimePreferences,
        routeIndexFlow = transitData.effectiveRouteIndex,
        stopDirectoryFlow = transitData.stopDirectory,
        trackedRouteIdsFlow = selection.trackedLiveRouteIds,
        isActiveJourneyFlow = selection.isActiveJourneyOpen,
        boardingStopFlow = selection.boardingStopTarget,
        approachingTargetsFlow = selection.approachingLegTargets,
        userLocationFlow = _userLocation.asStateFlow(),
        isCicloviaModeActiveFlow = transitData.isCicloviaModeActiveFlow,
    )

    private val liveBusCountByRouteId = liveBusCoordinator.feedState
        .map { it.liveBusCountByRouteId }
        .distinctUntilChanged()

    private val favoritesController = MapFavoritesController(
        scope = viewModelScope,
        favoritesRepository = favoritesRepository,
        pointers = favoritePointers,
        baseRouteIndex = _routeIndex.asStateFlow(),
        effectiveRouteIndex = transitData.effectiveRouteIndex,
        cicloviaStatus = transitData.cicloviaStatus,
        bogotaNow = transitData.bogotaNow,
        liveBusCountByRouteId = liveBusCountByRouteId,
        selection = selection,
        onClearSelectedLiveBus = { liveBusCoordinator.selectVehicle(null) },
    )

    val syncState: StateFlow<TransitSyncState>          = repository.syncState
    val gtfsSyncStatus: StateFlow<GtfsSyncStatus>       = gtfsSyncService.status
    val gtfsSyncInfo: StateFlow<GtfsSyncInfo>           = gtfsSyncService.syncInfo
    val mapVisualSettings: StateFlow<MapVisualSettings> = transitData.mapVisualSettings
    val realtimeConfig: StateFlow<TransitRealtimeConfig> = _realtimeConfig.asStateFlow()

    val favorites: StateFlow<List<TransitFavorite>>                  = favoritesController.favorites
    val activeFavoriteJourney: StateFlow<TransitFavorite.Journey?>   = favoritesController.activeFavoriteJourney
    val recalculatingFavorite: StateFlow<TransitFavorite.Journey?>   = favoritesController.recalculatingFavorite
    val favoriteServiceAlerts: StateFlow<Map<String, FavoriteServiceAlert>> = favoritesController.favoriteServiceAlerts

    val showSitpZones: StateFlow<Boolean>             = transitData.showSitpZones
    val showTrunkLines: StateFlow<Boolean>            = transitData.showTrunkLines
    val hideOutOfServiceJourneys: StateFlow<Boolean>  = transitData.hideOutOfServiceJourneys
    val cicloviaCorridorsGeoJson: StateFlow<String>   = transitData.cicloviaCorridorsGeoJson
    val cicloviaStatus: StateFlow<CicloviaStatus>     = transitData.cicloviaStatus
    val geoJsonBundle: StateFlow<TransitGeoJsonBundle> = transitData.geoJsonBundle
    val transitCacheSummary: StateFlow<TransitCacheSummary> = transitData.transitCacheSummary

    val searchQuery: StateFlow<String>                = searchEngine.searchQuery
    val nearbyStops: StateFlow<List<NearbyStopItem>>  = searchEngine.nearbyStops
    val searchResults: StateFlow<MapSearchResults>    = searchEngine.searchResults

    val selectionState: StateFlow<TransitSelectionState>      = selection.selectionState
    val selectionGeoJson: StateFlow<SelectionGeoJsonBundle>   = transitData.createSelectionGeoJsonFlow(selectionState)
    val liveBusState: StateFlow<LiveBusFeedState>             = liveBusCoordinator.feedState
    val liveBusGeoJson: StateFlow<LiveBusGeoJsonBundle>       = liveBusCoordinator.geoJsonBundle
    val routeOperatingStatuses: StateFlow<Map<String, RouteOperatingStatus>> =
        transitData.createRouteOperatingStatusesFlow(liveBusCountByRouteId)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded()
        }
        viewModelScope.launch(Dispatchers.Default) {
            val initialIndex = runCatching { gtfsSyncService.loadInitialIndex().index }
                .onSuccess { index -> _routeIndex.value = index }
                .onFailure { err ->
                    Logger.withTag("MapVM").e(err) { "Failed to load local GTFS route index" }
                }
                .getOrNull() ?: return@launch

            viewModelScope.launch(Dispatchers.IO) {
                syncGtfsRouteIndex(baseIndex = initialIndex, force = false)
            }
        }
        transitData.startBackgroundTasks()
        viewModelScope.launch(Dispatchers.IO) {
            delay(250.milliseconds)
            preloadMapRuntime()
        }
    }

    fun toggleCicloviaMode() = transitData.toggleCicloviaMode()
    fun setCicloviaOverride(override: CicloviaOverride) = transitData.setCicloviaOverride(override)
    fun resetCicloviaToAuto() = transitData.resetCicloviaToAuto()
    fun toggleHideOutOfServiceJourneys() = transitData.toggleHideOutOfServiceJourneys()

    fun updateSearchQuery(query: String) = searchEngine.updateSearchQuery(query)
    fun clearSearchQuery() = searchEngine.clearSearchQuery()

    fun updateUserLocation(location: UserLocation?) {
        _userLocation.value = location
    }

    fun setSitpDestinationRadius(radiusMeters: Int) = selection.setSitpDestinationRadius(radiusMeters)

    fun togglePointSearchMode() = pointSearch.togglePointSearchMode()

    fun onMapPointSelected(
        longitude: Double,
        latitude: Double,
        explicitLabel: String? = null,
    ) = pointSearch.onMapPointSelected(longitude, latitude, explicitLabel)

    fun useMyLocationAsOrigin() = pointSearch.useMyLocationAsOrigin()
    fun startPickingPoint(role: PointSearchRole) = pointSearch.startPickingPoint(role)
    fun cancelPickingPoint() = pointSearch.cancelPickingPoint()
    fun clearPointAnchor(role: PointSearchRole) = pointSearch.clearPointAnchor(role)
    fun setOriginPointRadius(radiusMeters: Int) = pointSearch.setOriginPointRadius(radiusMeters)
    fun setDestinationPointRadius(radiusMeters: Int) = pointSearch.setDestinationPointRadius(radiusMeters)
    fun swapPointAnchors() = pointSearch.swapPointAnchors()

    fun onStopTapped(stopKey: String) {
        if (stopKey.isBlank()) return
        if (selection.isPointSearchActive) {
            pointSearch.selectStopAsPoint(stopKey)
        } else {
            selection.onStopTappedInStationMode(stopKey)
        }
    }

    fun removeSelectedStop(stopKey: String) = selection.removeSelectedStop(stopKey)
    fun reverseStopOrder() = selection.reverseStopOrder()
    fun reorderSelectedStop(fromIndex: Int, toIndex: Int) = selection.reorderSelectedStop(fromIndex, toIndex)
    fun toggleStopPreservingInspection(stopKey: String) = selection.toggleStopPreservingInspection(stopKey)
    fun openRouteDetail(routeId: String) = selection.openRouteDetail(routeId)
    fun closeRouteDetail() = selection.closeRouteDetail()
    fun togglePinRoute(routeId: String) = selection.togglePinRoute(routeId)
    fun toggleShowAllSingleStopRoutes() = selection.toggleShowAllSingleStopRoutes()
    fun selectJourney(journeyId: String) = selection.selectJourney(journeyId)
    fun closeActiveJourney() = selection.closeActiveJourney()
    fun selectActiveJourneyLegRoute(legIndex: Int, routeId: String) =
        selection.selectActiveJourneyLegRoute(legIndex, routeId)

    fun openFavorite(favorite: TransitFavorite) = favoritesController.openFavorite(favorite)
    fun recalculateActiveFavoriteJourney() = favoritesController.recalculateActiveFavoriteJourney()
    fun dismissRecalculatingFavorite() = favoritesController.dismissRecalculatingFavorite()
    fun findStopByKey(stopKey: String): SelectedStop? = transitData.findStopByKey(stopKey)
    fun findMatchingFavorite(candidate: FavoriteCandidate): TransitFavorite? =
        favoritesController.findMatchingFavorite(candidate)

    fun addFavorite(
        candidate: FavoriteCandidate,
        customName: String? = null,
    ): TransitFavorite = favoritesController.addFavorite(candidate, customName)

    fun renameFavorite(
        favoriteId: String,
        newName: String,
    ): Boolean = favoritesController.renameFavorite(favoriteId, newName)

    fun deleteFavorite(favoriteId: String): Boolean = favoritesController.deleteFavorite(favoriteId)

    fun replaceFavoriteJourney(
        favoriteId: String,
        candidate: FavoriteCandidate.Journey,
    ): TransitFavorite.Journey? = favoritesController.replaceFavoriteJourney(favoriteId, candidate)

    fun setRealtimePollingActive(isForeground: Boolean) = liveBusCoordinator.setForegroundActive(isForeground)
    fun toggleRealtimePaused() = liveBusCoordinator.togglePaused()

    fun selectLiveBus(vehicleId: String) {
        liveBusCoordinator.selectVehicle(vehicleId)
        selection.showSheet()
    }

    fun clearSelectedLiveBus() = liveBusCoordinator.selectVehicle(null)
    fun toggleFollowLiveBus(vehicleId: String) = liveBusCoordinator.toggleFollowVehicle(vehicleId)
    fun followLiveBus(vehicleId: String) = liveBusCoordinator.followVehicle(vehicleId)
    fun stopFollowingLiveBus() = liveBusCoordinator.stopFollowingVehicle()
    fun dismissBoardedBusSuggestion(vehicleId: String) = liveBusCoordinator.dismissBoardedSuggestion(vehicleId)
    fun refreshLiveBusesNow() = liveBusCoordinator.refreshNow()

    fun clearPinnedRoutes() = selection.clearPinnedRoutes()
    fun hideInactiveRoutes(routeIds: Set<String>) = selection.hideInactiveRoutes(routeIds)
    fun clearSelection() = selection.clearSelection()
    fun dismissSheet() = selection.dismissSheet()
    fun showSheet() = selection.showSheet()

    fun toggleSitpZones() = transitData.toggleSitpZones()
    fun toggleTrunkLines() = transitData.toggleTrunkLines()
    fun updateMapVisualSettings(transform: (MapVisualSettings) -> MapVisualSettings) =
        transitData.updateMapVisualSettings(transform)

    fun resetMapVisualSettings() = transitData.resetMapVisualSettings()

    fun setDataSaverMode(enabled: Boolean) {
        realtimePreferences.dataSaverMode = enabled
        _realtimeConfig.value = realtimePreferences.loadConfig()
        liveBusCoordinator.onPreferencesUpdated()
    }

    fun setHeadContentLengthGuard(enabled: Boolean) {
        realtimePreferences.useHeadContentLengthGuard = enabled
        _realtimeConfig.value = realtimePreferences.loadConfig()
        liveBusCoordinator.onPreferencesUpdated()
    }

    fun updateCustomRealtimeServer(
        baseUrl: String?,
        supportsRouteFiltering: Boolean,
    ) {
        realtimePreferences.customBaseUrl          = baseUrl
        realtimePreferences.supportsRouteFiltering = supportsRouteFiltering
        _realtimeConfig.value = realtimePreferences.loadConfig()
        liveBusCoordinator.onPreferencesUpdated()
    }

    fun resetRealtimeServerToOfficial() {
        realtimePreferences.customBaseUrl          = null
        realtimePreferences.supportsRouteFiltering = false
        _realtimeConfig.value = realtimePreferences.loadConfig()
        liveBusCoordinator.onPreferencesUpdated()
    }

    fun checkTransitUpdates() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded(force = false)
            syncGtfsRouteIndex(baseIndex = _routeIndex.value, force = false)
        }
    }

    fun forceRefresh() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.syncIfNeeded(force = true)
            syncGtfsRouteIndex(baseIndex = _routeIndex.value, force = true)
        }
    }

    fun retryGtfsSync() {
        viewModelScope.launch(Dispatchers.IO) {
            syncGtfsRouteIndex(baseIndex = _routeIndex.value, force = true)
        }
    }

    fun clearGtfsCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { gtfsSyncService.clearCacheAndReloadBundled().index }
                .onSuccess { bundled ->
                    _routeIndex.value = bundled
                    liveBusCoordinator.onRouteIndexUpdated()
                }
                .onFailure { err ->
                    Logger.withTag("MapVM").w(err) { "Failed to clear GTFS cache" }
                }
        }
    }

    private suspend fun syncGtfsRouteIndex(
        baseIndex: TransitRouteIndex,
        force: Boolean,
    ) {
        val current = if (baseIndex.routes.isNotEmpty()) baseIndex else _routeIndex.value
        if (current.routes.isEmpty()) return
        val outcome = gtfsSyncService.syncIfNeeded(currentIndex = current, force = force)
        if (outcome.updated) {
            _routeIndex.value = outcome.index
            liveBusCoordinator.onRouteIndexUpdated()
        }
    }

    override fun onCleared() {
        liveBusCoordinator.close()
        repository.close()
    }
}

internal fun scoreRouteSearchMatch(
    route: TransitRoute,
    normalizedQuery: String,
): Int? = com.feraxhp.tlr.viewModel.map.scoreRouteSearchMatch(route, normalizedQuery)
