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
import androidx.compose.ui.unit.sp

import org.maplibre.compose.expressions.value.TranslateAnchor
import org.maplibre.compose.expressions.value.BooleanValue
import org.maplibre.compose.expressions.value.FloatValue
import org.maplibre.compose.expressions.value.ImageValue
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.DpValue
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.convertToColor
import org.maplibre.compose.expressions.dsl.interpolate
import org.maplibre.compose.expressions.dsl.exponential
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.condition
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

import com.feraxhp.tlr.transit.SelectionGeoJsonBundle
import com.feraxhp.tlr.transit.TransitGeoJsonBundle


private const val LAYER_SITP_ZONES_FILL          = "tlr_sitp_zones_fill"
private const val LAYER_SITP_ZONES_OUTLINE       = "tlr_sitp_zones_outline"
private const val LAYER_SITP_ZONES_LABELS        = "tlr_sitp_zones_labels"
private const val LAYER_TM_TRUNK_LINES           = "tlr_tm_trunk_lines"
private const val LAYER_SELECTION_RADIUS_FILL    = "tlr_selection_radius_fill"
private const val LAYER_SELECTION_RADIUS_OUTLINE = "tlr_selection_radius_outline"
private const val LAYER_SELECTION_WALK_LINE      = "tlr_selection_walk_line"
private const val LAYER_SELECTION_ROUTE_CASING   = "tlr_selection_route_casing"
private const val LAYER_SELECTION_ROUTE_TRANSFER = "tlr_selection_route_transfer"
private const val LAYER_SELECTION_ROUTE_DIRECT   = "tlr_selection_route_direct"
private const val LAYER_SELECTION_PIN_HALO       = "tlr_selection_pin_halo"
private const val LAYER_SELECTION_PIN_CORE       = "tlr_selection_pin_core"
private const val LAYER_SELECTION_PIN_LABEL      = "tlr_selection_pin_label"
private const val LAYER_SITP_STOPS               = "tlr_sitp_stops"
private const val LAYER_TM_TUNNEL_FILL           = "tlr_tm_tunnel_fill"
private const val LAYER_TM_TUNNEL_OUTLINE        = "tlr_tm_tunnel_outline"
private const val LAYER_TM_FOOTPRINT_OUTLINE     = "tlr_tm_footprint_outlines"
private const val LAYER_TM_WALKWAY_3D            = "tlr_tm_walkways_3d"
private const val LAYER_TM_STRUCTURE_3D          = "tlr_tm_structures_3d"
private const val LAYER_TM_ENTRANCE_3D           = "tlr_tm_entrances_3d"
private const val LAYER_TM_TRANSFER_OUTLINE      = "tlr_tm_transfer_outline"
private const val LAYER_TM_TRANSFER_EXTRUSION    = "tlr_tm_transfer_extrusion"
private const val LAYER_TM_SELECTED_OUTLINE      = "tlr_tm_selected_outline"
private const val LAYER_TM_SELECTED_EXTRUSION    = "tlr_tm_selected_extrusion"
private const val LAYER_TM_STATIONS_OVERVIEW     = "tlr_tm_stations_overview"
private const val LAYER_TM_STATIONS_FALLBACK     = "tlr_tm_stations_fallback"
private const val LAYER_SELECTION_ROUTE_STOPS    = "tlr_selection_route_stops"
private const val LAYER_SELECTION_TRANSFER_HALO  = "tlr_selection_transfer_halo"
private const val LAYER_SELECTION_TRANSFER_CORE  = "tlr_selection_transfer_core"
private const val LAYER_SELECTION_SELECTED_HALO  = "tlr_selection_selected_halo"
private const val LAYER_SELECTION_SELECTED_CORE  = "tlr_selection_selected_core"
private const val LAYER_TM_WAGON_LABELS          = "tlr_tm_wagon_labels"
private const val LAYER_TM_ZONE_BADGE_CIRCLES    = "tlr_tm_zone_badge_circles"
private const val LAYER_TM_ZONE_BADGE_LABELS     = "tlr_tm_zone_badge_labels"
private const val LAYER_TM_AMENITY_BADGE_CENTER  = "tlr_tm_amenity_badge_center"
private const val LAYER_TM_AMENITY_BADGE_LEFT    = "tlr_tm_amenity_badge_left"
private const val LAYER_TM_AMENITY_BADGE_RIGHT   = "tlr_tm_amenity_badge_right"
private const val LAYER_TM_AMENITY_BIKE_CENTER   = "tlr_tm_amenity_bike_center"
private const val LAYER_TM_AMENITY_BIKE_LEFT     = "tlr_tm_amenity_bike_left"
private const val LAYER_TM_AMENITY_WIFI_CENTER   = "tlr_tm_amenity_wifi_center"
private const val LAYER_TM_AMENITY_WIFI_RIGHT    = "tlr_tm_amenity_wifi_right"
private const val LAYER_USER_LOCATION_HALO       = "tlr_user_location_halo"
private const val LAYER_USER_LOCATION_CORE       = "tlr_user_location_core"

