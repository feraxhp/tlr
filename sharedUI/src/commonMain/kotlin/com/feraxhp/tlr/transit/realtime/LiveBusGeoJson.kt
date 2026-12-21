package com.feraxhp.tlr.transit.realtime

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

import androidx.compose.runtime.Immutable


private const val METERS_PER_DEG_LAT       = 111_320.0
private const val METERS_PER_DEG_LON_BOG   = 110_950.0
private const val EMPTY_GEOJSON            = """{"type":"FeatureCollection","features":[]}"""

// Single unified chunky 3D bus scale (slightly larger than the previous mid tier,
// with zero zoom-tier jumps across all street zoom levels).
private const val BUS_3D_LENGTH_SCALE      = 2.20
private const val BUS_3D_MIN_LENGTH_METERS = 28.0
private const val BUS_3D_CABLE_LENGTH_M    = 13.5
private const val BUS_3D_WIDTH_SCALE       = 3.45
private const val BUS_3D_MIN_WIDTH_METERS  = 9.5
private const val BUS_3D_HEIGHT_SCALE      = 2.15
private const val BUS_3D_BASE_METERS       = 0.55

private const val ACCORDION_COLOR_HEX      = "#263238"
private const val MIRROR_COLOR_HEX         = "#1E293B"
private const val AC_POD_COLOR_HEX         = "#ECEFF1"
private const val GLASS_GLINT_COLOR_HEX    = "#93C5FD"
private const val TAILLIGHT_RED_HEX        = "#FF5252"
private const val TAILLIGHT_LIGHT_RED_HEX  = "#FFAB91"
private const val ROOF_LIGHTEN_FACTOR      = 0.24

/**
 * Serialized GeoJSON bundle for single-scale 3D live bus silhouettes (articulated bodies,
 * elevated roofs, AC pods, side mirrors, panoramic windshields, headlights & taillights),
 * far-zoom 2D badges, route labels, 100%-certain GPS anchor rings, and prediction trails.
 */
@Immutable
data class LiveBusGeoJsonBundle(
    val bodiesJson: String              = EMPTY_GEOJSON,
    val detailsJson: String             = EMPTY_GEOJSON,
    val markersJson: String             = EMPTY_GEOJSON,
    val certainPointsJson: String       = EMPTY_GEOJSON,
    val trailsJson: String              = EMPTY_GEOJSON,
    val approachingSegmentsJson: String = EMPTY_GEOJSON,
)

/**
 * Builds GeoJSON FeatureCollections for cute, high-detail 3D live bus models oriented along
 * their road heading (`bearing`), plus 2D far-zoom badges, prediction reference trails,
 * and approaching-bus dashed route segments.
 */
object LiveBusGeoJson {

    fun buildBundle(
        buses: List<LiveBusState>,
        selectedVehicleId: String?,
        followedVehicleId: String? = null,
        approachingSegments: List<ApproachingRouteSegment> = emptyList(),
        isCicloviaModeActive: Boolean = false,
    ): LiveBusGeoJsonBundle {
        if (buses.isEmpty() && approachingSegments.isEmpty()) return LiveBusGeoJsonBundle()

        return LiveBusGeoJsonBundle(
            bodiesJson = buildBusBodiesGeoJson(buses, selectedVehicleId, followedVehicleId),
            detailsJson = buildBusDetailsGeoJson(buses, selectedVehicleId, followedVehicleId),
            markersJson = buildBusMarkersGeoJson(
                buses = buses,
                selectedVehicleId = selectedVehicleId,
                followedVehicleId = followedVehicleId,
                isCicloviaModeActive = isCicloviaModeActive,
            ),
            certainPointsJson = buildCertainPointsGeoJson(buses),
            trailsJson = buildPredictionTrailsGeoJson(buses),
            approachingSegmentsJson = buildApproachingSegmentsGeoJson(approachingSegments),
        )
    }

