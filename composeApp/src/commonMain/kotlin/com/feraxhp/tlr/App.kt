package com.feraxhp.tlr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key.Companion.Home
import androidx.compose.ui.unit.dp
import com.feraxhp.ktheme.DynamicTheme
import com.feraxhp.tlr.ui.components.transfer.NoTransferCard
import com.feraxhp.tlr.ui.components.transfer.TransferChip
import com.feraxhp.tlr.ui.screens.Home
import com.feraxhp.tlr.viewModel.ReadVM
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime


@OptIn(ExperimentalMaterial3Api::class, ExperimentalTime::class)
@Preview
@Composable
internal fun App(readVM: ReadVM? = null) = DynamicTheme {
    Surface(modifier = Modifier.fillMaxSize()) {
        if (readVM != null) Home(readVM)
//        Column(Modifier.fillMaxSize()) {
//            Spacer(Modifier.height(48.dp))
//            LazyColumn {
//                item {
//                    NoTransferCard(Modifier.padding(horizontal = 24.dp))
//                }
//
//                item {
//                    val init = remember { Clock.System.now().minus(20.minutes) }
//                    val transfer = remember {
//                        com.feraxhp.tlr.viewModel.Transfer(
//                            start = init,
//                            end = init.plus(125.minutes),
//                            remaining = 1,
//                            max = 2
//                        )
//                    }
//
//                    TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
//                }
//
//                item {
//                    val init = remember { Clock.System.now().minus(50.minutes) }
//                    val transfer = remember {
//                        com.feraxhp.tlr.viewModel.Transfer(
//                            start = init,
//                            end = init.plus(125.minutes),
//                            remaining = 1,
//                            max = 2
//                        )
//                    }
//
//                    TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
//                }
//
//                item {
//                    val init = remember { Clock.System.now().minus(70.minutes) }
//                    val transfer = remember {
//                        com.feraxhp.tlr.viewModel.Transfer(
//                            start = init,
//                            end = init.plus(125.minutes),
//                            remaining = 1,
//                            max = 2
//                        )
//                    }
//
//                    TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
//                }
//
//                item {
//                    val init = remember { Clock.System.now().minus(120.minutes) }
//                    val transfer = remember {
//                        com.feraxhp.tlr.viewModel.Transfer(
//                            start = init,
//                            end = init.plus(125.minutes),
//                            remaining = 1,
//                            max = 2
//                        )
//                    }
//
//                    TransferChip(transfer, modifier = Modifier.padding(horizontal = 24.dp))
//                    Spacer(Modifier.height((3 * 48).dp))
//                }
//            }
//        }
    }
}
