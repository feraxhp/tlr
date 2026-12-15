package com.feraxhp.tlr.transit

import kotlin.math.floor
import kotlin.math.hypot

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity


private const val PORTAL_STATION_TYPE        = 1
private const val CROSS_MODE_TRANSFER_DEG    = 0.0011 // ~120m walking transfer radius
private const val SPATIAL_GRID_CELLS_PER_DEG = 900.0  // ~123m per grid cell in Bogotá
private const val STOP_WEIGHT_METERS         = 400.0  // Balances stop count vs. path length
private const val MAX_TRANSFER_OPTIONS       = 80
private const val MAX_TRANSFER_HUBS          = 20
private const val MAX_SEGMENT_BRANCHES       = 4
private const val MAX_MULTI_WAYPOINT_BEAM    = 16
private const val ALT_TRANSFER_EXTRA_STOPS   = 0

/**
 * A user-selected transit stop or station (TransMilenio or SITP) backed by its Room entity.
 */
@Immutable
sealed interface SelectedStop {
    val stopKey: String
    val name: String
    val address: String
    val zoneLetter: String
    val latitude: Double
    val longitude: Double

    @Immutable
    data class TransMilenio(
        override val stopKey: String,
        val station: TmStationEntity,
        override val zoneLetter: String,
        val isPortal: Boolean,
    ) : SelectedStop {
        override val name: String      get() = station.name
        override val address: String   get() = station.address
        override val latitude: Double  get() = station.latitude
        override val longitude: Double get() = station.longitude
    }

    @Immutable
    data class Sitp(
        override val stopKey: String,
        val stop: SitpStopEntity,
        override val zoneLetter: String,
    ) : SelectedStop {
        override val name: String      get() = stop.name
        override val address: String   get() = stop.address
        override val latitude: Double  get() = stop.latitude
        override val longitude: Double get() = stop.longitude
    }
}

/**
 * Intermediate stop or station where two routes intersect to form a transfer.
 */
@Immutable
data class TransferStopInfo(
    val stopKey: String,
    val name: String,
    val isTm: Boolean,
)

/**
 * Single directional bus ride from [fromStopKey] to [toStopKey] along [route].
 */
@Immutable
data class JourneyLeg(
    val route: TransitRoute,
    val fromStopKey: String,
    val toStopKey: String,
    val fromStopName: String,
    val toStopName: String,
    val stopKeys: List<String>,
    val stopCount: Int,
    val distanceMeters: Double,
    val boardingWagonHint: String?,
)

/**
 * Complete directional travel option connecting all selected waypoints in order:
 * - 1 leg for a direct route (`Origin -> ... -> Destination`).
 * - 2+ legs for transfer journeys (`Origin -> Transfer -> Destination`, or chained
 *   across 3+ selected waypoints).
 */
@Immutable
data class JourneyOption(
    val id: String,
    val legs: List<JourneyLeg>,
    val transferStops: List<TransferStopInfo>,
    val totalStops: Int,
    val totalDistanceMeters: Double,
) {
    val isDirect: Boolean get() = legs.size == 1
    val transferCount: Int get() = (legs.size - 1).coerceAtLeast(0)
}

/**
 * One directional stage inside a grouped transfer hub card (e.g., `Origin -> Transfer Hub`),
 * collecting every route that serves that stage ordered by fewest stops.
 */
@Immutable
data class TransferLegGroup(
    val fromStopKey: String,
    val toStopKey: String,
    val fromStopName: String,
    val toStopName: String,
    val routes: List<TransitRoute>,
    val bestStopCount: Int,
)

/**
 * Single transfer card grouping all paired transfer journeys that share the same transfer
 * station(s), avoiding repetitive cards when multiple buses serve the same transfer hub.
 */
@Immutable
data class TransferHubGroup(
    val id: String,
    val transferStops: List<TransferStopInfo>,
    val legGroups: List<TransferLegGroup>,
    val bestJourney: JourneyOption,
    val bestTotalStops: Int,
    val bestDistanceMeters: Double,
    val allHighlightTransferStops: List<TransferStopInfo>,
) {
    val transferCount: Int get() = (legGroups.size - 1).coerceAtLeast(1)
}

/**
 * Single ordered stop displayed inside the dedicated Route Detail sheet view.
 */
@Immutable
data class InspectedRouteStop(
    val stopKey: String,
    val name: String,
    val wagonHint: String?,
    val longitude: Double?,
    val latitude: Double?,
    val isSelectedStop: Boolean,
    val isTransferStop: Boolean,
)

/**
 * Detailed breakdown of a single route opened by tapping any colored route pill.
 */
@Immutable
data class InspectedRouteDetail(
    val route: TransitRoute,
    val stops: List<InspectedRouteStop>,
    val totalDistanceMeters: Double,
)

/**
 * Route slice ready to serialize into GeoJSON for MapLibre rendering.
 *
 * When [fromStopKey] and [toStopKey] are non-null, the route polyline is clipped strictly
 * to the segment between those stops so irrelevant tail geometry is omitted.
 */
@Immutable
data class ActiveRouteSegment(
    val route: TransitRoute,
    val fromStopKey: String?,
    val toStopKey: String?,
    val stopKeys: List<String>,
    val isPrimary: Boolean,
)

/**
 * Geographic bounding box computed for auto-framing the MapLibre camera around the
 * active selection, clipped journey segments, or inspected route.
 */
@Immutable
data class SelectionCameraBounds(
    val key: String,
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double,
    val isSinglePoint: Boolean,
)

/**
 * Complete derived selection state driving both the interactive Bottom Sheet and the
 * MapLibre route/stop highlight layers.
 */