    private fun buildBusBodiesGeoJson(
        buses: List<LiveBusState>,
        selectedVehicleId: String?,
        followedVehicleId: String?,
    ): String = buildFeatureCollection {
        var first = true
        buses.forEach { bus ->
            val dims       = scaledDimensions(bus.livery)
            val isSelected = (bus.vehicleId == selectedVehicleId) || (bus.vehicleId == followedVehicleId)
            val halfL      = dims.length * 0.5
            val halfW      = dims.width * 0.5

            val segments = if (bus.livery.isArticulated) {
                listOf((halfL * 0.065) to halfL, (-halfL) to (-halfL * 0.065))
            } else {
                listOf((-halfL) to halfL)
            }

            segments.forEach { (minF, maxF) ->
                if (!first) append(',')
                first = false
                appendBusBox(
                    bus = bus,
                    minForward = minF,
                    maxForward = maxF,
                    minRight = -halfW,
                    maxRight = halfW,
                    colorHex = bus.livery.bodyColorHex,
                    baseMeters = BUS_3D_BASE_METERS,
                    heightMeters = dims.height,
                    isSelected = isSelected,
                )
            }
        }
    }

    private fun buildBusDetailsGeoJson(
        buses: List<LiveBusState>,
        selectedVehicleId: String?,
        followedVehicleId: String?,
    ): String = buildFeatureCollection {
        var first = true

        fun emit(
            bus: LiveBusState,
            isSelected: Boolean,
            minF: Double,
            maxF: Double,
            minR: Double,
            maxR: Double,
            color: String,
            base: Double,
            height: Double,
        ) {
            if (!first) append(',')
            first = false
            appendBusBox(bus, minF, maxF, minR, maxR, color, base, height, isSelected)
        }

        buses.forEach { bus ->
            val livery     = bus.livery
            val dims       = scaledDimensions(livery)
            val isSelected = (bus.vehicleId == selectedVehicleId) || (bus.vehicleId == followedVehicleId)
            val halfL      = dims.length * 0.5
            val halfW      = dims.width * 0.5
            val bodyH      = dims.height
            val roofColor  = livery.roofColorHex ?: lightenRoofHex(livery.bodyColorHex)

            // 1. Articulated accordion waist joint for TransMilenio troncal buses.
            if (livery.isArticulated) {
                emit(bus, isSelected, -halfL * 0.095, halfL * 0.095, -halfW * 0.86, halfW * 0.86, ACCORDION_COLOR_HEX, BUS_3D_BASE_METERS + 0.15, bodyH * 0.90)
            }

            // 2. Elevated roof cap(s) & cute light-grey AC pods.
            if (livery.isArticulated) {
                emit(bus, isSelected, halfL * 0.12, halfL * 0.72, -halfW * 0.74, halfW * 0.74, roofColor, bodyH, bodyH + 1.0)
                emit(bus, isSelected, -halfL * 0.84, -halfL * 0.14, -halfW * 0.74, halfW * 0.74, roofColor, bodyH, bodyH + 1.0)
                emit(bus, isSelected, halfL * 0.28, halfL * 0.54, -halfW * 0.46, halfW * 0.46, AC_POD_COLOR_HEX, bodyH + 0.95, bodyH + 2.05)
                emit(bus, isSelected, -halfL * 0.64, -halfL * 0.34, -halfW * 0.46, halfW * 0.46, AC_POD_COLOR_HEX, bodyH + 0.95, bodyH + 2.05)
            } else {
                emit(bus, isSelected, -halfL * 0.80, halfL * 0.54, -halfW * 0.74, halfW * 0.74, roofColor, bodyH, bodyH + 1.0)
                if (dims.length >= 20.0) {
                    emit(bus, isSelected, -halfL * 0.08, halfL * 0.26, -halfW * 0.46, halfW * 0.46, AC_POD_COLOR_HEX, bodyH + 0.95, bodyH + 2.0)
                    emit(bus, isSelected, -halfL * 0.62, -halfL * 0.30, -halfW * 0.42, halfW * 0.42, AC_POD_COLOR_HEX, bodyH + 0.95, bodyH + 1.85)
                }
            }

            // 3. Panoramic dark front windshield + sky-blue glass reflection bar.
            val windshieldBack = if (livery.isArticulated) halfL * 0.74 else halfL * 0.60
            val glintBack      = windshieldBack + ((halfL - windshieldBack) * 0.32)
            emit(bus, isSelected, windshieldBack, halfL * 1.02, -halfW * 0.88, halfW * 0.88, livery.windshieldColorHex, bodyH * 0.44, bodyH + 0.55)
            emit(bus, isSelected, glintBack, halfL * 0.94, -halfW * 0.72, halfW * 0.72, GLASS_GLINT_COLOR_HEX, bodyH + 0.48, bodyH + 0.74)

            // 4. Cute side mirrors poking out near the front cab corners.
            val mirrorBack  = if (livery.isArticulated) halfL * 0.66 else halfL * 0.52
            val mirrorFront = if (livery.isArticulated) halfL * 0.82 else halfL * 0.74
            emit(bus, isSelected, mirrorBack, mirrorFront, -(halfW + 1.45), -(halfW - 0.2), MIRROR_COLOR_HEX, bodyH * 0.52, bodyH * 0.86)
            emit(bus, isSelected, mirrorBack, mirrorFront, halfW - 0.2, halfW + 1.45, MIRROR_COLOR_HEX, bodyH * 0.52, bodyH * 0.86)

            // 5. Twin bright front headlights showing travel direction unmistakably.
            emit(bus, isSelected, halfL * 0.95, halfL + 1.15, -halfW * 0.80, -halfW * 0.34, livery.headlightColorHex, 1.25, bodyH * 0.44)
            emit(bus, isSelected, halfL * 0.95, halfL + 1.15, halfW * 0.34, halfW * 0.80, livery.headlightColorHex, 1.25, bodyH * 0.44)

            // 6. Twin rear taillights.
            val isRedBody = livery.bodyColorHex.equals("#D32F2F", ignoreCase = true) ||
                livery.bodyColorHex.equals("#C62828", ignoreCase = true)
            val tailColor = if (isRedBody) TAILLIGHT_LIGHT_RED_HEX else TAILLIGHT_RED_HEX
            emit(bus, isSelected, -(halfL + 0.65), -halfL * 0.94, -halfW * 0.78, -halfW * 0.40, tailColor, 1.25, bodyH * 0.42)
            emit(bus, isSelected, -(halfL + 0.65), -halfL * 0.94, halfW * 0.40, halfW * 0.78, tailColor, 1.25, bodyH * 0.42)
        }
    }

