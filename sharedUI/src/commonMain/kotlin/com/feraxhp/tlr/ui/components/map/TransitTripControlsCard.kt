package com.feraxhp.tlr.ui.components.map

import kotlin.math.roundToInt

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

import com.feraxhp.tlr.viewModel.SITP_DESTINATION_RADIUS_STEP_METERS
import com.feraxhp.tlr.viewModel.MAX_SITP_DESTINATION_RADIUS_METERS
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.transit.SelectedStop


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OrderedStopsTimelineCard(
    stops: List<SelectedStop>,
    sitpColor: Color,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onLongPressStop: (SelectedStop) -> Unit = {},
) {
    val colorScheme      = MaterialTheme.colorScheme
    val haptic           = LocalHapticFeedback.current
    val density          = LocalDensity.current
    val currentStops     by rememberUpdatedState(stops)
    val currentOnReorder by rememberUpdatedState(onReorderStop)
    val rowSpacingPx     = with(density) { 8.dp.toPx() }
    val itemHeightsPx    = remember { mutableStateMapOf<String, Float>() }
    var draggingStopKey  by remember { mutableStateOf<String?>(null) }
    var dragOffsetY      by remember { mutableFloatStateOf(0f) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(10.dp),
        ) {
            stops.forEachIndexed { index, stop ->
                // Preserve gesture coroutine identity across live reorders while the finger is down.
                key(stop.stopKey) {
                    val isDragging = draggingStopKey == stop.stopKey
                    val roleLabel  = when (index) {
                        0               -> "Origen"
                        stops.lastIndex -> "Destino"
                        else            -> "Parada ${index + 1}"
                    }
                    val codeLabel = when (stop) {
                        is SelectedStop.TransMilenio -> "TM #${stop.station.stationNumber}"
                        is SelectedStop.Sitp         -> "SITP ${stop.stop.cenefa}"
                    }
                    val badgeColor = TransitZoneColors.colorForZone(stop.zoneLetter)
                        ?: if (stop is SelectedStop.TransMilenio) {
                            TransitOverlayConfig.TransMilenio.colorSeed
                        } else {
                            sitpColor
                        }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDragging) colorScheme.surfaceContainerHigh else Color.Transparent,
                        shadowElevation = if (isDragging) 4.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                scaleX = if (isDragging) 1.015f else 1f
                                scaleY = if (isDragging) 1.015f else 1f
                            }
                            .onGloballyPositioned { coords ->
                                itemHeightsPx[stop.stopKey] = coords.size.height.toFloat()
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                            ) {
                                Text(
                                    text = (index + 1).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TransitZoneColors.contrastingInk(badgeColor),
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPressStop(stop)
                                        },
                                    )
                                    .padding(vertical = 2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = roleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "· $codeLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = stop.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (stop.address.isNotBlank()) {
                                    Text(
                                        text = stop.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .pointerInput(stop.stopKey) {
                                        detectVerticalDragGestures(
                                            onDragStart = {
                                                draggingStopKey = stop.stopKey
                                                dragOffsetY = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            },
                                            onVerticalDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount

                                                val list    = currentStops
                                                val currIdx = list.indexOfFirst { it.stopKey == stop.stopKey }
                                                if (currIdx < 0) return@detectVerticalDragGestures

                                                if (currIdx < list.lastIndex) {
                                                    val nextKey = list[currIdx + 1].stopKey
                                                    val stepPx  = (itemHeightsPx[nextKey] ?: itemHeightsPx[stop.stopKey] ?: 120f) + rowSpacingPx
                                                    if (dragOffsetY > stepPx * 0.52f) {
                                                        currentOnReorder(currIdx, currIdx + 1)
                                                        dragOffsetY -= stepPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                                if (currIdx > 0) {
                                                    val prevKey = list[currIdx - 1].stopKey
                                                    val stepPx  = (itemHeightsPx[prevKey] ?: itemHeightsPx[stop.stopKey] ?: 120f) + rowSpacingPx
                                                    if (dragOffsetY < -stepPx * 0.52f) {
                                                        currentOnReorder(currIdx, currIdx - 1)
                                                        dragOffsetY += stepPx
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggingStopKey = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingStopKey = null
                                                dragOffsetY = 0f
                                            },
                                        )
                                    },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Arrastrar para reordenar ${stop.name}",
                                    tint = if (isDragging) {
                                        colorScheme.primary
                                    } else {
                                        colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    onRemoveStop(stop.stopKey)
                                },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Quitar ${stop.name}",
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * SITP-only action-radius control allowing the user to expand destination matching to nearby
 * SITP stops within a configurable walking radius (`0 m`..`600 m` in `50 m` increments).
 */
@Composable
internal fun SitpDestinationRadiusCard(
    radiusMeters: Int,
    nearbyStopCount: Int,
    sitpColor: Color,
    onRadiusChange: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val maxF        = MAX_SITP_DESTINATION_RADIUS_METERS.toFloat()
    val stepF       = SITP_DESTINATION_RADIUS_STEP_METERS.toFloat()
    val discreteCnt = (MAX_SITP_DESTINATION_RADIUS_METERS / SITP_DESTINATION_RADIUS_STEP_METERS) - 1

    val statusBadge = if (radiusMeters <= 0) {
        "Solo exacto"
    } else if (nearbyStopCount > 0) {
        "$radiusMeters m · +$nearbyStopCount paraderos"
    } else {
        "$radiusMeters m"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
                    contentDescription = null,
                    tint = if (radiusMeters > 0) sitpColor else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Radio en destino (SITP)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                SmallInfoChip(
                    icon = null,
                    label = statusBadge,
                    containerColor = if (radiusMeters > 0) {
                        sitpColor.copy(alpha = 0.16f)
                    } else {
                        colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (radiusMeters > 0) sitpColor else colorScheme.onSurfaceVariant,
                )
            }

            Slider(
                value = radiusMeters.toFloat().coerceIn(0f, maxF),
                onValueChange = { raw ->
                    val snapped = ((raw / stepF).roundToInt() * SITP_DESTINATION_RADIUS_STEP_METERS)
                        .coerceIn(0, MAX_SITP_DESTINATION_RADIUS_METERS)
                    if (snapped != radiusMeters) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        onRadiusChange(snapped)
                    }
                },
                valueRange = 0f..maxF,
                steps = discreteCnt,
                modifier = Modifier.fillMaxWidth(),
            )

            Text(
                text = if (radiusMeters == 0) {
                    "Desliza para incluir rutas que paren cerca de tu destino."
                } else {
                    "Incluyendo rutas que te dejan hasta a $radiusMeters m caminando del destino."
                },
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}
