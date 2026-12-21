package com.feraxhp.tlr.ui.components.map

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.viewModel.MapSearchResults
import com.feraxhp.tlr.viewModel.NearbyStopItem
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.RouteVariantKind
import com.feraxhp.tlr.transit.CicloviaStatus
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


private val TopPillHeight      = 48.dp
private val TopPillGap         = 10.dp
private val TopShadowElevation = 6.dp
private val TopTonalElevation  = 3.dp

private enum class EmptySearchTab {
    NEARBY,
    FAVORITES,
}

/**
 * Floating 3-pill top app bar matching the app's glass pill aesthetic:
 * - Left: circular back navigation button (`<`).
 * - Center: capsule title pill (morphs into a live search field when search is active).
 * - Right: circular search button (`Search`).
 */
@Composable
fun MapTopAppBar(
    title: String,
    isSearchActive: Boolean,
    searchQuery: String,
    searchResults: MapSearchResults,
    nearbyStops: List<NearbyStopItem>,
    favorites: List<TransitFavorite>,
    isTmOnlyMode: Boolean,
    cicloviaStatus: CicloviaStatus                         = CicloviaStatus.Default,
    routeStatuses: Map<String, RouteOperatingStatus>       = emptyMap(),
    favoriteAlerts: Map<String, FavoriteServiceAlert>      = emptyMap(),
    onOpenCicloviaInfo: () -> Unit                         = {},
    onBackClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectStop: (String) -> Unit,
    onSelectRoute: (String) -> Unit,
    onSelectFavorite: (TransitFavorite) -> Unit,
    onLongPressCandidate: (FavoriteCandidate) -> Unit,
    onLongPressFavorite: (TransitFavorite) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val haptic         = LocalHapticFeedback.current
    val containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    val borderStroke   = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.42f))
    val backEventState = rememberNavigationEventState(NavigationEventInfo.None)
    var activeTab      by remember { mutableStateOf(EmptySearchTab.NEARBY) }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            activeTab = if (nearbyStops.isEmpty() && favorites.isNotEmpty()) {
                EmptySearchTab.FAVORITES
            } else {
                EmptySearchTab.NEARBY
            }
        }
    }

    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = isSearchActive,
        onBackCompleted = onCloseSearch,
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        MorphingTopBarRow(
            title = title,
            isSearchActive = isSearchActive,
            query = searchQuery,
            cicloviaStatus = cicloviaStatus,
            onOpenCicloviaInfo = onOpenCicloviaInfo,
            containerColor = containerColor,
            borderStroke = borderStroke,
            onBackClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onBackClick()
            },
            onOpenSearch = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onOpenSearch()
            },
            onCloseSearch = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onCloseSearch()
            },
            onQueryChange = onSearchQueryChange,
            onClearQuery = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onSearchQueryChange("")
            },
        )

        AnimatedVisibility(
            visible = isSearchActive,
            enter = fadeIn(animationSpec = tween(160)) + expandVertically(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(150)),
        ) {
            if (searchQuery.isBlank()) {
                EmptySearchDropdown(
                    activeTab = activeTab,
                    onTabSelected = { tab ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        activeTab = tab
                    },
                    nearbyStops = nearbyStops,
                    favorites = favorites,
                    favoriteAlerts = favoriteAlerts,
                    isTmOnlyMode = isTmOnlyMode,
                    containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    borderStroke = borderStroke,
                    onSelectStop = { stopKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectStop(stopKey)
                        onCloseSearch()
                    },
                    onLongPressStop = { stop ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressCandidate(FavoriteCandidate.fromStop(stop))
                    },
                    onSelectFavorite = { favorite ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectFavorite(favorite)
                        onCloseSearch()
                    },
                    onLongPressFavorite = { favorite ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressFavorite(favorite)
                    },
                )
            } else {
                SearchResultsDropdown(
                    results = searchResults,
                    routeStatuses = routeStatuses,
                    containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    borderStroke = borderStroke,
                    onSelectStop = { stopKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectStop(stopKey)
                        onCloseSearch()
                    },
                    onLongPressStop = { stop ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressCandidate(FavoriteCandidate.fromStop(stop))
                    },
                    onSelectRoute = { routeId ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectRoute(routeId)
                        onCloseSearch()
                    },
                    onLongPressRoute = { route ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongPressCandidate(FavoriteCandidate.fromRoute(route))
                    },
                )
            }
        }
    }
}

