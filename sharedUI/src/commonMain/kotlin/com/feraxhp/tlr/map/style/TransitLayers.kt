package com.feraxhp.tlr.map.style

import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import org.maplibre.compose.expressions.value.TranslateAnchor
import org.maplibre.compose.expressions.value.BooleanValue
import org.maplibre.compose.expressions.value.FloatValue
import org.maplibre.compose.expressions.value.ImageValue
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.DpValue
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.interpolate
import org.maplibre.compose.expressions.dsl.exponential
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.asNumber
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.linear
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.case
import org.maplibre.compose.expressions.dsl.zoom
import org.maplibre.compose.expressions.dsl.and
import org.maplibre.compose.expressions.dsl.any
import org.maplibre.compose.expressions.dsl.neq
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.layers.FillExtrusionLayer
import org.maplibre.compose.util.MaplibreComposable
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.GeoJsonSource
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.layers.FillLayer
import org.maplibre.compose.layers.LineLayer

import com.feraxhp.tlr.transit.TransitGeoJsonBundle


private const val LAYER_SITP_ZONES_FILL         = "tlr_sitp_zones_fill"
private const val LAYER_SITP_ZONES_OUTLINE      = "tlr_sitp_zones_outline"
private const val LAYER_SITP_ZONES_LABELS       = "tlr_sitp_zones_labels"
private const val LAYER_TM_TRUNK_LINES          = "tlr_tm_trunk_lines"
private const val LAYER_SITP_STOPS              = "tlr_sitp_stops"
private const val LAYER_TM_TUNNEL_FILL          = "tlr_tm_tunnel_fill"
private const val LAYER_TM_TUNNEL_OUTLINE       = "tlr_tm_tunnel_outline"
private const val LAYER_TM_FOOTPRINT_OUTLINE    = "tlr_tm_footprint_outlines"
private const val LAYER_TM_WALKWAY_3D           = "tlr_tm_walkways_3d"
private const val LAYER_TM_STRUCTURE_3D         = "tlr_tm_structures_3d"
private const val LAYER_TM_ENTRANCE_3D          = "tlr_tm_entrances_3d"
private const val LAYER_TM_SELECTED_OUTLINE     = "tlr_tm_selected_outline"
private const val LAYER_TM_SELECTED_EXTRUSION   = "tlr_tm_selected_extrusion"
private const val LAYER_TM_STATIONS_OVERVIEW    = "tlr_tm_stations_overview"
private const val LAYER_TM_STATIONS_FALLBACK    = "tlr_tm_stations_fallback"
private const val LAYER_TM_WAGON_LABELS         = "tlr_tm_wagon_labels"
private const val LAYER_TM_ZONE_BADGE_CIRCLES   = "tlr_tm_zone_badge_circles"
private const val LAYER_TM_ZONE_BADGE_LABELS    = "tlr_tm_zone_badge_labels"
private const val LAYER_TM_AMENITY_BADGE_CENTER = "tlr_tm_amenity_badge_center"
private const val LAYER_TM_AMENITY_BADGE_LEFT   = "tlr_tm_amenity_badge_left"
private const val LAYER_TM_AMENITY_BADGE_RIGHT  = "tlr_tm_amenity_badge_right"
private const val LAYER_TM_AMENITY_BIKE_CENTER  = "tlr_tm_amenity_bike_center"
private const val LAYER_TM_AMENITY_BIKE_LEFT    = "tlr_tm_amenity_bike_left"
private const val LAYER_TM_AMENITY_WIFI_CENTER  = "tlr_tm_amenity_wifi_center"
private const val LAYER_TM_AMENITY_WIFI_RIGHT   = "tlr_tm_amenity_wifi_right"

private const val TRANSIT_LABEL_FONT_BOLD = "Noto Sans Bold"

/**
 * Harmonized theme colors for every transit overlay element rendered on the map.
 */
