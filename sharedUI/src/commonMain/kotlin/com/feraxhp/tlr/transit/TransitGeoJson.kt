package com.feraxhp.tlr.transit

import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.SitpZoneEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity


private const val EMPTY_COLLECTION       = """{"type":"FeatureCollection","features":[]}"""
private const val PORTAL_STATION_TYPE    = 1
private const val MAX_STATION_MATCH_DEG  = 0.0045 // ~500m in Bogotá latitude/longitude degrees
private const val RADIUS_CIRCLE_SEGMENTS = 48
private const val METERS_PER_DEG_LAT     = 111_320.0
private const val METERS_PER_DEG_LON_BOG = 110_950.0

@Immutable
data class TransitGeoJsonBundle(
    val tmOverviewJson: String     = EMPTY_COLLECTION,
    val tmGeometryJson: String     = EMPTY_COLLECTION,
    val tmWagonLabelsJson: String  = EMPTY_COLLECTION,
    val tmZoneBadgesJson: String   = EMPTY_COLLECTION,
    val tmAmenitiesJson: String    = EMPTY_COLLECTION,
    val tmTrunkLinesJson: String   = EMPTY_COLLECTION,
    val sitpStopsJson: String      = EMPTY_COLLECTION,
    val sitpZonesJson: String      = EMPTY_COLLECTION,
    val sitpZoneLabelsJson: String = EMPTY_COLLECTION,
)

/**
 * Lightweight, dynamically rebuilt GeoJSON collections for active route trajectories
 * and highlighted stops (selected stations, transfer intersections, and route stops).
 *
 * Kept separate from [TransitGeoJsonBundle] so tapping a station never re-serializes
 * the full static network of 7,400+ SITP stops and TransMilenio 3D footprints.
 */
@Immutable
data class SelectionGeoJsonBundle(
    val routesJson: String = EMPTY_COLLECTION,
    val stopsJson: String  = EMPTY_COLLECTION,
    val radiusJson: String = EMPTY_COLLECTION,
    val walkJson: String   = EMPTY_COLLECTION,
    val pinsJson: String   = EMPTY_COLLECTION,
)

/**
 * Lightweight geographic point for any TransMilenio station or SITP stop keyed by canonical `stopKey`.
 */
@Immutable
data class StopLocation(
    val stopKey: String,
    val name: String,
    val longitude: Double,
    val latitude: Double,
    val isTm: Boolean,
)

/**
 * Serializes cached Room transit entities into compact GeoJSON feature collections
 * ready to feed directly into MapLibre `GeoJsonData.JsonString`.
 *
 * Every TransMilenio station dot, architectural polygon, wagon letter, zone badge, and
 * amenity badge shares a unified `stationKey` property so future tap interactions can
 * highlight an entire station at once.
 */
object TransitGeoJson {
    fun buildBundle(
        stations: List<TmStationEntity>,
        wagons: List<TmWagonEntity>,
        trunkLines: List<TmTrunkLineEntity>,
        sitpStops: List<SitpStopEntity>,
        sitpZones: List<SitpZoneEntity>,
    ): TransitGeoJsonBundle {
        val activeStations       = stations.filter { it.wagonCount > 0 }
        val letterByTrunkId      = trunkLines.associate { it.trunkId to it.letter }
        val stationKeyBySchemaId = linkSchemaIdsToStations(activeStations, wagons)
        val activeSections       = wagons.filter { (it.geometryJson.isNotBlank()) && (it.stationId in stationKeyBySchemaId) }
        val footprintStationKeys = activeSections
            .mapNotNull { stationKeyBySchemaId[it.stationId]?.stationKey }
            .toHashSet()

        return TransitGeoJsonBundle(
            tmOverviewJson     = buildTmOverviewGeoJson(activeStations, footprintStationKeys, letterByTrunkId),
            tmGeometryJson     = buildTmFootprintGeoJson(activeSections, stationKeyBySchemaId),
            tmWagonLabelsJson  = buildTmWagonLabelsGeoJson(activeSections, stationKeyBySchemaId),
            tmZoneBadgesJson   = buildTmZoneBadgesGeoJson(activeStations, letterByTrunkId),
            tmAmenitiesJson    = buildTmAmenitiesGeoJson(activeStations),
            tmTrunkLinesJson   = buildTmTrunkLinesGeoJson(trunkLines),
            sitpStopsJson      = buildSitpStopsGeoJson(sitpStops),
            sitpZonesJson      = buildSitpZonesGeoJson(sitpZones),
            sitpZoneLabelsJson = buildSitpZoneLabelsGeoJson(sitpZones),
        )
    }

