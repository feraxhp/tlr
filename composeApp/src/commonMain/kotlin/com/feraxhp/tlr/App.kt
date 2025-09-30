package com.feraxhp.tlr

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.feraxhp.ktheme.DynamicTheme
import com.feraxhp.ktheme.LocalThemeSettings
import com.feraxhp.tlr.ui.components.BalanceCard
import com.feraxhp.tlr.viewModel.ReadVM
import com.feraxhp.tlr.viewModel.UiState
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
internal fun App(readVM: ReadVM = viewModel()) = DynamicTheme {
    val dts = LocalThemeSettings.current
    val theme = dts!!.theme.collectAsState()

    val uiState by readVM.uiState.collectAsStateWithLifecycle()
    val totalSteps by readVM.totalSteps.collectAsStateWithLifecycle()

    val scroll = rememberScrollState()
    Scaffold(
        topBar = {
            TopAppBar({Text("Transporte público")})
        },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(top = if (uiState !is UiState.Reading) { 2.dp } else { 0.dp})
                .verticalScroll(scroll)
        ) {


            val animatedProgress by animateFloatAsState(
                targetValue = {
                    try { (uiState as UiState.Reading).percentage }
                    catch (_: Exception) { 1f }
                }(),
                animationSpec = tween(durationMillis = 500, easing = LinearEasing),
                label = "progressAnimation"
            )

            val color by animateColorAsState(
                targetValue = if (uiState is UiState.Reading) { MaterialTheme.colorScheme.primary }
                else { Color.Transparent },
                animationSpec = tween(durationMillis = 500, easing = LinearEasing),
            )

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = color ,
                modifier = Modifier.fillMaxWidth(),
            )


            if (uiState is UiState.ShowBalance) {
                BalanceCard(
                    (uiState as UiState.ShowBalance).copy().balance,
                    Modifier.padding(horizontal = 24.dp)
                        .fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
            }

            if (uiState is UiState.Idle) {
                val balance = (uiState as UiState.Idle).copy().balance

                balance?.let {
                    BalanceCard(
                        it,
                        Modifier.padding(horizontal = 24.dp)
                            .fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
