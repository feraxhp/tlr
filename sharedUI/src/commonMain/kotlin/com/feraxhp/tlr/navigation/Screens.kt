package com.feraxhp.tlr.navigation

import kotlinx.serialization.Serializable

import androidx.compose.ui.geometry.Offset
import androidx.navigation3.runtime.NavKey
import com.feraxhp.navigation.CircularRevealKey


@Serializable
sealed class Screens : NavKey {
    @Serializable
    data object Home : Screens()

    @Serializable
    data object Map : Screens()

    @Serializable
    data class History(
        val originX: Float,
        val originY: Float,
    ) : Screens(), CircularRevealKey {
        override val origin: Offset
            get() = Offset(originX, originY)
    }

    @Serializable
    data class Settings(
        val originX: Float      = 0f,
        val originY: Float      = 0f,
        val originSizePx: Float = 0f,
    ) : Screens()

    @Serializable
    data object ThemeSettings : Screens()

    @Serializable
    data object Error : Screens()
}