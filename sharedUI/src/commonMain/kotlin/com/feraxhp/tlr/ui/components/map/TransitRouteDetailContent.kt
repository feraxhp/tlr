package com.feraxhp.tlr.ui.components.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.InspectedRouteDetail
import com.feraxhp.tlr.transit.InspectedRouteStop


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RouteDetailHeader(
    detail: InspectedRouteDetail,
    onBack: () -> Unit,
    onDismissSheet: () -> Unit,
    onLongPressRoute: () -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Volver",
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressRoute()
                    },
                )
                .padding(vertical = 2.dp),
        ) {
            RouteColorPill(
                shortName = detail.route.shortName,
                colorHex = detail.route.colorHex,
                compact = true,
                onClick = null,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.route.longName.ifBlank { detail.route.shortName },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail.route.agency.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismissSheet),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Ocultar panel",
            )
        }
    }
}

@Composable
internal fun RouteDetailBody(
    detail: InspectedRouteDetail,
    transferAccentColor: Color,
    routeStatus: RouteOperatingStatus? = null,
    onFocusStop: (InspectedRouteStop) -> Unit,
    onToggleStopSelection: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val routeColor  = remember(detail.route.colorHex, colorScheme.primary) {
        TransitZoneColors.parseHexColor(
            hex = detail.route.colorHex,
            fallback = colorScheme.primary,
        )
    }
    var focusedStopKey by remember(detail.route.id) { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "route_detail_summary") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmallInfoChip(
                            icon = null,
                            label = formatStopCount(detail.stops.size),
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                        )
                        if (detail.totalDistanceMeters > 0.0) {
                            SmallInfoChip(
                                icon = null,
                                label = formatDistance(detail.totalDistanceMeters),
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurfaceVariant,
                            )
                        }
                        SmallInfoChip(
                            icon = null,
                            label = detail.route.agency.label,
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.onSurfaceVariant,
                        )
                    }

                    if (detail.stops.size >= 2) {
                        Text(
                            text = "${detail.stops.first().name} → ${detail.stops.last().name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        item(key = "route_detail_schedule") {
            RouteScheduleCard(
                route = detail.route,
                status = routeStatus,
            )
        }

        item(key = "route_detail_stops_header") {
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            ) {
                SectionHeader(title = "Recorrido (${detail.stops.size} paradas)")
                Text(
                    text = "Toca una parada para ubicarla en el mapa o + para añadirla a tu viaje.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        itemsIndexed(
            items = detail.stops,
            key = { index, stop -> "detail_stop_${index}_${stop.stopKey}" },
        ) { index, stop ->
            RouteTimelineStopRow(
                stop = stop,
                isFirst = index == 0,
                isLast = index == detail.stops.lastIndex,
                isFocused = stop.stopKey == focusedStopKey,
                routeColor = routeColor,
                transferAccentColor = transferAccentColor,
                onRowClick = {
                    if ((stop.longitude != null) && (stop.latitude != null)) {
                        focusedStopKey = stop.stopKey
                        onFocusStop(stop)
                    }
                },
                onToggleSelect = { onToggleStopSelection(stop.stopKey) },
            )
        }
    }
}

@Composable
private fun RouteTimelineStopRow(
    stop: InspectedRouteStop,
    isFirst: Boolean,
    isLast: Boolean,
    isFocused: Boolean,
    routeColor: Color,
    transferAccentColor: Color,
    onRowClick: () -> Unit,
    onToggleSelect: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val hasCoords   = (stop.longitude != null) && (stop.latitude != null)
    val dotColor    = when {
        stop.isSelectedStop -> colorScheme.primary
        stop.isTransferStop -> transferAccentColor
        else                -> routeColor
    }
    val dotSize = if (stop.isSelectedStop || stop.isTransferStop || isFocused) 12.dp else 8.dp
    val rowBg   = if (isFocused) {
        colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        Color.Transparent
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .clickable(enabled = hasCoords, onClick = onRowClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        // Vertical timeline rail + stop marker.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(12.dp)
                    .background(if (isFirst) Color.Transparent else routeColor.copy(alpha = 0.45f)),
            )
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(12.dp)
                    .background(if (isLast) Color.Transparent else routeColor.copy(alpha = 0.45f)),
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stop.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (stop.isSelectedStop || stop.isTransferStop || isFocused) {
                        FontWeight.SemiBold
                    } else {
                        FontWeight.Normal
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )

                if (stop.isSelectedStop) {
                    SmallInfoChip(
                        icon = null,
                        label = "Seleccionada",
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                    )
                } else if (stop.isTransferStop) {
                    SmallInfoChip(
                        icon = null,
                        label = "Transbordo",
                        containerColor = transferAccentColor.copy(alpha = 0.20f),
                        contentColor = colorScheme.onSurface,
                    )
                }
            }

            if (!stop.wagonHint.isNullOrBlank()) {
                Text(
                    text = "Vagón ${stop.wagonHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        if (hasCoords) {
            IconButton(
                onClick = onToggleSelect,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (stop.isSelectedStop) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.AddCircleOutline
                    },
                    contentDescription = if (stop.isSelectedStop) {
                        "Quitar ${stop.name}"
                    } else {
                        "Seleccionar ${stop.name}"
                    },
                    tint = if (stop.isSelectedStop) {
                        colorScheme.primary
                    } else {
                        colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
