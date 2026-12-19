package com.feraxhp.tlr.navigation.entries

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

import com.feraxhp.tlr.navigation.MapSheetTransitionContainer
import com.feraxhp.tlr.navigation.mapSheetTransitionMetadata
import com.feraxhp.tlr.ui.screens.MapScreen
import com.feraxhp.tlr.navigation.Screens


fun EntryProviderScope<NavKey>.mapEntry() {
    entry<Screens.Map>(
        metadata = mapSheetTransitionMetadata(),
    ) {
        MapSheetTransitionContainer(navKey = Screens.Map) {
            MapScreen()
        }
    }
}
