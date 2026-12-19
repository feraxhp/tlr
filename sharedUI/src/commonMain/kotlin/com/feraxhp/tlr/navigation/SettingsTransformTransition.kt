package com.feraxhp.tlr.navigation

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventTransitionState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay

import com.feraxhp.navigation.LocalNavigator


private const val SETTINGS_ENTER_MS       = 420
private const val SETTINGS_POP_MS         = 360
private const val SETTINGS_PREDICTIVE_MS  = 380
private const val THEME_SLIDE_ENTER_MS    = 340
private const val THEME_SLIDE_POP_MS      = 320
private const val THEME_SLIDE_PREDICT_MS  = 340

/**
 * Navigation 3 transition metadata for [Screens.Settings]: keeps Home softly receding
 * underneath while [SettingsTransformContainer] morphs the circular floating gear button
 * into the full Settings screen (and reverses cleanly on pop or Predictive Back).
 */
fun settingsTransformTransitionMetadata(): Map<String, Any> {
    val enterTransform = ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = scaleOut(
            animationSpec = tween(durationMillis = SETTINGS_ENTER_MS, easing = FastOutSlowInEasing),
            targetScale = 0.95f,
        ) + fadeOut(
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        ),
        targetContentZIndex = 1f,
    )

    val popTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = SETTINGS_POP_MS, easing = FastOutSlowInEasing),
            initialScale = 0.95f,
        ) + fadeIn(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(
                durationMillis = 60,
                delayMillis = SETTINGS_POP_MS - 60,
                easing = FastOutLinearInEasing,
            ),
        ),
        targetContentZIndex = -1f,
    )

    val predictivePopTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = SETTINGS_PREDICTIVE_MS, easing = LinearEasing),
            initialScale = 0.95f,
        ) + fadeIn(
            animationSpec = tween(durationMillis = SETTINGS_PREDICTIVE_MS, easing = LinearEasing),
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(
                durationMillis = 60,
                delayMillis = SETTINGS_PREDICTIVE_MS - 60,
                easing = LinearEasing,
            ),
        ),
        targetContentZIndex = -1f,
    )

    return NavDisplay.transitionSpec { enterTransform } +
        NavDisplay.popTransitionSpec { popTransform } +
        NavDisplay.predictivePopTransitionSpec { predictivePopTransform }
}

/**
 * Navigation 3 transition metadata for [Screens.ThemeSettings]: slides smoothly in from
 * the right and exits back to the right, with real-time Predictive Back support.
 */
fun themeSettingsSlideTransitionMetadata(): Map<String, Any> {
    val enterTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_ENTER_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { it },
        ) + fadeIn(
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        ),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_ENTER_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { (-it * 0.24f).toInt() },
        ) + fadeOut(
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            targetAlpha = 0.76f,
        ),
        targetContentZIndex = 1f,
    )

    val popTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_POP_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { (-it * 0.24f).toInt() },
        ) + fadeIn(
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            initialAlpha = 0.76f,
        ),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_POP_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { it },
        ) + fadeOut(
            animationSpec = tween(durationMillis = 180, delayMillis = 110, easing = FastOutLinearInEasing),
        ),
        targetContentZIndex = -1f,
    )

    val predictivePopTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
            initialOffsetX = { (-it * 0.24f).toInt() },
        ) + fadeIn(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
            initialAlpha = 0.76f,
        ),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
            targetOffsetX = { it },
        ),
        targetContentZIndex = -1f,
    )

    return NavDisplay.transitionSpec { enterTransform } +
        NavDisplay.popTransitionSpec { popTransform } +
        NavDisplay.predictivePopTransitionSpec { predictivePopTransform }
}

/**
 * Container-transform wrapper that morphs the circular gear action button from
 * [FloatingNavBar] directly into the full-screen Settings surface and back.
 *
 * Only collapses when [navKey] is actually popped off the back stack (not when pushing
 * child destinations like [Screens.ThemeSettings] on top), and skips clipping completely
 * once settled at full screen.
 */
