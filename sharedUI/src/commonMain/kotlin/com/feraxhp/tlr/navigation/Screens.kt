package com.feraxhp.tlr.navigation

import androidx.compose.ui.geometry.Offset
import androidx.navigation3.runtime.NavKey
import com.feraxhp.tlr.navigation.serializers.OffsetSerializer
import kotlinx.serialization.Serializable


sealed class Screens: NavKey {
    @Serializable
    data object Home: Screens()

    @Serializable
    data class History(
        @Serializable(with = OffsetSerializer::class)
        val origin: Offset? = null): Screens()

    @Serializable
    data object Error: Screens()

}