private const val EMPTY_GEOJSON                  = """{"type":"FeatureCollection","features":[]}"""

/**
 * Layer IDs queried on map tap to resolve a tapped TransMilenio station or SITP stop.
 *
 * Includes highlighted route/transfer stops so stations along active trajectories stay
 * tappable even at zoomed-out camera levels where base SITP dots are hidden.
 */
val INTERACTIVE_TRANSIT_LAYER_IDS: Set<String> = setOf(
    LAYER_SELECTION_SELECTED_CORE,
    LAYER_SELECTION_TRANSFER_CORE,
    LAYER_SELECTION_ROUTE_STOPS,
    LAYER_TM_ZONE_BADGE_CIRCLES,
    LAYER_TM_ZONE_BADGE_LABELS,
    LAYER_TM_WAGON_LABELS,
    LAYER_TM_AMENITY_BADGE_CENTER,
    LAYER_TM_AMENITY_BADGE_LEFT,
    LAYER_TM_AMENITY_BADGE_RIGHT,
    LAYER_TM_STATIONS_OVERVIEW,
    LAYER_TM_STATIONS_FALLBACK,
    LAYER_TM_STRUCTURE_3D,
    LAYER_TM_ENTRANCE_3D,
    LAYER_TM_WALKWAY_3D,
    LAYER_TM_TUNNEL_FILL,
    LAYER_SITP_STOPS,
)

/**
 * Interactive layer subset excluding base SITP stops, used when the user's first selected
 * station is TransMilenio so SITP stops stay hidden and non-interactive.
 */
