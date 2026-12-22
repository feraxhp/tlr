package com.feraxhp.tlr.transit

import kotlin.math.hypot

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.sync.GtfsRouteHeader
import com.feraxhp.tlr.transit.sync.GtfsRouteIdPatch
import com.feraxhp.tlr.transit.sync.applyRouteIdPatch
import tlr.sharedui.generated.resources.Res


private const val GTFS_INDEX_RESOURCE_PATH       = "files/transit_gtfs_index.json"
private const val CICLOVIA_CORRIDORS_GEOJSON_PATH = "files/ciclovia_corridors.geojson"
private const val POLYLINE_PRECISION       = 1e5
private const val METERS_PER_DEG_LAT       = 111_320.0
private const val METERS_PER_DEG_LON_BOG   = 110_950.0 // cos(4.65 deg) * 111_320
private const val MAX_CLIP_MATCH_METERS    = 650.0
private const val CLIP_ARC_LENGTH_WEIGHT   = 0.005
private const val MIN_DEDUP_VERTEX_METERS  = 2.0

private val gtfsJson = Json {
    ignoreUnknownKeys = true
}

/**
 * Builds the canonical unified stop key for a TransMilenio station, matching both
 * MapLibre feature `stationKey` properties and the bundled GTFS route index (`"tm:7106"`).
 */
fun tmStopKey(
    stationNumber: String,
    fallbackObjectId: Int,
): String {
    val trimmed = stationNumber.trim()
    if (trimmed.isEmpty()) return "tm:$fallbackObjectId"
    val normalized = trimmed.trimStart('0').ifEmpty { "0" }
    return "tm:$normalized"
}

/**
 * Builds the canonical unified stop key for an SITP stop (`"sitp:001A00"`).
 */
fun sitpStopKey(cenefa: String): String {
    return "sitp:${cenefa.trim().uppercase()}"
}

fun isTmStopKey(stopKey: String): Boolean = stopKey.startsWith("tm:")

fun isSitpStopKey(stopKey: String): Boolean = stopKey.startsWith("sitp:")

/**
 * Official Bogotá transit service categories from the TransMilenio GTFS `agency_id` column.
 */
@Immutable
enum class TransitAgency(
    val id: Int,
    val label: String,
    val sortOrder: Int,
) {
    TRANSMILENIO(id = 1, label = "TransMilenio", sortOrder = 0),
    DUAL(id = 6, label = "Dual", sortOrder = 1),
    TRANSMICABLE(id = 7, label = "TransMiCable", sortOrder = 2),
    ALIMENTADOR(id = 2, label = "Alimentador", sortOrder = 3),
    SITP_URBANO(id = 3, label = "SITP", sortOrder = 4),
    COMPLEMENTARIO(id = 4, label = "Complementario", sortOrder = 5),
    ESPECIAL(id = 5, label = "Especial", sortOrder = 6),
    ;

    companion object {
        fun fromId(id: Int): TransitAgency = entries.firstOrNull { it.id == id } ?: SITP_URBANO
    }
}

/**
 * Single ordered stop along a [TransitRoute], with an optional TransMilenio wagon/door boarding
 * hint (e.g., `"A - 2 ó 5"`).
 */
@Immutable
data class TransitRouteStop(
    val stopKey: String,
    val wagonHint: String?,
)

/**
 * Stop sequence, encoded polyline, classification, and schedule for a merged GTFS schedule or
 * detour variant (for example a Sunday `"Ciclovía"` detour or `"Festivo"` variant).
 */
@Immutable
data class RouteVariantGeometry(
    val stops: List<TransitRouteStop>,
    val encodedPolyline: String,
    val kind: RouteVariantKind = RouteVariantKind.REGULAR,
    val schedule: RouteSchedule = RouteSchedule.Empty,
    val longName: String = "",
)

/**
 * Immutable transit route indexed from official TransMilenio GTFS static data.
 *
 * Preserves every underlying GTFS `route_id` in [gtfsRouteIds], searchable alternate short
 * codes in [aliasShortNames], static operating windows in [schedule], and variant-specific
 * detour geometries in [variantGeometriesByGtfsId] so GTFS-Realtime live vehicle feeds and
 * Ciclovía/Festivo mode switching bind and snap accurately.
 */