@Immutable
data class TransitColors(
    val wagon: Color,
    val wagonLabel: Color,
    val platform: Color,
    val building: Color,
    val entrance: Color,
    val walkway: Color,
    val walkwayOutline: Color,
    val tunnel: Color,
    val selectedHighlight: Color,
    val sitp: Color,
    val dotHalo: Color,
    val zoneLabelText: Color,
    val amenityBadge: Color,
    val amenityBadgeStroke: Color,
    val amenityIcon: Color,
)

/**
 * Renders Bogotá's TransMilenio and SITP transit layers on top of the base map:
 * - Toggleable official SITP zone polygons (`A`..`L`) in official colors at low alpha (`0.30f`).
 * - Official TransMilenio trunk corridors (`A`..`M`) in official zone colors at low alpha (`0.30f`).
 * - SITP zonal bus stops (harmonized blue circles).
 * - TransMilenio flat 2D transfer tunnels (`Conexion`) beneath elevated 3D structures
 *   (`Transicion` walkways, `Vagon` modules, `Plataforma` feeder bays, `Edificio` portal
 *   buildings, and `Entrada` + `Conexa` turnstile entrances in `tertiary`).
 * - Trunk-colored TransMilenio overview dots that fade in at mid zoom and dissolve into 3D
 *   footprints (while keeping fallback dots for stations without GIS footprints).
 * - Centered wagon letter labels (`A`, `B`, `C`...), compact trunk-zone letter badges, and
 *   Bike Parking / Wi-Fi amenity badges.
 */
@Composable
@MaplibreComposable
fun TransitLayers(
    bundle: TransitGeoJsonBundle,
    colors: TransitColors,
    isDark: Boolean,
    showSitpZones: Boolean = false,
    selectedStationKey: String? = null,
) {
    val sitpZonesSource      = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.sitpZonesJson))
    val sitpZoneLabelsSource = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.sitpZoneLabelsJson))
    val tmTrunkLinesSource   = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmTrunkLinesJson))
    val sitpSource           = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.sitpStopsJson))
    val tmOverviewSource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmOverviewJson))
    val tmGeometrySource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmGeometryJson))
    val tmWagonLabelsSource  = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmWagonLabelsJson))
    val tmZoneBadgesSource   = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmZoneBadgesJson))
    val tmAmenitiesSource    = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmAmenitiesJson))

    SitpZonesOverlayLayers(
        zonesSource = sitpZonesSource,
        labelsSource = sitpZoneLabelsSource,
        visible = showSitpZones,
        fallbackColor = colors.sitp,
        labelTextColor = colors.zoneLabelText,
        labelHaloColor = colors.dotHalo,
    )

    TransMilenioTrunkLinesLayer(
        source = tmTrunkLinesSource,
        fallbackColor = colors.wagon,
    )

    SitpStopsLayer(
        source = sitpSource,
        sitpColor = colors.sitp,
        strokeColor = colors.dotHalo,
    )

    TransMilenioFootprintLayers(
        source = tmGeometrySource,
        colors = colors,
        isDark = isDark,
        selectedStationKey = selectedStationKey,
    )

    TransMilenioOverviewDotLayers(
        source = tmOverviewSource,
        fallbackColor = colors.wagon,
        strokeColor = colors.dotHalo,
    )

    TransMilenioWagonLabelLayer(
        source = tmWagonLabelsSource,
        tmColor = colors.wagon,
        labelColor = colors.wagonLabel,
    )

    TransMilenioZoneBadgeLayers(
        source = tmZoneBadgesSource,
        fallbackColor = colors.wagon,
        strokeColor = colors.dotHalo,
    )

    TransMilenioAmenityLayers(
        source = tmAmenitiesSource,
        badgeColor = colors.amenityBadge,
        badgeStrokeColor = colors.amenityBadgeStroke,
        iconColor = colors.amenityIcon,
    )
}

