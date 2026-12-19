package com.feraxhp.tlr.navigation.entries

import androidx.compose.ui.geometry.Offset
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

import com.feraxhp.tlr.navigation.settingsTransformTransitionMetadata
import com.feraxhp.tlr.navigation.SettingsTransformContainer
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.screens.SettingsScreen


fun EntryProviderScope<NavKey>.settingsEntry() {
    entry<Screens.Settings>(
        metadata = settingsTransformTransitionMetadata(),
    ) { key ->
        SettingsTransformContainer(
            navKey = key,
            originCenter = Offset(key.originX, key.originY),
            originSizePx = key.originSizePx,
        ) {
            SettingsScreen()
        }
    }
}