@Immutable
data class TransitRoute(
    val id: String,
    val gtfsRouteIds: Set<String>,
    val shortName: String,
    val longName: String,
    val agency: TransitAgency,
    val colorHex: String,
    val stops: List<TransitRouteStop>,
    val encodedPolyline: String,
    val stopKeySet: Set<String>,
    val wagonByStopKey: Map<String, String>,
    val aliasShortNames: Set<String>                                 = emptySet(),
    val variantGeometriesByGtfsId: Map<String, RouteVariantGeometry> = emptyMap(),
    val schedule: RouteSchedule                                      = RouteSchedule.Empty,
    val cicloviaSchedule: RouteSchedule?                             = null,
    val cicloviaGtfsIds: Set<String>                                 = emptySet(),
    val festivoGtfsIds: Set<String>                                  = emptySet(),
    val activeVariantKind: RouteVariantKind                          = RouteVariantKind.REGULAR,
) {
    val hasCicloviaVariant: Boolean
        get() = cicloviaGtfsIds.isNotEmpty()

    val hasFestivoVariant: Boolean
        get() = festivoGtfsIds.isNotEmpty()

    fun isCicloviaGtfsId(gtfsRouteId: String): Boolean = gtfsRouteId in cicloviaGtfsIds

    /**
     * Returns the variant-specific stop list and polyline for [gtfsRouteId] when a merged
     * schedule or detour variant (such as a Sunday Ciclovía detour) uses a different path.
     */
    fun geometryForGtfsId(gtfsRouteId: String): RouteVariantGeometry? {
        return variantGeometriesByGtfsId[gtfsRouteId]
    }

    /**
     * Projects this canonical route onto its active geometry and stop list for [mode] while
     * preserving the canonical [id], [gtfsRouteIds], [aliasShortNames], and every variant's
     * geometry in [variantGeometriesByGtfsId] for accurate live-bus snapping.
     */
    fun projectForMode(mode: TransitServiceMode): TransitRoute {
        val targetVariant = when (mode) {
            TransitServiceMode.NORMAL   -> null
            TransitServiceMode.FESTIVO  -> bestVariantOfKind(RouteVariantKind.FESTIVO)
            TransitServiceMode.CICLOVIA -> bestVariantOfKind(RouteVariantKind.CICLOVIA)
                ?: bestVariantOfKind(RouteVariantKind.FESTIVO)
        } ?: return this

        if (targetVariant.stops.isEmpty()) return this

        val nextStopKeySet = HashSet<String>(targetVariant.stops.size * 2)
        val nextWagons     = HashMap<String, String>(wagonByStopKey)
        targetVariant.stops.forEach { stop ->
            nextStopKeySet.add(stop.stopKey)
            if (stop.wagonHint != null) {
                nextWagons[stop.stopKey] = stop.wagonHint
            }
        }

        // Keep the canonical regular geometry indexed under `id` so regular-route live buses
        // still snap accurately if Ciclovía mode is toggled manually while regular buses run.
        val enrichedVariants = if (id in variantGeometriesByGtfsId) {
            variantGeometriesByGtfsId
        } else {
            LinkedHashMap<String, RouteVariantGeometry>(variantGeometriesByGtfsId.size + 1).apply {
                putAll(variantGeometriesByGtfsId)
                put(
                    id,
                    RouteVariantGeometry(
                        stops = stops,
                        encodedPolyline = encodedPolyline,
                        kind = RouteVariantKind.REGULAR,
                        schedule = schedule,
                        longName = longName,
                    ),
                )
            }
        }

        return copy(
            stops = targetVariant.stops,
            encodedPolyline = targetVariant.encodedPolyline.ifEmpty { encodedPolyline },
            stopKeySet = nextStopKeySet,
            wagonByStopKey = nextWagons,
            variantGeometriesByGtfsId = enrichedVariants,
            activeVariantKind = targetVariant.kind,
        )
    }

    private fun bestVariantOfKind(kind: RouteVariantKind): RouteVariantGeometry? {
        return variantGeometriesByGtfsId.values
            .asSequence()
            .filter { (it.kind == kind) && it.stops.isNotEmpty() }
            .maxWithOrNull(
                compareBy<RouteVariantGeometry>(
                    { "||" in it.longName },
                    { it.stops.size },
                    { it.encodedPolyline.length },
                ),
            )
    }
    /**
     * Returns the shortest strictly forward stop index range `fromIdx..toIdx` where
     * `stops[fromIdx].stopKey == fromStopKey` and `stops[toIdx].stopKey == toStopKey`,
     * or `null` if this route does not serve [fromStopKey] before [toStopKey].
     */
    fun shortestIndexRange(
        fromStopKey: String,
        toStopKey: String,
    ): IntRange? {
        if (fromStopKey !in stopKeySet || toStopKey !in stopKeySet) return null
        if (fromStopKey == toStopKey) return null

        var lastFromIdx = -1
        var bestStart   = -1
        var bestEnd     = -1
        var bestSpan    = Int.MAX_VALUE

        for (i in stops.indices) {
            val key = stops[i].stopKey
            if (key == fromStopKey) {
                lastFromIdx = i
            } else if (key == toStopKey && lastFromIdx >= 0) {
                val span = i - lastFromIdx
                if (span < bestSpan) {
                    bestSpan  = span
                    bestStart = lastFromIdx
                    bestEnd   = i
                }
            }
        }

        return if (bestStart >= 0) bestStart..bestEnd else null
    }

    /**
     * Finds strictly increasing stop indices matching all [waypointKeys] in order,
     * returning `null` if the route does not visit every waypoint in sequence.
     */
    fun shortestOrderedIndices(waypointKeys: List<String>): List<Int>? {
        if (waypointKeys.size < 2) return null
        for (key in waypointKeys) {
            if (key !in stopKeySet) return null
        }

        val result = ArrayList<Int>(waypointKeys.size)
        var searchFrom = 0
        for (targetKey in waypointKeys) {
            var matched = -1
            for (i in searchFrom until stops.size) {
                if (stops[i].stopKey == targetKey) {
                    matched = i
                    break
                }
            }
            if (matched < 0) return null
            result.add(matched)
            searchFrom = matched + 1
        }
        return result
    }
}

