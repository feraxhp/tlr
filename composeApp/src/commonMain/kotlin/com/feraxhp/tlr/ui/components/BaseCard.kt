package com.feraxhp.tlr.ui.components


import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun BaseCard(modifier: Modifier = Modifier, content: @Composable (ColumnScope.() -> Unit)) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSystemInDarkTheme()) { MaterialTheme.colorScheme.background }
            else { MaterialTheme.colorScheme.surfaceColorAtElevation(7.dp) }
        ),
        elevation = CardDefaults.cardElevation(5.dp),
        shape = RoundedCornerShape(32.dp),
        modifier = modifier,
        content = content
    )
}