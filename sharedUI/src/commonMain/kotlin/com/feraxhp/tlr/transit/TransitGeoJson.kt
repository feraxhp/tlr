package com.feraxhp.tlr.transit

import kotlin.math.hypot

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity


private const val EMPTY_COLLECTION      = """{"type":"FeatureCollection","features":[]}"""
private const val PORTAL_STATION_TYPE   = 1
private const val MAX_STATION_MATCH_DEG = 0.0045 // ~500m in Bogotá latitude/longitude degrees

@Immutable
data class TransitGeoJsonBundle(
    val tmOverviewJson: String    = EMPTY_COLLECTION,
    val tmGeometryJson: String    = EMPTY_COLLECTION,
    val tmWagonLabelsJson: String = EMPTY_COLLECTION,
    val tmAmenitiesJson: String   = EMPTY_COLLECTION,
    val sitpStopsJson: String     = EMPTY_COLLECTION,
)

/**
 * Serializes cached Room transit entities into compact GeoJSON feature collections
 * ready to feed directly into MapLibre `GeoJsonData.JsonString`.
 *
 * Every TransMilenio station dot, architectural polygon, wagon letter, and amenity badge
 * shares a unified `stationKey` property so future tap interactions can highlight an entire
 * station at once.
 */
object TransitGeoJson {
    fun buildBundle(
        stations: List<TmStationEntity>,
        wagons: List<TmWagonEntity>,
        sitpStops: List<SitpStopEntity>,
    ): TransitGeoJsonBundle {
        val activeStations       = stations.filter { it.wagonCount > 0 }
        val stationKeyBySchemaId = linkSchemaIdsToStations(activeStations, wagons)
        val activeSections       = wagons.filter { it.geometryJson.isNotBlank() && it.stationId in stationKeyBySchemaId }
        val footprintStationKeys = activeSections
            .mapNotNull { stationKeyBySchemaId[it.stationId]?.stationKey }
            .toHashSet()

        return TransitGeoJsonBundle(
            tmOverviewJson    = buildTmOverviewGeoJson(activeStations, footprintStationKeys),
            tmGeometryJson    = buildTmFootprintGeoJson(activeSections, stationKeyBySchemaId),
            tmWagonLabelsJson = buildTmWagonLabelsGeoJson(activeSections, stationKeyBySchemaId),
            tmAmenitiesJson   = buildTmAmenitiesGeoJson(activeStations),
            sitpStopsJson     = buildSitpStopsGeoJson(sitpStops),
        )
    }

    /**
     * Emits one overview dot per active TransMilenio station.
     *
     * Marks `hasFootprint` so stations with real polygon geometry fade out smoothly when
     * footprints appear, while stations without GIS polygons stay visible as fallback dots.
     */
    private fun buildTmOverviewGeoJson(
        stations: List<TmStationEntity>,
        footprintStationKeys: Set<String>,
    ): String {
        if (stations.isEmpty()) return EMPTY_COLLECTION

        return buildString(capacity = stations.size * 160) {
            append("""{"type":"FeatureCollection","features":[""")
            stations.forEachIndexed { index, station ->
                if (index > 0) append(',')
                val key = station.canonicalKey()
                appendPointFeature(
                    lon = station.longitude,
                    lat = station.latitude,
                ) {
                    appendJsonField("stationKey", key, first = true)
                    appendJsonField("stationNumber", station.stationNumber)
                    appendJsonField("name", station.name)
                    appendJsonField("trunk", station.trunkLine)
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
                val linked     = stationKeyBySchemaId.getValue(section.stationId)
                val category   = footprintCategoryFor(section.sectionCategory)
                val height     = extrusionHeightFor(section.sectionCategory)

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
                    appendJsonField("cenefa", stop.cenefa)
                    appendJsonField("name", stop.name)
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
}

private data class LinkedStation(
    val stationKey: String,
    val stationName: String,
    val isPortal: Boolean,
)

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

private fun TmStationEntity.canonicalKey(): String {
    return stationNumber.ifBlank { "tm:$objectId" }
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
