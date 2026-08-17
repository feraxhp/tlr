package com.feraxhp.tlr.navigation.entries

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.EaseInExpo
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import com.feraxhp.tlr.animations.CircularRevealTransition
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.screens.HistoryScreen


fun EntryProviderScope<NavKey>.historyEntry() {
    entry<Screens.History> (
        metadata = NavDisplay.transitionSpec {
            val target = targetState.key as String
            if (target.startsWith("History(origin=Offset")) {
                EnterTransition.None togetherWith fadeOut(tween(
                    1000,
                    easing = EaseInExpo
                ))
            }
            else null
        }
    ) { key ->
        if (key.origin != null) {
            CircularRevealTransition(key.origin) {
                HistoryScreen()
            }
        }
        else HistoryScreen()
    }
}