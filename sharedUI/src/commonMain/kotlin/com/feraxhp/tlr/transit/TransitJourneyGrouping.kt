package com.feraxhp.tlr.transit


private const val STOP_WEIGHT_METERS      = 400.0 // Balances stop count vs. path length
private const val WALK_DISTANCE_WEIGHT    = 3.0   // Prefers exact stops over long walks
private const val MAX_TRANSFER_HUBS       = 20
private const val MAX_SEGMENT_BRANCHES    = 4
private const val MAX_MULTI_WAYPOINT_BEAM = 16

/**
 * Multi-waypoint chaining, transfer-hub card grouping, and shared journey ranking helpers
 * used alongside [TransitJourneySolver].
 */
internal object TransitJourneyGrouping {
    val JOURNEY_COMPARATOR: Comparator<JourneyOption> = compareBy(
        { it.transferCount },
        { candidateScore(it.totalStops, it.totalDistanceMeters, it.totalWalkMeters) },
        { it.totalStops },
        { it.totalDistanceMeters },
        { it.legs.firstOrNull()?.route?.agency?.sortOrder ?: 0 },
        { it.legs.firstOrNull()?.route?.shortName.orEmpty() },
    )

    fun candidateScore(
        totalStops: Int,
        distanceMeters: Double,
        walkMeters: Double = 0.0,
    ): Double {
        return (totalStops * STOP_WEIGHT_METERS) + distanceMeters + (walkMeters * WALK_DISTANCE_WEIGHT)
    }

    fun toTransferStopInfo(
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

    /**
     * Composes ordered multi-waypoint journeys across 3+ selected stops (`W0 -> W1 -> W2 ...`)
     * by chaining the best direct or 1-transfer options for each consecutive waypoint pair.
     */
    fun computeMultiWaypointJourneys(
        waypointKeys: List<String>,
        finalDestinationCandidates: List<DestinationCandidate>,
        directRouteIds: Set<String>,
        directory: TransitStopDirectory,
        routeIndex: TransitRouteIndex,
    ): List<JourneyOption> {
        val lastSegIdx        = waypointKeys.size - 2
        val perSegmentOptions = ArrayList<List<JourneyOption>>(waypointKeys.size - 1)

        for (i in 0..lastSegIdx) {
            val fromKey   = waypointKeys[i]
            val toKey     = waypointKeys[i + 1]
            val destCands = if (i == lastSegIdx) {
                finalDestinationCandidates
            } else {
                listOf(
                    DestinationCandidate(
                        stopKey = toKey,
                        stopName = directory.resolveName(toKey),
                        walkMeters = 0.0,
                        isExact = true,
                    ),
                )
            }

            val segDirect = TransitJourneySolver.computeDirectJourneys(
                waypointKeys = listOf(fromKey, toKey),
                destinationCandidates = destCands,
                directory = directory,
                routeIndex = routeIndex,
            ).take(MAX_SEGMENT_BRANCHES)

            val segChoices = segDirect.ifEmpty {
                TransitJourneySolver.computePairwiseTransferJourneys(
                    fromKey = fromKey,
                    destinationCandidates = destCands,
                    directRouteIds = emptySet(),
                    directory = directory,
                    routeIndex = routeIndex,
                ).take(MAX_SEGMENT_BRANCHES)
            }

            if (segChoices.isEmpty()) return emptyList()
            perSegmentOptions.add(segChoices)
        }

        var frontier: List<JourneyOption> = perSegmentOptions.first()
        for (segIdx in 1 until perSegmentOptions.size) {
            val nextOptions = perSegmentOptions[segIdx]
            val combined    = ArrayList<JourneyOption>(frontier.size * nextOptions.size)

            frontier.forEach { prefix ->
                nextOptions.forEach { suffix ->
                    combined.add(mergeSequentialJourneys(prefix, suffix, directory))
                }
            }

            frontier = combined
                .distinctBy { it.id }
                .sortedWith(JOURNEY_COMPARATOR)
                .take(MAX_MULTI_WAYPOINT_BEAM)
        }

        return frontier.filterNot { it.isDirect && it.legs.first().route.id in directRouteIds }
    }

    /**
     * Groups transfer journeys that share the same primary transfer hub(s) and final drop-off
     * stop into a single [TransferHubGroup] card, collecting every valid route for each leg.
     */
    fun groupTransferJourneysByHub(
        journeys: List<JourneyOption>,
        directory: TransitStopDirectory,
    ): List<TransferHubGroup> {
        if (journeys.isEmpty()) return emptyList()

        val byHubKey = LinkedHashMap<String, MutableList<JourneyOption>>()
        journeys.forEach { journey ->
            val primaryHubKeys = primaryTransferKeysFor(journey)
            val arrivalSuffix  = if (!journey.usesNearbyOrigin && journey.usesNearbyDestination) {
                ":arr:${journey.legs.last().toStopKey}"
            } else {
                ""
            }
            val hubKey = "hub:${journey.legs.size}:" + primaryHubKeys.joinToString("|") + arrivalSuffix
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
                    val bestLeg         = best.legs[stageIdx]
                    val minStopsByRoute = LinkedHashMap<String, Pair<TransitRoute, Int>>()
                    sortedGroup.forEach { option ->
                        val leg      = option.legs.getOrNull(stageIdx) ?: return@forEach
                        val pillKey  = leg.route.shortName.trim().uppercase()
                        val existing = minStopsByRoute[pillKey]
                        if (existing == null || leg.stopCount < existing.second) {
                            minStopsByRoute[pillKey] = leg.route to leg.stopCount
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
                    departureWalkMeters = best.departureWalkMeters,
                    departureStopName = best.departureStopName,
                    arrivalWalkMeters = best.arrivalWalkMeters,
                    arrivalStopName = best.arrivalStopName,
                )
            }
            .sortedWith(
                compareBy<TransferHubGroup>(
                    { it.transferCount },
                    { candidateScore(it.bestTotalStops, it.bestDistanceMeters, it.totalWalkMeters) },
                    { it.bestTotalStops },
                    { it.bestDistanceMeters },
                ),
            )
            .take(MAX_TRANSFER_HUBS)
    }

    private fun mergeSequentialJourneys(
        prefix: JourneyOption,
        suffix: JourneyOption,
        directory: TransitStopDirectory,
    ): JourneyOption {
        val lastPrefixLeg  = prefix.legs.last()
        val firstSuffixLeg = suffix.legs.first()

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
            arrivalWalkMeters = suffix.arrivalWalkMeters,
            arrivalStopName = suffix.arrivalStopName,
        )
    }

    private fun primaryTransferKeysFor(journey: JourneyOption): List<String> {
        if (journey.legs.size == 2 && journey.transferStops.isNotEmpty()) {
            return listOf(journey.transferStops.first().stopKey)
        }
        return journey.legs.dropLast(1).map { it.toStopKey }
    }
}
