package com.feraxhp.tlr.navigation.entries

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.screens.HomeScreen


fun EntryProviderScope<NavKey>.homeEntry() {
    entry<Screens.Home> { HomeScreen() }
}
