package com.feraxhp.tlr.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.feraxhp.tlr.navigation.Screens.*
import com.feraxhp.tlr.navigation.entries.historyEntry
import com.feraxhp.tlr.navigation.entries.homeEntry


val LocalNavigator = staticCompositionLocalOf<NavBackStack<NavKey>> { error("Imposible to get navigator") }

@Composable
fun Navigator() {
    val navigator = rememberNavBackStack(Home)

    CompositionLocalProvider(LocalNavigator provides navigator) {
        NavDisplay(
            backStack = navigator,
            onBack = { navigator.removeLastOrNull() },
            entryProvider = entryProvider {
                homeEntry()
                historyEntry()
                entry<Error> { Text("Are you lost?") }
            },
        )
    }
}

fun NavBackStack<NavKey>.push(screen: NavKey) {
    this.add(screen)
}

fun NavBackStack<NavKey>.pop() {
    if (this.isEmpty()) return
    if (this.size == 1) return
    this.removeLastOrNull()
}
