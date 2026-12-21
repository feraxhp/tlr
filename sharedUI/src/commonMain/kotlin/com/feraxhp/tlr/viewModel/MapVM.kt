package com.feraxhp.tlr.viewModel

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.transit.favorites.TransitFavoritesRepository
import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.realtime.TransitRealtimePreferences
import com.feraxhp.tlr.transit.realtime.TransitRealtimeConfig
import com.feraxhp.tlr.transit.realtime.ApproachingLegTarget
import com.feraxhp.tlr.transit.realtime.KtorTransitRealtimeApi
import com.feraxhp.tlr.transit.realtime.LiveBusGeoJsonBundle
import com.feraxhp.tlr.transit.realtime.LiveBusCoordinator
import com.feraxhp.tlr.transit.realtime.TransitRealtimeApi
import com.feraxhp.tlr.transit.realtime.LiveBusFeedState
import com.feraxhp.tlr.map.style.MapVisualPreferences
import com.feraxhp.tlr.map.style.MapVisualSettings
import com.feraxhp.tlr.transit.sync.GtfsIndexSyncService
import com.feraxhp.tlr.transit.sync.GtfsSyncInfo
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.loadBundledCicloviaCorridorsGeoJson
import com.feraxhp.tlr.transit.DEFAULT_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.filterSitpStopsWithRoutes
import com.feraxhp.tlr.transit.TransitScheduleEvaluator
import com.feraxhp.tlr.transit.MIN_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.MAX_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.SelectionGeoJsonBundle
import com.feraxhp.tlr.transit.TransitSelectionEngine
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitGeoJsonBundle
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.PointSearchInput
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.transit.TransitGeoJson
import com.feraxhp.tlr.transit.CicloviaStatus
import com.feraxhp.tlr.transit.distanceMeters
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.map.preloadMapRuntime
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute
import com.feraxhp.tlr.transit.PointAnchor
import com.feraxhp.tlr.transit.isTmStopKey


const val MAX_SITP_DESTINATION_RADIUS_METERS  = 600
const val SITP_DESTINATION_RADIUS_STEP_METERS = 50

private const val MAX_SEARCH_STOPS         = 18
private const val MAX_SEARCH_ROUTES        = 14
private const val MAX_NEARBY_STOPS         = 5
private const val POINT_LABEL_NEARBY_LIMIT = 450.0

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

