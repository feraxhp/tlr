package com.feraxhp.tlr.navigation

import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEvent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.EnterExitState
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.util.lerp as lerpFloat
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay

import com.feraxhp.navigation.LocalNavigator


private const val SETTINGS_ENTER_MS      = 460
private const val SETTINGS_POP_MS        = 400
private const val SETTINGS_PREDICTIVE_MS = 400
private const val THEME_SLIDE_ENTER_MS   = 340
private const val THEME_SLIDE_POP_MS     = 320
private const val THEME_SLIDE_PREDICT_MS = 340

// Enter curves: bloom as a true circle first, then morph smoothly into full screen.
private val CircleExpandEasing   = CubicBezierEasing(0.22f, 0.0f, 0.0f, 1.0f)
private val CircleMorphEasing    = CubicBezierEasing(0.38f, 0.0f, 0.14f, 1.0f)

// Exit & Predictive Back curves: detach immediately on frame 1 so edge drags feel 1:1.
private val CollapseWidthEasing  = CubicBezierEasing(0.12f, 0.12f, 0.22f, 1.0f)
private val CollapseAspectEasing = CubicBezierEasing(0.10f, 0.15f, 0.20f, 1.0f)
private val CollapseCornerEasing = FastOutSlowInEasing

/**
 * Tracks [NavKey] instances of [Screens.Settings] that have already completed their initial
 * gear-button morph so popping child destinations like [Screens.ThemeSettings] restores
 * Settings at full size instead of replaying the circular button entry animation.
 */
private val settledSettingsKeys = mutableSetOf<NavKey>()

/**
 * Records whether the most recent Settings dismissal was driven by a Predictive Back swipe
 * so the floating navigation bar can fade back in sooner upon gesture commit.
 */
internal var lastSettingsPopWasPredictive: Boolean = false
    private set

private data class MorphGeometry(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val centerX: Float,
    val centerY: Float,
    val cornerRadiusPx: Float,
)

private fun computeCircleToScreenMorph(
    t: Float,
    containerWidth: Float,
    containerHeight: Float,
    originCenter: Offset,
    originDiameterPx: Float,
): MorphGeometry {
    val clampedT    = t.coerceIn(0f, 1f)
    val expandCurve = CircleExpandEasing.transform(clampedT)
    val morphPhase  = ((clampedT - 0.12f) / 0.88f).coerceIn(0f, 1f)
    val morphCurve  = CircleMorphEasing.transform(morphPhase)

    val safeDiameter = originDiameterPx.coerceAtLeast(1f)
    val halfStart    = safeDiameter * 0.5f
    val safeX        = if (originCenter.x > 0f) originCenter.x else (containerWidth - halfStart)
    val safeY        = if (originCenter.y > 0f) originCenter.y else (containerHeight - halfStart)

    // Bloom as a true expanding circle first, then morph smoothly into the full-screen rectangle.
    val currentW = lerpFloat(safeDiameter, containerWidth, expandCurve)
    val circleH  = currentW.coerceAtMost(containerHeight)
    val currentH = lerpFloat(circleH, containerHeight, morphCurve)

    val targetCx = lerpFloat(safeX, containerWidth * 0.5f, expandCurve)
    val targetCy = lerpFloat(safeY, containerHeight * 0.5f, (expandCurve * 0.35f) + (morphCurve * 0.65f))

    val maxLeft = (containerWidth - currentW).coerceAtLeast(0f)
    val maxTop  = (containerHeight - currentH).coerceAtLeast(0f)
    val left    = (targetCx - (currentW * 0.5f)).coerceIn(0f, maxLeft)
    val top     = (targetCy - (currentH * 0.5f)).coerceIn(0f, maxTop)
    val right   = left + currentW
    val bottom  = top + currentH

    // Interpolate corner radius from a true circle (`min(w, h) / 2`) down to `0f` at full screen.
    val fullPillRadius = minOf(currentW, currentH) * 0.5f
    val cornerPx       = (fullPillRadius * (1f - morphCurve)).coerceAtLeast(0f)

    return MorphGeometry(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        centerX = left + (currentW * 0.5f),
        centerY = top + (currentH * 0.5f),
        cornerRadiusPx = cornerPx,
    )
}