    private fun buildBusMarkersGeoJson(
        buses: List<LiveBusState>,
        selectedVehicleId: String?,
        followedVehicleId: String?,
        isCicloviaModeActive: Boolean,
    ): String = buildFeatureCollection {
        var first = true
        buses.forEach { bus ->
            if (!first) append(',')
            first = false
            val baseBadge = if (bus.isPredicted) "~${bus.route.shortName}" else bus.route.shortName
            val badgeText = if (bus.isLastBusOfDay) "$baseBadge · Último" else baseBadge
            val isHighlighted       = (bus.vehicleId == selectedVehicleId) || (bus.vehicleId == followedVehicleId)
            val isLightBody         = isLightBodyHex(bus.livery.bodyColorHex)
            val showCicloviaWarning = bus.isCicloviaDetourBus && !isCicloviaModeActive
            append("""{"type":"Feature","geometry":{"type":"Point","coordinates":[""")
            append(bus.displayLon)
            append(',')
            append(bus.displayLat)
            append("""]},"properties":{"vehicleId":""")
            appendJsonString(bus.vehicleId)
            append(""","routeShortName":""")
            appendJsonString(badgeText)
            append(""","bodyColorHex":""")
            appendJsonString(bus.livery.bodyColorHex)
            append(""","routeColorHex":""")
            appendJsonString(bus.route.colorHex)
            append(""","bearing":""")
            append(bus.bearingDegrees)
            append(""","isLightBody":""")
            append(isLightBody)
            append(""","isPredicted":""")
            append(bus.isPredicted)
            append(""","isSelected":""")
            append(isHighlighted)
            append(""","showCicloviaWarning":""")
            append(showCicloviaWarning)
            append(""","isLastBusOfDay":""")
            append(bus.isLastBusOfDay)
            append("}}")
        }
    }