@Composable
fun SettingsTransformContainer(
    navKey: NavKey,
    originCenter: Offset,
    originSizePx: Float,
    content: @Composable () -> Unit,
) {
    val backStack       = LocalNavigator.current
    val lifecycleOwner  = LocalLifecycleOwner.current
    val lifecycleState  by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
    val transitionState by dispatcherOwner
        ?.navigationEventDispatcher
        ?.transitionState
        ?.collectAsState(initial = NavigationEventTransitionState.Idle)
        ?: remember { mutableStateOf(NavigationEventTransitionState.Idle) }

    val colorScheme   = MaterialTheme.colorScheme
    val buttonBgColor = colorScheme.surfaceContainerHigh
    val screenBgColor = colorScheme.background
    val borderColor   = colorScheme.outlineVariant

    val progress        = remember { Animatable(0f) }
    val isGestureDriven = remember { mutableStateOf(false) }

    // Initial enter transform: circular button expands smoothly to full screen.
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = SETTINGS_ENTER_MS, easing = FastOutSlowInEasing),
        )
    }

    // Standard non-predictive pop: collapse back into the gear button only if removed from stack.
    LaunchedEffect(lifecycleState) {
        if ((lifecycleState == Lifecycle.State.CREATED) && !isGestureDriven.value) {
            val isPoppedFromStack = !backStack.contains(navKey)
            if (isPoppedFromStack) {
                progress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = SETTINGS_POP_MS, easing = FastOutLinearInEasing),
                )
            }
        }
    }

    // Real-time Predictive Back tracking when Settings is the active top destination.
    LaunchedEffect(transitionState) {
        val isTop = backStack.lastOrNull() == navKey
        when (val state = transitionState) {
            is NavigationEventTransitionState.InProgress -> {
                if (!isTop) return@LaunchedEffect
                isGestureDriven.value = true
                val target = (1f - (state.latestEvent.progress * 0.92f)).coerceIn(0.08f, 1f)
                progress.snapTo(target)
            }
            is NavigationEventTransitionState.Idle -> {
                if (!isGestureDriven.value) return@LaunchedEffect
                delay(16.milliseconds)
                val stillInStack = backStack.contains(navKey)
                if (stillInStack) {
                    progress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(stiffness = 440f, dampingRatio = 0.85f),
                    )
                } else {
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing),
                    )
                }
                isGestureDriven.value = false
            }
        }
    }

    val t           = progress.value.coerceIn(0f, 1f)
    val isSettled   = (t >= 0.999f) && !isGestureDriven.value
    val contentAlpha = ((t - 0.14f) / 0.42f).coerceIn(0f, 1f)
    val gearAlpha   = (1f - (t / 0.34f)).coerceIn(0f, 1f)
    val gearSpin    = lerpFloat(0f, 90f, (t / 0.45f).coerceIn(0f, 1f))
    val scrimAlpha  = (1f - (t / 0.48f)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                if (isSettled) {
                    drawContent()
                    return@drawWithContent
                }

                val safeSize  = originSizePx.coerceAtLeast(64.dp.toPx())
                val halfSize  = safeSize * 0.5f
                val safeX     = if (originCenter.x > 0f) originCenter.x else size.width - halfSize - 16.dp.toPx()
                val safeY     = if (originCenter.y > 0f) originCenter.y else size.height - halfSize - 24.dp.toPx()

                val startLeft   = (safeX - halfSize).coerceIn(0f, size.width)
                val startTop    = (safeY - halfSize).coerceIn(0f, size.height)
                val startRight  = (safeX + halfSize).coerceIn(0f, size.width)
                val startBottom = (safeY + halfSize).coerceIn(0f, size.height)

                val left   = lerpFloat(startLeft, 0f, t)
                val top    = lerpFloat(startTop, 0f, t)
                val right  = lerpFloat(startRight, size.width, t)
                val bottom = lerpFloat(startBottom, size.height, t)

                val radiusCurve = (1f - t) * (1f - (t * 0.35f))
                val cornerPx    = (halfSize * radiusCurve).coerceAtLeast(0f)

                val roundRect = RoundRect(
                    left = left,
                    top = top,
                    right = right,
                    bottom = bottom,
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
                val clipPath = Path().apply { addRoundRect(roundRect) }

                clipPath(clipPath) {
                    drawRect(color = lerp(buttonBgColor, screenBgColor, t))
                    this@drawWithContent.drawContent()
                    if (scrimAlpha > 0.01f) {
                        drawRect(color = buttonBgColor.copy(alpha = scrimAlpha * 0.85f))
                    }
                }

                val strokeAlpha = (1f - t) * 0.45f
                if (strokeAlpha > 0.01f) {
                    drawPath(
                        path = clipPath,
                        color = borderColor.copy(alpha = strokeAlpha),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!isSettled) {
                        alpha = contentAlpha
                        val scale = lerpFloat(0.95f, 1f, contentAlpha)
                        scaleX = scale
                        scaleY = scale
                    }
                },
        ) {
            content()
        }

        // Cross-fading rotating gear icon pinned at the morphing origin button center.
        if (gearAlpha > 0.01f) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = colorScheme.onSurface,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        val safeSize = originSizePx.coerceAtLeast(64.dp.toPx())
                        val halfIcon = 12.dp.toPx()
                        val cx = if (originCenter.x > 0f) originCenter.x else safeSize
                        val cy = if (originCenter.y > 0f) originCenter.y else safeSize
                        translationX = cx - halfIcon
                        translationY = cy - halfIcon
                        rotationZ    = gearSpin
                        alpha        = gearAlpha
                        val iconScale = lerpFloat(1f, 1.35f, 1f - gearAlpha)
                        scaleX = iconScale
                        scaleY = iconScale
                    },
            )
        }
    }
}
