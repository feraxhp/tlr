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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.realtime.UpcomingBoardingArrival
import com.feraxhp.tlr.transit.realtime.DetectedBoardedBus
import com.feraxhp.tlr.transit.realtime.LiveBusState


/**
 * Compact floating indicator shown at the top of the map while Follow Bus mode is active,
 * allowing the user to reopen the bus's detail sheet or release camera tracking with one tap.
 */
@Composable
fun FollowingBusPill(
    bus: LiveBusState,
    onOpenBusDetail: () -> Unit,
    onStopFollowing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val label       = if (bus.label.isNotBlank()) {
        "Siguiendo ${bus.route.shortName} · ${bus.label}"
    } else {
        "Siguiendo bus ${bus.route.shortName}"
    }

    Surface(
        shape = CircleShape,
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onOpenBusDetail()
                    }
                    .padding(vertical = 2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.GpsFixed,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                        onStopFollowing()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "Soltar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dejar de seguir",
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

/**
 * Gentle floating prompt surfaced when GPS proximity, heading, and speed suggest the user
 * is riding one of the tracked buses.
 */
@Composable
fun BoardedBusSuggestionPill(
    detected: DetectedBoardedBus,
    onFollow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val bus         = detected.bus
    val title       = if (bus.label.isNotBlank()) {
        "¿Vas en el ${bus.route.shortName} (${bus.label})?"
    } else {
        "¿Vas en el bus ${bus.route.shortName}?"
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surfaceContainerHigh,
        contentColor = colorScheme.onSurface,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
        shadowElevation = 5.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DirectionsBus,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )

            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )

            Surface(
                shape = CircleShape,
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onFollow()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Seguir",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Descartar sugerencia",
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismiss()
                    }
                    .padding(4.dp),
            )
        }
    }
}

/**
 * Highlight card showing the soonest approaching bus heading toward the user's boarding
 * station, including live ETA, remaining along-route distance, and bunching warning when
 * another bus is trailing right behind (< 100 m).
 */
@Composable
internal fun UpcomingBoardingBusCard(
    arrival: UpcomingBoardingArrival,
    onClick: (LiveBusState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val bus         = arrival.bus
    val etaLine     = if (arrival.etaSeconds <= 0) {
        "Llegando ahora · ${formatExactMeters(arrival.distanceMeters)}"
    } else {
        "Llega en ~${formatEtaSeconds(arrival.etaSeconds)} · ${formatExactMeters(arrival.distanceMeters)}"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.primaryContainer.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick(bus)
            },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RouteColorPill(
                    shortName = bus.route.shortName,
                    colorHex = bus.route.colorHex,
                    compact = true,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Próximo bus hacia ${arrival.boardingStopName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = etaLine,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (bus.label.isNotBlank()) {
                    Text(
                        text = bus.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (bus.bunchingCount >= 2) {
                val bunchText = if (bus.hasBusBehind) {
                    val distNote = bus.trailingBusDistanceMeters?.let { " (a ${it.roundToInt()} m)" }.orEmpty()
                    "${bus.bunchingCount} buses juntos — si va lleno, otro viene justo atrás$distNote"
                } else {
                    "${bus.bunchingCount} buses juntos en esta ruta (< 100 m)"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colorScheme.tertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = bunchText,
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.tertiary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Subtle alert banner displayed inside [LiveBusDetailBody] when 2 or more buses on the same
 * route are bunched within 100 meters of each other.
 */
@Composable
internal fun BunchingAlertBanner(
    bunchingCount: Int,
    hasBusBehind: Boolean,
    trailingDistanceMeters: Double?,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val message     = if (hasBusBehind) {
        val distNote = trailingDistanceMeters?.let { " (~${it.roundToInt()} m)" }.orEmpty()
        "$bunchingCount buses juntos — si va lleno, otro viene justo atrás$distNote"
    } else {
        "$bunchingCount buses juntos en esta ruta (< 100 m)"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.tertiaryContainer.copy(alpha = 0.65f),
        contentColor = colorScheme.onTertiaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colorScheme.tertiary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Buses pegados (< 100 m)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onTertiaryContainer.copy(alpha = 0.88f),
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
        }
    }
}
