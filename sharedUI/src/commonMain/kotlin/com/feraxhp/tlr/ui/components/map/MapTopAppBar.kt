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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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

import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitZoneColors
import com.feraxhp.tlr.viewModel.MapSearchResults
import com.feraxhp.tlr.viewModel.NearbyStopItem
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


private val TopPillHeight      = 48.dp
private val TopPillGap         = 10.dp
private val TopShadowElevation = 6.dp
private val TopTonalElevation  = 3.dp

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
    isTmOnlyMode: Boolean,
    onBackClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectStop: (String) -> Unit,
    onSelectRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val haptic         = LocalHapticFeedback.current
    val containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    val borderStroke   = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.42f))
    val backEventState = rememberNavigationEventState(NavigationEventInfo.None)
    val showDropdown   = isSearchActive && (searchQuery.isNotBlank() || nearbyStops.isNotEmpty())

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
            visible = showDropdown,
            enter = fadeIn(animationSpec = tween(160)) + expandVertically(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(150)),
        ) {
            if (searchQuery.isBlank()) {
                NearbyStopsDropdown(
                    nearbyStops = nearbyStops,
                    isTmOnlyMode = isTmOnlyMode,
                    containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    borderStroke = borderStroke,
                    onSelectStop = { stopKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectStop(stopKey)
                        onCloseSearch()
                    },
                )
            } else {
                SearchResultsDropdown(
                    results = searchResults,
                    containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    borderStroke = borderStroke,
                    onSelectStop = { stopKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectStop(stopKey)
                        onCloseSearch()
                    },
                    onSelectRoute = { routeId ->
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onSelectRoute(routeId)
                        onCloseSearch()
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

        // Center title pill: scales and fades away while the search pill stretches across.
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
private fun NearbyStopsDropdown(
    nearbyStops: List<NearbyStopItem>,
    isTmOnlyMode: Boolean,
    containerColor: Color,
    borderStroke: BorderStroke,
    onSelectStop: (String) -> Unit,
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
            .heightIn(max = 320.dp),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "nearby_header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (isTmOnlyMode) "Cerca de mí · TransMilenio" else "Cerca de mí",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                    )
                }
            }

            items(
                items = nearbyStops,
                key = { "nearby_stop_${it.stop.stopKey}" },
            ) { item ->
                SearchStopResultRow(
                    stop = item.stop,
                    distanceLabel = formatExactMeters(item.distanceMeters),
                    onClick = { onSelectStop(item.stop.stopKey) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultsDropdown(
    results: MapSearchResults,
    containerColor: Color,
    borderStroke: BorderStroke,
    onSelectStop: (String) -> Unit,
    onSelectRoute: (String) -> Unit,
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
                            onClick = { onSelectRoute(route.id) },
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

@Composable
private fun SearchStopResultRow(
    stop: SelectedStop,
    onClick: () -> Unit,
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
            .clickable(onClick = onClick)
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

@Composable
private fun SearchRouteResultRow(
    route: TransitRoute,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val pillColor   = TransitZoneColors.parseHexColor(
        hex = route.colorHex,
        fallback = colorScheme.primary,
    )
    val pillInk = TransitZoneColors.contrastingInk(pillColor)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = route.longName.ifBlank { route.shortName },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = route.agency.label,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