val INTERACTIVE_TM_LAYER_IDS: Set<String> = INTERACTIVE_TRANSIT_LAYER_IDS - LAYER_SITP_STOPS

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
    val transferHighlight: Color,
    val originZone: Color,
    val sitp: Color,
    val userLocation: Color,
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
    showTrunkLines: Boolean = true,
    showSitpStops: Boolean = true,
    loadDetailedStations: Boolean = true,
    loadSitpStops: Boolean = true,
    visualSettings: MapVisualSettings = MapVisualSettings(),
    userLocationGeoJson: String = EMPTY_GEOJSON,
    selectionBundle: SelectionGeoJsonBundle = SelectionGeoJsonBundle(),
    selectedTmStationKeys: Set<String> = emptySet(),
    transferTmStationKeys: Set<String> = emptySet(),
) {
    val safeSettings          = visualSettings.sanitized()
    val showBadges            = loadDetailedStations && safeSettings.showStationBadges
    val sitpZonesSource       = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showSitpZones) bundle.sitpZonesJson else EMPTY_GEOJSON))
    val sitpZoneLabelsSource  = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showSitpZones) bundle.sitpZoneLabelsJson else EMPTY_GEOJSON))
    val tmTrunkLinesSource    = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showTrunkLines) bundle.tmTrunkLinesJson else EMPTY_GEOJSON))
    val selectionRadiusSource = rememberGeoJsonSource(data = GeoJsonData.JsonString(selectionBundle.radiusJson))
    val selectionWalkSource   = rememberGeoJsonSource(data = GeoJsonData.JsonString(selectionBundle.walkJson))
    val selectionRoutesSource = rememberGeoJsonSource(data = GeoJsonData.JsonString(selectionBundle.routesJson))
    val selectionStopsSource  = rememberGeoJsonSource(data = GeoJsonData.JsonString(selectionBundle.stopsJson))
    val selectionPinsSource   = rememberGeoJsonSource(data = GeoJsonData.JsonString(selectionBundle.pinsJson))
    val sitpSource            = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showSitpStops && loadSitpStops) bundle.sitpStopsJson else EMPTY_GEOJSON))
    val tmOverviewSource      = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.tmOverviewJson))
    val tmGeometrySource      = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (loadDetailedStations) bundle.tmGeometryJson else EMPTY_GEOJSON))
    val tmWagonLabelsSource   = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (loadDetailedStations) bundle.tmWagonLabelsJson else EMPTY_GEOJSON))
    val tmZoneBadgesSource    = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showBadges) bundle.tmZoneBadgesJson else EMPTY_GEOJSON))
    val tmAmenitiesSource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(if (showBadges) bundle.tmAmenitiesJson else EMPTY_GEOJSON))
    val userLocationSource    = rememberGeoJsonSource(data = GeoJsonData.JsonString(userLocationGeoJson))

    SitpZonesOverlayLayers(
        zonesSource = sitpZonesSource,
        labelsSource = sitpZoneLabelsSource,
        visible = showSitpZones,
        fillOpacity = safeSettings.sitpZonesOpacity,
        fallbackColor = colors.sitp,
        labelTextColor = colors.zoneLabelText,
        labelHaloColor = colors.dotHalo,
    )

    TransMilenioTrunkLinesLayer(
        source = tmTrunkLinesSource,
        visible = showTrunkLines,
        lineOpacity = safeSettings.trunkLinesOpacity,
        fallbackColor = colors.wagon,
    )

    SelectionRadiusLayers(
        source = selectionRadiusSource,
        originColor = colors.originZone,
        destinationColor = colors.sitp,
    )

    SelectionWalkConnectorLayers(
        source = selectionWalkSource,
        originColor = colors.originZone,
        destinationColor = colors.sitp,
    )

    SelectionRouteLayers(
        source = selectionRoutesSource,
        casingColor = colors.dotHalo,
        fallbackColor = colors.sitp,
    )

    SitpStopsLayer(
        source = sitpSource,
        visible = showSitpStops && loadSitpStops,
        appearAtZoom = safeSettings.sitpStopsMinZoom,
        sitpColor = colors.sitp,
        strokeColor = colors.dotHalo,
    )

    TransMilenioFootprintLayers(
        source = tmGeometrySource,
        colors = colors,
        isDark = isDark,
        appearAtZoom = safeSettings.footprints3dMinZoom,
        enable3dExtrusions = safeSettings.show3dBuildings,
        selectedStationKeys = selectedTmStationKeys,
        transferStationKeys = transferTmStationKeys,
    )

    TransMilenioOverviewDotLayers(
        source = tmOverviewSource,
        stationMinZoom = safeSettings.tmStationsMinZoom,
        footprintAppearZoom = safeSettings.footprints3dMinZoom,
        fallbackColor = colors.wagon,
        strokeColor = colors.dotHalo,
    )

    SelectionStopHighlightLayers(
        source = selectionStopsSource,
        colors = colors,
    )

    TransMilenioWagonLabelLayer(
        source = tmWagonLabelsSource,
        tmColor = colors.wagon,
        labelColor = colors.wagonLabel,
    )

    TransMilenioZoneBadgeLayers(
        source = tmZoneBadgesSource,
        visible = showBadges,
        fallbackColor = colors.wagon,
        strokeColor = colors.dotHalo,
    )

    if (showBadges) {
        TransMilenioAmenityLayers(
            source = tmAmenitiesSource,
            badgeColor = colors.amenityBadge,
            badgeStrokeColor = colors.amenityBadgeStroke,
            iconColor = colors.amenityIcon,
        )
    }

    UserLocationLayers(
        source = userLocationSource,
        dotColor = colors.userLocation,
        strokeColor = colors.dotHalo,
    )

    SelectionPointPinLayers(
        source = selectionPinsSource,
        originColor = colors.originZone,
        destinationColor = colors.sitp,
        haloColor = colors.dotHalo,
    )
}

