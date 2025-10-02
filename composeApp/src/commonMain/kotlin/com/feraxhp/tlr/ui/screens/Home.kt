package com.feraxhp.tlr.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cafe.adriel.voyager.core.screen.Screen
import com.feraxhp.ktheme.LocalThemeSettings
import com.feraxhp.tlr.data.entities.BalanceResult
import com.feraxhp.tlr.ui.components.Transaction
import com.feraxhp.tlr.ui.components.cards.EmptyCard
import com.feraxhp.tlr.ui.components.cards.ShowBalanceCard
import com.feraxhp.tlr.ui.components.cards.ErrorCard
import com.feraxhp.tlr.ui.components.cards.ReadingCard
import com.feraxhp.tlr.viewModel.ReadVM
import com.feraxhp.tlr.viewModel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(readVM: ReadVM) {
    val dts = LocalThemeSettings.current
    val theme = dts!!.theme.collectAsState()

    val uiState by readVM.uiState.collectAsStateWithLifecycle()
    val init by readVM.init.collectAsStateWithLifecycle()
    val balance by readVM.balance.collectAsStateWithLifecycle()
    val transactionHistory by readVM.transactionHistory.collectAsStateWithLifecycle()

    val scroll = rememberScrollState()
    Scaffold(
        topBar = {
            TopAppBar({
                if (!init) {
                    Text(balance?.type ?: "Bienvenido!!")
                }
            })
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        AnimatedVisibility(visible = init){ LinearProgressIndicator(Modifier.fillMaxWidth()) }

        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = 8.dp)
        ) {
            when (uiState) {
                is UiState.Idle -> if (balance != null) {
                    ShowBalanceCard(balance!!, Modifier.fillMaxWidth())
                } else {
                    if (!init) EmptyCard(Modifier.fillMaxWidth())
                }

                is UiState.Error -> ErrorCard(Modifier.fillMaxWidth())
                is UiState.Reading -> ReadingCard(
                    progress = {
                        try { (uiState as UiState.Reading).percentage }
                        catch (_: Exception) { 1f }
                    }(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Transaction(transactionHistory)
        }
    }
}
