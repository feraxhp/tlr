package com.feraxhp.tlr

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import cafe.adriel.voyager.navigator.Navigator
import com.feraxhp.ktheme.DynamicTheme
import com.feraxhp.tlr.ui.screens.Home
import com.feraxhp.tlr.viewModel.ReadVM
import org.jetbrains.compose.ui.tooling.preview.Preview

@OptIn(ExperimentalMaterial3Api::class)
@Preview
@Composable
internal fun App(readVM: ReadVM = viewModel()) = DynamicTheme {
    Surface(modifier = Modifier.fillMaxSize()) {
        Navigator(
            Home(readVM)
        )
    }
}
