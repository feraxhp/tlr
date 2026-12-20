package com.feraxhp.tlr.transit

import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg


/**
 * Builds an [ActiveJourneyDetail] and its clipped [ActiveRouteSegment] list when the user
 * commits to a direct or transfer journey by tapping an already-highlighted card a second time.
 */
internal object ActiveJourneyBuilder {

    data class Result(
        val detail: ActiveJourneyDetail,
        val segments: List<ActiveRouteSegment>,
        val transferStopKeys: Set<String>,
        val highlightedStopKeys: Set<String>,
    )

    fun build(
        activeJourneyId: String,
        legRouteOverrides: Map<Int, String>,
        directJourneys: List<JourneyOption>,
        transferHubGroups: List<TransferHubGroup>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex = TransitRouteIndex.Empty,
        savedJourneyLegs: List<SavedJourneyLeg> = emptyList(),
    ): Result? {
        directJourneys.firstOrNull { it.id == activeJourneyId }?.let { journey ->
            return buildFromDirectJourney(journey, directory)
        }
        transferHubGroups.firstOrNull { it.id == activeJourneyId }?.let { hub ->
            return buildFromTransferHub(hub, legRouteOverrides, directory)
        }
        if (savedJourneyLegs.isNotEmpty()) {
            return buildFromSavedLegs(
                activeJourneyId = activeJourneyId,
                savedLegs = savedJourneyLegs,
                legRouteOverrides = legRouteOverrides,
                routeIndex = routeIndex,
                directory = directory,
            )
        }
        return null
    }

    private fun buildFromDirectJourney(
        journey: JourneyOption,
        directory: TransitStopDirectory,
    ): Result {
        val legs = journey.legs.mapIndexed { idx, leg ->
            buildLegDetail(
                legIndex = idx,
                totalLegs = journey.legs.size,
                route = leg.route,
                alternativeRoutes = listOf(leg.route),
                fromStopKey = leg.fromStopKey,
                toStopKey = leg.toStopKey,
                fromStopName = leg.fromStopName,
                toStopName = leg.toStopName,
                stopKeys = leg.stopKeys,
                distanceMeters = leg.distanceMeters,
                boardingWagonHint = leg.boardingWagonHint,
                directory = directory,
            )
        }

        val firstLeg = legs.first()
        val detail   = ActiveJourneyDetail(
            id = journey.id,
            title = "${firstLeg.activeRoute.shortName} · Directo",
            legs = legs,
            totalStops = journey.totalStops,
            totalDistanceMeters = journey.totalDistanceMeters,
            departureWalkMeters = journey.departureWalkMeters,
            departureStopName = journey.departureStopName,
            arrivalWalkMeters = journey.arrivalWalkMeters,
            arrivalStopName = journey.arrivalStopName,
        )

        val segments = journey.legs.map { leg ->
            ActiveRouteSegment(
                route = leg.route,
                fromStopKey = leg.fromStopKey,
                toStopKey = leg.toStopKey,
                stopKeys = leg.stopKeys,
                isPrimary = true,
            )
        }
        val highlighted = segments.flatMapTo(LinkedHashSet()) { it.stopKeys }

        return Result(
            detail = detail,
            segments = segments,
            transferStopKeys = emptySet(),
            highlightedStopKeys = highlighted,
        )
    }