    /**
     * Emits one overview dot per active TransMilenio station tagged with its official `zoneLetter`
     * and `hasFootprint` so stations with real polygons dissolve into 3D footprints while stations
     * lacking GIS geometry remain visible as fallback dots.
     */
    private fun buildTmOverviewGeoJson(
        stations: List<TmStationEntity>,
        footprintStationKeys: Set<String>,
        letterByTrunkId: Map<String, String>,
    ): String {
        if (stations.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = stations.size * 180) {
            append("""{"type":"FeatureCollection","features":[""")
            stations.forEachIndexed { index, station ->
                if (index > 0) append(',')
                val key        = station.canonicalKey()
                val zoneLetter = resolveStationZoneLetter(station, letterByTrunkId)
                appendPointFeature(
                    lon = station.longitude,
                    lat = station.latitude,
                ) {
                    appendJsonField("stationKey", key, first = true)
                    appendJsonField("stationNumber", station.stationNumber)
                    appendJsonField("name", station.name)
                    appendJsonField("trunk", station.trunkLine)
                    appendJsonField("zoneLetter", zoneLetter)
                    appendJsonField("isPortal", station.isPortal())
                    appendJsonField("hasFootprint", key in footprintStationKeys)
                }
            }
            append("]}")
        }
    }

    /**
     * Emits real 2D/3D polygon footprints for active TransMilenio stations and portales,
     * tagged with `stationKey`, `category` (`wagon`, `platform`, `building`, `entrance`,
     * `walkway`, `tunnel`), and `heightMeters` (`0.0` for flat underground tunnels).
     */
    private fun buildTmFootprintGeoJson(
        sections: List<TmWagonEntity>,
        stationKeyBySchemaId: Map<Int, LinkedStation>,
    ): String {
        if (sections.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = sections.size * 420) {
            append("""{"type":"FeatureCollection","features":[""")
            sections.forEachIndexed { index, section ->
                if (index > 0) append(',')
                val linked   = stationKeyBySchemaId.getValue(section.stationId)
                val category = footprintCategoryFor(section.sectionCategory)
                val height   = extrusionHeightFor(section.sectionCategory)

                append("""{"type":"Feature","geometry":""")
                append(section.geometryJson)
                append(""","properties":{""")
                appendJsonField("stationKey", linked.stationKey, first = true)
                appendJsonField("stationName", linked.stationName)
                appendJsonField("sectionName", section.wagonName)
                appendJsonField("sectionType", section.sectionCategory)
                appendJsonField("category", category)
                appendJsonField("heightMeters", height)
                appendJsonField("trunk", section.trunkLine)
                append("}}")
            }
            append("]}")
        }
    }

    /**
     * Emits centered letter labels (`A`, `B`, `C`...) for each wagon polygon of regular stations.
     */
    private fun buildTmWagonLabelsGeoJson(
        sections: List<TmWagonEntity>,
        stationKeyBySchemaId: Map<Int, LinkedStation>,
    ): String {
        val labeledWagons = sections.filter { section ->
            val linked = stationKeyBySchemaId[section.stationId] ?: return@filter false
            !linked.isPortal && section.sectionCategory == "wagon" && section.wagonLetter.isNotBlank()
        }
        if (labeledWagons.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = labeledWagons.size * 120) {
            append("""{"type":"FeatureCollection","features":[""")
            labeledWagons.forEachIndexed { index, wagon ->
                if (index > 0) append(',')
                val linked = stationKeyBySchemaId.getValue(wagon.stationId)
                appendPointFeature(
                    lon = wagon.longitude,
                    lat = wagon.latitude,
                ) {
                    appendJsonField("stationKey", linked.stationKey, first = true)
                    appendJsonField("stationName", linked.stationName)
                    appendJsonField("label", wagon.wagonLetter)
                }
            }
            append("]}")
        }
    }

