package com.feraxhp.tlr.transit

import kotlin.math.floor
import kotlin.math.hypot


private const val ZONE_CROSS_MODE_TRANSFER_DEG    = 0.0011 // ~120m walking transfer radius
private const val ZONE_SPATIAL_GRID_CELLS_PER_DEG = 900.0
private const val ZONE_MAX_TRANSFER_OPTIONS       = 80
private const val ZONE_STOP_WEIGHT_METERS         = 400.0
private const val ZONE_WALK_WEIGHT                = 3.0

/**
 * Pure zone-to-zone (point-to-point) directional solver finding direct routes and 1-transfer
 * journeys between any set of origin stops inside an origin walking circle and any set of
 * destination stops inside a destination walking circle (covering both TransMilenio and SITP).
 */
internal object TransitZoneSolver {
    /**
     * Finds all single-bus direct routes connecting at least one stop in [originCandidates]
     * to a strictly downstream stop in [destinationCandidates], selecting the optimal
     * boarding/alighting stop pair per route.
     */
    fun computeDirectJourneys(
        originCandidates: List<DestinationCandidate>,
        destinationCandidates: List<DestinationCandidate>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        if (originCandidates.isEmpty() || destinationCandidates.isEmpty()) return emptyList()

        val originByKey = originCandidates.associateBy { it.stopKey }
        val destByKey   = destinationCandidates.associateBy { it.stopKey }

        val candidateRoutes = LinkedHashMap<String, TransitRoute>()
        originCandidates.forEach { origin ->
            routeIndex.routesAt(origin.stopKey).forEach { route ->
                if (route.id !in candidateRoutes) {
                    candidateRoutes[route.id] = route
                }
            }
        }
        if (candidateRoutes.isEmpty()) return emptyList()

        return candidateRoutes.values
            .mapNotNull { route ->
                val originHits = ArrayList<Pair<Int, DestinationCandidate>>(4)
                val destHits   = ArrayList<Pair<Int, DestinationCandidate>>(4)

                for (i in route.stops.indices) {
                    val key = route.stops[i].stopKey
                    originByKey[key]?.let { originHits.add(i to it) }
                    destByKey[key]?.let { destHits.add(i to it) }
                }
                if (originHits.isEmpty() || destHits.isEmpty()) return@mapNotNull null

                var bestFromIdx = -1
                var bestToIdx   = -1
                var bestOrigin: DestinationCandidate? = null
                var bestDest: DestinationCandidate?   = null
                var bestScore   = Double.POSITIVE_INFINITY

                for ((oIdx, oCand) in originHits) {
                    for ((dIdx, dCand) in destHits) {
                        if (dIdx <= oIdx) continue
                        val stops   = (dIdx - oIdx).coerceAtLeast(1)
                        val estDist = TransitJourneySolver.estimateStopChainDistance(route, oIdx, dIdx, directory)
                        val score   = TransitJourneyGrouping.candidateScore(
                            totalStops = stops,
                            distanceMeters = estDist,
                            walkMeters = oCand.walkMeters + dCand.walkMeters,
                        )
                        if (score < bestScore) {
                            bestScore   = score
                            bestFromIdx = oIdx
                            bestToIdx   = dIdx
                            bestOrigin  = oCand
                            bestDest    = dCand
                        }
                    }
                }

                val chosenOrigin = bestOrigin ?: return@mapNotNull null
                val chosenDest   = bestDest ?: return@mapNotNull null
                val leg          = TransitJourneySolver.buildJourneyLeg(
                    route = route,
                    fromIdx = bestFromIdx,
                    toIdx = bestToIdx,
                    directory = directory,
                )

                JourneyOption(
                    id = "zone_direct:${route.id}:${chosenOrigin.stopKey}:${chosenDest.stopKey}",
                    legs = listOf(leg),
                    transferStops = emptyList(),
                    totalStops = leg.stopCount,
                    totalDistanceMeters = leg.distanceMeters,
                    departureWalkMeters = chosenOrigin.walkMeters,
                    departureStopName = chosenOrigin.stopName,
                    arrivalWalkMeters = chosenDest.walkMeters,
                    arrivalStopName = chosenDest.stopName,
                )
            }
            .sortedWith(TransitJourneyGrouping.JOURNEY_COMPARATOR)
    }

