package com.feraxhp.tlr.navigation.entries

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.feraxhp.navigation.circularEntry
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.screens.HistoryScreen


fun EntryProviderScope<NavKey>.historyEntry() {
    circularEntry<Screens.History>(
        borderColor = { MaterialTheme.colorScheme.primary }, // Optional border ring
        borderWidth = 2.dp
    ) { HistoryScreen() }
}