    /**
     * Emits one compact trunk-zone badge anchor per active station (`A`..`M`) for close zoom levels.
     */
    private fun buildTmZoneBadgesGeoJson(
        stations: List<TmStationEntity>,
        letterByTrunkId: Map<String, String>,
    ): String {
        if (stations.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = stations.size * 120) {
            append("""{"type":"FeatureCollection","features":[""")
            var count = 0
            stations.forEach { station ->
                val zoneLetter = resolveStationZoneLetter(station, letterByTrunkId)
                if (zoneLetter.isBlank()) return@forEach

                if (count++ > 0) append(',')
                appendPointFeature(lon = station.longitude, lat = station.latitude) {
                    appendJsonField("stationKey", station.canonicalKey(), first = true)
                    appendJsonField("zoneLetter", zoneLetter)
                }
            }
            append("]}")
        }
    }

    /**
     * Emits Bike Parking (`bike`) and Wi-Fi (`wifi`) badge anchor points for active stations.
     *
     * Tags `slot` (`"center"`, `"left"`, `"right"`) so stations offering both amenities display
     * their icons cleanly side-by-side without colliding.
     */
    private fun buildTmAmenitiesGeoJson(stations: List<TmStationEntity>): String {
        val stationsWithAmenities = stations.filter { it.hasBikeParking || it.hasWifi }
        if (stationsWithAmenities.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = stationsWithAmenities.size * 180) {
            append("""{"type":"FeatureCollection","features":[""")
            var count = 0

            stationsWithAmenities.forEach { station ->
                val hasBoth = station.hasBikeParking && station.hasWifi
                val key     = station.canonicalKey()

                if (station.hasBikeParking) {
                    if (count++ > 0) append(',')
                    appendPointFeature(lon = station.longitude, lat = station.latitude) {
                        appendJsonField("stationKey", key, first = true)
                        appendJsonField("amenity", "bike")
                        appendJsonField("slot", if (hasBoth) "left" else "center")
                    }
                }

                if (station.hasWifi) {
                    if (count++ > 0) append(',')
                    appendPointFeature(lon = station.longitude, lat = station.latitude) {
                        appendJsonField("stationKey", key, first = true)
                        appendJsonField("amenity", "wifi")
                        appendJsonField("slot", if (hasBoth) "right" else "center")
                    }
                }
            }

            append("]}")
        }
    }

    /**
     * Emits the official TransMilenio trunk corridor polylines tagged with `zoneLetter` (`A`..`M`).
     */
    private fun buildTmTrunkLinesGeoJson(trunkLines: List<TmTrunkLineEntity>): String {
        val validLines = trunkLines.filter { it.geometryJson.isNotBlank() && it.letter.isNotBlank() }
        if (validLines.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = validLines.size * 1024) {
            append("""{"type":"FeatureCollection","features":[""")
            validLines.forEachIndexed { index, line ->
                if (index > 0) append(',')
                append("""{"type":"Feature","geometry":""")
                append(line.geometryJson)
                append(""","properties":{""")
                appendJsonField("trunkId", line.trunkId, first = true)
                appendJsonField("name", line.name)
                appendJsonField("zoneLetter", line.letter)
                appendJsonField("lineType", line.lineType)
                append("}}")
            }
            append("]}")
        }
    }

    private fun buildSitpStopsGeoJson(stops: List<SitpStopEntity>): String {
        if (stops.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = stops.size * 110) {
            append("""{"type":"FeatureCollection","features":[""")
            stops.forEachIndexed { index, stop ->
                if (index > 0) append(',')
                appendPointFeature(
                    lon = stop.longitude,
                    lat = stop.latitude,
                ) {
                    appendJsonField("id", stop.objectId, first = true)
                    appendJsonField("stopKey", sitpStopKey(stop.cenefa))
                    appendJsonField("cenefa", stop.cenefa)
                    appendJsonField("name", stop.name)
                }
            }
            append("]}")
        }
    }