    private fun buildFromTransferHub(
        hub: TransferHubGroup,
        legRouteOverrides: Map<Int, String>,
        directory: TransitStopDirectory,
    ): Result {
        val legs     = ArrayList<ActiveJourneyLegDetail>(hub.legGroups.size)
        val segments = ArrayList<ActiveRouteSegment>(hub.legGroups.size)
        var totalStops = 0
        var totalDist  = 0.0

        hub.legGroups.forEachIndexed { idx, legGroup ->
            val defaultLeg   = hub.bestJourney.legs.getOrNull(idx)
            val overrideId   = legRouteOverrides[idx]
            val chosenRoute  = legGroup.routes.firstOrNull { it.id == overrideId }
                ?: defaultLeg?.route
                ?: legGroup.routes.first()
            val indexRange   = chosenRoute.shortestIndexRange(legGroup.fromStopKey, legGroup.toStopKey)
            val stopKeys     = if (indexRange != null) {
                chosenRoute.stops.subList(indexRange.first, indexRange.last + 1).map { it.stopKey }
            } else {
                defaultLeg?.stopKeys ?: listOf(legGroup.fromStopKey, legGroup.toStopKey)
            }
            val legStopCount = (stopKeys.size - 1).coerceAtLeast(1)
            val legDist      = if (indexRange != null) {
                TransitJourneySolver.estimateStopChainDistance(
                    route = chosenRoute,
                    fromIdx = indexRange.first,
                    toIdx = indexRange.last,
                    directory = directory,
                )
            } else {
                defaultLeg?.distanceMeters ?: 0.0
            }

            totalStops += legStopCount
            totalDist  += legDist

            legs.add(
                buildLegDetail(
                    legIndex = idx,
                    totalLegs = hub.legGroups.size,
                    route = chosenRoute,
                    alternativeRoutes = legGroup.routes,
                    fromStopKey = legGroup.fromStopKey,
                    toStopKey = legGroup.toStopKey,
                    fromStopName = legGroup.fromStopName,
                    toStopName = legGroup.toStopName,
                    stopKeys = stopKeys,
                    distanceMeters = legDist,
                    boardingWagonHint = chosenRoute.wagonByStopKey[legGroup.fromStopKey],
                    directory = directory,
                ),
            )
            segments.add(
                ActiveRouteSegment(
                    route = chosenRoute,
                    fromStopKey = legGroup.fromStopKey,
                    toStopKey = legGroup.toStopKey,
                    stopKeys = stopKeys,
                    isPrimary = true,
                ),
            )
        }

        val hubLabel = hub.transferStops.joinToString(" · ") { it.name }
        val detail   = ActiveJourneyDetail(
            id = hub.id,
            title = if (hubLabel.isNotBlank()) "Viaje · Transbordo en $hubLabel" else "Viaje con transbordo",
            legs = legs,
            totalStops = totalStops,
            totalDistanceMeters = totalDist,
            departureWalkMeters = hub.departureWalkMeters,
            departureStopName = hub.departureStopName,
            arrivalWalkMeters = hub.arrivalWalkMeters,
            arrivalStopName = hub.arrivalStopName,
        )

        val transferKeys = hub.allHighlightTransferStops.mapTo(LinkedHashSet()) { it.stopKey }
        val highlighted  = segments.flatMapTo(LinkedHashSet()) { it.stopKeys }

        return Result(
            detail = detail,
            segments = segments,
            transferStopKeys = transferKeys,
            highlightedStopKeys = highlighted,
        )
    }

