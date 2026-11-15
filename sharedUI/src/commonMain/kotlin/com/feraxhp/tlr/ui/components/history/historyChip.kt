package com.feraxhp.tlr.ui.components.history

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.MultipleStop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.feraxhp.tlr.data.entities.Transaction
import com.feraxhp.tlr.ui.components.cards.pretty
import com.feraxhp.tlr.utils.toDistance
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private fun Long.formatHour(): String {
    val timeZone = TimeZone.currentSystemDefault()
    val ldt = Instant.fromEpochMilliseconds(this).toLocalDateTime(timeZone)
    val hour = ldt.hour.toString().padStart(2, '0')
    val minute = ldt.minute.toString().padStart(2, '0')
    return "$hour:$minute"
}

@Composable
fun HistoryChip(transaction: Transaction) {
    val isTransfer = (transaction.type == "Bus Travel") && (transaction.cost == 0)

    val color = when (transaction.type) {
        "Bus Travel" -> MaterialTheme.colorScheme.tertiaryContainer
        "Card Reload" -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }

    val onColor = when (transaction.type) {
        "Bus Travel" -> MaterialTheme.colorScheme.onTertiaryContainer
        "Card Reload" -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }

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
                    "Bus Travel" -> if (isTransfer) Icons.Default.MultipleStop else Icons.Default.DirectionsBusFilled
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
                        "Bus Travel" -> if (isTransfer) "Transbordo" else "Pasaje"
                        "Card Reload" -> "Recarga"
                        else -> transaction.type
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = transaction.time.toDistance().string + " ⋅ " + transaction.time.formatHour(),
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = when (transaction.type) {
                        "Bus Travel" -> if (transaction.cost == 0) "$0" else "- ${transaction.cost.pretty()}"
                        "Card Reload" -> "+ ${transaction.cost.pretty()}"
                        else -> "? ${transaction.cost.pretty()}"
                    },
                    color = if (isTransfer) MaterialTheme.colorScheme.primary else onColor,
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