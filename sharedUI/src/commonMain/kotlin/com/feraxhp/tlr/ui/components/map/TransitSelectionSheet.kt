package com.feraxhp.tlr.ui.components.map

import kotlin.math.abs
import kotlinx.coroutines.launch

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.InspectedRouteDetail
import com.feraxhp.tlr.transit.InspectedRouteStop
import com.feraxhp.tlr.transit.TransferHubGroup
import com.feraxhp.tlr.transit.TransferLegGroup
import com.feraxhp.tlr.transit.JourneyOption
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


private const val COMPACT_SHEET_FRACTION    = 0.27f
private const val HALF_SHEET_FRACTION       = 0.46f
private const val EXPANDED_SHEET_FRACTION   = 0.82f
private const val DISMISS_VELOCITY_PX_PER_S = 1_350f
private const val FLING_PROJECTION_SECONDS  = 0.16f
private val SHEET_CORNER_RADIUS             = 24.dp

/**
 * Non-modal bottom overlay hosting the handle-draggable station/journey Bottom Sheet,
 * single-route detail inspection view (with back navigation), and the floating re-open
 * pill button shown whenever the sheet is dismissed while a selection remains active.
 *
 * Completely absent from the hierarchy when [TransitSelectionState.hasSelection] is `false`.
 */
@Composable
fun TransitSelectionOverlay(
    selectionState: TransitSelectionState,
    transferAccentColor: Color,
    sitpColor: Color,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onCloseRouteDetail: () -> Unit,
    onFocusRouteStop: (InspectedRouteStop) -> Unit,
    onToggleStopPreservingInspection: (String) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onReverseStopOrder: () -> Unit,
    onClearSelection: () -> Unit,
    onDismissSheet: () -> Unit,
    onShowSheet: () -> Unit,
    onSheetHeightChanged: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val backEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = selectionState.isSheetVisible && (selectionState.inspectedRoute != null),
        onBackCompleted = onCloseRouteDetail,
    )

    LaunchedEffect(selectionState.hasSelection, selectionState.isSheetVisible) {
        if (!selectionState.hasSelection || !selectionState.isSheetVisible) {
            onSheetHeightChanged(0.dp)
        }
    }

    if (!selectionState.hasSelection) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compactHeight  = (maxHeight * COMPACT_SHEET_FRACTION).coerceIn(190.dp, 260.dp)
        val halfHeight     = (maxHeight * HALF_SHEET_FRACTION).coerceIn(300.dp, 440.dp)
        val expandedHeight = (maxHeight * EXPANDED_SHEET_FRACTION).coerceAtLeast(halfHeight + 140.dp)

        // Floating button to bring back the Bottom Sheet after it has been dismissed.
        AnimatedVisibility(
            visible = !selectionState.isSheetVisible,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 220),
                initialOffsetY = { it },
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 180),
                targetOffsetY = { it },
            ) + fadeOut(animationSpec = tween(durationMillis = 150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            ReopenSelectionSheetButton(
                selectionState = selectionState,
                onShowSheet = onShowSheet,
                onClearSelection = onClearSelection,
            )
        }

        // Non-modal Bottom Sheet draggable strictly via its top handle bar so scrolling
        // the list inside never resizes the sheet unexpectedly.
        AnimatedVisibility(
            visible = selectionState.isSheetVisible,
            enter = slideInVertically(
                animationSpec = spring(stiffness = 420f, dampingRatio = 0.88f),
                initialOffsetY = { it },
            ) + fadeIn(animationSpec = tween(durationMillis = 160)),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 200),
                targetOffsetY = { it },
            ) + fadeOut(animationSpec = tween(durationMillis = 140)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            TransitSelectionSheet(
                selectionState = selectionState,
                compactHeight = compactHeight,
                halfHeight = halfHeight,
                expandedHeight = expandedHeight,
                transferAccentColor = transferAccentColor,
                sitpColor = sitpColor,
                onTogglePinRoute = onTogglePinRoute,
                onToggleShowAllRoutes = onToggleShowAllRoutes,
                onSelectJourney = onSelectJourney,
                onOpenRouteDetail = onOpenRouteDetail,
                onCloseRouteDetail = onCloseRouteDetail,
                onFocusRouteStop = onFocusRouteStop,
                onToggleStopPreservingInspection = onToggleStopPreservingInspection,
                onClearPinnedRoutes = onClearPinnedRoutes,
                onRemoveStop = onRemoveStop,
                onReorderStop = onReorderStop,
                onReverseStopOrder = onReverseStopOrder,
                onClearSelection = onClearSelection,
                onDismissSheet = onDismissSheet,
                onSheetHeightChanged = onSheetHeightChanged,
            )
        }
    }
}

