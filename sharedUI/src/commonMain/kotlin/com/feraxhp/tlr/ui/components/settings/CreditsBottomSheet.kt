package com.feraxhp.tlr.ui.components.settings

import kotlinx.coroutines.launch

import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEventInfo
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Image
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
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

import com.feraxhp.ktheme.components.common.ExpressiveSettingGroup


private const val AUTHOR_GITHUB_AVATAR_URL = "https://github.com/feraxhp.png?size=240"
private const val AUTHOR_GITHUB_URL        = "https://github.com/feraxhp"

private val OuterCorner = 24.dp
private val InnerCorner = 8.dp

private data class CreditAttribution(
    val title: String,
    val subtitle: String,
    val licenseBadge: String,
    val url: String,
    val icon: ImageVector,
)

private val MapCredits = listOf(
    CreditAttribution(
        title = "MapLibre",
        subtitle = "Motor de mapas vectoriales de código abierto utilizado para renderizar la cartografía y las capas interactivas.",
        licenseBadge = "BSD-2",
        url = "https://maplibre.org",
        icon = Icons.Rounded.Map,
    ),
    CreditAttribution(
        title = "OpenStreetMap",
        subtitle = "© OpenStreetMap contributors. Malla vial, parques, cuerpos de agua y etiquetas urbanas colaborativas.",
        licenseBadge = "ODbL",
        url = "https://www.openstreetmap.org/copyright",
        icon = Icons.Rounded.Public,
    ),
    CreditAttribution(
        title = "OpenFreeMap",
        subtitle = "Infraestructura abierta de teselas vectoriales (tiles.openfreemap.org) generadas a partir de OpenStreetMap.",
        licenseBadge = "Abierto",
        url = "https://openfreemap.org",
        icon = Icons.Rounded.Layers,
    ),
)

private val TransitDataCredits = listOf(
    CreditAttribution(
        title = "TransMilenio S.A.",
        subtitle = "Cartografía oficial de estaciones, vagones, troncales, zonas y paraderos SITP, además del feed GTFS y GTFS-Realtime (Datos Abiertos Bogotá).",
        licenseBadge = "CC BY-SA 4.0",
        url = "https://datosabiertos.bogota.gov.co/dataset/especificacion-gtfs-general-transport-feed-specification-sitp",
        icon = Icons.Rounded.DirectionsTransit,
    ),
)

private val SoftwareCredits = listOf(
    CreditAttribution(
        title = "Geist",
        subtitle = "Familia tipográfica de Vercel usada en la interfaz y las etiquetas vectoriales del mapa.",
        licenseBadge = "SIL OFL 1.1",
        url = "https://github.com/vercel/geist-font",
        icon = Icons.Rounded.FontDownload,
    ),
    CreditAttribution(
        title = "Indie Flower",
        subtitle = "Tipografía manuscrita de Kimberly Geswein usada en las tarjetas de saldo.",
        licenseBadge = "SIL OFL 1.1",
        url = "https://fonts.google.com/specimen/Indie+Flower",
        icon = Icons.Rounded.FontDownload,
    ),
    CreditAttribution(
        title = "TLR (TuLlave Reader)",
        subtitle = "Aplicación de código abierto para consultar tarjetas TuLlave y explorar el transporte público de Bogotá.",
        licenseBadge = "GNU GPLv3",
        url = "https://github.com/feraxhp/tlr",
        icon = Icons.Rounded.Code,
    ),
)

/**
 * In-window bottom sheet presenting author attribution (`feraxhp` with GitHub profile
 * photo) first, followed by clickable legal credits for MapLibre, OpenStreetMap,
 * OpenFreeMap, TransMilenio S.A., fonts, and TLR.
 *
 * Uses a real downward slide during Android Predictive Back and drag-to-dismiss gestures,
 * reporting dismissal progress via [onDismissProgressChanged] so the host can smoothly
 * ease its subtle background blur in sync with the gesture.
 */
