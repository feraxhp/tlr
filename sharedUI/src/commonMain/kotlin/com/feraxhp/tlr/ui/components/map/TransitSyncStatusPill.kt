package com.feraxhp.tlr.ui.components.map

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus


private val UPDATED_TOAST_DURATION = 2_200.milliseconds

private enum class SyncBannerMode {
    Hidden,
    Checking,
    Downloading,
    OfflineCached,
    OfflineEmpty,
    Updated,
}

/**
 * Compact top-start status pill surfacing transit dataset synchronization progress and
 * clear offline/cached fallback feedback with one-tap retry.
 */
@Composable
fun TransitSyncStatusPill(
    syncState: TransitSyncState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isOnline: Boolean = true,
) {
    var dismissedOfflineBanner by remember { mutableStateOf(false) }
    var hadDownloadOrError     by remember { mutableStateOf(false) }
    var showUpdatedBriefly     by remember { mutableStateOf(false) }

    LaunchedEffect(isOnline) {
        if (!isOnline) {
            dismissedOfflineBanner = false
        }
    }

    LaunchedEffect(syncState) {
        when (syncState) {
            TransitSyncState.Idle -> Unit
            TransitSyncState.Checking -> {
                dismissedOfflineBanner = false
            }
            TransitSyncState.Downloading -> {
                dismissedOfflineBanner = false
                hadDownloadOrError = true
                showUpdatedBriefly = false
            }
            is TransitSyncState.Error -> {
                hadDownloadOrError = true
                showUpdatedBriefly = false
            }
            TransitSyncState.UpToDate -> {
                dismissedOfflineBanner = false
                if (hadDownloadOrError) {
                    hadDownloadOrError = false
                    showUpdatedBriefly = true
                    delay(UPDATED_TOAST_DURATION)
                    showUpdatedBriefly = false
                }
            }
        }
    }

    val bannerMode = when {
        !isOnline -> when {
            (syncState is TransitSyncState.Error) && !syncState.hasCachedData -> SyncBannerMode.OfflineEmpty
            dismissedOfflineBanner                                            -> SyncBannerMode.Hidden
            else                                                              -> SyncBannerMode.OfflineCached
        }
        syncState is TransitSyncState.Idle        -> SyncBannerMode.Hidden
        syncState is TransitSyncState.Checking    -> SyncBannerMode.Checking
        syncState is TransitSyncState.Downloading -> SyncBannerMode.Downloading
        syncState is TransitSyncState.UpToDate    -> if (showUpdatedBriefly) SyncBannerMode.Updated else SyncBannerMode.Hidden
        syncState is TransitSyncState.Error       -> when {
            !syncState.hasCachedData -> SyncBannerMode.OfflineEmpty
            dismissedOfflineBanner   -> SyncBannerMode.Hidden
            else                     -> SyncBannerMode.OfflineCached
        }
        else -> SyncBannerMode.Hidden
    }

    val haptic = LocalHapticFeedback.current

    AnimatedVisibility(
        visible = bannerMode != SyncBannerMode.Hidden,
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
        AnimatedContent(
            targetState = bannerMode,
            transitionSpec = {
                fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120))
            },
            label = "transit_sync_status_pill",
        ) { mode ->
            SyncBannerSurface(
                mode = mode,
                onRetry = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    onRetry()
                },
                onDismissOffline = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    dismissedOfflineBanner = true
                },
            )
        }
    }
}