@Immutable
data class TransitSelectionState(
    val selectedStops: List<SelectedStop>          = emptyList(),
    val pinnedRouteIds: Set<String>                = emptySet(),
    val showAllSingleStopRoutes: Boolean           = false,
    val selectedJourneyIds: Set<String>            = emptySet(),
    val activeJourneyIds: Set<String>              = emptySet(),
    val singleStopRoutes: List<TransitRoute>       = emptyList(),
    val directJourneys: List<JourneyOption>        = emptyList(),
    val transferHubGroups: List<TransferHubGroup>  = emptyList(),
    val inspectedRoute: InspectedRouteDetail?      = null,
    val activeSegments: List<ActiveRouteSegment>   = emptyList(),
    val transferStopKeys: Set<String>              = emptySet(),
    val highlightedStopKeys: Set<String>           = emptySet(),
    val cameraBounds: SelectionCameraBounds?       = null,
    val isSheetDismissed: Boolean                  = false,
    val isRouteIndexReady: Boolean                 = false,
) {
    val hasSelection: Boolean
        get() = selectedStops.isNotEmpty() || pinnedRouteIds.isNotEmpty() || (inspectedRoute != null)

    val isSheetVisible: Boolean
        get() = hasSelection && !isSheetDismissed

    /** True when the first selected stop is a TransMilenio station, hiding SITP stops from map & tap hits. */
    val isTmOnlyMode: Boolean
        get() = selectedStops.firstOrNull() is SelectedStop.TransMilenio

    val selectedTmStationKeys: Set<String>
        get() = selectedStops
            .asSequence()
            .filterIsInstance<SelectedStop.TransMilenio>()
            .map { it.stopKey }
            .toSet()

    val transferTmStationKeys: Set<String>
        get() = transferStopKeys
            .asSequence()
            .filter(::isTmStopKey)
            .toSet()
}

/**
 * Pre-indexed stop lookup table built once whenever the Room transit snapshot updates,
 * keeping tap resolution and selection recomputation sub-millisecond.
 */
@Immutable
class TransitStopDirectory(
    val tmStationsByKey: Map<String, SelectedStop.TransMilenio>,
    val sitpStopsByKey: Map<String, SelectedStop.Sitp>,
    val locationsByKey: Map<String, StopLocation>,
) {
    fun resolveStop(stopKey: String): SelectedStop? {
        return tmStationsByKey[stopKey] ?: sitpStopsByKey[stopKey]
    }

    fun resolveName(stopKey: String): String {
        return locationsByKey[stopKey]?.name
            ?: stopKey.removePrefix("tm:").removePrefix("sitp:")
    }

    companion object {
        val Empty = TransitStopDirectory(
            tmStationsByKey = emptyMap(),
            sitpStopsByKey = emptyMap(),
            locationsByKey = emptyMap(),
        )

        fun build(
            tmStations: List<TmStationEntity>,
            trunkLines: List<TmTrunkLineEntity>,
            sitpStops: List<SitpStopEntity>,
        ): TransitStopDirectory {
            val letterByTrunkId = trunkLines.associate { it.trunkId to it.letter }
            val tmMap           = HashMap<String, SelectedStop.TransMilenio>(tmStations.size * 2)
            val sitpMap         = HashMap<String, SelectedStop.Sitp>(sitpStops.size * 2)
            val locations       = HashMap<String, StopLocation>((tmStations.size + sitpStops.size) * 2)

            tmStations
                .filter { it.wagonCount > 0 }
                .forEach { station ->
                    val key = station.canonicalKey()
                    val selected = SelectedStop.TransMilenio(
                        stopKey = key,
                        station = station,
                        zoneLetter = resolveStationZoneLetter(station, letterByTrunkId),
                        isPortal = (station.stationType == PORTAL_STATION_TYPE) ||
                            station.name.startsWith("Portal", ignoreCase = true),
                    )
                    tmMap[key] = selected
                    locations[key] = StopLocation(
                        stopKey = key,
                        name = station.name,
                        longitude = station.longitude,
                        latitude = station.latitude,
                        isTm = true,
                    )
                }

            sitpStops.forEach { stop ->
                val key = sitpStopKey(stop.cenefa)
                val selected = SelectedStop.Sitp(
                    stopKey = key,
                    stop = stop,
                    zoneLetter = extractSitpZoneLetter(stop.zone),
                )
                sitpMap[key] = selected
                locations[key] = StopLocation(
                    stopKey = key,
                    name = stop.name.ifBlank { stop.cenefa },
                    longitude = stop.longitude,
                    latitude = stop.latitude,
                    isTm = false,
                )
            }

            return TransitStopDirectory(
                tmStationsByKey = tmMap,
                sitpStopsByKey = sitpMap,
                locationsByKey = locations,
            )
        }
    }
}

/**
 * Pure directional selection engine implementing Option A on-demand map visualization:
 * - 1 station: clean map by default; draws routes only when pinned or `"Ver todas"` is active.
 * - 2+ stations (`Origin -> ... -> Destination`): computes strictly ordered direct routes
 *   and paired transfer journeys sorted by fewest stops and shortest trajectory, clipping
 *   every drawn segment cleanly to the exact travel interval.
 */