/**
 * In-memory lookup index connecting every TransMilenio station and SITP stop to the routes
 * that serve it, plus reverse GTFS `route_id` lookup for future real-time vehicle feeds.
 */
@Immutable
class TransitRouteIndex(
    val version: String,
    val routes: List<TransitRoute>,
    val holidayDates: Set<LocalDate>       = emptySet(),
    val serviceMode: TransitServiceMode    = TransitServiceMode.NORMAL,
) {
    val routeById: Map<String, TransitRoute> = routes.associateBy { it.id }

    val routeByGtfsId: Map<String, TransitRoute> = buildMap(routes.size) {
        routes.forEach { route ->
            route.gtfsRouteIds.forEach { gtfsId ->
                put(gtfsId, route)
            }
        }
    }

    val routesByStopKey: Map<String, List<TransitRoute>> = buildMap {
        val grouped = HashMap<String, MutableList<TransitRoute>>()
        routes.forEach { route ->
            route.stopKeySet.forEach { stopKey ->
                grouped.getOrPut(stopKey) { ArrayList() }.add(route)
            }
        }
        grouped.forEach { (stopKey, list) ->
            list.sortWith(ROUTE_COMPARATOR)
            put(stopKey, list)
        }
    }

    val cicloviaAffectedRoutesCount: Int = routes.count { it.hasCicloviaVariant }

    fun routesAt(stopKey: String): List<TransitRoute> = routesByStopKey[stopKey].orEmpty()

    /**
     * Resolves a canonical [TransitRoute] by either its primary [TransitRoute.id] or any
     * absorbed GTFS `route_id`, preserving backward compatibility for persisted route IDs.
     */
    fun resolveRoute(routeId: String): TransitRoute? = routeById[routeId] ?: routeByGtfsId[routeId]

    /**
     * Projects the entire index onto [mode] (swapping geometry and stops for Ciclovía or Festivo
     * variants while preserving canonical deduplicated route identities and GTFS ID mappings).
     */
    fun forServiceMode(mode: TransitServiceMode): TransitRouteIndex {
        if ((mode == serviceMode) || routes.isEmpty()) return this
        val projected = routes.map { it.projectForMode(mode) }
        return TransitRouteIndex(
            version = version,
            routes = projected,
            holidayDates = holidayDates,
            serviceMode = mode,
        )
    }

    companion object {
        val Empty = TransitRouteIndex(version = "", routes = emptyList())

        val ROUTE_COMPARATOR: Comparator<TransitRoute> = compareBy<TransitRoute>(
            { it.agency.sortOrder },
            { it.shortName.length },
            { it.shortName },
            { it.longName },
        )
    }
}