    /**
     * Emits the 9 official SITP zone polygons tagged with `zoneLetter`, `name`, and `zoneTitle`.
     */
    private fun buildSitpZonesGeoJson(zones: List<SitpZoneEntity>): String {
        val validZones = zones.filter { it.geometryJson.isNotBlank() && it.letter.isNotBlank() }
        if (validZones.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = validZones.size * 2048) {
            append("""{"type":"FeatureCollection","features":[""")
            validZones.forEachIndexed { index, zone ->
                if (index > 0) append(',')
                append("""{"type":"Feature","geometry":""")
                append(zone.geometryJson)
                append(""","properties":{""")
                appendJsonField("zoneLetter", zone.letter, first = true)
                appendJsonField("name", zone.name)
                appendJsonField("zoneTitle", zone.zoneTitle)
                appendJsonField("colorHex", zone.colorHex)
                append("}}")
            }
            append("]}")
        }
    }

    /**
     * Emits centered label points for each of the 9 official SITP zones (`B · Usaquén`, etc.).
     */
    private fun buildSitpZoneLabelsGeoJson(zones: List<SitpZoneEntity>): String {
        val validZones = zones.filter { it.letter.isNotBlank() }
        if (validZones.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = validZones.size * 140) {
            append("""{"type":"FeatureCollection","features":[""")
            validZones.forEachIndexed { index, zone ->
                if (index > 0) append(',')
                val displayName = zone.zoneTitle.ifBlank { zone.name }
                appendPointFeature(lon = zone.centerLon, lat = zone.centerLat) {
                    appendJsonField("zoneLetter", zone.letter, first = true)
                    appendJsonField("label", "${zone.letter} · $displayName")
                }
            }
            append("]}")
        }
    }

    /**
     * Maps each ArcGIS schema `idestacion` to its matching active [TmStationEntity] using exact
     * normalized name first, then falling back to spatial proximity (~500m).
     */
    private fun linkSchemaIdsToStations(
        stations: List<TmStationEntity>,
        sections: List<TmWagonEntity>,
    ): Map<Int, LinkedStation> {
        if (stations.isEmpty() || sections.isEmpty()) return emptyMap()

        val stationByNormalizedName = stations.associateBy { it.name.normalizedKey() }
        val result = HashMap<Int, LinkedStation>()

        sections.groupBy { it.stationId }.forEach { (schemaStationId, group) ->
            val sampleName       = group.first().stationName
            val normalizedSample = sampleName.normalizedKey()

            val matchedStation = stationByNormalizedName[normalizedSample]
                ?: findNearestStation(
                    stations = stations,
                    avgLon = group.map { it.longitude }.average(),
                    avgLat = group.map { it.latitude }.average(),
                )
                ?: return@forEach

            result[schemaStationId] = LinkedStation(
                stationKey = matchedStation.canonicalKey(),
                stationName = matchedStation.name,
                isPortal = matchedStation.isPortal(),
            )
        }

        return result
    }

    private fun findNearestStation(
        stations: List<TmStationEntity>,
        avgLon: Double,
        avgLat: Double,
    ): TmStationEntity? {
        var best: TmStationEntity? = null
        var bestDist = MAX_STATION_MATCH_DEG

        for (station in stations) {
            val dist = hypot(station.longitude - avgLon, station.latitude - avgLat)
            if (dist < bestDist) {
                bestDist = dist
                best = station
            }
        }
        return best
    }