object TransitSelectionEngine {
    fun compute(
        selectedStopKeys: List<String>,
        pinnedRouteIds: Set<String>,
        showAllSingleStopRoutes: Boolean,
        selectedJourneyIds: Set<String>,
        inspectedRouteId: String?,
        isSheetDismissed: Boolean,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): TransitSelectionState {
        val isReady        = routeIndex.routes.isNotEmpty()
        val selectedStops  = selectedStopKeys.mapNotNull(directory::resolveStop)
        val validPinned    = pinnedRouteIds.mapNotNull { routeIndex.routeById[it] }
        val validPinIds    = validPinned.mapTo(LinkedHashSet()) { it.id }
        val inspected      = inspectedRouteId?.let { routeIndex.routeById[it] }

        if (selectedStops.isEmpty() && validPinned.isEmpty() && inspected == null) {
            return TransitSelectionState(isRouteIndexReady = isReady)
        }

        val selectedKeySet = selectedStops.mapTo(LinkedHashSet()) { it.stopKey }

        val baseState: TransitSelectionState = when {
            // Route-only selection (future route search or direct route inspection).
            selectedStops.isEmpty() -> {
                val sharedStops = findSharedStopsAmongRoutes(validPinned, excludedKeys = emptySet())
                val segments    = validPinned.map { route ->
                    ActiveRouteSegment(
                        route = route,
                        fromStopKey = null,
                        toStopKey = null,
                        stopKeys = route.stops.map { it.stopKey },
                        isPrimary = true,
                    )
                }
                TransitSelectionState(
                    pinnedRouteIds = validPinIds,
                    singleStopRoutes = validPinned,
                    activeSegments = segments,
                    transferStopKeys = sharedStops,
                    highlightedStopKeys = collectSegmentStopKeys(segments),
                    isSheetDismissed = isSheetDismissed,
                    isRouteIndexReady = isReady,
                )
            }

            // Single station selected (Option A): clean map until specific route(s) or "Ver todas" is toggled.
            selectedStops.size == 1 -> {
                val singleStop  = selectedStops.first()
                val allAtStop   = routeIndex.routesAt(singleStop.stopKey)
                val drawnRoutes = when {
                    validPinned.isNotEmpty() -> validPinned
                    showAllSingleStopRoutes  -> allAtStop
                    else                     -> emptyList()
                }
                val segments = drawnRoutes.map { route ->
                    ActiveRouteSegment(
                        route = route,
                        fromStopKey = null,
                        toStopKey = null,
                        stopKeys = route.stops.map { it.stopKey },
                        isPrimary = true,
                    )
                }
                val pinnedOverlap = if (validPinned.size >= 2) {
                    findSharedStopsAmongRoutes(validPinned, excludedKeys = selectedKeySet)
                } else {
                    emptySet()
                }

                TransitSelectionState(
                    selectedStops = selectedStops,
                    pinnedRouteIds = validPinIds,
                    showAllSingleStopRoutes = showAllSingleStopRoutes,
                    singleStopRoutes = allAtStop,
                    activeSegments = segments,
                    transferStopKeys = pinnedOverlap,
                    highlightedStopKeys = collectSegmentStopKeys(segments),
                    isSheetDismissed = isSheetDismissed,
                    isRouteIndexReady = isReady,
                )
            }

            // 2+ stops selected: ordered directional trip Origin -> ... -> Destination.
            else -> {
                val waypointKeys   = selectedStops.map { it.stopKey }
                val directJourneys = computeDirectJourneys(
                    waypointKeys = waypointKeys,
                    directory = directory,
                    routeIndex = routeIndex,
                )
                val directRouteIds = directJourneys.mapTo(HashSet()) { it.legs.first().route.id }

                val rawTransferJourneys = if (waypointKeys.size == 2) {
                    computePairwiseTransferJourneys(
                        fromKey = waypointKeys[0],
                        toKey = waypointKeys[1],
                        directRouteIds = directRouteIds,
                        directory = directory,
                        routeIndex = routeIndex,
                    )
                } else {
                    computeMultiWaypointJourneys(
                        waypointKeys = waypointKeys,
                        directRouteIds = directRouteIds,
                        directory = directory,
                        routeIndex = routeIndex,
                    )
                }

                val transferHubGroups = groupTransferJourneysByHub(
                    journeys = rawTransferJourneys,
                    directory = directory,
                )

                val directById = directJourneys.associateBy { it.id }
                val hubById    = transferHubGroups.associateBy { it.id }

                val validSelectedIds = selectedJourneyIds.filterTo(LinkedHashSet()) { id ->
                    (id in directById) || (id in hubById)
                }

                // Option A active map selection:
                // 1) User explicitly picked direct card(s) or transfer hub card(s) -> draw only those.
                // 2) Direct journeys exist -> draw clipped direct journeys only.
                // 3) Only transfer hubs exist -> draw the #1 best transfer hub's representative journey.
                val activeIds = LinkedHashSet<String>()
                val activeJourneys = ArrayList<JourneyOption>()
                val activeTransferKeys = LinkedHashSet<String>()

                when {
                    validSelectedIds.isNotEmpty() -> {
                        validSelectedIds.forEach { id ->
                            directById[id]?.let { journey ->
                                activeIds.add(id)
                                activeJourneys.add(journey)
                            }
                            hubById[id]?.let { hub ->
                                activeIds.add(id)
                                activeJourneys.add(hub.bestJourney)
                                hub.allHighlightTransferStops.forEach { stop ->
                                    if (stop.stopKey !in selectedKeySet) {
                                        activeTransferKeys.add(stop.stopKey)
                                    }
                                }
                            }
                        }
                    }
                    directJourneys.isNotEmpty() -> {
                        directJourneys.forEach { journey ->
                            activeIds.add(journey.id)
                            activeJourneys.add(journey)
                        }
                    }
                    transferHubGroups.isNotEmpty() -> {
                        val topHub = transferHubGroups.first()
                        activeIds.add(topHub.id)
                        activeJourneys.add(topHub.bestJourney)
                        topHub.allHighlightTransferStops.forEach { stop ->
                            if (stop.stopKey !in selectedKeySet) {
                                activeTransferKeys.add(stop.stopKey)
                            }
                        }
                    }
                }

                val activeSegments = buildActiveSegments(activeJourneys)

                TransitSelectionState(
                    selectedStops = selectedStops,
                    selectedJourneyIds = validSelectedIds,
                    activeJourneyIds = activeIds,
                    directJourneys = directJourneys,
                    transferHubGroups = transferHubGroups,
                    activeSegments = activeSegments,
                    transferStopKeys = activeTransferKeys,
                    highlightedStopKeys = collectSegmentStopKeys(activeSegments),
                    isSheetDismissed = isSheetDismissed,
                    isRouteIndexReady = isReady,
                )
            }
        }

        // Route detail mode: isolate ONLY the inspected route on the map while keeping
        // the full underlying state ready to restore when navigating back.
        val resolvedState = if (inspected != null) {
            val detail = buildInspectedRouteDetail(
                route = inspected,
                selectedStopKeys = selectedKeySet,
                transferStopKeys = baseState.transferStopKeys,
                directory = directory,
            )
            val inspectedSegment = ActiveRouteSegment(
                route = inspected,
                fromStopKey = null,
                toStopKey = null,
                stopKeys = inspected.stops.map { it.stopKey },
                isPrimary = true,
            )
            baseState.copy(
                inspectedRoute = detail,
                activeSegments = listOf(inspectedSegment),
                highlightedStopKeys = inspected.stopKeySet,
            )
        } else {
            baseState
        }

        val cameraBounds = computeCameraBounds(
            state = resolvedState,
            directory = directory,
        )
        return resolvedState.copy(cameraBounds = cameraBounds)
    }

