package com.feraxhp.tlr.ui.components.map

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.realtime.LiveBusFeedState
import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.transit.ActiveJourneyLegDetail
import com.feraxhp.tlr.transit.ActiveJourneyStopRole
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.ActiveJourneyDetail
import com.feraxhp.tlr.transit.ActiveJourneyStop
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.transit.TransitRoute


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ActiveJourneyHeader(
    detail: ActiveJourneyDetail,
    liveBusState: LiveBusFeedState,
    onBack: () -> Unit,
    onDismissSheet: () -> Unit,
    activeFavoriteName: String? = null,
    onLongPressJourney: () -> Unit = {},
) {
    val haptic   = LocalHapticFeedback.current
    val subtitle = when {
        liveBusState.isLoading && liveBusState.buses.isEmpty() -> "Buscando buses en vivo..."
        liveBusState.buses.isEmpty()                           -> "Sin buses en vivo ahora"
        liveBusState.buses.size == 1                           -> "1 bus en vivo en tu viaje"
        else                                                   -> "${liveBusState.buses.size} buses en vivo en tu viaje"
    }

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
                contentDescription = "Volver a opciones",
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressJourney()
                    },
                )
                .padding(vertical = 2.dp),
        ) {
            Text(
                text = activeFavoriteName ?: detail.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ActiveJourneyBody(
    detail: ActiveJourneyDetail,
    liveBusState: LiveBusFeedState,
    transferAccentColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus> = emptyMap(),
    activeFavoriteAlert: FavoriteServiceAlert? = null,
    onSelectLegRoute: (legIndex: Int, routeId: String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onFocusStop: (ActiveJourneyStop) -> Unit,
    onFocusBus: (LiveBusState) -> Unit,
    isOpenedFromFavorite: Boolean = false,
    onRecalculateFavorite: () -> Unit = {},
    onLongPressJourney: () -> Unit = {},
    onLongPressBus: (LiveBusState) -> Unit = {},
    onLongPressRoute: (TransitRoute) -> Unit = {},
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    val haptic       = LocalHapticFeedback.current
    val outOfServiceLegs = detail.legs.mapNotNull { leg ->
        val st = routeStatuses[leg.activeRoute.id] as? RouteOperatingStatus.OutOfService ?: return@mapNotNull null
        leg.activeRoute.shortName to st
    }
    val closingSoonLegs = detail.legs.mapNotNull { leg ->
        val st = routeStatuses[leg.activeRoute.id] as? RouteOperatingStatus.ClosingSoon ?: return@mapNotNull null
        leg.activeRoute.shortName to st
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if ((activeFavoriteAlert != null) && activeFavoriteAlert.affectedByCiclovia) {
            item(key = "active_journey_ciclovia_fav_warning") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cicloviaRole.container,
                    contentColor = cicloviaRole.onContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = cicloviaRole.onContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (activeFavoriteAlert.cicloviaStopsAffected) {
                                    "Viaje guardado afectado por Ciclovía"
                                } else {
                                    "Desvío por Ciclovía en tu viaje guardado"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (activeFavoriteAlert.cicloviaStopsAffected) {
                                    "Alguna parada guardada no opera durante la Ciclovía. Recalcula para ver alternativas."
                                } else {
                                    "Rutas afectadas: ${activeFavoriteAlert.cicloviaAffectedCodes.joinToString(", ")}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (isOpenedFromFavorite) {
                            TextButton(onClick = onRecalculateFavorite) {
                                Text("Recalcular")
                            }
                        }
                    }
                }
            }
        }

        if (outOfServiceLegs.isNotEmpty()) {
            item(key = "active_journey_out_of_service_warning") {
                val summary = outOfServiceLegs.joinToString(" · ") { (code, st) ->
                    "$code (${st.badgeText.lowercase()})"
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ruta fuera de servicio a esta hora",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "No se puede seguir en este momento · $summary",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        } else if (closingSoonLegs.isNotEmpty()) {
            item(key = "active_journey_closing_soon_warning") {
                val codes = closingSoonLegs.joinToString(", ") { it.first }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cicloviaRole.container,
                    contentColor = cicloviaRole.onContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = cicloviaRole.onContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Últimos buses del día",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "$codes pronta a finalizar operación.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
        liveBusState.upcomingBoardingArrival?.let { arrival ->
            item(key = "active_journey_next_boarding_${arrival.bus.vehicleId}") {
                UpcomingBoardingBusCard(
                    arrival = arrival,
                    onClick = onFocusBus,
                )
            }
        }

        item(key = "active_journey_summary") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .combinedClickable(
                        onClick = {},
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressJourney()
                        },
                    ),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SmallInfoChip(
                            icon = null,
                            label = formatStopCount(detail.totalStops),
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
                            icon = Icons.Rounded.DirectionsBus,
                            label = if (liveBusState.buses.size == 1) {
                                "1 bus activo"
                            } else {
                                "${liveBusState.buses.size} buses activos"
                            },
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer,
                        )

                        if (isOpenedFromFavorite) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onRecalculateFavorite()
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Recalcular",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (detail.usesNearbyOrigin) {
                        ActiveWalkRow(
                            text = "Camina ${formatExactMeters(detail.departureWalkMeters)} hasta ${detail.departureStopName.orEmpty()}",
                        )
                    }
                    if (detail.usesNearbyDestination) {
                        ActiveWalkRow(
                            text = "Camina ${formatExactMeters(detail.arrivalWalkMeters)} desde ${detail.arrivalStopName.orEmpty()}",
                        )
                    }

                    if (liveBusState.buses.isNotEmpty()) {
                        Text(
                            text = "Buses en vivo (toca uno para verlo):",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            liveBusState.buses.take(8).forEach { bus ->
                                ActiveLiveBusChip(
                                    bus = bus,
                                    isSelected = bus.vehicleId == liveBusState.selectedVehicleId,
                                    onClick = { onFocusBus(bus) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onLongPressBus(bus)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        detail.legs.forEach { leg ->
            item(key = "active_leg_header_${leg.legIndex}_${leg.activeRoute.id}") {
                ActiveJourneyLegHeaderCard(
                    leg = leg,
                    totalLegs = detail.legs.size,
                    liveCount = liveBusState.buses.count { it.route.id == leg.activeRoute.id },
                    onSelectLegRoute = { routeId -> onSelectLegRoute(leg.legIndex, routeId) },
                    onOpenRouteDetail = { onOpenRouteDetail(leg.activeRoute.id) },
                    onLongPressRoute = { route ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressRoute(route)
                    },
                )
            }

            items(
                count = leg.stops.size,
                key = { idx -> "active_stop_${leg.legIndex}_${idx}_${leg.stops[idx].stopKey}" },
            ) { idx ->
                val stop = leg.stops[idx]
                ActiveJourneyStopRow(
                    stop = stop,
                    routeColorHex = leg.activeRoute.colorHex,
                    transferAccentColor = transferAccentColor,
                    isFirst = idx == 0,
                    isLast = idx == leg.stops.lastIndex,
                    onClick = { onFocusStop(stop) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveJourneyLegHeaderCard(
    leg: ActiveJourneyLegDetail,
    totalLegs: Int,
    liveCount: Int,
    onSelectLegRoute: (String) -> Unit,
    onOpenRouteDetail: () -> Unit,
    onLongPressRoute: (TransitRoute) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RouteColorPill(
                    shortName = leg.activeRoute.shortName,
                    colorHex = leg.activeRoute.colorHex,
                    onClick = onOpenRouteDetail,
                    onLongClick = { onLongPressRoute(leg.activeRoute) },
                )

                Column(modifier = Modifier.weight(1f)) {
                    val stagePrefix = if (totalLegs > 1) "Tramo ${leg.legIndex + 1} · " else ""
                    Text(
                        text = "$stagePrefix${leg.fromStopName} → ${leg.toStopName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildString {
                        append(formatStopCount(leg.stopCount))
                        if (!leg.boardingWagonHint.isNullOrBlank()) {
                            append(" · Vagón ")
                            append(leg.boardingWagonHint)
                        }
                        append(" · ")
                        append(if (liveCount == 1) "1 bus" else "$liveCount buses")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                TextButton(
                    onClick = onOpenRouteDetail,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "Ruta",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            if (leg.alternativeRoutes.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Otras rutas para este tramo:",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        leg.alternativeRoutes.forEach { altRoute ->
                            val isChosen = altRoute.id == leg.activeRoute.id
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isChosen) {
                                            colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        } else {
                                            Color.Transparent
                                        },
                                    )
                                    .padding(2.dp),
                            ) {
                                RouteColorPill(
                                    shortName = altRoute.shortName,
                                    colorHex = altRoute.colorHex,
                                    compact = true,
                                    onClick = { onSelectLegRoute(altRoute.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveJourneyStopRow(
    stop: ActiveJourneyStop,
    routeColorHex: String,
    transferAccentColor: Color,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val routeColor  = remember(routeColorHex, colorScheme.primary) {
        TransitZoneColors.parseHexColor(routeColorHex, colorScheme.primary)
    }

    val dotColor = when (stop.role) {
        ActiveJourneyStopRole.BOARDING     -> colorScheme.primary
        ActiveJourneyStopRole.TRANSFER     -> transferAccentColor
        ActiveJourneyStopRole.ALIGHTING    -> colorScheme.tertiary
        ActiveJourneyStopRole.INTERMEDIATE -> routeColor
    }
    val badgeLabel = when (stop.role) {
        ActiveJourneyStopRole.BOARDING     -> "Sube aquí"
        ActiveJourneyStopRole.TRANSFER     -> "Transbordo"
        ActiveJourneyStopRole.ALIGHTING    -> "Baja aquí"
        ActiveJourneyStopRole.INTERMEDIATE -> null
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(10.dp)
                    .background(if (isFirst) Color.Transparent else routeColor.copy(alpha = 0.65f)),
            )
            Box(
                modifier = Modifier
                    .size(if (badgeLabel != null) 12.dp else 8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(10.dp)
                    .background(if (isLast) Color.Transparent else routeColor.copy(alpha = 0.65f)),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stop.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (badgeLabel != null) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!stop.wagonHint.isNullOrBlank()) {
                Text(
                    text = "Vagón ${stop.wagonHint}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }

        if (badgeLabel != null) {
            SmallInfoChip(
                icon = null,
                label = badgeLabel,
                containerColor = dotColor.copy(alpha = 0.16f),
                contentColor = dotColor,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActiveLiveBusChip(
    bus: LiveBusState,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val bodyColor   = remember(bus.livery.bodyColorHex, colorScheme.primary) {
        TransitZoneColors.parseHexColor(bus.livery.bodyColorHex, colorScheme.primary)
    }
    val labelText = buildString {
        append(bus.route.shortName)
        if (bus.label.isNotBlank()) {
            append(" · ")
            append(bus.label)
        }
        bus.etaToNextStopSeconds?.let {
            append(" · ")
            append(formatEtaSeconds(it))
        }
    }

    Surface(
        shape = CircleShape,
        color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
        border = if (isSelected) BorderStroke(1.2.dp, colorScheme.primary) else null,
        modifier = Modifier
            .clip(CircleShape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(bodyColor),
            )
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ActiveWalkRow(text: String) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