@Composable
@MaplibreComposable
private fun SitpZonesOverlayLayers(
    zonesSource: GeoJsonSource,
    labelsSource: GeoJsonSource,
    visible: Boolean,
    fillOpacity: Float,
    fallbackColor: Color,
    labelTextColor: Color,
    labelHaloColor: Color,
) {
    val zonesConfig = TransitOverlayConfig.Sitp.Zones
    val scaledOutlineOpacity = (
        (fillOpacity / zonesConfig.fillOpacity.coerceAtLeast(0.05f)) * zonesConfig.outlineOpacity
    ).coerceIn(0.18f, 0.95f)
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
            zonesConfig.fadeOutStartZoom to const(fillOpacity),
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
            zonesConfig.fadeOutStartZoom to const(scaledOutlineOpacity),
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
        textFont = const(listOf(MapFonts.SEMI_BOLD)),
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
    visible: Boolean,
    lineOpacity: Float,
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
        visible = visible,
        minZoom = lineConfig.minZoom,
        color = trunkColor,
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            lineConfig.minZoom to const(0f),
            fadeEnd to const(lineOpacity),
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
    visible: Boolean,
    appearAtZoom: Float,
    sitpColor: Color,
    strokeColor: Color,
) {
    val sitpConfig    = TransitOverlayConfig.Sitp
    val outlineConfig = TransitOverlayConfig.DotOutline
    val safeAppear    = appearAtZoom.coerceIn(MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE)
    val sitpFadeEnd   = safeAppear + sitpConfig.fadeInOverZoomLevels

    val sitpOpacity = interpolate(
        type = linear(),
        input = zoom(),
        safeAppear to const(0f),
        sitpFadeEnd to const(sitpConfig.maxOpacity),
    )

    CircleLayer(
        id = LAYER_SITP_STOPS,
        source = source,
        visible = visible,
        minZoom = safeAppear,
        color = const(sitpColor),
        strokeColor = const(strokeColor),
        opacity = sitpOpacity,
        strokeOpacity = sitpOpacity,
        radius = interpolate(
            type = exponential(sitpConfig.radiusScaleCurve),
            input = zoom(),
            safeAppear to const(sitpConfig.radiusWhenAppearing),
            16f to const(sitpConfig.radiusAtZoom16),
            17.5f to const(sitpConfig.radiusAtZoom17_5),
            19f to const(sitpConfig.radiusAtZoom19),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(outlineConfig.widthAtCityZoom),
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
    appearAtZoom: Float,
    enable3dExtrusions: Boolean,
    selectedStationKeys: Set<String>,
    transferStationKeys: Set<String>,
) {
    val footprintConfig   = TransitOverlayConfig.TransMilenio.Footprint
    val safeAppear        = appearAtZoom.coerceIn(MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE)
    val footprintFadeEnd  = safeAppear + footprintConfig.fadeInOverZoomLevels
    val structureOpacity  = if (isDark) footprintConfig.structureOpacityDark else footprintConfig.structureOpacityLight
    val entranceOpacity   = if (isDark) footprintConfig.entranceOpacityDark else footprintConfig.entranceOpacityLight
    val walkwayOpacity    = if (isDark) footprintConfig.walkwayOpacityDark else footprintConfig.walkwayOpacityLight
    val tunnelFillOpacity = if (isDark) footprintConfig.tunnelFillOpacityDark else footprintConfig.tunnelFillOpacityLight

    val categoryExpr = feature["category"].asString(const(""))

    val outlineOpacity = interpolate(
        type = linear(),
        input = zoom(),
        safeAppear to const(0f),
        footprintFadeEnd to const(footprintConfig.outlineOpacity),
    )
    val outlineWidth = interpolate(
        type = linear(),
        input = zoom(),
        safeAppear to const(footprintConfig.outlineWidthMin),
        18f to const(footprintConfig.outlineWidthMax),
    )

    // 1. Underground transfer tunnels & inter-trunk links: flat 2D (no 3D height) with dashed outline
    //    drawn underneath all elevated station structures.
    FillLayer(
        id = LAYER_TM_TUNNEL_FILL,
        source = source,
        minZoom = safeAppear,
        filter = categoryExpr eq const("tunnel"),
        color = const(colors.tunnel),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(0f),
            footprintFadeEnd to const(tunnelFillOpacity),
        ),
    )

    LineLayer(
        id = LAYER_TM_TUNNEL_OUTLINE,
        source = source,
        minZoom = safeAppear,
        filter = categoryExpr eq const("tunnel"),
        color = const(colors.tunnel),
        dasharray = const(footprintConfig.tunnelDashPattern),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(0f),
            footprintFadeEnd to const(footprintConfig.tunnelOutlineOpacity),
        ),
        width = outlineWidth,
    )

    // 2. Crisp base ground outlines underneath every elevated 3D area, color-coded by area type.
    LineLayer(
        id = LAYER_TM_FOOTPRINT_OUTLINE,
        source = source,
        minZoom = safeAppear,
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

    // 3. Low covered internal walkways between wagons (`Transicion`, 2.2m when 3D is active).
    FillExtrusionLayer(
        id = LAYER_TM_WALKWAY_3D,
        source = source,
        minZoom = safeAppear,
        filter = categoryExpr eq const("walkway"),
        color = const(colors.walkway),
        height = if (enable3dExtrusions) feature["heightMeters"].asNumber(const(2.2f)) else const(0f),
        verticalGradient = const(enable3dExtrusions),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(0f),
            footprintFadeEnd to const(walkwayOpacity),
        ),
    )

    // 4. Main elevated structures: wagons (4.2m, red), platforms (4.8m, amber), buildings (6.5m, indigo).
    FillExtrusionLayer(
        id = LAYER_TM_STRUCTURE_3D,
        source = source,
        minZoom = safeAppear,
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
        height = if (enable3dExtrusions) feature["heightMeters"].asNumber(const(4.2f)) else const(0f),
        verticalGradient = const(enable3dExtrusions),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(0f),
            footprintFadeEnd to const(structureOpacity),
        ),
    )

    // 5. Station entrances & turnstile zones (`Entrada` + `Conexa`, 3.6m, Material 3 `tertiary`).
    FillExtrusionLayer(
        id = LAYER_TM_ENTRANCE_3D,
        source = source,
        minZoom = safeAppear,
        filter = categoryExpr eq const("entrance"),
        color = const(colors.entrance),
        height = if (enable3dExtrusions) feature["heightMeters"].asNumber(const(3.6f)) else const(0f),
        verticalGradient = const(enable3dExtrusions),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            safeAppear to const(0f),
            footprintFadeEnd to const(entranceOpacity),
        ),
    )

    if (transferStationKeys.isNotEmpty()) {
        val transferFilter = matchAnyStationKey(transferStationKeys)

        LineLayer(
            id = LAYER_TM_TRANSFER_OUTLINE,
            source = source,
            minZoom = safeAppear,
            filter = transferFilter,
            color = const(colors.transferHighlight),
            width = const(footprintConfig.selectedOutlineWidth),
        )

        FillExtrusionLayer(
            id = LAYER_TM_TRANSFER_EXTRUSION,
            source = source,
            minZoom = safeAppear,
            filter = transferFilter and (categoryExpr neq const("tunnel")),
            color = const(colors.transferHighlight),
            height = if (enable3dExtrusions) feature["heightMeters"].asNumber(const(4.2f)) else const(0f),
            verticalGradient = const(enable3dExtrusions),
            opacity = const(footprintConfig.selectedExtrusionOpacity),
        )
    }

    if (selectedStationKeys.isNotEmpty()) {
        val selectedFilter = matchAnyStationKey(selectedStationKeys)

        LineLayer(
            id = LAYER_TM_SELECTED_OUTLINE,
            source = source,
            minZoom = safeAppear,
            filter = selectedFilter,
            color = const(colors.selectedHighlight),
            width = const(footprintConfig.selectedOutlineWidth),
        )

        FillExtrusionLayer(
            id = LAYER_TM_SELECTED_EXTRUSION,
            source = source,
            minZoom = safeAppear,
            filter = selectedFilter and (categoryExpr neq const("tunnel")),
            color = const(colors.selectedHighlight),
            height = if (enable3dExtrusions) feature["heightMeters"].asNumber(const(4.2f)) else const(0f),
            verticalGradient = const(enable3dExtrusions),
            opacity = const(footprintConfig.selectedExtrusionOpacity),
        )
    }
}