    /**
     * Serializes the currently active route segments (clipped strictly between origin/transfer/
     * destination stops when applicable), highlighted stops, and optional SITP destination
     * walking-radius circle into compact GeoJSON collections for MapLibre selection overlays.
     */
    fun buildSelectionBundle(
        activeSegments: List<ActiveRouteSegment>,
        selectedStopKeys: Set<String>,
        transferStopKeys: Set<String>,
        routeStopKeys: Set<String>,
        stopLocations: Map<String, StopLocation>,
        originRadiusCenter: PointAnchor? = null,
        originRadiusMeters: Int = 0,
        destinationRadiusCenter: StopLocation? = null,
        destinationRadiusMeters: Int = 0,
        destinationPin: PointAnchor? = null,
        walkingConnectors: List<WalkingConnector> = emptyList(),
    ): SelectionGeoJsonBundle {
        val hasOriginRadius = (originRadiusCenter != null) && (originRadiusMeters > 0)
        val hasDestRadius   = ((destinationRadiusCenter != null) || (destinationPin != null)) &&
            (destinationRadiusMeters > 0)
        val hasPins         = (originRadiusCenter != null) || (destinationPin != null)
        val hasWalk         = walkingConnectors.isNotEmpty()

        if (activeSegments.isEmpty() &&
            selectedStopKeys.isEmpty() &&
            transferStopKeys.isEmpty() &&
            !hasOriginRadius &&
            !hasDestRadius &&
            !hasPins &&
            !hasWalk
        ) {
            return SelectionGeoJsonBundle()
        }

        val destLon = destinationPin?.longitude ?: destinationRadiusCenter?.longitude
        val destLat = destinationPin?.latitude ?: destinationRadiusCenter?.latitude

        return SelectionGeoJsonBundle(
            routesJson = buildSelectedRoutesGeoJson(activeSegments, stopLocations),
            stopsJson  = buildHighlightedStopsGeoJson(
                selectedStopKeys = selectedStopKeys,
                transferStopKeys = transferStopKeys,
                routeStopKeys = routeStopKeys,
                stopLocations = stopLocations,
            ),
            radiusJson = if (hasOriginRadius || hasDestRadius) {
                buildRadiusCirclesGeoJson(
                    originLon = if (hasOriginRadius) originRadiusCenter.longitude else null,
                    originLat = if (hasOriginRadius) originRadiusCenter.latitude else null,
                    originRadiusMeters = originRadiusMeters,
                    destLon = if (hasDestRadius) destLon else null,
                    destLat = if (hasDestRadius) destLat else null,
                    destRadiusMeters = destinationRadiusMeters,
                )
            } else {
                EMPTY_COLLECTION
            },
            walkJson = if (hasWalk) {
                buildWalkingConnectorsGeoJson(walkingConnectors)
            } else {
                EMPTY_COLLECTION
            },
            pinsJson = if (hasPins) {
                buildPointPinsGeoJson(
                    origin = originRadiusCenter,
                    destination = destinationPin,
                )
            } else {
                EMPTY_COLLECTION
            },
        )
    }

    private fun buildRadiusCirclesGeoJson(
        originLon: Double?,
        originLat: Double?,
        originRadiusMeters: Int,
        destLon: Double?,
        destLat: Double?,
        destRadiusMeters: Int,
    ): String {
        return buildString(capacity = RADIUS_CIRCLE_SEGMENTS * 56 + 240) {
            append("""{"type":"FeatureCollection","features":[""")
            var hasOrigin = false
            if ((originLon != null) && (originLat != null) && (originRadiusMeters > 0)) {
                hasOrigin = true
                appendRadiusCircleFeature(
                    centerLon = originLon,
                    centerLat = originLat,
                    radiusMeters = originRadiusMeters,
                    role = "origin",
                )
            }
            if ((destLon != null) && (destLat != null) && (destRadiusMeters > 0)) {
                if (hasOrigin) append(',')
                appendRadiusCircleFeature(
                    centerLon = destLon,
                    centerLat = destLat,
                    radiusMeters = destRadiusMeters,
                    role = "destination",
                )
            }
            append("]}")
        }
    }

    private fun StringBuilder.appendRadiusCircleFeature(
        centerLon: Double,
        centerLat: Double,
        radiusMeters: Int,
        role: String,
    ) {
        val dLat = radiusMeters / METERS_PER_DEG_LAT
        val dLon = radiusMeters / METERS_PER_DEG_LON_BOG
        append("""{"type":"Feature","geometry":{"type":"Polygon","coordinates":[[""")
        for (i in 0..RADIUS_CIRCLE_SEGMENTS) {
            if (i > 0) append(',')
            val angle = (2.0 * PI * (i % RADIUS_CIRCLE_SEGMENTS)) / RADIUS_CIRCLE_SEGMENTS
            val lon   = centerLon + (cos(angle) * dLon)
            val lat   = centerLat + (sin(angle) * dLat)
            append('[').append(lon).append(',').append(lat).append(']')
        }
        append("""]]},"properties":{""")
        appendJsonField("role", role, first = true)
        appendJsonField("radiusMeters", radiusMeters)
        append("}}")
    }

