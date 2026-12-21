package com.feraxhp.tlr.ui.components.settings

import kotlin.math.roundToInt

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.realtime.OFFICIAL_GTFS_RT_BASE_URL
import com.feraxhp.tlr.transit.realtime.TransitRealtimeConfig
import com.feraxhp.tlr.map.style.MapVisualSettings
import com.feraxhp.tlr.viewModel.TransitCacheSummary
import com.feraxhp.tlr.transit.sync.GtfsSyncInfo
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.TransitSyncState


/**
 * Blurred-backdrop context menu opened on long-press of any setting (and on tap for
 * slider/URL settings).
 *
 * Strictly ordered from top to bottom as requested:
 * 1. Live preview tailored to the setting.
 * 2. Setting title and concise Spanish description.
 * 3. Interactive control (switch, slider with haptic steps, URL editor, or action button).
 */
@Composable
fun SettingDetailOverlay(
    item: SettingDetailItem?,
    mapSettings: MapVisualSettings,
    realtimeConfig: TransitRealtimeConfig,
    cacheSummary: TransitCacheSummary,
    syncState: TransitSyncState,
    gtfsSyncInfo: GtfsSyncInfo,
    onDismiss: () -> Unit,
    onUpdateMapSettings: ((MapVisualSettings) -> MapVisualSettings) -> Unit,
    onResetMapSettings: () -> Unit,
    onSetDataSaverMode: (Boolean) -> Unit,
    onSetHeadGuard: (Boolean) -> Unit,
    onSaveCustomServer: (baseUrl: String?, supportsRouteFiltering: Boolean) -> Unit,
    onResetOfficialServer: () -> Unit,
    onCheckUpdates: () -> Unit,
    onForceRedownload: () -> Unit,
    onForceGtfsSync: () -> Unit,
    onClearGtfsCache: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissProgressChanged: (Float) -> Unit = {},
) {
    val backEventState  = rememberNavigationEventState(NavigationEventInfo.None)
    val gestureProgress = remember { Animatable(0f) }

    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = item != null,
        onBackCompleted = onDismiss,
    )

    LaunchedEffect(item) {
        if (item != null) {
            gestureProgress.snapTo(0f)
            onDismissProgressChanged(0f)
        } else {
            onDismissProgressChanged(0f)
        }
    }

    // Drive smooth card shrink and scrim/blur fade directly from Android Predictive Back.
    LaunchedEffect(backEventState.transitionState, item) {
        when (val state = backEventState.transitionState) {
            is NavigationEventTransitionState.InProgress -> {
                if (item != null) {
                    val p = state.latestEvent.progress.coerceIn(0f, 1f)
                    gestureProgress.snapTo(p)
                    onDismissProgressChanged(p)
                }
            }
            is NavigationEventTransitionState.Idle -> {
                if ((item != null) && (gestureProgress.value > 0f)) {
                    gestureProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.80f,
                            stiffness = 480f,
                        ),
                    ) {
                        onDismissProgressChanged(value)
                    }
                }
            }
        }
    }

    // Retain the last inspected item briefly so the scale/fade exit animation renders cleanly.
    var lastItem by remember { mutableStateOf(item) }
    if (item != null) {
        lastItem = item
    }

    val p          = gestureProgress.value.coerceIn(0f, 1f)
    val scrimAlpha = (0.36f * (1f - p)).coerceIn(0f, 0.36f)

    AnimatedVisibility(
        visible = item != null,
        enter = fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = fadeOut(animationSpec = tween(durationMillis = 150)),
        modifier = modifier.fillMaxSize(),
    ) {
        val active = lastItem ?: return@AnimatedVisibility
        val haptic = LocalHapticFeedback.current

        var draftUrl by remember(active, realtimeConfig.normalizedBaseUrl) {
            mutableStateOf(if (realtimeConfig.isCustomServer) realtimeConfig.normalizedBaseUrl else "")
        }
        var draftFiltering by remember(active, realtimeConfig.supportsRouteFiltering) {
            mutableStateOf(if (realtimeConfig.isCustomServer) realtimeConfig.supportsRouteFiltering else true)
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismiss()
                    },
                )
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            AnimatedVisibility(
                visible = item != null,
                enter = scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = 460f,
                    ),
                ) + fadeIn(animationSpec = tween(durationMillis = 160)),
                exit = scaleOut(
                    targetScale = 0.92f,
                    animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                ) + fadeOut(animationSpec = tween(durationMillis = 120)),
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        val scale = lerpFloat(1f, 0.87f, p)
                        scaleX = scale
                        scaleY = scale
                        alpha  = lerpFloat(1f, 0.72f, p)
                    },
                ) {
                    SettingDetailCard(
                        item = active,
                        mapSettings = mapSettings,
                        realtimeConfig = realtimeConfig,
                        cacheSummary = cacheSummary,
                        syncState = syncState,
                        gtfsSyncInfo = gtfsSyncInfo,
                        draftUrl = draftUrl,
                        draftFiltering = draftFiltering,
                        onDraftUrlChange = { draftUrl = it },
                        onDraftFilteringChange = { draftFiltering = it },
                        onDismiss = onDismiss,
                        onUpdateMapSettings = onUpdateMapSettings,
                        onResetMapSettings = {
                            onResetMapSettings()
                            onDismiss()
                        },
                        onSetDataSaverMode = onSetDataSaverMode,
                        onSetHeadGuard = onSetHeadGuard,
                        onSaveCustomServer = {
                            val cleaned = draftUrl.trim().trimEnd('/').takeIf { it.isNotEmpty() }
                            onSaveCustomServer(cleaned, draftFiltering)
                            onDismiss()
                        },
                        onResetOfficialServer = {
                            draftUrl = ""
                            draftFiltering = false
                            onResetOfficialServer()
                            onDismiss()
                        },
                        onCheckUpdates = {
                            onCheckUpdates()
                            onDismiss()
                        },
                        onForceRedownload = {
                            onForceRedownload()
                            onDismiss()
                        },
                        onForceGtfsSync = onForceGtfsSync,
                        onClearGtfsCache = onClearGtfsCache,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingDetailCard(
    item: SettingDetailItem,
    mapSettings: MapVisualSettings,
    realtimeConfig: TransitRealtimeConfig,
    cacheSummary: TransitCacheSummary,
    syncState: TransitSyncState,
    gtfsSyncInfo: GtfsSyncInfo,
    draftUrl: String,
    draftFiltering: Boolean,
    onDraftUrlChange: (String) -> Unit,
    onDraftFilteringChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onUpdateMapSettings: ((MapVisualSettings) -> MapVisualSettings) -> Unit,
    onResetMapSettings: () -> Unit,
    onSetDataSaverMode: (Boolean) -> Unit,
    onSetHeadGuard: (Boolean) -> Unit,
    onSaveCustomServer: () -> Unit,
    onResetOfficialServer: () -> Unit,
    onCheckUpdates: () -> Unit,
    onForceRedownload: () -> Unit,
    onForceGtfsSync: () -> Unit,
    onClearGtfsCache: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .widthIn(max = 400.dp)
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .animateContentSize(animationSpec = spring(stiffness = 440f, dampingRatio = 0.85f)),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(18.dp),
        ) {
            // 1. Live Preview (top).
            when (item) {
                SettingDetailItem.DefaultTrunkLines,
                SettingDetailItem.DefaultSitpZones,
                SettingDetailItem.StationBadges,
                SettingDetailItem.Buildings3d,
                SettingDetailItem.SitpZonesOpacity,
                SettingDetailItem.TrunkLinesOpacity,
                SettingDetailItem.TmStationsMinZoom,
                SettingDetailItem.SitpStopsMinZoom,
                SettingDetailItem.Footprints3dMinZoom,
                SettingDetailItem.ResetMapDefaults -> {
                    MapSettingsLivePreview(
                        item = item,
                        settings = mapSettings,
                    )
                }

                SettingDetailItem.DataSaverMode,
                SettingDetailItem.HeadContentLengthGuard,
                SettingDetailItem.CustomRealtimeServer -> {
                    RealtimeSettingsLivePreview(
                        config = realtimeConfig,
                        draftUrl = if (item == SettingDetailItem.CustomRealtimeServer) draftUrl else null,
                        draftFiltering = if (item == SettingDetailItem.CustomRealtimeServer) draftFiltering else null,
                    )
                }

                SettingDetailItem.TransitCacheStatus,
                SettingDetailItem.ForceTransitRedownload -> {
                    TransitDataLivePreview(
                        summary = cacheSummary,
                        syncState = syncState,
                    )
                }

                SettingDetailItem.GtfsRoutesIndex -> {
                    GtfsRoutesLivePreview(
                        summary = cacheSummary,
                        gtfsSyncInfo = gtfsSyncInfo,
                    )
                }
            }

            // 2. Title + Description (middle).
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.sectionLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.primary,
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onDismiss()
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cerrar",
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 3. Corresponding Interactive Input (bottom).
            when (item) {
                SettingDetailItem.DefaultTrunkLines -> BooleanSettingInputRow(
                    label = "Mostrar troncales al abrir",
                    checked = mapSettings.defaultShowTrunkLines,
                    onCheckedChange = { checked ->
                        onUpdateMapSettings { it.copy(defaultShowTrunkLines = checked) }
                    },
                )

                SettingDetailItem.DefaultSitpZones -> BooleanSettingInputRow(
                    label = "Mostrar zonas SITP al abrir",
                    checked = mapSettings.defaultShowSitpZones,
                    onCheckedChange = { checked ->
                        onUpdateMapSettings { it.copy(defaultShowSitpZones = checked) }
                    },
                )

                SettingDetailItem.StationBadges -> BooleanSettingInputRow(
                    label = "Mostrar insignias en estaciones",
                    checked = mapSettings.showStationBadges,
                    onCheckedChange = { checked ->
                        onUpdateMapSettings { it.copy(showStationBadges = checked) }
                    },
                )

                SettingDetailItem.Buildings3d -> BooleanSettingInputRow(
                    label = "Activar edificios y estaciones 3D",
                    checked = mapSettings.show3dBuildings,
                    onCheckedChange = { checked ->
                        onUpdateMapSettings { it.copy(show3dBuildings = checked) }
                    },
                )

                SettingDetailItem.SitpZonesOpacity -> SliderSettingInput(
                    value = mapSettings.sitpZonesOpacity,
                    valueRange = MapVisualSettings.SITP_ZONES_OPACITY_RANGE,
                    defaultValue = MapVisualSettings().sitpZonesOpacity,
                    valueLabel = formatPercent(mapSettings.sitpZonesOpacity),
                    minLabel = formatPercent(MapVisualSettings.SITP_ZONES_OPACITY_RANGE.start),
                    maxLabel = formatPercent(MapVisualSettings.SITP_ZONES_OPACITY_RANGE.endInclusive),
                    hapticBucketSize = 0.05f,
                    onValueChange = { next ->
                        onUpdateMapSettings { it.copy(sitpZonesOpacity = next) }
                    },
                )

                SettingDetailItem.TrunkLinesOpacity -> SliderSettingInput(
                    value = mapSettings.trunkLinesOpacity,
                    valueRange = MapVisualSettings.TRUNK_LINES_OPACITY_RANGE,
                    defaultValue = MapVisualSettings().trunkLinesOpacity,
                    valueLabel = formatPercent(mapSettings.trunkLinesOpacity),
                    minLabel = formatPercent(MapVisualSettings.TRUNK_LINES_OPACITY_RANGE.start),
                    maxLabel = formatPercent(MapVisualSettings.TRUNK_LINES_OPACITY_RANGE.endInclusive),
                    hapticBucketSize = 0.05f,
                    onValueChange = { next ->
                        onUpdateMapSettings { it.copy(trunkLinesOpacity = next) }
                    },
                )

                SettingDetailItem.TmStationsMinZoom -> SliderSettingInput(
                    value = mapSettings.tmStationsMinZoom,
                    valueRange = MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE,
                    defaultValue = MapVisualSettings().tmStationsMinZoom,
                    valueLabel = formatZoom(mapSettings.tmStationsMinZoom),
                    minLabel = formatZoom(MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE.start),
                    maxLabel = formatZoom(MapVisualSettings.TM_STATIONS_MIN_ZOOM_RANGE.endInclusive),
                    hapticBucketSize = 0.2f,
                    onValueChange = { next ->
                        onUpdateMapSettings { it.copy(tmStationsMinZoom = next) }
                    },
                )

                SettingDetailItem.SitpStopsMinZoom -> SliderSettingInput(
                    value = mapSettings.sitpStopsMinZoom,
                    valueRange = MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE,
                    defaultValue = MapVisualSettings().sitpStopsMinZoom,
                    valueLabel = formatZoom(mapSettings.sitpStopsMinZoom),
                    minLabel = formatZoom(MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE.start),
                    maxLabel = formatZoom(MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE.endInclusive),
                    hapticBucketSize = 0.2f,
                    onValueChange = { next ->
                        onUpdateMapSettings { it.copy(sitpStopsMinZoom = next) }
                    },
                )

                SettingDetailItem.Footprints3dMinZoom -> SliderSettingInput(
                    value = mapSettings.footprints3dMinZoom,
                    valueRange = MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE,
                    defaultValue = MapVisualSettings().footprints3dMinZoom,
                    valueLabel = formatZoom(mapSettings.footprints3dMinZoom),
                    minLabel = formatZoom(MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE.start),
                    maxLabel = formatZoom(MapVisualSettings.FOOTPRINTS_3D_MIN_ZOOM_RANGE.endInclusive),
                    hapticBucketSize = 0.2f,
                    onValueChange = { next ->
                        onUpdateMapSettings { it.copy(footprints3dMinZoom = next) }
                    },
                )

                SettingDetailItem.ResetMapDefaults -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onResetMapSettings()
                        },
                        enabled = !mapSettings.isDefault,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.error,
                            contentColor = colorScheme.onError,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Restablecer")
                    }
                }

                SettingDetailItem.DataSaverMode -> BooleanSettingInputRow(
                    label = "Activar ahorro de datos",
                    checked = realtimeConfig.dataSaverMode,
                    onCheckedChange = onSetDataSaverMode,
                )

                SettingDetailItem.HeadContentLengthGuard -> BooleanSettingInputRow(
                    label = "Usar verificación HEAD",
                    checked = realtimeConfig.useHeadContentLengthGuard,
                    onCheckedChange = onSetHeadGuard,
                )

                SettingDetailItem.CustomRealtimeServer -> CustomServerInput(
                    draftUrl = draftUrl,
                    draftFiltering = draftFiltering,
                    isCustomActive = realtimeConfig.isCustomServer,
                    onDraftUrlChange = onDraftUrlChange,
                    onDraftFilteringChange = onDraftFilteringChange,
                    onSave = onSaveCustomServer,
                    onResetOfficial = onResetOfficialServer,
                )

                SettingDetailItem.TransitCacheStatus -> FilledTonalButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onCheckUpdates()
                    },
                    enabled = (syncState != TransitSyncState.Checking) && (syncState != TransitSyncState.Downloading),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Buscar actualizaciones")
                }

                SettingDetailItem.GtfsRoutesIndex -> {
                    val isGtfsSyncing = gtfsSyncInfo.status is GtfsSyncStatus.Syncing
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onClearGtfsCache()
                            },
                            enabled = gtfsSyncInfo.hasCachedFiles && !isGtfsSyncing,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Limpiar caché")
                        }
                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onForceGtfsSync()
                            },
                            enabled = !isGtfsSyncing,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Forzar")
                        }
                    }
                }

                SettingDetailItem.ForceTransitRedownload -> Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            onForceRedownload()
                        },
                        enabled = (syncState != TransitSyncState.Checking) && (syncState != TransitSyncState.Downloading),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Descargar")
                    }
                }
            }
        }
    }
}