@Composable
@MaplibreComposable
private fun SitpZonesOverlayLayers(
    zonesSource: GeoJsonSource,
    labelsSource: GeoJsonSource,
    visible: Boolean,
    fallbackColor: Color,
    labelTextColor: Color,
    labelHaloColor: Color,
) {
    val zonesConfig = TransitOverlayConfig.Sitp.Zones
    val zoneColor   = TransitZoneColors.colorExpression(
        zoneLetter = feature["zoneLetter"].asString(const("")),
        fallback = fallbackColor,
    )

    FillLayer(
        id = LAYER_SITP_ZONES_FILL,
        source = zonesSource,
        visible = visible,
        color = zoneColor,
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            zonesConfig.fadeOutStartZoom to const(zonesConfig.fillOpacity),
            zonesConfig.fadeOutEndZoom to const(zonesConfig.fillMinOpacity),
        ),
    )

    LineLayer(
        id = LAYER_SITP_ZONES_OUTLINE,
        source = zonesSource,
        visible = visible,
        color = zoneColor,
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            zonesConfig.fadeOutStartZoom to const(zonesConfig.outlineOpacity),
            zonesConfig.fadeOutEndZoom to const(zonesConfig.outlineMinOpacity),
        ),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(zonesConfig.outlineWidthMin),
            15f to const(zonesConfig.outlineWidthMax),
        ),
    )

    SymbolLayer(
        id = LAYER_SITP_ZONES_LABELS,
        source = labelsSource,
        visible = visible,
        minZoom = zonesConfig.labelMinZoom,
        maxZoom = zonesConfig.labelFadeOutEndZoom,
        textField = feature["label"].asString(const("")).cast(),
        textFont = const(listOf(TRANSIT_LABEL_FONT_BOLD)),
        textColor = const(labelTextColor),
        textHaloColor = const(labelHaloColor),
        textHaloWidth = const(zonesConfig.labelHaloWidth),
        textHaloBlur = const(zonesConfig.labelHaloBlur),
        textSize = interpolate(
            type = linear(),
            input = zoom(),
            zonesConfig.labelMinZoom to const(zonesConfig.labelTextSizeMin),
            13f to const(zonesConfig.labelTextSizeMax),
        ),
        textOpacity = interpolate(
            type = linear(),
            input = zoom(),
            zonesConfig.labelMinZoom to const(zonesConfig.labelMaxOpacity),
            zonesConfig.labelFadeOutStartZoom to const(zonesConfig.labelMaxOpacity),
            zonesConfig.labelFadeOutEndZoom to const(0f),
        ),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioTrunkLinesLayer(
    source: GeoJsonSource,
    fallbackColor: Color,
) {
    val lineConfig = TransitOverlayConfig.TransMilenio.TrunkLines
    val fadeEnd    = lineConfig.minZoom + lineConfig.fadeInOverZoomLevels
    val trunkColor = TransitZoneColors.colorExpression(
        zoneLetter = feature["zoneLetter"].asString(const("")),
        fallback = fallbackColor,
    )

    LineLayer(
        id = LAYER_TM_TRUNK_LINES,
        source = source,
        minZoom = lineConfig.minZoom,
        color = trunkColor,
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            lineConfig.minZoom to const(0f),
            fadeEnd to const(lineConfig.opacity),
        ),
        width = interpolate(
            type = linear(),
            input = zoom(),
            lineConfig.minZoom to const(lineConfig.widthAtCityZoom),
            13.5f to const(lineConfig.widthAtNeighborhoodZoom),
            17f to const(lineConfig.widthAtStreetZoom),
        ),
    )
}