    private fun buildFromSavedLegs(
        activeJourneyId: String,
        savedLegs: List<SavedJourneyLeg>,
        legRouteOverrides: Map<Int, String>,
        routeIndex: TransitRouteIndex,
        directory: TransitStopDirectory,
    ): Result? {
        val legs         = ArrayList<ActiveJourneyLegDetail>(savedLegs.size)
        val segments     = ArrayList<ActiveRouteSegment>(savedLegs.size)
        val transferKeys = LinkedHashSet<String>()
        var totalStops   = 0
        var totalDist    = 0.0

        savedLegs.forEachIndexed { idx, savedLeg ->
            val routeId    = legRouteOverrides[idx] ?: savedLeg.routeId
            val route      = routeIndex.resolveRoute(routeId) ?: return null
            val indexRange = route.shortestIndexRange(savedLeg.fromStopKey, savedLeg.toStopKey)
            val stopKeys   = if (indexRange != null) {
                route.stops.subList(indexRange.first, indexRange.last + 1).map { it.stopKey }
            } else {
                listOf(savedLeg.fromStopKey, savedLeg.toStopKey)
            }
            val legStopCount = (stopKeys.size - 1).coerceAtLeast(1)
            val legDist      = if (indexRange != null) {
                TransitJourneySolver.estimateStopChainDistance(
                    route = route,
                    fromIdx = indexRange.first,
                    toIdx = indexRange.last,
                    directory = directory,
                )
            } else {
                0.0
            }
            val fromName = directory.resolveName(savedLeg.fromStopKey).ifBlank { savedLeg.fromStopName }
            val toName   = directory.resolveName(savedLeg.toStopKey).ifBlank { savedLeg.toStopName }

            totalStops += legStopCount
            totalDist  += legDist
            if (idx < savedLegs.lastIndex) {
                transferKeys.add(savedLeg.toStopKey)
            }

            legs.add(
                buildLegDetail(
                    legIndex = idx,
                    totalLegs = savedLegs.size,
                    route = route,
                    alternativeRoutes = listOf(route),
                    fromStopKey = savedLeg.fromStopKey,
                    toStopKey = savedLeg.toStopKey,
                    fromStopName = fromName,
                    toStopName = toName,
                    stopKeys = stopKeys,
                    distanceMeters = legDist,
                    boardingWagonHint = route.wagonByStopKey[savedLeg.fromStopKey],
                    directory = directory,
                ),
            )
            segments.add(
                ActiveRouteSegment(
                    route = route,
                    fromStopKey = savedLeg.fromStopKey,
                    toStopKey = savedLeg.toStopKey,
                    stopKeys = stopKeys,
                    isPrimary = true,
                ),
            )
        }

        if (legs.isEmpty()) return null

        val title = if (legs.size == 1) {
            "${legs.first().activeRoute.shortName} · Directo"
        } else {
            val transferNames = legs.dropLast(1).joinToString(" · ") { it.toStopName }
            if (transferNames.isNotBlank()) "Viaje · Transbordo en $transferNames" else "Viaje con transbordo"
        }

        val detail = ActiveJourneyDetail(
            id = activeJourneyId,
            title = title,
            legs = legs,
            totalStops = totalStops,
            totalDistanceMeters = totalDist,
        )
        val highlighted = segments.flatMapTo(LinkedHashSet()) { it.stopKeys }

        return Result(
            detail = detail,
            segments = segments,
            transferStopKeys = transferKeys,
            highlightedStopKeys = highlighted,
        )
    }

    private fun buildLegDetail(
        legIndex: Int,
        totalLegs: Int,
        route: TransitRoute,
        alternativeRoutes: List<TransitRoute>,
        fromStopKey: String,
        toStopKey: String,
        fromStopName: String,
        toStopName: String,
        stopKeys: List<String>,
        distanceMeters: Double,
        boardingWagonHint: String?,
        directory: TransitStopDirectory,
    ): ActiveJourneyLegDetail {
        val stops = stopKeys.mapIndexed { idx, key ->
            val loc  = directory.resolveLocation(key)
            val role = when {
                (idx == 0) && (legIndex == 0)                 -> ActiveJourneyStopRole.BOARDING
                (idx == 0) && (legIndex > 0)                  -> ActiveJourneyStopRole.TRANSFER
                (idx == stopKeys.lastIndex) && (legIndex == totalLegs - 1) -> ActiveJourneyStopRole.ALIGHTING
                idx == stopKeys.lastIndex                     -> ActiveJourneyStopRole.TRANSFER
                else                                          -> ActiveJourneyStopRole.INTERMEDIATE
            }
            ActiveJourneyStop(
                stopKey = key,
                name = loc?.name ?: directory.resolveName(key),
                wagonHint = route.wagonByStopKey[key],
                longitude = loc?.longitude,
                latitude = loc?.latitude,
                role = role,
            )
        }

        return ActiveJourneyLegDetail(
            legIndex = legIndex,
            activeRoute = route,
            alternativeRoutes = alternativeRoutes,
            fromStopKey = fromStopKey,
            toStopKey = toStopKey,
            fromStopName = fromStopName,
            toStopName = toStopName,
            stopCount = (stopKeys.size - 1).coerceAtLeast(1),
            distanceMeters = distanceMeters,
            boardingWagonHint = boardingWagonHint,
            stops = stops,
        )
    }
}