    /**
     * Finds paired 1-transfer journeys (`Bus 1: originZone -> T` + `Bus 2: T -> destZone`)
     * using single linear passes over candidate routes, deduplicated per `(route1, route2)` pair.
     */
    fun computeTransferJourneys(
        originCandidates: List<DestinationCandidate>,
        destinationCandidates: List<DestinationCandidate>,
        directRouteIds: Set<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        if (originCandidates.isEmpty() || destinationCandidates.isEmpty()) return emptyList()

        val originByKey = originCandidates.associateBy { it.stopKey }
        val destByKey   = destinationCandidates.associateBy { it.stopKey }

        val routesFrom = LinkedHashMap<String, TransitRoute>()
        originCandidates.forEach { origin ->
            routeIndex.routesAt(origin.stopKey).forEach { route ->
                if ((route.id !in directRouteIds) && (route.id !in routesFrom)) {
                    routesFrom[route.id] = route
                }
            }
        }
        val routesTo = LinkedHashMap<String, TransitRoute>()
        destinationCandidates.forEach { dest ->
            routeIndex.routesAt(dest.stopKey).forEach { route ->
                if ((route.id !in directRouteIds) && (route.id !in routesTo)) {
                    routesTo[route.id] = route
                }
            }
        }
        if (routesFrom.isEmpty() || routesTo.isEmpty()) return emptyList()

        // Linear forward pass: for every route1, track the best origin boarding stop seen so far
        // and index every downstream transfer stop T reachable from it.
        val reachFrom = HashMap<String, MutableList<ZoneOriginReach>>()
        routesFrom.values.forEach { route1 ->
            var bestOriginIdx  = -1
            var bestOriginCand: DestinationCandidate? = null
            var bestOriginBias = Double.POSITIVE_INFINITY

            for (i in route1.stops.indices) {
                val key = route1.stops[i].stopKey
                if (bestOriginIdx >= 0 && (key !in originByKey) && (key !in destByKey)) {
                    reachFrom.getOrPut(key) { ArrayList() }.add(
                        ZoneOriginReach(
                            route = route1,
                            originIdx = bestOriginIdx,
                            transferIdx = i,
                            origin = bestOriginCand!!,
                        ),
                    )
                }
                val originHit = originByKey[key]
                if (originHit != null) {
                    val bias = (originHit.walkMeters * ZONE_WALK_WEIGHT) - (i * ZONE_STOP_WEIGHT_METERS)
                    if (bias < bestOriginBias) {
                        bestOriginBias = bias
                        bestOriginIdx  = i
                        bestOriginCand = originHit
                    }
                }
            }
        }
        if (reachFrom.isEmpty()) return emptyList()

        // Linear backward pass: for every route2, track the best destination alighting stop ahead
        // and match transfer stops against `reachFrom`.
        val bestByPair = HashMap<ZonePairKey, ZoneTransferCandidate>()

        fun considerCandidate(candidate: ZoneTransferCandidate) {
            val pairKey  = ZonePairKey(candidate.route1.id, candidate.route2.id)
            val existing = bestByPair[pairKey]
            if (existing == null || candidate.score < existing.score) {
                bestByPair[pairKey] = candidate
            }
        }

        routesTo.values.forEach { route2 ->
            var bestDestIdx  = -1
            var bestDestCand: DestinationCandidate? = null
            var bestDestBias = Double.POSITIVE_INFINITY

            for (i in route2.stops.lastIndex downTo 0) {
                val key = route2.stops[i].stopKey
                if (bestDestIdx >= 0 && (key !in originByKey) && (key !in destByKey)) {
                    val matches1 = reachFrom[key]
                    if (matches1 != null) {
                        val destCand = bestDestCand!!
                        matches1.forEach { reach1 ->
                            val route1 = reach1.route
                            if (route1.id == route2.id) return@forEach
                            if (route1.shortName.equals(route2.shortName, ignoreCase = true)) return@forEach

                            val totalStops = (reach1.transferIdx - reach1.originIdx) + (bestDestIdx - i)
                            val estDist    = TransitJourneySolver.estimateStopChainDistance(
                                route1,
                                reach1.originIdx,
                                reach1.transferIdx,
                                directory,
                            ) + TransitJourneySolver.estimateStopChainDistance(
                                route2,
                                i,
                                bestDestIdx,
                                directory,
                            )
                            val totalWalk = reach1.origin.walkMeters + destCand.walkMeters
                            val score     = TransitJourneyGrouping.candidateScore(totalStops, estDist, totalWalk)

                            considerCandidate(
                                ZoneTransferCandidate(
                                    route1 = route1,
                                    r1FromIdx = reach1.originIdx,
                                    r1TransferIdx = reach1.transferIdx,
                                    origin = reach1.origin,
                                    route2 = route2,
                                    r2TransferIdx = i,
                                    r2ToIdx = bestDestIdx,
                                    destination = destCand,
                                    transferStopKey = key,
                                    totalStops = totalStops,
                                    score = score,
                                ),
                            )
                        }
                    }
                }
                val destHit = destByKey[key]
                if (destHit != null) {
                    val bias = (destHit.walkMeters * ZONE_WALK_WEIGHT) + (i * ZONE_STOP_WEIGHT_METERS)
                    if (bias < bestDestBias) {
                        bestDestBias = bias
                        bestDestIdx  = i
                        bestDestCand = destHit
                    }
                }
            }
        }

        // Cross-mode proximity fallback (~120m walking transfer) when exact stop IDs do not intersect.
        if (bestByPair.isEmpty()) {
            collectZoneProximityTransfers(
                originByKey = originByKey,
                destByKey = destByKey,
                reachFrom = reachFrom,
                routesTo = routesTo.values,
                directory = directory,
                onCandidate = ::considerCandidate,
            )
        }

        if (bestByPair.isEmpty()) return emptyList()

        return bestByPair.values
            .sortedBy { it.score }
            .take(ZONE_MAX_TRANSFER_OPTIONS)
            .map { best ->
                val leg1 = TransitJourneySolver.buildJourneyLeg(
                    route = best.route1,
                    fromIdx = best.r1FromIdx,
                    toIdx = best.r1TransferIdx,
                    directory = directory,
                )
                val leg2 = TransitJourneySolver.buildJourneyLeg(
                    route = best.route2,
                    fromIdx = best.r2TransferIdx,
                    toIdx = best.r2ToIdx,
                    directory = directory,
                )
                val transferInfo = TransitJourneyGrouping.toTransferStopInfo(best.transferStopKey, directory)

                JourneyOption(
                    id = "zone_transfer:${best.route1.id}:${best.transferStopKey}:${best.route2.id}:" +
                        "${best.origin.stopKey}:${best.destination.stopKey}",
                    legs = listOf(leg1, leg2),
                    transferStops = listOf(transferInfo),
                    totalStops = best.totalStops,
                    totalDistanceMeters = leg1.distanceMeters + leg2.distanceMeters,
                    departureWalkMeters = best.origin.walkMeters,
                    departureStopName = best.origin.stopName,
                    arrivalWalkMeters = best.destination.walkMeters,
                    arrivalStopName = best.destination.stopName,
                )
            }
            .sortedWith(TransitJourneyGrouping.JOURNEY_COMPARATOR)
    }