private fun matchAnyStationKey(keys: Set<String>): Expression<BooleanValue> {
    val stationKeyExpr = feature["stationKey"].asString(const(""))
    val predicates     = keys.map { key -> stationKeyExpr eq const(key) }.toTypedArray()
    return any(*predicates)
}

/**
 * Renders active route trajectories with a crisp halo casing underneath and official
 * route-colored polylines on top (transfer routes slightly softer, direct/pinned routes bold).
 */
@Composable
@MaplibreComposable
private fun SelectionRouteLayers(
    source: GeoJsonSource,
    casingColor: Color,
    fallbackColor: Color,
) {
    val routeConfig = TransitOverlayConfig.Selection.Routes
    val routeColor  = feature["colorHex"].convertToColor(const(fallbackColor))
    val isDirect    = feature["isDirect"].asBoolean(const(true))

    LineLayer(
        id = LAYER_SELECTION_ROUTE_CASING,
        source = source,
        color = const(casingColor),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        opacity = const(routeConfig.casingOpacity),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(routeConfig.casingWidthAtCity),
            17f to const(routeConfig.casingWidthAtStreet),
        ),
    )

    LineLayer(
        id = LAYER_SELECTION_ROUTE_TRANSFER,
        source = source,
        filter = isDirect eq const(false),
        color = routeColor,
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        opacity = const(routeConfig.transferOpacity),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(routeConfig.transferWidthAtCity),
            17f to const(routeConfig.transferWidthAtStreet),
        ),
    )

    LineLayer(
        id = LAYER_SELECTION_ROUTE_DIRECT,
        source = source,
        filter = isDirect eq const(true),
        color = routeColor,
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        opacity = const(routeConfig.directOpacity),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(routeConfig.directWidthAtCity),
            17f to const(routeConfig.directWidthAtStreet),
        ),
    )
}