@Composable
private fun MorphingTopBarRow(
    title: String,
    isSearchActive: Boolean,
    query: String,
    cicloviaStatus: CicloviaStatus,
    onOpenCicloviaInfo: () -> Unit,
    containerColor: Color,
    borderStroke: BorderStroke,
    onBackClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
) {
    val colorScheme         = MaterialTheme.colorScheme
    val focusRequester      = remember { FocusRequester() }
    val collapseBounceScale = remember { Animatable(1f) }
    var hadSearchOpen       by remember { mutableStateOf(false) }

    // Focus the search field once expanded, and give the circular search button a tactile
    // spring squish-and-pop when the search input collapses back into it.
    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            hadSearchOpen = true
            collapseBounceScale.snapTo(1f)
            delay(90.milliseconds)
            focusRequester.requestFocus()
        } else if (hadSearchOpen) {
            delay(170.milliseconds)
            collapseBounceScale.animateTo(
                targetValue = 0.85f,
                animationSpec = tween(durationMillis = 65, easing = FastOutSlowInEasing),
            )
            collapseBounceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.40f,
                    stiffness = 620f,
                ),
            )
        }
    }

    val searchIconTint by animateColorAsState(
        targetValue = if (isSearchActive) colorScheme.onSurfaceVariant else colorScheme.primary,
        animationSpec = tween(durationMillis = 200),
        label = "search_icon_tint",
    )
    val searchFieldAlpha by animateFloatAsState(
        targetValue = if (isSearchActive) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isSearchActive) 180 else 80,
            delayMillis = if (isSearchActive) 90 else 0,
        ),
        label = "search_field_alpha",
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(TopPillHeight),
    ) {
        val expandedWidth = (maxWidth - TopPillHeight - TopPillGap).coerceAtLeast(TopPillHeight)
        val searchPillWidth by animateDpAsState(
            targetValue = if (isSearchActive) expandedWidth else TopPillHeight,
            animationSpec = if (isSearchActive) {
                spring(
                    dampingRatio = 0.86f,
                    stiffness = 380f,
                )
            } else {
                tween(
                    durationMillis = 230,
                    easing = FastOutSlowInEasing,
                )
            },
            label = "search_pill_morph_width",
        )

        // Anchored left circular pill: navigates back or collapses active search.
        Surface(
            onClick = if (isSearchActive) onCloseSearch else onBackClick,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(TopPillHeight),
            shape = CircleShape,
            color = containerColor,
            tonalElevation = TopTonalElevation,
            shadowElevation = TopShadowElevation,
            border = borderStroke,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = if (isSearchActive) "Cerrar búsqueda" else "Volver",
                    tint = colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        // Center title pill + optional circular Ciclovía indicator beside it: scales and fades
        // away while the search pill stretches across.
        AnimatedVisibility(
            visible = !isSearchActive,
            enter = fadeIn(animationSpec = tween(durationMillis = 200, delayMillis = 120)) +
                scaleIn(
                    animationSpec = tween(
                        durationMillis = 220,
                        delayMillis = 120,
                        easing = FastOutSlowInEasing,
                    ),
                    initialScale = 0.88f,
                ),
            exit = fadeOut(animationSpec = tween(durationMillis = 100)) +
                scaleOut(
                    animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
                    targetScale = 0.88f,
                ),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = TopPillHeight + 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = containerColor,
                    tonalElevation = TopTonalElevation,
                    shadowElevation = TopShadowElevation,
                    border = borderStroke,
                    modifier = Modifier.height(TopPillHeight),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = cicloviaStatus.isEffectiveActive,
                    enter = fadeIn(animationSpec = tween(180)) + scaleIn(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        initialScale = 0.78f,
                    ),
                    exit = fadeOut(animationSpec = tween(140)) + scaleOut(
                        animationSpec = tween(160, easing = FastOutSlowInEasing),
                        targetScale = 0.78f,
                    ),
                ) {
                    CicloviaTopBarIndicator(
                        status = cicloviaStatus,
                        size = TopPillHeight,
                        tonalElevation = TopTonalElevation,
                        shadowElevation = TopShadowElevation,
                        onClick = onOpenCicloviaInfo,
                    )
                }
            }
        }

        // Right circular search button that stretches leftward into the live search input
        // and collapses back into the button with a spring bounce.
        val widthReveal = ((searchPillWidth - 84.dp) / 96.dp).coerceIn(0f, 1f)
        val effectiveFieldAlpha = (searchFieldAlpha * widthReveal).coerceIn(0f, 1f)

        Surface(
            shape = CircleShape,
            color = containerColor,
            tonalElevation = TopTonalElevation,
            shadowElevation = TopShadowElevation,
            border = borderStroke,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(searchPillWidth)
                .height(TopPillHeight)
                .graphicsLayer {
                    val bounce = collapseBounceScale.value
                    scaleX = bounce
                    scaleY = bounce
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!isSearchActive) {
                            Modifier
                                .clickable(onClick = onOpenSearch)
                                .semantics { contentDescription = "Buscar estación o ruta" }
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 13.dp, end = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = searchIconTint,
                    modifier = Modifier.size(22.dp),
                )

                if (isSearchActive || (effectiveFieldAlpha > 0.01f)) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                            .graphicsLayer { alpha = effectiveFieldAlpha },
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Buscar estación, paradero o ruta…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (isSearchActive) {
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                    }

                    if (isSearchActive && query.isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .graphicsLayer { alpha = effectiveFieldAlpha }
                                .clickable(onClick = onClearQuery),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Borrar texto",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySearchDropdown(
    activeTab: EmptySearchTab,
    onTabSelected: (EmptySearchTab) -> Unit,
    nearbyStops: List<NearbyStopItem>,
    favorites: List<TransitFavorite>,
    favoriteAlerts: Map<String, FavoriteServiceAlert>,
    isTmOnlyMode: Boolean,
    containerColor: Color,
    borderStroke: BorderStroke,
    onSelectStop: (String) -> Unit,
    onLongPressStop: (SelectedStop) -> Unit,
    onSelectFavorite: (TransitFavorite) -> Unit,
    onLongPressFavorite: (TransitFavorite) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        tonalElevation = TopTonalElevation,
        shadowElevation = 8.dp,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                EmptySearchTabPill(
                    selected = activeTab == EmptySearchTab.NEARBY,
                    icon = Icons.Rounded.MyLocation,
                    label = if (isTmOnlyMode) "Cerca · TM" else "Cerca de mí",
                    onClick = { onTabSelected(EmptySearchTab.NEARBY) },
                    modifier = Modifier.weight(1f),
                )
                EmptySearchTabPill(
                    selected = activeTab == EmptySearchTab.FAVORITES,
                    icon = Icons.Rounded.Bookmark,
                    label = if (favorites.isNotEmpty()) "Favoritos (${favorites.size})" else "Favoritos",
                    onClick = { onTabSelected(EmptySearchTab.FAVORITES) },
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.35f))

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(100))
                },
                label = "empty_search_tab_content",
            ) { tab ->
                when (tab) {
                    EmptySearchTab.NEARBY -> {
                        if (nearbyStops.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                            ) {
                                Text(
                                    text = "Activa tu ubicación para ver estaciones y paraderos cercanos.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(
                                    items = nearbyStops,
                                    key = { "nearby_stop_${it.stop.stopKey}" },
                                ) { item ->
                                    SearchStopResultRow(
                                        stop = item.stop,
                                        distanceLabel = formatExactMeters(item.distanceMeters),
                                        onClick = { onSelectStop(item.stop.stopKey) },
                                        onLongClick = { onLongPressStop(item.stop) },
                                    )
                                }
                            }
                        }
                    }

                    EmptySearchTab.FAVORITES -> {
                        if (favorites.isEmpty()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                            ) {
                                Text(
                                    text = "Aún no tienes favoritos",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Mantén presionada una estación, ruta o viaje para guardarlo aquí.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(vertical = 6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(
                                    items = favorites,
                                    key = { "favorite_${it.id}" },
                                ) { favorite ->
                                    FavoriteResultRow(
                                        favorite = favorite,
                                        alert = favoriteAlerts[favorite.id],
                                        onClick = { onSelectFavorite(favorite) },
                                        onLongClick = { onLongPressFavorite(favorite) },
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
private fun EmptySearchTabPill(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        animationSpec = tween(durationMillis = 160),
        label = "search_tab_container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 160),
        label = "search_tab_content",
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteResultRow(
    favorite: TransitFavorite,
    alert: FavoriteServiceAlert? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val isOutOfService = alert?.outOfServiceBadge != null

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .graphicsLayer { alpha = if (isOutOfService) 0.62f else 1f }
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        when (favorite) {
            is TransitFavorite.Station -> {
                val badgeColor = TransitZoneColors.colorForZone(favorite.zoneLetter)
                    ?: if (favorite.isTm) {
                        TransitOverlayConfig.TransMilenio.colorSeed
                    } else {
                        TransitOverlayConfig.Sitp.colorSeed
                    }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                ) {
                    if (favorite.isTm && favorite.zoneLetter.isNotBlank()) {
                        Text(
                            text = favorite.zoneLetter,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = TransitZoneColors.contrastingInk(badgeColor),
                        )
                    } else {
                        Icon(
                            imageVector = if (favorite.isTm) Icons.Rounded.Train else Icons.Rounded.DirectionsBus,
                            contentDescription = null,
                            tint = TransitZoneColors.contrastingInk(badgeColor),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            is TransitFavorite.Route -> {
                val pillColor = TransitZoneColors.parseHexColor(
                    hex = favorite.colorHex,
                    fallback = colorScheme.primary,
                )
                Surface(
                    shape = CircleShape,
                    color = pillColor,
                    contentColor = TransitZoneColors.contrastingInk(pillColor),
                    modifier = Modifier.defaultMinSize(minWidth = 46.dp, minHeight = 26.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = favorite.shortName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
            }

            is TransitFavorite.Journey -> {
                val firstLegColor = favorite.legs.firstOrNull()?.routeColorHex?.let {
                    TransitZoneColors.parseHexColor(it, colorScheme.primary)
                } ?: colorScheme.primary
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (favorite.isTransfer) colorScheme.tertiaryContainer else firstLegColor,
                        ),
                ) {
                    Icon(
                        imageVector = if (favorite.isTransfer) Icons.Rounded.SwapHoriz else Icons.Rounded.DirectionsBus,
                        contentDescription = null,
                        tint = if (favorite.isTransfer) {
                            colorScheme.onTertiaryContainer
                        } else {
                            TransitZoneColors.contrastingInk(firstLegColor)
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = favorite.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when (favorite) {
                is TransitFavorite.Station -> favorite.subtitle
                is TransitFavorite.Route   -> favorite.agencyLabel
                is TransitFavorite.Journey -> if (favorite.isTransfer) {
                    "Transbordo · ${favorite.routeSummary}"
                } else {
                    "Directo · ${favorite.routeSummary}"
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if ((alert != null) && alert.hasAnyAlert) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (alert.affectedByCiclovia) {
                        FavoriteCicloviaWarningChip(alert = alert)
                    }
                    if (alert.outOfServiceBadge != null) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                        ) {
                            Text(
                                text = alert.outOfServiceBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    } else if (alert.isClosingSoon) {
                        RouteServiceStatusBadge(
                            status = RouteOperatingStatus.ClosingSoon(
                                closesAtMinute = 0,
                                isPastStaticClose = false,
                                liveBusCount = 1,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsDropdown(
    results: MapSearchResults,
    routeStatuses: Map<String, RouteOperatingStatus>,
    containerColor: Color,
    borderStroke: BorderStroke,
    onSelectStop: (String) -> Unit,
    onLongPressStop: (SelectedStop) -> Unit,
    onSelectRoute: (String) -> Unit,
    onLongPressRoute: (TransitRoute) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        tonalElevation = TopTonalElevation,
        shadowElevation = 8.dp,
        border = borderStroke,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 360.dp),
    ) {
        if (results.isEmpty) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
            ) {
                Text(
                    text = "Sin resultados para \"${results.query}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (results.isTmOnlyFiltered) {
                    item(key = "tm_only_filter_note") {
                        Text(
                            text = "Filtrando estaciones TransMilenio",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }

                if (results.stops.isNotEmpty()) {
                    item(key = "search_stops_header") {
                        SearchSectionLabel("Estaciones y paraderos")
                    }
                    items(
                        items = results.stops,
                        key = { "search_stop_${it.stopKey}" },
                    ) { stop ->
                        SearchStopResultRow(
                            stop = stop,
                            onClick = { onSelectStop(stop.stopKey) },
                            onLongClick = { onLongPressStop(stop) },
                        )
                    }
                }

                if (results.stops.isNotEmpty() && results.routes.isNotEmpty()) {
                    item(key = "search_divider") {
                        HorizontalDivider(
                            color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }

                if (results.routes.isNotEmpty()) {
                    item(key = "search_routes_header") {
                        SearchSectionLabel("Rutas")
                    }
                    items(
                        items = results.routes,
                        key = { "search_route_${it.id}" },
                    ) { route ->
                        SearchRouteResultRow(
                            route = route,
                            status = routeStatuses[route.id],
                            onClick = { onSelectRoute(route.id) },
                            onLongClick = { onLongPressRoute(route) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchStopResultRow(
    stop: SelectedStop,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    distanceLabel: String? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isTm        = stop is SelectedStop.TransMilenio
    val badgeColor  = TransitZoneColors.colorForZone(stop.zoneLetter)
        ?: if (isTm) {
            TransitOverlayConfig.TransMilenio.colorSeed
        } else {
            TransitOverlayConfig.Sitp.colorSeed
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(badgeColor),
        ) {
            if (isTm && stop.zoneLetter.isNotBlank()) {
                Text(
                    text = stop.zoneLetter,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = TransitZoneColors.contrastingInk(badgeColor),
                )
            } else {
                Icon(
                    imageVector = if (isTm) Icons.Rounded.Train else Icons.Rounded.DirectionsBus,
                    contentDescription = null,
                    tint = TransitZoneColors.contrastingInk(badgeColor),
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stop.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = when (stop) {
                is SelectedStop.TransMilenio -> buildString {
                    append(if (stop.isPortal) "Portal TM" else "Estación TM")
                    if (stop.station.trunkLine.isNotBlank()) append(" · ${stop.station.trunkLine}")
                    if (stop.address.isNotBlank()) append(" · ${stop.address}")
                }
                is SelectedStop.Sitp -> buildString {
                    append("SITP ${stop.stop.cenefa}")
                    if (stop.address.isNotBlank()) append(" · ${stop.address}")
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (distanceLabel != null) {
            SmallInfoChip(
                icon = null,
                label = distanceLabel,
                containerColor = colorScheme.secondaryContainer,
                contentColor = colorScheme.onSecondaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchRouteResultRow(
    route: TransitRoute,
    status: RouteOperatingStatus? = null,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val isOutOfService = status?.isOutOfService == true
    val pillColor      = TransitZoneColors.parseHexColor(
        hex = route.colorHex,
        fallback = colorScheme.primary,
    )
    val pillInk = TransitZoneColors.contrastingInk(pillColor)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .graphicsLayer { alpha = if (isOutOfService) 0.56f else 1f }
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = pillColor,
            contentColor = pillInk,
            modifier = Modifier.defaultMinSize(minWidth = 46.dp, minHeight = 26.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            ) {
                Text(
                    text = route.shortName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = route.longName.ifBlank { route.shortName },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = route.agency.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (route.activeVariantKind != RouteVariantKind.REGULAR) {
                    RouteVariantChip(variantKind = route.activeVariantKind)
                }
            }
        }

        RouteServiceStatusBadge(status = status)
    }
}
