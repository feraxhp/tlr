package com.feraxhp.tlr.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomInMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.ktheme.components.common.ExpressiveSettingGroup
import com.feraxhp.ktheme.components.settings.ThemeSettingsTile
import com.feraxhp.navigation.LocalNavigator
import com.feraxhp.navigation.push
import com.feraxhp.navigation.pop

import com.feraxhp.tlr.ui.components.settings.SettingDetailOverlay
import com.feraxhp.tlr.ui.components.settings.SettingsTopAppBar
import com.feraxhp.tlr.ui.components.settings.CreditsBottomSheet
import com.feraxhp.tlr.ui.components.settings.SettingDetailItem
import com.feraxhp.tlr.ui.components.settings.formatGtfsVersionShort
import com.feraxhp.tlr.ui.components.settings.formatPercent
import com.feraxhp.tlr.ui.components.settings.formatZoom
import com.feraxhp.tlr.ui.components.settings.gtfsSourceFullLabel
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.viewModel.LocalMapVM


private val SettingsOuterCorner = 24.dp
private val SettingsInnerCorner = 8.dp
private val TopBarClearance     = 76.dp

/**
 * Main Settings screen combining `ktheme` appearance access with Bogotá map visual tuning,
 * GTFS-Realtime bandwidth/proxy controls, offline transit catalog management, and a
 * credits bottom sheet.
 *
 * Previews stay hidden from the primary list for a clean layout; long-pressing any setting
 * (or tapping slider/URL rows) blurs the screen and presents [SettingDetailOverlay] with
 * a live preview, description, and interactive input.
 */
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
) {
    val mapVM     = LocalMapVM.current
    val navigator = LocalNavigator.current
    val haptic    = LocalHapticFeedback.current

    val mapSettings    by mapVM.mapVisualSettings.collectAsStateWithLifecycle()
    val realtimeConfig by mapVM.realtimeConfig.collectAsStateWithLifecycle()
    val cacheSummary   by mapVM.transitCacheSummary.collectAsStateWithLifecycle()
    val syncState      by mapVM.syncState.collectAsStateWithLifecycle()
    val gtfsSyncInfo   by mapVM.gtfsSyncInfo.collectAsStateWithLifecycle()

    var inspectedItem          by remember { mutableStateOf<SettingDetailItem?>(null) }
    var showCreditsSheet       by remember { mutableStateOf(false) }
    var detailDismissProgress  by remember { mutableFloatStateOf(0f) }
    var creditsDismissProgress by remember { mutableFloatStateOf(0f) }

    val isGestureEasingBlur = (detailDismissProgress > 0.001f) || (creditsDismissProgress > 0.001f)
    val targetBlur = when {
        inspectedItem != null -> 14.dp * (1f - detailDismissProgress).coerceIn(0f, 1f)
        showCreditsSheet      -> 7.dp * (1f - creditsDismissProgress).coerceIn(0f, 1f)
        else                  -> 0.dp
    }
    val overlayBlur by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = tween(
            durationMillis = if (isGestureEasingBlur) 32 else 200,
            easing = FastOutSlowInEasing,
        ),
        label = "settings_detail_blur",
    )

    fun openInspector(item: SettingDetailItem, fromLongPress: Boolean) {
        haptic.performHapticFeedback(
            if (fromLongPress) HapticFeedbackType.LongPress else HapticFeedbackType.ContextClick,
        )
        inspectedItem = item
    }

    val isSyncing     = (syncState == TransitSyncState.Checking) || (syncState == TransitSyncState.Downloading)
    val isGtfsSyncing = gtfsSyncInfo.status is GtfsSyncStatus.Syncing
    val isAnySyncing  = isSyncing || isGtfsSyncing
    val customHostLabel = if (realtimeConfig.isCustomServer) {
        realtimeConfig.normalizedBaseUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
    } else {
        "Oficial"
    }

    val cacheSubtitle = when (syncState) {
        TransitSyncState.Checking    -> "Comprobando actualizaciones…"
        TransitSyncState.Downloading -> "Descargando cartografía…"
        is TransitSyncState.Error    -> "Sin conexión · usando datos en caché"
        else                         -> if (cacheSummary.hasCachedData) {
            "${cacheSummary.tmStationsCount} est. TM · ${cacheSummary.sitpStopsCount} paraderos · ${cacheSummary.routesCount} rutas"
        } else {
            "Sin datos locales todavía"
        }
    }

    val gtfsVersionLabel = formatGtfsVersionShort(gtfsSyncInfo.version)
    val gtfsSubtitle = when (gtfsSyncInfo.status) {
        GtfsSyncStatus.Syncing            -> "Actualizando rutas GTFS…"
        is GtfsSyncStatus.OutdatedWarning -> "$gtfsVersionLabel · Posiblemente desactualizado"
        else                              -> "$gtfsVersionLabel · ${gtfsSourceFullLabel(gtfsSyncInfo.source)}"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(overlayBlur),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = TopBarClearance, bottom = 28.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth(),
                ) {
                    // Top standalone Appearance entry point (ktheme).
                    ThemeSettingsTile(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            if (navigator.lastOrNull() != Screens.ThemeSettings) {
                                navigator.push(Screens.ThemeSettings)
                            }
                        },
                    )

                    // Subtle discoverability hint for long-press live preview overlays.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Mantén presionado un ajuste para ver vista previa y descripción",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        )
                    }

                    // Map settings section.
                    val mapRowCount = 9
                    ExpressiveSettingGroup(title = "Mapa") {
                        SettingsSwitchRow(
                            item = SettingDetailItem.DefaultTrunkLines,
                            icon = Icons.Rounded.Route,
                            checked = mapSettings.defaultShowTrunkLines,
                            shape = settingsGroupShape(0, mapRowCount),
                            onToggle = { next ->
                                mapVM.updateMapVisualSettings { it.copy(defaultShowTrunkLines = next) }
                            },
                            onLongPress = { openInspector(SettingDetailItem.DefaultTrunkLines, fromLongPress = true) },
                        )
                        SettingsSwitchRow(
                            item = SettingDetailItem.DefaultSitpZones,
                            icon = Icons.Rounded.Layers,
                            checked = mapSettings.defaultShowSitpZones,
                            shape = settingsGroupShape(1, mapRowCount),
                            onToggle = { next ->
                                mapVM.updateMapVisualSettings { it.copy(defaultShowSitpZones = next) }
                            },
                            onLongPress = { openInspector(SettingDetailItem.DefaultSitpZones, fromLongPress = true) },
                        )
                        SettingsSwitchRow(
                            item = SettingDetailItem.StationBadges,
                            icon = Icons.Rounded.Badge,
                            checked = mapSettings.showStationBadges,
                            shape = settingsGroupShape(2, mapRowCount),
                            onToggle = { next ->
                                mapVM.updateMapVisualSettings { it.copy(showStationBadges = next) }
                            },
                            onLongPress = { openInspector(SettingDetailItem.StationBadges, fromLongPress = true) },
                        )
                        SettingsSwitchRow(
                            item = SettingDetailItem.Buildings3d,
                            icon = Icons.Rounded.Apartment,
                            checked = mapSettings.show3dBuildings,
                            shape = settingsGroupShape(3, mapRowCount),
                            onToggle = { next ->
                                mapVM.updateMapVisualSettings { it.copy(show3dBuildings = next) }
                            },
                            onLongPress = { openInspector(SettingDetailItem.Buildings3d, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.SitpZonesOpacity,
                            icon = Icons.Rounded.Opacity,
                            valuePill = formatPercent(mapSettings.sitpZonesOpacity),
                            shape = settingsGroupShape(4, mapRowCount),
                            onClick = { openInspector(SettingDetailItem.SitpZonesOpacity, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.SitpZonesOpacity, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.TrunkLinesOpacity,
                            icon = Icons.Rounded.Tune,
                            valuePill = formatPercent(mapSettings.trunkLinesOpacity),
                            shape = settingsGroupShape(5, mapRowCount),
                            onClick = { openInspector(SettingDetailItem.TrunkLinesOpacity, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.TrunkLinesOpacity, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.TmStationsMinZoom,
                            icon = Icons.Rounded.Train,
                            valuePill = formatZoom(mapSettings.tmStationsMinZoom),
                            shape = settingsGroupShape(6, mapRowCount),
                            onClick = { openInspector(SettingDetailItem.TmStationsMinZoom, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.TmStationsMinZoom, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.SitpStopsMinZoom,
                            icon = Icons.Rounded.DirectionsBus,
                            valuePill = formatZoom(mapSettings.sitpStopsMinZoom),
                            shape = settingsGroupShape(7, mapRowCount),
                            onClick = { openInspector(SettingDetailItem.SitpStopsMinZoom, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.SitpStopsMinZoom, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.Footprints3dMinZoom,
                            icon = Icons.Rounded.ZoomInMap,
                            valuePill = formatZoom(mapSettings.footprints3dMinZoom),
                            shape = settingsGroupShape(8, mapRowCount),
                            onClick = { openInspector(SettingDetailItem.Footprints3dMinZoom, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.Footprints3dMinZoom, fromLongPress = true) },
                        )

                        AnimatedVisibility(
                            visible = !mapSettings.isDefault,
                            enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                            exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
                        ) {
                            Column {
                                Spacer(Modifier.height(6.dp))
                                SettingsActionRow(
                                    title = SettingDetailItem.ResetMapDefaults.title,
                                    subtitle = "Volver a los valores recomendados",
                                    icon = Icons.Rounded.RestartAlt,
                                    shape = RoundedCornerShape(SettingsOuterCorner),
                                    accentError = true,
                                    onClick = { openInspector(SettingDetailItem.ResetMapDefaults, fromLongPress = false) },
                                    onLongPress = { openInspector(SettingDetailItem.ResetMapDefaults, fromLongPress = true) },
                                )
                            }
                        }
                    }

                    // GTFS-Realtime settings section.
                    ExpressiveSettingGroup(title = "Tiempo real") {
                        SettingsSwitchRow(
                            item = SettingDetailItem.DataSaverMode,
                            icon = Icons.Rounded.DataSaverOn,
                            checked = realtimeConfig.dataSaverMode,
                            shape = settingsGroupShape(0, 3),
                            onToggle = mapVM::setDataSaverMode,
                            onLongPress = { openInspector(SettingDetailItem.DataSaverMode, fromLongPress = true) },
                        )
                        SettingsSwitchRow(
                            item = SettingDetailItem.HeadContentLengthGuard,
                            icon = Icons.Rounded.Shield,
                            checked = realtimeConfig.useHeadContentLengthGuard,
                            shape = settingsGroupShape(1, 3),
                            onToggle = mapVM::setHeadContentLengthGuard,
                            onLongPress = { openInspector(SettingDetailItem.HeadContentLengthGuard, fromLongPress = true) },
                        )
                        SettingsValueRow(
                            item = SettingDetailItem.CustomRealtimeServer,
                            icon = Icons.Rounded.Dns,
                            valuePill = customHostLabel,
                            highlighted = realtimeConfig.isCustomServer,
                            shape = settingsGroupShape(2, 3),
                            onClick = { openInspector(SettingDetailItem.CustomRealtimeServer, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.CustomRealtimeServer, fromLongPress = true) },
                        )
                    }

                    // Local transit dataset & synchronization section.
                    ExpressiveSettingGroup(title = "Datos del sistema") {
                        SettingsActionRow(
                            title = SettingDetailItem.TransitCacheStatus.title,
                            subtitle = cacheSubtitle,
                            icon = Icons.Rounded.CloudDone,
                            shape = settingsGroupShape(0, 3),
                            busy = isSyncing,
                            onClick = {
                                if (!isAnySyncing) {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    mapVM.checkTransitUpdates()
                                }
                            },
                            onLongPress = { openInspector(SettingDetailItem.TransitCacheStatus, fromLongPress = true) },
                        )
                        SettingsActionRow(
                            title = SettingDetailItem.GtfsRoutesIndex.title,
                            subtitle = gtfsSubtitle,
                            icon = Icons.Rounded.Route,
                            shape = settingsGroupShape(1, 3),
                            busy = isGtfsSyncing,
                            onClick = { openInspector(SettingDetailItem.GtfsRoutesIndex, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.GtfsRoutesIndex, fromLongPress = true) },
                        )
                        SettingsActionRow(
                            title = SettingDetailItem.ForceTransitRedownload.title,
                            subtitle = "Descarga completa de estaciones, paraderos y rutas",
                            icon = Icons.Rounded.CloudDownload,
                            shape = settingsGroupShape(2, 3),
                            enabled = !isAnySyncing,
                            onClick = { openInspector(SettingDetailItem.ForceTransitRedownload, fromLongPress = false) },
                            onLongPress = { openInspector(SettingDetailItem.ForceTransitRedownload, fromLongPress = true) },
                        )
                    }
                }
            }

            SettingsTopAppBar(
                title = "Configuración",
                onBackClick = { navigator.pop() },
                onInfoClick = { showCreditsSheet = true },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 680.dp)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }

        SettingDetailOverlay(
            item = inspectedItem,
            mapSettings = mapSettings,
            realtimeConfig = realtimeConfig,
            cacheSummary = cacheSummary,
            syncState = syncState,
            gtfsSyncInfo = gtfsSyncInfo,
            onDismiss = { inspectedItem = null },
            onUpdateMapSettings = mapVM::updateMapVisualSettings,
            onResetMapSettings = mapVM::resetMapVisualSettings,
            onSetDataSaverMode = mapVM::setDataSaverMode,
            onSetHeadGuard = mapVM::setHeadContentLengthGuard,
            onSaveCustomServer = mapVM::updateCustomRealtimeServer,
            onResetOfficialServer = mapVM::resetRealtimeServerToOfficial,
            onCheckUpdates = mapVM::checkTransitUpdates,
            onForceRedownload = mapVM::forceRefresh,
            onForceGtfsSync = mapVM::retryGtfsSync,
            onClearGtfsCache = mapVM::clearGtfsCache,
            onDismissProgressChanged = { detailDismissProgress = it },
        )

        CreditsBottomSheet(
            visible = showCreditsSheet,
            onDismissRequest = { showCreditsSheet = false },
            onDismissProgressChanged = { creditsDismissProgress = it },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsSwitchRow(
    item: SettingDetailItem,
    icon: ImageVector,
    checked: Boolean,
    shape: RoundedCornerShape,
    onToggle: (Boolean) -> Unit,
    onLongPress: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    InteractiveSettingSurface(
        title = item.title,
        subtitle = item.description,
        icon = icon,
        active = checked,
        shape = shape,
        onClick = {
            haptic.performHapticFeedback(
                if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
            )
            onToggle(!checked)
        },
        onLongPress = onLongPress,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = { next ->
                    haptic.performHapticFeedback(
                        if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                    )
                    onToggle(next)
                },
            )
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsValueRow(
    item: SettingDetailItem,
    icon: ImageVector,
    valuePill: String,
    shape: RoundedCornerShape,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    InteractiveSettingSurface(
        title = item.title,
        subtitle = item.description,
        icon = icon,
        active = highlighted,
        shape = shape,
        onClick = onClick,
        onLongPress = onLongPress,
        trailing = {
            Surface(
                shape = CircleShape,
                color = if (highlighted) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = valuePill,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (highlighted) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 112.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    shape: RoundedCornerShape,
    enabled: Boolean = true,
    busy: Boolean = false,
    accentError: Boolean = false,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    InteractiveSettingSurface(
        title = title,
        subtitle = subtitle,
        icon = icon,
        active = false,
        enabled = enabled,
        accentError = accentError,
        shape = shape,
        onClick = onClick,
        onLongPress = onLongPress,
        trailing = if (busy) {
            {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            null
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InteractiveSettingSurface(
    title: String,
    subtitle: String,
    icon: ImageVector,
    active: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    enabled: Boolean = true,
    accentError: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val colorScheme       = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.985f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "settingRowScale",
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled    -> colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
            accentError -> colorScheme.errorContainer.copy(alpha = 0.45f)
            active      -> colorScheme.secondaryContainer.copy(alpha = 0.42f)
            else        -> colorScheme.surfaceContainerLow
        },
        label = "settingRowBg",
    )
    val badgeBg by animateColorAsState(
        targetValue = when {
            !enabled    -> colorScheme.surfaceContainerHigh
            accentError -> colorScheme.errorContainer
            active      -> colorScheme.primaryContainer
            else        -> colorScheme.surfaceContainerHighest
        },
        label = "settingBadgeBg",
    )
    val badgeFg by animateColorAsState(
        targetValue = when {
            !enabled    -> colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            accentError -> colorScheme.onErrorContainer
            active      -> colorScheme.onPrimaryContainer
            else        -> colorScheme.onSurfaceVariant
        },
        label = "settingBadgeFg",
    )

    Surface(
        shape = shape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                onClick = onClick,
                onLongClick = onLongPress,
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .defaultMinSize(minHeight = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(badgeBg),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (accentError) {
                        colorScheme.onErrorContainer
                    } else if (enabled) {
                        colorScheme.onSurface
                    } else {
                        colorScheme.onSurface.copy(alpha = 0.5f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
}

private fun settingsGroupShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(SettingsOuterCorner)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = SettingsOuterCorner,
            topEnd = SettingsOuterCorner,
            bottomStart = SettingsInnerCorner,
            bottomEnd = SettingsInnerCorner,
        )
        count - 1 -> RoundedCornerShape(
            topStart = SettingsInnerCorner,
            topEnd = SettingsInnerCorner,
            bottomStart = SettingsOuterCorner,
            bottomEnd = SettingsOuterCorner,
        )
        else -> RoundedCornerShape(SettingsInnerCorner)
    }
}
