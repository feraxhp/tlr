package com.feraxhp.tlr.animations

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.ScreenTransition
import kotlin.math.hypot
import kotlin.math.max


@Composable
fun CircularRevealTransition(
    screen: Screen,
    offset: Offset,
) {
    val progress = remember { Animatable(0f) }

    LaunchedEffect(screen) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(800)
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val maxRadius = hypot(
                    max(offset.x, size.width - offset.x),
                    max(offset.y, size.height - offset.y)
                )

                clipPath(Path().apply {
                    addOval(Rect(offset, maxRadius * progress.value))
                }) {
                    this@drawWithContent.drawContent()
                }
            }
    ) { screen.Content() }
}
