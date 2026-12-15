package com.feraxhp.tlr.transit


private const val METERS_PER_DEG_LAT     = 111_320.0
private const val METERS_PER_DEG_LON_BOG = 110_950.0

/**
 * Pure directional selection engine implementing Option A on-demand map visualization:
 * - 1 station: clean map by default; draws routes only when pinned or `"Ver todas"` is active.
 * - 2+ stations (`Origin -> ... -> Destination`): computes strictly ordered direct routes
 *   and paired transfer journeys sorted by fewest stops and shortest trajectory, clipping
 *   every drawn segment cleanly to the exact travel interval.
 * - In SITP mode (`!isTmOnlyMode`), optionally expands destination matching to nearby SITP
 *   stops within [sitpDestinationRadiusMeters].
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
        sitpDestinationRadiusMeters: Int = 0,
    ): TransitSelectionState {
        val isReady       = routeIndex.routes.isNotEmpty()
        val selectedStops = selectedStopKeys.mapNotNull(directory::resolveStop)
        val validPinned   = pinnedRouteIds.mapNotNull { routeIndex.routeById[it] }
        val validPinIds   = validPinned.mapTo(LinkedHashSet()) { it.id }
        val inspected     = inspectedRouteId?.let { routeIndex.routeById[it] }

        if (selectedStops.isEmpty() && validPinned.isEmpty() && inspected == null) {
            return TransitSelectionState(isRouteIndexReady = isReady)
        }

        val selectedKeySet  = selectedStops.mapTo(LinkedHashSet()) { it.stopKey }
        val isTmOnlyMode    = selectedStops.firstOrNull() is SelectedStop.TransMilenio
        val effectiveRadius = if (!isTmOnlyMode && selectedStops.size >= 2) {
            sitpDestinationRadiusMeters.coerceAtLeast(0)
        } else {
            0
        }

        val baseState: TransitSelectionState = when {
            selectedStops.isEmpty() -> computeRouteOnlyState(
                validPinned = validPinned,
                validPinIds = validPinIds,
                isSheetDismissed = isSheetDismissed,
                isReady = isReady,
            )

            selectedStops.size == 1 -> computeSingleStopState(
                selectedStops = selectedStops,
                selectedKeySet = selectedKeySet,
                validPinned = validPinned,
                validPinIds = validPinIds,
                showAllSingleStopRoutes = showAllSingleStopRoutes,
                isSheetDismissed = isSheetDismissed,
                isReady = isReady,
                routeIndex = routeIndex,
            )

            else -> computeMultiStopState(
                selectedStops = selectedStops,
                selectedKeySet = selectedKeySet,
                selectedJourneyIds = selectedJourneyIds,
                effectiveRadiusMeters = effectiveRadius,
                isSheetDismissed = isSheetDismissed,
                isReady = isReady,
                directory = directory,
                routeIndex = routeIndex,
            )
        }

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

    private fun computeRouteOnlyState(
        validPinned: List<TransitRoute>,
        validPinIds: Set<String>,
        isSheetDismissed: Boolean,
        isReady: Boolean,
    ): TransitSelectionState {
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
        return TransitSelectionState(
            pinnedRouteIds = validPinIds,
            singleStopRoutes = validPinned,
            activeSegments = segments,
            transferStopKeys = sharedStops,
            highlightedStopKeys = collectSegmentStopKeys(segments),
            isSheetDismissed = isSheetDismissed,
            isRouteIndexReady = isReady,
        )
    }

    private fun computeSingleStopState(
        selectedStops: List<SelectedStop>,
        selectedKeySet: Set<String>,
        validPinned: List<TransitRoute>,
        validPinIds: Set<String>,
        showAllSingleStopRoutes: Boolean,
        isSheetDismissed: Boolean,
        isReady: Boolean,
        routeIndex: TransitRouteIndex,
    ): TransitSelectionState {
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

        return TransitSelectionState(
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

    private fun computeMultiStopState(
        selectedStops: List<SelectedStop>,
        selectedKeySet: Set<String>,
        selectedJourneyIds: Set<String>,
        effectiveRadiusMeters: Int,
        isSheetDismissed: Boolean,
        isReady: Boolean,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): TransitSelectionState {
        val waypointKeys  = selectedStops.map { it.stopKey }
        val destStop      = selectedStops.last()
        val priorKeys     = selectedStops.dropLast(1).mapTo(HashSet()) { it.stopKey }
        val destCands     = directory.destinationCandidatesFor(
            destStop = destStop,
            excludedKeys = priorKeys,
            radiusMeters = effectiveRadiusMeters,
        )
        val radiusCenter  = if (effectiveRadiusMeters > 0) {
            directory.locationsByKey[destStop.stopKey]
        } else {
            null
        }

        val directJourneys = TransitJourneySolver.computeDirectJourneys(
            waypointKeys = waypointKeys,
            destinationCandidates = destCands,
            directory = directory,
            routeIndex = routeIndex,
        )
        val directRouteIds = directJourneys.mapTo(HashSet()) { it.legs.first().route.id }

        val rawTransferJourneys = if (waypointKeys.size == 2) {
            TransitJourneySolver.computePairwiseTransferJourneys(
                fromKey = waypointKeys[0],
                destinationCandidates = destCands,
                directRouteIds = directRouteIds,
                directory = directory,
                routeIndex = routeIndex,
            )
        } else {
            TransitJourneyGrouping.computeMultiWaypointJourneys(
                waypointKeys = waypointKeys,
                finalDestinationCandidates = destCands,
                directRouteIds = directRouteIds,
                directory = directory,
                routeIndex = routeIndex,
            )
        }

        val transferHubGroups = TransitJourneyGrouping.groupTransferJourneysByHub(
            journeys = rawTransferJourneys,
            directory = directory,
        )

        val directById       = directJourneys.associateBy { it.id }
        val hubById          = transferHubGroups.associateBy { it.id }
        val validSelectedIds = selectedJourneyIds.filterTo(LinkedHashSet()) { id ->
            (id in directById) || (id in hubById)
        }

        // Option A active map selection:
        // 1) User explicitly picked card(s) -> draw only those.
        // 2) Direct journeys exist -> draw clipped direct journeys only.
        // 3) Only transfer hubs exist -> draw the #1 best transfer hub's representative journey.
        val activeIds          = LinkedHashSet<String>()
        val activeJourneys     = ArrayList<JourneyOption>()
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

        return TransitSelectionState(
            selectedStops = selectedStops,
            selectedJourneyIds = validSelectedIds,
            activeJourneyIds = activeIds,
            directJourneys = directJourneys,
            transferHubGroups = transferHubGroups,
            activeSegments = activeSegments,
            transferStopKeys = activeTransferKeys,
            highlightedStopKeys = collectSegmentStopKeys(activeSegments),
            sitpDestinationRadiusMeters = effectiveRadiusMeters,
            destinationRadiusCenter = radiusCenter,
            destinationRadiusStopCount = (destCands.size - 1).coerceAtLeast(0),
            isSheetDismissed = isSheetDismissed,
            isRouteIndexReady = isReady,
        )
    }

    private fun buildInspectedRouteDetail(
        route: TransitRoute,
        selectedStopKeys: Set<String>,
        transferStopKeys: Set<String>,
        directory: TransitStopDirectory,
    ): InspectedRouteDetail {
        val stops = route.stops.map { stop ->
            val location = directory.resolveLocation(stop.stopKey)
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
        val totalDist  = when {
            polyCoords.size >= 2 -> polylineLengthMeters(polyCoords)
            route.stops.size >= 2 -> TransitJourneySolver.estimateStopChainDistance(
                route = route,
                fromIdx = 0,
                toIdx = route.stops.lastIndex,
                directory = directory,
            )
            else -> 0.0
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
            val coords  = clipSegmentPolyline(
                rawCoords = decoded,
                fromStopKey = segment.fromStopKey,
                toStopKey = segment.toStopKey,
                stopKeys = segment.stopKeys,
                stopLocations = directory.locationsByKey,
                routeStops = segment.route.stops,
            )

            if (coords.isNotEmpty()) {
                coords.forEach { (lon, lat) -> include(lon, lat) }
            } else {
                segment.stopKeys.forEach { key ->
                    val loc = directory.resolveLocation(key) ?: return@forEach
                    include(loc.longitude, loc.latitude)
                }
            }
        }

        if (state.inspectedRoute == null) {
            state.selectedStops.forEach { stop ->
                include(stop.longitude, stop.latitude)
            }
            state.transferStopKeys.forEach { key ->
                val loc = directory.locationsByKey[key] ?: return@forEach
                include(loc.longitude, loc.latitude)
            }
            val radiusCenter = state.destinationRadiusCenter
            if (radiusCenter != null && state.sitpDestinationRadiusMeters > 0) {
                val dLat = state.sitpDestinationRadiusMeters / METERS_PER_DEG_LAT
                val dLon = state.sitpDestinationRadiusMeters / METERS_PER_DEG_LON_BOG
                include(radiusCenter.longitude - dLon, radiusCenter.latitude - dLat)
                include(radiusCenter.longitude + dLon, radiusCenter.latitude + dLat)
            }
        }

        if (count == 0) return null

        val key = when {
            state.inspectedRoute != null -> "detail:${state.inspectedRoute.route.id}"
            state.activeSegments.isNotEmpty() -> buildString {
                append("seg:")
                append(state.selectedStops.joinToString(",") { it.stopKey })
                append("|r:")
                append(state.sitpDestinationRadiusMeters)
                append('|')
                append(
                    state.activeSegments.joinToString(",") {
                        "${it.route.id}:${it.fromStopKey.orEmpty()}-${it.toStopKey.orEmpty()}"
                    },
                )
            }
            state.selectedStops.isNotEmpty() -> "stops:" +
                state.selectedStops.joinToString(",") { it.stopKey } +
                "|r:${state.sitpDestinationRadiusMeters}"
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
}
