package com.feraxhp.tlr.ui.components.navigation

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.ktheme.DynamicTheme


private val BarHeight       = 64.dp
private val PillInnerInset  = 5.dp
private val DetachedGap     = 10.dp
private val TabMinWidth     = 96.dp
private val IconSize        = 22.dp
private val DetachedIcon    = 24.dp
private val ShadowElevation = 6.dp
private val TonalElevation  = 3.dp

enum class FloatingNavTab { Home, Map }

/**
 * Floating pill navigation bar paired with a detached circular settings action.
 *
 * Uses Material Design 3 surface containers so the bar adapts automatically to dynamic
 * light and dark themes, with subtle press spring bounce and tactile haptic feedback.
 */
@Composable
fun FloatingNavBar(
    selectedTab: FloatingNavTab,
    onHomeClick: () -> Unit,
    onMapClick: () -> Unit,
    modifier: Modifier = Modifier,
    settingsBounceKey: Int = 0,
    settingsBounceDelayMs: Int = 340,
    onSettingsClick: (originCenter: Offset, originSizePx: Float) -> Unit = { _, _ -> },
) {
    val colorScheme    = MaterialTheme.colorScheme
    val haptic         = LocalHapticFeedback.current
    val containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    val borderStroke   = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))

    val settingsInteraction = remember { MutableInteractionSource() }
    val settingsPressed     by settingsInteraction.collectIsPressedAsState()
    var settingsCenter      by remember { mutableStateOf(Offset.Zero) }
    var settingsSizePx      by remember { mutableFloatStateOf(0f) }
    val collapseBounceScale = remember { Animatable(1f) }

    // Mirrors the MapTopAppBar search collapse spring so returning from Settings feels like
    // the screen physically dropped and bounced back into the circular gear button.
    LaunchedEffect(settingsBounceKey) {
        if (settingsBounceKey > 0) {
            collapseBounceScale.snapTo(1f)
            if (settingsBounceDelayMs > 0) {
                delay(settingsBounceDelayMs.milliseconds)
            }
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

    val settingsScale by animateFloatAsState(
        targetValue = if (settingsPressed) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "settingsButtonScale",
    )
    val combinedSettingsScale = settingsScale * collapseBounceScale.value

    Row(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(DetachedGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.height(BarHeight),
            shape = CircleShape,
            color = containerColor,
            tonalElevation = TonalElevation,
            shadowElevation = ShadowElevation,
            border = borderStroke,
        ) {
            Row(
                modifier = Modifier.padding(PillInnerInset),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FloatingPillTabItem(
                    label = "Inicio",
                    selectedIcon = Icons.Rounded.Home,
                    unselectedIcon = Icons.Outlined.Home,
                    selected = selectedTab == FloatingNavTab.Home,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onHomeClick()
                    },
                )

                FloatingPillTabItem(
                    label = "Mapa",
                    selectedIcon = Icons.Rounded.Map,
                    unselectedIcon = Icons.Outlined.Map,
                    selected = selectedTab == FloatingNavTab.Map,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onMapClick()
                    },
                )
            }
        }

        Surface(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onSettingsClick(settingsCenter, settingsSizePx)
            },
            interactionSource = settingsInteraction,
            modifier = Modifier
                .size(BarHeight)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInRoot()
                    settingsCenter = bounds.center
                    settingsSizePx = bounds.width
                }
                .graphicsLayer {
                    scaleX = combinedSettingsScale
                    scaleY = combinedSettingsScale
                },
            shape = CircleShape,
            color = containerColor,
            tonalElevation = TonalElevation,
            shadowElevation = ShadowElevation,
            border = borderStroke,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Configuración",
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(DetachedIcon),
                )
            }
        }
    }
}

@Composable
private fun FloatingPillTabItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme       = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val itemScale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tabItemScale",
    )
    val capsuleColor by animateColorAsState(
        targetValue = if (selected) colorScheme.secondaryContainer.copy(alpha = 0.72f) else Color.Transparent,
        label = "tabCapsuleColor",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colorScheme.primary else colorScheme.onSurface,
        label = "tabContentColor",
    )

    Column(
        modifier = Modifier
            .height(BarHeight - (PillInnerInset * 2))
            .widthIn(min = TabMinWidth)
            .graphicsLayer {
                scaleX = itemScale
                scaleY = itemScale
            }
            .clip(CircleShape)
            .background(capsuleColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(IconSize),
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Preview(name = "Floating Nav Bar")
@Composable
private fun FloatingNavBarPreview() {
    DynamicTheme {
        FloatingNavBar(
            selectedTab = FloatingNavTab.Home,
            onHomeClick = {},
            onMapClick = {},
        )
    }
}
