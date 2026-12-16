package com.feraxhp.tlr.transit.remote

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.Json

import io.ktor.client.statement.bodyAsText
import io.ktor.client.request.parameter
import io.ktor.client.request.get
import io.ktor.client.HttpClient
import io.ktor.http.isSuccess

import com.feraxhp.tlr.transit.data.entities.TmTrunkLineEntity
import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.data.entities.SitpStopEntity
import com.feraxhp.tlr.transit.data.entities.SitpZoneEntity
import com.feraxhp.tlr.transit.data.entities.TmWagonEntity


/**
 * Client for TransMilenio S.A. official ArcGIS REST services (`gis.transmilenio.gov.co`).
 *
 * Exposes lightweight `outStatistics` fingerprint queries (~200–300 bytes) alongside paginated
 * GeoJSON feature fetches in WGS84 (`outSR=4326`).
 */
class TransmilenioApi(
    httpClientFactory: () -> HttpClient = ::createTransitHttpClient,
) {
    private val httpClientLazy = lazy(httpClientFactory)
    private val httpClient: HttpClient get() = httpClientLazy.value
    companion object {
        private const val BASE_URL = "https://gis.transmilenio.gov.co/arcgis/rest/services"

        private const val TM_STATIONS_QUERY    = "$BASE_URL/Troncal/consulta_estaciones_troncales/FeatureServer/0/query"
        private const val TM_WAGONS_QUERY      = "$BASE_URL/Troncal/consulta_esquemas_estaciones/FeatureServer/0/query"
        private const val TM_TRUNK_LINES_QUERY = "$BASE_URL/Troncal/consulta_trazados_troncales/FeatureServer/0/query"
        private const val SITP_STOPS_QUERY     = "$BASE_URL/Zonal/consulta_paraderos_zonales/MapServer/0/query"
        private const val SITP_ZONES_QUERY     = "$BASE_URL/Tecnica/consulta_zonas_SITP_nuevas/FeatureServer/0/query"

        private const val TM_STATIONS_WHERE = "numero_vagones_estacion > 0"
        private const val WAGONS_WHERE      = "secciontipo <> 'Externa' AND tipo <> 'Externa'"

        private const val EDIT_COUNT_STATS =
            """[{"statisticType":"max","onStatisticField":"last_edited_date","outStatisticFieldName":"max_edit"},""" +
                """{"statisticType":"count","onStatisticField":"objectid","outStatisticFieldName":"total"}]"""

        private const val TM_WAGONS_STATS =
            """[{"statisticType":"count","onStatisticField":"objectid","outStatisticFieldName":"total"},""" +
                """{"statisticType":"max","onStatisticField":"objectid","outStatisticFieldName":"max_id"},""" +
                """{"statisticType":"sum","onStatisticField":"area_m2","outStatisticFieldName":"sum_area"}]"""

        private const val SITP_STOPS_STATS =
            """[{"statisticType":"count","onStatisticField":"objectid","outStatisticFieldName":"total"},""" +
                """{"statisticType":"max","onStatisticField":"objectid","outStatisticFieldName":"max_id"},""" +
                """{"statisticType":"sum","onStatisticField":"latitud","outStatisticFieldName":"sum_lat"},""" +
                """{"statisticType":"sum","onStatisticField":"longitud","outStatisticFieldName":"sum_lon"}]"""

        private const val TM_STATIONS_FIELDS =
            "objectid,numero_estacion,nombre_estacion,troncal_estacion,id_trazado_troncal," +
                "ubicacion_estacion,tipo_estacion,numero_vagones_estacion,biciestacion_estacion," +
                "biciparqueadero_estacion,capacidad_biciestacion_estacion,componente_wifi"

        private const val TM_WAGONS_FIELDS =
            "objectid,idestacion,estacion,troncal,secciontipo,tipo,nombre,id_vagon,id_plataforma"

        private const val TM_TRUNK_LINES_FIELDS =
            "objectid,id_trazado_troncal,nombre_trazado_troncal,letra_trazado_troncal,troncal,tipo_trazado"

        private const val SITP_STOPS_FIELDS =
            "objectid,cenefa,nombre,direccion_bandera,localidad,zonas_nuevas,latitud,longitud"

        private const val SITP_ZONES_FIELDS =
            "objectid,letra,nombre,zona,color_hexadecimal"
    }

    suspend fun fetchTmStationsFingerprint(): String {
        val attrs = fetchStatisticsAttributes(TM_STATIONS_QUERY, TM_STATIONS_WHERE, EDIT_COUNT_STATS)
        val maxEdit = attrs.longValue("max_edit") ?: 0L
        val total = attrs.doubleValue("total")?.toLong() ?: 0L
        return "v3:$maxEdit:$total"
    }

    suspend fun fetchTmWagonsFingerprint(): String {
        val attrs = fetchStatisticsAttributes(TM_WAGONS_QUERY, WAGONS_WHERE, TM_WAGONS_STATS)
        val total = attrs.doubleValue("total")?.toLong() ?: 0L
        val maxId = attrs.longValue("max_id") ?: 0L
        val sumArea = attrs.doubleValue("sum_area") ?: 0.0
        return "v4:$total:$maxId:$sumArea"
    }

    suspend fun fetchTmTrunkLinesFingerprint(): String {
        val attrs = fetchStatisticsAttributes(TM_TRUNK_LINES_QUERY, "1=1", EDIT_COUNT_STATS)
        val maxEdit = attrs.longValue("max_edit") ?: 0L
        val total = attrs.doubleValue("total")?.toLong() ?: 0L
        return "v1:$maxEdit:$total"
    }

    suspend fun fetchSitpStopsFingerprint(): String {
        val attrs = fetchStatisticsAttributes(SITP_STOPS_QUERY, "1=1", SITP_STOPS_STATS)
        val total = attrs.doubleValue("total")?.toLong() ?: 0L
        val maxId = attrs.longValue("max_id") ?: 0L
        val sumLat = attrs.doubleValue("sum_lat") ?: 0.0
        val sumLon = attrs.doubleValue("sum_lon") ?: 0.0
        return "v1:$total:$maxId:$sumLat:$sumLon"
    }

    suspend fun fetchSitpZonesFingerprint(): String {
        val attrs = fetchStatisticsAttributes(SITP_ZONES_QUERY, "1=1", EDIT_COUNT_STATS)
        val maxEdit = attrs.longValue("max_edit") ?: 0L
        val total = attrs.doubleValue("total")?.toLong() ?: 0L
        return "v1:$maxEdit:$total"
    }

    suspend fun fetchTmStations(): List<TmStationEntity> {
        return fetchAllGeoJsonFeatures(
            url = TM_STATIONS_QUERY,
            where = TM_STATIONS_WHERE,
            outFields = TM_STATIONS_FIELDS,
            pageSize = 500,
        ).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val (lon, lat) = feature.pointCoordinates() ?: return@mapNotNull null
            val objectId = props.intValue("objectid") ?: return@mapNotNull null

            val bikeCapacity   = props.intValue("capacidad_biciestacion_estacion") ?: 0
            val bikeFlag       = props.stringValue("biciestacion_estacion")
            val bikeParkFlag   = props.intValue("biciparqueadero_estacion") ?: 0
            val hasBikeParking = bikeFlag == "1" || bikeParkFlag == 1 || bikeCapacity > 0
            val wifiValue      = props.stringValue("componente_wifi")
            val hasWifi        = wifiValue.contains("SI", ignoreCase = true)

            TmStationEntity(
                objectId = objectId,
                stationNumber = props.stringValue("numero_estacion"),
                name = props.stringValue("nombre_estacion"),
                trunkLine = props.stringValue("troncal_estacion"),
                trunkId = props.stringValue("id_trazado_troncal"),
                address = props.stringValue("ubicacion_estacion"),
                stationType = props.intValue("tipo_estacion") ?: 0,
                wagonCount = props.intValue("numero_vagones_estacion") ?: 1,
                hasBikeParking = hasBikeParking,
                bikeCapacity = bikeCapacity,
                hasWifi = hasWifi,
                longitude = lon,
                latitude = lat,
            )
        }
    }

    suspend fun fetchTmWagons(): List<TmWagonEntity> {
        return fetchAllGeoJsonFeatures(
            url = TM_WAGONS_QUERY,
            where = WAGONS_WHERE,
            outFields = TM_WAGONS_FIELDS,
            pageSize = 2000,
        ).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val geometry = feature["geometry"] as? JsonObject ?: return@mapNotNull null
            val (lon, lat) = feature.polygonCentroid() ?: return@mapNotNull null
            val objectId = props.intValue("objectid") ?: return@mapNotNull null

            val rawSectionType = props.stringValue("secciontipo")
            val rawType        = props.stringValue("tipo")
            val wagonId        = props.intValue("id_vagon") ?: 0
            val platformId     = props.intValue("id_plataforma") ?: 0

            val sectionCategory = classifySectionCategory(
                sectionType = rawSectionType,
                type = rawType,
            )
            val wagonLetter = if (sectionCategory == "wagon") {
                extractWagonLetter(rawType.ifBlank { rawSectionType })
            } else {
                ""
            }

            TmWagonEntity(
                objectId = objectId,
                stationId = props.intValue("idestacion") ?: 0,
                stationName = props.stringValue("estacion"),
                trunkLine = props.stringValue("troncal"),
                wagonName = rawType.ifBlank { rawSectionType },
                sectionCategory = sectionCategory,
                wagonLetter = wagonLetter,
                wagonId = wagonId,
                platformId = platformId,
                longitude = lon,
                latitude = lat,
                geometryJson = geometry.toString(),
            )
        }
    }

    suspend fun fetchSitpStops(): List<SitpStopEntity> {
        return fetchAllGeoJsonFeatures(
            url = SITP_STOPS_QUERY,
            where = "1=1",
            outFields = SITP_STOPS_FIELDS,
            pageSize = 10000,
        ).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val (lon, lat) = feature.pointCoordinates()
                ?: props.fallbackLatLon()
                ?: return@mapNotNull null
            val objectId = props.intValue("objectid") ?: return@mapNotNull null

            SitpStopEntity(
                objectId = objectId,
                cenefa = props.stringValue("cenefa"),
                name = props.stringValue("nombre"),
                address = props.stringValue("direccion_bandera"),
                locality = props.stringValue("localidad"),
                zone = props.stringValue("zonas_nuevas"),
                longitude = lon,
                latitude = lat,
            )
        }
    }

    suspend fun fetchTmTrunkLines(): List<TmTrunkLineEntity> {
        return fetchAllGeoJsonFeatures(
            url = TM_TRUNK_LINES_QUERY,
            where = "1=1",
            outFields = TM_TRUNK_LINES_FIELDS,
            pageSize = 200,
        ).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val geometry = feature["geometry"] as? JsonObject ?: return@mapNotNull null
            val objectId = props.intValue("objectid") ?: return@mapNotNull null

            TmTrunkLineEntity(
                objectId = objectId,
                trunkId = props.stringValue("id_trazado_troncal"),
                name = props.stringValue("nombre_trazado_troncal"),
                letter = props.stringValue("letra_trazado_troncal").uppercase(),
                trunkName = props.stringValue("troncal"),
                lineType = props.stringValue("tipo_trazado"),
                geometryJson = geometry.toString(),
            )
        }
    }

    suspend fun fetchSitpZones(): List<SitpZoneEntity> {
        return fetchAllGeoJsonFeatures(
            url = SITP_ZONES_QUERY,
            where = "1=1",
            outFields = SITP_ZONES_FIELDS,
            pageSize = 100,
        ).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val geometry = feature["geometry"] as? JsonObject ?: return@mapNotNull null
            val (lon, lat) = feature.polygonCentroid() ?: return@mapNotNull null
            val objectId = props.intValue("objectid") ?: return@mapNotNull null

            SitpZoneEntity(
                objectId = objectId,
                letter = props.stringValue("letra").uppercase(),
                name = props.stringValue("nombre"),
                zoneTitle = props.stringValue("zona"),
                colorHex = props.stringValue("color_hexadecimal"),
                centerLon = lon,
                centerLat = lat,
                geometryJson = geometry.toString(),
            )
        }
    }

    fun close() {
        if (httpClientLazy.isInitialized()) httpClient.close()
    }

    private suspend fun fetchStatisticsAttributes(
        url: String,
        where: String,
        outStatistics: String,
    ): JsonObject {
        val response = httpClient.get(url) {
            parameter("where", where)
            parameter("outStatistics", outStatistics)
            parameter("f", "json")
        }
        if (!response.status.isSuccess()) {
            error("ArcGIS stats query failed (${response.status.value}) for $url")
        }

        val root = Json.parseToJsonElement(response.bodyAsText()) as? JsonObject
            ?: error("Expected JSON object in statistics response for $url")
        val features = root["features"] as? JsonArray
            ?: error("Missing statistics features in response for $url")
        val firstFeature = features.firstOrNull() as? JsonObject
            ?: error("Missing statistics feature in response for $url")
        return firstFeature["attributes"] as? JsonObject
            ?: error("Missing attributes in statistics response for $url")
    }

    private suspend fun fetchAllGeoJsonFeatures(
        url: String,
        where: String,
        outFields: String,
        pageSize: Int,
    ): List<JsonObject> {
        val collected = mutableListOf<JsonObject>()
        var offset = 0

        while (true) {
            val response = httpClient.get(url) {
                parameter("where", where)
                parameter("outFields", outFields)
                parameter("outSR", "4326")
                parameter("resultOffset", offset)
                parameter("resultRecordCount", pageSize)
                parameter("f", "geojson")
            }
            if (!response.status.isSuccess()) {
                error("ArcGIS GeoJSON query failed (${response.status.value}) for $url")
            }

            val root = Json.parseToJsonElement(response.bodyAsText()) as? JsonObject
                ?: error("Expected JSON object in GeoJSON response for $url")
            val features = (root["features"] as? JsonArray)
                .orEmpty()
                .mapNotNull { it as? JsonObject }
            collected.addAll(features)

            val exceeded = (root["exceededTransferLimit"] as? JsonPrimitive)?.booleanOrNull
                ?: ((root["properties"] as? JsonObject)?.get("exceededTransferLimit") as? JsonPrimitive)?.booleanOrNull
                ?: false
            if (!exceeded || features.isEmpty()) break

            offset += features.size
        }

        return collected
    }
}