    private fun buildWalkingConnectorsGeoJson(
        connectors: List<WalkingConnector>,
    ): String {
        if (connectors.isEmpty()) return EMPTY_COLLECTION
        return buildString(capacity = connectors.size * 140 + 48) {
            append("""{"type":"FeatureCollection","features":[""")
            connectors.forEachIndexed { idx, walk ->
                if (idx > 0) append(',')
                append("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[[""")
                append(walk.fromLon).append(',').append(walk.fromLat)
                append("],[").append(walk.toLon).append(',').append(walk.toLat)
                append("""]},"properties":{""")
                appendJsonField("role", if (walk.isOriginWalk) "origin" else "destination", first = true)
                append("}}")
            }
            append("]}")
        }
    }

    private fun buildPointPinsGeoJson(
        origin: PointAnchor?,
        destination: PointAnchor?,
    ): String {
        return buildString(capacity = 320) {
            append("""{"type":"FeatureCollection","features":[""")
            var count = 0
            if (origin != null) {
                if (count++ > 0) append(',')
                appendPointFeature(lon = origin.longitude, lat = origin.latitude) {
                    appendJsonField("role", "origin", first = true)
                    appendJsonField("badge", "A")
                    appendJsonField("label", origin.label)
                }
            }
            if (destination != null) {
                if (count++ > 0) append(',')
                appendPointFeature(lon = destination.longitude, lat = destination.latitude) {
                    appendJsonField("role", "destination", first = true)
                    appendJsonField("badge", "B")
                    appendJsonField("label", destination.label)
                }
            }
            append("]}")
        }
    }

    private fun buildSelectedRoutesGeoJson(
        activeSegments: List<ActiveRouteSegment>,
        stopLocations: Map<String, StopLocation>,
    ): String {
        if (activeSegments.isEmpty()) return EMPTY_COLLECTION

        // Draw secondary segments first and primary/direct segments last so primary paths stay on top.
        val ordered = activeSegments.sortedBy { if (it.isPrimary) 1 else 0 }

        return buildString(capacity = ordered.size * 1024) {
            append("""{"type":"FeatureCollection","features":[""")
            var count = 0
            ordered.forEach { segment ->
                val route     = segment.route
                val rawCoords = decodePolyline(route.encodedPolyline)
                val coords    = if (segment.fromStopKey != null && segment.toStopKey != null) {
                    clipSegmentPolyline(
                        rawCoords = rawCoords,
                        fromStopKey = segment.fromStopKey,
                        toStopKey = segment.toStopKey,
                        stopKeys = segment.stopKeys,
                        stopLocations = stopLocations,
                        routeStops = route.stops,
                    ).ifEmpty {
                        segment.stopKeys.mapNotNull { key ->
                            resolveStopLocation(key, stopLocations)?.let { it.longitude to it.latitude }
                        }
                    }
                } else {
                    rawCoords.ifEmpty {
                        segment.stopKeys.mapNotNull { key ->
                            resolveStopLocation(key, stopLocations)?.let { it.longitude to it.latitude }
                        }
                    }
                }
                if (coords.size < 2) return@forEach

                if (count++ > 0) append(',')
                append("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[""")
                coords.forEachIndexed { i, (lon, lat) ->
                    if (i > 0) append(',')
                    append('[').append(lon).append(',').append(lat).append(']')
                }
                append("""]},"properties":{""")
                appendJsonField("routeId", route.id, first = true)
                appendJsonField("shortName", route.shortName)
                appendJsonField("colorHex", route.colorHex)
                appendJsonField("isDirect", segment.isPrimary)
                append("}}")
            }
            append("]}")
        }
    }

