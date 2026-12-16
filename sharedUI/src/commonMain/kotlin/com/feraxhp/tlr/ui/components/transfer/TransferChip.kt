package com.feraxhp.tlr.ui.components.transfer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MultipleStop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.feraxhp.tlr.utils.adjustContrast
import com.feraxhp.tlr.viewModel.Transfer
import kotlinx.coroutines.delay
import kotlinx.datetime.format
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.format.DateTimeFormat
import kotlinx.datetime.format.char
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime


@OptIn(ExperimentalTime::class)
@Composable
fun TransferChip(transfer: Transfer, modifier: Modifier = Modifier) {
    val hourFormat: DateTimeFormat<DateTimeComponents> = remember { DateTimeComponents.Format {
        hour(); char(':'); minute()
    }}

    val dayFormat: DateTimeFormat<DateTimeComponents> = remember { DateTimeComponents.Format {
        year(); char('/'); monthNumber(); char('/'); day(); char(' ');hour(); char(':'); minute()
    }}

    var progression by remember { mutableFloatStateOf(0f) }
    var remaining by remember(transfer) { mutableStateOf(transfer.end - Clock.System.now()) }

    LaunchedEffect(transfer) {
        while (true) {
            val now = Clock.System.now()
            val currentRemaining = transfer.end - now
            remaining = currentRemaining
            progression = currentRemaining.inWholeMinutes.toFloat() / (transfer.end - transfer.start).inWholeMinutes

            if (currentRemaining < Duration.ZERO) break
            delay(1.seconds)
        }
    }

    val backColor = MaterialTheme.colorScheme.surface
    val isDark = isSystemInDarkTheme()

    val primary = remember(key1 = backColor, key2 = progression, key3 = isDark) {
        when {
            progression > 0.7f -> if (isDark) Color(0xff2bb301).adjustContrast(backColor) else Color(0xff2bb301)
            progression > 0.5f -> if (isDark) Color(0xff5ea323).adjustContrast(backColor) else Color(0xff5ea323)
            progression > 0.2f -> if (isDark) Color(0xffd0ec51).adjustContrast(backColor) else Color(0xffbcb300)
            // progression > 0f -> if (isDark) Color.LightGray else Color.DarkGray
            else -> Color.Red.adjustContrast(backColor)
        }
    }

    val label = remember(key1 = progression) {
        when {
            progression > 0.7f -> "Tiempo de sobra"
            progression > 0.5f -> "Aun hay tiempo"
            progression > 0.2f -> "Poco tiempo"
            progression > 0f -> "Casi sin tiempo"
            else -> "Sin tiempo"
        }
    }

//    if (remaining > 0.seconds) {
        Column(modifier = modifier)
        {

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tiempo de transbordo",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.MultipleStop,
                        contentDescription = "Transbordos disponibles"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${transfer.remaining}/${transfer.max}",
                        color = when (transfer.remaining) {
                            2 -> Color.Unspecified
                            0 -> Color.Red.adjustContrast(backColor)
                            else -> if (isDark) Color(0xffd0ec51).adjustContrast(backColor) else Color(0xffbcb300)
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                colors = CardDefaults.cardColors()
                    .copy(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        if (remaining > 0.seconds) {
                            Text(
                                text = "Inicio: ${(transfer.start - 5.hours).format(hourFormat)}"
                            )
                            Text(
                                text = "Fin: ${(transfer.end - 5.hours).format(hourFormat)}"
                            )
                        }
                        else {
                            Text(
                                text = "Finalizó el:"
                            )
                            Text(
                                text = (transfer.end - 5.hours).format(dayFormat),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = if (remaining > 0.seconds)  "${remaining.pretty()} restantes" else "Finalizó",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = { progression.coerceIn(0f, 1f) },
                    color = primary,
                    trackColor = primary.copy(.05f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    modifier = Modifier.align(Alignment.End).padding(end = 16.dp),
                    text = label,
                    color = primary
                )


                Spacer(modifier = Modifier.height(16.dp))
            }
        }
//    } else { NoTransferCard(modifier = modifier) }
}

private fun Duration.pretty(): String {
    val hours = inWholeHours
    val minutes = (inWholeMinutes % 60)

    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        else -> "${minutes}m"
    }
}

