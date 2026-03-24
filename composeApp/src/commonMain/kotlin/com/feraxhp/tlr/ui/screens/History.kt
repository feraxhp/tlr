package com.feraxhp.tlr.ui.screens


import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBusFilled
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.feraxhp.tlr.animations.LocalTransitionManager
import com.feraxhp.tlr.animations.TransitionType
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.ui.components.history.HistoryChip
import com.feraxhp.tlr.viewModel.BalanceReadState
import com.feraxhp.tlr.viewModel.LocalReadVM

class History() : Screen {
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow;
        val readVM = LocalReadVM.current;

        val transition = LocalTransitionManager.current;


        val cards by readVM.cards().collectAsStateWithLifecycle(initialValue = listOf())
        val balance by readVM.balance.collectAsStateWithLifecycle()
        val state by readVM.balanceReadState.collectAsStateWithLifecycle()

        when (state) {
            is BalanceReadState.Reading -> navigator.pop()
            else -> {}
        }

        var selectedBalance by remember(balance?.cardNumber, cards) {
            mutableIntStateOf(
                when (balance) {
                    null -> 0
                    else -> cards.indexOf(balance?.cardNumber)
                }
            )
        }

        val transactions: State<List<Transaction>>? = if (cards.isNotEmpty() && selectedBalance > -1) {
            readVM.transactions(cards[selectedBalance])
                .collectAsStateWithLifecycle(listOf())
        }
        else { null }

        var filter: String? by remember { mutableStateOf(null) }

        Scaffold(
            topBar = {
                TopAppBar(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    title = { Text("Historial") },
                    navigationIcon = {
                        Icon (
                            imageVector = Icons.AutoMirrored.Default.ArrowBack,
                            contentDescription = "Back to home",
                            modifier = Modifier
                                .clickable(
                                    interactionSource = MutableInteractionSource(),
                                    onClick =  {
                                        transition.type = TransitionType.Fade
                                        navigator.pop()
                                    },
                                    indication = null
                                )
                        )
                        Spacer(Modifier.width(16.dp))
                    },
                    actions = {
                        FilterChip(
                            selected = filter == "Bus Travel",
                            onClick = { filter = if (filter != "Bus Travel" ) "Bus Travel" else null },
                            label = { Text("Pasaje") },
                            leadingIcon = {
                                Icon(
                                    contentDescription = "fitrar pasajes",
                                    imageVector = if ( filter == "Bus Travel" ) Icons.Default.Check else Icons.Default.DirectionsBusFilled,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                        FilterChip(
                            selected = filter == "Card Reload",
                            onClick = { filter = if (filter != "Card Reload" ) "Card Reload" else null },
                            label = { Text("Recarga") },
                            leadingIcon = {
                                Icon(
                                    contentDescription = "filtrar recargas",
                                    imageVector = if ( filter == "Card Reload" ) Icons.Default.Check else Icons.Default.CreditCard,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                    }
                )
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            Column(
                Modifier.padding(innerPadding)
                    .padding(horizontal = 24.dp)
            ) {
                LazyRow {
                    items(
                        count = cards.size,
                        key = { index -> cards[index] }
                    ) { index ->
                        FilterChip(
                            selected = index == selectedBalance,
                            onClick = { selectedBalance = index },
                            label = { Text(cards[index].takeLast(4)) },
                            leadingIcon = {
                                Icon(
                                    contentDescription = "selected ${cards[index]}",
                                    imageVector = if ( index == selectedBalance ) Icons.Default.Check else Icons.Default.CreditCard,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (transactions != null) {
                        val sortedList = transactions.value.reversed()

                        items(
                            count = sortedList.size,
                            key = { index -> sortedList[index].time }
                        ) { index ->
                            if (filter == sortedList[index].type || filter == null) {
                                HistoryChip(sortedList[index])
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
