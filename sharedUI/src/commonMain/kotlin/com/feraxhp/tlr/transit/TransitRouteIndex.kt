package com.feraxhp.tlr.transit

import kotlin.math.hypot

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import androidx.compose.runtime.Immutable

import tlr.sharedui.generated.resources.Res


private const val GTFS_INDEX_RESOURCE_PATH = "files/transit_gtfs_index.json"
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
 * Immutable transit route indexed from official TransMilenio GTFS static data.
 *
 * Preserves every underlying GTFS `route_id` in [gtfsRouteIds] so future GTFS-Realtime live
 * vehicle feeds can bind bus positions directly to active routes.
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
) {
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

    fun routesAt(stopKey: String): List<TransitRoute> = routesByStopKey[stopKey].orEmpty()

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
 * Loads and indexes the bundled official TransMilenio GTFS route snapshot (`transit_gtfs_index.json`).
 */
suspend fun loadBundledTransitRouteIndex(): TransitRouteIndex {
    val rawBytes   = Res.readBytes(GTFS_INDEX_RESOURCE_PATH)
    val payload    = gtfsJson.decodeFromString<CompactGtfsIndexDto>(rawBytes.decodeToString())
    val mergedList = mergeScheduleVariants(payload.routes)
    return TransitRouteIndex(
        version = payload.version,
        routes = mergedList,
    )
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

private const val HALF_LOOP_SUBSET_THRESHOLD  = 0.70
private const val SHORT_TURN_SUBSET_THRESHOLD = 0.85

/**
 * Merges weekday/weekend and Sunday `"Ciclovía"` schedule variants that share the same
 * agency, route code, and base destination name, then absorbs legacy half-loop / short-turn
 * pull-in variants into their active round-trip (`||`) parent route while preserving EVERY
 * underlying GTFS `route_id` for GTFS-Realtime live vehicle matching.
 */
private fun mergeScheduleVariants(dtos: List<CompactGtfsRouteDto>): List<TransitRoute> {
    if (dtos.isEmpty()) return emptyList()

    val grouped = LinkedHashMap<VariantKey, MutableList<CompactGtfsRouteDto>>(dtos.size)
    dtos.forEach { dto ->
        val key = VariantKey(
            agencyId = dto.agencyId,
            shortName = dto.shortName.trim().uppercase(),
            longName = normalizeVariantLongName(dto.longName),
        )
        grouped.getOrPut(key) { ArrayList(2) }.add(dto)
    }

    val exactMerged = grouped.values.map { variants ->
        val regularVariants = variants.filterNot { isCicloviaVariant(it.longName) }
        val primaryPool     = regularVariants.ifEmpty { variants }
        val primary         = primaryPool.maxBy { it.stops.size }
        val gtfsIds         = variants.mapTo(LinkedHashSet(variants.size)) { it.id }

        val parsedStops = primary.stops.mapNotNull(::parseStopToken)
        val stopKeySet  = HashSet<String>(parsedStops.size * 2)
        val wagonByStop = HashMap<String, String>()

        parsedStops.forEach { stop ->
            stopKeySet.add(stop.stopKey)
            if (stop.wagonHint != null) {
                wagonByStop[stop.stopKey] = stop.wagonHint
            }
        }

        // Fill in extra wagon hints from secondary schedule variants without altering stop order.
        variants.forEach { variant ->
            if (variant === primary) return@forEach
            variant.stops.forEach { token ->
                val parsed = parseStopToken(token) ?: return@forEach
                if (parsed.wagonHint != null && parsed.stopKey in stopKeySet && parsed.stopKey !in wagonByStop) {
                    wagonByStop[parsed.stopKey] = parsed.wagonHint
                }
            }
        }

        TransitRoute(
            id = primary.id,
            gtfsRouteIds = gtfsIds,
            shortName = primary.shortName.trim(),
            longName = primary.longName.trim(),
            agency = TransitAgency.fromId(primary.agencyId),
            colorHex = primary.colorHex.ifBlank { "#1976D2" },
            stops = parsedStops,
            encodedPolyline = primary.polyline,
            stopKeySet = stopKeySet,
            wagonByStopKey = wagonByStop,
        )
    }

    return absorbSubsumedLoopVariants(exactMerged).sortedWith(TransitRouteIndex.ROUTE_COMPARATOR)
}

/**
 * Deduplicates legacy one-way half-loop routes (e.g. `16-7 Portal Eldorado`, `16-7 La Estancia`)
 * and short-turn `||` pull-in variants into their full round-trip (`||`) parent route within
 * the same `(agency, shortName)` pair, retaining all absorbed `gtfsRouteIds` so live buses
 * always appear regardless of which GTFS variant ID TransMilenio emits.
 */
internal fun absorbSubsumedLoopVariants(routes: List<TransitRoute>): List<TransitRoute> {
    if (routes.size < 2) return routes

    val byAgencyAndCode = LinkedHashMap<Pair<TransitAgency, String>, MutableList<TransitRoute>>(routes.size)
    routes.forEach { route ->
        val key = route.agency to route.shortName.trim().uppercase()
        byAgencyAndCode.getOrPut(key) { ArrayList(2) }.add(route)
    }

    val result = ArrayList<TransitRoute>(routes.size)

    byAgencyAndCode.values.forEach { group ->
        if (group.size == 1) {
            result.add(group.first())
            return@forEach
        }

        val pipeRoutes = group
            .filter { "||" in it.longName }
            .sortedWith(
                compareBy<TransitRoute>(
                    { isSpecialScheduleVariant(it.longName) },
                    { -it.stops.size },
                    { it.id },
                ),
            )
            .toMutableList()
        val nonPipeRoutes = group.filter { "||" !in it.longName }

        if (pipeRoutes.isEmpty()) {
            result.addAll(group)
            return@forEach
        }

        // 1. Absorb short-turn / pull-in `||` variants into longer `||` parent routes sharing an endpoint.
        val survivingPipes = ArrayList<TransitRoute>(pipeRoutes.size)
        pipeRoutes.forEach { candidate ->
            val parentIdx = survivingPipes.indexOfFirst { parent ->
                (parent.stops.size >= candidate.stops.size) &&
                    (stopOverlapRatio(candidate, parent) >= SHORT_TURN_SUBSET_THRESHOLD) &&
                    sharesPipeEndpoint(candidate.longName, parent.longName)
            }
            if (parentIdx >= 0) {
                survivingPipes[parentIdx] = mergeChildIntoParent(survivingPipes[parentIdx], candidate)
            } else {
                survivingPipes.add(candidate)
            }
        }

        // 2. Absorb non-`||` half-loop routes whose stops are covered by a strictly longer `||` route.
        val survivingNonPipes = ArrayList<TransitRoute>(nonPipeRoutes.size)
        nonPipeRoutes.forEach { child ->
            var bestIdx     = -1
            var bestOverlap = 0.0
            survivingPipes.forEachIndexed { idx, parent ->
                if (parent.stops.size <= child.stops.size) return@forEachIndexed
                val overlap = stopOverlapRatio(child, parent)
                if ((overlap >= HALF_LOOP_SUBSET_THRESHOLD) && (overlap > bestOverlap)) {
                    bestOverlap = overlap
                    bestIdx     = idx
                }
            }
            if (bestIdx >= 0) {
                survivingPipes[bestIdx] = mergeChildIntoParent(survivingPipes[bestIdx], child)
            } else {
                survivingNonPipes.add(child)
            }
        }

        result.addAll(survivingPipes)
        result.addAll(survivingNonPipes)
    }

    return result
}

private fun mergeChildIntoParent(
    parent: TransitRoute,
    child: TransitRoute,
): TransitRoute {
    val mergedIds = LinkedHashSet<String>(parent.gtfsRouteIds.size + child.gtfsRouteIds.size).apply {
        addAll(parent.gtfsRouteIds)
        addAll(child.gtfsRouteIds)
    }
    val mergedWagons = if (child.wagonByStopKey.isEmpty()) {
        parent.wagonByStopKey
    } else {
        HashMap(parent.wagonByStopKey).apply {
            child.wagonByStopKey.forEach { (stopKey, hint) ->
                if ((stopKey in parent.stopKeySet) && (stopKey !in this)) {
                    put(stopKey, hint)
                }
            }
        }
    }
    return parent.copy(
        gtfsRouteIds = mergedIds,
        wagonByStopKey = mergedWagons,
    )
}

private fun stopOverlapRatio(
    child: TransitRoute,
    parent: TransitRoute,
): Double {
    if (child.stopKeySet.isEmpty()) return 0.0
    var shared = 0
    child.stopKeySet.forEach { stopKey ->
        if (stopKey in parent.stopKeySet) shared++
    }
    return shared.toDouble() / child.stopKeySet.size.toDouble()
}

private fun sharesPipeEndpoint(
    longNameA: String,
    longNameB: String,
): Boolean {
    val partsA = longNameA.split("||").map(::normalizeEndpointToken).filter { it.isNotEmpty() }
    val partsB = longNameB.split("||").map(::normalizeEndpointToken).filter { it.isNotEmpty() }
    if (partsA.isEmpty() || partsB.isEmpty()) return false
    return partsA.any { a ->
        partsB.any { b -> (a == b) || a.contains(b) || b.contains(a) }
    }
}

private fun normalizeEndpointToken(raw: String): String {
    return foldVariantText(raw)
        .removePrefix("estacion ")
        .removePrefix("est. ")
        .removePrefix("portal ")
        .removeSuffix(" extension")
        .removeSuffix(" festivo")
        .removeSuffix(" am")
        .removeSuffix(" pm")
        .trim()
}

private fun isSpecialScheduleVariant(longName: String): Boolean {
    val folded = foldVariantText(longName)
    return folded.contains("ciclovia") ||
        folded.contains("festivo") ||
        folded.contains("extension")
}

internal fun isCicloviaVariant(longName: String): Boolean {
    val folded = foldVariantText(longName)
    return folded.endsWith("ciclovia")
}

internal fun normalizeVariantLongName(longName: String): String {
    return foldVariantText(longName)
        .removeSuffix("ciclovia")
        .trim()
}

/**
 * Folds case, strips Unicode combining diacritical marks (NFD vs NFC safety, e.g.
 * `"Estacio\u0301n"` == `"Estación"`), normalizes Spanish accents, and collapses whitespace.
 */
private fun foldVariantText(input: String): String {
    if (input.isEmpty()) return ""
    val sb        = StringBuilder(input.length)
    var prevSpace = true
    for (ch in input) {
        if (ch in '\u0300'..'\u036F') continue
        val folded = when (ch.lowercaseChar()) {
            'á', 'à', 'ä', 'â' -> 'a'
            'é', 'è', 'ë', 'ê' -> 'e'
            'í', 'ì', 'ï', 'î' -> 'i'
            'ó', 'ò', 'ö', 'ô' -> 'o'
            'ú', 'ù', 'ü', 'û' -> 'u'
            'ñ'                -> 'n'
            else               -> ch.lowercaseChar()
        }
        if (folded.isWhitespace()) {
            if (!prevSpace) {
                sb.append(' ')
                prevSpace = true
            }
        } else {
            sb.append(folded)
            prevSpace = false
        }
    }
    val len = sb.length
    if ((len > 0) && (sb[len - 1] == ' ')) {
        sb.setLength(len - 1)
    }
    return sb.toString()
}

private fun parseStopToken(token: String): TransitRouteStop? {
    val sep = token.indexOf('|')
    return if (sep < 0) {
        val key = token.trim()
        if (key.isEmpty()) null else TransitRouteStop(stopKey = key, wagonHint = null)
    } else {
        val key  = token.substring(0, sep).trim()
        val hint = cleanWagonHint(token.substring(sep + 1))
        if (key.isEmpty()) null else TransitRouteStop(stopKey = key, wagonHint = hint)
    }
}

private fun cleanWagonHint(raw: String): String? {
    val cleaned = raw
        .trim()
        .removeSuffix("-nw")
        .removeSuffix("-ne")
        .removeSuffix("-sw")
        .removeSuffix("-se")
        .replace(Regex("\\s*-\\s*"), " - ")
        .trim()
    return cleaned.ifEmpty { null }
}

private data class VariantKey(
    val agencyId: Int,
    val shortName: String,
    val longName: String,
)

@Serializable
private data class CompactGtfsIndexDto(
    val version: String = "",
    val routes: List<CompactGtfsRouteDto> = emptyList(),
)

@Serializable
private data class CompactGtfsRouteDto(
    val id: String,
    @SerialName("s") val shortName: String,
    @SerialName("n") val longName: String = "",
    @SerialName("a") val agencyId: Int = 3,
    @SerialName("c") val colorHex: String = "#1976D2",
    @SerialName("p") val stops: List<String> = emptyList(),
    @SerialName("g") val polyline: String = "",
)
