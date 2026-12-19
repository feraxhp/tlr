package com.feraxhp.tlr.ui.components.transfer

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NoTransfer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun NoTransferCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors().copy(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Icon(
            imageVector = Icons.Default.NoTransfer,
            contentDescription = "Sin transferencias",
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 32.dp, bottom = 8.dp)
                .size(48.dp)
        )
        Text(
            text = "No hay transferencias disponibles",
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 8.dp, bottom = 32.dp)
        )
    }
}