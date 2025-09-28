package com.feraxhp.tlr.ui.components

//import androidx.compose.foundation.background
//import androidx.compose.foundation.layout.Arrangement
//import androidx.compose.foundation.layout.Box
//import androidx.compose.foundation.layout.Column
//import androidx.compose.foundation.layout.Row
//import androidx.compose.foundation.layout.aspectRatio
//import androidx.compose.foundation.layout.fillMaxHeight
//import androidx.compose.foundation.layout.fillMaxWidth
//import androidx.compose.foundation.layout.height
//import androidx.compose.foundation.layout.heightIn
//import androidx.compose.foundation.layout.padding
//import androidx.compose.foundation.layout.size
//import androidx.compose.foundation.layout.width
//import androidx.compose.foundation.shape.CircleShape
//import androidx.compose.foundation.shape.RoundedCornerShape
//import androidx.compose.material3.Card
//import androidx.compose.material3.CardDefaults
//import androidx.compose.material3.MaterialTheme
//import androidx.compose.material3.Text
//import androidx.compose.runtime.Composable
//import androidx.compose.ui.Alignment
//import androidx.compose.ui.Modifier
//import androidx.compose.ui.draw.clip
//import androidx.compose.ui.graphics.Color
//import androidx.compose.ui.layout.ModifierLocalBeyondBoundsLayout
//import androidx.compose.ui.text.font.FontWeight
//import androidx.compose.ui.unit.dp
//import com.feraxhp.android.tlr.data.Tarifas
//import com.himanshoe.charty.common.ChartColor
//import com.himanshoe.charty.common.LabelConfig
//import com.himanshoe.charty.line.MultiLineChart
//import com.himanshoe.charty.line.config.LineChartColorConfig
//import com.himanshoe.charty.line.config.LineChartConfig
//import com.himanshoe.charty.line.model.LineData
//import com.himanshoe.charty.line.model.MultiLineData
//
//
//@Composable
//fun Graph(tarifas: Tarifas, modifier: Modifier = Modifier) {
//    val years = tarifas.anual.keys.toList()
//
//    val sitpData = years.mapNotNull { year ->
//        val tarifa = tarifas.anual[year]?.sitp?.tarifa?.toFloat()
//        if (tarifa != null) { LineData(tarifa,year) }
//        else { null }
//    }
//
//    val transmilenioData = years.mapNotNull { year ->
//        val tarifa = tarifas.anual[year]?.transmilenio?.tarifa?.toFloat()
//        if (tarifa != null) { LineData(tarifa, year) }
//        else { null }
//    }
//
//    val transparent = ChartColor.Solid(color = Color.Transparent)
//    val primary = MaterialTheme.colorScheme.surfaceVariant
//    val tmColor = MaterialTheme.colorScheme.primary
//    val sitpColor = MaterialTheme.colorScheme.tertiary
//
//    BaseCard(modifier) {
//        Row(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(horizontal = 16.dp)
//                .padding(bottom = 24.dp, top = 16.dp),
//            verticalAlignment = Alignment.CenterVertically,
//            horizontalArrangement = Arrangement.aligned(Alignment.CenterHorizontally)
//        ) {
//            Text(
//                text = "Histórico de precios",
//                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
//                color = MaterialTheme.colorScheme.onSurface
//            )
//        }
//        Card(
//            modifier = Modifier
//                .fillMaxWidth()
//                .padding(horizontal = 16.dp)
//                .padding(top = 8.dp, bottom = 16.dp),
//            shape = RoundedCornerShape(16.dp),
//            colors = CardDefaults.cardColors(containerColor = primary)
//        ) {
//            Row(
//                horizontalArrangement = Arrangement.SpaceAround,
//                modifier = Modifier.fillMaxWidth()
//            ) {
//                Marker(
//                    "Transmilenio",
//                    "$ ${transmilenioData[0].yValue.pretty()} COP",
//                    tmColor,
//                    modifier = Modifier.padding(vertical = 12.dp)
//                )
//                Marker(
//                    "SITP",
//                    "$ ${sitpData[0].yValue.pretty()} COP",
//                    sitpColor,
//                    modifier = Modifier.padding(vertical = 12.dp)
//                )
//            }
//        }
//        Box(
//            Modifier
//                .fillMaxWidth()
//                .padding(16.dp)
//                .clip(shape = MaterialTheme.shapes.large)
//                .background(primary)
//        ) {
//            MultiLineChart(
//                modifier = Modifier
//                    .fillMaxWidth()
//                    .heightIn(max = 300.dp)
//                    .padding(16.dp)
//                ,
//                data = {
//                    listOf(
//                        MultiLineData(
//                            transmilenioData.subList(0, 10).reversed(), LineChartColorConfig(
//                                axisColor = transparent,
//                                gridLineColor = transparent,
//                                lineColor = ChartColor.Solid(tmColor),
//                                lineFillColor = transparent,
//                                selectionBarColor = ChartColor.Solid(Color.Red)
//                            )
//                        ),
//                        MultiLineData(
//                            sitpData.subList(0, 10).reversed(), LineChartColorConfig(
//                                axisColor = transparent,
//                                gridLineColor = transparent,
//                                lineColor = ChartColor.Solid(sitpColor),
//                                lineFillColor = transparent,
//                                selectionBarColor = ChartColor.Solid(Color.Red)
//                            )
//                        )
//                    )
//                },
//                showFilledArea = false,
//                smoothLineCurve = true,
//                labelConfig = LabelConfig(
//                    showXLabel = false, showYLabel = true,
//                    textColor = ChartColor.Solid(MaterialTheme.colorScheme.onSurface)
//                ),
//                chartConfig = LineChartConfig(drawPointerCircle = true),
//            )
//        }
//    }
//}
//
//@Composable
//fun Marker(mark: String, value: String, color: Color, modifier: Modifier = Modifier) {
//    Column(
//        verticalArrangement = Arrangement.Center,
//        horizontalAlignment = Alignment.CenterHorizontally,
//        modifier = modifier
//    ) {
//        Box(Modifier.size(24.dp).clip(CircleShape).background(color))
//        Text(mark)
//        Text(value)
//    }
//}
//
//fun Float.pretty(sep: String = ".", dec: Int = 3): String {
//    return this.toInt().toString().pretty(sep, dec)
//}