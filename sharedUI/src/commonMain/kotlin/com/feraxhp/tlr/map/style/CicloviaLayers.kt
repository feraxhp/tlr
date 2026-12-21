package com.feraxhp.tlr.map.style

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.interpolate
import org.maplibre.compose.expressions.dsl.linear
import org.maplibre.compose.expressions.dsl.zoom
import org.maplibre.compose.expressions.value.LineCap
import org.maplibre.compose.expressions.value.LineJoin
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.MaplibreComposable


private const val LAYER_CICLOVIA_CORRIDOR_CASING = "tlr_ciclovia_corridor_casing"
private const val LAYER_CICLOVIA_CORRIDOR_DASH   = "tlr_ciclovia_corridor_dash"

// Warm Ciclovía golden-yellow harmonized for light and dark map surfaces.
private val CICLOVIA_LIGHT_STROKE = Color(0xFFD49B00)
private val CICLOVIA_DARK_STROKE  = Color(0xFFE5B84B)
private val CICLOVIA_LIGHT_CASING = Color(0xFFFFFFFF)
private val CICLOVIA_DARK_CASING  = Color(0xFF1A160B)

/**
 * Renders the 16 official IDRD Bogotá Ciclovía road corridors as a crisp short-dashed golden
 * yellow line whenever Ciclovía mode is active, helping riders immediately see which avenues
 * are closed to motorized traffic and why buses detour around them.
 */
@Composable
@MaplibreComposable
fun CicloviaCorridorsLayer(
    corridorsGeoJson: String,
    isDark: Boolean,
) {
    val corridorsSource = rememberGeoJsonSource(
        data = GeoJsonData.JsonString(corridorsGeoJson),
    )
    val strokeColor = if (isDark) CICLOVIA_DARK_STROKE else CICLOVIA_LIGHT_STROKE
    val casingColor = if (isDark) CICLOVIA_DARK_CASING else CICLOVIA_LIGHT_CASING

    LineLayer(
        id = LAYER_CICLOVIA_CORRIDOR_CASING,
        source = corridorsSource,
        color = const(casingColor),
        opacity = const(if (isDark) 0.64f else 0.78f),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(3.8.dp),
            13f to const(5.2.dp),
            16f to const(7.2.dp),
        ),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
    )

    LineLayer(
        id = LAYER_CICLOVIA_CORRIDOR_DASH,
        source = corridorsSource,
        color = const(strokeColor),
        opacity = const(if (isDark) 0.88f else 0.92f),
        width = interpolate(
            type = linear(),
            input = zoom(),
            10f to const(2.2.dp),
            13f to const(3.2.dp),
            16f to const(4.6.dp),
        ),
        cap = const(LineCap.Round),
        join = const(LineJoin.Round),
        dasharray = const(listOf(0.8f, 1.9f)),
    )
}
