package com.feraxhp.tlr.ui.components.history

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsBusFilled
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.ui.components.cards.pretty
import com.feraxhp.tlr.utils.adjustContrast
import com.feraxhp.tlr.utils.toDistance
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.char
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
@Composable
fun HistoryChip(transaction: Transaction) {
    val color = when (transaction.type) {
        "Bus Travel" -> MaterialTheme.colorScheme.tertiaryContainer
        "Card Reload" -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }

    val backColor = MaterialTheme.colorScheme.surface
    val isDark = isSystemInDarkTheme()

    val onColor = when (transaction.type) {
        "Bus Travel" -> MaterialTheme.colorScheme.onTertiaryContainer
        "Card Reload" -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

    val hourFormat: DateTimeFormat<DateTimeComponents> = remember { DateTimeComponents.Format {
        hour(); char(':'); minute()
    }}

    val dayFormat: DateTimeFormat<DateTimeComponents> = remember { DateTimeComponents.Format {
        year(); char('/'); monthNumber(); char('/'); day(); char(' ');hour(); char(':'); minute()
    }}

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors()
            .copy(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .background(
                        color = color,
                        shape = RoundedCornerShape(50)
                    )
                    .padding(8.dp)
                    .size(24.dp)
                ,
                tint = onColor,
                imageVector = when (transaction.type) {
                    "Bus Travel" -> Icons.Default.DirectionsBusFilled
                    "Card Reload" -> Icons.Default.CreditCard
                    else -> Icons.Default.Error
                },
                contentDescription = transaction.type
            )
            Column(
                Modifier.weight(1f)
            ) {
                Text(
                    text = when (transaction.type) {
                        "Bus Travel" -> "Pasaje"
                        "Card Reload" -> "Recarga"
                        else -> transaction.type
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = transaction.time.toDistance().string + " ⋅ " + Instant.fromEpochMilliseconds(transaction.time).format(hourFormat),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = when (transaction.type) {
                        "Bus Travel" -> "- ${transaction.cost.pretty()}"
                        "Card Reload" -> "+ ${transaction.cost.pretty()}"
                        else -> "? ${transaction.cost.pretty()}"
                    },
                    color = onColor,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = "BAL: ${transaction.finalBalance.pretty()}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.width(16.dp))
        }
    }
}

@Preview
@Composable
private fun __Preview() {
    val transaction = Transaction(
        cardNumber = "1010000059875849",
        time = 1772817134000,
        type = "Bus Travel",
        finalBalance = 49850,
        cost = 3550
    );

    val transaction2 = Transaction(
        cardNumber = "1010000059875849",
        time = 1772759882000,
        type = "Card Reload",
        finalBalance = 60500,
        cost = 50000
    );

    Column {
        HistoryChip(transaction);
        Spacer(Modifier.height(8.dp));
        HistoryChip(transaction2);
    }

}