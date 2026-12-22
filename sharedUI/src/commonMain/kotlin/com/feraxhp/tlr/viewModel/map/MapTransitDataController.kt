package com.feraxhp.tlr.viewModel.map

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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.transit.loadBundledCicloviaCorridorsGeoJson
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.map.style.MapVisualPreferences
import com.feraxhp.tlr.map.style.MapVisualSettings
import com.feraxhp.tlr.viewModel.TransitCacheSummary
import com.feraxhp.tlr.transit.filterSitpStopsWithRoutes
import com.feraxhp.tlr.transit.TransitScheduleEvaluator
import com.feraxhp.tlr.transit.SelectionGeoJsonBundle
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitGeoJsonBundle
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRepository
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.transit.TransitGeoJson
import com.feraxhp.tlr.transit.CicloviaStatus
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.isTmStopKey


/**
 * Owns static transit datasets, Bogotá clock & Ciclovía mode evaluation, layer visibility,
 * visual style preferences, schedule status projection, and GeoJSON bundle construction.
 */
internal class MapTransitDataController(
    private val scope: CoroutineScope,
    repository: TransitRepository,
    private val mapVisualPreferences: MapVisualPreferences,
    baseRouteIndex: StateFlow<TransitRouteIndex>,
) {
    val mapVisualSettings: StateFlow<MapVisualSettings> = mapVisualPreferences.settingsFlow

    private val _showSitpZones = MutableStateFlow(mapVisualPreferences.settingsFlow.value.defaultShowSitpZones)
    val showSitpZones: StateFlow<Boolean> = _showSitpZones.asStateFlow()

    private val _showTrunkLines = MutableStateFlow(mapVisualPreferences.settingsFlow.value.defaultShowTrunkLines)
    val showTrunkLines: StateFlow<Boolean> = _showTrunkLines.asStateFlow()

    private val _bogotaNow = MutableStateFlow<LocalDateTime>(BogotaTransitCalendar.nowBogota())
    val bogotaNow: StateFlow<LocalDateTime> = _bogotaNow.asStateFlow()

    private val _cicloviaOverride         = MutableStateFlow(CicloviaOverride.AUTO)
    private val _hideOutOfServiceJourneys = MutableStateFlow(false)
    val hideOutOfServiceJourneys: StateFlow<Boolean> = _hideOutOfServiceJourneys.asStateFlow()

    private val _cicloviaCorridorsGeoJson = MutableStateFlow("""{"type":"FeatureCollection","features":[]}""")
    val cicloviaCorridorsGeoJson: StateFlow<String> = _cicloviaCorridorsGeoJson.asStateFlow()

    val cicloviaStatus: StateFlow<CicloviaStatus> = combine(
        _bogotaNow,
        _cicloviaOverride,
        baseRouteIndex,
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
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = BogotaTransitCalendar.computeCicloviaStatus(
                dateTime = _bogotaNow.value,
                override = CicloviaOverride.AUTO,
                gtfsHolidays = emptySet(),
                affectedRoutesCount = 0,
            ),
        )

    val isCicloviaModeActiveFlow: StateFlow<Boolean> = cicloviaStatus
        .map { it.isEffectiveActive }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = cicloviaStatus.value.isEffectiveActive,
        )

    val effectiveRouteIndex: StateFlow<TransitRouteIndex> = combine(
        baseRouteIndex,
        cicloviaStatus.map { it.effectiveMode }.distinctUntilChanged(),
    ) { baseIndex, mode ->
        baseIndex.forServiceMode(mode)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = TransitRouteIndex.Empty,
        )

    private val activeSitpStops: StateFlow<List<SitpStopEntity>> = combine(
        repository.sitpStops,
        baseRouteIndex,
    ) { sitpStops, routeIndex ->
        filterSitpStopsWithRoutes(sitpStops = sitpStops, routeIndex = routeIndex)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.Lazily,
            initialValue = emptyList(),
        )

    val stopDirectory: StateFlow<TransitStopDirectory> = combine(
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
            scope = scope,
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
            scope = scope,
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
            baseRouteIndex,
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
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransitCacheSummary(),
        )

    fun startBackgroundTasks() {
        scope.launch(Dispatchers.Default) {
            runCatching { loadBundledCicloviaCorridorsGeoJson() }
                .onSuccess { geoJson -> _cicloviaCorridorsGeoJson.value = geoJson }
                .onFailure { err ->
                    Logger.withTag("MapVM").w(err) { "Failed to load bundled Ciclovía corridors GeoJSON" }
                }
        }
        scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(30.seconds)
                val latest = BogotaTransitCalendar.nowBogota()
                if (latest != _bogotaNow.value) {
                    _bogotaNow.value = latest
                }
            }
        }
        scope.launch(Dispatchers.Default) {
            delay(350.milliseconds)
            stopDirectory.first { it != TransitStopDirectory.Empty }
            geoJsonBundle.first { it != TransitGeoJsonBundle() }
        }
    }

    fun createSelectionGeoJsonFlow(
        selectionState: StateFlow<TransitSelectionState>,
    ): StateFlow<SelectionGeoJsonBundle> = combine(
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
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SelectionGeoJsonBundle(),
        )

    fun createRouteOperatingStatusesFlow(
        liveBusCountByRouteId: Flow<Map<String, Int>>,
    ): StateFlow<Map<String, RouteOperatingStatus>> = combine(
        effectiveRouteIndex,
        _bogotaNow,
        liveBusCountByRouteId,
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
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    fun findStopByKey(stopKey: String): SelectedStop? =
        stopDirectory.value.resolveStop(stopKey)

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
}
