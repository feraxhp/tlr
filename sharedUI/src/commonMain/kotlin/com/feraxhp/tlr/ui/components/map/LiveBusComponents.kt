package com.feraxhp.tlr.ui.components.map

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.realtime.LiveFeedFreshness
import com.feraxhp.tlr.transit.realtime.InactiveLiveRoute
import com.feraxhp.tlr.transit.realtime.LiveBusFeedState
import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.utils.adjustContrast


/**
 * Compact freshness pill displaying when TransMilenio's official live positions were last
 * published, with inline Pause/Resume and manual Refresh controls:
 * - Green: `< 20 s` (En vivo)
 * - Cyan: `20 s .. < 60 s` (Reciente)
 * - Yellow: `1 min .. < 5 min` (Desactualizado)
 * - Red: `>= 5 min` or connection error (No fiable / Sin señal)
 * - Muted neutral while paused (`feedState.isPaused == true`), stopping automatic polling.
 */
@Composable
fun LiveFeedFreshnessPill(
    feedState: LiveBusFeedState,
    onTogglePause: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOnline: Boolean = true,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val containerColor = colorScheme.surfaceContainerHigh
    val isOffline      = !isOnline || (feedState.errorMessage != null)

    val accentColor = remember(feedState.freshness, feedState.isPaused, isOffline, containerColor) {
        when {
            isOffline          -> Color.Red.adjustContrast(containerColor)
            feedState.isPaused -> colorScheme.onSurfaceVariant
            else               -> when (feedState.freshness) {
                LiveFeedFreshness.LIVE       -> Color.Green.adjustContrast(containerColor)
                LiveFeedFreshness.RECENT     -> Color.Cyan.adjustContrast(containerColor)
                LiveFeedFreshness.STALE      -> Color.Yellow.adjustContrast(containerColor)
                LiveFeedFreshness.UNRELIABLE -> Color.Red.adjustContrast(containerColor)
                LiveFeedFreshness.LOADING,
                LiveFeedFreshness.IDLE,
                -> colorScheme.primary
            }
        }
    }

    val statusText = remember(
        feedState.freshness,
        feedState.isPaused,
        feedState.ageSeconds,
        feedState.buses.size,
        feedState.errorMessage,
        isOnline,
    ) {
        buildFreshnessPillLabel(feedState, isOnline)
    }

    val haptic = LocalHapticFeedback.current

    AnimatedVisibility(
        visible = feedState.isTrackingActive,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(animationSpec = tween(durationMillis = 140)),
        modifier = modifier,
    ) {
        val isSyncing    = feedState.isLoading || feedState.isRefreshing
        val spinRotation = if (isSyncing) {
            val infiniteTransition = rememberInfiniteTransition(label = "live_feed_refresh_spin")
            infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 850, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "refresh_icon_rotation",
            ).value
        } else {
            0f
        }

        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = colorScheme.onSurface,
            shadowElevation = 4.dp,
            tonalElevation = 2.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                    .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(12.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                    )
                }

                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 2.dp)
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            repeatDelayMillis = 1_500,
                            initialDelayMillis = 900,
                            velocity = 36.dp,
                        ),
                )

                // Pause / Resume continuous polling toggle.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (feedState.isPaused) {
                                colorScheme.primaryContainer
                            } else {
                                colorScheme.surfaceContainerHighest
                            },
                        )
                        .clickable {
                            haptic.performHapticFeedback(
                                if (feedState.isPaused) {
                                    HapticFeedbackType.ToggleOn
                                } else {
                                    HapticFeedbackType.ToggleOff
                                },
                            )
                            onTogglePause()
                        },
                ) {
                    Icon(
                        imageVector = if (feedState.isPaused) {
                            Icons.Rounded.PlayArrow
                        } else {
                            Icons.Rounded.Pause
                        },
                        contentDescription = if (feedState.isPaused) {
                            "Reanudar rastreo en vivo"
                        } else {
                            "Pausar rastreo en vivo"
                        },
                        tint = if (feedState.isPaused) {
                            colorScheme.onPrimaryContainer
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Single-shot manual refresh (also works while paused).
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceContainerHighest)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onRefreshClick()
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Actualizar posiciones ahora",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = spinRotation },
                    )
                }
            }
        }
    }
}