    /**
     * Groups transfer journeys that share the same primary transfer hub(s) into a single
     * [TransferHubGroup] card, collecting every valid route for each leg sorted by stop count.
     */
    private fun groupTransferJourneysByHub(
        journeys: List<JourneyOption>,
        directory: TransitStopDirectory,
    ): List<TransferHubGroup> {
        if (journeys.isEmpty()) return emptyList()

        val byHubKey = LinkedHashMap<String, MutableList<JourneyOption>>()
        journeys.forEach { journey ->
            val primaryHubKeys = primaryTransferKeysFor(journey)
            val hubKey = "hub:${journey.legs.size}:" + primaryHubKeys.joinToString("|")
            byHubKey.getOrPut(hubKey) { ArrayList() }.add(journey)
        }

        return byHubKey.entries
            .map { (hubId, group) ->
                val sortedGroup = group.sortedWith(JOURNEY_COMPARATOR)
                val best        = sortedGroup.first()
                val legCount    = best.legs.size

                val primaryHubKeys   = primaryTransferKeysFor(best)
                val primaryHubInfos  = primaryHubKeys.map { toTransferStopInfo(it, directory) }
                val allHighlightInfo = LinkedHashMap<String, TransferStopInfo>()
                primaryHubInfos.forEach { allHighlightInfo[it.stopKey] = it }
                best.transferStops.forEach { stop ->
                    if (stop.stopKey !in allHighlightInfo) {
                        allHighlightInfo[stop.stopKey] = stop
                    }
                }

                val legGroups = (0 until legCount).map { stageIdx ->
                    val bestLeg = best.legs[stageIdx]
                    val minStopsByRoute = LinkedHashMap<String, Pair<TransitRoute, Int>>()
                    sortedGroup.forEach { option ->
                        val leg = option.legs.getOrNull(stageIdx) ?: return@forEach
                        val existing = minStopsByRoute[leg.route.id]
                        if (existing == null || leg.stopCount < existing.second) {
                            minStopsByRoute[leg.route.id] = leg.route to leg.stopCount
                        }
                    }

                    val orderedRoutes = minStopsByRoute.values
                        .sortedWith(
                            compareBy<Pair<TransitRoute, Int>>(
                                { it.second },
                                { it.first.agency.sortOrder },
                                { it.first.shortName.length },
                                { it.first.shortName },
                            ),
                        )
                        .map { it.first }

                    val fromKey = if (stageIdx == 0) bestLeg.fromStopKey else primaryHubKeys[stageIdx - 1]
                    val toKey   = if (stageIdx == legCount - 1) bestLeg.toStopKey else primaryHubKeys[stageIdx]

                    TransferLegGroup(
                        fromStopKey = fromKey,
                        toStopKey = toKey,
                        fromStopName = directory.resolveName(fromKey),
                        toStopName = directory.resolveName(toKey),
                        routes = orderedRoutes,
                        bestStopCount = minStopsByRoute.values.minOf { it.second },
                    )
                }

                TransferHubGroup(
                    id = hubId,
                    transferStops = primaryHubInfos,
                    legGroups = legGroups,
                    bestJourney = best,
                    bestTotalStops = best.totalStops,
                    bestDistanceMeters = best.totalDistanceMeters,
                    allHighlightTransferStops = allHighlightInfo.values.toList(),
                )
            }
            .sortedWith(
                compareBy<TransferHubGroup>(
                    { it.transferCount },
                    { candidateScore(it.bestTotalStops, it.bestDistanceMeters) },
                    { it.bestTotalStops },
                    { it.bestDistanceMeters },
                ),
            )
            .take(MAX_TRANSFER_HUBS)
    }

    private fun primaryTransferKeysFor(journey: JourneyOption): List<String> {
        if (journey.legs.size == 2 && journey.transferStops.isNotEmpty()) {
            return listOf(journey.transferStops.first().stopKey)
        }
        return journey.legs.dropLast(1).map { it.toStopKey }
    }

    private fun buildInspectedRouteDetail(
        route: TransitRoute,
        selectedStopKeys: Set<String>,
        transferStopKeys: Set<String>,
        directory: TransitStopDirectory,
    ): InspectedRouteDetail {
        val stops = route.stops.map { stop ->
            val location = directory.locationsByKey[stop.stopKey]
            InspectedRouteStop(
                stopKey = stop.stopKey,
                name = location?.name ?: directory.resolveName(stop.stopKey),
                wagonHint = stop.wagonHint,
                longitude = location?.longitude,
                latitude = location?.latitude,
                isSelectedStop = stop.stopKey in selectedStopKeys,
                isTransferStop = stop.stopKey in transferStopKeys,
            )
        }
        val polyCoords = decodePolyline(route.encodedPolyline)
        val totalDist  = if (polyCoords.size >= 2) {
            polylineLengthMeters(polyCoords)
        } else if (route.stops.size >= 2) {
            estimateStopChainDistance(route, 0, route.stops.lastIndex, directory)
        } else {
            0.0
        }
        return InspectedRouteDetail(
            route = route,
            stops = stops,
            totalDistanceMeters = totalDist,
        )
    }

