package com.feraxhp.tlr.navigation

import com.feraxhp.navigation.CircularRevealKey
import androidx.navigation3.runtime.NavKey
import androidx.compose.ui.geometry.Offset
import kotlinx.serialization.Serializable


sealed class Screens: NavKey {
    @Serializable
    data object Home: Screens()

    @Serializable
    data class History(
        val originX: Float,
        val originY: Float
    ) : Screens(), CircularRevealKey {
        override val origin: Offset
            get() = Offset(originX, originY)
    }

    @Serializable
    data object Error: Screens()
}