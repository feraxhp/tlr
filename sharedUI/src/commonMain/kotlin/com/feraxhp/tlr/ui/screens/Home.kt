package com.feraxhp.tlr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.feraxhp.navigation.LocalNavigator
import com.feraxhp.navigation.push
import com.feraxhp.tlr.navigation.Screens
import com.feraxhp.tlr.ui.components.NfcCard
import com.feraxhp.tlr.ui.components.cards.EmptyCard
import com.feraxhp.tlr.ui.components.cards.ErrorCard
import com.feraxhp.tlr.ui.components.cards.ReadingCard
import com.feraxhp.tlr.ui.components.cards.ShowBalanceCard
import com.feraxhp.tlr.ui.components.transfer.NoTransferCard
import com.feraxhp.tlr.ui.components.transfer.TransferChip
import com.feraxhp.tlr.viewModel.BalanceReadState
import com.feraxhp.tlr.viewModel.LocalReadVM
import com.feraxhp.tlr.viewModel.TransactionReadState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen() {
    val readVM = LocalReadVM.current;
    val navigator = LocalNavigator.current;

    // val transition = LocalTransitionManager.current;
    var historyPosition: Offset? by remember { mutableStateOf(null) }

    val balanceState by readVM.balanceReadState.collectAsStateWithLifecycle()
    val transactionState by readVM.transactionReadState.collectAsStateWithLifecycle()
    val balance by readVM.balance.collectAsStateWithLifecycle()
    val transfer by readVM.transfer.collectAsStateWithLifecycle()
    val nfc by readVM.nfcStatus.collectAsStateWithLifecycle()

    val scroll = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(balance?.type ?: "Bienvenido!!") },
                actions = {
                    IconButton(
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            val localPosition = coordinates.positionInRoot()
                            val size = coordinates.size

                            historyPosition = Offset(
                                x = localPosition.x + (size.width / 2f),
                                y = localPosition.y + (size.height / 2f)
                            )
                        },
                        onClick = {
                            navigator.push(Screens.History(
                                historyPosition?.x ?: 0f,
                                historyPosition?.y ?: 0f,
                            ))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Historial"
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
            )
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = 8.dp)
                .scrollable(scroll, Orientation.Vertical)
        ) {
            AnimatedVisibility(!nfc) {
                NfcCard(Modifier.padding(horizontal = 16.dp), readVM.turnNFCOnCallback)
                Spacer(Modifier.height(8.dp))
            }
            when (balanceState) {
                is BalanceReadState.Idle -> if (balance != null) {
                    ShowBalanceCard(balance!!, Modifier.fillMaxWidth())
                } else {
                    EmptyCard(Modifier.fillMaxWidth())
                }

                is BalanceReadState.Error -> ErrorCard(Modifier.fillMaxWidth())
                is BalanceReadState.Reading -> ReadingCard(
                    progress = try { (balanceState as BalanceReadState.Reading).percentage }
                    catch (_: Exception) { 1f }
                    ,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
            when (transactionState) {
                is TransactionReadState.Idle -> if (transfer != null) {
                    TransferChip(transfer!!, Modifier.padding(16.dp))
                } else {
                    NoTransferCard(modifier = Modifier.padding(16.dp))
                }
                is TransactionReadState.Error -> ErrorCard(Modifier.fillMaxWidth())
                is TransactionReadState.Reading -> ReadingCard(
                    progress = try { (transactionState as TransactionReadState.Reading).percentage }
                               catch (_: Exception) { 1f }
                    ,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(96.dp))
        }
    }
}
