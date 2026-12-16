package com.feraxhp.tlr.transit

import kotlin.math.floor
import kotlin.math.hypot


private const val CROSS_MODE_TRANSFER_DEG    = 0.0011 // ~120m walking transfer radius
private const val SPATIAL_GRID_CELLS_PER_DEG = 900.0  // ~123m per grid cell in Bogotá
private const val MAX_TRANSFER_OPTIONS       = 80
private const val ALT_TRANSFER_EXTRA_STOPS   = 0

/**
 * Pure directional journey solver computing ordered direct routes and pairwise 1-transfer
 * connections (including optional SITP destination action radius and cross-mode proximity
 * walking transfers).
 */
internal object TransitJourneySolver {
    /**
     * Finds all single-bus direct routes passing through [waypointKeys] in strict travel order.
     *
     * When [destinationCandidates] contains nearby SITP stops within the user's action radius,
     * routes that already serve the exact destination keep the exact stop; routes that do not
     * reach the exact stop pick their best reachable stop inside the radius.
     */
    fun computeDirectJourneys(
        waypointKeys: List<String>,
        destinationCandidates: List<DestinationCandidate>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        val originKey = waypointKeys.first()
        val prefix    = waypointKeys.dropLast(1)
        val exactCand = destinationCandidates.firstOrNull { it.isExact }
            ?: DestinationCandidate(
                stopKey = waypointKeys.last(),
                stopName = directory.resolveName(waypointKeys.last()),
                walkMeters = 0.0,
                isExact = true,
            )
        val nearbyCands = destinationCandidates.filterNot { it.isExact }

        return routeIndex.routesAt(originKey)
            .mapNotNull { route ->
                val exactIndices = route.shortestOrderedIndices(waypointKeys)
                if (exactIndices != null) {
                    val leg = buildJourneyLeg(
                        route = route,
                        fromIdx = exactIndices.first(),
                        toIdx = exactIndices.last(),
                        directory = directory,
                    )
                    return@mapNotNull JourneyOption(
                        id = "direct:${route.id}:$originKey:${exactCand.stopKey}",
                        legs = listOf(leg),
                        transferStops = emptyList(),
                        totalStops = leg.stopCount,
                        totalDistanceMeters = leg.distanceMeters,
                    )
                }

                if (nearbyCands.isEmpty()) return@mapNotNull null

                var bestCand: DestinationCandidate? = null
                var bestIndices: List<Int>?         = null
                var bestScore                       = Double.POSITIVE_INFINITY

                for (cand in nearbyCands) {
                    if (cand.stopKey !in route.stopKeySet) continue
                    val indices = route.shortestOrderedIndices(prefix + cand.stopKey) ?: continue
                    val stops   = (indices.last() - indices.first()).coerceAtLeast(1)
                    val estDist = estimateStopChainDistance(route, indices.first(), indices.last(), directory)
                    val score   = TransitJourneyGrouping.candidateScore(stops, estDist, cand.walkMeters)
                    if (score < bestScore) {
                        bestScore   = score
                        bestCand    = cand
                        bestIndices = indices
                    }
                }

                val chosenCand = bestCand ?: return@mapNotNull null
                val indices    = bestIndices ?: return@mapNotNull null
                val leg        = buildJourneyLeg(
                    route = route,
                    fromIdx = indices.first(),
                    toIdx = indices.last(),
                    directory = directory,
                )
                JourneyOption(
                    id = "direct:${route.id}:$originKey:${chosenCand.stopKey}",
                    legs = listOf(leg),
                    transferStops = emptyList(),
                    totalStops = leg.stopCount,
                    totalDistanceMeters = leg.distanceMeters,
                    arrivalWalkMeters = chosenCand.walkMeters,
                    arrivalStopName = chosenCand.stopName,
                )
            }
            .sortedWith(TransitJourneyGrouping.JOURNEY_COMPARATOR)
    }

