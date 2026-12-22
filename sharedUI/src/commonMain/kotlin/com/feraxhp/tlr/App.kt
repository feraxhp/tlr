package com.feraxhp.tlr

import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Clock

import kotlinx.serialization.json.Json

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey

import com.feraxhp.ktheme.settings.LocalThemeSettingsStrings
import com.feraxhp.navigation.Navigator
import com.feraxhp.navigation.push
import com.feraxhp.ktheme.DynamicTheme

import com.feraxhp.tlr.ui.theme.SpanishThemeSettingsStrings
import com.feraxhp.tlr.ui.components.navigation.FloatingNavBar
import com.feraxhp.tlr.ui.components.navigation.FloatingNavTab
import com.feraxhp.tlr.navigation.entries.themeSettingsEntry
import com.feraxhp.tlr.navigation.entries.settingsEntry
import com.feraxhp.tlr.ui.components.transfer.NoTransferCard
import com.feraxhp.tlr.ui.components.transfer.TransferChip
import com.feraxhp.tlr.navigation.entries.historyEntry
import com.feraxhp.tlr.navigation.entries.homeEntry
import com.feraxhp.tlr.navigation.entries.mapEntry
import com.feraxhp.tlr.ui.components.NfcCard
import com.feraxhp.tlr.navigation.computeSettingsBarPopTimings
import com.feraxhp.tlr.navigation.Screens.Home
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.viewModel.LocalReadVM
import com.feraxhp.tlr.viewModel.LocalMapVM
import com.feraxhp.tlr.viewModel.ReadVM
import com.feraxhp.tlr.viewModel.MapVM


private val BackStackSaver = Saver<NavBackStack<NavKey>, String>(
    save = { stack ->
        Json.encodeToString(stack.filterIsInstance<Screens>())
    },
    restore = { encoded ->
        val screens = runCatching { Json.decodeFromString<List<Screens>>(encoded) }
            .getOrDefault(listOf(Home))
            .ifEmpty { listOf(Home) }
        NavBackStack<NavKey>(*screens.toTypedArray())
    },
)

