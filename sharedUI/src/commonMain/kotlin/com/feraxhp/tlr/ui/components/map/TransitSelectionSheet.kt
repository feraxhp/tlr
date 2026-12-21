package com.feraxhp.tlr.ui.components.map

import kotlin.math.abs
import kotlinx.coroutines.launch

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.realtime.LiveBusFeedState
import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.transit.TransitSelectionState
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.InspectedRouteStop
import com.feraxhp.tlr.transit.ActiveJourneyStop
import com.feraxhp.tlr.transit.TransferHubGroup
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.transit.JourneyOption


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
    liveBusState: LiveBusFeedState,
    activeFavoriteJourney: TransitFavorite.Journey?,
    recalculatingFavorite: TransitFavorite.Journey?,
    transferAccentColor: Color,
    originZoneColor: Color,
    sitpColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus>,
    activeFavoriteAlert: FavoriteServiceAlert?,
    isCicloviaModeActive: Boolean,
    hideOutOfServiceJourneys: Boolean,
    onToggleHideOutOfServiceJourneys: () -> Unit,
    onActivateCicloviaMode: () -> Unit,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onCloseActiveJourney: () -> Unit,
    onSelectActiveJourneyLegRoute: (Int, String) -> Unit,
    onRecalculateActiveFavorite: () -> Unit,
    onDismissRecalculatingFavorite: () -> Unit,
    onLongPressCandidate: (FavoriteCandidate) -> Unit,
    onFocusActiveJourneyStop: (ActiveJourneyStop) -> Unit,
    onFocusLiveBus: (LiveBusState) -> Unit,
    onCenterLiveBus: (LiveBusState) -> Unit,
    onToggleFollowLiveBus: (LiveBusState) -> Unit,
    onCloseLiveBusDetail: () -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onCloseRouteDetail: () -> Unit,
    onFocusRouteStop: (InspectedRouteStop) -> Unit,
    onToggleStopPreservingInspection: (String) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onReverseStopOrder: () -> Unit,
    onSitpDestinationRadiusChange: (Int) -> Unit,
    onUseMyLocationAsOrigin: () -> Unit,
    onPickPointOnMap: (PointSearchRole) -> Unit,
    onClearPoint: (PointSearchRole) -> Unit,
    onOriginPointRadiusChange: (Int) -> Unit,
    onDestinationPointRadiusChange: (Int) -> Unit,
    onSwapPointAnchors: () -> Unit,
    onClearSelection: () -> Unit,
    onDismissSheet: () -> Unit,
    onShowSheet: () -> Unit,
    onSheetHeightChanged: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedBus    = liveBusState.selectedBus
    val backEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = selectionState.isSheetVisible &&
            ((selectedBus != null) || (selectionState.inspectedRoute != null) || (selectionState.activeJourney != null)),
        onBackCompleted = {
            when {
                selectedBus != null                   -> onCloseLiveBusDetail()
                selectionState.inspectedRoute != null -> onCloseRouteDetail()
                else                                  -> onCloseActiveJourney()
            }
        },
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
                selectedBus = selectedBus,
                onShowSheet = onShowSheet,
                onClearSelection = onClearSelection,
            )
        }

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
                liveBusState = liveBusState,
                activeFavoriteJourney = activeFavoriteJourney,
                recalculatingFavorite = recalculatingFavorite,
                compactHeight = compactHeight,
                halfHeight = halfHeight,
                expandedHeight = expandedHeight,
                transferAccentColor = transferAccentColor,
                originZoneColor = originZoneColor,
                sitpColor = sitpColor,
                routeStatuses = routeStatuses,
                activeFavoriteAlert = activeFavoriteAlert,
                isCicloviaModeActive = isCicloviaModeActive,
                hideOutOfServiceJourneys = hideOutOfServiceJourneys,
                onToggleHideOutOfServiceJourneys = onToggleHideOutOfServiceJourneys,
                onActivateCicloviaMode = onActivateCicloviaMode,
                onTogglePinRoute = onTogglePinRoute,
                onToggleShowAllRoutes = onToggleShowAllRoutes,
                onSelectJourney = onSelectJourney,
                onCloseActiveJourney = onCloseActiveJourney,
                onSelectActiveJourneyLegRoute = onSelectActiveJourneyLegRoute,
                onRecalculateActiveFavorite = onRecalculateActiveFavorite,
                onDismissRecalculatingFavorite = onDismissRecalculatingFavorite,
                onLongPressCandidate = onLongPressCandidate,
                onFocusActiveJourneyStop = onFocusActiveJourneyStop,
                onFocusLiveBus = onFocusLiveBus,
                onCenterLiveBus = onCenterLiveBus,
                onToggleFollowLiveBus = onToggleFollowLiveBus,
                onCloseLiveBusDetail = onCloseLiveBusDetail,
                onOpenRouteDetail = onOpenRouteDetail,
                onCloseRouteDetail = onCloseRouteDetail,
                onFocusRouteStop = onFocusRouteStop,
                onToggleStopPreservingInspection = onToggleStopPreservingInspection,
                onClearPinnedRoutes = onClearPinnedRoutes,
                onRemoveStop = onRemoveStop,
                onReorderStop = onReorderStop,
                onReverseStopOrder = onReverseStopOrder,
                onSitpDestinationRadiusChange = onSitpDestinationRadiusChange,
                onUseMyLocationAsOrigin = onUseMyLocationAsOrigin,
                onPickPointOnMap = onPickPointOnMap,
                onClearPoint = onClearPoint,
                onOriginPointRadiusChange = onOriginPointRadiusChange,
                onDestinationPointRadiusChange = onDestinationPointRadiusChange,
                onSwapPointAnchors = onSwapPointAnchors,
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
    selectedBus: LiveBusState?,
    onShowSheet: () -> Unit,
    onClearSelection: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val summary     = remember(selectionState, selectedBus) {
        buildCollapsedSummary(selectionState, selectedBus)
    }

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
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onShowSheet()
                    }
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

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onClearSelection()
                    },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransitSelectionSheet(
    selectionState: TransitSelectionState,
    liveBusState: LiveBusFeedState,
    activeFavoriteJourney: TransitFavorite.Journey?,
    recalculatingFavorite: TransitFavorite.Journey?,
    compactHeight: Dp,
    halfHeight: Dp,
    expandedHeight: Dp,
    transferAccentColor: Color,
    originZoneColor: Color,
    sitpColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus>,
    activeFavoriteAlert: FavoriteServiceAlert?,
    isCicloviaModeActive: Boolean,
    hideOutOfServiceJourneys: Boolean,
    onToggleHideOutOfServiceJourneys: () -> Unit,
    onActivateCicloviaMode: () -> Unit,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onCloseActiveJourney: () -> Unit,
    onSelectActiveJourneyLegRoute: (Int, String) -> Unit,
    onRecalculateActiveFavorite: () -> Unit,
    onDismissRecalculatingFavorite: () -> Unit,
    onLongPressCandidate: (FavoriteCandidate) -> Unit,
    onFocusActiveJourneyStop: (ActiveJourneyStop) -> Unit,
    onFocusLiveBus: (LiveBusState) -> Unit,
    onCenterLiveBus: (LiveBusState) -> Unit,
    onToggleFollowLiveBus: (LiveBusState) -> Unit,
    onCloseLiveBusDetail: () -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onCloseRouteDetail: () -> Unit,
    onFocusRouteStop: (InspectedRouteStop) -> Unit,
    onToggleStopPreservingInspection: (String) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onReverseStopOrder: () -> Unit,
    onSitpDestinationRadiusChange: (Int) -> Unit,
    onUseMyLocationAsOrigin: () -> Unit,
    onPickPointOnMap: (PointSearchRole) -> Unit,
    onClearPoint: (PointSearchRole) -> Unit,
    onOriginPointRadiusChange: (Int) -> Unit,
    onDestinationPointRadiusChange: (Int) -> Unit,
    onSwapPointAnchors: () -> Unit,
    onClearSelection: () -> Unit,
    onDismissSheet: () -> Unit,
    onSheetHeightChanged: (Dp) -> Unit,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val density        = LocalDensity.current
    val haptic         = LocalHapticFeedback.current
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
                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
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
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            onSheetHeightChanged(with(density) { target.toDp() })
            sheetHeightPx.animateTo(
                targetValue = target,
                animationSpec = spring(stiffness = 460f, dampingRatio = 0.86f),
            )
        }
    }

    fun cycleDetent() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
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

    fun focusActiveStopAndRevealMap(stop: ActiveJourneyStop) {
        if (sheetHeightPx.value > halfPx + 24f) {
            onSheetHeightChanged(halfHeight)
            coroutineScope.launch {
                sheetHeightPx.animateTo(
                    targetValue = halfPx,
                    animationSpec = spring(stiffness = 440f, dampingRatio = 0.86f),
                )
            }
        }
        onFocusActiveJourneyStop(stop)
    }

    fun focusLiveBusAndRevealMap(bus: LiveBusState) {
        if (sheetHeightPx.value > halfPx + 24f) {
            onSheetHeightChanged(halfHeight)
            coroutineScope.launch {
                sheetHeightPx.animateTo(
                    targetValue = halfPx,
                    animationSpec = spring(stiffness = 440f, dampingRatio = 0.86f),
                )
            }
        }
        onFocusLiveBus(bus)
    }

    fun centerLiveBusAndRevealMap(bus: LiveBusState) {
        if (sheetHeightPx.value > halfPx + 24f) {
            onSheetHeightChanged(halfHeight)
            coroutineScope.launch {
                sheetHeightPx.animateTo(
                    targetValue = halfPx,
                    animationSpec = spring(stiffness = 440f, dampingRatio = 0.86f),
                )
            }
        }
        onCenterLiveBus(bus)
    }

    val handleDragState = rememberDraggableState { deltaY ->
        coroutineScope.launch {
            sheetHeightPx.snapTo((sheetHeightPx.value - deltaY).coerceIn(0f, expandedPx))
        }
    }

    val selectedBus     = liveBusState.selectedBus
    val inspectedRoute  = selectionState.inspectedRoute
    val activeJourney   = selectionState.activeJourney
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

            if (selectedBus != null) {
                LiveBusDetailHeader(
                    bus = selectedBus,
                    onBack = onCloseLiveBusDetail,
                    onDismissSheet = onDismissSheet,
                    onLongPressBus = {
                        onLongPressCandidate(FavoriteCandidate.fromLiveBus(selectedBus))
                    },
                )
            } else if (inspectedRoute != null) {
                RouteDetailHeader(
                    detail = inspectedRoute,
                    onBack = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onCloseRouteDetail()
                    },
                    onDismissSheet = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismissSheet()
                    },
                    onLongPressRoute = {
                        onLongPressCandidate(FavoriteCandidate.fromRoute(inspectedRoute.route))
                    },
                )
            } else if (activeJourney != null) {
                val activeJourneyCandidate = FavoriteCandidate.fromActiveJourney(
                    detail = activeJourney,
                    selectedStopKeys = selectionState.selectedStops.map { it.stopKey },
                    sitpDestinationRadiusMeters = selectionState.sitpDestinationRadiusMeters,
                )
                ActiveJourneyHeader(
                    detail = activeJourney,
                    liveBusState = liveBusState,
                    onBack = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onCloseActiveJourney()
                    },
                    onDismissSheet = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismissSheet()
                    },
                    activeFavoriteName = activeFavoriteJourney?.name,
                    onLongPressJourney = {
                        onLongPressCandidate(activeJourneyCandidate)
                    },
                )
            } else {
                val pointSearch = selectionState.pointSearch
                val headerTitle = when {
                    pointSearch.isActive                   -> "Viaje por zonas"
                    singleStop != null                     -> singleStop.name
                    selectionState.selectedStops.size == 2 -> "Viaje seleccionado"
                    selectionState.selectedStops.size > 2  -> "Ruta (${selectionState.selectedStops.size} paradas)"
                    else                                   -> "${selectionState.pinnedRouteIds.size} rutas seleccionadas"
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, bottom = 6.dp),
                ) {
                    AnimatedContent(
                        targetState = headerTitle,
                        transitionSpec = {
                            (
                                fadeIn(animationSpec = tween(180)) +
                                    slideInVertically(
                                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                                        initialOffsetY = { it / 4 },
                                    )
                            ) togetherWith (
                                fadeOut(animationSpec = tween(120)) +
                                    slideOutVertically(
                                        animationSpec = tween(140, easing = FastOutSlowInEasing),
                                        targetOffsetY = { -it / 4 },
                                    )
                            )
                        },
                        label = "sheet_overview_header_title",
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .let { mod ->
                                if (singleStop != null) {
                                    mod.combinedClickable(
                                        onClick = {},
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onLongPressCandidate(FavoriteCandidate.fromStop(singleStop))
                                        },
                                    )
                                } else {
                                    mod
                                }
                            },
                    ) { animatedTitle ->
                        Text(
                            text = animatedTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val canSwap = if (pointSearch.isActive) {
                        (pointSearch.origin != null) && (pointSearch.destination != null)
                    } else {
                        selectionState.selectedStops.size >= 2
                    }
                    if (canSwap) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    if (pointSearch.isActive) {
                                        onSwapPointAnchors()
                                    } else {
                                        onReverseStopOrder()
                                    }
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "Invertir sentido",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onClearSelection()
                            }
                            .padding(horizontal = 10.dp),
                    ) {
                        Text(
                            text = "Limpiar",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                        )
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

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

            val sheetModeKey = when {
                selectedBus != null    -> "bus:${selectedBus.vehicleId}"
                inspectedRoute != null -> "detail:${inspectedRoute.route.id}"
                activeJourney != null  -> "active:${activeJourney.id}"
                else                   -> "overview"
            }

            AnimatedContent(
                targetState = sheetModeKey,
                transitionSpec = {
                    fadeIn(animationSpec = tween(160)) togetherWith fadeOut(animationSpec = tween(120))
                },
                label = "sheet_content_transition",
                modifier = Modifier.fillMaxSize(),
            ) { mode ->
                when {
                    mode.startsWith("bus:") && (selectedBus != null) -> {
                        LiveBusDetailBody(
                            bus = selectedBus,
                            isPaused = liveBusState.isPaused,
                            isFollowed = selectedBus.vehicleId == liveBusState.followedVehicleId,
                            isCicloviaModeActive = isCicloviaModeActive,
                            onActivateCicloviaMode = onActivateCicloviaMode,
                            onToggleFollow = onToggleFollowLiveBus,
                            onCenterBus = ::centerLiveBusAndRevealMap,
                            onOpenRoute = { routeId ->
                                onCloseLiveBusDetail()
                                onOpenRouteDetail(routeId)
                            },
                        )
                    }
                    mode.startsWith("detail:") && (inspectedRoute != null) -> {
                        RouteDetailBody(
                            detail = inspectedRoute,
                            transferAccentColor = transferAccentColor,
                            routeStatus = routeStatuses[inspectedRoute.route.id],
                            onFocusStop = { stop ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusRouteStopAndRevealMap(stop)
                            },
                            onToggleStopSelection = { stopKey ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onToggleStopPreservingInspection(stopKey)
                            },
                        )
                    }
                    mode.startsWith("active:") && (activeJourney != null) -> {
                        val activeJourneyCandidate = FavoriteCandidate.fromActiveJourney(
                            detail = activeJourney,
                            selectedStopKeys = selectionState.selectedStops.map { it.stopKey },
                            sitpDestinationRadiusMeters = selectionState.sitpDestinationRadiusMeters,
                        )
                        ActiveJourneyBody(
                            detail = activeJourney,
                            liveBusState = liveBusState,
                            transferAccentColor = transferAccentColor,
                            routeStatuses = routeStatuses,
                            activeFavoriteAlert = activeFavoriteAlert,
                            onSelectLegRoute = { legIndex, routeId ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSelectActiveJourneyLegRoute(legIndex, routeId)
                            },
                            onOpenRouteDetail = { routeId ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onOpenRouteDetail(routeId)
                            },
                            onFocusStop = { stop ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusActiveStopAndRevealMap(stop)
                            },
                            onFocusBus = { bus ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                focusLiveBusAndRevealMap(bus)
                            },
                            isOpenedFromFavorite = activeFavoriteJourney != null,
                            onRecalculateFavorite = onRecalculateActiveFavorite,
                            onLongPressJourney = {
                                onLongPressCandidate(activeJourneyCandidate)
                            },
                            onLongPressBus = { bus ->
                                onLongPressCandidate(FavoriteCandidate.fromLiveBus(bus))
                            },
                            onLongPressRoute = { route ->
                                onLongPressCandidate(FavoriteCandidate.fromRoute(route))
                            },
                        )
                    }
                    else -> {
                        SelectionOverviewBody(
                            selectionState = selectionState,
                            liveBusState = liveBusState,
                            recalculatingFavorite = recalculatingFavorite,
                            transferAccentColor = transferAccentColor,
                            originZoneColor = originZoneColor,
                            sitpColor = sitpColor,
                            routeStatuses = routeStatuses,
                            hideOutOfServiceJourneys = hideOutOfServiceJourneys,
                            onToggleHideOutOfServiceJourneys = onToggleHideOutOfServiceJourneys,
                            onTogglePinRoute = onTogglePinRoute,
                            onToggleShowAllRoutes = onToggleShowAllRoutes,
                            onSelectJourney = onSelectJourney,
                            onOpenRouteDetail = onOpenRouteDetail,
                            onFocusLiveBus = ::focusLiveBusAndRevealMap,
                            onClearPinnedRoutes = onClearPinnedRoutes,
                            onRemoveStop = onRemoveStop,
                            onReorderStop = onReorderStop,
                            onSitpDestinationRadiusChange = onSitpDestinationRadiusChange,
                            onUseMyLocationAsOrigin = onUseMyLocationAsOrigin,
                            onPickPointOnMap = onPickPointOnMap,
                            onClearPoint = onClearPoint,
                            onOriginPointRadiusChange = onOriginPointRadiusChange,
                            onDestinationPointRadiusChange = onDestinationPointRadiusChange,
                            onDismissRecalculatingFavorite = onDismissRecalculatingFavorite,
                            onLongPressCandidate = onLongPressCandidate,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionOverviewBody(
    selectionState: TransitSelectionState,
    liveBusState: LiveBusFeedState,
    recalculatingFavorite: TransitFavorite.Journey?,
    transferAccentColor: Color,
    originZoneColor: Color,
    sitpColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus>,
    hideOutOfServiceJourneys: Boolean,
    onToggleHideOutOfServiceJourneys: () -> Unit,
    onTogglePinRoute: (String) -> Unit,
    onToggleShowAllRoutes: () -> Unit,
    onSelectJourney: (String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onFocusLiveBus: (LiveBusState) -> Unit,
    onClearPinnedRoutes: () -> Unit,
    onRemoveStop: (String) -> Unit,
    onReorderStop: (Int, Int) -> Unit,
    onSitpDestinationRadiusChange: (Int) -> Unit,
    onUseMyLocationAsOrigin: () -> Unit,
    onPickPointOnMap: (PointSearchRole) -> Unit,
    onClearPoint: (PointSearchRole) -> Unit,
    onOriginPointRadiusChange: (Int) -> Unit,
    onDestinationPointRadiusChange: (Int) -> Unit,
    onDismissRecalculatingFavorite: () -> Unit,
    onLongPressCandidate: (FavoriteCandidate) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val singleStop  = selectionState.selectedStops.singleOrNull()
    val pointSearch = selectionState.pointSearch

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (pointSearch.isActive) {
            item(key = "point_search_planner") {
                PointSearchPlannerCard(
                    pointSearch = pointSearch,
                    originZoneColor = originZoneColor,
                    destinationZoneColor = sitpColor,
                    onUseMyLocationAsOrigin = onUseMyLocationAsOrigin,
                    onPickPointOnMap = onPickPointOnMap,
                    onClearPoint = onClearPoint,
                    onOriginRadiusChange = onOriginPointRadiusChange,
                    onDestinationRadiusChange = onDestinationPointRadiusChange,
                )
            }

            when {
                !pointSearch.isReadyToRoute -> {
                    item(key = "point_search_hint") {
                        EmptyRoutesNote(
                            "Elige un origen y un destino tocando el mapa, manteniendo presionado o usando el buscador de arriba.",
                        )
                    }
                }
                !selectionState.isRouteIndexReady -> {
                    item(key = "routes_loading_point") { LoadingRoutesRow() }
                }
                (pointSearch.originStopCount == 0) || (pointSearch.destinationStopCount == 0) -> {
                    item(key = "point_search_no_stops") {
                        EmptyRoutesNote(
                            "No se encontraron paradas dentro del radio seleccionado. Amplía el radio con el deslizador para cubrir más zona.",
                        )
                    }
                }
                else -> {
                    journeyResultsSection(
                        selectionState = selectionState,
                        transferAccentColor = transferAccentColor,
                        routeStatuses = routeStatuses,
                        hideOutOfServiceJourneys = hideOutOfServiceJourneys,
                        onToggleHideOutOfServiceJourneys = {
                            haptic.performHapticFeedback(
                                if (hideOutOfServiceJourneys) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                            )
                            onToggleHideOutOfServiceJourneys()
                        },
                        emptyTransferHint = "No se encontraron combinaciones con transbordo en estos radios. Prueba ampliar alguno de los radios.",
                        onSelectJourney = { journeyId ->
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onSelectJourney(journeyId)
                        },
                        onOpenRouteDetail = { routeId ->
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onOpenRouteDetail(routeId)
                        },
                        onLongPressCandidate = { candidate ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressCandidate(candidate)
                        },
                    )
                }
            }
        } else if (singleStop != null) {
            item(key = "single_stop_card_${singleStop.stopKey}") {
                SingleStopInfoCard(
                    stop = singleStop,
                    sitpColor = sitpColor,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressCandidate(FavoriteCandidate.fromStop(singleStop))
                    },
                )
            }

            val hasVisibleRoutes = selectionState.pinnedRouteIds.isNotEmpty() ||
                selectionState.showAllSingleStopRoutes
            if (!hasVisibleRoutes) {
                item(key = "single_stop_hint") {
                    Text(
                        text = "Toca una fila para dibujarla, la píldora para ver su recorrido, o mantén presionado para favoritos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            val upcomingArrival = liveBusState.upcomingBoardingArrival
            if ((upcomingArrival != null) && (upcomingArrival.boardingStopKey == singleStop.stopKey)) {
                item(key = "single_stop_next_bus_${upcomingArrival.bus.vehicleId}") {
                    Box(modifier = Modifier.animateItem()) {
                        UpcomingBoardingBusCard(
                            arrival = upcomingArrival,
                            onClick = onFocusLiveBus,
                        )
                    }
                }
            }

            if (!selectionState.isRouteIndexReady) {
                item(key = "routes_loading") { LoadingRoutesRow() }
            } else {
                item(key = "single_routes_header") {
                    val pinnedCount = selectionState.pinnedRouteIds.size
                    var lastPinnedCount by remember { mutableIntStateOf(pinnedCount) }
                    if (pinnedCount > 0) lastPinnedCount = pinnedCount

                    val headerLabel = if (pinnedCount > 0) {
                        "Rutas (${selectionState.singleStopRoutes.size})"
                    } else {
                        "Rutas que paran aquí (${selectionState.singleStopRoutes.size})"
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(),
                    ) {
                        SectionHeader(
                            title = headerLabel,
                            modifier = Modifier.weight(1f),
                        )

                        AnimatedVisibility(
                            visible = pinnedCount > 0,
                            enter = fadeIn(animationSpec = tween(180)) + expandHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.End,
                            ),
                            exit = fadeOut(animationSpec = tween(140)) + shrinkHorizontally(
                                animationSpec = tween(180, easing = FastOutSlowInEasing),
                                shrinkTowards = Alignment.End,
                            ),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.primaryContainer,
                                contentColor = colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                                        onClearPinnedRoutes()
                                    },
                            ) {
                                Text(
                                    text = "Ocultar ($lastPinnedCount)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (selectionState.singleStopRoutes.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    haptic.performHapticFeedback(
                                        if (selectionState.showAllSingleStopRoutes) {
                                            HapticFeedbackType.ToggleOff
                                        } else {
                                            HapticFeedbackType.ToggleOn
                                        },
                                    )
                                    onToggleShowAllRoutes()
                                },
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
                        val isPinned = route.id in selectionState.pinnedRouteIds
                        val isDrawn  = isPinned || selectionState.showAllSingleStopRoutes
                        Box(modifier = Modifier.animateItem()) {
                            SingleStopRouteRow(
                                route = route,
                                isSelected = isDrawn,
                                wagonHint = route.wagonByStopKey[singleStop.stopKey],
                                status = routeStatuses[route.id],
                                onRowClick = {
                                    haptic.performHapticFeedback(
                                        if (isPinned) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                                    )
                                    onTogglePinRoute(route.id)
                                },
                                onPillClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    onOpenRouteDetail(route.id)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPressCandidate(FavoriteCandidate.fromRoute(route))
                                },
                            )
                        }
                    }
                }
            }
        } else if (selectionState.selectedStops.size >= 2) {
            if (recalculatingFavorite != null) {
                item(key = "recalculating_favorite_banner") {
                    RecalculatingFavoriteBanner(
                        favorite = recalculatingFavorite,
                        onDismiss = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onDismissRecalculatingFavorite()
                        },
                    )
                }
            }

            item(key = "ordered_stops_card") {
                OrderedStopsTimelineCard(
                    stops = selectionState.selectedStops,
                    sitpColor = sitpColor,
                    onRemoveStop = onRemoveStop,
                    onReorderStop = onReorderStop,
                    onLongPressStop = { stop ->
                        onLongPressCandidate(FavoriteCandidate.fromStop(stop))
                    },
                )
            }

            if (selectionState.isSitpDestinationRadiusAvailable) {
                item(key = "sitp_destination_radius_card") {
                    SitpDestinationRadiusCard(
                        radiusMeters = selectionState.sitpDestinationRadiusMeters,
                        nearbyStopCount = selectionState.destinationRadiusStopCount,
                        sitpColor = sitpColor,
                        onRadiusChange = onSitpDestinationRadiusChange,
                    )
                }
            }

            if (!selectionState.isRouteIndexReady) {
                item(key = "routes_loading_multi") { LoadingRoutesRow() }
            } else {
                journeyResultsSection(
                    selectionState = selectionState,
                    transferAccentColor = transferAccentColor,
                    routeStatuses = routeStatuses,
                    hideOutOfServiceJourneys = hideOutOfServiceJourneys,
                    onToggleHideOutOfServiceJourneys = {
                        haptic.performHapticFeedback(
                            if (hideOutOfServiceJourneys) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn,
                        )
                        onToggleHideOutOfServiceJourneys()
                    },
                    emptyTransferHint = "No se encontraron combinaciones con transbordo en este sentido. " +
                        "Prueba invertir el orden con ⇅.",
                    onSelectJourney = { journeyId ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectJourney(journeyId)
                    },
                    onOpenRouteDetail = { routeId ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onOpenRouteDetail(routeId)
                    },
                    onLongPressCandidate = { candidate ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressCandidate(candidate)
                    },
                )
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
                Box(modifier = Modifier.animateItem()) {
                    SingleStopRouteRow(
                        route = route,
                        isSelected = true,
                        wagonHint = null,
                        status = routeStatuses[route.id],
                        onRowClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                            onTogglePinRoute(route.id)
                        },
                        onPillClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onOpenRouteDetail(route.id)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPressCandidate(FavoriteCandidate.fromRoute(route))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RecalculatingFavoriteBanner(
    favorite: TransitFavorite.Journey,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        contentColor = colorScheme.onTertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Update,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Recalculando «${favorite.name}»",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Mantén presionada una opción para añadirla o reemplazar el favorito.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cerrar modo recalcular",
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun LazyListScope.journeyResultsSection(
    selectionState: TransitSelectionState,
    transferAccentColor: Color,
    routeStatuses: Map<String, RouteOperatingStatus>,
    hideOutOfServiceJourneys: Boolean,
    onToggleHideOutOfServiceJourneys: () -> Unit,
    emptyTransferHint: String,
    onSelectJourney: (String) -> Unit,
    onOpenRouteDetail: (String) -> Unit,
    onLongPressCandidate: (FavoriteCandidate) -> Unit,
) {
    val selectedStopKeys = selectionState.selectedStops.map { it.stopKey }
    val destRadius       = selectionState.sitpDestinationRadiusMeters

    val isDirectOutOfService: (JourneyOption) -> Boolean = { journey ->
        journey.legs.any { routeStatuses[it.route.id]?.isOutOfService == true }
    }
    val isHubOutOfService: (TransferHubGroup) -> Boolean = { group ->
        group.legGroups.any { legGroup ->
            legGroup.routes.isNotEmpty() &&
                legGroup.routes.all { routeStatuses[it.id]?.isOutOfService == true }
        }
    }

    val totalOutOfServiceCount = selectionState.directJourneys.count(isDirectOutOfService) +
        selectionState.transferHubGroups.count(isHubOutOfService)
    val visibleDirectJourneys = if (hideOutOfServiceJourneys) {
        selectionState.directJourneys.filterNot(isDirectOutOfService)
    } else {
        selectionState.directJourneys
    }
    val visibleTransferHubs = if (hideOutOfServiceJourneys) {
        selectionState.transferHubGroups.filterNot(isHubOutOfService)
    } else {
        selectionState.transferHubGroups
    }

    if (selectionState.directJourneys.isNotEmpty() || selectionState.transferHubGroups.isNotEmpty()) {
        item(key = "hide_out_of_service_toggle") {
            val label = when {
                hideOutOfServiceJourneys && (totalOutOfServiceCount > 0) ->
                    "Ocultando fuera de servicio ($totalOutOfServiceCount)"
                totalOutOfServiceCount > 0 ->
                    "Ocultar fuera de servicio ($totalOutOfServiceCount)"
                else ->
                    "Ocultar fuera de servicio"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem(),
            ) {
                FilterChip(
                    selected = hideOutOfServiceJourneys,
                    onClick = onToggleHideOutOfServiceJourneys,
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (hideOutOfServiceJourneys) {
                                Icons.Rounded.VisibilityOff
                            } else {
                                Icons.Rounded.Schedule
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }

    item(key = "direct_journeys_header") {
        SectionHeader(
            title = "Rutas directas (${visibleDirectJourneys.size})",
        )
    }

    if (visibleDirectJourneys.isEmpty()) {
        item(key = "no_direct_journeys") {
            EmptyRoutesNote(
                if (hideOutOfServiceJourneys && selectionState.directJourneys.isNotEmpty()) {
                    "Todas las rutas directas están fuera de servicio a esta hora."
                } else {
                    "No hay rutas directas en este sentido."
                },
            )
        }
    } else {
        items(
            items = visibleDirectJourneys,
            key = { it.id },
        ) { journey ->
            Box(modifier = Modifier.animateItem()) {
                DirectJourneyCard(
                    journey = journey,
                    isActiveOnMap = journey.id in selectionState.activeJourneyIds,
                    isExplicitPick = journey.id in selectionState.selectedJourneyIds,
                    routeStatuses = routeStatuses,
                    onCardClick = { onSelectJourney(journey.id) },
                    onPillClick = { onOpenRouteDetail(journey.legs.first().route.id) },
                    onCardLongClick = {
                        onLongPressCandidate(
                            FavoriteCandidate.fromDirectJourney(
                                journey = journey,
                                selectedStopKeys = selectedStopKeys,
                                sitpDestinationRadiusMeters = destRadius,
                            ),
                        )
                    },
                    onPillLongClick = {
                        onLongPressCandidate(FavoriteCandidate.fromRoute(journey.legs.first().route))
                    },
                )
            }
        }
    }

    item(key = "transfer_hubs_header") {
        Spacer(modifier = Modifier.height(4.dp))
        SectionHeader(
            title = "Con transbordo (${visibleTransferHubs.size})",
        )
    }

    if (visibleTransferHubs.isEmpty()) {
        item(key = "no_transfer_hubs") {
            EmptyRoutesNote(
                if (hideOutOfServiceJourneys && selectionState.transferHubGroups.isNotEmpty()) {
                    "Todas las combinaciones con transbordo tienen algún tramo fuera de servicio a esta hora."
                } else {
                    emptyTransferHint
                },
            )
        }
    } else {
        items(
            items = visibleTransferHubs,
            key = { it.id },
        ) { hubGroup ->
            Box(modifier = Modifier.animateItem()) {
                TransferHubCard(
                    group = hubGroup,
                    isActiveOnMap = hubGroup.id in selectionState.activeJourneyIds,
                    isExplicitPick = hubGroup.id in selectionState.selectedJourneyIds,
                    transferAccentColor = transferAccentColor,
                    routeStatuses = routeStatuses,
                    onCardClick = { onSelectJourney(hubGroup.id) },
                    onPillClick = onOpenRouteDetail,
                    onCardLongClick = {
                        onLongPressCandidate(
                            FavoriteCandidate.fromTransferHub(
                                group = hubGroup,
                                selectedStopKeys = selectedStopKeys,
                                sitpDestinationRadiusMeters = destRadius,
                            ),
                        )
                    },
                    onPillLongClick = { route ->
                        onLongPressCandidate(FavoriteCandidate.fromRoute(route))
                    },
                )
            }
        }
    }
}
