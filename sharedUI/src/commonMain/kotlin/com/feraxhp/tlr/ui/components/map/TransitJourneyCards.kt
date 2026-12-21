package com.feraxhp.tlr.ui.components.map

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.RouteVariantKind
import com.feraxhp.tlr.transit.TransferHubGroup
import com.feraxhp.tlr.transit.TransferLegGroup
import com.feraxhp.tlr.transit.JourneyOption
import com.feraxhp.tlr.transit.TransitRoute


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DirectJourneyCard(
    journey: JourneyOption,
    isActiveOnMap: Boolean,
    isExplicitPick: Boolean,
    routeStatuses: Map<String, RouteOperatingStatus> = emptyMap(),
    onCardClick: () -> Unit,
    onPillClick: () -> Unit,
    onCardLongClick: (() -> Unit)? = null,
    onPillLongClick: (() -> Unit)? = null,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val leg            = journey.legs.first()
    val status         = routeStatuses[leg.route.id]
    val isOutOfService = status is RouteOperatingStatus.OutOfService
    val container      = if (isActiveOnMap) {
        colorScheme.primaryContainer.copy(alpha = if (isExplicitPick) 0.65f else 0.35f)
    } else {
        colorScheme.surfaceContainer
    }
    val border = if (isActiveOnMap) {
        BorderStroke(
            width = if (isExplicitPick) 1.6.dp else 1.dp,
            color = colorScheme.primary.copy(alpha = if (isExplicitPick) 1f else 0.5f),
        )
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = onCardLongClick,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.graphicsLayer { alpha = if (isOutOfService) 0.60f else 1f },
            ) {
                RouteColorPill(
                    shortName = leg.route.shortName,
                    colorHex = leg.route.colorHex,
                    onClick = onPillClick,
                    onLongClick = onPillLongClick,
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = leg.route.longName.ifBlank { leg.route.shortName },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val meta = buildString {
                        append(formatStopCount(journey.totalStops))
                        append(" · ")
                        append(formatDistance(journey.totalDistanceMeters))
                        if (!leg.boardingWagonHint.isNullOrBlank()) {
                            append(" · Vagón ")
                            append(leg.boardingWagonHint)
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (leg.route.activeVariantKind != RouteVariantKind.REGULAR) {
                        RouteVariantChip(variantKind = leg.route.activeVariantKind)
                    }

                    if (journey.usesNearbyOrigin) {
                        WalkSegmentNote(
                            text = "Camina ${formatExactMeters(journey.departureWalkMeters)} hasta ${journey.departureStopName.orEmpty()}",
                        )
                    }

                    if (journey.usesNearbyDestination) {
                        WalkSegmentNote(
                            text = "Camina ${formatExactMeters(journey.arrivalWalkMeters)} desde ${journey.arrivalStopName.orEmpty()}",
                        )
                    }
                }

                if (status is RouteOperatingStatus.ClosingSoon) {
                    RouteServiceStatusBadge(status = status)
                }

                if (isExplicitPick) {
                    SmallInfoChip(
                        icon = Icons.Rounded.CheckCircle,
                        label = "Usar viaje",
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    )
                } else if (isActiveOnMap) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Visible en el mapa",
                        tint = colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (isOutOfService) {
                OutOfServiceJourneyBanner(
                    text = "Fuera de servicio · No se puede seguir a esta hora (${status.badgeText.lowercase()})",
                )
            }
        }
    }
}

/**
 * Grouped transfer hub card uniting every route serving the same transfer station(s) into
 * one scannable card, with clickable route pills per stage.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun TransferHubCard(
    group: TransferHubGroup,
    isActiveOnMap: Boolean,
    isExplicitPick: Boolean,
    transferAccentColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus> = emptyMap(),
    onCardClick: () -> Unit,
    onPillClick: (String) -> Unit,
    onCardLongClick: (() -> Unit)? = null,
    onPillLongClick: ((TransitRoute) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val hasUnavailableStage = group.legGroups.any { legGroup ->
        legGroup.routes.isNotEmpty() && legGroup.routes.all { route ->
            routeStatuses[route.id]?.isOutOfService == true
        }
    }
    val container   = if (isActiveOnMap) {
        colorScheme.primaryContainer.copy(alpha = 0.48f)
    } else {
        colorScheme.surfaceContainer
    }
    val border = if (isActiveOnMap) {
        BorderStroke(1.6.dp, colorScheme.primary)
    } else {
        BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))
    }

    val hubTitle = group.transferStops.joinToString(" · ") { it.name }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onCardClick,
                onLongClick = onCardLongClick,
            ),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (hasUnavailableStage) 0.65f else 1f },
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = transferAccentColor,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transbordo en $hubTitle",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Desde ${formatStopCount(group.bestTotalStops)} · ${formatDistance(group.bestDistanceMeters)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }

                if (isExplicitPick) {
                    SmallInfoChip(
                        icon = Icons.Rounded.CheckCircle,
                        label = "Usar viaje",
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    )
                } else if (isActiveOnMap) {
                    SmallInfoChip(
                        icon = Icons.Rounded.CheckCircle,
                        label = "En el mapa",
                        containerColor = colorScheme.primary.copy(alpha = 0.78f),
                        contentColor = colorScheme.onPrimary,
                    )
                }
            }

            if (hasUnavailableStage) {
                OutOfServiceJourneyBanner(
                    text = "No se puede seguir a esta hora · Alguna etapa está fuera de servicio",
                )
            }

            if (group.usesNearbyOrigin) {
                WalkSegmentNote(
                    text = "Camina ${formatExactMeters(group.departureWalkMeters)} hasta ${group.departureStopName.orEmpty()}",
                )
            }

            if (group.usesNearbyDestination) {
                WalkSegmentNote(
                    text = "Camina ${formatExactMeters(group.arrivalWalkMeters)} desde ${group.arrivalStopName.orEmpty()}",
                )
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            group.legGroups.forEachIndexed { stageIdx, legGroup ->
                TransferLegGroupSection(
                    stageNumber = stageIdx + 1,
                    legGroup = legGroup,
                    routeStatuses = routeStatuses,
                    onPillClick = onPillClick,
                    onPillLongClick = onPillLongClick,
                )
            }
        }
    }
}

@Composable
private fun OutOfServiceJourneyBanner(
    text: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colorScheme.errorContainer,
        contentColor = colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WalkSegmentNote(
    text: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.DirectionsWalk,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(14.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferLegGroupSection(
    stageNumber: Int,
    legGroup: TransferLegGroup,
    routeStatuses: Map<String, RouteOperatingStatus>,
    onPillClick: (String) -> Unit,
    onPillLongClick: ((TransitRoute) -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "$stageNumber. ${legGroup.fromStopName} → ${legGroup.toStopName} (${formatStopCount(legGroup.bestStopCount)})",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            legGroup.routes.forEach { route ->
                val isOutOfService = routeStatuses[route.id]?.isOutOfService == true
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.graphicsLayer { alpha = if (isOutOfService) 0.42f else 1f },
                ) {
                    RouteColorPill(
                        shortName = route.shortName,
                        colorHex = route.colorHex,
                        compact = true,
                        onClick = { onPillClick(route.id) },
                        onLongClick = onPillLongClick?.let { handler -> { handler(route) } },
                    )
                }
            }
        }
    }
}