    private fun buildHighlightedStopsGeoJson(
        selectedStopKeys: Set<String>,
        transferStopKeys: Set<String>,
        routeStopKeys: Set<String>,
        stopLocations: Map<String, StopLocation>,
    ): String {
        val allKeys = LinkedHashSet<String>(
            routeStopKeys.size + transferStopKeys.size + selectedStopKeys.size,
        )
        allKeys.addAll(routeStopKeys)
        allKeys.addAll(transferStopKeys)
        allKeys.addAll(selectedStopKeys)
        if (allKeys.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = allKeys.size * 140) {
            append("""{"type":"FeatureCollection","features":[""")
            var count = 0
            allKeys.forEach { key ->
                val location = resolveStopLocation(key, stopLocations) ?: return@forEach
                val role = when (key) {
                    in selectedStopKeys -> "selected"
                    in transferStopKeys -> "transfer"
                    else                -> "route_stop"
                }

                if (count++ > 0) append(',')
                appendPointFeature(lon = location.longitude, lat = location.latitude) {
                    appendJsonField("stopKey", location.stopKey, first = true)
                    appendJsonField("role", role)
                    appendJsonField("name", location.name)
                    appendJsonField("isTm", location.isTm)
                }
            }
            append("]}")
        }
    }
}

private data class LinkedStation(
    val stationKey: String,
    val stationName: String,
    val isPortal: Boolean,
)

internal fun resolveStationZoneLetter(
    station: TmStationEntity,
    letterByTrunkId: Map<String, String>,
): String {
    letterByTrunkId[station.trunkId]?.takeIf { it.isNotBlank() }?.let { return it }

    return when (station.trunkLine.lowercase()) {
        "autonorte"              -> "B"
        "suba"                   -> "C"
        "calle 80"               -> "D"
        "calle 6"                -> "E"
        "americas", "tz022"      -> "F"
        "soacha"                 -> "G"
        "tunal"                  -> "H"
        "eje ambiental"          -> "J"
        "calle 26"               -> "K"
        "cr 7-10"                -> if (station.stationNumber == "10009") "M" else "L"
        "caracas"                -> if (station.latitude >= 4.596) "A" else "H"
        "nqs"                    -> if (station.latitude >= 4.598) "E" else "G"
        else                     -> ""
    }
}

private fun footprintCategoryFor(sectionCategory: String): String = when (sectionCategory) {
    "wagon", "platform", "building", "entrance", "walkway", "tunnel" -> sectionCategory
    else                                                             -> "walkway"
}

private fun extrusionHeightFor(sectionCategory: String): Double = when (sectionCategory) {
    "building" -> 6.5
    "platform" -> 4.8
    "wagon"    -> 4.2
    "entrance" -> 3.6
    "walkway"  -> 2.2
    "tunnel"   -> 0.0
    else       -> 2.2
}

internal fun TmStationEntity.canonicalKey(): String {
    return tmStopKey(stationNumber = stationNumber, fallbackObjectId = objectId)
}

private fun TmStationEntity.isPortal(): Boolean {
    return stationType == PORTAL_STATION_TYPE || name.startsWith("Portal", ignoreCase = true)
}

private inline fun StringBuilder.appendPointFeature(
    lon: Double,
    lat: Double,
    properties: StringBuilder.() -> Unit,
) {
    append("""{"type":"Feature","geometry":{"type":"Point","coordinates":[""")
    append(lon)
    append(',')
    append(lat)
    append("""]},"properties":{""")
    properties()
    append("}}")
}

private fun StringBuilder.appendJsonField(key: String, value: Int, first: Boolean = false) {
    if (!first) append(',')
    append('"').append(key).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(key: String, value: Double, first: Boolean = false) {
    if (!first) append(',')
    append('"').append(key).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(key: String, value: Boolean, first: Boolean = false) {
    if (!first) append(',')
    append('"').append(key).append("\":").append(value)
}

private fun StringBuilder.appendJsonField(key: String, value: String, first: Boolean = false) {
    if (!first) append(',')
    append('"').append(key).append("\":\"")
    appendEscaped(value)
    append('"')
}

private fun StringBuilder.appendEscaped(value: String) {
    for (ch in value) {
        when (ch) {
            '"'  -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
}

private fun String.normalizedKey(): String {
    return lowercase()
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')
        .replace('ñ', 'n')
        .replace(Regex("[^a-z0-9]"), "")
}