/**
 * Parses a compact GTFS route index JSON payload (`transit_gtfs_index.json`) into a
 * fully deduplicated [TransitRouteIndex].
 */
fun parseTransitRouteIndexJson(rawJson: String): TransitRouteIndex {
    val payload    = gtfsJson.decodeFromString<CompactGtfsIndexDto>(rawJson)
    val mergedList = mergeScheduleVariants(payload.routes)
    val holidays   = BogotaTransitCalendar.parseHolidayDates(payload.holidays)
    val baseIndex  = TransitRouteIndex(
        version = payload.version,
        routes = mergedList,
        holidayDates = holidays,
    )
    if (payload.aliases.isEmpty()) return baseIndex

    val aliasPatch = GtfsRouteIdPatch(
        version = payload.version,
        routes = payload.aliases.map { alias ->
            GtfsRouteHeader(
                id = alias.id,
                shortName = alias.shortName,
                longName = alias.longName,
                agencyId = alias.agencyId,
            )
        },
    )
    return baseIndex.applyRouteIdPatch(aliasPatch).index
}

/**
 * Loads and indexes the bundled official TransMilenio GTFS route snapshot (`transit_gtfs_index.json`).
 */
suspend fun loadBundledTransitRouteIndex(): TransitRouteIndex {
    val rawBytes = Res.readBytes(GTFS_INDEX_RESOURCE_PATH)
    return parseTransitRouteIndexJson(rawBytes.decodeToString())
}

/**
 * Loads the bundled official IDRD Bogotá Ciclovía corridors GeoJSON for MapLibre overlay rendering.
 */
suspend fun loadBundledCicloviaCorridorsGeoJson(): String {
    return runCatching {
        Res.readBytes(CICLOVIA_CORRIDORS_GEOJSON_PATH).decodeToString()
    }.getOrDefault("""{"type":"FeatureCollection","features":[]}""")
}

/**
 * Decodes a Google Encoded Polyline (precision 1e-5) into GeoJSON-ordered `(longitude, latitude)` pairs.
 */
fun decodePolyline(encoded: String): List<Pair<Double, Double>> {
    if (encoded.isEmpty()) return emptyList()

    val coords = ArrayList<Pair<Double, Double>>(encoded.length / 3)
    var index  = 0
    var lat    = 0
    var lon    = 0
    val len    = encoded.length

    while (index < len) {
        var shift  = 0
        var result = 0
        var byte: Int
        do {
            if (index >= len) return coords
            byte    = encoded[index++].code - 63
            result  = result or ((byte and 0x1F) shl shift)
            shift  += 5
        } while (byte >= 0x20)
        lat += if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)

        shift  = 0
        result = 0
        do {
            if (index >= len) return coords
            byte    = encoded[index++].code - 63
            result  = result or ((byte and 0x1F) shl shift)
            shift  += 5
        } while (byte >= 0x20)
        lon += if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)

        coords.add((lon / POLYLINE_PRECISION) to (lat / POLYLINE_PRECISION))
    }

    return coords
}

/**
 * Fast planar distance approximation in meters calibrated for Bogotá's latitude (~4.65° N).
 */
