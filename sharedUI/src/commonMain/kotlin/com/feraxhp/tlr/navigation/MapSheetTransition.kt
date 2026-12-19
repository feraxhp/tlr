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
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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


private const val ENTER_DURATION_MS      = 400
private const val POP_DURATION_MS        = 360
private const val PREDICTIVE_DURATION_MS = 380
private const val SHEET_CORNER_RADIUS_DP = 28f

/**
 * Navigation 3 transition metadata for [Screens.Map]:
 * - **Enter:** slides smoothly from bottom to top while the underlying Home screen recedes
 *   slightly in depth (`1.0 -> 0.95`).
 * - **Pop & Predictive Back (Option D):** shrinks slightly and tucks downward toward the
 *   floating navigation bar while revealing Home smoothly behind it.
 */
fun mapSheetTransitionMetadata(): Map<String, Any> {
    val enterTransform = ContentTransform(
        targetContentEnter = slideInVertically(
            animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
            initialOffsetY = { it },
        ) + fadeIn(
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        ),
        initialContentExit = scaleOut(
            animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
            targetScale = 0.95f,
        ) + fadeOut(
            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        ),
        targetContentZIndex = 1f,
    )

    val popTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = POP_DURATION_MS, easing = FastOutSlowInEasing),
            initialScale = 0.95f,
        ) + fadeIn(
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        ),
        initialContentExit = slideOutVertically(
            animationSpec = tween(durationMillis = POP_DURATION_MS, easing = FastOutLinearInEasing),
            targetOffsetY = { it },
        ) + scaleOut(
            animationSpec = tween(durationMillis = POP_DURATION_MS, easing = FastOutLinearInEasing),
            targetScale = 0.95f,
            transformOrigin = TransformOrigin(0.5f, 0.85f),
        ) + fadeOut(
            animationSpec = tween(durationMillis = 220, delayMillis = 100, easing = FastOutLinearInEasing),
        ),
        targetContentZIndex = -1f,
    )

    val predictivePopTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = PREDICTIVE_DURATION_MS, easing = LinearEasing),
            initialScale = 0.95f,
        ) + fadeIn(
            animationSpec = tween(durationMillis = PREDICTIVE_DURATION_MS, easing = LinearEasing),
        ),
        initialContentExit = slideOutVertically(
            animationSpec = tween(durationMillis = PREDICTIVE_DURATION_MS, easing = LinearEasing),
            targetOffsetY = { (it * 0.88f).toInt() },
        ) + scaleOut(
            animationSpec = tween(durationMillis = PREDICTIVE_DURATION_MS, easing = LinearEasing),
            targetScale = 0.93f,
            transformOrigin = TransformOrigin(0.5f, 0.88f),
        ) + fadeOut(
            animationSpec = tween(durationMillis = PREDICTIVE_DURATION_MS, easing = LinearEasing),
            targetAlpha = 0.25f,
        ),
        targetContentZIndex = -1f,
    )

    return NavDisplay.transitionSpec { enterTransform } +
        NavDisplay.popTransitionSpec { popTransform } +
        NavDisplay.predictivePopTransitionSpec { predictivePopTransform }
}

/**
 * Wraps the map screen to animate rounded sheet corners during entry, standard pop, and
 * real-time Android Predictive Back gestures.
 *
 * Skips clipping completely once settled at `0.dp` so steady-state map panning pays zero
 * extra offscreen/clipping cost.
 */
@Composable
fun MapSheetTransitionContainer(
    navKey: NavKey,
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

    val cornerProgress  = remember { Animatable(1f) }
    val isGestureDriven = remember { mutableStateOf(false) }

    // Un-round top sheet corners smoothly as the map finishes rising into full screen.
    LaunchedEffect(Unit) {
        cornerProgress.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = ENTER_DURATION_MS, easing = FastOutSlowInEasing),
        )
    }

    // Round corners back out when leaving via the top-left back button (non-predictive pop).
    LaunchedEffect(lifecycleState) {
        if ((lifecycleState == Lifecycle.State.CREATED) && !isGestureDriven.value) {
            cornerProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing),
            )
        }
    }

    // Track real-time Android Predictive Back progress so corners round continuously under the finger.
    LaunchedEffect(transitionState) {
        when (val state = transitionState) {
            is NavigationEventTransitionState.InProgress -> {
                isGestureDriven.value = true
                val target = (state.latestEvent.progress * 1.35f).coerceIn(0f, 1f)
                cornerProgress.snapTo(target)
            }
            is NavigationEventTransitionState.Idle -> {
                if (!isGestureDriven.value) return@LaunchedEffect
                delay(16.milliseconds)
                val isStillOnTop = backStack.lastOrNull() == navKey
                if (isStillOnTop) {
                    cornerProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(stiffness = 460f, dampingRatio = 0.85f),
                    )
                } else {
                    cornerProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing),
                    )
                }
                isGestureDriven.value = false
            }
        }
    }

    val radiusDp = (SHEET_CORNER_RADIUS_DP * cornerProgress.value).dp
    val shouldClip = radiusDp > 0.5.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (shouldClip) {
                    shape = RoundedCornerShape(
                        topStart = radiusDp,
                        topEnd = radiusDp,
                        bottomStart = radiusDp * 0.55f,
                        bottomEnd = radiusDp * 0.55f,
                    )
                    clip = true
                    shadowElevation = (16f * cornerProgress.value) * density
                }
            },
    ) {
        content()
    }
}
