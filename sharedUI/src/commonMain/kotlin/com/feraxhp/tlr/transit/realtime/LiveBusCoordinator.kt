package com.feraxhp.tlr.transit.realtime

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

import co.touchlab.kermit.Logger

import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex


private const val PROPAGATION_BUFFER_SECONDS = 1L
private const val MIN_POLL_DELAY_MILLIS      = 6_000L
private const val MAX_POLL_DELAY_MILLIS      = 28_000L
private const val ERROR_BASE_DELAY_MILLIS    = 10_000L
private const val TICK_INTERVAL_MILLIS       = 1_000L
private const val TRIP_UPDATES_CYCLE_MODULO  = 2
private const val MAX_CONSECUTIVE_HEAD_SKIPS = 1

/**
 * Coordinates lifecycle-aware GTFS-Realtime polling and 1-second trajectory projection.
 *
 * Guarantees zero network activity whenever [trackedRouteIdsFlow] is empty, the host
 * screen is backgrounded, or the user explicitly pauses live updates; aligns downloads
 * to TransMilenio's 26-second snapshot cadence, and supports manual single-shot refreshes
 * even while paused.
 */
@OptIn(ExperimentalTime::class)
class LiveBusCoordinator(
    private val scope: CoroutineScope,
    private val api: TransitRealtimeApi,
    private val preferences: TransitRealtimePreferences,
    private val routeIndexFlow: StateFlow<TransitRouteIndex>,
    private val stopDirectoryFlow: StateFlow<TransitStopDirectory>,
    private val trackedRouteIdsFlow: StateFlow<Set<String>>,
    private val isActiveJourneyFlow: StateFlow<Boolean>,
    private val boardingStopFlow: StateFlow<Pair<String, String>?>          = MutableStateFlow(null),
    private val approachingTargetsFlow: StateFlow<List<ApproachingLegTarget>> = MutableStateFlow(emptyList()),
    private val userLocationFlow: StateFlow<UserLocation?>                  = MutableStateFlow(null),
    private val isCicloviaModeActiveFlow: StateFlow<Boolean>                = MutableStateFlow(false),
    private val nowMillisProvider: () -> Long                               = { Clock.System.now().toEpochMilliseconds() },
) {
    private val logger             = Logger.withTag("LiveBusCoordinator")
    private val tracker            = LiveBusTracker()
    private val boardedBusDetector = BoardedBusDetector()

    private val _isForeground              = MutableStateFlow(true)
    private val _isUserPaused              = MutableStateFlow(false)
    private val _selectedVehicleId         = MutableStateFlow<String?>(null)
    private val _followedVehicleId         = MutableStateFlow<String?>(null)
    private val _dismissedBoardedVehicleId = MutableStateFlow<String?>(null)
    private val _manualRefreshSeq          = MutableStateFlow(0L)

    private val _feedState = MutableStateFlow(LiveBusFeedState())
    val feedState: StateFlow<LiveBusFeedState> = _feedState.asStateFlow()

    private val _geoJsonBundle = MutableStateFlow(LiveBusGeoJsonBundle())
    val geoJsonBundle: StateFlow<LiveBusGeoJsonBundle> = _geoJsonBundle.asStateFlow()

    private var pollingJob: Job?      = null
    private var tickJob: Job?         = null
    private var onDemandTripJob: Job? = null
    private var manualFetchJob: Job?  = null

    private var lastPositionsLength: Long?                              = null
    private var lastPositionsEtag: String?                              = null
    private var lastTripUpdatesLength: Long?                            = null
    private var lastTripUpdatesEtag: String?                            = null
    private var consecutiveHeadSkips: Int  = 0
    private var lastGeoJsonKey: GeoJsonKey? = null

    private var isLoading: Boolean    = false
    private var isRefreshing: Boolean = false
    private var errorMessage: String? = null

    init {
        observeActivation()
        observeContextSignals()
    }

    fun setForegroundActive(isForeground: Boolean) {
        _isForeground.value = isForeground
    }

    fun togglePaused() {
        _isUserPaused.value = !_isUserPaused.value
    }

    fun selectVehicle(vehicleId: String?) {
        _selectedVehicleId.value = vehicleId
        publishProjectedState(trackedRouteIdsFlow.value)

        if ((vehicleId != null) && !_isUserPaused.value) {
            val config   = preferences.loadConfig()
            val selected = _feedState.value.selectedBus
            if (config.dataSaverMode && (selected != null) && (selected.delaySeconds == null)) {
                fetchTripUpdatesOnDemand(trackedRouteIdsFlow.value)
            }
        }
    }

    fun toggleFollowVehicle(vehicleId: String) {
        val next = if (_followedVehicleId.value == vehicleId) null else vehicleId
        _followedVehicleId.value = next
        if ((next != null) && (_dismissedBoardedVehicleId.value == next)) {
            _dismissedBoardedVehicleId.value = null
        }
        publishProjectedState(trackedRouteIdsFlow.value)
    }

    fun followVehicle(vehicleId: String) {
        _followedVehicleId.value = vehicleId
        if (_dismissedBoardedVehicleId.value == vehicleId) {
            _dismissedBoardedVehicleId.value = null
        }
        publishProjectedState(trackedRouteIdsFlow.value)
    }

    fun stopFollowingVehicle() {
        if (_followedVehicleId.value == null) return
        _followedVehicleId.value = null
        publishProjectedState(trackedRouteIdsFlow.value)
    }

    fun dismissBoardedSuggestion(vehicleId: String) {
        _dismissedBoardedVehicleId.value = vehicleId
        publishProjectedState(trackedRouteIdsFlow.value)
    }

    fun refreshNow() {
        val routeIds = trackedRouteIdsFlow.value
        if (routeIds.isEmpty()) return

        if (_isUserPaused.value) {
            triggerSingleManualFetch(routeIds)
        } else {
            _manualRefreshSeq.value = _manualRefreshSeq.value + 1L
        }
    }

    /**
     * Resets cached HTTP validators (`ETag` / `Content-Length`) after GTFS-RT preferences
     * change so the new endpoint, data-saver setting, or HEAD guard applies immediately.
     */
    fun onPreferencesUpdated() {
        lastPositionsLength   = null
        lastPositionsEtag     = null
        lastTripUpdatesLength = null
        lastTripUpdatesEtag   = null
        consecutiveHeadSkips  = 0

        val isCustom = preferences.loadConfig().isCustomServer
        _feedState.value = _feedState.value.copy(isCustomServer = isCustom)

        val routeIds = trackedRouteIdsFlow.value
        if (routeIds.isNotEmpty() && _isForeground.value && !_isUserPaused.value) {
            _manualRefreshSeq.value = _manualRefreshSeq.value + 1L
        }
    }

    /**
     * Clears cached HTTP validators and triggers an immediate live-bus refresh whenever the
     * underlying [TransitRouteIndex] is hot-swapped (e.g., after a GitHub Pages full update
     * or a ~13 KB partial GTFS `route_id` patch), so newly aliased buses appear immediately.
     */
    fun onRouteIndexUpdated() {
        lastPositionsLength   = null
        lastPositionsEtag     = null
        lastTripUpdatesLength = null
        lastTripUpdatesEtag   = null
        consecutiveHeadSkips  = 0

        val routeIds = trackedRouteIdsFlow.value
        if (routeIds.isNotEmpty() && _isForeground.value && !_isUserPaused.value) {
            _manualRefreshSeq.value = _manualRefreshSeq.value + 1L
        }
    }

    fun close() {
        stopLoops()
        api.close()
    }

    private fun observeActivation() {
        scope.launch {
            combine(
                _isForeground,
                _isUserPaused,
                trackedRouteIdsFlow,
                routeIndexFlow,
                _manualRefreshSeq,
            ) { foreground, paused, routeIds, routeIndex, refreshSeq ->
                ActivationKey(
                    isTracking = foreground && routeIds.isNotEmpty() && routeIndex.routes.isNotEmpty(),
                    isPaused = paused,
                    routeIds = routeIds,
                    refreshSeq = refreshSeq,
                )
            }
                .distinctUntilChanged()
                .collect { key ->
                    if (!key.isTracking) {
                        stopLoops()
                        if (trackedRouteIdsFlow.value.isEmpty()) {
                            tracker.clear()
                            boardedBusDetector.clear()
                            lastPositionsLength              = null
                            lastPositionsEtag                = null
                            lastTripUpdatesLength            = null
                            lastTripUpdatesEtag              = null
                            consecutiveHeadSkips             = 0
                            _selectedVehicleId.value         = null
                            _followedVehicleId.value         = null
                            _dismissedBoardedVehicleId.value = null
                            errorMessage = null
                            isLoading    = false
                            isRefreshing = false
                            _feedState.value = LiveBusFeedState(
                                isPaused = key.isPaused,
                                isCustomServer = preferences.loadConfig().isCustomServer,
                            )
                            _geoJsonBundle.value = LiveBusGeoJsonBundle()
                            lastGeoJsonKey = null
                        }
                    } else if (key.isPaused) {
                        enterPausedMode(routeIds = key.routeIds)
                    } else {
                        val force = key.refreshSeq > 0L
                        restartLoops(routeIds = key.routeIds, forceFirstDownload = force)
                    }
                }
        }
    }

    private fun observeContextSignals() {
        scope.launch {
            combine(
                boardingStopFlow,
                approachingTargetsFlow,
                userLocationFlow,
                isCicloviaModeActiveFlow,
            ) { boarding, approachingTargets, userLoc, isCiclovia ->
                ContextSignalKey(boarding, approachingTargets, userLoc, isCiclovia)
            }
                .distinctUntilChanged()
                .collect {
                    val routeIds = trackedRouteIdsFlow.value
                    if (routeIds.isNotEmpty()) {
                        publishProjectedState(routeIds)
                    }
                }
        }
    }

    private fun stopLoops() {
        pollingJob?.cancel()
        pollingJob = null
        tickJob?.cancel()
        tickJob = null
        onDemandTripJob?.cancel()
        onDemandTripJob = null
        manualFetchJob?.cancel()
        manualFetchJob = null
    }

    private fun enterPausedMode(routeIds: Set<String>) {
        pollingJob?.cancel()
        pollingJob = null
        onDemandTripJob?.cancel()
        onDemandTripJob = null
        isLoading    = false
        isRefreshing = false

        publishProjectedState(routeIds)
        restartTickJob(routeIds)
    }

    private fun restartTickJob(routeIds: Set<String>) {
        tickJob?.cancel()
        tickJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                delay(TICK_INTERVAL_MILLIS.milliseconds)
                publishProjectedState(routeIds)
            }
        }
    }

    private fun triggerSingleManualFetch(routeIds: Set<String>) {
        if (manualFetchJob?.isActive == true) return
        val routeIndex = routeIndexFlow.value
        val gtfsIds    = resolveGtfsRouteIds(routeIds, routeIndex)
        if (gtfsIds.isEmpty()) return

        manualFetchJob = scope.launch(Dispatchers.IO) {
            val config      = preferences.loadConfig()
            val hasExisting = _feedState.value.headerTimestampSeconds != null
            isLoading    = !hasExisting
            isRefreshing = true
            publishProjectedState(routeIds)

            try {
                executePollStep(
                    config = config,
                    routeIds = routeIds,
                    routeIndex = routeIndex,
                    gtfsIds = gtfsIds,
                    cycleIndex = 0,
                    forceDownload = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "Sin conexión con TransMilenio en vivo"
                logger.w(e) { "Manual GTFS-RT refresh failed" }
            } finally {
                isLoading    = false
                isRefreshing = false
                publishProjectedState(routeIds)
            }
        }
    }

    private fun restartLoops(
        routeIds: Set<String>,
        forceFirstDownload: Boolean,
    ) {
        stopLoops()
        // Reset conditional tags whenever the tracked route set changes so custom proxy caches don't collide.
        lastPositionsEtag   = null
        lastTripUpdatesEtag = null

        val hasExisting = _feedState.value.headerTimestampSeconds != null
        isLoading    = !hasExisting
        isRefreshing = hasExisting
        publishProjectedState(routeIds)

        restartTickJob(routeIds)

        pollingJob = scope.launch(Dispatchers.IO) {
            var cycleIndex  = 0
            var errorStreak = 0

            while (isActive) {
                val config     = preferences.loadConfig()
                val routeIndex = routeIndexFlow.value
                val gtfsIds    = resolveGtfsRouteIds(routeIds, routeIndex)
                if (gtfsIds.isEmpty()) break

                val forceThisCycle  = forceFirstDownload && (cycleIndex == 0)
                val bypassHeadGuard = forceThisCycle ||
                    (cycleIndex == 0) ||
                    (consecutiveHeadSkips >= MAX_CONSECUTIVE_HEAD_SKIPS)

                isRefreshing = true
                publishProjectedState(routeIds)

                var nextDelayMs: Long

                try {
                    nextDelayMs = executePollStep(
                        config = config,
                        routeIds = routeIds,
                        routeIndex = routeIndex,
                        gtfsIds = gtfsIds,
                        cycleIndex = cycleIndex,
                        forceDownload = bypassHeadGuard,
                    )
                    errorStreak = 0
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorStreak++
                    errorMessage = "Sin conexión con TransMilenio en vivo"
                    logger.w(e) { "GTFS-RT poll failed (streak=$errorStreak)" }
                    nextDelayMs = (ERROR_BASE_DELAY_MILLIS * errorStreak.coerceAtMost(3))
                        .coerceAtMost(MAX_POLL_DELAY_MILLIS)
                } finally {
                    isLoading    = false
                    isRefreshing = false
                    publishProjectedState(routeIds)
                }

                cycleIndex++
                delay(nextDelayMs.milliseconds)
            }
        }
    }

    private suspend fun executePollStep(
        config: TransitRealtimeConfig,
        routeIds: Set<String>,
        routeIndex: TransitRouteIndex,
        gtfsIds: Set<String>,
        cycleIndex: Int,
        forceDownload: Boolean,
    ): Long {
        val nowMillis = nowMillisProvider()
        val posResult = api.fetchPositions(
            config = config,
            gtfsRouteIds = gtfsIds,
            lastContentLength = lastPositionsLength,
            lastEtag = lastPositionsEtag,
            forceDownload = forceDownload,
            nowEpochMillis = nowMillis,
        )

        val nextDelayMs = when (posResult) {
            is RealtimeFetchResult.Updated -> {
                val snapshot = posResult.data
                lastPositionsLength  = snapshot.contentLength
                lastPositionsEtag    = snapshot.etag
                consecutiveHeadSkips = 0
                errorMessage         = null

                tracker.ingestPositions(
                    snapshot = snapshot,
                    activeRouteIds = routeIds,
                    routeIndex = routeIndex,
                    directory = stopDirectoryFlow.value,
                )
                computeSynchronizedDelayMillis(
                    headerTimestampSeconds = snapshot.headerTimestampSeconds,
                    nowMillis = nowMillisProvider(),
                )
            }
            is RealtimeFetchResult.NotModified -> {
                consecutiveHeadSkips++
                errorMessage = null
                computeSynchronizedDelayMillis(
                    headerTimestampSeconds = _feedState.value.headerTimestampSeconds ?: 0L,
                    nowMillis = nowMillisProvider(),
                )
            }
        }

        val shouldFetchTripUpdates = shouldFetchTripUpdatesThisCycle(
            config = config,
            cycleIndex = cycleIndex,
            isActiveJourney = isActiveJourneyFlow.value,
        )
        if (shouldFetchTripUpdates) {
            fetchTripUpdatesInternal(
                config = config,
                gtfsIds = gtfsIds,
                forceDownload = forceDownload,
            )
        }

        return nextDelayMs
    }

    private fun fetchTripUpdatesOnDemand(routeIds: Set<String>) {
        if (onDemandTripJob?.isActive == true) return
        val config     = preferences.loadConfig()
        val routeIndex = routeIndexFlow.value
        val gtfsIds    = resolveGtfsRouteIds(routeIds, routeIndex)
        if (gtfsIds.isEmpty()) return

        onDemandTripJob = scope.launch(Dispatchers.IO) {
            runCatching {
                fetchTripUpdatesInternal(
                    config = config,
                    gtfsIds = gtfsIds,
                    forceDownload = true,
                )
            }
            publishProjectedState(routeIds)
        }
    }

    private suspend fun fetchTripUpdatesInternal(
        config: TransitRealtimeConfig,
        gtfsIds: Set<String>,
        forceDownload: Boolean,
    ) {
        val result = api.fetchTripUpdates(
            config = config,
            gtfsRouteIds = gtfsIds,
            lastContentLength = lastTripUpdatesLength,
            lastEtag = lastTripUpdatesEtag,
            forceDownload = forceDownload,
            nowEpochMillis = nowMillisProvider(),
        )
        if (result is RealtimeFetchResult.Updated) {
            val snapshot = result.data
            lastTripUpdatesLength = snapshot.contentLength
            lastTripUpdatesEtag   = snapshot.etag
            tracker.ingestTripUpdates(snapshot)
        }
    }

    private fun publishProjectedState(routeIds: Set<String>) {
        val boarding = boardingStopFlow.value
        val baseState = tracker.projectState(
            activeRouteIds = routeIds,
            nowEpochMillis = nowMillisProvider(),
            directory = stopDirectoryFlow.value,
            isLoading = isLoading,
            isRefreshing = isRefreshing,
            errorMessage = errorMessage,
            selectedVehicleId = _selectedVehicleId.value,
            isCustomServer = preferences.loadConfig().isCustomServer,
            isPaused = _isUserPaused.value,
            followedVehicleId = _followedVehicleId.value,
            boardingStopKey = boarding?.first,
            boardingStopName = boarding?.second,
            approachingTargets = approachingTargetsFlow.value,
            routeIndex = routeIndexFlow.value,
        )
        val detected = boardedBusDetector.evaluate(
            buses = baseState.buses,
            userLocation = userLocationFlow.value,
            dismissedVehicleId = _dismissedBoardedVehicleId.value,
            followedVehicleId = baseState.followedVehicleId,
        )
        val state = baseState.copy(detectedBoardedBus = detected)
        _feedState.value = state

        val isCicloviaActive = isCicloviaModeActiveFlow.value
        val geoKey = GeoJsonKey(
            buses = state.buses,
            selectedVehicleId = state.selectedVehicleId,
            followedVehicleId = state.followedVehicleId,
            approachingSegments = state.approachingSegments,
            isCicloviaModeActive = isCicloviaActive,
        )
        if (geoKey != lastGeoJsonKey) {
            lastGeoJsonKey = geoKey
            _geoJsonBundle.value = LiveBusGeoJson.buildBundle(
                buses = state.buses,
                selectedVehicleId = state.selectedVehicleId,
                followedVehicleId = state.followedVehicleId,
                approachingSegments = state.approachingSegments,
                isCicloviaModeActive = isCicloviaActive,
            )
        }
    }

    private fun shouldFetchTripUpdatesThisCycle(
        config: TransitRealtimeConfig,
        cycleIndex: Int,
        isActiveJourney: Boolean,
    ): Boolean {
        if ((cycleIndex % TRIP_UPDATES_CYCLE_MODULO) != 0) return false
        if (!config.dataSaverMode) return true
        return isActiveJourney || (_selectedVehicleId.value != null)
    }

    private fun resolveGtfsRouteIds(
        routeIds: Set<String>,
        routeIndex: TransitRouteIndex,
    ): Set<String> {
        val result = LinkedHashSet<String>(routeIds.size * 2)
        routeIds.forEach { id ->
            val route = routeIndex.resolveRoute(id) ?: return@forEach
            result.addAll(route.gtfsRouteIds)
        }
        return result
    }

    private fun computeSynchronizedDelayMillis(
        headerTimestampSeconds: Long,
        nowMillis: Long,
    ): Long {
        if (headerTimestampSeconds <= 0L) {
            return (OFFICIAL_GTFS_RT_REFRESH_SECONDS + PROPAGATION_BUFFER_SECONDS) * 1_000L
        }
        val targetMillis = (headerTimestampSeconds + OFFICIAL_GTFS_RT_REFRESH_SECONDS + PROPAGATION_BUFFER_SECONDS) * 1_000L
        val delta        = targetMillis - nowMillis
        return delta.coerceIn(MIN_POLL_DELAY_MILLIS, MAX_POLL_DELAY_MILLIS)
    }

    private data class ActivationKey(
        val isTracking: Boolean,
        val isPaused: Boolean,
        val routeIds: Set<String>,
        val refreshSeq: Long,
    )

    private data class ContextSignalKey(
        val boarding: Pair<String, String>?,
        val approachingTargets: List<ApproachingLegTarget>,
        val userLocation: UserLocation?,
        val isCicloviaModeActive: Boolean,
    )

    private data class GeoJsonKey(
        val buses: List<LiveBusState>,
        val selectedVehicleId: String?,
        val followedVehicleId: String?,
        val approachingSegments: List<ApproachingRouteSegment>,
        val isCicloviaModeActive: Boolean,
    )
}
