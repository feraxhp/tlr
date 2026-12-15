package com.feraxhp.tlr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.feraxhp.ktheme.DynamicTheme
import com.feraxhp.tlr.animations.LocalTransitionManager
import com.feraxhp.tlr.animations.TransitionController
import com.feraxhp.navigation.Navigator
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.navigation.Screens.Home
import com.feraxhp.tlr.navigation.entries.historyEntry
import com.feraxhp.tlr.navigation.entries.homeEntry
import com.feraxhp.tlr.ui.components.NfcCard
import com.feraxhp.tlr.ui.components.transfer.NoTransferCard
import com.feraxhp.tlr.ui.components.transfer.TransferChip
import com.feraxhp.tlr.viewModel.LocalReadVM
import com.feraxhp.tlr.viewModel.ReadVM
import java.util.Map.entry
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

@Preview
@Composable
fun App(readVM: ReadVM? = null) = DynamicTheme {

    if (readVM != null) {
        CompositionLocalProvider(LocalReadVM provides readVM) {
            Navigator(start = Home) {
                homeEntry()
                historyEntry()
                entry<Screens.Error> { Text("Are you lost?") }
            }
        }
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

