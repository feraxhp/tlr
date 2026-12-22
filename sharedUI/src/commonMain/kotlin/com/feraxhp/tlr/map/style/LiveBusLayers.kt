package com.feraxhp.tlr.map.style

import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import org.maplibre.compose.expressions.value.IconRotationAlignment
import org.maplibre.compose.expressions.value.TranslateAnchor
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.dsl.convertToColor
import org.maplibre.compose.expressions.dsl.interpolate
import org.maplibre.compose.expressions.dsl.asBoolean
import org.maplibre.compose.expressions.dsl.asNumber
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.linear
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.dsl.zoom
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.layers.FillExtrusionLayer
import org.maplibre.compose.util.MaplibreComposable
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.layers.LineLayer

import com.feraxhp.tlr.transit.realtime.LiveBusGeoJsonBundle


private const val LAYER_LIVE_BUS_APPROACHING_CASING      = "tlr_live_bus_approaching_casing"
private const val LAYER_LIVE_BUS_APPROACHING_DASH        = "tlr_live_bus_approaching_dash"
private const val LAYER_LIVE_BUS_PREDICTION_TRAIL_CASING = "tlr_live_bus_prediction_trail_casing"
private const val LAYER_LIVE_BUS_PREDICTION_TRAIL        = "tlr_live_bus_prediction_trail"
private const val LAYER_LIVE_BUS_CERTAIN_RING          = "tlr_live_bus_certain_ring"
private const val LAYER_LIVE_BUS_CERTAIN_CORE          = "tlr_live_bus_certain_core"
private const val LAYER_LIVE_BUS_SELECTED_HALO         = "tlr_live_bus_selected_halo"
private const val LAYER_LIVE_BUS_3D_SHADOW             = "tlr_live_bus_3d_shadow"
private const val LAYER_LIVE_BUS_3D_SELECTED_OUTLINE   = "tlr_live_bus_3d_selected_outline"
private const val LAYER_LIVE_BUS_3D_WHITE_CASING       = "tlr_live_bus_3d_white_casing"
private const val LAYER_LIVE_BUS_3D_BODY_EXACT         = "tlr_live_bus_3d_body_exact"
private const val LAYER_LIVE_BUS_3D_BODY_PREDICTED     = "tlr_live_bus_3d_body_predicted"
private const val LAYER_LIVE_BUS_3D_DETAILS_EXACT      = "tlr_live_bus_3d_details_exact"
private const val LAYER_LIVE_BUS_3D_DETAILS_PREDICTED  = "tlr_live_bus_3d_details_predicted"
private const val LAYER_LIVE_BUS_2D_SHADOW             = "tlr_live_bus_2d_shadow"
private const val LAYER_LIVE_BUS_2D_BADGE              = "tlr_live_bus_2d_badge"
private const val LAYER_LIVE_BUS_2D_ICON_LIGHT         = "tlr_live_bus_2d_icon_light"
private const val LAYER_LIVE_BUS_2D_ICON_DARK          = "tlr_live_bus_2d_icon_dark"
private const val LAYER_LIVE_BUS_2D_HEADING            = "tlr_live_bus_2d_heading"
private const val LAYER_LIVE_BUS_LAST_HALO             = "tlr_live_bus_last_halo"
private const val LAYER_LIVE_BUS_3D_LAST_OUTLINE       = "tlr_live_bus_3d_last_outline"
private const val LAYER_LIVE_BUS_CICLOVIA_WARN_BG      = "tlr_live_bus_ciclovia_warn_bg"
private const val LAYER_LIVE_BUS_CICLOVIA_WARN_BANG    = "tlr_live_bus_ciclovia_warn_bang"
private const val LAYER_LIVE_BUS_ROUTE_LABEL           = "tlr_live_bus_route_label"
private const val LAYER_LIVE_BUS_LAST_ROUTE_LABEL      = "tlr_live_bus_last_route_label"

private const val BUS_2D_FADE_START_ZOOM               = 13.85f
private const val BUS_2D_FADE_END_ZOOM                 = 14.35f
private const val BUS_2D_MAX_ZOOM                      = 14.40f
private const val BUS_3D_MIN_ZOOM                      = 13.80f
private const val BUS_3D_FADE_IN_END                   = 14.30f
private val DARK_BUS_ICON_INK                          = Color(0xFF1A1A1A)
private val GROUND_SHADOW_COLOR                        = Color(0xFF0F172A)
private val CICLOVIA_WARNING_AMBER                     = Color(0xFFF59E0B)
private val CICLOVIA_WARNING_INK                       = Color(0xFF1F1600)
private val LAST_BUS_ACCENT_COLOR                      = Color(0xFFDC2626)
private val LAST_BUS_HALO_COLOR                        = Color(0xFFF59E0B)

