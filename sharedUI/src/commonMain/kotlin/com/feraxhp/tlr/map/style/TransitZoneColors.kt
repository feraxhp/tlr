package com.feraxhp.tlr.map.style

import androidx.compose.ui.graphics.Color

import org.maplibre.compose.expressions.value.StringValue
import org.maplibre.compose.expressions.value.ColorValue
import org.maplibre.compose.expressions.ast.Expression
import org.maplibre.compose.expressions.dsl.switch
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.case


/**
 * Official Bogotá TransMilenio & SITP zone colors from `Tecnica/consulta_zonas_SITP_nuevas`
 * (`color_hexadecimal`) plus TransMilenio trunk identity colors for `E`, `J`, and `M`.
 */
object TransitZoneColors {
    val zoneA = Color(0xFF20419A) // Caracas Centro / Neutra (Azul oscuro)
    val zoneB = Color(0xFF7AC143) // Autonorte / Usaquén (Verde)
    val zoneC = Color(0xFFFDBB30) // Suba (Amarillo)
    val zoneD = Color(0xFF7A68AE) // Calle 80 / Engativá (Morado)
    val zoneE = Color(0xFFA87B4F) // NQS Central / Calle 6 (Café)
    val zoneF = Color(0xFFE31B23) // Américas / Kennedy (Rojo)
    val zoneG = Color(0xFF00A4E4) // NQS Sur / Bosa (Azul Claro)
    val zoneH = Color(0xFFF6891F) // Caracas Sur / Usme-Ciudad Bolívar (Naranja)
    val zoneJ = Color(0xFFD81B60) // Eje Ambiental (Magenta)
    val zoneK = Color(0xFFCFAB7A) // Calle 26 / Fontibón (Beige)
    val zoneL = Color(0xFF00AAA6) // Carrera 10 / San Cristóbal (Turquesa)
    val zoneM = Color(0xFFE91E63) // Carrera 7 (Rosa)

    private val darkInk  = Color(0xFF1A1A1A)
    private val lightInk = Color(0xFFFFFFFF)

    /**
     * Builds a MapLibre `match` expression mapping a feature's `zoneLetter` (`A`..`M`)
     * to its official Bogotá transit zone [Color].
     */
    fun colorExpression(
        zoneLetter: Expression<StringValue>,
        fallback: Color,
    ): Expression<ColorValue> = switch(
        input = zoneLetter,
        case(label = "A", output = const(zoneA)),
        case(label = "B", output = const(zoneB)),
        case(label = "C", output = const(zoneC)),
        case(label = "D", output = const(zoneD)),
        case(label = "E", output = const(zoneE)),
        case(label = "F", output = const(zoneF)),
        case(label = "G", output = const(zoneG)),
        case(label = "H", output = const(zoneH)),
        case(label = "J", output = const(zoneJ)),
        case(label = "K", output = const(zoneK)),
        case(label = "L", output = const(zoneL)),
        case(label = "M", output = const(zoneM)),
        fallback = const(fallback),
    )

    /**
     * Builds a high-contrast foreground text color expression for labels drawn inside
     * solid official zone badges (dark ink on bright yellow/beige/green, white ink otherwise).
     */
    fun onColorExpression(zoneLetter: Expression<StringValue>): Expression<ColorValue> = switch(
        input = zoneLetter,
        case(label = listOf("B", "C", "K"), output = const(darkInk)),
        fallback = const(lightInk),
    )
}