@Preview
@Composable
fun App(
    readVM: ReadVM? = null,
    mapVM: MapVM? = null,
) = DynamicTheme {
    if (readVM == null || mapVM == null) return@DynamicTheme

    val backStack       = rememberSaveableNavBackStack(Home)
    val currentScreen   = backStack.lastOrNull()
    val showFloatingBar = currentScreen == Home
    val isSettingsFlow  = (currentScreen is Screens.Settings) || (currentScreen == Screens.ThemeSettings)
    val selectedTab     = if (currentScreen == Screens.Map) FloatingNavTab.Map else FloatingNavTab.Home

    var lastNonHomeScreen by remember { mutableStateOf<NavKey?>(null) }
    var settingsBounceKey by remember { mutableIntStateOf(0) }
    if (currentScreen != Home) {
        lastNonHomeScreen = currentScreen
    }
    val isSettingsBarTransition = isSettingsFlow ||
        (lastNonHomeScreen is Screens.Settings) ||
        (lastNonHomeScreen == Screens.ThemeSettings)

    // Fire the gear button collapse bounce whenever Settings returns cleanly to Home.
    LaunchedEffect(currentScreen) {
        if ((currentScreen == Home) &&
            ((lastNonHomeScreen is Screens.Settings) || (lastNonHomeScreen == Screens.ThemeSettings))
        ) {
            settingsBounceKey += 1
        }
    }

    CompositionLocalProvider(
        LocalThemeSettingsStrings provides SpanishThemeSettingsStrings,
        LocalReadVM provides readVM,
        LocalMapVM provides mapVM,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Navigator(backStack = backStack) {
                homeEntry()
                mapEntry()
                historyEntry()
                settingsEntry()
                themeSettingsEntry()
                entry<Screens.Error> { Text("¿Te perdiste?") }
            }

            val settingsBarTimings = remember(showFloatingBar, isSettingsBarTransition) {
                computeSettingsBarPopTimings()
            }

            // Rendered above Navigator so MapScreen rises underneath while the bar fades downward,
            // and softly fades in/out in place as the circular gear button morphs into SettingsScreen.
            AnimatedVisibility(
                visible = showFloatingBar,
                enter = if (isSettingsBarTransition) {
                    fadeIn(
                        animationSpec = tween(
                            durationMillis = 150,
                            delayMillis = settingsBarTimings.fadeInDelayMs,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                } else {
                    slideInVertically(
                        animationSpec = tween(durationMillis = 340, delayMillis = 60, easing = FastOutSlowInEasing),
                        initialOffsetY = { it },
                    ) + fadeIn(
                        animationSpec = tween(durationMillis = 260, delayMillis = 60, easing = FastOutSlowInEasing),
                    )
                },
                exit = if (isSettingsBarTransition) {
                    fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutLinearInEasing))
                } else {
                    slideOutVertically(
                        animationSpec = tween(durationMillis = 300, easing = FastOutLinearInEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(
                        animationSpec = tween(durationMillis = 240, easing = FastOutLinearInEasing),
                    )
                },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val isAnimatingBar = transition.isRunning && !isSettingsBarTransition
                Box(
                    modifier = if (isAnimatingBar) {
                        Modifier
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Black,
                                        0.55f to Color.Black,
                                        1.0f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                    } else {
                        Modifier
                    },
                ) {
                    FloatingNavBar(
                        selectedTab = selectedTab,
                        settingsBounceKey = if (isSettingsBarTransition) settingsBounceKey else 0,
                        settingsBounceDelayMs = settingsBarTimings.bounceDelayMs,
                        onHomeClick = {},
                        onMapClick = {
                            if (backStack.lastOrNull() != Screens.Map) {
                                backStack.push(Screens.Map)
                            }
                        },
                        onSettingsClick = { originCenter, originSizePx ->
                            if (backStack.lastOrNull() !is Screens.Settings) {
                                backStack.push(
                                    Screens.Settings(
                                        originX = originCenter.x,
                                        originY = originCenter.y,
                                        originSizePx = originSizePx,
                                    ),
                                )
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberSaveableNavBackStack(start: Screens): NavBackStack<NavKey> {
    return rememberSaveable(saver = BackStackSaver) {
        NavBackStack<NavKey>(start)
    }
}

@OptIn(ExperimentalTime::class)
@Composable
internal fun Preview() = DynamicTheme {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(48.dp))
        LazyColumn {
            item {
                NfcCard(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                )
            }
            item {
                NoTransferCard(Modifier.padding(horizontal = 24.dp))
            }

            item {
                val init = remember { Clock.System.now().minus(20.minutes) }
                val transfer = remember {
                    com.feraxhp.tlr.viewModel.Transfer(
                        start = init,
                        end = init.plus(125.minutes),
                        remaining = 1,
                        max = 2
                    )
                }

                TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
            }

            item {
                val init = remember { Clock.System.now().minus(50.minutes) }
                val transfer = remember {
                    com.feraxhp.tlr.viewModel.Transfer(
                        start = init,
                        end = init.plus(125.minutes),
                        remaining = 1,
                        max = 2
                    )
                }

                TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
            }

            item {
                val init = remember { Clock.System.now().minus(70.minutes) }
                val transfer = remember {
                    com.feraxhp.tlr.viewModel.Transfer(
                        start = init,
                        end = init.plus(125.minutes),
                        remaining = 1,
                        max = 2
                    )
                }

                TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
            }

            item {
                val init = remember { Clock.System.now().minus(120.minutes) }
                val transfer = remember {
                    com.feraxhp.tlr.viewModel.Transfer(
                        start = init,
                        end = init.plus(125.minutes),
                        remaining = 0,
                        max = 2
                    )
                }

                TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
                Spacer(Modifier.height((3 * 48).dp))
            }
        }
    }
}