    private fun buildCertainPointsGeoJson(buses: List<LiveBusState>): String = buildFeatureCollection {
        var first = true
        buses.forEach { bus ->
            if (!bus.isPredicted) return@forEach
            if (!first) append(',')
            first = false
            append("""{"type":"Feature","geometry":{"type":"Point","coordinates":[""")
            append(bus.certainLon)
            append(',')
            append(bus.certainLat)
            append("""]},"properties":{"vehicleId":""")
            appendJsonString(bus.vehicleId)
            append(""","bodyColorHex":""")
            appendJsonString(bus.livery.bodyColorHex)
            append("}}")
        }
    }

    private fun buildPredictionTrailsGeoJson(buses: List<LiveBusState>): String = buildFeatureCollection {
        var first = true
        buses.forEach { bus ->
            if (!bus.isPredicted || (bus.predictionTrailCoords.size < 2)) return@forEach
            if (!first) append(',')
            first = false
            append("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[""")
            bus.predictionTrailCoords.forEachIndexed { idx, (lon, lat) ->
                if (idx > 0) append(',')
                append('[')
                append(lon)
                append(',')
                append(lat)
                append(']')
            }
            append("""]},"properties":{"vehicleId":""")
            appendJsonString(bus.vehicleId)
            append(""","bodyColorHex":""")
            appendJsonString(bus.livery.bodyColorHex)
            append("}}")
        }
    }

    private fun buildApproachingSegmentsGeoJson(
        segments: List<ApproachingRouteSegment>,
    ): String = buildFeatureCollection {
        var first = true
        segments.forEach { segment ->
            if (segment.coords.size < 2) return@forEach
            if (!first) append(',')
            first = false
            append("""{"type":"Feature","geometry":{"type":"LineString","coordinates":[""")
            segment.coords.forEachIndexed { idx, (lon, lat) ->
                if (idx > 0) append(',')
                append('[')
                append(lon)
                append(',')
                append(lat)
                append(']')
            }
            append("""]},"properties":{"legIndex":""")
            append(segment.legIndex)
            append(""","routeId":""")
            appendJsonString(segment.routeId)
            append(""","vehicleId":""")
            appendJsonString(segment.vehicleId)
            append(""","stopKey":""")
            appendJsonString(segment.stopKey)
            append(""","colorHex":""")
            appendJsonString(segment.colorHex)
            append("}}")
        }
    }

    private fun scaledDimensions(livery: BusLivery): ScaledBusDimensions {
        val length = if (livery.lengthMeters < 8.0) {
            BUS_3D_CABLE_LENGTH_M
        } else {
            (livery.lengthMeters * BUS_3D_LENGTH_SCALE).coerceAtLeast(BUS_3D_MIN_LENGTH_METERS)
        }
        val width  = (livery.widthMeters * BUS_3D_WIDTH_SCALE).coerceAtLeast(BUS_3D_MIN_WIDTH_METERS)
        val height = livery.heightMeters * BUS_3D_HEIGHT_SCALE
        return ScaledBusDimensions(length = length, width = width, height = height)
    }