    private fun computeCameraBounds(
        state: TransitSelectionState,
        directory: TransitStopDirectory,
    ): SelectionCameraBounds? {
        var minLon = Double.POSITIVE_INFINITY
        var maxLon = Double.NEGATIVE_INFINITY
        var minLat = Double.POSITIVE_INFINITY
        var maxLat = Double.NEGATIVE_INFINITY
        var count  = 0

        fun include(lon: Double, lat: Double) {
            if (!lon.isFinite() || !lat.isFinite()) return
            if (lon < minLon) minLon = lon
            if (lon > maxLon) maxLon = lon
            if (lat < minLat) minLat = lat
            if (lat > maxLat) maxLat = lat
            count++
        }

        state.activeSegments.forEach { segment ->
            val decoded = decodePolyline(segment.route.encodedPolyline)
            val coords  = if (
                (decoded.size >= 2) &&
                (segment.fromStopKey != null) &&
                (segment.toStopKey != null)
            ) {
                val fromLoc = directory.locationsByKey[segment.fromStopKey]
                val toLoc   = directory.locationsByKey[segment.toStopKey]
                if (fromLoc != null && toLoc != null) {
                    clipPolylineBetween(decoded, fromLoc, toLoc)
                } else {
                    decoded
                }
            } else {
                decoded
            }

            if (coords.isNotEmpty()) {
                coords.forEach { (lon, lat) -> include(lon, lat) }
            } else {
                segment.stopKeys.forEach { key ->
                    val loc = directory.locationsByKey[key] ?: return@forEach
                    include(loc.longitude, loc.latitude)
                }
            }
        }

        // Only fold selected & transfer stops into bounds when not isolating a single route detail.
        if (state.inspectedRoute == null) {
            state.selectedStops.forEach { stop ->
                include(stop.longitude, stop.latitude)
            }
            state.transferStopKeys.forEach { key ->
                val loc = directory.locationsByKey[key] ?: return@forEach
                include(loc.longitude, loc.latitude)
            }
        }

        if (count == 0) return null

        val key = when {
            state.inspectedRoute != null -> "detail:${state.inspectedRoute.route.id}"
            state.activeSegments.isNotEmpty() -> buildString {
                append("seg:")
                append(state.selectedStops.joinToString(",") { it.stopKey })
                append('|')
                append(
                    state.activeSegments.joinToString(",") {
                        "${it.route.id}:${it.fromStopKey.orEmpty()}-${it.toStopKey.orEmpty()}"
                    },
                )
            }
            state.selectedStops.isNotEmpty() -> "stops:" + state.selectedStops.joinToString(",") { it.stopKey }
            else -> return null
        }

        val isSinglePoint = (count == 1) ||
            ((maxLon - minLon < 0.0003) && (maxLat - minLat < 0.0003))

        return SelectionCameraBounds(
            key = key,
            minLon = minLon,
            minLat = minLat,
            maxLon = maxLon,
            maxLat = maxLat,
            isSinglePoint = isSinglePoint,
        )
    }

    /**
     * Finds all single-bus direct routes passing through [waypointKeys] in strict travel order.
     */
    private fun computeDirectJourneys(
        waypointKeys: List<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        val originKey = waypointKeys.first()
        val destKey   = waypointKeys.last()

        return routeIndex.routesAt(originKey)
            .mapNotNull { route ->
                val indices = route.shortestOrderedIndices(waypointKeys) ?: return@mapNotNull null
                val firstIdx = indices.first()
                val lastIdx  = indices.last()
                val leg = buildJourneyLeg(
                    route = route,
                    fromIdx = firstIdx,
                    toIdx = lastIdx,
                    directory = directory,
                )
                JourneyOption(
                    id = "direct:${route.id}:$originKey:$destKey",
                    legs = listOf(leg),
                    transferStops = emptyList(),
                    totalStops = leg.stopCount,
                    totalDistanceMeters = leg.distanceMeters,
                )
            }
            .sortedWith(JOURNEY_COMPARATOR)
    }

