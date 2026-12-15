package com.feraxhp.tlr.transit

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity


private const val PORTAL_STATION_TYPE   = 1
private const val MAX_RADIUS_DEST_STOPS = 60

private val ZONE_LETTER_REGEX = Regex("""\b([A-M])\b""")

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
 *
 * When the SITP destination action radius is enabled and the route ends at a nearby
 * alternative SITP stop, [arrivalWalkMeters] and [arrivalStopName] report the final walk.
 */
@Immutable
data class JourneyOption(
    val id: String,
    val legs: List<JourneyLeg>,
    val transferStops: List<TransferStopInfo>,
    val totalStops: Int,
    val totalDistanceMeters: Double,
    val arrivalWalkMeters: Double = 0.0,
    val arrivalStopName: String? = null,
) {
    val isDirect: Boolean get() = legs.size == 1
    val transferCount: Int get() = (legs.size - 1).coerceAtLeast(0)
    val usesNearbyDestination: Boolean get() = arrivalWalkMeters > 0.0 && arrivalStopName != null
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
 * station(s) and destination stop, avoiding repetitive cards when multiple buses serve the
 * same transfer hub.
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
    val arrivalWalkMeters: Double = 0.0,
    val arrivalStopName: String? = null,
) {
    val transferCount: Int get() = (legGroups.size - 1).coerceAtLeast(1)
    val usesNearbyDestination: Boolean get() = arrivalWalkMeters > 0.0 && arrivalStopName != null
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
 * Candidate arrival stop used by the solver when the SITP destination action radius is enabled.
 */
internal data class DestinationCandidate(
    val stopKey: String,
    val stopName: String,
    val walkMeters: Double,
    val isExact: Boolean,
)

/**
 * Complete derived selection state driving both the interactive Bottom Sheet and the
 * MapLibre route/stop highlight layers.
 */
@Immutable
data class TransitSelectionState(
    val selectedStops: List<SelectedStop>         = emptyList(),
    val pinnedRouteIds: Set<String>               = emptySet(),
    val showAllSingleStopRoutes: Boolean          = false,
    val selectedJourneyIds: Set<String>           = emptySet(),
    val activeJourneyIds: Set<String>             = emptySet(),
    val singleStopRoutes: List<TransitRoute>      = emptyList(),
    val directJourneys: List<JourneyOption>       = emptyList(),
    val transferHubGroups: List<TransferHubGroup> = emptyList(),
    val inspectedRoute: InspectedRouteDetail?     = null,
    val activeSegments: List<ActiveRouteSegment>  = emptyList(),
    val transferStopKeys: Set<String>             = emptySet(),
    val highlightedStopKeys: Set<String>          = emptySet(),
    val cameraBounds: SelectionCameraBounds?      = null,
    val sitpDestinationRadiusMeters: Int          = 0,
    val destinationRadiusCenter: StopLocation?    = null,
    val destinationRadiusStopCount: Int           = 0,
    val isSheetDismissed: Boolean                 = false,
    val isRouteIndexReady: Boolean                = false,
) {
    val hasSelection: Boolean
        get() = selectedStops.isNotEmpty() || pinnedRouteIds.isNotEmpty() || (inspectedRoute != null)

    val isSheetVisible: Boolean
        get() = hasSelection && !isSheetDismissed

    /** True when the first selected stop is a TransMilenio station, hiding SITP stops from map & tap hits. */
    val isTmOnlyMode: Boolean
        get() = selectedStops.firstOrNull() is SelectedStop.TransMilenio

    /** True when the SITP destination radius slider should be available to the user. */
    val isSitpDestinationRadiusAvailable: Boolean
        get() = !isTmOnlyMode && selectedStops.size >= 2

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
 * keeping tap resolution, nearby-stop queries, and selection recomputation sub-millisecond.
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

    fun resolveLocation(stopKey: String): StopLocation? {
        return resolveStopLocation(stopKey, locationsByKey)
    }

    fun resolveName(stopKey: String): String {
        return resolveLocation(stopKey)?.name
            ?: stopKey.removePrefix("tm:").removePrefix("sitp:")
    }

    /**
     * Returns candidate arrival stops around [destStop] within [radiusMeters] for SITP mode,
     * always placing [destStop] first (`walkMeters = 0.0`) followed by nearby SITP stops
     * sorted by walking distance ascending.
     */
    internal fun destinationCandidatesFor(
        destStop: SelectedStop,
        excludedKeys: Set<String>,
        radiusMeters: Int,
    ): List<DestinationCandidate> {
        val exact = DestinationCandidate(
            stopKey = destStop.stopKey,
            stopName = destStop.name,
            walkMeters = 0.0,
            isExact = true,
        )
        if (radiusMeters <= 0) return listOf(exact)

        val maxRadius = radiusMeters.toDouble()
        val nearby    = ArrayList<DestinationCandidate>()
        sitpStopsByKey.values.forEach { stop ->
            if (stop.stopKey == destStop.stopKey || stop.stopKey in excludedKeys) return@forEach
            val dist = distanceMeters(
                lon1 = destStop.longitude,
                lat1 = destStop.latitude,
                lon2 = stop.longitude,
                lat2 = stop.latitude,
            )
            if (dist <= maxRadius) {
                nearby.add(
                    DestinationCandidate(
                        stopKey = stop.stopKey,
                        stopName = stop.name.ifBlank { stop.stop.cenefa },
                        walkMeters = dist,
                        isExact = false,
                    ),
                )
            }
        }
        if (nearby.isEmpty()) return listOf(exact)

        nearby.sortBy { it.walkMeters }
        val capped = if (nearby.size > MAX_RADIUS_DEST_STOPS) {
            nearby.subList(0, MAX_RADIUS_DEST_STOPS)
        } else {
            nearby
        }
        return ArrayList<DestinationCandidate>(capped.size + 1).apply {
            add(exact)
            addAll(capped)
        }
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

private fun extractSitpZoneLetter(rawZone: String): String {
    val upper = rawZone.trim().uppercase()
    if (upper.length == 1 && upper[0] in 'A'..'M') return upper
    return ZONE_LETTER_REGEX.find(upper)?.groupValues?.getOrNull(1).orEmpty()
}

/**
 * Keeps only SITP stops that have at least one route assigned in [routeIndex], hiding unserved
 * or decommissioned stops from the map, search, nearby list, and radius matching.
 */
fun filterSitpStopsWithRoutes(
    sitpStops: List<SitpStopEntity>,
    routeIndex: TransitRouteIndex,
): List<SitpStopEntity> {
    if (routeIndex.routes.isEmpty() || sitpStops.isEmpty()) return emptyList()
    return sitpStops.filter { stop ->
        routeIndex.routesAt(sitpStopKey(stop.cenefa)).isNotEmpty()
    }
}
