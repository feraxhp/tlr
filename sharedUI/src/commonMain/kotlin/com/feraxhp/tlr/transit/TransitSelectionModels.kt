package com.feraxhp.tlr.transit

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity


const val MIN_POINT_RADIUS_METERS     = 100
const val DEFAULT_POINT_RADIUS_METERS = 350
const val MAX_POINT_RADIUS_METERS     = 800
const val POINT_RADIUS_STEP_METERS    = 50

private const val PORTAL_STATION_TYPE      = 1
private const val MAX_RADIUS_DEST_STOPS    = 60
private const val MAX_ZONE_CANDIDATE_STOPS = 40

private val ZONE_LETTER_REGEX = Regex("""\b([A-M])\b""")

/**
 * Geographic anchor chosen by the user for point-to-point (zone-to-zone) route search,
 * either dropped anywhere on the map or bound live to the device's GPS position.
 */
@Immutable
data class PointAnchor(
    val longitude: Double,
    val latitude: Double,
    val label: String,
    val isMyLocation: Boolean = false,
)

/**
 * Which endpoint of a point-to-point search the next map tap will place.
 */
enum class PointSearchRole {
    ORIGIN,
    DESTINATION,
}

/**
 * Derived state for point-to-point (zone-to-zone) route search with independent
 * walking-radius circles around origin and destination.
 */
@Immutable
data class PointSearchState(
    val isActive: Boolean                   = false,
    val origin: PointAnchor?                = null,
    val destination: PointAnchor?           = null,
    val originRadiusMeters: Int             = DEFAULT_POINT_RADIUS_METERS,
    val destinationRadiusMeters: Int        = DEFAULT_POINT_RADIUS_METERS,
    val originStopCount: Int                = 0,
    val destinationStopCount: Int           = 0,
    val activePickingRole: PointSearchRole? = null,
    val usesMyLocationForOrigin: Boolean    = false,
) {
    val isReadyToRoute: Boolean get() = (origin != null) && (destination != null)
}

/**
 * Raw user input for point-to-point (zone-to-zone) route computation passed to
 * [TransitSelectionEngine.compute].
 */
data class PointSearchInput(
    val origin: PointAnchor?                = null,
    val destination: PointAnchor?           = null,
    val originRadiusMeters: Int             = DEFAULT_POINT_RADIUS_METERS,
    val destinationRadiusMeters: Int        = DEFAULT_POINT_RADIUS_METERS,
    val activePickingRole: PointSearchRole? = null,
    val usesMyLocationForOrigin: Boolean    = false,
)

/**
 * Short dotted walking path drawn on the map connecting a user-placed origin/destination
 * pin to the boarding or alighting transit stop of an active route.
 */
@Immutable
data class WalkingConnector(
    val fromLon: Double,
    val fromLat: Double,
    val toLon: Double,
    val toLat: Double,
    val isOriginWalk: Boolean,
)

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
 * When an origin or destination walking radius is active, [departureWalkMeters] /
 * [departureStopName] and [arrivalWalkMeters] / [arrivalStopName] report the walks at
 * each end of the trip.
 */