    /**
     * Finds paired 1-transfer journeys (`Bus 1: fromKey -> T` + `Bus 2: T -> toKey`) strictly
     * respecting travel direction, deduplicated per `(Bus 1, Bus 2)` pair, and sorted by fewest
     * stops and shortest trajectory.
     */
    private fun computePairwiseTransferJourneys(
        fromKey: String,
        toKey: String,
        directRouteIds: Set<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        val routesFrom = routeIndex.routesAt(fromKey).filter { it.id !in directRouteIds }
        val routesTo   = routeIndex.routesAt(toKey).filter { it.id !in directRouteIds }
        if (routesFrom.isEmpty() || routesTo.isEmpty()) return emptyList()

        // Map every downstream stop T reachable strictly after `fromKey` -> list of (route1, fromIdx, tIdx).
        val reachFrom = HashMap<String, MutableList<StopReach>>()
        routesFrom.forEach { route1 ->
            val fromIdx = firstIndexOf(route1, fromKey)
            if (fromIdx < 0) return@forEach
            for (tIdx in (fromIdx + 1) until route1.stops.size) {
                val tKey = route1.stops[tIdx].stopKey
                if (tKey == fromKey || tKey == toKey) continue
                reachFrom.getOrPut(tKey) { ArrayList() }.add(
                    StopReach(route = route1, anchorIdx = fromIdx, transferIdx = tIdx),
                )
            }
        }

        // Accumulate valid transfer stops per unique (route1, route2) pair.
        val pairCandidates = HashMap<RoutePairKey, MutableList<RawTransferCandidate>>()

        routesTo.forEach { route2 ->
            val toIdx = lastIndexOf(route2, toKey)
            if (toIdx <= 0) return@forEach
            for (tIdx2 in 0 until toIdx) {
                val tKey = route2.stops[tIdx2].stopKey
                if (tKey == fromKey || tKey == toKey) continue
                val matches1 = reachFrom[tKey] ?: continue

                matches1.forEach { reach1 ->
                    val route1 = reach1.route
                    if (route1.id == route2.id) return@forEach
                    if (route1.shortName.equals(route2.shortName, ignoreCase = true)) return@forEach

                    val leg1Stops = reach1.transferIdx - reach1.anchorIdx
                    val leg2Stops = toIdx - tIdx2
                    val estDist   = estimateStopChainDistance(route1, reach1.anchorIdx, reach1.transferIdx, directory) +
                        estimateStopChainDistance(route2, tIdx2, toIdx, directory)

                    val pairKey = RoutePairKey(route1.id, route2.id)
                    pairCandidates.getOrPut(pairKey) { ArrayList(2) }.add(
                        RawTransferCandidate(
                            route1 = route1,
                            r1FromIdx = reach1.anchorIdx,
                            r1TransferIdx = reach1.transferIdx,
                            route2 = route2,
                            r2TransferIdx = tIdx2,
                            r2ToIdx = toIdx,
                            transferStopKey = tKey,
                            totalStops = leg1Stops + leg2Stops,
                            estDistanceMeters = estDist,
                        ),
                    )
                }
            }
        }

        // Cross-mode proximity fallback (~120m walking transfer) when exact stop IDs do not overlap
        // (e.g., TransMilenio origin -> SITP destination or vice versa).
        if (pairCandidates.isEmpty()) {
            collectProximityTransferCandidates(
                fromKey = fromKey,
                toKey = toKey,
                reachFrom = reachFrom,
                routesTo = routesTo,
                directory = directory,
                pairCandidates = pairCandidates,
            )
        }

        if (pairCandidates.isEmpty()) return emptyList()

        // Collapse multiple shared transfer stops between the same (route1, route2) into one card,
        // keeping the optimal transfer point for trip metrics and highlighting all nearby valid
        // intersection stops along the shared overlap corridor.
        val rankedPairs = pairCandidates.values
            .map { candidates ->
                val best = candidates.minBy { candidateScore(it.totalStops, it.estDistanceMeters) }
                best to candidates
            }
            .sortedBy { (best, _) -> candidateScore(best.totalStops, best.estDistanceMeters) }
            .take(MAX_TRANSFER_OPTIONS)

        return rankedPairs.map { (best, allMatches) ->
            val relevantMatches = allMatches.filter {
                it.totalStops <= best.totalStops + ALT_TRANSFER_EXTRA_STOPS
            }

            // Clip Leg 1 up to the furthest relevant overlap stop and Leg 2 from the earliest,
            // so every highlighted transfer stop sits cleanly on both lines while omitting tails.
            val leg1EndIdx   = relevantMatches.maxOf { it.r1TransferIdx }
            val leg2StartIdx = relevantMatches.minOf { it.r2TransferIdx }

            val leg1 = buildJourneyLeg(
                route = best.route1,
                fromIdx = best.r1FromIdx,
                toIdx = leg1EndIdx,
                directory = directory,
            )
            val leg2 = buildJourneyLeg(
                route = best.route2,
                fromIdx = leg2StartIdx,
                toIdx = best.r2ToIdx,
                directory = directory,
            )

            // True ride distance via the optimal transfer stop (not double-counting shared overlap).
            val optimalDist = computeExactLegDistance(best.route1, best.r1FromIdx, best.r1TransferIdx, directory) +
                computeExactLegDistance(best.route2, best.r2TransferIdx, best.r2ToIdx, directory)

            val transferInfos = relevantMatches
                .map { it.transferStopKey }
                .distinct()
                .map { key -> toTransferStopInfo(key, directory) }
                // Put the optimal transfer stop first for card readability.
                .sortedBy { if (it.stopKey == best.transferStopKey) 0 else 1 }

            JourneyOption(
                id = "transfer:${best.route1.id}:${best.transferStopKey}:${best.route2.id}",
                legs = listOf(leg1, leg2),
                transferStops = transferInfos,
                totalStops = best.totalStops,
                totalDistanceMeters = optimalDist,
            )
        }.sortedWith(JOURNEY_COMPARATOR)
    }

    /**
     * Composes ordered multi-waypoint journeys across 3+ selected stops (`W0 -> W1 -> W2 ...`)
     * by chaining the best direct or 1-transfer options for each consecutive waypoint pair.
     */
    private fun computeMultiWaypointJourneys(
        waypointKeys: List<String>,
        directRouteIds: Set<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        // Compute top options for each consecutive leg (W[i] -> W[i+1]).
        val perSegmentOptions = ArrayList<List<JourneyOption>>(waypointKeys.size - 1)
        for (i in 0 until (waypointKeys.size - 1)) {
            val fromKey = waypointKeys[i]
            val toKey   = waypointKeys[i + 1]
            val segDirect = computeDirectJourneys(
                waypointKeys = listOf(fromKey, toKey),
                directory = directory,
                routeIndex = routeIndex,
            ).take(MAX_SEGMENT_BRANCHES)

            val segChoices = if (segDirect.isNotEmpty()) {
                segDirect
            } else {
                computePairwiseTransferJourneys(
                    fromKey = fromKey,
                    toKey = toKey,
                    directRouteIds = emptySet(),
                    directory = directory,
                    routeIndex = routeIndex,
                ).take(MAX_SEGMENT_BRANCHES)
            }

            if (segChoices.isEmpty()) return emptyList()
            perSegmentOptions.add(segChoices)
        }

        // Beam-combine segment options in order.
        var frontier: List<JourneyOption> = perSegmentOptions.first()
        for (segIdx in 1 until perSegmentOptions.size) {
            val nextOptions = perSegmentOptions[segIdx]
            val combined    = ArrayList<JourneyOption>(frontier.size * nextOptions.size)

            frontier.forEach { prefix ->
                nextOptions.forEach { suffix ->
                    val merged = mergeSequentialJourneys(prefix, suffix, directory)
                    combined.add(merged)
                }
            }

            frontier = combined
                .distinctBy { it.id }
                .sortedWith(JOURNEY_COMPARATOR)
                .take(MAX_MULTI_WAYPOINT_BEAM)
        }

        // Exclude single-bus journeys already listed in `directJourneys`.
        return frontier.filterNot { it.isDirect && it.legs.first().route.id in directRouteIds }
    }

