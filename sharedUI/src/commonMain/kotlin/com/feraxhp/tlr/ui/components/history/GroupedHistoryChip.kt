package com.feraxhp.tlr.ui.components.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.feraxhp.tlr.data.entities.Transaction

const val innerBlockWidth = 4;
const val lineWidth = 1;

@Composable
fun GroupedHistoryChip(
    group: HistoryItem.TripGroup,
    modifier: Modifier = Modifier,
) {
    val items = group.transactions.reversed()
    val lineColor = MaterialTheme.colorScheme.tertiary.copy(alpha = .4f)
    val nodeCenterColor = MaterialTheme.colorScheme.surface
    val containerBg = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.1f)
    val borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.1f)
    val cornerRadius = 16.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(color = containerBg, shape = RoundedCornerShape(cornerRadius))
            .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(cornerRadius))
            .padding(start = 6.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        items.forEachIndexed { index, transaction ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                ,
                verticalAlignment = Alignment.CenterVertically
            ) {
//                Canvas(
//                    modifier = Modifier
//                        .width(innerBlockWidth.dp)
//                        .fillMaxHeight()
//                ) {
//                    val centerX = -.5.dp.toPx()
//                    val centerY = size.height / 2
//                    val strokeWidth = lineWidth.dp.toPx()
//                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
//
//                    // Line above dot (connects from top of row to dot)
//                    if (index > 0) {
//                        drawLine(
//                            color = lineColor,
//                            start = Offset(centerX, 0f),
//                            end = Offset(centerX, centerY - 5.dp.toPx()),
//                            strokeWidth = strokeWidth,
//                            pathEffect = dashEffect,
//                            cap = StrokeCap.Round
//                        )
//                    }
//
//                    // Node dot
//                    drawCircle(
//                        color = lineColor,
//                        radius = 2.dp.toPx(),
//                        center = Offset(centerX, centerY)
//                    )
//                    drawCircle(
//                        color = nodeCenterColor,
//                        radius = 1.dp.toPx(),
//                        center = Offset(centerX, centerY)
//                    )
//
//                    // Line below dot (connects from dot to bottom of row)
//                    if (index < (items.size - 1)) {
//                        drawLine(
//                            color = lineColor,
//                            start = Offset(centerX, centerY + 5.dp.toPx()),
//                            end = Offset(centerX, size.height),
//                            strokeWidth = strokeWidth,
//                            pathEffect = dashEffect,
//                            cap = StrokeCap.Round
//                        )
//                    }
//                }

                Box(modifier = Modifier.weight(1f)) {
                    HistoryChip(transaction)
                }
            }

            if (index < (items.size - 1)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
//                    Canvas(
//                        modifier = Modifier
//                            .width(innerBlockWidth.dp)
//                            .fillMaxHeight()
//                    ) {
//                        val centerX = -.5.dp.toPx()
//                        drawLine(
//                            color = lineColor,
//                            start = Offset(centerX, 0f),
//                            end = Offset(centerX, size.height),
//                            strokeWidth = lineWidth.dp.toPx(),
//                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 6f),
//                            cap = StrokeCap.Round
//                        )
//                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Preview
@Composable
private fun GroupedHistoryChipPreview() {
    val tx1 = Transaction(
        cardNumber = "1010000059875849",
        time = 1772817134000L,
        type = "Bus Travel",
        finalBalance = 49850,
        cost = 3550
    )
    val tx2 = Transaction(
        cardNumber = "1010000059875849",
        time = 1772819234000L,
        type = "Bus Travel",
        finalBalance = 49850,
        cost = 0
    )
    val tx3 = Transaction(
        cardNumber = "1010000059875849",
        time = 1772821334000L,
        type = "Bus Travel",
        finalBalance = 49850,
        cost = 0
    )

    Column(modifier = Modifier.padding(16.dp)) {
        GroupedHistoryChip(HistoryItem.TripGroup(listOf(tx1, tx2, tx3)))
        Spacer(Modifier.height(16.dp))
        GroupedHistoryChip(HistoryItem.TripGroup(listOf(tx1, tx2)))
    }
}