@Immutable
data class JourneyOption(
    val id: String,
    val legs: List<JourneyLeg>,
    val transferStops: List<TransferStopInfo>,
    val totalStops: Int,
    val totalDistanceMeters: Double,
    val departureWalkMeters: Double = 0.0,
    val departureStopName: String? = null,
    val arrivalWalkMeters: Double = 0.0,
    val arrivalStopName: String? = null,
) {
    val isDirect: Boolean get() = legs.size == 1
    val transferCount: Int get() = (legs.size - 1).coerceAtLeast(0)
    val usesNearbyOrigin: Boolean get() = (departureWalkMeters > 0.0) && (departureStopName != null)
    val usesNearbyDestination: Boolean get() = (arrivalWalkMeters > 0.0) && (arrivalStopName != null)
    val totalWalkMeters: Double get() = departureWalkMeters + arrivalWalkMeters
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
    val departureWalkMeters: Double = 0.0,
    val departureStopName: String? = null,
    val arrivalWalkMeters: Double = 0.0,
    val arrivalStopName: String? = null,
) {
    val transferCount: Int get() = (legGroups.size - 1).coerceAtLeast(1)
    val usesNearbyOrigin: Boolean get() = (departureWalkMeters > 0.0) && (departureStopName != null)
    val usesNearbyDestination: Boolean get() = (arrivalWalkMeters > 0.0) && (arrivalStopName != null)
    val totalWalkMeters: Double get() = departureWalkMeters + arrivalWalkMeters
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
 * Role of a stop inside an active (committed) journey timeline.
 */
enum class ActiveJourneyStopRole {
    BOARDING,
    INTERMEDIATE,
    TRANSFER,
    ALIGHTING,
}

/**
 * Single ordered stop along a leg of an active journey committed by the user.
 */
@Immutable
data class ActiveJourneyStop(
    val stopKey: String,
    val name: String,
    val wagonHint: String?,
    val longitude: Double?,
    val latitude: Double?,
    val role: ActiveJourneyStopRole,
)

/**
 * One bus leg inside an active journey, carrying the currently selected bus route,
 * optional alternative routes serving the exact same leg (for transfer hubs), and its
 * ordered stop slice from boarding to alighting/transfer.
 */
@Immutable
data class ActiveJourneyLegDetail(
    val legIndex: Int,
    val activeRoute: TransitRoute,
    val alternativeRoutes: List<TransitRoute>,
    val fromStopKey: String,
    val toStopKey: String,
    val fromStopName: String,
    val toStopName: String,
    val stopCount: Int,
    val distanceMeters: Double,
    val boardingWagonHint: String?,
    val stops: List<ActiveJourneyStop>,
)

/**
 * Committed travel plan opened by tapping an already-highlighted journey card a second time,
 * navigating the Bottom Sheet into step-by-step ride mode and activating live bus tracking.
 */
@Immutable
data class ActiveJourneyDetail(
    val id: String,
    val title: String,
    val legs: List<ActiveJourneyLegDetail>,
    val totalStops: Int,
    val totalDistanceMeters: Double,
    val departureWalkMeters: Double = 0.0,
    val departureStopName: String?  = null,
    val arrivalWalkMeters: Double   = 0.0,
    val arrivalStopName: String?    = null,
) {
    val activeRouteIds: Set<String>
        get() = legs.mapTo(LinkedHashSet()) { it.activeRoute.id }

    val usesNearbyOrigin: Boolean get() = (departureWalkMeters > 0.0) && (departureStopName != null)
    val usesNearbyDestination: Boolean get() = (arrivalWalkMeters > 0.0) && (arrivalStopName != null)
}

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
    val activeJourney: ActiveJourneyDetail?       = null,
    val activeSegments: List<ActiveRouteSegment>  = emptyList(),
    val transferStopKeys: Set<String>             = emptySet(),
    val highlightedStopKeys: Set<String>          = emptySet(),
    val cameraBounds: SelectionCameraBounds?      = null,
    val sitpDestinationRadiusMeters: Int          = 0,
    val destinationRadiusCenter: StopLocation?    = null,
    val destinationRadiusStopCount: Int           = 0,
    val pointSearch: PointSearchState             = PointSearchState(),
    val activeEndpointStopKeys: Set<String>       = emptySet(),
    val walkingConnectors: List<WalkingConnector> = emptyList(),
    val isSheetDismissed: Boolean                 = false,
    val isRouteIndexReady: Boolean                = false,
) {
    val hasSelection: Boolean
        get() = selectedStops.isNotEmpty() ||
            pinnedRouteIds.isNotEmpty() ||
            (inspectedRoute != null) ||
            (activeJourney != null) ||
            pointSearch.isActive

    val isSheetVisible: Boolean
        get() = hasSelection && !isSheetDismissed

    /**
     * Route IDs eligible for live GTFS-Realtime bus tracking:
     * - Single route inspected (via pill tap or search).
     * - Committed active journey (2nd tap on a journey card).
     * - Pinned route(s) on a selected stop or standalone route selection.
     * - Single stop with `"Ver todas"` enabled.
     *
     * Remains empty when idle or merely previewing/comparing journey options.
     */
    val liveTrackedRouteIds: Set<String>
        get() = when {
            inspectedRoute != null      -> setOf(inspectedRoute.route.id)
            activeJourney != null       -> activeJourney.activeRouteIds
            pinnedRouteIds.isNotEmpty() -> pinnedRouteIds
            showAllSingleStopRoutes && (selectedStops.size == 1) ->
                singleStopRoutes.mapTo(LinkedHashSet()) { it.id }
            else -> emptySet()
        }

    /** True when the first selected stop is a TransMilenio station, hiding SITP stops from map & tap hits. */
    val isTmOnlyMode: Boolean
        get() = !pointSearch.isActive && (selectedStops.firstOrNull() is SelectedStop.TransMilenio)

    /** True when the SITP destination radius slider should be available to the user. */
    val isSitpDestinationRadiusAvailable: Boolean
        get() = !pointSearch.isActive && !isTmOnlyMode && (selectedStops.size >= 2)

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

    /**
     * Returns all TransMilenio stations and SITP stops within [radiusMeters] of `(lon, lat)`
     * sorted by walking distance ascending, always retaining every TransMilenio station inside
     * the circle alongside the nearest SITP stops up to [maxStops].
     */
    internal fun stopsWithinRadius(
        lon: Double,
        lat: Double,
        radiusMeters: Int,
        maxStops: Int = MAX_ZONE_CANDIDATE_STOPS,
    ): List<DestinationCandidate> {
        if (radiusMeters <= 0 || !lon.isFinite() || !lat.isFinite()) return emptyList()

        val maxRadius = radiusMeters.toDouble()
        val tmHits    = ArrayList<DestinationCandidate>()
        val sitpHits  = ArrayList<DestinationCandidate>()

        tmStationsByKey.values.forEach { station ->
            val dist = distanceMeters(lon, lat, station.longitude, station.latitude)
            if (dist <= maxRadius) {
                tmHits.add(
                    DestinationCandidate(
                        stopKey = station.stopKey,
                        stopName = station.name,
                        walkMeters = dist,
                        isExact = false,
                    ),
                )
            }
        }

        sitpStopsByKey.values.forEach { stop ->
            val dist = distanceMeters(lon, lat, stop.longitude, stop.latitude)
            if (dist <= maxRadius) {
                sitpHits.add(
                    DestinationCandidate(
                        stopKey = stop.stopKey,
                        stopName = stop.name.ifBlank { stop.stop.cenefa },
                        walkMeters = dist,
                        isExact = false,
                    ),
                )
            }
        }

        if (tmHits.isEmpty() && sitpHits.isEmpty()) return emptyList()

        tmHits.sortBy { it.walkMeters }
        sitpHits.sortBy { it.walkMeters }

        val sitpLimit = (maxStops - tmHits.size).coerceAtLeast(0)
        val combined  = ArrayList<DestinationCandidate>(tmHits.size + minOf(sitpHits.size, sitpLimit))
        combined.addAll(tmHits)
        for (i in 0 until minOf(sitpHits.size, sitpLimit)) {
            combined.add(sitpHits[i])
        }
        combined.sortBy { it.walkMeters }
        return combined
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