fun distanceMeters(
    lon1: Double,
    lat1: Double,
    lon2: Double,
    lat2: Double,
): Double {
    val dLat = (lat2 - lat1) * METERS_PER_DEG_LAT
    val dLon = (lon2 - lon1) * METERS_PER_DEG_LON_BOG
    return hypot(dLon, dLat)
}

/**
 * Computes total polyline length in meters for a list of `(longitude, latitude)` pairs.
 */
fun polylineLengthMeters(coords: List<Pair<Double, Double>>): Double {
    if (coords.size < 2) return 0.0
    var total = 0.0
    for (i in 1 until coords.size) {
        val (lon1, lat1) = coords[i - 1]
        val (lon2, lat2) = coords[i]
        total += distanceMeters(lon1, lat1, lon2, lat2)
    }
    return total
}

/**
 * Clips a decoded forward-ordered route polyline to the exact travel slice starting at the
 * orthogonal projection of [fromLoc] and ending at the orthogonal projection of [toLoc]
 * along the polyline segments, preserving every intermediate street corner even when
 * Douglas-Peucker simplification leaves long straight segments between vertices.
 */
fun clipPolylineBetween(
    coords: List<Pair<Double, Double>>,
    fromLoc: StopLocation,
    toLoc: StopLocation,
): List<Pair<Double, Double>> {
    if (coords.size < 2) return emptyList()

    val forward = clipPolylineForward(coords, fromLoc, toLoc)
    if (forward.size >= 2) return forward

    return clipPolylineForward(coords.asReversed(), fromLoc, toLoc)
}

/**
 * Resolves a [StopLocation] from [stopLocations] by exact [stopKey], falling back to the
 * base SITP cenefa before `'_'` for GTFS bay aliases (e.g., `"sitp:073A07_TM."` -> `"sitp:073A07"`).
 */
fun resolveStopLocation(
    stopKey: String,
    stopLocations: Map<String, StopLocation>,
): StopLocation? {
    stopLocations[stopKey]?.let { return it }
    if (isSitpStopKey(stopKey)) {
        val underscoreIdx = stopKey.indexOf('_')
        if (underscoreIdx > 5) {
            stopLocations[stopKey.substring(0, underscoreIdx)]?.let { return it }
        }
    }
    return null
}

/**
 * Clips [rawCoords] for a directional route segment between [fromStopKey] and [toStopKey].
 *
 * When an endpoint stop key is missing from [stopLocations] (e.g. a GTFS-only feeder bay
 * such as `"sitp:212A13_TM1"`), interpolates a corridor anchor from its nearest located
 * neighbors along [routeStops] (or falls back to the first/last located stops in [stopKeys])
 * so the real street polyline is still clipped cleanly without cutting across buildings.
 */
fun clipSegmentPolyline(
    rawCoords: List<Pair<Double, Double>>,
    fromStopKey: String?,
    toStopKey: String?,
    stopKeys: List<String>,
    stopLocations: Map<String, StopLocation>,
    routeStops: List<TransitRouteStop> = emptyList(),
): List<Pair<Double, Double>> {
    if (rawCoords.size < 2) return emptyList()
    if (fromStopKey == null || toStopKey == null) return rawCoords

    val fromLoc = resolveStopLocation(fromStopKey, stopLocations)
        ?: interpolateStopLocationFromRoute(fromStopKey, routeStops, stopLocations)
        ?: stopKeys.firstNotNullOfOrNull { resolveStopLocation(it, stopLocations) }
    val toLoc   = resolveStopLocation(toStopKey, stopLocations)
        ?: interpolateStopLocationFromRoute(toStopKey, routeStops, stopLocations)
        ?: stopKeys.asReversed().firstNotNullOfOrNull { resolveStopLocation(it, stopLocations) }

    if (fromLoc != null && toLoc != null) {
        val samePoint = distanceMeters(
            fromLoc.longitude,
            fromLoc.latitude,
            toLoc.longitude,
            toLoc.latitude,
        ) < MIN_DEDUP_VERTEX_METERS
        if (!samePoint) {
            val clipped = clipPolylineBetween(rawCoords, fromLoc, toLoc)
            if (clipped.size >= 2) return clipped
        }
    }

    return emptyList()
}