/**
 * MapLibre layer IDs queried with highest priority on map tap to open a live bus detail sheet.
 */
val INTERACTIVE_LIVE_BUS_LAYER_IDS: Set<String> = setOf(
    LAYER_LIVE_BUS_CICLOVIA_WARN_BANG,
    LAYER_LIVE_BUS_CICLOVIA_WARN_BG,
    LAYER_LIVE_BUS_LAST_ROUTE_LABEL,
    LAYER_LIVE_BUS_ROUTE_LABEL,
    LAYER_LIVE_BUS_2D_HEADING,
    LAYER_LIVE_BUS_2D_ICON_LIGHT,
    LAYER_LIVE_BUS_2D_ICON_DARK,
    LAYER_LIVE_BUS_2D_BADGE,
    LAYER_LIVE_BUS_3D_DETAILS_EXACT,
    LAYER_LIVE_BUS_3D_DETAILS_PREDICTED,
    LAYER_LIVE_BUS_3D_BODY_EXACT,
    LAYER_LIVE_BUS_3D_BODY_PREDICTED,
    LAYER_LIVE_BUS_3D_WHITE_CASING,
    LAYER_LIVE_BUS_CERTAIN_CORE,
)

/**
 * Renders live Bogotá buses with a single-size cute 3D vehicle model (zero zoom-tier jumps):
 * - City / neighborhood zoom (`< 14.4`): chunky circular 2D bus badge with bus icon and
 *   rotated directional nose arrow.
 * - Street zoom (`>= 13.8`): single consistent toy-chunky 3D bus extrusion featuring a thick
 *   white sticker halo + soft ground shadow (so red TransMilenio buses pop cleanly over red
 *   trunk corridors), articulated accordion waist, elevated two-tone roof, AC pods, side
 *   mirrors, glossy panoramic windshield, twin headlights, and rear taillights.
 * - Prediction mode (`<= 3` unique routes): translucent 3D bus connected by a dashed street trail
 *   to a hollow GPS anchor ring marking the last 100% official position.
 */