@Composable
@MaplibreComposable
private fun SitpStopsLayer(
    source: GeoJsonSource,
    sitpColor: Color,
    strokeColor: Color,
) {
    val sitpConfig    = TransitOverlayConfig.Sitp
    val outlineConfig = TransitOverlayConfig.DotOutline
    val sitpFadeEnd   = sitpConfig.appearAtZoom + sitpConfig.fadeInOverZoomLevels

    val sitpOpacity = interpolate(
        type = linear(),
        input = zoom(),
        sitpConfig.appearAtZoom to const(0f),
        sitpFadeEnd to const(sitpConfig.maxOpacity),
    )

    CircleLayer(
        id = LAYER_SITP_STOPS,
        source = source,
        minZoom = sitpConfig.appearAtZoom,
        color = const(sitpColor),
        strokeColor = const(strokeColor),
        opacity = sitpOpacity,
        strokeOpacity = sitpOpacity,
        radius = interpolate(
            type = exponential(sitpConfig.radiusScaleCurve),
            input = zoom(),
            sitpConfig.appearAtZoom to const(sitpConfig.radiusWhenAppearing),
            16f to const(sitpConfig.radiusAtZoom16),
            17.5f to const(sitpConfig.radiusAtZoom17_5),
            19f to const(sitpConfig.radiusAtZoom19),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            sitpConfig.appearAtZoom to const(outlineConfig.widthAtCityZoom),
            17f to const(outlineConfig.widthAtNeighborhoodZoom),
            19f to const(outlineConfig.widthAtStreetZoom),
        ),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioFootprintLayers(
    source: GeoJsonSource,
    colors: TransitColors,
    isDark: Boolean,
    selectedStationKey: String?,
) {
    val footprintConfig   = TransitOverlayConfig.TransMilenio.Footprint
    val footprintFadeEnd  = footprintConfig.appearAtZoom + footprintConfig.fadeInOverZoomLevels
    val structureOpacity  = if (isDark) footprintConfig.structureOpacityDark else footprintConfig.structureOpacityLight
    val entranceOpacity   = if (isDark) footprintConfig.entranceOpacityDark else footprintConfig.entranceOpacityLight
    val walkwayOpacity    = if (isDark) footprintConfig.walkwayOpacityDark else footprintConfig.walkwayOpacityLight
    val tunnelFillOpacity = if (isDark) footprintConfig.tunnelFillOpacityDark else footprintConfig.tunnelFillOpacityLight

    val categoryExpr = feature["category"].asString(const(""))

    val outlineOpacity = interpolate(
        type = linear(),
        input = zoom(),
        footprintConfig.appearAtZoom to const(0f),
        footprintFadeEnd to const(footprintConfig.outlineOpacity),
    )
    val outlineWidth = interpolate(
        type = linear(),
        input = zoom(),
        footprintConfig.appearAtZoom to const(footprintConfig.outlineWidthMin),
        18f to const(footprintConfig.outlineWidthMax),
    )

    // 1. Underground transfer tunnels & inter-trunk links: flat 2D (no 3D height) with dashed outline
    //    drawn underneath all elevated station structures.
    FillLayer(
        id = LAYER_TM_TUNNEL_FILL,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = categoryExpr eq const("tunnel"),
        color = const(colors.tunnel),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            footprintConfig.appearAtZoom to const(0f),
            footprintFadeEnd to const(tunnelFillOpacity),
        ),
    )

    LineLayer(
        id = LAYER_TM_TUNNEL_OUTLINE,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = categoryExpr eq const("tunnel"),
        color = const(colors.tunnel),
        dasharray = const(footprintConfig.tunnelDashPattern),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            footprintConfig.appearAtZoom to const(0f),
            footprintFadeEnd to const(footprintConfig.tunnelOutlineOpacity),
        ),
        width = outlineWidth,
    )

    // 2. Crisp base ground outlines underneath every elevated 3D area, color-coded by area type.
    LineLayer(
        id = LAYER_TM_FOOTPRINT_OUTLINE,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = categoryExpr neq const("tunnel"),
        color = switch(
            input = categoryExpr,
            case(label = "platform", output = const(colors.platform)),
            case(label = "building", output = const(colors.building)),
            case(label = "entrance", output = const(colors.entrance)),
            case(label = "walkway", output = const(colors.walkwayOutline)),
            fallback = const(colors.wagon),
        ),
        opacity = outlineOpacity,
        width = outlineWidth,
    )

    // 3. Low covered internal walkways between wagons (`Transicion`, 2.2m).
    FillExtrusionLayer(
        id = LAYER_TM_WALKWAY_3D,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = categoryExpr eq const("walkway"),
        color = const(colors.walkway),
        height = feature["heightMeters"].asNumber(const(2.2f)),
        verticalGradient = const(true),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            footprintConfig.appearAtZoom to const(0f),
            footprintFadeEnd to const(walkwayOpacity),
        ),
    )

    // 4. Main elevated structures: wagons (4.2m, red), platforms (4.8m, amber), buildings (6.5m, indigo).
    FillExtrusionLayer(
        id = LAYER_TM_STRUCTURE_3D,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = any(
            categoryExpr eq const("wagon"),
            categoryExpr eq const("platform"),
            categoryExpr eq const("building"),
        ),
        color = switch(
            input = categoryExpr,
            case(label = "platform", output = const(colors.platform)),
            case(label = "building", output = const(colors.building)),
            fallback = const(colors.wagon),
        ),
        height = feature["heightMeters"].asNumber(const(4.2f)),
        verticalGradient = const(true),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            footprintConfig.appearAtZoom to const(0f),
            footprintFadeEnd to const(structureOpacity),
        ),
    )

    // 5. Station entrances & turnstile zones (`Entrada` + `Conexa`, 3.6m, Material 3 `tertiary`).
    FillExtrusionLayer(
        id = LAYER_TM_ENTRANCE_3D,
        source = source,
        minZoom = footprintConfig.appearAtZoom,
        filter = categoryExpr eq const("entrance"),
        color = const(colors.entrance),
        height = feature["heightMeters"].asNumber(const(3.6f)),
        verticalGradient = const(true),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            footprintConfig.appearAtZoom to const(0f),
            footprintFadeEnd to const(entranceOpacity),
        ),
    )

    if (selectedStationKey != null) {
        val selectedFilter = feature["stationKey"].asString(const("")) eq const(selectedStationKey)

        LineLayer(
            id = LAYER_TM_SELECTED_OUTLINE,
            source = source,
            minZoom = footprintConfig.appearAtZoom,
            filter = selectedFilter,
            color = const(colors.selectedHighlight),
            width = const(footprintConfig.selectedOutlineWidth),
        )

        FillExtrusionLayer(
            id = LAYER_TM_SELECTED_EXTRUSION,
            source = source,
            minZoom = footprintConfig.appearAtZoom,
            filter = selectedFilter and (categoryExpr neq const("tunnel")),
            color = const(colors.selectedHighlight),
            height = feature["heightMeters"].asNumber(const(4.2f)),
            verticalGradient = const(true),
            opacity = const(footprintConfig.selectedExtrusionOpacity),
        )
    }
}

