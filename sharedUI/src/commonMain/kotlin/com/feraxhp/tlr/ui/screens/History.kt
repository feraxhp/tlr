package com.feraxhp.tlr.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsBusFilled
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.navigation.LocalNavigator
import com.feraxhp.navigation.pop

import com.feraxhp.tlr.ui.components.history.GroupedHistoryChip
import com.feraxhp.tlr.ui.components.history.groupTransactions
import com.feraxhp.tlr.ui.components.history.HistoryChip
import com.feraxhp.tlr.ui.components.history.HistoryItem
import com.feraxhp.tlr.viewModel.BalanceReadState
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.viewModel.LocalReadVM


@Suppress("RememberInComposition")
@Composable
fun HistoryScreen() {
    val navigator = LocalNavigator.current
    val readVM    = LocalReadVM.current
    val haptic    = LocalHapticFeedback.current

    val cards   by readVM.cards().collectAsStateWithLifecycle(initialValue = listOf())
    val balance by readVM.balance.collectAsStateWithLifecycle()
    val state   by readVM.balanceReadState.collectAsStateWithLifecycle()

    when (state) {
        is BalanceReadState.Reading -> navigator.pop()
        else -> {}
    }

    var selectedBalance by remember(balance?.cardNumber, cards) {
        mutableIntStateOf(
            when (balance) {
                null -> 0
                else -> cards.indexOf(balance?.cardNumber)
            },
        )
    }

    val transactions: State<List<Transaction>>? = if (cards.isNotEmpty() && selectedBalance > -1) {
        readVM.transactions(cards[selectedBalance])
            .collectAsStateWithLifecycle(listOf())
    } else {
        null
    }

    var filter: String? by remember { mutableStateOf(null) }

    val rawTransactions = transactions?.value ?: emptyList()
    val groupedItems = remember(rawTransactions) {
        groupTransactions(rawTransactions)
    }

    val filteredList = when (filter) {
        "Bus Travel"  -> groupedItems.filterIsInstance<HistoryItem.TripGroup>()
        "Card Reload" -> groupedItems.filterIsInstance<HistoryItem.Reload>()
        else          -> groupedItems
    }

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(horizontal = 16.dp),
                title = { Text("Historial") },
                navigationIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Default.ArrowBack,
                        contentDescription = "Volver al inicio",
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    navigator.pop()
                                },
                                indication = null,
                            ),
                    )
                    Spacer(Modifier.width(16.dp))
                },
                actions = {
                    FilterChip(
                        selected = filter == "Bus Travel",
                        onClick = {
                            val nextSelected = filter != "Bus Travel"
                            haptic.performHapticFeedback(
                                if (nextSelected) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            filter = if (nextSelected) "Bus Travel" else null
                        },
                        label = { Text("Pasaje") },
                        leadingIcon = {
                            Icon(
                                contentDescription = "Filtrar pasajes",
                                imageVector = if (filter == "Bus Travel") {
                                    Icons.Default.Check
                                } else {
                                    Icons.Default.DirectionsBusFilled
                                },
                                modifier = Modifier.size(12.dp),
                            )
                        },
                    )
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = filter == "Card Reload",
                        onClick = {
                            val nextSelected = filter != "Card Reload"
                            haptic.performHapticFeedback(
                                if (nextSelected) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            filter = if (nextSelected) "Card Reload" else null
                        },
                        label = { Text("Recarga") },
                        leadingIcon = {
                            Icon(
                                contentDescription = "Filtrar recargas",
                                imageVector = if (filter == "Card Reload") {
                                    Icons.Default.Check
                                } else {
                                    Icons.Default.CreditCard
                                },
                                modifier = Modifier.size(12.dp),
                            )
                        },
                    )
                },
            )
        },
        modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            Modifier
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
        ) {
            LazyRow {
                items(
                    count = cards.size,
                    key = { index -> cards[index] },
                ) { index ->
                    FilterChip(
                        selected = index == selectedBalance,
                        onClick = {
                            if (selectedBalance != index) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                selectedBalance = index
                            }
                        },
                        label = { Text(cards[index].takeLast(4)) },
                        leadingIcon = {
                            Icon(
                                contentDescription = "Tarjeta terminada en ${cards[index].takeLast(4)}",
                                imageVector = if (index == selectedBalance) {
                                    Icons.Default.Check
                                } else {
                                    Icons.Default.CreditCard
                                },
                                modifier = Modifier.size(12.dp),
                            )
                        },
                    )
                    Spacer(Modifier.width(4.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    count = filteredList.size,
                    key = { index ->
                        when (val item = filteredList[index]) {
                            is HistoryItem.TripGroup -> "trip_${item.startTime}_${item.transactions.size}"
                            is HistoryItem.Reload    -> "reload_${item.transaction.time}"
                            is HistoryItem.Other     -> "other_${item.transaction.time}"
                        }
                    },
                ) { index ->
                    when (val item = filteredList[index]) {
                        is HistoryItem.TripGroup -> {
                            if (item.transfersCount > 0) {
                                GroupedHistoryChip(item)
                            } else {
                                HistoryChip(item.transactions.first())
                            }
                        }
                        is HistoryItem.Reload -> HistoryChip(item.transaction)
                        is HistoryItem.Other  -> HistoryChip(item.transaction)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
