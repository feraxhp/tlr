package com.feraxhp.tlr.animations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInCirc
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max


@Composable
fun CircularRevealTransition(
    offset: Offset,
    progress: Float?,
    screen: @Composable () -> Unit,
) {
    val progressInternal = remember { Animatable(0f) }
    val color = MaterialTheme.colorScheme.primary

    if (progress == null) {
        LaunchedEffect(screen) {
            progressInternal.snapTo(0f)
            progressInternal.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    800,
                    easing = EaseInCirc
                )
            )
        }
    }

    val realProgress = progress ?: progressInternal.value;

    Box(
        modifier = Modifier
            .fillMaxSize()

            .drawWithContent {
                val maxRadius = hypot(
                    max(offset.x, size.width - offset.x),
                    max(offset.y, size.height - offset.y)
                )
                val currentRadius = maxRadius * realProgress;

                clipPath(Path().apply {
                    addOval(Rect(offset, maxRadius * realProgress))
                }) {
                    this@drawWithContent.drawContent()
                }

                if (realProgress > 0f && realProgress < 1f) {
                    drawCircle(
                        color = color,
                        radius = currentRadius,
                        center = offset,
                        style = Stroke(width = with(density) { 2.dp.toPx() })
                    )
                }
            }
    ) { screen() }
}