    private fun mergeSequentialJourneys(
        prefix: JourneyOption,
        suffix: JourneyOption,
        directory: TransitStopDirectory,
    ): JourneyOption {
        val lastPrefixLeg  = prefix.legs.last()
        val firstSuffixLeg = suffix.legs.first()

        // If the same bus continues smoothly through the intermediate waypoint, merge those two legs.
        val mergedLegs = if (lastPrefixLeg.route.id == firstSuffixLeg.route.id) {
            val combinedStops = lastPrefixLeg.stopKeys + firstSuffixLeg.stopKeys.drop(1)
            val combinedLeg   = lastPrefixLeg.copy(
                toStopKey = firstSuffixLeg.toStopKey,
                toStopName = firstSuffixLeg.toStopName,
                stopKeys = combinedStops,
                stopCount = lastPrefixLeg.stopCount + firstSuffixLeg.stopCount,
                distanceMeters = lastPrefixLeg.distanceMeters + firstSuffixLeg.distanceMeters,
            )
            prefix.legs.dropLast(1) + combinedLeg + suffix.legs.drop(1)
        } else {
            prefix.legs + suffix.legs
        }

        val transfers = LinkedHashMap<String, TransferStopInfo>()
        prefix.transferStops.forEach { transfers[it.stopKey] = it }
        if (lastPrefixLeg.route.id != firstSuffixLeg.route.id) {
            val joinKey = lastPrefixLeg.toStopKey
            transfers[joinKey] = toTransferStopInfo(joinKey, directory)
        }
        suffix.transferStops.forEach { transfers[it.stopKey] = it }

        val id = "chain:" + mergedLegs.joinToString("|") {
            "${it.route.id}:${it.fromStopKey}-${it.toStopKey}"
        }

        return JourneyOption(
            id = id,
            legs = mergedLegs,
            transferStops = transfers.values.toList(),
            totalStops = prefix.totalStops + suffix.totalStops,
            totalDistanceMeters = prefix.totalDistanceMeters + suffix.totalDistanceMeters,
        )
    }