private fun interpolateStopLocationFromRoute(
    targetStopKey: String,
    routeStops: List<TransitRouteStop>,
    stopLocations: Map<String, StopLocation>,
): StopLocation? {
    if (routeStops.isEmpty()) return null
    val targetIdx = routeStops.indexOfFirst { it.stopKey == targetStopKey }
    if (targetIdx < 0) return null

    var prevLoc: StopLocation? = null
    for (i in (targetIdx - 1) downTo 0) {
        val loc = resolveStopLocation(routeStops[i].stopKey, stopLocations)
        if (loc != null) {
            prevLoc = loc
            break
        }
    }

    var nextLoc: StopLocation? = null
    for (i in (targetIdx + 1) until routeStops.size) {
        val loc = resolveStopLocation(routeStops[i].stopKey, stopLocations)
        if (loc != null) {
            nextLoc = loc
            break
        }
    }

    return when {
        (prevLoc != null) && (nextLoc != null) -> StopLocation(
            stopKey = targetStopKey,
            name = targetStopKey,
            longitude = (prevLoc.longitude + nextLoc.longitude) * 0.5,
            latitude = (prevLoc.latitude + nextLoc.latitude) * 0.5,
            isTm = isTmStopKey(targetStopKey),
        )
        prevLoc != null -> prevLoc
        nextLoc != null -> nextLoc
        else            -> null
    }
}

private data class SegmentProjection(
    val segmentIndex: Int,
    val t: Double,
    val lon: Double,
    val lat: Double,
    val distanceMeters: Double,
    val alongPolylineMeters: Double,
)

private fun clipPolylineForward(
    coords: List<Pair<Double, Double>>,
    fromLoc: StopLocation,
    toLoc: StopLocation,
): List<Pair<Double, Double>> {
    val segCount = coords.size - 1
    if (segCount <= 0) return emptyList()

    var cumulativeMeters = 0.0
    var bestStartSoFar: SegmentProjection? = null
    var bestStartKey     = Double.POSITIVE_INFINITY
    var resultStart: SegmentProjection? = null
    var resultEnd: SegmentProjection?   = null
    var bestScore        = Double.POSITIVE_INFINITY

    for (i in 0 until segCount) {
        val (aLon, aLat) = coords[i]
        val (bLon, bLat) = coords[i + 1]
        val segLen       = distanceMeters(aLon, aLat, bLon, bLat)

        val pFrom = projectOntoSegment(
            pointLon = fromLoc.longitude,
            pointLat = fromLoc.latitude,
            aLon = aLon,
            aLat = aLat,
            bLon = bLon,
            bLat = bLat,
            segmentIndex = i,
            segStartCumMeters = cumulativeMeters,
            segLenMeters = segLen,
        )
        val pTo = projectOntoSegment(
            pointLon = toLoc.longitude,
            pointLat = toLoc.latitude,
            aLon = aLon,
            aLat = aLat,
            bLon = bLon,
            bLat = bLat,
            segmentIndex = i,
            segStartCumMeters = cumulativeMeters,
            segLenMeters = segLen,
        )

        val toKey = pTo.distanceMeters + (pTo.alongPolylineMeters * CLIP_ARC_LENGTH_WEIGHT)

        // Same-segment forward slice (`from` projects at or before `to` on segment i).
        if (pFrom.t <= pTo.t) {
            val fromKey = pFrom.distanceMeters - (pFrom.alongPolylineMeters * CLIP_ARC_LENGTH_WEIGHT)
            val score   = fromKey + toKey
            if (score < bestScore) {
                bestScore   = score
                resultStart = pFrom
                resultEnd   = pTo
            }
        }

        // Cross-segment forward slice (`bestStartSoFar` on an earlier segment -> `pTo` on segment i).
        val earlierStart = bestStartSoFar
        if (earlierStart != null) {
            val score = bestStartKey + toKey
            if (score < bestScore) {
                bestScore   = score
                resultStart = earlierStart
                resultEnd   = pTo
            }
        }

        val candidateStartKey = pFrom.distanceMeters - (pFrom.alongPolylineMeters * CLIP_ARC_LENGTH_WEIGHT)
        if ((bestStartSoFar == null) || (candidateStartKey < bestStartKey)) {
            bestStartSoFar = pFrom
            bestStartKey   = candidateStartKey
        }

        cumulativeMeters += segLen
    }

    val start = resultStart ?: return emptyList()
    val end   = resultEnd ?: return emptyList()

    if ((start.distanceMeters > MAX_CLIP_MATCH_METERS) || (end.distanceMeters > MAX_CLIP_MATCH_METERS)) {
        return emptyList()
    }

    val sliced  = ArrayList<Pair<Double, Double>>((end.segmentIndex - start.segmentIndex) + 3)
    val startPt = start.lon to start.lat
    val endPt   = end.lon to end.lat

    sliced.add(startPt)
    for (k in (start.segmentIndex + 1)..end.segmentIndex) {
        val vertex = coords[k]
        val prev   = sliced.last()
        if (distanceMeters(prev.first, prev.second, vertex.first, vertex.second) >= MIN_DEDUP_VERTEX_METERS) {
            sliced.add(vertex)
        }
    }
    val lastPt = sliced.last()
    if (distanceMeters(lastPt.first, lastPt.second, endPt.first, endPt.second) >= MIN_DEDUP_VERTEX_METERS) {
        sliced.add(endPt)
    }

    return if (sliced.size >= 2) sliced else listOf(startPt, endPt)
}

