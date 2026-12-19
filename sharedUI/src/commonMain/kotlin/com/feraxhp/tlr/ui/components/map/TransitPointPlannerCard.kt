package com.feraxhp.tlr.ui.components.map

import kotlin.math.roundToInt

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.POINT_RADIUS_STEP_METERS
import com.feraxhp.tlr.transit.MIN_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.MAX_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.PointSearchState
import com.feraxhp.tlr.transit.PointSearchRole


/**
 * Interactive point-to-point (zone-to-zone) planner card letting less experienced users
 * pick an arbitrary origin point (or live GPS location) and destination point with
 * independent walking-radius sliders (`100 m`..`800 m`).
 */
@Composable
internal fun PointSearchPlannerCard(
    pointSearch: PointSearchState,
    originZoneColor: Color,
    destinationZoneColor: Color,
    onUseMyLocationAsOrigin: () -> Unit,
    onPickPointOnMap: (PointSearchRole) -> Unit,
    onClearPoint: (PointSearchRole) -> Unit,
    onOriginRadiusChange: (Int) -> Unit,
    onDestinationRadiusChange: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            PointEndpointSection(
                badge = "A",
                roleTitle = "Origen",
                accentColor = originZoneColor,
                valueLabel = when {
                    pointSearch.origin != null          -> pointSearch.origin.label
                    pointSearch.usesMyLocationForOrigin -> "Obteniendo tu ubicación..."
                    else                                -> "Toca el mapa o usa tu ubicación"
                },
                isAssigned = pointSearch.origin != null,
                isPickingThisRole = pointSearch.activePickingRole == PointSearchRole.ORIGIN,
                showMyLocationChip = true,
                isMyLocationActive = pointSearch.usesMyLocationForOrigin,
                radiusMeters = pointSearch.originRadiusMeters,
                stopCount = pointSearch.originStopCount,
                onUseMyLocation = onUseMyLocationAsOrigin,
                onPickOnMap = { onPickPointOnMap(PointSearchRole.ORIGIN) },
                onClear = { onClearPoint(PointSearchRole.ORIGIN) },
                onRadiusChange = onOriginRadiusChange,
            )

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))

            PointEndpointSection(
                badge = "B",
                roleTitle = "Destino",
                accentColor = destinationZoneColor,
                valueLabel = pointSearch.destination?.label ?: "Toca el mapa o busca arriba",
                isAssigned = pointSearch.destination != null,
                isPickingThisRole = pointSearch.activePickingRole == PointSearchRole.DESTINATION,
                showMyLocationChip = false,
                isMyLocationActive = false,
                radiusMeters = pointSearch.destinationRadiusMeters,
                stopCount = pointSearch.destinationStopCount,
                onUseMyLocation = {},
                onPickOnMap = { onPickPointOnMap(PointSearchRole.DESTINATION) },
                onClear = { onClearPoint(PointSearchRole.DESTINATION) },
                onRadiusChange = onDestinationRadiusChange,
            )
        }
    }
}

@Composable
private fun PointEndpointSection(
    badge: String,
    roleTitle: String,
    accentColor: Color,
    valueLabel: String,
    isAssigned: Boolean,
    isPickingThisRole: Boolean,
    showMyLocationChip: Boolean,
    isMyLocationActive: Boolean,
    radiusMeters: Int,
    stopCount: Int,
    onUseMyLocation: () -> Unit,
    onPickOnMap: () -> Unit,
    onClear: () -> Unit,
    onRadiusChange: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val minF        = MIN_POINT_RADIUS_METERS.toFloat()
    val maxF        = MAX_POINT_RADIUS_METERS.toFloat()
    val stepF       = POINT_RADIUS_STEP_METERS.toFloat()
    val discreteCnt = ((MAX_POINT_RADIUS_METERS - MIN_POINT_RADIUS_METERS) / POINT_RADIUS_STEP_METERS) - 1

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = roleTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isAssigned) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isAssigned) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isAssigned) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClear()
                    },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Quitar $roleTitle",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (showMyLocationChip) {
                PointActionChip(
                    icon = Icons.Rounded.MyLocation,
                    label = "Mi ubicación",
                    selected = isMyLocationActive,
                    accentColor = accentColor,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onUseMyLocation()
                    },
                )
            }

            PointActionChip(
                icon = Icons.Rounded.AddLocationAlt,
                label = when {
                    isPickingThisRole -> "Tocando mapa..."
                    isAssigned        -> "Cambiar en mapa"
                    else              -> "Fijar en mapa"
                },
                selected = isPickingThisRole,
                accentColor = accentColor,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onPickOnMap()
                },
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Radio",
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val stopsLabel = when {
                !isAssigned    -> "$radiusMeters m"
                stopCount == 0 -> "$radiusMeters m · Sin paradas"
                stopCount == 1 -> "$radiusMeters m · 1 parada"
                else           -> "$radiusMeters m · $stopCount paradas"
            }
            val warnEmpty = isAssigned && (stopCount == 0)
            SmallInfoChip(
                icon = null,
                label = stopsLabel,
                containerColor = if (warnEmpty) {
                    colorScheme.errorContainer
                } else {
                    accentColor.copy(alpha = 0.16f)
                },
                contentColor = if (warnEmpty) colorScheme.onErrorContainer else accentColor,
            )
        }

        Slider(
            value = radiusMeters.toFloat().coerceIn(minF, maxF),
            onValueChange = { raw ->
                val snapped = ((raw / stepF).roundToInt() * POINT_RADIUS_STEP_METERS)
                    .coerceIn(MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS)
                if (snapped != radiusMeters) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    onRadiusChange(snapped)
                }
            },
            valueRange = minF..maxF,
            steps = discreteCnt,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PointActionChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val container   = if (selected) accentColor.copy(alpha = 0.18f) else colorScheme.surfaceContainerHigh
    val content     = if (selected) accentColor else colorScheme.onSurfaceVariant
    val border      = if (selected) BorderStroke(1.dp, accentColor.copy(alpha = 0.7f)) else null

    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        border = border,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}