private fun computeScreenToCircleMorph(
    p: Float,
    containerWidth: Float,
    containerHeight: Float,
    originCenter: Offset,
    originDiameterPx: Float,
    swipeOffsetX: Float,
): MorphGeometry {
    val clampedP     = p.coerceIn(0f, 1f)
    val safeDiameter = originDiameterPx.coerceAtLeast(1f)
    val halfStart    = safeDiameter * 0.5f
    val safeX        = if (originCenter.x > 0f) originCenter.x else (containerWidth - halfStart)
    val safeY        = if (originCenter.y > 0f) originCenter.y else (containerHeight - halfStart)

    // Detach immediately on light Predictive Back drags, then converge into a true circle.
    val widthCurve  = CollapseWidthEasing.transform(clampedP)
    val aspectCurve = CollapseAspectEasing.transform((clampedP / 0.85f).coerceIn(0f, 1f))

    val currentW = lerpFloat(containerWidth, safeDiameter, widthCurve)
    val circleH  = currentW.coerceAtMost(containerHeight)
    val currentH = lerpFloat(containerHeight, circleH, aspectCurve)

    // Follow swipe direction subtly mid-drag, then land dead-center on the circular gear button.
    val edgeDrift = swipeOffsetX * (clampedP * (1f - clampedP) * 4f)
    val targetCx  = lerpFloat(containerWidth * 0.5f, safeX, widthCurve) + edgeDrift
    val targetCy  = lerpFloat(containerHeight * 0.5f, safeY, aspectCurve)

    val maxLeft = (containerWidth - currentW).coerceAtLeast(0f)
    val maxTop  = (containerHeight - currentH).coerceAtLeast(0f)
    val left    = (targetCx - (currentW * 0.5f)).coerceIn(0f, maxLeft)
    val top     = (targetCy - (currentH * 0.5f)).coerceIn(0f, maxTop)
    val right   = left + currentW
    val bottom  = top + currentH

    // Round rapidly into a floating card, reaching a 100% circle before landing on the gear button.
    val fullCircleRadius = minOf(currentW, currentH) * 0.5f
    val cornerFraction   = CollapseCornerEasing.transform((clampedP / 0.82f).coerceIn(0f, 1f))
    val cornerPx         = (fullCircleRadius * cornerFraction).coerceIn(0f, fullCircleRadius)

    return MorphGeometry(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        centerX = left + (currentW * 0.5f),
        centerY = top + (currentH * 0.5f),
        cornerRadiusPx = cornerPx,
    )
}

/**
 * Navigation 3 transition metadata for [Screens.Settings]: keeps Home softly receding
 * underneath while [SettingsTransformContainer] morphs the circular floating gear button
 * into the full Settings screen and reverses cleanly on pop or Predictive Back.
 */
fun settingsTransformTransitionMetadata(): Map<String, Any> {
    val enterTransform = ContentTransform(
        targetContentEnter = EnterTransition.None,
        initialContentExit = scaleOut(
            animationSpec = tween(durationMillis = SETTINGS_ENTER_MS, easing = FastOutSlowInEasing),
            targetScale = 0.96f,
        ),
        targetContentZIndex = 1f,
    )

    val popTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = SETTINGS_POP_MS, easing = FastOutSlowInEasing),
            initialScale = 0.96f,
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(
                durationMillis = 36,
                delayMillis = SETTINGS_POP_MS - 36,
                easing = FastOutLinearInEasing,
            ),
        ),
        targetContentZIndex = -1f,
    )

    val predictivePopTransform = ContentTransform(
        targetContentEnter = scaleIn(
            animationSpec = tween(durationMillis = SETTINGS_PREDICTIVE_MS, easing = LinearEasing),
            initialScale = 0.96f,
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(
                durationMillis = 36,
                delayMillis = SETTINGS_PREDICTIVE_MS - 36,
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
 * the right as a solid surface and slides cleanly back out to the right on pop and
 * Predictive Back, with subtle horizontal parallax on the underlying Settings screen.
 */
fun themeSettingsSlideTransitionMetadata(): Map<String, Any> {
    val enterTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_ENTER_MS, easing = FastOutSlowInEasing),
        ) { fullWidth -> fullWidth },
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_ENTER_MS, easing = FastOutSlowInEasing),
        ) { fullWidth -> (-fullWidth * 0.25f).toInt() } + fadeOut(
            animationSpec = tween(durationMillis = THEME_SLIDE_ENTER_MS, easing = FastOutSlowInEasing),
            targetAlpha = 0.85f,
        ),
    )

    val popTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_POP_MS, easing = FastOutSlowInEasing),
        ) { fullWidth -> (-fullWidth * 0.25f).toInt() } + fadeIn(
            animationSpec = tween(durationMillis = THEME_SLIDE_POP_MS, easing = FastOutSlowInEasing),
            initialAlpha = 0.85f,
        ),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_POP_MS, easing = FastOutSlowInEasing),
        ) { fullWidth -> fullWidth },
    )

    val predictivePopTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
        ) { fullWidth -> (-fullWidth * 0.25f).toInt() } + fadeIn(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
            initialAlpha = 0.85f,
        ),
        initialContentExit = slideOutHorizontally(
            animationSpec = tween(durationMillis = THEME_SLIDE_PREDICT_MS, easing = LinearEasing),
        ) { fullWidth -> fullWidth },
    )

    return NavDisplay.transitionSpec { enterTransform } +
        NavDisplay.popTransitionSpec { popTransform } +
        NavDisplay.predictivePopTransitionSpec { predictivePopTransform }
}

