package com.feraxhp.tlr.ui.components.cards

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.tlr.data.entities.Balance
import com.feraxhp.tlr.utils.adjustContrast
import com.feraxhp.tlr.utils.toDistance
import com.feraxhp.tlr.utils.Distance


@Composable
fun ShowBalanceCard(balance: Balance, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboard.current
    val haptic    = LocalHapticFeedback.current
    val scope     = rememberCoroutineScope()
    val isDark    = isSystemInDarkTheme()
    val primary   = MaterialTheme.colorScheme.primaryContainer
    var distance by remember(balance.time) { mutableStateOf(balance.time.toDistance()) }
    var targetBalance by remember { mutableIntStateOf(0) }
    val animatedBalance by animateIntAsState(
        targetValue = targetBalance,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "balance_count_up",
    )
    val colorLabel = remember(key1 = distance, key2 = isDark) {
        when (distance) {
            is Distance.Close   -> Color.Green.adjustContrast(primary)
            is Distance.Medium  -> Color.Cyan.adjustContrast(primary)
            is Distance.Far     -> Color.Yellow.adjustContrast(primary)
            is Distance.VeryFar -> Color.Red.adjustContrast(primary)
        }
    }

    LaunchedEffect(balance.balance) {
        targetBalance = balance.balance
    }

    LaunchedEffect(balance.time) {
        while (true) {
            delay(10 * 60 * 1000L)
            distance = balance.time.toDistance()
        }
    }

    Card(
        modifier = modifier
            .heightIn(min = 290.dp)
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            // Card Icon and Number
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
                modifier = Modifier
                    .padding(bottom = 32.dp)
                    .fillMaxWidth(),
            ) {
                // Card Icon with background
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            scope.launch {
                                clipboard.setClipEntry(
                                    getClipEntry(balance.cardNumber),
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Copiar número de tarjeta",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = balance.cardNumber.pretty(" ", 4),
                    fontSize = MaterialTheme.typography.titleLarge.fontSize * .9,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }

            Text(
                text = "Saldo Actual",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 4.dp),
            )

            Text(
                text = "$ ${animatedBalance.pretty()} COP",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.padding(bottom = 16.dp),
            )

            Text(
                text = distance.string,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 16.dp),
                color = colorLabel,
            )
        }
    }
}

fun Int.pretty(sep: String = ".", dec: Int = 3): String {
    return this.toString().pretty(sep, dec)
}

fun String.pretty(sep: String, dec: Int): String {
    return this.reversed().chunked(dec).joinToString(sep).reversed()
}

internal expect fun getClipEntry(string: String): ClipEntry