@Composable
private fun SyncBannerSurface(
    mode: SyncBannerMode,
    onRetry: () -> Unit,
    onDismissOffline: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = when (mode) {
        SyncBannerMode.OfflineEmpty  -> colorScheme.errorContainer
        SyncBannerMode.OfflineCached -> colorScheme.tertiaryContainer
        SyncBannerMode.Downloading   -> colorScheme.secondaryContainer
        SyncBannerMode.Updated       -> colorScheme.primaryContainer
        SyncBannerMode.Checking,
        SyncBannerMode.Hidden,
        -> colorScheme.surfaceContainerHigh
    }
    val contentColor = when (mode) {
        SyncBannerMode.OfflineEmpty  -> colorScheme.onErrorContainer
        SyncBannerMode.OfflineCached -> colorScheme.onTertiaryContainer
        SyncBannerMode.Downloading   -> colorScheme.onSecondaryContainer
        SyncBannerMode.Updated       -> colorScheme.onPrimaryContainer
        SyncBannerMode.Checking,
        SyncBannerMode.Hidden,
        -> colorScheme.onSurfaceVariant
    }

    val isRetryableOffline = (mode == SyncBannerMode.OfflineEmpty) || (mode == SyncBannerMode.OfflineCached)
    val label = when (mode) {
        SyncBannerMode.Checking      -> "Verificando mapa…"
        SyncBannerMode.Downloading   -> "Actualizando estaciones…"
        SyncBannerMode.OfflineCached -> "Sin conexión · En caché"
        SyncBannerMode.OfflineEmpty  -> "Sin conexión · Reintentar"
        SyncBannerMode.Updated       -> "Mapa actualizado"
        SyncBannerMode.Hidden        -> ""
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp,
        tonalElevation = 2.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .then(
                    if (mode == SyncBannerMode.OfflineEmpty) {
                        Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onRetry)
                    } else {
                        Modifier
                    },
                )
                .padding(
                    start = 12.dp,
                    end = if (mode == SyncBannerMode.OfflineCached) 4.dp else 12.dp,
                    top = 7.dp,
                    bottom = 7.dp,
                ),
        ) {
            when (mode) {
                SyncBannerMode.Checking,
                SyncBannerMode.Downloading,
                -> {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = contentColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
                SyncBannerMode.OfflineCached,
                SyncBannerMode.OfflineEmpty,
                -> {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                SyncBannerMode.Updated -> {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
                SyncBannerMode.Hidden -> Unit
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (isRetryableOffline) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reintentar sincronización",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (mode == SyncBannerMode.OfflineCached) {
                IconButton(
                    onClick = onDismissOffline,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Ocultar aviso sin conexión",
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/**
 * Tier-3 fallback warning pill shown only when both the GitHub Pages GTFS snapshot and the
 * direct ~13 KB TransMilenio partial ZIP check fail while online, alerting the user that route
 * IDs or schedules may be outdated and offering one-tap retry or dismissal.
 */
@Composable
fun GtfsOutdatedWarningPill(
    gtfsSyncStatus: GtfsSyncStatus,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isOnline: Boolean = true,
) {
    var dismissed        by remember { mutableStateOf(false) }
    var retryingFromWarn by remember { mutableStateOf(false) }

    LaunchedEffect(gtfsSyncStatus) {
        when (gtfsSyncStatus) {
            is GtfsSyncStatus.OutdatedWarning -> {
                if (retryingFromWarn) {
                    dismissed = false
                    retryingFromWarn = false
                }
            }
            is GtfsSyncStatus.UpToDate -> {
                dismissed = false
                retryingFromWarn = false
            }
            GtfsSyncStatus.Syncing,
            GtfsSyncStatus.Idle,
            -> Unit
        }
    }

    val isVisible = isOnline && !dismissed && (
        (gtfsSyncStatus is GtfsSyncStatus.OutdatedWarning) ||
            (retryingFromWarn && (gtfsSyncStatus is GtfsSyncStatus.Syncing))
    )

    val haptic       = LocalHapticFeedback.current
    val colorScheme  = MaterialTheme.colorScheme
    val warningRole  = rememberCicloviaColorRole()
    val containerBg  = lerp(
        start = colorScheme.surfaceContainerHigh,
        stop = warningRole.container,
        fraction = 0.34f,
    ).copy(alpha = 0.96f)

    AnimatedVisibility(
        visible = isVisible,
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
        val isSyncing = gtfsSyncStatus is GtfsSyncStatus.Syncing

        Surface(
            shape = CircleShape,
            color = containerBg,
            contentColor = colorScheme.onSurface,
            border = BorderStroke(1.dp, warningRole.color.copy(alpha = 0.48f)),
            shadowElevation = 4.dp,
            tonalElevation = 2.dp,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(
                    start = 12.dp,
                    end = if (isSyncing) 12.dp else 4.dp,
                    top = 6.dp,
                    bottom = 6.dp,
                ),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = warningRole.color,
                        modifier = Modifier.size(14.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = warningRole.color,
                        modifier = Modifier.size(16.dp),
                    )
                }

                Text(
                    text = if (isSyncing) "Actualizando rutas…" else "Rutas posiblemente desactualizadas",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (!isSyncing) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            retryingFromWarn = true
                            onRetry()
                        },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reintentar actualización de rutas",
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            dismissed = true
                        },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Ocultar aviso de rutas desactualizadas",
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
