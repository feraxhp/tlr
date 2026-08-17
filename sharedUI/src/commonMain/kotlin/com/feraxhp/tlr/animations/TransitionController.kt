package com.feraxhp.tlr.animations

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset

enum class TransitionType { Fade, Circular }

class TransitionController(
    initialType: TransitionType = TransitionType.Fade
) {
    var type by mutableStateOf(initialType)
    var offset by mutableStateOf(Offset.Zero)
}

val LocalTransitionManager = staticCompositionLocalOf { TransitionController() }
