package com.feraxhp.tlr.ui.components.settings

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp


private val TopPillHeight      = 48.dp
private val TopPillGap         = 10.dp
private val TopShadowElevation = 6.dp
private val TopTonalElevation  = 3.dp

/**
 * Floating 3-pill top app bar matching [MapTopAppBar]'s glass pill aesthetic:
 * - Left: circular back button (`<`).
 * - Center: capsule title pill (`Configuración`).
 * - Right: circular info button (`i`) opening the credits & attributions bottom sheet.
 */
@Composable
fun SettingsTopAppBar(
    title: String,
    onBackClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme    = MaterialTheme.colorScheme
    val haptic         = LocalHapticFeedback.current
    val containerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    val borderStroke   = BorderStroke(0.75.dp, colorScheme.outlineVariant.copy(alpha = 0.42f))

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TopPillGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsGlassCircleButton(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = "Volver",
            containerColor = containerColor,
            borderStroke = borderStroke,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onBackClick()
            },
        )

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(TopPillHeight),
            shape = CircleShape,
            color = containerColor,
            tonalElevation = TopTonalElevation,
            shadowElevation = TopShadowElevation,
            border = borderStroke,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        SettingsGlassCircleButton(
            icon = Icons.Outlined.Info,
            contentDescription = "Créditos y atribuciones",
            containerColor = containerColor,
            borderStroke = borderStroke,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onInfoClick()
            },
        )
    }
}

@Composable
private fun SettingsGlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: androidx.compose.ui.graphics.Color,
    borderStroke: BorderStroke,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "settingsTopBarBtnScale",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .size(TopPillHeight)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = CircleShape,
        color = containerColor,
        tonalElevation = TopTonalElevation,
        shadowElevation = TopShadowElevation,
        border = borderStroke,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
