package com.feraxhp.tlr.ui.components.map

import kotlin.math.roundToInt

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.RouteVariantKind
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SingleStopInfoCard(
    stop: SelectedStop,
    sitpColor: Color,
    onLongClick: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val zoneColor   = TransitZoneColors.colorForZone(stop.zoneLetter)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .let { mod ->
                if (onLongClick != null) {
                    mod.combinedClickable(
                        onClick = {},
                        onLongClick = onLongClick,
                    )
                } else {
                    mod
                }
            },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (stop) {
                    is SelectedStop.TransMilenio -> {
                        if (stop.zoneLetter.isNotBlank() && (zoneColor != null)) {
                            ZoneLetterBadge(letter = stop.zoneLetter, background = zoneColor)
                        }
                        SmallInfoChip(
                            icon = Icons.Rounded.Train,
                            label = if (stop.isPortal) "Portal" else "Estación",
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                        )
                        if (stop.station.stationNumber.isNotBlank()) {
                            SmallInfoChip(
                                icon = null,
                                label = "N.º ${stop.station.stationNumber}",
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    is SelectedStop.Sitp -> {
                        SmallInfoChip(
                            icon = Icons.Rounded.DirectionsBus,
                            label = "SITP",
                            containerColor = sitpColor.copy(alpha = 0.16f),
                            contentColor = sitpColor,
                        )
                        if (stop.zoneLetter.isNotBlank() && (zoneColor != null)) {
                            ZoneLetterBadge(letter = stop.zoneLetter, background = zoneColor)
                        }
                        if (stop.stop.cenefa.isNotBlank()) {
                            SmallInfoChip(
                                icon = null,
                                label = "Cenefa ${stop.stop.cenefa}",
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (stop.address.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stop.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when (stop) {
                is SelectedStop.TransMilenio -> {
                    val subtitleParts = buildList {
                        if (stop.station.trunkLine.isNotBlank()) add("Troncal ${stop.station.trunkLine}")
                        if (stop.station.wagonCount > 0) {
                            val label = if (stop.station.wagonCount == 1) "vagón" else "vagones"
                            add("${stop.station.wagonCount} $label")
                        }
                    }
                    if (subtitleParts.isNotEmpty()) {
                        Text(
                            text = subtitleParts.joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }

                    if (stop.station.hasBikeParking || stop.station.hasWifi) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (stop.station.hasBikeParking) {
                                val bikeLabel = if (stop.station.bikeCapacity > 0) {
                                    "Biciparqueadero (${stop.station.bikeCapacity})"
                                } else {
                                    "Biciparqueadero"
                                }
                                SmallInfoChip(
                                    icon = Icons.Rounded.PedalBike,
                                    label = bikeLabel,
                                    containerColor = colorScheme.surfaceContainerHighest,
                                    contentColor = colorScheme.onSurface,
                                )
                            }
                            if (stop.station.hasWifi) {
                                SmallInfoChip(
                                    icon = Icons.Rounded.Wifi,
                                    label = "Wi-Fi",
                                    containerColor = colorScheme.surfaceContainerHighest,
                                    contentColor = colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                is SelectedStop.Sitp -> {
                    val locality = stop.stop.locality.trim()
                    if (locality.isNotBlank()) {
                        Text(
                            text = "Localidad: $locality",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SingleStopRouteRow(
    route: TransitRoute,
    isSelected: Boolean,
    wagonHint: String?,
    status: RouteOperatingStatus? = null,
    onRowClick: () -> Unit,
    onPillClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val isOutOfService = status?.isOutOfService == true
    val container      = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainer
    val border         = if (isSelected) BorderStroke(1.5.dp, colorScheme.primary) else null

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onRowClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .graphicsLayer { alpha = if (isOutOfService) 0.58f else 1f }
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            RouteColorPill(
                shortName = route.shortName,
                colorHex = route.colorHex,
                onClick = onPillClick,
                onLongClick = onLongClick,
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = route.longName.ifBlank { route.shortName },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                val metaText = buildString {
                    append(route.agency.label)
                    if (!wagonHint.isNullOrBlank()) {
                        append(" · Vagón ")
                        append(wagonHint)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (route.activeVariantKind != RouteVariantKind.REGULAR) {
                        RouteVariantChip(variantKind = route.activeVariantKind)
                    }
                }
            }

            RouteServiceStatusBadge(status = status)

            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Ruta seleccionada",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Official-color route badge pill (e.g., `G47`, `B12`, `A606`, `10-11`) with automatic
 * high-contrast ink. When [onClick] is provided, tapping the pill navigates to that
 * route's dedicated detail view inside the Bottom Sheet.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RouteColorPill(
    shortName: String,
    colorHex: String,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val fallbackColor = MaterialTheme.colorScheme.primary
    val bgColor       = remember(colorHex, fallbackColor) {
        TransitZoneColors.parseHexColor(hex = colorHex, fallback = fallbackColor)
    }
    val inkColor  = remember(bgColor) { TransitZoneColors.contrastingInk(bgColor) }
    val pillShape = RoundedCornerShape(8.dp)
    val baseMod   = Modifier
        .defaultMinSize(minWidth = if (compact) 48.dp else 56.dp)
        .clip(pillShape)
        .let { mod ->
            when {
                (onClick != null) || (onLongClick != null) -> mod.combinedClickable(
                    onClick = { onClick?.invoke() },
                    onLongClick = onLongClick,
                )
                else -> mod
            }
        }

    Surface(
        shape = pillShape,
        color = bgColor,
        contentColor = inkColor,
        modifier = baseMod,
    ) {
        Text(
            text = shortName,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 4.dp else 6.dp,
            ),
        )
    }
}

@Composable
internal fun ZoneLetterBadge(
    letter: String,
    background: Color,
) {
    val ink = remember(background) { TransitZoneColors.contrastingInk(background) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(background),
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = ink,
        )
    }
}

@Composable
internal fun SmallInfoChip(
    icon: ImageVector?,
    label: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            icon?.let { vector ->
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun LoadingRoutesRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 12.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = "Cargando rutas oficiales…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(top = 2.dp),
    )
}

@Composable
internal fun EmptyRoutesNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

internal fun formatStopCount(count: Int): String {
    return if (count == 1) "1 parada" else "$count paradas"
}

internal fun formatDistance(meters: Double): String {
    if (meters <= 0.0) return "—"
    if (meters < 1_000.0) {
        val rounded = ((meters / 50.0).toInt().coerceAtLeast(1)) * 50
        return "$rounded m"
    }
    val tenths = ((meters / 100.0) + 0.5).toInt()
    val km     = tenths / 10
    val dec    = tenths % 10
    return "$km.$dec km"
}

internal fun formatExactMeters(meters: Double): String {
    if (meters <= 0.0) return "0 m"
    if (meters < 1_000.0) {
        val rounded = ((meters / 5.0).roundToInt().coerceAtLeast(1)) * 5
        return "$rounded m"
    }
    val tenths = ((meters / 100.0) + 0.5).toInt()
    val km     = tenths / 10
    val dec    = tenths % 10
    return "$km.$dec km"
}

internal fun buildCollapsedSummary(
    state: TransitSelectionState,
    selectedBus: LiveBusState? = null,
): String {
    selectedBus?.let { bus ->
        val id = bus.label.ifBlank { bus.licensePlate }.ifBlank { "#${bus.vehicleId}" }
        return "Bus ${bus.route.shortName} · $id"
    }
    state.inspectedRoute?.let { detail ->
        return "Ruta ${detail.route.shortName} · ${detail.route.longName}"
    }
    state.activeJourney?.let { journey ->
        return journey.title
    }
    if (state.pointSearch.isActive) {
        val pt = state.pointSearch
        return when {
            pt.isReadyToRoute && state.directJourneys.isNotEmpty() ->
                "Por zonas · ${state.directJourneys.size} directas"
            pt.isReadyToRoute && state.transferHubGroups.isNotEmpty() ->
                "Por zonas · ${state.transferHubGroups.size} transbordos"
            pt.origin != null -> "Origen listo · falta destino"
            else              -> "Buscar por zonas"
        }
    }
    return when (val stopCount = state.selectedStops.size) {
        0 -> {
            val count = state.pinnedRouteIds.size
            if (count == 1) "1 ruta seleccionada" else "$count rutas seleccionadas"
        }
        1 -> {
            val name   = state.selectedStops.first().name
            val routes = state.singleStopRoutes.size
            if (routes > 0) "$name · $routes rutas" else name
        }
        else -> {
            val parts = buildList {
                add("$stopCount estaciones")
                if (state.directJourneys.isNotEmpty()) {
                    add("${state.directJourneys.size} directas")
                } else if (state.transferHubGroups.isNotEmpty()) {
                    add("${state.transferHubGroups.size} transbordos")
                }
            }
            parts.joinToString(" · ")
        }
    }
}
