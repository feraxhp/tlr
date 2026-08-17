package com.feraxhp.tlr.navigation.entries

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInExpo
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.feraxhp.tlr.animations.CircularRevealTransition
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.screens.HistoryScreen
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds


fun EntryProviderScope<NavKey>.historyEntry() {
    entry<Screens.History> (
        metadata = NavDisplay.transitionSpec {
            val target = targetState.key as String
            if (target.startsWith("History(origin=Offset")) {
                EnterTransition.None togetherWith fadeOut(tween(
                    1000,
                    easing = EaseInExpo
                ))
            } else null
        } + NavDisplay.predictivePopTransitionSpec {
            val origin = initialState.key as String
            if (origin.startsWith("History(origin=Offset")) {
                EnterTransition.None togetherWith fadeOut(tween(
                    1000,
                    easing = EaseInExpo
                ))
            } else null
        } + NavDisplay.popTransitionSpec {
            val origin = initialState.key as String
            if (origin.startsWith("History(origin=Offset")) {
                EnterTransition.None togetherWith fadeOut(tween(
                    1000,
                    easing = EaseInExpo
                ))
            } else null
        }
    ) { key ->
        // Contains the current swipe Progress for the screen -1 when is the first composition.
        val swipeProgress = remember { Animatable(-1f) }

        val dispatcherOwner = LocalNavigationEventDispatcherOwner.current
        val dispatcher = dispatcherOwner?.navigationEventDispatcher

        val transitionState by dispatcher
                ?.transitionState
                ?.collectAsState(initial = NavigationEventTransitionState.Idle)
                ?: remember { mutableStateOf(NavigationEventTransitionState.Idle) }

        // Observe the built-in lifecycle of the screen inside NavDisplay
        val lifecycleState by LocalLifecycleOwner.current
                                    .lifecycle.currentStateFlow.collectAsState()

        // 1. Handle standard back navigation and screen pushes
        LaunchedEffect(lifecycleState) {
            when (lifecycleState) {
                Lifecycle.State.RESUMED -> {
                    // Reset state if we return to this screen from the backstack
                    if (swipeProgress.value == 0f) {
                        swipeProgress.snapTo(-1f)
                    }
                }
                Lifecycle.State.CREATED -> {
                    // Screen is moving out of focus (standard pop or being covered)
                    // Trigger the exit animation synchronously with NavDisplay's fadeOut
                    if (swipeProgress.value == -1f) {
                        swipeProgress.snapTo(1f)
                        swipeProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                800,
                                easing = EaseOutCubic
                            )
                        )
                    }
                }
                else -> {}
            }
        }

        LaunchedEffect(transitionState) {
            when (transitionState) {
                is NavigationEventTransitionState.InProgress -> {
                    val progress = (transitionState as NavigationEventTransitionState.InProgress).latestEvent.progress
                    swipeProgress.snapTo(1f - progress)
                }
                is NavigationEventTransitionState.Idle -> {
                    if (swipeProgress.value != -1f) {
                        // Wait for the lifecycleState to update
                        delay(35.milliseconds)
                        val isStillActive = lifecycleState == Lifecycle.State.RESUMED

                        if (isStillActive) {
                            // Navigation back cancelled.
                            swipeProgress.animateTo(
                                targetValue = 1f
                            )
                        } else {
                            // Navigation back confirmed
                            swipeProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(600)
                            )
                        }
                    }
                }
            }
        }

        if (key.origin != null) {
            CircularRevealTransition(
                key.origin,
                if (swipeProgress.value == -1f) null
                else swipeProgress.value,
            ) {
                HistoryScreen()
            }
        } else {
            HistoryScreen()
        }
    }
}