@Composable
private fun ReopenSelectionSheetButton(
    selectionState: TransitSelectionState,
    onShowSheet: () -> Unit,
    onClearSelection: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val summary     = remember(selectionState) { buildCollapsedSummary(selectionState) }

    Surface(
        shape = CircleShape,
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        shadowElevation = 6.dp,
        tonalElevation = 2.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onShowSheet)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Mostrar panel",
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onClearSelection,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Limpiar selección",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun TransitSelectionSheet(
    selectionState: TransitSelectionState,
    compactHeight: Dp,
    halfHeight: Dp,
    expandedHeight: Dp,
    transferAccentColor: Color,
    sitpColor: Color,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onCloseRouteDetail: () -> Unit,
    onFocusRouteStop: (InspectedRouteStop) -> Unit,
    onToggleStopPreservingInspection: (String) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onReverseStopOrder: () -> Unit,
    onClearSelection: () -> Unit,
    onDismissSheet: () -> Unit,
    onSheetHeightChanged: (Dp) -> Unit,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val density        = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    val compactPx  = with(density) { compactHeight.toPx() }
    val halfPx     = with(density) { halfHeight.toPx() }
    val expandedPx = with(density) { expandedHeight.toPx() }

    val sheetHeightPx = remember { Animatable(halfPx) }

    LaunchedEffect(compactPx, halfPx, expandedPx, selectionState.isSheetVisible) {
        if (selectionState.isSheetVisible) {
            if ((sheetHeightPx.value < compactPx * 0.5f) || (sheetHeightPx.value > expandedPx)) {
                sheetHeightPx.snapTo(halfPx)
            }
            onSheetHeightChanged(with(density) { sheetHeightPx.value.coerceAtLeast(0f).toDp() })
        }
    }

    fun settleSheet(velocityY: Float) {
        coroutineScope.launch {
            val current   = sheetHeightPx.value
            val projected = current - (velocityY * FLING_PROJECTION_SECONDS)

            val shouldDismiss = (projected < compactPx * 0.62f) ||
                ((velocityY > DISMISS_VELOCITY_PX_PER_S) && (current <= halfPx + 24f))

            if (shouldDismiss) {
                sheetHeightPx.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 150),
                )
                onSheetHeightChanged(0.dp)
                onDismissSheet()
                return@launch
            }

            val detents = floatArrayOf(compactPx, halfPx, expandedPx)
            val target  = detents.minBy { abs(it - projected) }
            onSheetHeightChanged(with(density) { target.toDp() })
            sheetHeightPx.animateTo(
                targetValue = target,
                animationSpec = spring(stiffness = 460f, dampingRatio = 0.86f),
            )
        }
    }

    fun cycleDetent() {
        coroutineScope.launch {
            val current = sheetHeightPx.value
            val next = when {
                current < (compactPx + halfPx) * 0.5f  -> halfPx
                current < (halfPx + expandedPx) * 0.5f -> expandedPx
                else                                   -> compactPx
            }
            onSheetHeightChanged(with(density) { next.toDp() })
            sheetHeightPx.animateTo(
                targetValue = next,
                animationSpec = spring(stiffness = 440f, dampingRatio = 0.85f),
            )
        }
    }

    // When the user taps a stop inside an expanded Route Detail timeline, lower the sheet
    // to half height so the focused station is immediately visible on the map above.
    fun focusRouteStopAndRevealMap(stop: InspectedRouteStop) {
        if (sheetHeightPx.value > halfPx + 24f) {
            onSheetHeightChanged(halfHeight)
            coroutineScope.launch {
                sheetHeightPx.animateTo(
                    targetValue = halfPx,
                    animationSpec = spring(stiffness = 440f, dampingRatio = 0.86f),
                )
            }
        }
        onFocusRouteStop(stop)
    }

    val handleDragState = rememberDraggableState { deltaY ->
        coroutineScope.launch {
            sheetHeightPx.snapTo((sheetHeightPx.value - deltaY).coerceIn(0f, expandedPx))
        }
    }

    val inspectedRoute  = selectionState.inspectedRoute
    val singleStop      = selectionState.selectedStops.singleOrNull()
    val currentHeightDp = with(density) { sheetHeightPx.value.coerceAtLeast(0f).toDp() }

    Surface(
        shape = RoundedCornerShape(topStart = SHEET_CORNER_RADIUS, topEnd = SHEET_CORNER_RADIUS),
        color = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface,
        shadowElevation = 12.dp,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(currentHeightDp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            // Top handle bar (--): the ONLY draggable region resizing or dismissing the sheet,
            // keeping inner list scrolling 100% independent at every sheet height.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = handleDragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> settleSheet(velocity) },
                    )
                    .clickable { cycleDetent() }
                    .padding(top = 12.dp, bottom = 10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                )
            }

            // Context-aware header (Route Detail back header vs. Station/Trip header).
            if (inspectedRoute != null) {
                RouteDetailHeader(
                    detail = inspectedRoute,
                    onBack = onCloseRouteDetail,
                    onDismissSheet = onDismissSheet,
                )
            } else {
                val headerTitle = when {
                    singleStop != null                     -> singleStop.name
                    selectionState.selectedStops.size == 2 -> "Viaje seleccionado"
                    selectionState.selectedStops.size > 2  -> "Ruta (${selectionState.selectedStops.size} paradas)"
                    else                                   -> "${selectionState.pinnedRouteIds.size} rutas seleccionadas"
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, bottom = 6.dp),
                ) {
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    if (selectionState.selectedStops.size >= 2) {
                        IconButton(
                            onClick = onReverseStopOrder,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "Invertir sentido",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    TextButton(
                        onClick = onClearSelection,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Limpiar",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    IconButton(
                        onClick = onDismissSheet,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Ocultar panel",
                        )
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Smooth content switch between Route Detail view and Station/Journey view.
            AnimatedContent(
                targetState = inspectedRoute,
                transitionSpec = {
                    fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                },
                label = "sheet_content_transition",
                modifier = Modifier.fillMaxSize(),
            ) { activeDetail ->
                if (activeDetail != null) {
                    RouteDetailBody(
                        detail = activeDetail,
                        transferAccentColor = transferAccentColor,
                        onFocusStop = ::focusRouteStopAndRevealMap,
                        onToggleStopSelection = onToggleStopPreservingInspection,
                    )
                } else {
                    SelectionOverviewBody(
                        selectionState = selectionState,
                        transferAccentColor = transferAccentColor,
                        sitpColor = sitpColor,
                        onTogglePinRoute = onTogglePinRoute,
                        onToggleShowAllRoutes = onToggleShowAllRoutes,
                        onSelectJourney = onSelectJourney,
                        onOpenRouteDetail = onOpenRouteDetail,
                        onClearPinnedRoutes = onClearPinnedRoutes,
                        onRemoveStop = onRemoveStop,
                        onReorderStop = onReorderStop,
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteDetailHeader(
    detail: InspectedRouteDetail,
    onBack: () -> Unit,
    onDismissSheet: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Volver",
            )
        }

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

        IconButton(
            onClick = onDismissSheet,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Ocultar panel",
            )
        }
    }
}

@Composable
private fun RouteDetailBody(
    detail: InspectedRouteDetail,
    transferAccentColor: Color,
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

@Composable
private fun SelectionOverviewBody(
    selectionState: TransitSelectionState,
    transferAccentColor: Color,
    sitpColor: Color,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val singleStop  = selectionState.selectedStops.singleOrNull()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (singleStop != null) {
            item(key = "single_stop_card_${singleStop.stopKey}") {
                SingleStopInfoCard(
                    stop = singleStop,
                    sitpColor = sitpColor,
                )
            }

            item(key = "single_stop_hint") {
                Text(
                    text = "Toca una fila para dibujarla, la píldora para ver su recorrido, o toca otra estación como destino.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            if (selectionState.pinnedRouteIds.isNotEmpty()) {
                item(key = "pinned_banner") {
                    PinnedRoutesBanner(
                        pinnedCount = selectionState.pinnedRouteIds.size,
                        onClearPinnedRoutes = onClearPinnedRoutes,
                    )
                }
            }

            if (!selectionState.isRouteIndexReady) {
                item(key = "routes_loading") { LoadingRoutesRow() }
            } else {
                item(key = "single_routes_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SectionHeader(
                            title = "Rutas que paran aquí (${selectionState.singleStopRoutes.size})",
                            modifier = Modifier.weight(1f),
                        )
                        if (selectionState.singleStopRoutes.isNotEmpty()) {
                            TextButton(
                                onClick = onToggleShowAllRoutes,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    imageVector = if (selectionState.showAllSingleStopRoutes) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (selectionState.showAllSingleStopRoutes) {
                                        "Ocultar todas"
                                    } else {
                                        "Ver todas"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                if (selectionState.singleStopRoutes.isEmpty()) {
                    item(key = "empty_routes") {
                        EmptyRoutesNote("No se encontraron rutas registradas para este punto.")
                    }
                } else {
                    items(
                        items = selectionState.singleStopRoutes,
                        key = { "route_${it.id}" },
                    ) { route ->
                        val isDrawn = (route.id in selectionState.pinnedRouteIds) ||
                            selectionState.showAllSingleStopRoutes
                        SingleStopRouteRow(
                            route = route,
                            isSelected = isDrawn,
                            wagonHint = route.wagonByStopKey[singleStop.stopKey],
                            onRowClick = { onTogglePinRoute(route.id) },
                            onPillClick = { onOpenRouteDetail(route.id) },
                        )
                    }
                }
            }
        } else if (selectionState.selectedStops.size >= 2) {
            item(key = "ordered_stops_card") {
                OrderedStopsTimelineCard(
                    stops = selectionState.selectedStops,
                    sitpColor = sitpColor,
                    onRemoveStop = onRemoveStop,
                    onReorderStop = onReorderStop,
                )
            }

            if (!selectionState.isRouteIndexReady) {
                item(key = "routes_loading_multi") { LoadingRoutesRow() }
            } else {
                item(key = "direct_journeys_header") {
                    SectionHeader(
                        title = "Rutas directas (${selectionState.directJourneys.size})",
                    )
                }

                if (selectionState.directJourneys.isEmpty()) {
                    item(key = "no_direct_journeys") {
                        EmptyRoutesNote("No hay rutas directas en este sentido.")
                    }
                } else {
                    items(
                        items = selectionState.directJourneys,
                        key = { it.id },
                    ) { journey ->
                        DirectJourneyCard(
                            journey = journey,
                            isActiveOnMap = journey.id in selectionState.activeJourneyIds,
                            isExplicitPick = journey.id in selectionState.selectedJourneyIds,
                            onCardClick = { onSelectJourney(journey.id) },
                            onPillClick = { onOpenRouteDetail(journey.legs.first().route.id) },
                        )
                    }
                }

                item(key = "transfer_hubs_header") {
                    Spacer(modifier = Modifier.height(4.dp))
                    SectionHeader(
                        title = "Con transbordo (${selectionState.transferHubGroups.size})",
                    )
                }

                if (selectionState.transferHubGroups.isEmpty()) {
                    item(key = "no_transfer_hubs") {
                        EmptyRoutesNote(
                            "No se encontraron combinaciones con transbordo en este sentido. " +
                                "Prueba invertir el orden con ⇅.",
                        )
                    }
                } else {
                    items(
                        items = selectionState.transferHubGroups,
                        key = { it.id },
                    ) { hubGroup ->
                        TransferHubCard(
                            group = hubGroup,
                            isActiveOnMap = hubGroup.id in selectionState.activeJourneyIds,
                            transferAccentColor = transferAccentColor,
                            onCardClick = { onSelectJourney(hubGroup.id) },
                            onPillClick = onOpenRouteDetail,
                        )
                    }
                }
            }
        } else {
            item(key = "route_only_header") {
                SectionHeader(
                    title = "Rutas seleccionadas (${selectionState.singleStopRoutes.size})",
                )
            }
            items(
                items = selectionState.singleStopRoutes,
                key = { "pinned_only_${it.id}" },
            ) { route ->
                SingleStopRouteRow(
                    route = route,
                    isSelected = true,
                    wagonHint = null,
                    onRowClick = { onTogglePinRoute(route.id) },
                    onPillClick = { onOpenRouteDetail(route.id) },
                )
            }
        }
    }
}

@Composable
private fun OrderedStopsTimelineCard(
    stops: List<SelectedStop>,
    sitpColor: Color,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
) {
    val colorScheme        = MaterialTheme.colorScheme
    val haptic             = LocalHapticFeedback.current
    val density            = LocalDensity.current
    val currentStops       by rememberUpdatedState(stops)
    val currentOnReorder   by rememberUpdatedState(onReorderStop)
    val rowSpacingPx       = with(density) { 8.dp.toPx() }
    val itemHeightsPx      = remember { mutableStateMapOf<String, Float>() }
    var draggingStopKey    by remember { mutableStateOf<String?>(null) }
    var dragOffsetY        by remember { mutableFloatStateOf(0f) }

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

                            Column(modifier = Modifier.weight(1f)) {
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

                            // Vertical drag handle for live stop reordering.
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

                                                val list = currentStops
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
                                onClick = { onRemoveStop(stop.stopKey) },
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

@Composable
private fun DirectJourneyCard(
    journey: JourneyOption,
    isActiveOnMap: Boolean,
    isExplicitPick: Boolean,
    onCardClick: () -> Unit,
    onPillClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val leg         = journey.legs.first()
    val container   = if (isActiveOnMap) {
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
            .clickable(onClick = onCardClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            RouteColorPill(
                shortName = leg.route.shortName,
                colorHex = leg.route.colorHex,
                onClick = onPillClick,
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
            }

            if (isActiveOnMap) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Visible en el mapa",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Grouped transfer hub card uniting every route serving the same transfer station(s) into
 * one scannable card, with clickable route pills per stage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferHubCard(
    group: TransferHubGroup,
    isActiveOnMap: Boolean,
    transferAccentColor: Color,
    onCardClick: () -> Unit,
    onPillClick: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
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
            .clickable(onClick = onCardClick),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            // Transfer hub header + active badge.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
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

                if (isActiveOnMap) {
                    SmallInfoChip(
                        icon = Icons.Rounded.CheckCircle,
                        label = "En el mapa",
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                    )
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Stages with clickable official-color pills grouped per leg.
            group.legGroups.forEachIndexed { stageIdx, legGroup ->
                TransferLegGroupSection(
                    stageNumber = stageIdx + 1,
                    legGroup = legGroup,
                    onPillClick = onPillClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransferLegGroupSection(
    stageNumber: Int,
    legGroup: TransferLegGroup,
    onPillClick: (String) -> Unit,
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
                RouteColorPill(
                    shortName = route.shortName,
                    colorHex = route.colorHex,
                    compact = true,
                    onClick = { onPillClick(route.id) },
                )
            }
        }
    }
}

@Composable
private fun SingleStopInfoCard(
    stop: SelectedStop,
    sitpColor: Color,
) {
    val colorScheme = MaterialTheme.colorScheme
    val zoneColor   = TransitZoneColors.colorForZone(stop.zoneLetter)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun PinnedRoutesBanner(
    pinnedCount: Int,
    onClearPinnedRoutes: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val label       = if (pinnedCount == 1) "1 ruta" else "$pinnedCount rutas"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colorScheme.primaryContainer,
        contentColor = colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Text(
                text = "Mostrando $label en el mapa",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onClearPinnedRoutes,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "Ocultar",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SingleStopRouteRow(
    route: TransitRoute,
    isSelected: Boolean,
    wagonHint: String?,
    onRowClick: () -> Unit,
    onPillClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val container   = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainer
    val border      = if (isSelected) BorderStroke(1.5.dp, colorScheme.primary) else null

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onRowClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            RouteColorPill(
                shortName = route.shortName,
                colorHex = route.colorHex,
                onClick = onPillClick,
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
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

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
@Composable
private fun RouteColorPill(
    shortName: String,
    colorHex: String,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val fallbackColor = MaterialTheme.colorScheme.primary
    val bgColor       = remember(colorHex, fallbackColor) {
        TransitZoneColors.parseHexColor(hex = colorHex, fallback = fallbackColor)
    }
    val inkColor = remember(bgColor) {
        TransitZoneColors.contrastingInk(bgColor)
    }
    val pillShape = RoundedCornerShape(8.dp)
    val baseMod   = Modifier
        .defaultMinSize(minWidth = if (compact) 48.dp else 56.dp)
        .clip(pillShape)
        .let { mod -> if (onClick != null) mod.clickable(onClick = onClick) else mod }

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
private fun ZoneLetterBadge(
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
private fun SmallInfoChip(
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
private fun LoadingRoutesRow() {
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
private fun SectionHeader(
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
private fun EmptyRoutesNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

private fun formatStopCount(count: Int): String {
    return if (count == 1) "1 parada" else "$count paradas"
}

private fun formatDistance(meters: Double): String {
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

private fun buildCollapsedSummary(state: TransitSelectionState): String {
    state.inspectedRoute?.let { detail ->
        return "Ruta ${detail.route.shortName} · ${detail.route.longName}"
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