    /**
     * Finds paired 1-transfer journeys (`Bus 1: fromKey -> T` + `Bus 2: T -> arrivalStop`) strictly
     * respecting travel direction, deduplicated per `(Bus 1, Bus 2)` pair, and sorted by fewest
     * stops, shortest ride, and minimal final walk.
     */
    fun computePairwiseTransferJourneys(
        fromKey: String,
        destinationCandidates: List<DestinationCandidate>,
        directRouteIds: Set<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        val routesFrom = routeIndex.routesAt(fromKey).filter { it.id !in directRouteIds }
        if (routesFrom.isEmpty() || destinationCandidates.isEmpty()) return emptyList()

        val destKeySet = destinationCandidates.mapTo(HashSet(destinationCandidates.size)) { it.stopKey }

        // Map every downstream stop T reachable strictly after `fromKey` -> list of (route1, fromIdx, tIdx).
        val reachFrom = HashMap<String, MutableList<StopReach>>()
        routesFrom.forEach { route1 ->
            val fromIdx = firstIndexOf(route1, fromKey)
            if (fromIdx < 0) return@forEach
            for (tIdx in (fromIdx + 1) until route1.stops.size) {
                val tKey = route1.stops[tIdx].stopKey
                if (tKey == fromKey || tKey in destKeySet) continue
                reachFrom.getOrPut(tKey) { ArrayList() }.add(
                    StopReach(route = route1, anchorIdx = fromIdx, transferIdx = tIdx),
                )
            }
        }
        if (reachFrom.isEmpty()) return emptyList()

        val pairCandidates = HashMap<RoutePairKey, MutableList<RawTransferCandidate>>()

        destinationCandidates.forEach { destCand ->
            val routesTo = routeIndex.routesAt(destCand.stopKey).filter { it.id !in directRouteIds }
            if (routesTo.isEmpty()) return@forEach

            routesTo.forEach { route2 ->
                val toIdx = lastIndexOf(route2, destCand.stopKey)
                if (toIdx <= 0) return@forEach
                for (tIdx2 in 0 until toIdx) {
                    val tKey = route2.stops[tIdx2].stopKey
                    if (tKey == fromKey || tKey == destCand.stopKey) continue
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
                                destination = destCand,
                                totalStops = leg1Stops + leg2Stops,
                                estDistanceMeters = estDist,
                            ),
                        )
                    }
                }
            }
        }

        // Cross-mode proximity fallback (~120m walking transfer) when exact stop IDs do not overlap.
        if (pairCandidates.isEmpty()) {
            val exactDest = destinationCandidates.first()
            val routesTo  = routeIndex.routesAt(exactDest.stopKey).filter { it.id !in directRouteIds }
            collectProximityTransferCandidates(
                fromKey = fromKey,
                destCandidate = exactDest,
                reachFrom = reachFrom,
                routesTo = routesTo,
                directory = directory,
                pairCandidates = pairCandidates,
            )
        }

        if (pairCandidates.isEmpty()) return emptyList()

        // Collapse multiple shared transfer stops / nearby arrivals per (route1, route2) into one
        // option, always preferring exact-destination arrivals over walking alternatives.
        val rankedPairs = pairCandidates.values
            .map { candidates ->
                val exactOnly = candidates.filter { it.destination.isExact }
                val pool      = exactOnly.ifEmpty { candidates }
                val best      = pool.minBy {
                    TransitJourneyGrouping.candidateScore(
                        it.totalStops,
                        it.estDistanceMeters,
                        it.destination.walkMeters,
                    )
                }
                val sameArrival = pool.filter { it.destination.stopKey == best.destination.stopKey }
                best to sameArrival
            }
            .sortedBy { (best, _) ->
                TransitJourneyGrouping.candidateScore(
                    best.totalStops,
                    best.estDistanceMeters,
                    best.destination.walkMeters,
                )
            }
            .take(MAX_TRANSFER_OPTIONS)

        return rankedPairs.map { (best, allMatches) ->
            val relevantMatches = allMatches.filter {
                it.totalStops <= best.totalStops + ALT_TRANSFER_EXTRA_STOPS
            }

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

            val optimalDist = computeExactLegDistance(best.route1, best.r1FromIdx, best.r1TransferIdx, directory) +
                computeExactLegDistance(best.route2, best.r2TransferIdx, best.r2ToIdx, directory)

            val transferInfos = relevantMatches
                .map { it.transferStopKey }
                .distinct()
                .map { key -> TransitJourneyGrouping.toTransferStopInfo(key, directory) }
                .sortedBy { if (it.stopKey == best.transferStopKey) 0 else 1 }

            val walkMeters  = if (best.destination.isExact) 0.0 else best.destination.walkMeters
            val arrivalName = if (best.destination.isExact) null else best.destination.stopName

            JourneyOption(
                id = "transfer:${best.route1.id}:${best.transferStopKey}:${best.route2.id}:${best.destination.stopKey}",
                legs = listOf(leg1, leg2),
                transferStops = transferInfos,
                totalStops = best.totalStops,
                totalDistanceMeters = optimalDist,
                arrivalWalkMeters = walkMeters,
                arrivalStopName = arrivalName,
            )
        }.sortedWith(TransitJourneyGrouping.JOURNEY_COMPARATOR)
    }

    fun estimateStopChainDistance(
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

    private fun collectProximityTransferCandidates(
        fromKey: String,
        destCandidate: DestinationCandidate,
        reachFrom: Map<String, List<StopReach>>,
        routesTo: List<TransitRoute>,
        directory: TransitStopDirectory,
        pairCandidates: MutableMap<RoutePairKey, MutableList<RawTransferCandidate>>,
    ) {
        if (reachFrom.isEmpty() || routesTo.isEmpty()) return

        val gridA = HashMap<Long, MutableList<StopLocation>>()
        reachFrom.keys.forEach { keyA ->
            val loc = directory.locationsByKey[keyA] ?: return@forEach
            gridA.getOrPut(spatialCellKey(loc.latitude, loc.longitude)) { ArrayList(2) }.add(loc)
        }
        if (gridA.isEmpty()) return

        val toKey = destCandidate.stopKey
        routesTo.forEach { route2 ->
            val toIdx = lastIndexOf(route2, toKey)
            if (toIdx <= 0) return@forEach

            for (tIdx2 in 0 until toIdx) {
                val keyB = route2.stops[tIdx2].stopKey
                if (keyB == fromKey || keyB == toKey) continue
                val locB    = directory.locationsByKey[keyB] ?: continue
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
                                        destination = destCandidate,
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

    internal fun buildJourneyLeg(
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

    internal fun computeExactLegDistance(
        route: TransitRoute,
        fromIdx: Int,
        toIdx: Int,
        directory: TransitStopDirectory,
    ): Double {
        if (route.encodedPolyline.isNotEmpty()) {
            val sliceKeys = ArrayList<String>((toIdx - fromIdx) + 1)
            for (i in fromIdx..toIdx) {
                sliceKeys.add(route.stops[i].stopKey)
            }
            val clipped = clipSegmentPolyline(
                rawCoords = decodePolyline(route.encodedPolyline),
                fromStopKey = sliceKeys.first(),
                toStopKey = sliceKeys.last(),
                stopKeys = sliceKeys,
                stopLocations = directory.locationsByKey,
                routeStops = route.stops,
            )
            if (clipped.size >= 2) return polylineLengthMeters(clipped)
        }
        return estimateStopChainDistance(route, fromIdx, toIdx, directory)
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
    val destination: DestinationCandidate,
    val totalStops: Int,
    val estDistanceMeters: Double,
)

internal fun spatialCellKey(lat: Double, lon: Double): Long {
    val latCell = floor(lat * SPATIAL_GRID_CELLS_PER_DEG).toInt()
    val lonCell = floor(lon * SPATIAL_GRID_CELLS_PER_DEG).toInt()
    return packCell(latCell, lonCell)
}

internal fun packCell(latCell: Int, lonCell: Int): Long {
    return (latCell.toLong() shl 32) or (lonCell.toLong() and 0xFFFF_FFFFL)
}
