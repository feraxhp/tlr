package com.feraxhp.tlr.ui.components.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import com.feraxhp.ktheme.colors.ColorRole
import com.feraxhp.ktheme.colors.rememberHarmonizedColorRole
import com.feraxhp.tlr.transit.CicloviaStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.RouteVariantKind
import com.feraxhp.tlr.transit.ServiceDayType
import com.feraxhp.tlr.transit.TransitRoute


private val CICLOVIA_YELLOW_SEED    = Color(0xFFEAB308)
private val ACTIVE_SERVICE_SEED     = Color(0xFF16A34A)
private val OUT_OF_SERVICE_RED_SEED = Color(0xFFDC2626)

/**
 * Harmonized warm yellow-amber Material 3 [ColorRole] shared across Ciclovía surfaces,
 * badges, and warning banners so they blend calmly with both light and dark map themes.
 */
@Composable
internal fun rememberCicloviaColorRole(): ColorRole {
    return rememberHarmonizedColorRole(seed = CICLOVIA_YELLOW_SEED)
}

@Composable
private fun rememberActiveServiceColorRole(): ColorRole {
    return rememberHarmonizedColorRole(seed = ACTIVE_SERVICE_SEED)
}

@Composable
private fun rememberOutOfServiceColorRole(): ColorRole {
    return rememberHarmonizedColorRole(seed = OUT_OF_SERVICE_RED_SEED)
}

/**
 * Circular Ciclovía status indicator placed beside the `"Mapa"` title pill in the top bar.
 * Harmonized with the active light/dark Material theme so it complements the map without
 * stealing visual focus, while keeping both states unmistakably distinct:
 * - Real / automatic Ciclovía: harmonized emerald green container with live green dot.
 * - Forced / manual Ciclovía: neutral top-bar surface with golden accent ring and `"M"` badge.
 */
@Composable
internal fun CicloviaTopBarIndicator(
    status: CicloviaStatus,
    size: Dp,
    tonalElevation: Dp,
    shadowElevation: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    val liveRole     = rememberActiveServiceColorRole()
    val haptic       = LocalHapticFeedback.current
    val isForced     = status.isForcedOn

    val bgColor = if (isForced) {
        lerp(
            start = colorScheme.surfaceContainerHigh,
            stop = cicloviaRole.container,
            fraction = 0.28f,
        ).copy(alpha = 0.94f)
    } else {
        liveRole.container.copy(alpha = 0.94f)
    }
    val inkColor = if (isForced) cicloviaRole.color else liveRole.onContainer
    val border   = if (isForced) {
        BorderStroke(1.25.dp, cicloviaRole.color.copy(alpha = 0.72f))
    } else {
        BorderStroke(1.dp, liveRole.color.copy(alpha = 0.45f))
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        },
        shape = CircleShape,
        color = bgColor,
        contentColor = inkColor,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = border,
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = if (isForced) {
                    "Modo Ciclovía forzado manualmente. Toca para ver horarios"
                } else {
                    "Ciclovía activa ahora. Toca para ver horarios"
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.PedalBike,
                contentDescription = null,
                tint = inkColor,
                modifier = Modifier.size(21.dp),
            )

            // Corner state pip: live green dot for real active Ciclovía vs "M" pip for manual mode.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(if (isForced) 14.dp else 9.dp)
                    .clip(CircleShape)
                    .background(if (isForced) cicloviaRole.color else liveRole.color),
            ) {
                if (isForced) {
                    Text(
                        text = "M",
                        fontSize = 8.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = cicloviaRole.onColor,
                    )
                }
            }
        }
    }
}

/**
 * Dialog displaying official IDRD Bogotá Ciclovía schedules, current real vs forced state,
 * next scheduled Ciclovía date, Ciclovía Nocturna info, and manual mode controls.
 */