@Composable
private fun BooleanSettingInputRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                haptic.performHapticFeedback(
                    if (!checked) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
                onCheckedChange(!checked)
            }
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                haptic.performHapticFeedback(
                    if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                )
                onCheckedChange(next)
            },
        )
    }
}

@Composable
private fun SliderSettingInput(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    valueLabel: String,
    minLabel: String,
    maxLabel: String,
    hapticBucketSize: Float,
    onValueChange: (Float) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    var lastBucket  by remember { mutableIntStateOf((value / hapticBucketSize).roundToInt()) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.primaryContainer,
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            if (kotlin.math.abs(value - defaultValue) > (hapticBucketSize * 0.25f)) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onValueChange(defaultValue)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Predeterminado")
                }
            }
        }

        Slider(
            value = value,
            onValueChange = { next ->
                val bucket = (next / hapticBucketSize).roundToInt()
                if (bucket != lastBucket) {
                    lastBucket = bucket
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onValueChange(next)
            },
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = minLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
            Text(
                text = maxLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CustomServerInput(
    draftUrl: String,
    draftFiltering: Boolean,
    isCustomActive: Boolean,
    onDraftUrlChange: (String) -> Unit,
    onDraftFilteringChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onResetOfficial: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val trimmed = draftUrl.trim()
    val isValidUrl = trimmed.isEmpty() ||
        trimmed.startsWith("https://") ||
        trimmed.startsWith("http://")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = draftUrl,
            onValueChange = onDraftUrlChange,
            label = { Text("URL del proxy GTFS-RT") },
            placeholder = { Text(OFFICIAL_GTFS_RT_BASE_URL) },
            singleLine = true,
            isError = !isValidUrl,
            supportingText = {
                Text(
                    text = if (isValidUrl) {
                        "Déjalo vacío para usar el servidor oficial de TransMilenio"
                    } else {
                        "La URL debe comenzar con https:// o http://"
                    },
                )
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (isValidUrl) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onSave()
                    }
                },
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Filtrado por ruta (?routes=)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Actívalo si tu proxy filtra vehículos por ruta",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = draftFiltering,
                enabled = trimmed.isNotEmpty(),
                onCheckedChange = { next ->
                    haptic.performHapticFeedback(
                        if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                    )
                    onDraftFilteringChange(next)
                },
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isCustomActive || trimmed.isNotEmpty()) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onResetOfficial()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Usar oficial")
                }
            }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onSave()
                },
                enabled = isValidUrl,
                modifier = Modifier.weight(1f),
            ) {
                Text("Guardar")
            }
        }
    }
}