private data class SelectionInput(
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
 * Activity-scoped ViewModel managing Bogotá transit station synchronization, directional
 * multi-station and route selection state, paired transfer journey computation, live GTFS-RT
 * bus tracking, user favorites, live search, SITP/trunk layer visibility, and GeoJSON
 * serialization.
 */
class MapVM(
    private val repository: TransitRepository,
    realtimeApi: TransitRealtimeApi = KtorTransitRealtimeApi(),
    private val realtimePreferences: TransitRealtimePreferences = TransitRealtimePreferences(),
    private val mapVisualPreferences: MapVisualPreferences = MapVisualPreferences(),
    private val favoritesRepository: TransitFavoritesRepository = TransitFavoritesRepository(),
    private val gtfsSyncService: GtfsIndexSyncService = GtfsIndexSyncService(),
) : ViewModel() {
    val syncState: StateFlow<TransitSyncState>   = repository.syncState
    val gtfsSyncStatus: StateFlow<GtfsSyncStatus> = gtfsSyncService.status
    val gtfsSyncInfo: StateFlow<GtfsSyncInfo>     = gtfsSyncService.syncInfo

    val mapVisualSettings: StateFlow<MapVisualSettings> = mapVisualPreferences.settingsFlow

    private val _realtimeConfig = MutableStateFlow(realtimePreferences.loadConfig())
    val realtimeConfig: StateFlow<TransitRealtimeConfig> = _realtimeConfig.asStateFlow()

    val favorites: StateFlow<List<TransitFavorite>> = favoritesRepository.favorites

    private val _activeFavoriteJourneyId = MutableStateFlow<String?>(null)
    val activeFavoriteJourney: StateFlow<TransitFavorite.Journey?> = combine(
        _activeFavoriteJourneyId,
        favorites,
    ) { activeId, list ->
        if (activeId == null) null
        else list.firstOrNull { it.id == activeId } as? TransitFavorite.Journey
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _recalculatingFavoriteId = MutableStateFlow<String?>(null)
    val recalculatingFavorite: StateFlow<TransitFavorite.Journey?> = combine(
        _recalculatingFavoriteId,
        favorites,
    ) { recalcId, list ->
        if (recalcId == null) null
        else list.firstOrNull { it.id == recalcId } as? TransitFavorite.Journey
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val _showSitpZones = MutableStateFlow(mapVisualPreferences.settingsFlow.value.defaultShowSitpZones)
    val showSitpZones: StateFlow<Boolean> = _showSitpZones.asStateFlow()

    private val _showTrunkLines = MutableStateFlow(mapVisualPreferences.settingsFlow.value.defaultShowTrunkLines)
    val showTrunkLines: StateFlow<Boolean> = _showTrunkLines.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _userLocation             = MutableStateFlow<UserLocation?>(null)
    private val _routeIndex               = MutableStateFlow(TransitRouteIndex.Empty)
    private val _selectionInput           = MutableStateFlow(SelectionInput())
    private val _bogotaNow                = MutableStateFlow<LocalDateTime>(BogotaTransitCalendar.nowBogota())
    private val _cicloviaOverride         = MutableStateFlow(CicloviaOverride.AUTO)
    private val _hideOutOfServiceJourneys = MutableStateFlow(false)
    val hideOutOfServiceJourneys: StateFlow<Boolean> = _hideOutOfServiceJourneys.asStateFlow()

    private val _cicloviaCorridorsGeoJson = MutableStateFlow("""{"type":"FeatureCollection","features":[]}""")
    val cicloviaCorridorsGeoJson: StateFlow<String> = _cicloviaCorridorsGeoJson.asStateFlow()

    val cicloviaStatus: StateFlow<CicloviaStatus> = combine(
        _bogotaNow,
        _cicloviaOverride,
        _routeIndex,
    ) { nowBogota, override, baseIndex ->
        BogotaTransitCalendar.computeCicloviaStatus(
            dateTime = nowBogota,
            override = override,
            gtfsHolidays = baseIndex.holidayDates,
            affectedRoutesCount = baseIndex.cicloviaAffectedRoutesCount,
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BogotaTransitCalendar.computeCicloviaStatus(
                dateTime = _bogotaNow.value,
                override = CicloviaOverride.AUTO,
                gtfsHolidays = emptySet(),
                affectedRoutesCount = 0,
            ),
        )

    private val isCicloviaModeActiveFlow: StateFlow<Boolean> = cicloviaStatus
        .map { it.isEffectiveActive }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = cicloviaStatus.value.isEffectiveActive,
        )

    private val effectiveRouteIndex: StateFlow<TransitRouteIndex> = combine(
        _routeIndex,
        cicloviaStatus.map { it.effectiveMode }.distinctUntilChanged(),
    ) { baseIndex, mode ->
        baseIndex.forServiceMode(mode)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = TransitRouteIndex.Empty,
        )

    private val activeSitpStops: StateFlow<List<SitpStopEntity>> = combine(
        repository.sitpStops,
        _routeIndex,
    ) { sitpStops, routeIndex ->
        filterSitpStopsWithRoutes(sitpStops = sitpStops, routeIndex = routeIndex)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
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
            started = SharingStarted.Lazily,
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
            started = SharingStarted.Lazily,
            initialValue = TransitGeoJsonBundle(),
        )

    val transitCacheSummary: StateFlow<TransitCacheSummary> = combine(
        combine(
            repository.tmStations,
            repository.tmWagons,
            repository.tmTrunkLines,
        ) { stations, wagons, trunks ->
            Triple(stations.size, wagons.size, trunks.size)
        },
        combine(
            activeSitpStops,
            repository.sitpZones,
            _routeIndex,
        ) { sitpStops, sitpZones, routeIndex ->
            Triple(sitpStops.size, sitpZones.size, routeIndex.routes.size)
        },
    ) { tmCounts, sitpCounts ->
        TransitCacheSummary(
            tmStationsCount = tmCounts.first,
            tmWagonsCount = tmCounts.second,
            tmTrunkLinesCount = tmCounts.third,
            sitpStopsCount = sitpCounts.first,
            sitpZonesCount = sitpCounts.second,
            routesCount = sitpCounts.third,
        )
    }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitCacheSummary(),
        )

    val selectionState: StateFlow<TransitSelectionState> = combine(
        _selectionInput,
        _userLocation,
        stopDirectory,
        effectiveRouteIndex,
    ) { input, userLocation, directory, routeIndex ->
        val pointInput = if (input.pointSearchActive) {
            val resolvedOrigin = if (input.usesMyLocationForOrigin && (userLocation != null)) {
                PointAnchor(
                    longitude = userLocation.longitude,
                    latitude = userLocation.latitude,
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
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitSelectionState(),
        )

    private val trackedLiveRouteIds: StateFlow<Set<String>> = selectionState
        .map { it.liveTrackedRouteIds }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptySet(),
        )

    private val isActiveJourneyOpen: StateFlow<Boolean> = selectionState
        .map { it.activeJourney != null }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false,
        )

    private val boardingStopTarget: StateFlow<Pair<String, String>?> = selectionState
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
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    private val approachingLegTargets: StateFlow<List<ApproachingLegTarget>> = selectionState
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
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val liveBusCoordinator = LiveBusCoordinator(
        scope = viewModelScope,
        api = realtimeApi,
        preferences = realtimePreferences,
        routeIndexFlow = effectiveRouteIndex,
        stopDirectoryFlow = stopDirectory,
        trackedRouteIdsFlow = trackedLiveRouteIds,
        isActiveJourneyFlow = isActiveJourneyOpen,
        boardingStopFlow = boardingStopTarget,
        approachingTargetsFlow = approachingLegTargets,
        userLocationFlow = _userLocation.asStateFlow(),
        isCicloviaModeActiveFlow = isCicloviaModeActiveFlow,
    )

    val liveBusState: StateFlow<LiveBusFeedState> = liveBusCoordinator.feedState
    val liveBusGeoJson: StateFlow<LiveBusGeoJsonBundle> = liveBusCoordinator.geoJsonBundle

    val routeOperatingStatuses: StateFlow<Map<String, RouteOperatingStatus>> = combine(
        effectiveRouteIndex,
        _bogotaNow,
        liveBusState.map { it.liveBusCountByRouteId }.distinctUntilChanged(),
    ) { routeIndex, nowBogota, liveCounts ->
        if (routeIndex.routes.isEmpty()) return@combine emptyMap()
        buildMap(routeIndex.routes.size) {
            routeIndex.routes.forEach { route ->
                put(
                    route.id,
                    TransitScheduleEvaluator.evaluate(
                        route = route,
                        nowBogota = nowBogota,
                        gtfsHolidays = routeIndex.holidayDates,
                        activeLiveBusCount = liveCounts[route.id] ?: 0,
                    ),
                )
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    val favoriteServiceAlerts: StateFlow<Map<String, FavoriteServiceAlert>> = combine(
        favorites,
        effectiveRouteIndex,
        cicloviaStatus,
        _bogotaNow,
        liveBusState.map { it.liveBusCountByRouteId }.distinctUntilChanged(),
    ) { savedFavorites, routeIndex, ciclovia, nowBogota, liveCounts ->
        if (savedFavorites.isEmpty() || routeIndex.routes.isEmpty()) return@combine emptyMap()
        buildMap(savedFavorites.size) {
            savedFavorites.forEach { fav ->
                val alert = TransitScheduleEvaluator.evaluateFavoriteAlert(
                    favorite = fav,
                    routeIndex = routeIndex,
                    cicloviaStatus = ciclovia,
                    nowBogota = nowBogota,
                    liveBusCountByRouteId = liveCounts,
                )
                if (alert.hasAnyAlert) {
                    put(fav.id, alert)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    val selectionGeoJson: StateFlow<SelectionGeoJsonBundle> = combine(
        selectionState,
        stopDirectory,
    ) { state, directory ->
        val isPointMode = state.pointSearch.isActive && (state.inspectedRoute == null)
        val selectedKeys = if (isPointMode) {
            state.activeEndpointStopKeys
        } else {
            state.selectedStops.mapTo(HashSet()) { it.stopKey }
        }
        val visibleRouteStops = if (state.isTmOnlyMode && (state.inspectedRoute == null)) {
            state.highlightedStopKeys.filterTo(HashSet(), ::isTmStopKey)
        } else {
            state.highlightedStopKeys
        }
        val showStopRadius = !isPointMode &&
            (state.inspectedRoute == null) &&
            (state.destinationRadiusCenter != null) &&
            (state.sitpDestinationRadiusMeters > 0)

        TransitGeoJson.buildSelectionBundle(
            activeSegments = state.activeSegments,
            selectedStopKeys = selectedKeys,
            transferStopKeys = state.transferStopKeys,
            routeStopKeys = visibleRouteStops,
            stopLocations = directory.locationsByKey,
            originRadiusCenter = if (isPointMode) state.pointSearch.origin else null,
            originRadiusMeters = if (isPointMode) state.pointSearch.originRadiusMeters else 0,
            destinationRadiusCenter = if (showStopRadius) state.destinationRadiusCenter else null,
            destinationRadiusMeters = when {
                isPointMode    -> state.pointSearch.destinationRadiusMeters
                showStopRadius -> state.sitpDestinationRadiusMeters
                else           -> 0
            },
            destinationPin = if (isPointMode) state.pointSearch.destination else null,
            walkingConnectors = if (isPointMode) state.walkingConnectors else emptyList(),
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
        effectiveRouteIndex,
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
        viewModelScope.launch(Dispatchers.Default) {
            runCatching { loadBundledCicloviaCorridorsGeoJson() }
                .onSuccess { geoJson -> _cicloviaCorridorsGeoJson.value = geoJson }
                .onFailure { err ->
                    Logger.withTag("MapVM").w(err) { "Failed to load bundled Ciclovía corridors GeoJSON" }
                }
        }
        viewModelScope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(30.seconds)
                val latest = BogotaTransitCalendar.nowBogota()
                if (latest != _bogotaNow.value) {
                    _bogotaNow.value = latest
                }
            }
        }
        // Pre-warm native map library & static transit GeoJSON off the main thread after cold start
        // so opening MapScreen hits an already-loaded runtime & bundle without blocking initial frames.
        viewModelScope.launch(Dispatchers.IO) {
            delay(250.milliseconds)
            preloadMapRuntime()
        }
        viewModelScope.launch(Dispatchers.Default) {
            delay(350.milliseconds)
            stopDirectory.first { it != TransitStopDirectory.Empty }
            geoJsonBundle.first { it != TransitGeoJsonBundle() }
        }
    }

    fun toggleCicloviaMode() {
        val status = cicloviaStatus.value
        _cicloviaOverride.value = when {
            status.isEffectiveActive && status.isAutoActive  -> CicloviaOverride.FORCE_OFF
            status.isEffectiveActive && !status.isAutoActive -> CicloviaOverride.AUTO
            !status.isEffectiveActive && status.isAutoActive -> CicloviaOverride.AUTO
            else                                             -> CicloviaOverride.FORCE_ON
        }
    }

    fun setCicloviaOverride(override: CicloviaOverride) {
        _cicloviaOverride.value = override
    }

    fun resetCicloviaToAuto() {
        _cicloviaOverride.value = CicloviaOverride.AUTO
    }

    fun toggleHideOutOfServiceJourneys() {
        _hideOutOfServiceJourneys.update { !it }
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
     * Toggles point-to-point (zone-to-zone) search mode.
     *
     * When enabled with a live GPS fix already available, automatically binds origin to
     * `"Mi ubicación"` and prepares the map to pick the destination point.
     */
    fun togglePointSearchMode() {
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
        _selectionInput.update { current ->
            if (current.pointSearchActive) {
                SelectionInput()
            } else {
                val hasGps = _userLocation.value != null
                SelectionInput(
                    pointSearchActive = true,
                    usesMyLocationForOrigin = hasGps,
                    activePickingRole = if (hasGps) PointSearchRole.DESTINATION else PointSearchRole.ORIGIN,
                    isSheetDismissed = false,
                )
            }
        }
    }

    /**
     * Places a point-to-point origin or destination pin at `(lon, lat)` from either a map
     * tap while picking or a long-press anywhere on the map.
     */
    fun onMapPointSelected(
        longitude: Double,
        latitude: Double,
        explicitLabel: String? = null,
    ) {
        if (!longitude.isFinite() || !latitude.isFinite()) return
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
        val label = explicitLabel?.takeIf { it.isNotBlank() }
            ?: resolveFriendlyPointLabel(longitude, latitude, stopDirectory.value)
        val anchor = PointAnchor(
            longitude = longitude,
            latitude = latitude,
            label = label,
            isMyLocation = false,
        )

        _selectionInput.update { current ->
            val hasOrigin = current.originPoint != null ||
                (current.usesMyLocationForOrigin && (_userLocation.value != null))
            val targetRole = when {
                !current.pointSearchActive       -> PointSearchRole.ORIGIN
                current.activePickingRole != null -> current.activePickingRole
                !hasOrigin                        -> PointSearchRole.ORIGIN
                else                              -> PointSearchRole.DESTINATION
            }

            if (targetRole == PointSearchRole.ORIGIN) {
                val nextPicking = if (current.destinationPoint == null) {
                    PointSearchRole.DESTINATION
                } else {
                    null
                }
                current.copy(
                    selectedStopKeys = emptyList(),
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                    pointSearchActive = true,
                    originPoint = anchor,
                    usesMyLocationForOrigin = false,
                    activePickingRole = nextPicking,
                    isSheetDismissed = false,
                )
            } else {
                current.copy(
                    selectedStopKeys = emptyList(),
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                    pointSearchActive = true,
                    destinationPoint = anchor,
                    activePickingRole = null,
                    isSheetDismissed = false,
                )
            }
        }
    }

    /**
     * Binds the point-to-point origin dynamically to the user's live GPS location.
     */
    fun useMyLocationAsOrigin() {
        _selectionInput.update { current ->
            val nextPicking = if (current.destinationPoint == null) {
                PointSearchRole.DESTINATION
            } else {
                null
            }
            current.copy(
                selectedStopKeys = emptyList(),
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                inspectedRouteId = null,
                pointSearchActive = true,
                originPoint = null,
                usesMyLocationForOrigin = true,
                activePickingRole = nextPicking,
                isSheetDismissed = false,
            )
        }
    }

    /**
     * Activates map-picking mode for [role] and temporarily hides the sheet so the full
     * map canvas is visible for tapping the exact spot.
     */
    fun startPickingPoint(role: PointSearchRole) {
        _selectionInput.update { current ->
            current.copy(
                pointSearchActive = true,
                activePickingRole = role,
                inspectedRouteId = null,
                isSheetDismissed = true,
            )
        }
    }

    fun cancelPickingPoint() {
        _selectionInput.update { current ->
            current.copy(
                activePickingRole = null,
                isSheetDismissed = false,
            )
        }
    }

    fun clearPointAnchor(role: PointSearchRole) {
        _selectionInput.update { current ->
            when (role) {
                PointSearchRole.ORIGIN -> current.copy(
                    originPoint = null,
                    usesMyLocationForOrigin = false,
                    activePickingRole = PointSearchRole.ORIGIN,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                )
                PointSearchRole.DESTINATION -> current.copy(
                    destinationPoint = null,
                    activePickingRole = PointSearchRole.DESTINATION,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                )
            }
        }
    }

    fun setOriginPointRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS)
        _selectionInput.update { current ->
            if (current.originRadiusMeters == clamped) current
            else current.copy(originRadiusMeters = clamped)
        }
    }

    fun setDestinationPointRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS)
        _selectionInput.update { current ->
            if (current.destinationRadiusMeters == clamped) current
            else current.copy(destinationRadiusMeters = clamped)
        }
    }

    /**
     * Swaps origin and destination anchors (and their radii) in point-to-point mode,
     * freezing a live GPS origin into a concrete destination anchor when swapped.
     */
    fun swapPointAnchors() {
        _selectionInput.update { current ->
            if (!current.pointSearchActive) return@update current
            val effectiveOrigin = if (current.usesMyLocationForOrigin) {
                _userLocation.value?.let { loc ->
                    PointAnchor(
                        longitude = loc.longitude,
                        latitude = loc.latitude,
                        label = "Mi ubicación",
                        isMyLocation = false,
                    )
                } ?: current.originPoint
            } else {
                current.originPoint
            }
            if ((effectiveOrigin == null) && (current.destinationPoint == null)) return@update current

            current.copy(
                originPoint = current.destinationPoint,
                destinationPoint = effectiveOrigin,
                originRadiusMeters = current.destinationRadiusMeters,
                destinationRadiusMeters = current.originRadiusMeters,
                usesMyLocationForOrigin = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                inspectedRouteId = null,
            )
        }
    }

    /**
     * Toggles [stopKey] in the ordered selection list:
     * - If point-to-point mode is active, uses the stop's coordinates and name as the next
     *   point anchor (so search/nearby hits work seamlessly in point-to-point mode too!).
     * - Otherwise toggles the stop in station-to-station mode.
     */
    fun onStopTapped(stopKey: String) {
        if (stopKey.isBlank()) return
        if (_selectionInput.value.pointSearchActive) {
            val stop = stopDirectory.value.resolveStop(stopKey) ?: return
            onMapPointSelected(
                longitude = stop.longitude,
                latitude = stop.latitude,
                explicitLabel = stop.name,
            )
            return
        }
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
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
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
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

    /**
     * Reverses the ordered stop selection (`Origin <-> Destination`) and resets active
     * journey picks so directional routes recalculate immediately.
     */
    fun reverseStopOrder() {
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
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

    /**
     * Moves the selected stop at [fromIndex] to [toIndex] during drag-to-reorder and
     * resets active journey picks so directional routes recalculate for the new order.
     */
    fun reorderSelectedStop(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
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
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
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
     * Two-step journey selection:
     * - 1st tap: isolates and zooms to [journeyId] on the map for preview.
     * - 2nd tap on the already-highlighted card: commits [journeyId] as the Active Journey,
     *   navigating the Bottom Sheet into step-by-step ride mode and tracking its live buses.
     */
    fun selectJourney(journeyId: String) {
        _activeFavoriteJourneyId.value = null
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

    /**
     * Exits Active Journey mode and returns to the journey comparison list while keeping
     * the journey highlighted on the map.
     */
    fun closeActiveJourney() {
        _activeFavoriteJourneyId.value = null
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

    /**
     * Switches the chosen bus route for a specific transfer leg inside Active Journey mode.
     */
    fun selectActiveJourneyLegRoute(legIndex: Int, routeId: String) {
        _selectionInput.update { current ->
            if (current.activeJourneyId == null) return@update current
            current.copy(
                activeJourneyLegRoutes = current.activeJourneyLegRoutes + (legIndex to routeId),
            )
        }
    }

    /**
     * Opens a saved [TransitFavorite] directly on the map:
     * - [TransitFavorite.Station] selects the stop.
     * - [TransitFavorite.Route] opens Route Detail inspection and tracks its live buses.
     * - [TransitFavorite.Journey] restores the saved stops and chosen leg routes into Active
     *   Journey mode without recalculating or overwriting the favorite.
     */
    fun openFavorite(favorite: TransitFavorite) {
        liveBusCoordinator.selectVehicle(null)
        _recalculatingFavoriteId.value = null

        when (favorite) {
            is TransitFavorite.Station -> {
                _activeFavoriteJourneyId.value = null
                _selectionInput.value = SelectionInput(
                    selectedStopKeys = listOf(favorite.stopKey),
                    isSheetDismissed = false,
                )
            }
            is TransitFavorite.Route -> {
                _activeFavoriteJourneyId.value = null
                val resolvedId = _routeIndex.value.resolveRoute(favorite.routeId)?.id ?: favorite.routeId
                _selectionInput.value = SelectionInput(
                    inspectedRouteId = resolvedId,
                    isSheetDismissed = false,
                )
            }
            is TransitFavorite.Journey -> {
                _activeFavoriteJourneyId.value = favorite.id
                val legOverrides = favorite.legs.mapIndexed { idx, leg -> idx to leg.routeId }.toMap()
                _selectionInput.value = SelectionInput(
                    selectedStopKeys = favorite.stopKeys,
                    selectedJourneyIds = setOf(favorite.journeyId),
                    activeJourneyId = favorite.journeyId,
                    activeJourneyLegRoutes = legOverrides,
                    savedJourneyLegs = favorite.legs,
                    sitpDestinationRadiusMeters = favorite.sitpDestinationRadiusMeters,
                    isSheetDismissed = false,
                )
            }
        }
    }

    /**
     * Exits the currently opened favorite journey and shows recalculated journey options for
     * its stops without modifying the saved favorite. Long-pressing any recalculated option
     * allows either saving it as a new favorite or replacing this favorite with confirmation.
     */
    fun recalculateActiveFavoriteJourney() {
        val activeFav = activeFavoriteJourney.value ?: return
        liveBusCoordinator.selectVehicle(null)
        _recalculatingFavoriteId.value = activeFav.id
        _activeFavoriteJourneyId.value = null
        _selectionInput.update { current ->
            current.copy(
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                savedJourneyLegs = emptyList(),
                inspectedRouteId = null,
                isSheetDismissed = false,
            )
        }
    }

    fun dismissRecalculatingFavorite() {
        _recalculatingFavoriteId.value = null
    }

    fun findStopByKey(stopKey: String): SelectedStop? =
        stopDirectory.value.resolveStop(stopKey)

    fun findMatchingFavorite(candidate: FavoriteCandidate): TransitFavorite? =
        favoritesRepository.findMatch(candidate)

    fun addFavorite(
        candidate: FavoriteCandidate,
        customName: String? = null,
    ): TransitFavorite = favoritesRepository.add(candidate, customName)

    fun renameFavorite(
        favoriteId: String,
        newName: String,
    ): Boolean = favoritesRepository.rename(favoriteId, newName)

    fun deleteFavorite(favoriteId: String): Boolean {
        val deleted = favoritesRepository.delete(favoriteId)
        if (deleted) {
            if (_activeFavoriteJourneyId.value == favoriteId) {
                _activeFavoriteJourneyId.value = null
            }
            if (_recalculatingFavoriteId.value == favoriteId) {
                _recalculatingFavoriteId.value = null
            }
        }
        return deleted
    }

    fun replaceFavoriteJourney(
        favoriteId: String,
        candidate: FavoriteCandidate.Journey,
    ): TransitFavorite.Journey? {
        val replaced = favoritesRepository.replaceJourney(favoriteId, candidate) ?: return null
        _recalculatingFavoriteId.value = null
        openFavorite(replaced)
        return replaced
    }

    fun setRealtimePollingActive(isForeground: Boolean) {
        liveBusCoordinator.setForegroundActive(isForeground)
    }

    fun toggleRealtimePaused() {
        liveBusCoordinator.togglePaused()
    }

    fun selectLiveBus(vehicleId: String) {
        liveBusCoordinator.selectVehicle(vehicleId)
        _selectionInput.update { current ->
            if (!current.isSheetDismissed) current else current.copy(isSheetDismissed = false)
        }
    }

    fun clearSelectedLiveBus() {
        liveBusCoordinator.selectVehicle(null)
    }

    fun toggleFollowLiveBus(vehicleId: String) {
        liveBusCoordinator.toggleFollowVehicle(vehicleId)
    }

    fun followLiveBus(vehicleId: String) {
        liveBusCoordinator.followVehicle(vehicleId)
    }

    fun stopFollowingLiveBus() {
        liveBusCoordinator.stopFollowingVehicle()
    }

    fun dismissBoardedBusSuggestion(vehicleId: String) {
        liveBusCoordinator.dismissBoardedSuggestion(vehicleId)
    }

    fun refreshLiveBusesNow() {
        liveBusCoordinator.refreshNow()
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

    /**
     * Hides tracked routes that currently have no active live buses while preserving
     * any remaining active routes on the map.
     */
    fun hideInactiveRoutes(routeIds: Set<String>) {
        if (routeIds.isEmpty()) return
        val currentState = selectionState.value
        _selectionInput.update { current ->
            when {
                (current.inspectedRouteId != null) && (current.inspectedRouteId in routeIds) -> {
                    current.copy(inspectedRouteId = null)
                }
                current.activeJourneyId != null -> {
                    _activeFavoriteJourneyId.value = null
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
        _activeFavoriteJourneyId.value = null
        _recalculatingFavoriteId.value = null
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
            current.copy(isSheetDismissed = false)
        }
    }

    fun toggleSitpZones() {
        _showSitpZones.update { !it }
    }

    fun toggleTrunkLines() {
        _showTrunkLines.update { !it }
    }

    fun updateMapVisualSettings(transform: (MapVisualSettings) -> MapVisualSettings) {
        val previous = mapVisualSettings.value
        val updated  = mapVisualPreferences.update(transform)
        if (updated.defaultShowTrunkLines != previous.defaultShowTrunkLines) {
            _showTrunkLines.value = updated.defaultShowTrunkLines
        }
        if (updated.defaultShowSitpZones != previous.defaultShowSitpZones) {
            _showSitpZones.value = updated.defaultShowSitpZones
        }
    }

    fun resetMapVisualSettings() {
        val defaults = mapVisualPreferences.resetToDefaults()
        _showTrunkLines.value = defaults.defaultShowTrunkLines
        _showSitpZones.value  = defaults.defaultShowSitpZones
    }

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
            val score = scoreRouteSearchMatch(route, normalizedQuery) ?: return@mapNotNull null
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
 * Scores a [TransitRoute] against an already-normalized search query across its canonical
 * `shortName`, paired/absorbed `aliasShortNames`, and `longName`. Lower scores rank higher.
 */
internal fun scoreRouteSearchMatch(
    route: TransitRoute,
    normalizedQuery: String,
): Int? {
    val shortNorm = normalizeSearchText(route.shortName)
    if (shortNorm == normalizedQuery) return 0

    var bestAliasScore = Int.MAX_VALUE
    route.aliasShortNames.forEach { alias ->
        val aliasNorm = normalizeSearchText(alias)
        val candidate = when {
            aliasNorm == normalizedQuery        -> 1
            aliasNorm.startsWith(normalizedQuery) -> 3
            aliasNorm.contains(normalizedQuery) -> 5
            else                                -> Int.MAX_VALUE
        }
        if (candidate < bestAliasScore) bestAliasScore = candidate
    }
    if (bestAliasScore == 1) return 1

    if (shortNorm.startsWith(normalizedQuery)) return 2
    if (bestAliasScore == 3) return 3
    if (shortNorm.contains(normalizedQuery)) return 4
    if (bestAliasScore == 5) return 5

    val longNorm = normalizeSearchText(route.longName)
    return when {
        longNorm.startsWith(normalizedQuery) -> 6
        longNorm.contains(normalizedQuery)   -> 7
        else                                 -> null
    }
}

/**
 * Generates a friendly neighborhood/landmark label for an arbitrary tapped map coordinate
 * using the closest known TransMilenio station or SITP stop within [POINT_LABEL_NEARBY_LIMIT].
 */
private fun resolveFriendlyPointLabel(
    longitude: Double,
    latitude: Double,
    directory: TransitStopDirectory,
): String {
    var bestName: String? = null
    var bestDist          = POINT_LABEL_NEARBY_LIMIT

    directory.tmStationsByKey.values.forEach { stop ->
        val dist = distanceMeters(longitude, latitude, stop.longitude, stop.latitude)
        if (dist < bestDist) {
            bestDist = dist
            bestName = stop.name
        }
    }
    directory.sitpStopsByKey.values.forEach { stop ->
        val dist = distanceMeters(longitude, latitude, stop.longitude, stop.latitude)
        if (dist < bestDist) {
            bestDist = dist
            bestName = stop.name.ifBlank { stop.stop.cenefa }
        }
    }

    return if (bestName != null) "Cerca de $bestName" else "Punto en el mapa"
}

/**
 * Lowercases and strips common Spanish diacritics for fast accent-insensitive matching
 * across Kotlin Multiplatform targets (no `java.text.Normalizer` dependency).
 */
private fun normalizeSearchText(input: String): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input) {
        if (ch in '\u0300'..'\u036F') continue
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