@Composable
@MaplibreComposable
fun LiveBusLayers(
    bundle: LiveBusGeoJsonBundle,
    dotHaloColor: Color,
    labelTextColor: Color,
    selectedHaloColor: Color,
) {
    val approachingSource = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.approachingSegmentsJson))
    val trailsSource      = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.trailsJson))
    val certainSource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.certainPointsJson))
    val bodiesSource      = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.bodiesJson))
    val detailsSource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.detailsJson))
    val markersSource     = rememberGeoJsonSource(data = GeoJsonData.JsonString(bundle.markersJson))

    val bodyColorExpr           = feature["bodyColorHex"].convertToColor(const(selectedHaloColor))
    val polyColorExpr           = feature["colorHex"].convertToColor(const(selectedHaloColor))
    val isPredictedExpr         = feature["isPredicted"].asBoolean(const(false))
    val isSelectedExpr          = feature["isSelected"].asBoolean(const(false))
    val isLightBodyExpr         = feature["isLightBody"].asBoolean(const(false))
    val showCicloviaWarningExpr = feature["showCicloviaWarning"].asBoolean(const(false))
    val isLastBusExpr           = feature["isLastBusOfDay"].asBoolean(const(false))
    val bearingExpr             = feature["bearing"].asNumber(const(0f))

    val busIconWhite = image(
        value = rememberVectorPainter(Icons.Rounded.DirectionsBus),
        size = DpSize(24.dp, 24.dp),
        drawAsSdf = false,
        colorFilter = ColorFilter.tint(Color.White),
    )
    val busIconDark = image(
        value = rememberVectorPainter(Icons.Rounded.DirectionsBus),
        size = DpSize(24.dp, 24.dp),
        drawAsSdf = false,
        colorFilter = ColorFilter.tint(DARK_BUS_ICON_INK),
    )
    val headingArrowSdf = image(
        value = rememberVectorPainter(Icons.Rounded.Navigation),
        size = DpSize(16.dp, 16.dp),
        drawAsSdf = true,
    )

    val badgeFadeOpacity = interpolate(
        type = linear(),
        input = zoom(),
        BUS_2D_FADE_START_ZOOM to const(1.0f),
        BUS_2D_FADE_END_ZOOM to const(0.0f),
    )
    val badgeRadius = interpolate(
        type = linear(),
        input = zoom(),
        10f to const(17.dp),
        12.5f to const(15.5.dp),
        BUS_2D_FADE_END_ZOOM to const(14.dp),
    )
    val shadowRadius = interpolate(
        type = linear(),
        input = zoom(),
        10f to const(19.5.dp),
        12.5f to const(18.dp),
        BUS_2D_FADE_END_ZOOM to const(16.5.dp),
    )
    val busIconSize = interpolate(
        type = linear(),
        input = zoom(),
        10f to const(1.06f),
        12.5f to const(0.96f),
        BUS_2D_FADE_END_ZOOM to const(0.86f),
    )

    val bus3dExactOpacity = interpolate(
        type = linear(),
        input = zoom(),
        BUS_3D_MIN_ZOOM to const(0.0f),
        BUS_3D_FADE_IN_END to const(0.98f),
    )
    val bus3dPredictedOpacity = interpolate(
        type = linear(),
        input = zoom(),
        BUS_3D_MIN_ZOOM to const(0.0f),
        BUS_3D_FADE_IN_END to const(0.76f),
    )
    val bus3dShadowOpacity = interpolate(
        type = linear(),
        input = zoom(),
        BUS_3D_MIN_ZOOM to const(0.0f),
        BUS_3D_FADE_IN_END to const(0.36f),
    )

    // 0. Dashed route slice from the closest upstream approaching bus to each boarding/transfer station.
    LineLayer(
        id = LAYER_LIVE_BUS_APPROACHING_CASING,
        source = approachingSource,
        color = const(dotHaloColor),
        opacity = const(0.82f),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(5.2.dp),
            15f to const(6.8.dp),
            18f to const(8.0.dp),
        ),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        dasharray = const(listOf(1.8f, 1.7f)),
    )

    LineLayer(
        id = LAYER_LIVE_BUS_APPROACHING_DASH,
        source = approachingSource,
        color = polyColorExpr,
        opacity = const(0.95f),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(3.2.dp),
            15f to const(4.2.dp),
            18f to const(5.2.dp),
        ),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        dasharray = const(listOf(1.8f, 1.7f)),
    )

    // 1. Dashed street path connecting the last 100% official point to the predicted bus.
    LineLayer(
        id = LAYER_LIVE_BUS_PREDICTION_TRAIL_CASING,
        source = trailsSource,
        color = const(dotHaloColor),
        opacity = const(0.85f),
        width = const(5.6.dp),
        cap = const(LineCap.Round),
        dasharray = const(listOf(1.6f, 1.8f)),
    )

    LineLayer(
        id = LAYER_LIVE_BUS_PREDICTION_TRAIL,
        source = trailsSource,
        color = bodyColorExpr,
        opacity = const(0.92f),
        width = const(3.6.dp),
        cap = const(LineCap.Round),
        dasharray = const(listOf(1.6f, 1.8f)),
    )

    // 2. Last 100% certain official GPS point (hollow ring so it never resembles a station).
    CircleLayer(
        id = LAYER_LIVE_BUS_CERTAIN_RING,
        source = certainSource,
        color = bodyColorExpr,
        opacity = const(0.24f),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(9.dp),
            16f to const(10.dp),
        ),
    )

    CircleLayer(
        id = LAYER_LIVE_BUS_CERTAIN_CORE,
        source = certainSource,
        color = const(Color.White),
        strokeColor = bodyColorExpr,
        strokeWidth = const(2.4.dp),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(4.4.dp),
            16f to const(5.dp),
        ),
    )

    // 3. Soft selection / follow glow ring behind the active bus.
    CircleLayer(
        id = LAYER_LIVE_BUS_SELECTED_HALO,
        source = markersSource,
        filter = isSelectedExpr eq const(true),
        color = const(selectedHaloColor),
        opacity = const(0.34f),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(24.dp),
            14f to const(24.dp),
            18f to const(22.dp),
        ),
    )

    // 3b. Distinct amber-crimson outer ring marking the last bus of the day on a closing route.
    CircleLayer(
        id = LAYER_LIVE_BUS_LAST_HALO,
        source = markersSource,
        filter = isLastBusExpr eq const(true),
        color = const(LAST_BUS_HALO_COLOR),
        opacity = const(0.32f),
        strokeColor = const(LAST_BUS_ACCENT_COLOR),
        strokeWidth = const(2.4.dp),
        radius = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(22.5.dp),
            14f to const(21.dp),
            18f to const(19.dp),
        ),
    )

    // 4. Single-scale cute 3D bus (>= 13.8): dark drop shadow + thick white sticker halo
    //    so buses pop cleanly over same-color trunk corridors, with zero size jumps.
    LineLayer(
        id = LAYER_LIVE_BUS_3D_SHADOW,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        color = const(GROUND_SHADOW_COLOR),
        opacity = bus3dShadowOpacity,
        width = const(9.5.dp),
        join = const(LineJoin.Round),
    )

    LineLayer(
        id = LAYER_LIVE_BUS_3D_LAST_OUTLINE,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isLastBusExpr eq const(true),
        color = const(LAST_BUS_ACCENT_COLOR),
        opacity = bus3dExactOpacity,
        width = const(8.6.dp),
        join = const(LineJoin.Round),
    )

    LineLayer(
        id = LAYER_LIVE_BUS_3D_SELECTED_OUTLINE,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isSelectedExpr eq const(true),
        color = const(selectedHaloColor),
        opacity = bus3dExactOpacity,
        width = const(9.dp),
        join = const(LineJoin.Round),
    )

    LineLayer(
        id = LAYER_LIVE_BUS_3D_WHITE_CASING,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        color = const(Color.White),
        opacity = bus3dExactOpacity,
        width = const(5.8.dp),
        join = const(LineJoin.Round),
    )

    FillExtrusionLayer(
        id = LAYER_LIVE_BUS_3D_BODY_EXACT,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isPredictedExpr eq const(false),
        color = polyColorExpr,
        base = feature["baseMeters"].asNumber(const(0.55f)),
        height = feature["heightMeters"].asNumber(const(7.2f)),
        roundedCornerDistance = const(2.3f),
        verticalGradient = const(true),
        opacity = bus3dExactOpacity,
    )

    FillExtrusionLayer(
        id = LAYER_LIVE_BUS_3D_BODY_PREDICTED,
        source = bodiesSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isPredictedExpr eq const(true),
        color = polyColorExpr,
        base = feature["baseMeters"].asNumber(const(0.55f)),
        height = feature["heightMeters"].asNumber(const(7.2f)),
        roundedCornerDistance = const(2.3f),
        verticalGradient = const(true),
        opacity = bus3dPredictedOpacity,
    )

    FillExtrusionLayer(
        id = LAYER_LIVE_BUS_3D_DETAILS_EXACT,
        source = detailsSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isPredictedExpr eq const(false),
        color = polyColorExpr,
        base = feature["baseMeters"].asNumber(const(2.0f)),
        height = feature["heightMeters"].asNumber(const(7.8f)),
        roundedCornerDistance = const(0.65f),
        verticalGradient = const(true),
        opacity = bus3dExactOpacity,
    )

    FillExtrusionLayer(
        id = LAYER_LIVE_BUS_3D_DETAILS_PREDICTED,
        source = detailsSource,
        minZoom = BUS_3D_MIN_ZOOM,
        filter = isPredictedExpr eq const(true),
        color = polyColorExpr,
        base = feature["baseMeters"].asNumber(const(2.0f)),
        height = feature["heightMeters"].asNumber(const(7.8f)),
        roundedCornerDistance = const(0.65f),
        verticalGradient = const(true),
        opacity = bus3dPredictedOpacity,
    )

    // 5. Chunky 2D bus badge (< 14.4) with soft shadow, bus icon, and rotated nose arrow.
    CircleLayer(
        id = LAYER_LIVE_BUS_2D_SHADOW,
        source = markersSource,
        maxZoom = BUS_2D_MAX_ZOOM,
        color = const(Color.Black),
        opacity = interpolate(
            type = linear(),
            input = zoom(),
            BUS_2D_FADE_START_ZOOM to const(0.24f),
            BUS_2D_FADE_END_ZOOM to const(0.0f),
        ),
        radius = shadowRadius,
    )

    CircleLayer(
        id = LAYER_LIVE_BUS_2D_BADGE,
        source = markersSource,
        maxZoom = BUS_2D_MAX_ZOOM,
        color = bodyColorExpr,
        strokeColor = const(Color.White),
        strokeWidth = const(2.6.dp),
        opacity = badgeFadeOpacity,
        strokeOpacity = badgeFadeOpacity,
        radius = badgeRadius,
    )

    SymbolLayer(
        id = LAYER_LIVE_BUS_2D_ICON_LIGHT,
        source = markersSource,
        maxZoom = BUS_2D_MAX_ZOOM,
        filter = isLightBodyExpr eq const(false),
        iconImage = busIconWhite,
        iconSize = busIconSize,
        iconOpacity = badgeFadeOpacity,
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )

    SymbolLayer(
        id = LAYER_LIVE_BUS_2D_ICON_DARK,
        source = markersSource,
        maxZoom = BUS_2D_MAX_ZOOM,
        filter = isLightBodyExpr eq const(true),
        iconImage = busIconDark,
        iconSize = busIconSize,
        iconOpacity = badgeFadeOpacity,
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )

    SymbolLayer(
        id = LAYER_LIVE_BUS_2D_HEADING,
        source = markersSource,
        maxZoom = BUS_2D_MAX_ZOOM,
        iconImage = headingArrowSdf,
        iconColor = bodyColorExpr,
        iconHaloColor = const(Color.White),
        iconHaloWidth = const(1.8.dp),
        iconRotate = bearingExpr,
        iconRotationAlignment = const(IconRotationAlignment.Map),
        iconOffset = const(DpOffset(x = 0.dp, y = (-19).dp)),
        iconSize = busIconSize,
        iconOpacity = badgeFadeOpacity,
        iconAllowOverlap = const(true),
        iconIgnorePlacement = const(true),
    )

    // 6. Post-Ciclovía detour warning badge (`!`) next to buses still operating on a Ciclovía
    //    detour route while Ciclovía mode is turned off.
    CircleLayer(
        id = LAYER_LIVE_BUS_CICLOVIA_WARN_BG,
        source = markersSource,
        filter = showCicloviaWarningExpr eq const(true),
        color = const(CICLOVIA_WARNING_AMBER),
        strokeColor = const(Color.White),
        strokeWidth = const(1.8.dp),
        radius = const(8.dp),
        translate = const(DpOffset(x = 14.dp, y = (-12).dp)),
        translateAnchor = const(TranslateAnchor.Viewport),
    )

    SymbolLayer(
        id = LAYER_LIVE_BUS_CICLOVIA_WARN_BANG,
        source = markersSource,
        filter = showCicloviaWarningExpr eq const(true),
        textField = const("!"),
        textFont = const(listOf(MapFonts.BOLD)),
        textSize = const(11.sp),
        textColor = const(CICLOVIA_WARNING_INK),
        textTranslate = const(DpOffset(x = 14.dp, y = (-12).dp)),
        textTranslateAnchor = const(TranslateAnchor.Viewport),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )

    // 7. Floating route badge label (`~code` when position is predicted, crimson highlight for last bus).
    SymbolLayer(
        id = LAYER_LIVE_BUS_ROUTE_LABEL,
        source = markersSource,
        minZoom = 10.0f,
        filter = isLastBusExpr eq const(false),
        textField = feature["routeShortName"].asString(const("")),
        textFont = const(listOf(MapFonts.BOLD)),
        textSize = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(10.5.sp),
            15f to const(11.sp),
            18f to const(11.5.sp),
        ),
        textColor = const(labelTextColor),
        textHaloColor = const(dotHaloColor),
        textHaloWidth = const(2.4.dp),
        textTranslate = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(DpOffset(x = 0.dp, y = (-29).dp)),
            15f to const(DpOffset(x = 0.dp, y = (-26).dp)),
            18f to const(DpOffset(x = 0.dp, y = (-22).dp)),
        ),
        textTranslateAnchor = const(TranslateAnchor.Viewport),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )

    SymbolLayer(
        id = LAYER_LIVE_BUS_LAST_ROUTE_LABEL,
        source = markersSource,
        minZoom = 10.0f,
        filter = isLastBusExpr eq const(true),
        textField = feature["routeShortName"].asString(const("")),
        textFont = const(listOf(MapFonts.BOLD)),
        textSize = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(11.sp),
            15f to const(11.5.sp),
            18f to const(12.sp),
        ),
        textColor = const(LAST_BUS_ACCENT_COLOR),
        textHaloColor = const(Color.White),
        textHaloWidth = const(2.6.dp),
        textTranslate = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(DpOffset(x = 0.dp, y = (-31).dp)),
            15f to const(DpOffset(x = 0.dp, y = (-28).dp)),
            18f to const(DpOffset(x = 0.dp, y = (-24).dp)),
        ),
        textTranslateAnchor = const(TranslateAnchor.Viewport),
        textAllowOverlap = const(true),
        textIgnorePlacement = const(true),
    )
}