/**
 * Highlights stops along active routes, intersecting transfer stations (amber beacon),
 * and selected stations (accent beacon) across all zoom levels.
 */
@Composable
@MaplibreComposable
private fun SelectionStopHighlightLayers(
    source: GeoJsonSource,
    colors: TransitColors,
) {
    val stopsConfig = TransitOverlayConfig.Selection.Stops
    val roleExpr    = feature["role"].asString(const(""))
    val isTmExpr    = feature["isTm"].asBoolean(const(false))

    // 1. Intermediate stops served by the active routes.
    CircleLayer(
        id = LAYER_SELECTION_ROUTE_STOPS,
        source = source,
        filter = roleExpr eq const("route_stop"),
        color = switch(
            condition(test = isTmExpr, output = const(colors.wagon)),
            fallback = const(colors.sitp),
        ),
        strokeColor = const(colors.dotHalo),
        strokeWidth = const(stopsConfig.routeStopStrokeWidth),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(stopsConfig.routeStopRadiusAtCity),
            17f to const(stopsConfig.routeStopRadiusAtStreet),
        ),
    )

    // 2. Intersecting transfer stations where routes meet (distinctive amber dual-ring).
    CircleLayer(
        id = LAYER_SELECTION_TRANSFER_HALO,
        source = source,
        filter = roleExpr eq const("transfer"),
        color = const(colors.transferHighlight),
        opacity = const(stopsConfig.transferHaloOpacity),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(stopsConfig.transferHaloRadiusAtCity),
            17f to const(stopsConfig.transferHaloRadiusAtStreet),
        ),
    )

    CircleLayer(
        id = LAYER_SELECTION_TRANSFER_CORE,
        source = source,
        filter = roleExpr eq const("transfer"),
        color = const(colors.transferHighlight),
        strokeColor = const(colors.dotHalo),
        strokeWidth = const(stopsConfig.transferCoreStrokeWidth),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(stopsConfig.transferCoreRadiusAtCity),
            17f to const(stopsConfig.transferCoreRadiusAtStreet),
        ),
    )

    // 3. User-selected stations/stops (prominent top-most anchor ring).
    CircleLayer(
        id = LAYER_SELECTION_SELECTED_HALO,
        source = source,
        filter = roleExpr eq const("selected"),
        color = const(colors.selectedHighlight),
        opacity = const(stopsConfig.selectedHaloOpacity),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(stopsConfig.selectedHaloRadiusAtCity),
            17f to const(stopsConfig.selectedHaloRadiusAtStreet),
        ),
    )

    CircleLayer(
        id = LAYER_SELECTION_SELECTED_CORE,
        source = source,
        filter = roleExpr eq const("selected"),
        color = const(colors.selectedHighlight),
        strokeColor = const(colors.dotHalo),
        strokeWidth = const(stopsConfig.selectedCoreStrokeWidth),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(stopsConfig.selectedCoreRadiusAtCity),
            17f to const(stopsConfig.selectedCoreRadiusAtStreet),
        ),
    )
}