    private fun StringBuilder.appendBusBox(
        bus: LiveBusState,
        minForward: Double,
        maxForward: Double,
        minRight: Double,
        maxRight: Double,
        colorHex: String,
        baseMeters: Double,
        heightMeters: Double,
        isSelected: Boolean,
    ) {
        val rad        = bus.bearingDegrees * (PI / 180.0)
        val fwdEast    = sin(rad)
        val fwdNorth   = cos(rad)
        val rightEast  = cos(rad)
        val rightNorth = -sin(rad)

        fun offset(forwardM: Double, rightM: Double): Pair<Double, Double> {
            val eastM  = (forwardM * fwdEast) + (rightM * rightEast)
            val northM = (forwardM * fwdNorth) + (rightM * rightNorth)
            return (bus.displayLon + (eastM / METERS_PER_DEG_LON_BOG)) to
                (bus.displayLat + (northM / METERS_PER_DEG_LAT))
        }

        val p0 = offset(maxForward, minRight)
        val p1 = offset(maxForward, maxRight)
        val p2 = offset(minForward, maxRight)
        val p3 = offset(minForward, minRight)
        val ring = listOf(p0, p1, p2, p3, p0)

        append("""{"type":"Feature","geometry":{"type":"Polygon","coordinates":[""")
        appendRing(ring)
        append("""]},"properties":{"vehicleId":""")
        appendJsonString(bus.vehicleId)
        append(""","colorHex":""")
        appendJsonString(colorHex)
        append(""","baseMeters":""")
        append(baseMeters)
        append(""","heightMeters":""")
        append(heightMeters)
        append(""","isPredicted":""")
        append(bus.isPredicted)
        append(""","isSelected":""")
        append(isSelected)
        append(""","isLastBusOfDay":""")
        append(bus.isLastBusOfDay)
        append("}}")
    }

    private fun StringBuilder.appendRing(ring: List<Pair<Double, Double>>) {
        append('[')
        ring.forEachIndexed { idx, (lon, lat) ->
            if (idx > 0) append(',')
            append('[')
            append(lon)
            append(',')
            append(lat)
            append(']')
        }
        append(']')
    }

    private inline fun buildFeatureCollection(block: StringBuilder.() -> Unit): String {
        val sb = StringBuilder(512)
        sb.append("""{"type":"FeatureCollection","features":[""")
        sb.block()
        sb.append("]}")
        return sb.toString()
    }

    private fun StringBuilder.appendJsonString(value: String) {
        append('"')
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
        append('"')
    }

    private fun isLightBodyHex(hex: String): Boolean {
        val clean = hex.removePrefix("#")
        if (clean.length != 6) return false
        val rgb  = clean.toIntOrNull(16) ?: return false
        val r    = ((rgb shr 16) and 0xFF) / 255.0
        val g    = ((rgb shr 8) and 0xFF) / 255.0
        val b    = (rgb and 0xFF) / 255.0
        val luma = (0.299 * r) + (0.587 * g) + (0.114 * b)
        return luma >= 0.62
    }

    private fun lightenRoofHex(hex: String): String {
        val clean = hex.removePrefix("#")
        if (clean.length != 6) return hex
        val rgb = clean.toIntOrNull(16) ?: return hex
        val r   = (((rgb shr 16) and 0xFF) + ((255 - ((rgb shr 16) and 0xFF)) * ROOF_LIGHTEN_FACTOR)).roundToInt().coerceIn(0, 255)
        val g   = (((rgb shr 8) and 0xFF) + ((255 - ((rgb shr 8) and 0xFF)) * ROOF_LIGHTEN_FACTOR)).roundToInt().coerceIn(0, 255)
        val b   = ((rgb and 0xFF) + ((255 - (rgb and 0xFF)) * ROOF_LIGHTEN_FACTOR)).roundToInt().coerceIn(0, 255)
        return "#" + r.toString(16).padStart(2, '0') +
            g.toString(16).padStart(2, '0') +
            b.toString(16).padStart(2, '0')
    }

    private data class ScaledBusDimensions(
        val length: Double,
        val width: Double,
        val height: Double,
    )
}