@Composable
internal fun CicloviaInfoDialog(
    status: CicloviaStatus,
    onToggleManualMode: () -> Unit,
    onResetToAuto: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    val liveRole     = rememberActiveServiceColorRole()
    val haptic       = LocalHapticFeedback.current

    val stateTitle = when {
        status.isAutoActive && status.isEffectiveActive -> "Ciclovía activa en este momento"
        status.isForcedOn                               -> "Modo Ciclovía forzado manualmente"
        status.isForcedOff                              -> "Ciclovía en curso (desactivada manualmente)"
        else                                            -> "Sin Ciclovía en este horario"
    }
    val stateAccent = when {
        status.isForcedOn                               -> cicloviaRole.color
        status.isAutoActive && status.isEffectiveActive -> liveRole.color
        else                                            -> colorScheme.onSurfaceVariant
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            status.isForcedOn        -> cicloviaRole.container
                            status.isEffectiveActive -> liveRole.container
                            else                     -> colorScheme.surfaceContainerHighest
                        },
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PedalBike,
                    contentDescription = null,
                    tint = when {
                        status.isForcedOn        -> cicloviaRole.onContainer
                        status.isEffectiveActive -> liveRole.onContainer
                        else                     -> colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
        },
        title = {
            Text(
                text = "Ciclovía de Bogotá",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(stateAccent),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stateTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = status.nextCicloviaLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CicloviaInfoRow(
                        icon = Icons.Rounded.Schedule,
                        title = "Horario oficial IDRD",
                        body = "Domingos y festivos colombianos de 7:00 a. m. a 2:00 p. m. (no opera el 1 de enero).",
                    )
                    CicloviaInfoRow(
                        icon = Icons.Rounded.NightlightRound,
                        title = "Ciclovía Nocturna",
                        body = "Jueves especiales en agosto y diciembre (6:00 p. m. – 11:59 p. m.). Puedes activar el modo manualmente con el botón de bicicleta.",
                    )
                    if (status.affectedRoutesCount > 0) {
                        CicloviaInfoRow(
                            icon = Icons.Rounded.DirectionsBus,
                            title = "Rutas y corredores",
                            body = "${status.affectedRoutesCount} rutas con desvío oficial GTFS y 16 corredores viales IDRD en línea punteada.",
                        )
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Modo Ciclovía en el mapa",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (status.isEffectiveActive) {
                                "Mostrando desvíos y corredores punteados"
                            } else {
                                "Mostrando trazados habituales"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = status.isEffectiveActive,
                        onCheckedChange = {
                            haptic.performHapticFeedback(
                                if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            onToggleManualMode()
                        },
                    )
                }

                if (status.isForcedOn || status.isForcedOff) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onResetToAuto()
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Volver a automático")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        },
    )
}

@Composable
private fun CicloviaInfoRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Compact status chip for search results, station route rows, and journey cards:
 * - Red error badge (`"Abre 4:00 a. m."`) when out of service.
 * - Harmonized amber badge (`"Últimos buses"`) when closing soon or running past static close.
 */
@Composable
internal fun RouteServiceStatusBadge(
    status: RouteOperatingStatus?,
    modifier: Modifier = Modifier,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    when (status) {
        is RouteOperatingStatus.OutOfService -> {
            Surface(
                shape = CircleShape,
                color = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer,
                modifier = modifier,
            ) {
                Text(
                    text = status.badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }

        is RouteOperatingStatus.ClosingSoon -> {
            Surface(
                shape = CircleShape,
                color = cicloviaRole.container,
                contentColor = cicloviaRole.onContainer,
                modifier = modifier,
            ) {
                Text(
                    text = status.badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }

        else -> Unit
    }
}

/**
 * Compact badge shown on routes currently displaying a Ciclovía or Festivo variant path.
 */
@Composable
internal fun RouteVariantChip(
    variantKind: RouteVariantKind,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    when (variantKind) {
        RouteVariantKind.CICLOVIA -> {
            SmallInfoChip(
                icon = Icons.Rounded.PedalBike,
                label = "Ciclovía",
                containerColor = cicloviaRole.container,
                contentColor = cicloviaRole.onContainer,
            )
        }
        RouteVariantKind.FESTIVO -> {
            SmallInfoChip(
                icon = Icons.Rounded.CalendarMonth,
                label = "Festivo",
                containerColor = colorScheme.tertiaryContainer,
                contentColor = colorScheme.onTertiaryContainer,
            )
        }
        RouteVariantKind.REGULAR -> Unit
    }
}

/**
 * Warning chip rendered on saved favorite routes/journeys impacted by active Ciclovía mode.
 */
@Composable
internal fun FavoriteCicloviaWarningChip(
    alert: FavoriteServiceAlert,
) {
    if (!alert.affectedByCiclovia) return
    val cicloviaRole = rememberCicloviaColorRole()
    val label = if (alert.cicloviaStopsAffected) {
        "Ciclovía · Parada afectada"
    } else {
        "Desvío por Ciclovía"
    }
    SmallInfoChip(
        icon = Icons.Rounded.WarningAmber,
        label = label,
        containerColor = cicloviaRole.container,
        contentColor = cicloviaRole.onContainer,
    )
}

/**
 * Structured schedule & live operating status card shown inside [RouteDetailBody].
 */
@Composable
internal fun RouteScheduleCard(
    route: TransitRoute,
    status: RouteOperatingStatus?,
    modifier: Modifier = Modifier,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    val liveRole     = rememberActiveServiceColorRole()
    val closedRole   = rememberOutOfServiceColorRole()
    if (route.schedule.isEmpty && (status == null || status is RouteOperatingStatus.Unknown)) return

    val (dotColor, statusText, statusInk) = when (status) {
        is RouteOperatingStatus.InService    -> Triple(liveRole.color, status.summaryText, colorScheme.onSurface)
        is RouteOperatingStatus.ClosingSoon  -> Triple(cicloviaRole.color, status.summaryText, cicloviaRole.color)
        is RouteOperatingStatus.OutOfService -> Triple(closedRole.color, status.detailText, colorScheme.error)
        else                                 -> Triple(colorScheme.outline, "Horario oficial GTFS", colorScheme.onSurfaceVariant)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = statusInk,
                    modifier = Modifier.weight(1f),
                )
                if (route.activeVariantKind != RouteVariantKind.REGULAR) {
                    RouteVariantChip(variantKind = route.activeVariantKind)
                }
            }

            if (!route.schedule.isEmpty) {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ServiceDayType.entries.forEach { dayType ->
                        val formattedRange = route.schedule.formatDayRange(dayType)
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = dayType.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formattedRange ?: "Sin servicio",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (formattedRange != null) FontWeight.Medium else FontWeight.Normal,
                                textAlign = TextAlign.End,
                                color = if (formattedRange != null) {
                                    colorScheme.onSurface
                                } else {
                                    colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                },
                            )
                        }
                    }

                    val cicloviaRange = route.cicloviaSchedule?.formatDayRange(ServiceDayType.SUNDAY_HOLIDAY)
                    if (cicloviaRange != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PedalBike,
                                    contentDescription = null,
                                    tint = cicloviaRole.color,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Desvío Ciclovía (Dom/Fest)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cicloviaRole.color,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            Text(
                                text = cicloviaRange,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.End,
                                color = cicloviaRole.color,
                            )
                        }
                    }
                }
            }
        }
    }
}