@Composable
fun CreditsBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissProgressChanged: (Float) -> Unit = {},
) {
    val colorScheme = MaterialTheme.colorScheme
    val haptic      = LocalHapticFeedback.current
    val uriHandler  = LocalUriHandler.current
    val scope       = rememberCoroutineScope()

    val backEventState    = rememberNavigationEventState(NavigationEventInfo.None)
    val gestureFraction   = remember { Animatable(0f) }
    val dragOffsetPx      = remember { Animatable(0f) }
    var sheetHeightPx     by remember { mutableFloatStateOf(0f) }

    NavigationBackHandler(
        state = backEventState,
        isBackEnabled = visible,
        onBackCompleted = {
            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onDismissRequest()
        },
    )

    // Reset offsets whenever the sheet opens fresh.
    LaunchedEffect(visible) {
        if (visible) {
            gestureFraction.snapTo(0f)
            dragOffsetPx.snapTo(0f)
            onDismissProgressChanged(0f)
        } else {
            onDismissProgressChanged(0f)
        }
    }

    // Track real-time Predictive Back progress so the sheet slides straight down under the finger.
    LaunchedEffect(backEventState.transitionState, visible) {
        when (val state = backEventState.transitionState) {
            is NavigationEventTransitionState.InProgress -> {
                if (visible) {
                    val p = state.latestEvent.progress.coerceIn(0f, 1f)
                    gestureFraction.snapTo(p)
                }
            }
            is NavigationEventTransitionState.Idle -> {
                if (visible && (gestureFraction.value > 0f)) {
                    gestureFraction.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = 460f,
                        ),
                    )
                }
            }
        }
    }

    val dragFraction = if (sheetHeightPx > 1f) {
        (dragOffsetPx.value / sheetHeightPx).coerceIn(0f, 1f)
    } else {
        0f
    }
    val combinedDismissFraction = maxOf(gestureFraction.value, dragFraction).coerceIn(0f, 1f)

    LaunchedEffect(visible, combinedDismissFraction) {
        if (visible) {
            onDismissProgressChanged(combinedDismissFraction)
        }
    }

    fun openExternalUrl(url: String) {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        runCatching { uriHandler.openUri(url) }
    }

    val scrimAlpha = (0.34f * (1f - combinedDismissFraction)).coerceIn(0f, 0.34f)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onDismissRequest()
                    },
                ),
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = spring(
                        dampingRatio = 0.88f,
                        stiffness = 420f,
                    ),
                    initialOffsetY = { fullHeight -> fullHeight },
                ),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing),
                    targetOffsetY = { fullHeight -> fullHeight },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .statusBarsPadding()
                    .padding(top = 44.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = colorScheme.surface,
                    tonalElevation = 2.dp,
                    shadowElevation = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { sheetHeightPx = it.height.toFloat() }
                        .graphicsLayer {
                            val predictiveOffset = gestureFraction.value * size.height
                            translationY = maxOf(predictiveOffset, dragOffsetPx.value).coerceAtLeast(0f)
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                    ) {
                        // Draggable handle & header zone for intuitive downward swipe-to-dismiss.
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state = rememberDraggableState { delta ->
                                        scope.launch {
                                            val next = (dragOffsetPx.value + delta).coerceAtLeast(0f)
                                            dragOffsetPx.snapTo(next)
                                        }
                                    },
                                    onDragStopped = { velocity ->
                                        scope.launch {
                                            val threshold = (sheetHeightPx * 0.24f).coerceAtLeast(120f)
                                            if ((dragOffsetPx.value > threshold) || (velocity > 900f)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                                onDismissRequest()
                                            } else {
                                                dragOffsetPx.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.80f,
                                                        stiffness = 480f,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                )
                                .padding(top = 12.dp, bottom = 10.dp)
                                .padding(horizontal = 20.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.onSurfaceVariant.copy(alpha = 0.36f)),
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Créditos y atribuciones",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Toca cualquier tarjeta para abrir su sitio oficial",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onDismissRequest()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cerrar",
                                    )
                                }
                            }
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp)
                                .padding(top = 6.dp, bottom = 24.dp),
                        ) {
                            ExpressiveSettingGroup(title = "Autor y desarrollador") {
                                AuthorCreditCard(
                                    onClick = { openExternalUrl(AUTHOR_GITHUB_URL) },
                                )
                            }

                            ExpressiveSettingGroup(title = "Cartografía y mapa base") {
                                MapCredits.forEachIndexed { index, credit ->
                                    CreditRowCard(
                                        credit = credit,
                                        shape = creditCardShape(index, MapCredits.size),
                                        onClick = { openExternalUrl(credit.url) },
                                    )
                                }
                            }

                            ExpressiveSettingGroup(title = "Datos de transporte") {
                                TransitDataCredits.forEachIndexed { index, credit ->
                                    CreditRowCard(
                                        credit = credit,
                                        shape = creditCardShape(index, TransitDataCredits.size),
                                        onClick = { openExternalUrl(credit.url) },
                                    )
                                }
                            }

                            ExpressiveSettingGroup(title = "Tipografía y licencia") {
                                SoftwareCredits.forEachIndexed { index, credit ->
                                    CreditRowCard(
                                        credit = credit,
                                        shape = creditCardShape(index, SoftwareCredits.size),
                                        onClick = { openExternalUrl(credit.url) },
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
private fun AuthorCreditCard(
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val avatar      = rememberRemoteImageBitmap(AUTHOR_GITHUB_AVATAR_URL)

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OuterCorner),
        color = colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = colorScheme.primaryContainer,
                border = BorderStroke(2.dp, colorScheme.primary.copy(alpha = 0.65f)),
                modifier = Modifier.size(52.dp),
            ) {
                Crossfade(
                    targetState = avatar,
                    animationSpec = tween(durationMillis = 260),
                    label = "authorAvatarFade",
                ) { loadedBitmap ->
                    if (loadedBitmap != null) {
                        Image(
                            bitmap = loadedBitmap,
                            contentDescription = "Foto de perfil de feraxhp en GitHub",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                        )
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Text(
                                text = "F",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "feraxhp",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primary,
                    ) {
                        Text(
                            text = "Creador",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "github.com/feraxhp",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Idea original, diseño y desarrollo de TLR (TuLlave Reader), ktheme y la navegación de la app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CreditRowCard(
    credit: CreditAttribution,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colorScheme.surfaceContainerLow,
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colorScheme.secondaryContainer),
            ) {
                Icon(
                    imageVector = credit.icon,
                    contentDescription = null,
                    tint = colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = credit.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = credit.licenseBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Abrir enlace",
                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = credit.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun creditCardShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(OuterCorner)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = OuterCorner,
            topEnd = OuterCorner,
            bottomStart = InnerCorner,
            bottomEnd = InnerCorner,
        )
        count - 1 -> RoundedCornerShape(
            topStart = InnerCorner,
            topEnd = InnerCorner,
            bottomStart = OuterCorner,
            bottomEnd = OuterCorner,
        )
        else -> RoundedCornerShape(InnerCorner)
    }
}