@Composable
@MaplibreComposable
private fun TransMilenioOverviewDotLayers(
    source: GeoJsonSource,
    fallbackColor: Color,
    strokeColor: Color,
) {
    val tmConfig        = TransitOverlayConfig.TransMilenio
    val footprintConfig = TransitOverlayConfig.TransMilenio.Footprint
    val outlineConfig   = TransitOverlayConfig.DotOutline

    val dotFadeInEnd = (tmConfig.stationDotMinZoom + tmConfig.dotFadeInOverZoomLevels)
        .coerceAtMost(footprintConfig.appearAtZoom - 0.1f)
    val footprintFadeEnd = footprintConfig.appearAtZoom + footprintConfig.fadeInOverZoomLevels

    val stationZoneColor = TransitZoneColors.colorExpression(
        zoneLetter = feature["zoneLetter"].asString(const("")),
        fallback = fallbackColor,
    )

    val overviewOpacity = interpolate(
        type = linear(),
        input = zoom(),
        tmConfig.stationDotMinZoom to const(0f),
        dotFadeInEnd to const(1f),
        footprintConfig.appearAtZoom to const(1f),
        footprintFadeEnd to const(0f),
    )

    val fallbackOpacity = interpolate(
        type = linear(),
        input = zoom(),
        tmConfig.stationDotMinZoom to const(0f),
        dotFadeInEnd to const(1f),
    )

    // Stations with real polygon footprints fade in smoothly and dissolve once footprints render.
    CircleLayer(
        id = LAYER_TM_STATIONS_OVERVIEW,
        source = source,
        minZoom = tmConfig.stationDotMinZoom,
        maxZoom = footprintFadeEnd,
        filter = feature["hasFootprint"].asBoolean(const(false)) eq const(true),
        color = stationZoneColor,
        strokeColor = const(strokeColor),
        opacity = overviewOpacity,
        strokeOpacity = overviewOpacity,
        radius = interpolate(
            type = exponential(tmConfig.radiusScaleCurve),
            input = zoom(),
            tmConfig.stationDotMinZoom to const(tmConfig.stationRadiusAtMinZoom),
            13f to const(tmConfig.stationRadiusAtZoom13),
            footprintFadeEnd to const(tmConfig.stationRadiusBeforeFootprint),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            tmConfig.stationDotMinZoom to const(outlineConfig.widthAtCityZoom),
            footprintFadeEnd to const(outlineConfig.widthAtNeighborhoodZoom),
        ),
    )

    // Active stations lacking GIS polygon geometry stay visible as smoothly scaled dots.
    CircleLayer(
        id = LAYER_TM_STATIONS_FALLBACK,
        source = source,
        minZoom = tmConfig.stationDotMinZoom,
        filter = feature["hasFootprint"].asBoolean(const(false)) eq const(false),
        color = stationZoneColor,
        strokeColor = const(strokeColor),
        opacity = fallbackOpacity,
        strokeOpacity = fallbackOpacity,
        radius = interpolate(
            type = exponential(tmConfig.radiusScaleCurve),
            input = zoom(),
            tmConfig.stationDotMinZoom to const(tmConfig.stationRadiusAtMinZoom),
            13f to const(tmConfig.stationRadiusAtZoom13),
            footprintFadeEnd to const(tmConfig.stationRadiusBeforeFootprint),
            18f to const(tmConfig.fallbackStationRadiusAtStreet),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            tmConfig.stationDotMinZoom to const(outlineConfig.widthAtCityZoom),
            footprintFadeEnd to const(outlineConfig.widthAtNeighborhoodZoom),
            18f to const(outlineConfig.widthAtStreetZoom),
        ),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioWagonLabelLayer(
    source: GeoJsonSource,
    tmColor: Color,
    labelColor: Color,
) {
    val labelConfig = TransitOverlayConfig.TransMilenio.WagonLabels
    val fadeEnd     = labelConfig.appearAtZoom + labelConfig.fadeInOverZoomLevels

    SymbolLayer(
        id = LAYER_TM_WAGON_LABELS,
        source = source,
        minZoom = labelConfig.appearAtZoom,
        textField = feature["label"].asString(const("")).cast(),
        textFont = const(listOf(TRANSIT_LABEL_FONT_BOLD)),
        textColor = const(labelColor),
        textHaloColor = const(tmColor),
        textHaloWidth = const(labelConfig.haloWidth),
        textSize = interpolate(
            type = linear(),
            input = zoom(),
            labelConfig.appearAtZoom to const(labelConfig.textSizeMin),
            16.5f to const(labelConfig.textSizeMid),
            18.5f to const(labelConfig.textSizeMax),
        ),
        textOpacity = interpolate(
            type = linear(),
            input = zoom(),
            labelConfig.appearAtZoom to const(0f),
            fadeEnd to const(1f),
        ),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioZoneBadgeLayers(
    source: GeoJsonSource,
    fallbackColor: Color,
    strokeColor: Color,
) {
    val badgeConfig = TransitOverlayConfig.TransMilenio.ZoneBadges
    val fadeEnd     = badgeConfig.appearAtZoom + badgeConfig.fadeInOverZoomLevels
    val badgeOffset = DpOffset(0.dp, badgeConfig.verticalOffset)
    val zoneLetter  = feature["zoneLetter"].asString(const(""))

    val badgeOpacity = interpolate(
        type = linear(),
        input = zoom(),
        badgeConfig.appearAtZoom to const(0f),
        fadeEnd to const(1f),
    )

    CircleLayer(
        id = LAYER_TM_ZONE_BADGE_CIRCLES,
        source = source,
        minZoom = badgeConfig.appearAtZoom,
        color = TransitZoneColors.colorExpression(zoneLetter, fallback = fallbackColor),
        strokeColor = const(strokeColor),
        strokeWidth = const(badgeConfig.strokeWidth),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            badgeConfig.appearAtZoom to const(badgeConfig.badgeRadiusMin),
            18f to const(badgeConfig.badgeRadiusMax),
        ),
        opacity = badgeOpacity,
        strokeOpacity = badgeOpacity,
        translate = const(badgeOffset),
        translateAnchor = const(TranslateAnchor.Viewport),
    )

    SymbolLayer(
        id = LAYER_TM_ZONE_BADGE_LABELS,
        source = source,
        minZoom = badgeConfig.appearAtZoom,
        textField = zoneLetter.cast(),
        textFont = const(listOf(TRANSIT_LABEL_FONT_BOLD)),
        textColor = TransitZoneColors.onColorExpression(zoneLetter),
        textSize = interpolate(
            type = linear(),
            input = zoom(),
            badgeConfig.appearAtZoom to const(badgeConfig.textSizeMin),
            18f to const(badgeConfig.textSizeMax),
        ),
        textOpacity = badgeOpacity,
        textTranslate = const(badgeOffset),
        textTranslateAnchor = const(TranslateAnchor.Viewport),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioAmenityLayers(
    source: GeoJsonSource,
    badgeColor: Color,
    badgeStrokeColor: Color,
    iconColor: Color,
) {
    val amenityConfig = TransitOverlayConfig.TransMilenio.Amenities
    val fadeEnd       = amenityConfig.appearAtZoom + amenityConfig.fadeInOverZoomLevels
    val iconDpSize    = DpSize(amenityConfig.iconSize, amenityConfig.iconSize)
    val iconTint      = ColorFilter.tint(iconColor)

    val bikeImage = image(
        value = rememberVectorPainter(Icons.Rounded.PedalBike),
        size = iconDpSize,
        drawAsSdf = false,
        colorFilter = iconTint,
    )
    val wifiImage = image(
        value = rememberVectorPainter(Icons.Rounded.Wifi),
        size = iconDpSize,
        drawAsSdf = false,
        colorFilter = iconTint,
    )

    val amenityOpacity = interpolate(
        type = linear(),
        input = zoom(),
        amenityConfig.appearAtZoom to const(0f),
        fadeEnd to const(1f),
    )
    val badgeRadius = interpolate(
        type = linear(),
        input = zoom(),
        amenityConfig.appearAtZoom to const(amenityConfig.badgeRadiusMin),
        18f to const(amenityConfig.badgeRadiusMax),
    )

    val centerOffset = DpOffset(0.dp, amenityConfig.verticalOffset)
    val leftOffset   = DpOffset(-amenityConfig.pairedOffsetX, amenityConfig.verticalOffset)
    val rightOffset  = DpOffset(amenityConfig.pairedOffsetX, amenityConfig.verticalOffset)

    val centerFilter = feature["slot"].asString(const("")) eq const("center")
    val leftFilter   = feature["slot"].asString(const("")) eq const("left")
    val rightFilter  = feature["slot"].asString(const("")) eq const("right")
    val bikeFilter   = feature["amenity"].asString(const("")) eq const("bike")
    val wifiFilter   = feature["amenity"].asString(const("")) eq const("wifi")

    AmenityBadgeCircleLayer(
        id = LAYER_TM_AMENITY_BADGE_CENTER,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = centerFilter,
        offset = centerOffset,
        badgeColor = badgeColor,
        badgeStrokeColor = badgeStrokeColor,
        strokeWidth = amenityConfig.badgeStrokeWidth,
        radius = badgeRadius,
        opacity = amenityOpacity,
    )
    AmenityBadgeCircleLayer(
        id = LAYER_TM_AMENITY_BADGE_LEFT,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = leftFilter,
        offset = leftOffset,
        badgeColor = badgeColor,
        badgeStrokeColor = badgeStrokeColor,
        strokeWidth = amenityConfig.badgeStrokeWidth,
        radius = badgeRadius,
        opacity = amenityOpacity,
    )
    AmenityBadgeCircleLayer(
        id = LAYER_TM_AMENITY_BADGE_RIGHT,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = rightFilter,
        offset = rightOffset,
        badgeColor = badgeColor,
        badgeStrokeColor = badgeStrokeColor,
        strokeWidth = amenityConfig.badgeStrokeWidth,
        radius = badgeRadius,
        opacity = amenityOpacity,
    )

    AmenityIconSymbolLayer(
        id = LAYER_TM_AMENITY_BIKE_CENTER,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = bikeFilter and centerFilter,
        iconImage = bikeImage,
        offset = centerOffset,
        opacity = amenityOpacity,
    )
    AmenityIconSymbolLayer(
        id = LAYER_TM_AMENITY_BIKE_LEFT,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = bikeFilter and leftFilter,
        iconImage = bikeImage,
        offset = leftOffset,
        opacity = amenityOpacity,
    )
    AmenityIconSymbolLayer(
        id = LAYER_TM_AMENITY_WIFI_CENTER,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = wifiFilter and centerFilter,
        iconImage = wifiImage,
        offset = centerOffset,
        opacity = amenityOpacity,
    )
    AmenityIconSymbolLayer(
        id = LAYER_TM_AMENITY_WIFI_RIGHT,
        source = source,
        minZoom = amenityConfig.appearAtZoom,
        filter = wifiFilter and rightFilter,
        iconImage = wifiImage,
        offset = rightOffset,
        opacity = amenityOpacity,
    )
}

@Composable
@MaplibreComposable
private fun AmenityBadgeCircleLayer(
    id: String,
    source: GeoJsonSource,
    minZoom: Float,
    filter: Expression<BooleanValue>,
    offset: DpOffset,
    badgeColor: Color,
    badgeStrokeColor: Color,
    strokeWidth: Dp,
    radius: Expression<DpValue>,
    opacity: Expression<FloatValue>,
) {
    CircleLayer(
        id = id,
        source = source,
        minZoom = minZoom,
        filter = filter,
        color = const(badgeColor),
        strokeColor = const(badgeStrokeColor),
        strokeWidth = const(strokeWidth),
        radius = radius,
        opacity = opacity,
        strokeOpacity = opacity,
        translate = const(offset),
        translateAnchor = const(TranslateAnchor.Viewport),
    )
}

@Composable
@MaplibreComposable
private fun AmenityIconSymbolLayer(
    id: String,
    source: GeoJsonSource,
    minZoom: Float,
    filter: Expression<BooleanValue>,
    iconImage: Expression<ImageValue>,
    offset: DpOffset,
    opacity: Expression<FloatValue>,
) {
    SymbolLayer(
        id = id,
        source = source,
        minZoom = minZoom,
        filter = filter,
        iconImage = iconImage,
        iconOpacity = opacity,
        iconTranslate = const(offset),
        iconTranslateAnchor = const(TranslateAnchor.Viewport),
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )
}