    private fun collectProximityTransferCandidates(
        fromKey: String,
        toKey: String,
        reachFrom: Map<String, List<StopReach>>,
        routesTo: List<TransitRoute>,
        directory: TransitStopDirectory,
        pairCandidates: MutableMap<RoutePairKey, MutableList<RawTransferCandidate>>,
    ) {
        if (reachFrom.isEmpty()) return

        val gridA = HashMap<Long, MutableList<StopLocation>>()
        reachFrom.keys.forEach { keyA ->
            val loc = directory.locationsByKey[keyA] ?: return@forEach
            gridA.getOrPut(spatialCellKey(loc.latitude, loc.longitude)) { ArrayList(2) }.add(loc)
        }
        if (gridA.isEmpty()) return

        routesTo.forEach { route2 ->
            val toIdx = lastIndexOf(route2, toKey)
            if (toIdx <= 0) return@forEach

            for (tIdx2 in 0 until toIdx) {
                val keyB = route2.stops[tIdx2].stopKey
                if (keyB == fromKey || keyB == toKey) continue
                val locB = directory.locationsByKey[keyB] ?: continue
                val latCell = floor(locB.latitude * SPATIAL_GRID_CELLS_PER_DEG).toInt()
                val lonCell = floor(locB.longitude * SPATIAL_GRID_CELLS_PER_DEG).toInt()

                for (dLat in -1..1) {
                    for (dLon in -1..1) {
                        val nearbyA = gridA[packCell(latCell + dLat, lonCell + dLon)] ?: continue
                        for (locA in nearbyA) {
                            val dist = hypot(locA.longitude - locB.longitude, locA.latitude - locB.latitude)
                            if (dist > CROSS_MODE_TRANSFER_DEG) continue

                            val matches1 = reachFrom[locA.stopKey] ?: continue
                            val hubKey   = if (locA.isTm || !locB.isTm) locA.stopKey else locB.stopKey

                            matches1.forEach { reach1 ->
                                val route1 = reach1.route
                                if (route1.id == route2.id) return@forEach
                                val leg1Stops = reach1.transferIdx - reach1.anchorIdx
                                val leg2Stops = toIdx - tIdx2
                                val walkM     = distanceMeters(locA.longitude, locA.latitude, locB.longitude, locB.latitude)
                                val estDist   = estimateStopChainDistance(route1, reach1.anchorIdx, reach1.transferIdx, directory) +
                                    estimateStopChainDistance(route2, tIdx2, toIdx, directory) +
                                    walkM

                                val pairKey = RoutePairKey(route1.id, route2.id)
                                pairCandidates.getOrPut(pairKey) { ArrayList(2) }.add(
                                    RawTransferCandidate(
                                        route1 = route1,
                                        r1FromIdx = reach1.anchorIdx,
                                        r1TransferIdx = reach1.transferIdx,
                                        route2 = route2,
                                        r2TransferIdx = tIdx2,
                                        r2ToIdx = toIdx,
                                        transferStopKey = hubKey,
                                        totalStops = leg1Stops + leg2Stops,
                                        estDistanceMeters = estDist,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun buildJourneyLeg(
        route: TransitRoute,
        fromIdx: Int,
        toIdx: Int,
        directory: TransitStopDirectory,
    ): JourneyLeg {
        val stopKeys = ArrayList<String>((toIdx - fromIdx) + 1)
        for (i in fromIdx..toIdx) {
            stopKeys.add(route.stops[i].stopKey)
        }
        val fromKey = stopKeys.first()
        val toKey   = stopKeys.last()
        val distM   = computeExactLegDistance(route, fromIdx, toIdx, directory)

        return JourneyLeg(
            route = route,
            fromStopKey = fromKey,
            toStopKey = toKey,
            fromStopName = directory.resolveName(fromKey),
            toStopName = directory.resolveName(toKey),
            stopKeys = stopKeys,
            stopCount = (toIdx - fromIdx).coerceAtLeast(1),
            distanceMeters = distM,
            boardingWagonHint = route.wagonByStopKey[fromKey],
        )
    }

    private fun computeExactLegDistance(
        route: TransitRoute,
        fromIdx: Int,
        toIdx: Int,
        directory: TransitStopDirectory,
    ): Double {
        val fromLoc = directory.locationsByKey[route.stops[fromIdx].stopKey]
        val toLoc   = directory.locationsByKey[route.stops[toIdx].stopKey]
        if (fromLoc != null && toLoc != null && route.encodedPolyline.isNotEmpty()) {
            val clipped = clipPolylineBetween(
                coords = decodePolyline(route.encodedPolyline),
                fromLoc = fromLoc,
                toLoc = toLoc,
            )
            if (clipped.size >= 2) {
                return polylineLengthMeters(clipped)
            }
        }
        return estimateStopChainDistance(route, fromIdx, toIdx, directory)
    }

    private fun estimateStopChainDistance(
        route: TransitRoute,
        fromIdx: Int,
        toIdx: Int,
        directory: TransitStopDirectory,
    ): Double {
        var total   = 0.0
        var prevLoc = directory.locationsByKey[route.stops[fromIdx].stopKey]
        for (i in (fromIdx + 1)..toIdx) {
            val currLoc = directory.locationsByKey[route.stops[i].stopKey] ?: continue
            if (prevLoc != null) {
                total += distanceMeters(
                    prevLoc.longitude,
                    prevLoc.latitude,
                    currLoc.longitude,
                    currLoc.latitude,
                )
            }
            prevLoc = currLoc
        }
        return total
    }

    private fun buildActiveSegments(journeys: List<JourneyOption>): List<ActiveRouteSegment> {
        if (journeys.isEmpty()) return emptyList()
        val segments = ArrayList<ActiveRouteSegment>(journeys.size * 2)
        journeys.forEach { journey ->
            journey.legs.forEach { leg ->
                segments.add(
                    ActiveRouteSegment(
                        route = leg.route,
                        fromStopKey = leg.fromStopKey,
                        toStopKey = leg.toStopKey,
                        stopKeys = leg.stopKeys,
                        isPrimary = journey.isDirect || journeys.size == 1,
                    ),
                )
            }
        }
        return segments
    }

    private fun findSharedStopsAmongRoutes(
        routes: List<TransitRoute>,
        excludedKeys: Set<String>,
    ): Set<String> {
        if (routes.size < 2) return emptySet()

        val counts = HashMap<String, Int>()
        routes.forEach { route ->
            route.stopKeySet.forEach { stopKey ->
                if (stopKey !in excludedKeys) {
                    counts[stopKey] = (counts[stopKey] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .asSequence()
            .filter { it.value >= 2 }
            .map { it.key }
            .toCollection(LinkedHashSet())
    }

    private fun collectSegmentStopKeys(segments: List<ActiveRouteSegment>): Set<String> {
        val result = HashSet<String>()
        segments.forEach { segment ->
            result.addAll(segment.stopKeys)
        }
        return result
    }

    private fun toTransferStopInfo(
        stopKey: String,
        directory: TransitStopDirectory,
    ): TransferStopInfo {
        val location = directory.locationsByKey[stopKey]
        return TransferStopInfo(
            stopKey = stopKey,
            name = location?.name ?: directory.resolveName(stopKey),
            isTm = location?.isTm ?: isTmStopKey(stopKey),
        )
    }

    private fun firstIndexOf(route: TransitRoute, stopKey: String): Int {
        for (i in route.stops.indices) {
            if (route.stops[i].stopKey == stopKey) return i
        }
        return -1
    }

    private fun lastIndexOf(route: TransitRoute, stopKey: String): Int {
        for (i in route.stops.lastIndex downTo 0) {
            if (route.stops[i].stopKey == stopKey) return i
        }
        return -1
    }

    private fun candidateScore(totalStops: Int, distanceMeters: Double): Double {
        return (totalStops * STOP_WEIGHT_METERS) + distanceMeters
    }

    private val JOURNEY_COMPARATOR: Comparator<JourneyOption> = compareBy(
        { it.transferCount },
        { candidateScore(it.totalStops, it.totalDistanceMeters) },
        { it.totalStops },
        { it.totalDistanceMeters },
        { it.legs.firstOrNull()?.route?.agency?.sortOrder ?: 0 },
        { it.legs.firstOrNull()?.route?.shortName.orEmpty() },
    )
}

private data class StopReach(
    val route: TransitRoute,
    val anchorIdx: Int,
    val transferIdx: Int,
)

private data class RoutePairKey(
    val route1Id: String,
    val route2Id: String,
)

private data class RawTransferCandidate(
    val route1: TransitRoute,
    val r1FromIdx: Int,
    val r1TransferIdx: Int,
    val route2: TransitRoute,
    val r2TransferIdx: Int,
    val r2ToIdx: Int,
    val transferStopKey: String,
    val totalStops: Int,
    val estDistanceMeters: Double,
)

private fun spatialCellKey(lat: Double, lon: Double): Long {
    val latCell = floor(lat * SPATIAL_GRID_CELLS_PER_DEG).toInt()
    val lonCell = floor(lon * SPATIAL_GRID_CELLS_PER_DEG).toInt()
    return packCell(latCell, lonCell)
}

private fun packCell(latCell: Int, lonCell: Int): Long {
    return (latCell.toLong() shl 32) or (lonCell.toLong() and 0xFFFF_FFFFL)
}

private val ZONE_LETTER_REGEX = Regex("""\b([A-M])\b""")

private fun extractSitpZoneLetter(rawZone: String): String {
    val upper = rawZone.trim().uppercase()
    if (upper.length == 1 && upper[0] in 'A'..'M') return upper
    return ZONE_LETTER_REGEX.find(upper)?.groupValues?.getOrNull(1).orEmpty()
}
