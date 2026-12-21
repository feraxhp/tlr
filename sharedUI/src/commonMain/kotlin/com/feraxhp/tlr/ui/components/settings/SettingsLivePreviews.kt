package com.feraxhp.tlr.ui.components.settings

import kotlin.math.roundToInt

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.feraxhp.ktheme.colors.rememberHarmonizedColorRole
import com.feraxhp.ktheme.LocalThemeIsDark

import com.feraxhp.tlr.transit.realtime.OFFICIAL_GTFS_RT_BASE_URL
import com.feraxhp.tlr.transit.realtime.TransitRealtimeConfig
import com.feraxhp.tlr.map.style.DefaultParkGreenSeed
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.MapVisualSettings
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.viewModel.TransitCacheSummary
import com.feraxhp.tlr.transit.sync.GtfsIndexSource
import com.feraxhp.tlr.transit.sync.GtfsSyncInfo
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.map.MaterialMapStyle


/**
 * Interactive vector mini-map preview rendered in the active Material 3 theme and
 * `ktheme`-harmonized transit roles. Reacts immediately to every [MapVisualSettings] change
 * inside the blurred long-press context menu.
 */
@Composable
fun MapSettingsLivePreview(
    item: SettingDetailItem,
    settings: MapVisualSettings,
    modifier: Modifier = Modifier,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val isDark       = LocalThemeIsDark.current.value
    val parkRole     = rememberHarmonizedColorRole(seed = DefaultParkGreenSeed)
    val tmRole       = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.colorSeed)
    val tunnelRole   = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.tunnelColorSeed)
    val sitpRole     = rememberHarmonizedColorRole(seed = TransitOverlayConfig.Sitp.colorSeed)
    val landColor    = MaterialMapStyle.loadBackgroundColor(colorScheme, isDark)
    val parkColor    = lerp(landColor, parkRole.container, if (isDark) 0.55f else 0.78f)
    val roadColor    = if (isDark) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerLowest
    val majorRoad    = if (isDark) {
        lerp(colorScheme.secondaryContainer, colorScheme.surfaceContainerHighest, 0.40f)
    } else {
        lerp(colorScheme.secondaryContainer, colorScheme.primaryContainer, 0.35f)
    }
    val buildingFill = if (isDark) lerp(landColor, colorScheme.surfaceContainer, 0.72f) else colorScheme.surfaceContainerHigh
    val buildingRoof = if (isDark) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHighest
    val buildingEdge = colorScheme.outlineVariant.copy(alpha = 0.6f)

    // Force-display the layer being tuned when adjusting its opacity or zoom threshold.
    val previewZonesVisible = when (item) {
        SettingDetailItem.SitpZonesOpacity -> true
        else                               -> settings.defaultShowSitpZones
    }
    val previewTrunksVisible = when (item) {
        SettingDetailItem.TrunkLinesOpacity -> true
        else                                -> settings.defaultShowTrunkLines
    }

    val zonesAlpha by animateFloatAsState(
        targetValue = if (previewZonesVisible) settings.sitpZonesOpacity else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "previewZonesAlpha",
    )
    val trunkAlpha by animateFloatAsState(
        targetValue = if (previewTrunksVisible) settings.trunkLinesOpacity else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "previewTrunkAlpha",
    )
    val extrusionFactor by animateFloatAsState(
        targetValue = if (settings.show3dBuildings) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "preview3dFactor",
    )
    val badgesScale by animateFloatAsState(
        targetValue = if (settings.showStationBadges) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 460f),
        label = "previewBadgesScale",
    )

    // For zoom-threshold settings, map the threshold position to a visual zoom simulation so
    // sliding left/right immediately shows earlier/later appearance and density changes.
    val tmDotPresence by animateFloatAsState(
        targetValue = when (item) {
            SettingDetailItem.TmStationsMinZoom -> {
                val range = MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE
                (1f - ((settings.tmStationsMinZoom - range.start) / (range.endInclusive - range.start)))
                    .coerceIn(0.20f, 1f)
            }
            SettingDetailItem.Footprints3dMinZoom -> {
                val range = MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE
                ((settings.footprints3dMinZoom - range.start) / (range.endInclusive - range.start))
                    .coerceIn(0f, 1f)
            }
            else -> 0f
        },
        animationSpec = tween(180),
        label = "previewTmDotPresence",
    )

    val footprintPresence by animateFloatAsState(
        targetValue = when (item) {
            SettingDetailItem.TmStationsMinZoom -> 0.15f
            SettingDetailItem.Footprints3dMinZoom -> (1f - tmDotPresence).coerceIn(0.15f, 1f)
            else -> 1f
        },
        animationSpec = tween(200),
        label = "previewFootprintPresence",
    )

    val sitpStopPresence by animateFloatAsState(
        targetValue = when (item) {
            SettingDetailItem.SitpStopsMinZoom -> {
                val range = MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE
                (1f - ((settings.sitpStopsMinZoom - range.start) / (range.endInclusive - range.start)))
                    .coerceIn(0.18f, 1f)
            }
            else -> 0.85f
        },
        animationSpec = tween(180),
        label = "previewSitpPresence",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(176.dp),
        shape = RoundedCornerShape(20.dp),
        color = landColor,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // 1. Urban park patch.
                val parkPath = Path().apply {
                    moveTo(w * 0.04f, h * 0.08f)
                    lineTo(w * 0.30f, h * 0.06f)
                    lineTo(w * 0.26f, h * 0.36f)
                    lineTo(w * 0.03f, h * 0.32f)
                    close()
                }
                drawPath(path = parkPath, color = parkColor)

                // 2. SITP zone polygons (Zone B green + Zone A deep blue).
                if (zonesAlpha > 0.01f) {
                    val leftZone = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w * 0.52f, 0f)
                        lineTo(w * 0.46f, h)
                        lineTo(0f, h)
                        close()
                    }
                    val rightZone = Path().apply {
                        moveTo(w * 0.52f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        lineTo(w * 0.46f, h)
                        close()
                    }
                    val outlineAlpha = (zonesAlpha * 1.9f).coerceIn(0.18f, 0.90f)
                    drawPath(path = leftZone, color = TransitZoneColors.zoneB.copy(alpha = zonesAlpha))
                    drawPath(path = rightZone, color = TransitZoneColors.zoneG.copy(alpha = zonesAlpha))
                    drawLine(
                        color = TransitZoneColors.zoneB.copy(alpha = outlineAlpha),
                        start = Offset(w * 0.52f, 0f),
                        end = Offset(w * 0.46f, h),
                        strokeWidth = 2.dp.toPx(),
                    )
                }

                // 3. Base street grid (minor + primary avenues).
                val minorStroke = 3.dp.toPx()
                val majorStroke = 6.dp.toPx()
                drawLine(roadColor, Offset(0f, h * 0.28f), Offset(w, h * 0.24f), strokeWidth = minorStroke)
                drawLine(roadColor, Offset(0f, h * 0.74f), Offset(w, h * 0.78f), strokeWidth = minorStroke)
                drawLine(roadColor, Offset(w * 0.24f, 0f), Offset(w * 0.20f, h), strokeWidth = minorStroke)
                drawLine(roadColor, Offset(w * 0.78f, 0f), Offset(w * 0.82f, h), strokeWidth = minorStroke)
                drawLine(majorRoad, Offset(0f, h * 0.52f), Offset(w, h * 0.48f), strokeWidth = majorStroke, cap = StrokeCap.Round)
                drawLine(majorRoad, Offset(w * 0.52f, 0f), Offset(w * 0.47f, h), strokeWidth = majorStroke * 0.9f, cap = StrokeCap.Round)

                // 4. Surrounding city buildings (animate between flat footprints and 3D extruded blocks).
                if (extrusionFactor > 0.02f) {
                    val blocks = listOf(
                        Triple(Offset(w * 0.60f, h * 0.14f), Size(w * 0.13f, h * 0.16f), 6.dp.toPx()),
                        Triple(Offset(w * 0.62f, h * 0.62f), Size(w * 0.14f, h * 0.17f), 7.dp.toPx()),
                        Triple(Offset(w * 0.09f, h * 0.58f), Size(w * 0.12f, h * 0.15f), 5.dp.toPx()),
                        Triple(Offset(w * 0.84f, h * 0.30f), Size(w * 0.11f, h * 0.18f), 6.dp.toPx()),
                    )
                    blocks.forEach { (origin, blockSize, depthPx) ->
                        val lift = depthPx * extrusionFactor
                        drawRoundRect(
                            color = buildingFill.copy(alpha = 0.88f * extrusionFactor),
                            topLeft = origin,
                            size = blockSize,
                            cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                        drawRoundRect(
                            color = buildingRoof.copy(alpha = 0.95f * extrusionFactor),
                            topLeft = Offset(origin.x - lift * 0.45f, origin.y - lift),
                            size = blockSize,
                            cornerRadius = CornerRadius(3.dp.toPx()),
                        )
                        drawRoundRect(
                            color = buildingEdge.copy(alpha = extrusionFactor),
                            topLeft = Offset(origin.x - lift * 0.45f, origin.y - lift),
                            size = blockSize,
                            cornerRadius = CornerRadius(3.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    }
                }

                // 5. TransMilenio official trunk corridor lines (Zone B green + Zone A blue).
                if (trunkAlpha > 0.01f) {
                    val trunkStroke = 5.5.dp.toPx()
                    drawLine(
                        color = TransitZoneColors.zoneB.copy(alpha = trunkAlpha),
                        start = Offset(0f, h * 0.52f),
                        end = Offset(w, h * 0.48f),
                        strokeWidth = trunkStroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = TransitZoneColors.zoneA.copy(alpha = trunkAlpha),
                        start = Offset(w * 0.52f, 0f),
                        end = Offset(w * 0.47f, h),
                        strokeWidth = trunkStroke * 0.85f,
                        cap = StrokeCap.Round,
                    )
                }

                // 6. SITP zonal stops along nearby streets.
                val sitpPoints = listOf(
                    Offset(w * 0.18f, h * 0.27f),
                    Offset(w * 0.33f, h * 0.75f),
                    Offset(w * 0.72f, h * 0.25f),
                    Offset(w * 0.81f, h * 0.77f),
                    Offset(w * 0.21f, h * 0.75f),
                    Offset(w * 0.80f, h * 0.56f),
                )
                val visibleSitpCount = (sitpPoints.size * sitpStopPresence).roundToInt().coerceAtLeast(1)
                val sitpRadius       = (3.2f + (sitpStopPresence * 2.2f)).dp.toPx()
                sitpPoints.take(visibleSitpCount).forEach { pt ->
                    drawCircle(color = landColor, radius = sitpRadius + 1.5.dp.toPx(), center = pt)
                    drawCircle(
                        color = sitpRole.color.copy(alpha = (0.35f + sitpStopPresence * 0.65f).coerceIn(0f, 1f)),
                        radius = sitpRadius,
                        center = pt,
                    )
                }

                // 7. TransMilenio station architecture (center): cross-fades between detailed
                //    station footprint (wagons, walkway, entrance, dashed tunnel) and overview dots.
                val centerX = w * 0.50f
                val centerY = h * 0.50f

                if (footprintPresence > 0.05f) {
                    val alpha = footprintPresence
                    val lift  = 4.5.dp.toPx() * extrusionFactor

                    // Underground dashed tunnel linking across the avenue.
                    drawRoundRect(
                        color = tunnelRole.color.copy(alpha = 0.36f * alpha),
                        topLeft = Offset(centerX - 10.dp.toPx(), centerY - 22.dp.toPx()),
                        size = Size(20.dp.toPx(), 14.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                    drawRoundRect(
                        color = tunnelRole.color.copy(alpha = 0.85f * alpha),
                        topLeft = Offset(centerX - 10.dp.toPx(), centerY - 22.dp.toPx()),
                        size = Size(20.dp.toPx(), 14.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                        style = Stroke(
                            width = 1.3.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)),
                        ),
                    )

                    // Left & right boarding wagons (red harmonized) + covered walkway + tertiary entrance.
                    val wagonW = 34.dp.toPx()
                    val wagonH = 14.dp.toPx()
                    val leftWagon  = Offset(centerX - wagonW - 6.dp.toPx(), centerY - wagonH / 2f)
                    val rightWagon = Offset(centerX + 6.dp.toPx(), centerY - wagonH / 2f)
                    val walkway    = Offset(centerX - 7.dp.toPx(), centerY - 5.dp.toPx())
                    val entrance   = Offset(centerX + wagonW + 5.dp.toPx(), centerY - 6.dp.toPx())

                    if (lift > 0.5f) {
                        // Subtle 3D side extrusions underneath roofs.
                        drawRoundRect(
                            color = tmRole.color.copy(alpha = 0.52f * alpha),
                            topLeft = leftWagon,
                            size = Size(wagonW, wagonH),
                            cornerRadius = CornerRadius(4.dp.toPx()),
                        )
                        drawRoundRect(
                            color = tmRole.color.copy(alpha = 0.52f * alpha),
                            topLeft = rightWagon,
                            size = Size(wagonW, wagonH),
                            cornerRadius = CornerRadius(4.dp.toPx()),
                        )
                    }

                    drawRoundRect(
                        color = lerp(tmRole.color, colorScheme.surface, 0.45f).copy(alpha = 0.85f * alpha),
                        topLeft = Offset(walkway.x - lift * 0.2f, walkway.y - lift * 0.5f),
                        size = Size(14.dp.toPx(), 10.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                    drawRoundRect(
                        color = tmRole.color.copy(alpha = 0.90f * alpha),
                        topLeft = Offset(leftWagon.x - lift * 0.35f, leftWagon.y - lift),
                        size = Size(wagonW, wagonH),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = tmRole.color.copy(alpha = 0.90f * alpha),
                        topLeft = Offset(rightWagon.x - lift * 0.35f, rightWagon.y - lift),
                        size = Size(wagonW, wagonH),
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                    drawRoundRect(
                        color = colorScheme.tertiary.copy(alpha = 0.92f * alpha),
                        topLeft = Offset(entrance.x - lift * 0.3f, entrance.y - lift * 0.8f),
                        size = Size(12.dp.toPx(), 12.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx()),
                    )
                }

                // Overview TransMilenio station dots (visible when tuning station or footprint zoom).
                if (tmDotPresence > 0.04f) {
                    val tmDots = listOf(
                        Offset(w * 0.24f, h * 0.51f) to TransitZoneColors.zoneB,
                        Offset(centerX, centerY) to TransitZoneColors.zoneB,
                        Offset(w * 0.76f, h * 0.49f) to TransitZoneColors.zoneB,
                        Offset(w * 0.50f, h * 0.22f) to TransitZoneColors.zoneA,
                        Offset(w * 0.48f, h * 0.78f) to TransitZoneColors.zoneA,
                    )
                    val dotRadius = (4.0f + (tmDotPresence * 2.4f)).dp.toPx()
                    tmDots.forEach { (pt, color) ->
                        drawCircle(color = landColor, radius = dotRadius + 1.8.dp.toPx(), center = pt)
                        drawCircle(
                            color = color.copy(alpha = tmDotPresence.coerceIn(0f, 1f)),
                            radius = dotRadius,
                            center = pt,
                        )
                    }
                }
            }

            // Floating station badges (Wi-Fi + Bike above, Zone B badge below) animated with spring.
            if ((badgesScale > 0.02f) && (footprintPresence > 0.45f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 52.dp)
                        .graphicsLayer {
                            scaleX = badgesScale
                            scaleY = badgesScale
                            alpha  = badgesScale.coerceIn(0f, 1f)
                        },
                ) {
                    PreviewAmenityBadge(icon = Icons.Rounded.PedalBike)
                    PreviewAmenityBadge(icon = Icons.Rounded.Wifi)
                }

                Surface(
                    shape = CircleShape,
                    color = TransitZoneColors.zoneB,
                    border = BorderStroke(1.2.dp, landColor),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(top = 50.dp)
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = badgesScale
                            scaleY = badgesScale
                            alpha  = badgesScale.coerceIn(0f, 1f)
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "B",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1A1A1A),
                        )
                    }
                }
            }

            // Live tag pill in the top-left corner summarizing the active preview state.
            val livePillText = when (item) {
                SettingDetailItem.DefaultTrunkLines   -> if (settings.defaultShowTrunkLines) "Troncales: Activas" else "Troncales: Ocultas"
                SettingDetailItem.DefaultSitpZones    -> if (settings.defaultShowSitpZones) "Zonas SITP: Activas" else "Zonas SITP: Ocultas"
                SettingDetailItem.StationBadges       -> if (settings.showStationBadges) "Insignias: Visibles" else "Insignias: Ocultas"
                SettingDetailItem.Buildings3d         -> if (settings.show3dBuildings) "Relieve 3D activo" else "Vista plana 2D"
                SettingDetailItem.SitpZonesOpacity    -> "Opacidad ${formatPercent(settings.sitpZonesOpacity)}"
                SettingDetailItem.TrunkLinesOpacity   -> "Opacidad ${formatPercent(settings.trunkLinesOpacity)}"
                SettingDetailItem.TmStationsMinZoom   -> "Desde ${formatZoom(settings.tmStationsMinZoom)}"
                SettingDetailItem.SitpStopsMinZoom    -> "Desde ${formatZoom(settings.sitpStopsMinZoom)}"
                SettingDetailItem.Footprints3dMinZoom -> "Detalle en ${formatZoom(settings.footprints3dMinZoom)}"
                else                                  -> "Vista previa del mapa"
            }

            Surface(
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                border = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = livePillText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            // Zoom-ruler indicator bar for zoom-threshold settings.
            val zoomThreshold = when (item) {
                SettingDetailItem.TmStationsMinZoom   -> settings.tmStationsMinZoom to MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE
                SettingDetailItem.SitpStopsMinZoom    -> settings.sitpStopsMinZoom to MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE
                SettingDetailItem.Footprints3dMinZoom -> settings.footprints3dMinZoom to MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE
                else                                  -> null
            }
            if (zoomThreshold != null) {
                ZoomRulerPill(
                    currentZoom = zoomThreshold.first,
                    range = zoomThreshold.second,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun PreviewAmenityBadge(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier.size(20.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.onSurface,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun ZoomRulerPill(
    currentZoom: Float,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val fraction    = ((currentZoom - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

    Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
        border = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = formatZoom(range.start),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(colorScheme.surfaceVariant),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceAtLeast(0.06f))
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary),
                )
            }
            Text(
                text = formatZoom(range.endInclusive),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Live telemetry preview card for GTFS-Realtime settings showing active endpoint,
 * route-filtering / HEAD-guard status badges, and estimated bandwidth profile.
 */
@Composable
fun RealtimeSettingsLivePreview(
    config: TransitRealtimeConfig,
    draftUrl: String?,
    draftFiltering: Boolean?,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val effectiveUrl = (draftUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }) ?: config.normalizedBaseUrl
    val isCustom = effectiveUrl != OFFICIAL_GTFS_RT_BASE_URL
    val filteringActive = isCustom && (draftFiltering ?: config.supportsRouteFiltering)
    val hostLabel = effectiveUrl
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .ifEmpty { "gtfs.transmilenio.gov.co" }

    val estimatedKbPerCycle = when {
        filteringActive && config.dataSaverMode -> "~8 KB"
        filteringActive                         -> "~18 KB"
        config.dataSaverMode                    -> "~110 KB"
        else                                    -> "~410 KB"
    }

    val badgeContainer by animateColorAsState(
        targetValue = if (isCustom) colorScheme.tertiaryContainer else colorScheme.primaryContainer,
        label = "rtPreviewBadgeBg",
    )
    val badgeContent by animateColorAsState(
        targetValue = if (isCustom) colorScheme.onTertiaryContainer else colorScheme.onPrimaryContainer,
        label = "rtPreviewBadgeFg",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeContainer),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = badgeContent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCustom) "Proxy personalizado" else "Servidor oficial TransMilenio",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = hostLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = "$estimatedKbPerCycle/ciclo",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RealtimeCapabilityChip(
                    icon = Icons.Rounded.DataSaverOn,
                    label = if (config.dataSaverMode) "Ahorro activo" else "Flujo completo",
                    highlighted = config.dataSaverMode,
                )
                RealtimeCapabilityChip(
                    icon = Icons.Rounded.Shield,
                    label = if (config.useHeadContentLengthGuard) "HEAD activo" else "Sin HEAD",
                    highlighted = config.useHeadContentLengthGuard,
                )
                if (filteringActive) {
                    RealtimeCapabilityChip(
                        icon = Icons.Rounded.Route,
                        label = "?routes=",
                        highlighted = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun RealtimeCapabilityChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainer,
        label = "rtChipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        label = "rtChipFg",
    )
    Surface(
        shape = CircleShape,
        color = bg,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
            )
        }
    }
}

/**
 * Live cache summary preview for local Bogotá transit data (stations, SITP stops,
 * trunk corridors, routes, and live sync progress).
 */
@Composable
fun TransitDataLivePreview(
    summary: TransitCacheSummary,
    syncState: TransitSyncState,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isSyncing   = (syncState == TransitSyncState.Checking) || (syncState == TransitSyncState.Downloading)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Icon(
                        imageVector = if (summary.hasCachedData) Icons.Rounded.CloudDone else Icons.Rounded.Sync,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = when (syncState) {
                        TransitSyncState.Checking    -> "Comprobando actualizaciones…"
                        TransitSyncState.Downloading -> "Descargando cartografía…"
                        is TransitSyncState.Error    -> "Error de sincronización"
                        TransitSyncState.UpToDate    -> if (summary.hasCachedData) "Catálogo actualizado" else "Sin datos locales"
                        TransitSyncState.Idle        -> if (summary.hasCachedData) "Datos en caché listos" else "Esperando sincronización"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                CacheMetricTile(
                    icon = Icons.Rounded.Train,
                    value = "${summary.tmStationsCount}",
                    label = "Estaciones",
                    modifier = Modifier.weight(1f),
                )
                CacheMetricTile(
                    icon = Icons.Rounded.DirectionsBus,
                    value = "${summary.sitpStopsCount}",
                    label = "SITP",
                    modifier = Modifier.weight(1f),
                )
                CacheMetricTile(
                    icon = Icons.Rounded.Route,
                    value = "${summary.routesCount}",
                    label = "Rutas",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CacheMetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * Live preview card displaying the active GTFS route index version, update source
 * (bundled, GitHub Pages, or ~13 KB partial patch), and current sync status.
 */
@Composable
fun GtfsRoutesLivePreview(
    summary: TransitCacheSummary,
    gtfsSyncInfo: GtfsSyncInfo,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val status      = gtfsSyncInfo.status
    val isSyncing   = status is GtfsSyncStatus.Syncing
    val isWarning   = status is GtfsSyncStatus.OutdatedWarning

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when {
                    isSyncing -> CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    isWarning -> Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = when (status) {
                        GtfsSyncStatus.Syncing            -> "Actualizando índice GTFS…"
                        is GtfsSyncStatus.OutdatedWarning -> "Rutas posiblemente desactualizadas"
                        is GtfsSyncStatus.UpToDate        -> "Índice de rutas actualizado"
                        GtfsSyncStatus.Idle               -> "Índice de rutas listo"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                CacheMetricTile(
                    icon = Icons.Rounded.Update,
                    value = formatGtfsVersionShort(gtfsSyncInfo.version),
                    label = "Versión",
                    modifier = Modifier.weight(1f),
                )
                CacheMetricTile(
                    icon = Icons.Rounded.Storage,
                    value = gtfsSourceShortLabel(gtfsSyncInfo.source),
                    label = "Fuente",
                    modifier = Modifier.weight(1f),
                )
                CacheMetricTile(
                    icon = Icons.Rounded.Route,
                    value = "${summary.routesCount}",
                    label = "Rutas",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

internal fun formatGtfsVersionShort(version: String): String {
    val digits = version.filter { it.isDigit() }
    return if (digits.length >= 8) {
        "${digits.substring(0, 4)}-${digits.substring(4, 6)}-${digits.substring(6, 8)}"
    } else {
        version.ifBlank { "—" }
    }
}

internal fun gtfsSourceShortLabel(source: GtfsIndexSource): String = when (source) {
    GtfsIndexSource.BUNDLED       -> "Incluido"
    GtfsIndexSource.REMOTE_FULL   -> "Pages"
    GtfsIndexSource.PARTIAL_PATCH -> "Parche"
}

internal fun gtfsSourceFullLabel(source: GtfsIndexSource): String = when (source) {
    GtfsIndexSource.BUNDLED       -> "Incluido en la app"
    GtfsIndexSource.REMOTE_FULL   -> "GitHub Pages"
    GtfsIndexSource.PARTIAL_PATCH -> "Parche ligero (~13 KB)"
}