/**
 * Container-transform wrapper that morphs the circular gear action button from the
 * floating navigation bar directly into the full-screen Settings surface and back.
 *
 * Driven directly by Navigation 3's [LocalNavAnimatedContentScope] transition so standard
 * entry, back-button collapse, and real-time Android Predictive Back (drag, cancel, and
 * commit) stay 100% frame-synchronized with [NavDisplay]'s seekable transition.
 */
@Composable
fun SettingsTransformContainer(
    navKey: NavKey,
    originCenter: Offset,
    originSizePx: Float,
    content: @Composable () -> Unit,
) {
    val backStack       = LocalNavigator.current
    val navTransition   = LocalNavAnimatedContentScope.current.transition
    val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
    val gestureState    by dispatcherOwner
        ?.navigationEventDispatcher
        ?.transitionState
        ?.collectAsState(initial = NavigationEventTransitionState.Idle)
        ?: remember { mutableStateOf(NavigationEventTransitionState.Idle) }

    val colorScheme   = MaterialTheme.colorScheme
    val buttonBgColor = colorScheme.surfaceContainerHigh
    val screenBgColor = colorScheme.background
    val borderColor   = colorScheme.outlineVariant

    val alreadySettled = remember(navKey) { navKey in settledSettingsKeys }
    val hasChildAbove  = backStack.indexOf(navKey).let { idx -> (idx >= 0) && (idx < backStack.lastIndex) }
    var containerSize  by remember { mutableStateOf(IntSize.Zero) }
    val activeEdge     = remember(navKey) { mutableIntStateOf(NavigationEvent.EDGE_NONE) }

    val morphProgress by navTransition.animateFloat(
        transitionSpec = {
            when {
                EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible -> {
                    tween(durationMillis = SETTINGS_ENTER_MS, easing = LinearEasing)
                }
                EnterExitState.Visible isTransitioningTo EnterExitState.PostExit -> {
                    tween(durationMillis = SETTINGS_POP_MS, easing = LinearEasing)
                }
                else -> {
                    tween(durationMillis = SETTINGS_POP_MS, easing = LinearEasing)
                }
            }
        },
        label = "settingsCircleMorph",
    ) { state ->
        when (state) {
            EnterExitState.PreEnter -> if (alreadySettled) 1f else 0f
            EnterExitState.Visible  -> 1f
            EnterExitState.PostExit -> if (hasChildAbove) 1f else 0f
        }
    }

    val isExiting = (navTransition.targetState == EnterExitState.PostExit) && !hasChildAbove
    val t         = morphProgress.coerceIn(0f, 1f)
    val isSettled = (t >= 0.999f) && !isExiting

    // Track swipe edge & gesture provenance for subtle directional pull and bar fade timing.
    val currentGesture = gestureState
    if ((currentGesture is NavigationEventTransitionState.InProgress) && (backStack.lastOrNull() == navKey)) {
        val edge = currentGesture.latestEvent.swipeEdge
        if (edge != NavigationEvent.EDGE_NONE) {
            activeEdge.intValue = edge
        }
        lastSettingsPopWasPredictive = true
    } else if (isSettled) {
        activeEdge.intValue = NavigationEvent.EDGE_NONE
        lastSettingsPopWasPredictive = false
    }

    // Remember settled Settings entries so popping ThemeSettings skips the gear-button morph,
    // and clean up once Settings leaves the back stack.
    LaunchedEffect(navKey, navTransition.currentState, navTransition.targetState, backStack.size) {
        val inStack = backStack.contains(navKey)
        if (!inStack) {
            settledSettingsKeys.remove(navKey)
        } else if (hasChildAbove ||
            ((navTransition.currentState == EnterExitState.Visible) &&
                (navTransition.targetState == EnterExitState.Visible))
        ) {
            settledSettingsKeys.add(navKey)
        }
    }

    val exitP = (1f - t).coerceIn(0f, 1f)

    // Keep Settings completely crisp and vibrant through Predictive Back, crossfading cleanly into the circular button at the end.
    val contentAlpha = if (isExiting) {
        (1f - ((exitP - 0.62f) / 0.26f)).coerceIn(0f, 1f)
    } else {
        ((t - 0.14f) / 0.30f).coerceIn(0f, 1f)
    }

    val gearAlpha = if (isExiting) {
        ((exitP - 0.68f) / 0.24f).coerceIn(0f, 1f)
    } else {
        (1f - (t / 0.30f)).coerceIn(0f, 1f)
    }

    val gearSpin = if (isExiting) {
        lerpFloat(110f, 0f, gearAlpha)
    } else {
        lerpFloat(0f, 110f, (t / 0.40f).coerceIn(0f, 1f))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .drawWithContent {
                if (isSettled) {
                    drawContent()
                    return@drawWithContent
                }

                val safeDiameter = originSizePx.coerceAtLeast(64.dp.toPx())
                val swipeOffsetPx = when (activeEdge.intValue) {
                    NavigationEvent.EDGE_LEFT  -> 24.dp.toPx()
                    NavigationEvent.EDGE_RIGHT -> -24.dp.toPx()
                    else                       -> 0f
                }
                val geom = if (isExiting) {
                    computeScreenToCircleMorph(
                        p = exitP,
                        containerWidth = size.width,
                        containerHeight = size.height,
                        originCenter = originCenter,
                        originDiameterPx = safeDiameter,
                        swipeOffsetX = swipeOffsetPx,
                    )
                } else {
                    computeCircleToScreenMorph(
                        t = t,
                        containerWidth = size.width,
                        containerHeight = size.height,
                        originCenter = originCenter,
                        originDiameterPx = safeDiameter,
                    )
                }

                val roundRect = RoundRect(
                    left = geom.left,
                    top = geom.top,
                    right = geom.right,
                    bottom = geom.bottom,
                    cornerRadius = CornerRadius(geom.cornerRadiusPx, geom.cornerRadiusPx),
                )
                val clipPath = Path().apply { addRoundRect(roundRect) }

                val surfaceBlend = if (isExiting) {
                    1f - CollapseWidthEasing.transform(exitP)
                } else {
                    CircleExpandEasing.transform(t)
                }

                clipPath(clipPath) {
                    drawRect(color = lerp(buttonBgColor, screenBgColor, surfaceBlend))
                    this@drawWithContent.drawContent()
                }

                val strokeAlpha = if (isExiting) {
                    CollapseCornerEasing.transform((exitP / 0.45f).coerceIn(0f, 1f)) * 0.45f
                } else {
                    (1f - CircleMorphEasing.transform(t)) * 0.45f
                }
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
                        val scale = if (isExiting) {
                            lerpFloat(1f, 0.90f, CollapseWidthEasing.transform(exitP))
                        } else {
                            lerpFloat(0.94f, 1f, contentAlpha)
                        }
                        scaleX = scale
                        scaleY = scale
                    }
                },
        ) {
            content()
        }

        // Cross-fading rotating gear icon riding the moving center of the morphing circle.
        if ((gearAlpha > 0.01f) && (containerSize.width > 0) && (containerSize.height > 0)) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = colorScheme.onSurface,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        val safeDiameter = originSizePx.coerceAtLeast(64.dp.toPx())
                        val swipeOffsetPx = when (activeEdge.intValue) {
                            NavigationEvent.EDGE_LEFT  -> 24.dp.toPx()
                            NavigationEvent.EDGE_RIGHT -> -24.dp.toPx()
                            else                       -> 0f
                        }
                        val geom = if (isExiting) {
                            computeScreenToCircleMorph(
                                p = exitP,
                                containerWidth = containerSize.width.toFloat(),
                                containerHeight = containerSize.height.toFloat(),
                                originCenter = originCenter,
                                originDiameterPx = safeDiameter,
                                swipeOffsetX = swipeOffsetPx,
                            )
                        } else {
                            computeCircleToScreenMorph(
                                t = t,
                                containerWidth = containerSize.width.toFloat(),
                                containerHeight = containerSize.height.toFloat(),
                                originCenter = originCenter,
                                originDiameterPx = safeDiameter,
                            )
                        }
                        val halfIcon  = 12.dp.toPx()
                        val iconScale = lerpFloat(1f, 1.32f, 1f - gearAlpha)
                        translationX = geom.centerX - halfIcon
                        translationY = geom.centerY - halfIcon
                        rotationZ    = gearSpin
                        alpha        = gearAlpha
                        scaleX       = iconScale
                        scaleY       = iconScale
                    },
            )
        }
    }
}