/**
 * Formats the concise label displayed in [InactiveLiveRoutesPill] when one or more tracked
 * routes currently have zero active live buses.
 */
internal fun formatInactiveLiveRoutesLabel(
    trackedRouteCount: Int,
    inactiveRouteShortNames: List<String>,
): String? {
    if (inactiveRouteShortNames.isEmpty()) return null
    if (trackedRouteCount <= 1) return "Sin buses activos"
    val visible = inactiveRouteShortNames.take(2).joinToString(", ")
    val extra   = inactiveRouteShortNames.size - 2
    return if (extra > 0) {
        "Sin buses activos: $visible +$extra"
    } else {
        "Sin buses activos: $visible"
    }
}

/**
 * Expandable status pill placed directly beneath [LiveFeedFreshnessPill] whenever one or more
 * tracked routes report zero active buses in the latest GTFS-Realtime snapshot.
 *
 * Tapping the pill expands it to reveal every inactive route along with a quick action to
 * hide those routes from the map.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InactiveLiveRoutesPill(
    feedState: LiveBusFeedState,
    modifier: Modifier = Modifier,
    isOnline: Boolean = true,
    onHideInactiveRoutes: ((Set<String>) -> Unit)? = null,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val haptic         = LocalHapticFeedback.current
    val inactiveRoutes = feedState.inactiveRoutes
    val label          = remember(feedState.trackedRouteIds.size, inactiveRoutes) {
        formatInactiveLiveRoutesLabel(
            trackedRouteCount = feedState.trackedRouteIds.size,
            inactiveRouteShortNames = inactiveRoutes.map { it.shortName },
        )
    }
    val visible = feedState.isTrackingActive &&
        isOnline &&
        (feedState.errorMessage == null) &&
        !feedState.isLoading &&
        (label != null)

    var isExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(visible, inactiveRoutes.isEmpty()) {
        if (!visible || inactiveRoutes.isEmpty()) {
            isExpanded = false
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "inactive_routes_chevron_rotation",
    )

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
            shrinkTowards = Alignment.Top,
        ) + fadeOut(animationSpec = tween(durationMillis = 140)),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colorScheme.surfaceContainerHigh,
            contentColor = colorScheme.onSurfaceVariant,
            shadowElevation = 3.dp,
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier.animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            isExpanded = !isExpanded
                        }
                        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (isExpanded) {
                            "Sin buses activos (${inactiveRoutes.size})"
                        } else {
                            label.orEmpty()
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .weight(1f, fill = isExpanded)
                            .basicMarquee(
                                iterations = Int.MAX_VALUE,
                                repeatDelayMillis = 1_500,
                                initialDelayMillis = 900,
                                velocity = 36.dp,
                            ),
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (isExpanded) {
                            "Contraer rutas sin buses activos"
                        } else {
                            "Ver todas las rutas sin buses activos"
                        },
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                }

                AnimatedVisibility(
                    visible = isExpanded && inactiveRoutes.isNotEmpty(),
                    enter = expandVertically(
                        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    ) + fadeIn(animationSpec = tween(durationMillis = 160)),
                    exit = shrinkVertically(
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    ) + fadeOut(animationSpec = tween(durationMillis = 120)),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    ) {
                        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 152.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            inactiveRoutes.forEach { route ->
                                InactiveRouteChip(route = route)
                            }
                        }

                        if (onHideInactiveRoutes != null) {
                            val hideLabel = if (inactiveRoutes.size == 1) {
                                "Ocultar ruta"
                            } else {
                                "Ocultar rutas"
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        isExpanded = false
                                        onHideInactiveRoutes(
                                            inactiveRoutes.mapTo(LinkedHashSet()) { it.routeId },
                                        )
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = hideLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InactiveRouteChip(route: InactiveLiveRoute) {
    val colorScheme = MaterialTheme.colorScheme
    val badgeColor  = if (route.colorHex.isNotBlank()) {
        TransitZoneColors.parseHexColor(route.colorHex, colorScheme.surfaceContainerHighest)
    } else {
        colorScheme.surfaceContainerHighest
    }
    val textColor = if (route.colorHex.isNotBlank()) {
        TransitZoneColors.contrastingInk(badgeColor)
    } else {
        colorScheme.onSurface
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(badgeColor)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = route.shortName,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1,
        )
    }
}

/**
 * Bottom Sheet navigation header shown when the user taps any live bus on the map or inside
 * Active Journey mode, matching [RouteDetailHeader] and [ActiveJourneyHeader].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LiveBusDetailHeader(
    bus: LiveBusState,
    onBack: () -> Unit,
    onDismissSheet: () -> Unit,
    onLongPressBus: () -> Unit = {},
) {
    val haptic   = LocalHapticFeedback.current
    val identity = remember(bus.label, bus.licensePlate, bus.vehicleId) {
        buildList {
            if (bus.label.isNotBlank()) add("Móvil ${bus.label}")
            if (bus.licensePlate.isNotBlank()) add("Placa ${bus.licensePlate}")
        }.joinToString(" · ").ifBlank { "Bus #${bus.vehicleId}" }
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
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onBack()
                },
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
                        onLongPressBus()
                    },
                )
                .padding(vertical = 2.dp),
        ) {
            RouteColorPill(
                shortName = bus.route.shortName,
                colorHex = bus.route.colorHex,
                compact = true,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = bus.livery.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = identity,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onDismissSheet()
                },
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Ocultar panel",
            )
        }
    }
}

/**
 * Scrollable Bottom Sheet body showing the selected live bus's technical profile: real
 * fleet livery, route destination, official vs estimated status, schedule adherence (`delay`),
 * speed, GPS report age, next upcoming stop with ETA & distance, and quick map actions.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalTime::class)
@Composable
internal fun LiveBusDetailBody(
    bus: LiveBusState,
    isPaused: Boolean,
    isFollowed: Boolean,
    isCicloviaModeActive: Boolean = false,
    onActivateCicloviaMode: () -> Unit = {},
    onToggleFollow: (LiveBusState) -> Unit,
    onCenterBus: (LiveBusState) -> Unit,
    onOpenRoute: (String) -> Unit,
) {
    val colorScheme  = MaterialTheme.colorScheme
    val cicloviaRole = rememberCicloviaColorRole()
    val bodyColor    = remember(bus.livery.bodyColorHex, colorScheme.primary) {
        TransitZoneColors.parseHexColor(bus.livery.bodyColorHex, colorScheme.primary)
    }

    val nowSec       = Clock.System.now().epochSeconds
    val reportAgeSec = if (bus.lastReportTimestampSeconds > 0L) {
        (nowSec - bus.lastReportTimestampSeconds).coerceAtLeast(0L)
    } else {
        null
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (bus.isLastBusOfDay) {
            item(key = "bus_last_of_day_banner") {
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
                                text = "Último bus del día",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Esta ruta está pronta a finalizar su operación por hoy.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        if (bus.isCicloviaDetourBus) {
            item(key = "bus_ciclovia_detour_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cicloviaRole.container,
                    contentColor = cicloviaRole.onContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (isCicloviaModeActive) {
                                    Icons.Rounded.PedalBike
                                } else {
                                    Icons.Rounded.WarningAmber
                                },
                                contentDescription = null,
                                tint = cicloviaRole.onContainer,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Recorrido por desvío de Ciclovía",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (isCicloviaModeActive) {
                                        "Este vehículo circula por el trazado habilitado durante la Ciclovía."
                                    } else {
                                        "Este bus circula por ese tramo porque aún completa su recorrido de Ciclovía."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        if (!isCicloviaModeActive) {
                            FilledTonalButton(
                                onClick = onActivateCicloviaMode,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PedalBike,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Activar modo Ciclovía para ver trazado")
                            }
                        }
                    }
                }
            }
        }

        // 1. Real-world fleet & route overview card.
        item(key = "bus_overview_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(bodyColor),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DirectionsBus,
                                contentDescription = null,
                                tint = TransitZoneColors.contrastingInk(bodyColor),
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bus.route.longName.ifBlank { "Ruta ${bus.route.shortName}" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val routeMeta = if (bus.route.longName.isNotBlank()) {
                                "Ruta ${bus.route.shortName} · ${bus.route.agency.label}"
                            } else {
                                bus.route.agency.label
                            }
                            Text(
                                text = routeMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val posLabel = when {
                            isPaused              -> "Rastreo en pausa"
                            !bus.isSnappedToRoute -> "Fuera de trazado (GPS)"
                            bus.isPredicted       -> "Estimada (+${bus.predictedOffsetMeters.roundToInt()} m)"
                            else                  -> "Posición oficial"
                        }
                        val posAccent = when {
                            isPaused              -> colorScheme.onSurfaceVariant
                            !bus.isSnappedToRoute -> Color.Yellow.adjustContrast(colorScheme.surfaceContainerHighest)
                            bus.isPredicted       -> Color.Cyan.adjustContrast(colorScheme.surfaceContainerHighest)
                            else                  -> Color.Green.adjustContrast(colorScheme.surfaceContainerHighest)
                        }
                        SmallInfoChip(
                            icon = Icons.Rounded.GpsFixed,
                            label = posLabel,
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = posAccent,
                        )

                        bus.delaySeconds?.let { delaySec ->
                            val (delayLabel, delayColor) = formatScheduleAdherence(
                                delaySeconds = delaySec,
                                surfaceColor = colorScheme.surfaceContainerHighest,
                            )
                            SmallInfoChip(
                                icon = Icons.Rounded.Schedule,
                                label = delayLabel,
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = delayColor,
                            )
                        }

                        val speedLabel = when {
                            bus.speedMetersPerSecond == null -> "Calculando vel."
                            bus.speedMetersPerSecond < 0.8   -> "Detenido"
                            else                             -> "${(bus.speedMetersPerSecond * 3.6).roundToInt()} km/h"
                        }
                        SmallInfoChip(
                            icon = Icons.Rounded.Speed,
                            label = speedLabel,
                            containerColor = colorScheme.surfaceContainerHighest,
                            contentColor = colorScheme.onSurfaceVariant,
                        )

                        if (reportAgeSec != null) {
                            SmallInfoChip(
                                icon = null,
                                label = "GPS hace ${formatCompactAge(reportAgeSec)}",
                                containerColor = colorScheme.surfaceContainerHighest,
                                contentColor = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 2. Bunching notice when 2+ buses on the same route are within 100 m.
        if (bus.bunchingCount >= 2) {
            item(key = "bus_bunching_alert") {
                BunchingAlertBanner(
                    bunchingCount = bus.bunchingCount,
                    hasBusBehind = bus.hasBusBehind,
                    trailingDistanceMeters = bus.trailingBusDistanceMeters,
                )
            }
        }

        // 3. Next upcoming stop & ETA card.
        if (bus.nextStopName != null) {
            item(key = "bus_next_stop_card") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DirectionsBus,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Siguiente parada",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = bus.nextStopName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val etaText = buildList {
                                bus.etaToNextStopSeconds?.let { add("Llegada aprox. ${formatEtaSeconds(it)}") }
                                bus.distanceToNextStopMeters?.let { add(formatExactMeters(it)) }
                            }.joinToString(" · ")
                            if (etaText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = etaText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Compact quick actions row visible without scrolling: Follow, Center, and View Route.
        item(key = "bus_actions_section") {
            val haptic        = LocalHapticFeedback.current
            val buttonPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isFollowed) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                            onToggleFollow(bus)
                        },
                        contentPadding = buttonPadding,
                        modifier = Modifier.weight(1.15f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GpsFixed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Siguiendo",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onToggleFollow(bus)
                        },
                        contentPadding = buttonPadding,
                        modifier = Modifier.weight(1.15f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Seguir",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onCenterBus(bus)
                    },
                    contentPadding = buttonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Centrar",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onOpenRoute(bus.route.id)
                    },
                    contentPadding = buttonPadding,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Route,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Ver ruta",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 5. Secondary technical metadata rows (móvil, placa, rumbo).
        item(key = "bus_tech_specs_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Text(
                        text = "Ficha técnica",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurfaceVariant,
                    )
                    if (bus.label.isNotBlank()) {
                        TechSpecRow(label = "Móvil", value = bus.label)
                    }
                    if (bus.licensePlate.isNotBlank()) {
                        TechSpecRow(label = "Placa", value = bus.licensePlate)
                    }
                    TechSpecRow(label = "ID sistema", value = bus.vehicleId)
                    TechSpecRow(
                        label = "Rumbo",
                        value = "${bus.bearingDegrees.roundToInt()}° (${formatCardinalHeading(bus.bearingDegrees)})",
                    )
                }
            }
        }
    }
}

@Composable
private fun TechSpecRow(
    label: String,
    value: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun formatCardinalHeading(bearingDegrees: Double): String {
    val norm = ((bearingDegrees % 360.0) + 360.0) % 360.0
    return when {
        norm < 22.5 || norm >= 337.5 -> "Norte"
        norm < 67.5                  -> "Noreste"
        norm < 112.5                 -> "Este"
        norm < 157.5                 -> "Sureste"
        norm < 202.5                 -> "Sur"
        norm < 247.5                 -> "Suroeste"
        norm < 292.5                 -> "Oeste"
        else                         -> "Noroeste"
    }
}

private fun buildFreshnessPillLabel(
    feedState: LiveBusFeedState,
    isOnline: Boolean,
): String {
    val busCountSuffix = when (val n = feedState.buses.size) {
        0    -> ""
        1    -> " · 1 bus"
        else -> " · $n buses"
    }
    if (!isOnline || (feedState.errorMessage != null)) {
        val age = feedState.ageSeconds
        return if (age != null) {
            "Sin conexión · hace ${formatCompactAge(age)}$busCountSuffix"
        } else {
            "Sin conexión$busCountSuffix"
        }
    }
    if (feedState.isPaused) {
        val age = feedState.ageSeconds
        return if (age != null) {
            "En pausa · hace ${formatCompactAge(age)}$busCountSuffix"
        } else {
            "En pausa$busCountSuffix"
        }
    }
    if (feedState.isLoading && (feedState.ageSeconds == null)) {
        return "Buscando buses en vivo..."
    }
    val age     = feedState.ageSeconds ?: return "Sin señal oficial"
    val ageText = formatCompactAge(age)
    val prefix  = when (feedState.freshness) {
        LiveFeedFreshness.LIVE       -> "En vivo · hace $ageText"
        LiveFeedFreshness.RECENT     -> "Reciente · hace $ageText"
        LiveFeedFreshness.STALE      -> "Desactualizado · hace $ageText"
        LiveFeedFreshness.UNRELIABLE -> "No fiable · hace $ageText"
        LiveFeedFreshness.LOADING    -> "Actualizando..."
        LiveFeedFreshness.IDLE       -> ""
    }
    return prefix + busCountSuffix
}

internal fun formatScheduleAdherence(
    delaySeconds: Int,
    surfaceColor: Color,
): Pair<String, Color> {
    val absMin = (abs(delaySeconds) / 60.0).roundToInt()
    return when {
        abs(delaySeconds) < 60 -> "A tiempo" to Color.Green.adjustContrast(surfaceColor)
        delaySeconds > 0       -> "+$absMin min atrasado" to (
            if (absMin >= 5) Color.Red.adjustContrast(surfaceColor)
            else Color.Yellow.adjustContrast(surfaceColor)
            )
        else                   -> "-$absMin min adelantado" to Color.Cyan.adjustContrast(surfaceColor)
    }
}

internal fun formatCompactAge(seconds: Long): String = when {
    seconds < 60L   -> "${seconds}s"
    seconds < 3600L -> "${seconds / 60L} min"
    else            -> "${seconds / 3600L} h"
}

internal fun formatEtaSeconds(seconds: Int): String = when {
    seconds < 60 -> "< 1 min"
    else         -> "${(seconds / 60.0).roundToInt()} min"
}