@Composable
@MaplibreComposable
private fun TransMilenioOverviewDotLayers(
    source: GeoJsonSource,
    stationMinZoom: Float,
    footprintAppearZoom: Float,
    fallbackColor: Color,
    strokeColor: Color,
) {
    val tmConfig        = TransitOverlayConfig.TransMilenio
    val footprintConfig = TransitOverlayConfig.TransMilenio.Footprint
    val outlineConfig   = TransitOverlayConfig.DotOutline

    val safeMinZoom      = stationMinZoom.coerceIn(MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE)
    val safeFootprintMin = footprintAppearZoom
        .coerceIn(MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE)
        .coerceAtLeast(safeMinZoom + MapVisualSettings.MIN_DOT_TO_FOOTPRINT_ZOOM_GAP)
    val dotFadeInEnd     = (safeMinZoom + tmConfig.dotFadeInOverZoomLevels)
        .coerceAtMost(safeFootprintMin - 0.1f)
    val footprintFadeEnd = safeFootprintMin + footprintConfig.fadeInOverZoomLevels
    val radiusMidZoom    = (safeMinZoom + footprintFadeEnd) * 0.5f

    val stationZoneColor = TransitZoneColors.colorExpression(
        zoneLetter = feature["zoneLetter"].asString(const("")),
        fallback = fallbackColor,
    )

    val overviewOpacity = interpolate(
        type = linear(),
        input = zoom(),
        safeMinZoom to const(0f),
        dotFadeInEnd to const(1f),
        safeFootprintMin to const(1f),
        footprintFadeEnd to const(0f),
    )

    val fallbackOpacity = interpolate(
        type = linear(),
        input = zoom(),
        safeMinZoom to const(0f),
        dotFadeInEnd to const(1f),
    )

    // Stations with real polygon footprints fade in smoothly and dissolve once footprints render.
    CircleLayer(
        id = LAYER_TM_STATIONS_OVERVIEW,
        source = source,
        minZoom = safeMinZoom,
        maxZoom = footprintFadeEnd,
        filter = feature["hasFootprint"].asBoolean(const(false)) eq const(true),
        color = stationZoneColor,
        strokeColor = const(strokeColor),
        opacity = overviewOpacity,
        strokeOpacity = overviewOpacity,
        radius = interpolate(
            type = exponential(tmConfig.radiusScaleCurve),
            input = zoom(),
            safeMinZoom to const(tmConfig.stationRadiusAtMinZoom),
            radiusMidZoom to const(tmConfig.stationRadiusAtZoom13),
            footprintFadeEnd to const(tmConfig.stationRadiusBeforeFootprint),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            safeMinZoom to const(outlineConfig.widthAtCityZoom),
            footprintFadeEnd to const(outlineConfig.widthAtNeighborhoodZoom),
        ),
    )

    // Active stations lacking GIS polygon geometry stay visible as smoothly scaled dots.
    CircleLayer(
        id = LAYER_TM_STATIONS_FALLBACK,
        source = source,
        minZoom = safeMinZoom,
        filter = feature["hasFootprint"].asBoolean(const(false)) eq const(false),
        color = stationZoneColor,
        strokeColor = const(strokeColor),
        opacity = fallbackOpacity,
        strokeOpacity = fallbackOpacity,
        radius = interpolate(
            type = exponential(tmConfig.radiusScaleCurve),
            input = zoom(),
            safeMinZoom to const(tmConfig.stationRadiusAtMinZoom),
            radiusMidZoom to const(tmConfig.stationRadiusAtZoom13),
            footprintFadeEnd to const(tmConfig.stationRadiusBeforeFootprint),
            18f to const(tmConfig.fallbackStationRadiusAtStreet),
        ),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            safeMinZoom to const(outlineConfig.widthAtCityZoom),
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
        textFont = const(listOf(MapFonts.BOLD)),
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
    visible: Boolean,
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
        visible = visible,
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
        visible = visible,
        minZoom = badgeConfig.appearAtZoom,
        textField = zoneLetter.cast(),
        textFont = const(listOf(MapFonts.BOLD)),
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

/**
 * Renders the user's live position with a soft translucent halo and crisp dot whose radius
 * scales smoothly with map zoom just like transit station markers.
 */
@Composable
@MaplibreComposable
private fun UserLocationLayers(
    source: GeoJsonSource,
    dotColor: Color,
    strokeColor: Color,
) {
    val locConfig = TransitOverlayConfig.UserLocation

    CircleLayer(
        id = LAYER_USER_LOCATION_HALO,
        source = source,
        color = const(dotColor),
        opacity = const(locConfig.haloOpacity),
        radius = interpolate(
            type = exponential(locConfig.radiusScaleCurve),
            input = zoom(),
            10f to const(locConfig.haloRadiusAtCity),
            13f to const(locConfig.haloRadiusAtZoom13),
            16f to const(locConfig.haloRadiusAtZoom16),
            18.5f to const(locConfig.haloRadiusAtStreet),
        ),
    )

    CircleLayer(
        id = LAYER_USER_LOCATION_CORE,
        source = source,
        color = const(dotColor),
        strokeColor = const(strokeColor),
        strokeWidth = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(locConfig.strokeWidthAtCity),
            15f to const(locConfig.strokeWidthAtMid),
            18.5f to const(locConfig.strokeWidthAtStreet),
        ),
        radius = interpolate(
            type = exponential(locConfig.radiusScaleCurve),
            input = zoom(),
            10f to const(locConfig.coreRadiusAtCity),
            13f to const(locConfig.coreRadiusAtZoom13),
            16f to const(locConfig.coreRadiusAtZoom16),
            18.5f to const(locConfig.coreRadiusAtStreet),
        ),
    )
}

/**
 * Renders translucent origin (`A`) and destination (`B`) walking-radius circles for both
 * point-to-point search and SITP destination-radius expansion.
 */
@Composable
@MaplibreComposable
private fun SelectionRadiusLayers(
    source: GeoJsonSource,
    originColor: Color,
    destinationColor: Color,
) {
    val roleColor = switch(
        feature["role"].asString(const("destination")),
        case("origin", const(originColor)),
        fallback = const(destinationColor),
    )

    FillLayer(
        id = LAYER_SELECTION_RADIUS_FILL,
        source = source,
        color = roleColor,
        opacity = const(0.12f),
    )

    LineLayer(
        id = LAYER_SELECTION_RADIUS_OUTLINE,
        source = source,
        color = roleColor,
        opacity = const(0.75f),
        width = const(2.dp),
        dasharray = const(listOf(4f, 3f)),
    )
}

/**
 * Renders subtle dotted walking paths connecting user-placed origin/destination pins to
 * the boarding and alighting stops of the active route(s).
 */
@Composable
@MaplibreComposable
private fun SelectionWalkConnectorLayers(
    source: GeoJsonSource,
    originColor: Color,
    destinationColor: Color,
) {
    val roleColor = switch(
        feature["role"].asString(const("destination")),
        case("origin", const(originColor)),
        fallback = const(destinationColor),
    )

    LineLayer(
        id = LAYER_SELECTION_WALK_LINE,
        source = source,
        color = roleColor,
        opacity = const(0.86f),
        width = const(2.6.dp),
        cap = const(LineCap.Round),
        dasharray = const(listOf(1.6f, 2.2f)),
    )
}

/**
 * Renders crisp high-contrast `A` (origin) and `B` (destination) pin markers for
 * point-to-point route search.
 */
@Composable
@MaplibreComposable
private fun SelectionPointPinLayers(
    source: GeoJsonSource,
    originColor: Color,
    destinationColor: Color,
    haloColor: Color,
) {
    val roleColor = switch(
        feature["role"].asString(const("destination")),
        case("origin", const(originColor)),
        fallback = const(destinationColor),
    )

    CircleLayer(
        id = LAYER_SELECTION_PIN_HALO,
        source = source,
        color = roleColor,
        opacity = const(0.26f),
        radius = const(18.dp),
    )

    CircleLayer(
        id = LAYER_SELECTION_PIN_CORE,
        source = source,
        color = roleColor,
        strokeColor = const(haloColor),
        strokeWidth = const(2.4.dp),
        radius = const(11.dp),
    )

    SymbolLayer(
        id = LAYER_SELECTION_PIN_LABEL,
        source = source,
        textField = feature["badge"].asString(const("")),
        textFont = const(listOf(MapFonts.BOLD)),
        textSize = const(11.5.sp),
        textColor = const(Color.White),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}