private fun projectOntoSegment(
    pointLon: Double,
    pointLat: Double,
    aLon: Double,
    aLat: Double,
    bLon: Double,
    bLat: Double,
    segmentIndex: Int,
    segStartCumMeters: Double,
    segLenMeters: Double,
): SegmentProjection {
    val dx    = (bLon - aLon) * METERS_PER_DEG_LON_BOG
    val dy    = (bLat - aLat) * METERS_PER_DEG_LAT
    val lenSq = (dx * dx) + (dy * dy)
    val t     = if (lenSq <= 1e-9) {
        0.0
    } else {
        val px = (pointLon - aLon) * METERS_PER_DEG_LON_BOG
        val py = (pointLat - aLat) * METERS_PER_DEG_LAT
        (((px * dx) + (py * dy)) / lenSq).coerceIn(0.0, 1.0)
    }
    val projLon = aLon + ((bLon - aLon) * t)
    val projLat = aLat + ((bLat - aLat) * t)
    val dist    = distanceMeters(pointLon, pointLat, projLon, projLat)

    return SegmentProjection(
        segmentIndex = segmentIndex,
        t = t,
        lon = projLon,
        lat = projLat,
        distanceMeters = dist,
        alongPolylineMeters = segStartCumMeters + (segLenMeters * t),
    )
}

@Serializable
private data class CompactGtfsIndexDto(
    val version: String = "",
    val holidays: List<String> = emptyList(),
    val routes: List<CompactGtfsRouteDto> = emptyList(),
    val aliases: List<CompactGtfsAliasDto> = emptyList(),
)

@Serializable
internal data class CompactGtfsAliasDto(
    val id: String,
    @SerialName("s") val shortName: String,
    @SerialName("n") val longName: String = "",
    @SerialName("a") val agencyId: Int = 3,
)

@Serializable
internal data class CompactGtfsRouteDto(
    val id: String,
    @SerialName("s") val shortName: String,
    @SerialName("n") val longName: String = "",
    @SerialName("a") val agencyId: Int = 3,
    @SerialName("c") val colorHex: String = "#1976D2",
    @SerialName("p") val stops: List<String> = emptyList(),
    @SerialName("g") val polyline: String = "",
    @SerialName("h") val schedule: Map<String, List<Int>> = emptyMap(),
    @SerialName("hs") val splitSchedule: Map<String, List<Int>> = emptyMap(),
)