    private fun collectZoneProximityTransfers(
        originByKey: Map<String, DestinationCandidate>,
        destByKey: Map<String, DestinationCandidate>,
        reachFrom: Map<String, List<ZoneOriginReach>>,
        routesTo: Collection<TransitRoute>,
        directory: TransitStopDirectory,
        onCandidate: (ZoneTransferCandidate) -> Unit,
    ) {
        val gridA = HashMap<Long, MutableList<StopLocation>>()
        reachFrom.keys.forEach { keyA ->
            val loc = directory.locationsByKey[keyA] ?: return@forEach
            gridA.getOrPut(spatialCellKey(loc.latitude, loc.longitude)) { ArrayList(2) }.add(loc)
        }
        if (gridA.isEmpty()) return

        routesTo.forEach { route2 ->
            var bestDestIdx  = -1
            var bestDestCand: DestinationCandidate? = null
            var bestDestBias = Double.POSITIVE_INFINITY

            for (i in route2.stops.lastIndex downTo 0) {
                val keyB = route2.stops[i].stopKey
                if (bestDestIdx >= 0 && (keyB !in originByKey) && (keyB !in destByKey)) {
                    val locB = directory.locationsByKey[keyB]
                    if (locB != null) {
                        val destCand = bestDestCand!!
                        val latCell  = floor(locB.latitude * ZONE_SPATIAL_GRID_CELLS_PER_DEG).toInt()
                        val lonCell  = floor(locB.longitude * ZONE_SPATIAL_GRID_CELLS_PER_DEG).toInt()

                        for (dLat in -1..1) {
                            for (dLon in -1..1) {
                                val nearbyA = gridA[packCell(latCell + dLat, lonCell + dLon)] ?: continue
                                for (locA in nearbyA) {
                                    val dist = hypot(locA.longitude - locB.longitude, locA.latitude - locB.latitude)
                                    if (dist > ZONE_CROSS_MODE_TRANSFER_DEG) continue

                                    val matches1 = reachFrom[locA.stopKey] ?: continue
                                    val hubKey   = if (locA.isTm || !locB.isTm) locA.stopKey else locB.stopKey
                                    val xferWalk = distanceMeters(locA.longitude, locA.latitude, locB.longitude, locB.latitude)

                                    matches1.forEach { reach1 ->
                                        val route1 = reach1.route
                                        if (route1.id == route2.id) return@forEach
                                        if (route1.shortName.equals(route2.shortName, ignoreCase = true)) return@forEach

                                        val totalStops = (reach1.transferIdx - reach1.originIdx) + (bestDestIdx - i)
                                        val estDist    = TransitJourneySolver.estimateStopChainDistance(
                                            route1,
                                            reach1.originIdx,
                                            reach1.transferIdx,
                                            directory,
                                        ) + TransitJourneySolver.estimateStopChainDistance(
                                            route2,
                                            i,
                                            bestDestIdx,
                                            directory,
                                        ) + xferWalk
                                        val totalWalk = reach1.origin.walkMeters + destCand.walkMeters + xferWalk
                                        val score     = TransitJourneyGrouping.candidateScore(totalStops, estDist, totalWalk)

                                        onCandidate(
                                            ZoneTransferCandidate(
                                                route1 = route1,
                                                r1FromIdx = reach1.originIdx,
                                                r1TransferIdx = reach1.transferIdx,
                                                origin = reach1.origin,
                                                route2 = route2,
                                                r2TransferIdx = i,
                                                r2ToIdx = bestDestIdx,
                                                destination = destCand,
                                                transferStopKey = hubKey,
                                                totalStops = totalStops,
                                                score = score,
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val destHit = destByKey[keyB]
                if (destHit != null) {
                    val bias = (destHit.walkMeters * ZONE_WALK_WEIGHT) + (i * ZONE_STOP_WEIGHT_METERS)
                    if (bias < bestDestBias) {
                        bestDestBias = bias
                        bestDestIdx  = i
                        bestDestCand = destHit
                    }
                }
            }
        }
    }
}

private data class ZoneOriginReach(
    val route: TransitRoute,
    val originIdx: Int,
    val transferIdx: Int,
    val origin: DestinationCandidate,
)

private data class ZonePairKey(
    val route1Id: String,
    val route2Id: String,
)

private data class ZoneTransferCandidate(
    val route1: TransitRoute,
    val r1FromIdx: Int,
    val r1TransferIdx: Int,
    val origin: DestinationCandidate,
    val route2: TransitRoute,
    val r2TransferIdx: Int,
    val r2ToIdx: Int,
    val destination: DestinationCandidate,
    val transferStopKey: String,
    val totalStops: Int,
    val score: Double,
)
