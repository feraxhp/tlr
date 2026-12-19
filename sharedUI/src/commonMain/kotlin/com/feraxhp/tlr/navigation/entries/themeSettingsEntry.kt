package com.feraxhp.tlr.navigation.entries

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey

import com.feraxhp.ktheme.components.settings.ThemeSettingsScreen
import com.feraxhp.navigation.LocalNavigator
import com.feraxhp.navigation.pop

import com.feraxhp.tlr.navigation.themeSettingsSlideTransitionMetadata
import com.feraxhp.tlr.navigation.Screens


fun EntryProviderScope<NavKey>.themeSettingsEntry() {
    entry<Screens.ThemeSettings>(
        metadata = themeSettingsSlideTransitionMetadata(),
    ) {
        val navigator = LocalNavigator.current
        val haptic    = LocalHapticFeedback.current
        ThemeSettingsScreen(
            onBack = {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                navigator.pop()
            },
        )
    }
}