private fun JsonObject.pointCoordinates(): Pair<Double, Double>? {
    val geometry = this["geometry"] as? JsonObject ?: return null
    val coords = geometry["coordinates"] as? JsonArray ?: return null
    if (coords.size < 2) return null

    val lon = (coords[0] as? JsonPrimitive)?.doubleOrNull ?: return null
    val lat = (coords[1] as? JsonPrimitive)?.doubleOrNull ?: return null
    return lon to lat
}

private fun JsonObject.fallbackLatLon(): Pair<Double, Double>? {
    val lon = doubleValue("longitud") ?: return null
    val lat = doubleValue("latitud") ?: return null
    if (lon !in -75.0..-73.0 || lat !in 3.5..5.5) return null
    return lon to lat
}

private fun JsonObject.polygonCentroid(): Pair<Double, Double>? {
    val geometry = this["geometry"] as? JsonObject ?: return null
    val type = (geometry["type"] as? JsonPrimitive)?.content ?: return null
    val coords = geometry["coordinates"] as? JsonArray ?: return null

    val outerRing: JsonArray = when (type) {
        "Polygon"      -> coords.firstOrNull() as? JsonArray ?: return null
        "MultiPolygon" -> coords
            .mapNotNull { (it as? JsonArray)?.firstOrNull() as? JsonArray }
            .maxByOrNull { it.size }
            ?: return null
        else           -> return null
    }
    if (outerRing.isEmpty()) return null

    // Exclude the closing ring vertex when it duplicates the starting vertex.
    val vertexCount = if ((outerRing.size > 1) && (outerRing.first() == outerRing.last())) {
        outerRing.size - 1
    } else {
        outerRing.size
    }

    var sumLon = 0.0
    var sumLat = 0.0
    var valid = 0
    for (i in 0 until vertexCount) {
        val pair = outerRing[i] as? JsonArray ?: continue
        val lon = (pair.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: continue
        val lat = (pair.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: continue
        sumLon += lon
        sumLat += lat
        valid++
    }
    if (valid == 0) return null

    return (sumLon / valid) to (sumLat / valid)
}

private fun JsonObject.stringValue(key: String): String {
    val primitive = this[key] as? JsonPrimitive ?: return ""
    if (primitive is JsonNull) return ""
    return if (primitive.isString) primitive.content.trim() else primitive.content
}

private fun JsonObject.intValue(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull

private fun JsonObject.longValue(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

private fun JsonObject.doubleValue(key: String): Double? = (this[key] as? JsonPrimitive)?.doubleOrNull

private val WAGON_NUMBER_REGEX = Regex("""(\d+)""")

/**
 * Classifies a TransMilenio station schema polygon using strictly `secciontipo` and `tipo`
 * (ignoring `nombre`, which contains misaligned join values in the upstream GIS table).
 *
 * Covers all six architectural section types present in TransMilenio GIS:
 * - `wagon`: trunk station boarding wagons (`Vagon`, plus upstream typos like `Vagonq`, `Vagon2`).
 * - `platform`: portal and feeder boarding platforms (`Plataforma`).
 * - `building`: main portal/terminal buildings (`Edificio`, `Edifcio`).
 * - `entrance`: access vestibules and turnstile/ticket booths (`Entrada` and `Conexa` + typos).
 * - `walkway`: covered level walkways connecting wagons (`Transicion`, `Transicionq`).
 * - `tunnel`: inter-trunk transfer tunnels and long connectors (`Conexion`, `Conxion`).
 */
private fun classifySectionCategory(
    sectionType: String,
    type: String,
): String {
    val sectionLower = sectionType.lowercase()
    val typeLower    = type.lowercase()
    val label        = "$sectionLower $typeLower"

    return when {
        "vagon" in typeLower || "vagon" in sectionLower                                        -> "wagon"
        "plataforma" in label                                                                  -> "platform"
        "edificio" in label || "edifcio" in label                                              -> "building"
        "entrada" in label || "conexa" in label || "coneaxa" in label || "conesxa" in label    -> "entrance"
        "transicion" in label                                                                  -> "walkway"
        "conexion" in label || "conxion" in label                                              -> "tunnel"
        else                                                                                   -> "walkway"
    }
}

/**
 * Maps TransMilenio GIS wagon numbers (`Vagon 1`, `Vagon 2`, `Vagon 3`...) to their
 * official signage letters (`A`, `B`, `C`...).
 */
private fun extractWagonLetter(label: String): String {
    val number = WAGON_NUMBER_REGEX.find(label)?.groupValues?.get(1)?.toIntOrNull()
    return if (number != null && number in 1..26) {
        ('A' + (number - 1)).toString()
    } else {
        "A"
    }
}
