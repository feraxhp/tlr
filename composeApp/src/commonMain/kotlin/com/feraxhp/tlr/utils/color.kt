package com.feraxhp.tlr.utils


import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Extensión para Color que ajusta el color actual (el color del texto) para asegurar
 * que tenga suficiente contraste contra un color base (el color de fondo) según
 * las directrices de WCAG.
 */
fun Color.adjustContrast(
    baseColor: Color,
    minContrastRatio: Float = WcagContrast.AA_NORMAL_TEXT,
    maxIterations: Int = 100, // Máximo de intentos para ajustar el color
    adjustmentStep: Float = 0.02f // Qué tan rápido ajustamos el color en cada paso
): Color {
    var adjustedColor = this // El color que vamos a ajustar (el color del texto)

    // Si el color ya cumple con el contraste, lo retornamos tal cual.
    if (adjustedColor.contrastRatio(baseColor) >= minContrastRatio) {
        return adjustedColor
    }

    val baseLuminance = baseColor.luminance()

    for (i in 0 until maxIterations) {
        val currentContrast = adjustedColor.contrastRatio(baseColor)

        if (currentContrast >= minContrastRatio) {
            return adjustedColor
        }

        // Determinar si necesitamos aclarar o oscurecer el color ajustado
        // Si el color base es claro, el texto debe ser oscuro.
        // Si el color base es oscuro, el texto debe ser claro.
        adjustedColor = if (baseLuminance > WcagContrast.LUMINANCE_THRESHOLD_MID_GRAY) {
            // El color base es relativamente claro, el texto necesita ser más oscuro.
            lerp(adjustedColor, Color.Black, adjustmentStep)
        } else {
            // El color base es relativamente oscuro, el texto necesita ser más claro.
            lerp(adjustedColor, Color.White, adjustmentStep)
        }

        // Si el color ajustado se vuelve completamente blanco o negro
        // y aún no cumple el contraste, no podemos ajustar más.
        if (adjustedColor == Color.White || adjustedColor == Color.Black) {
            // Forzar a blanco/negro si es el extremo y no hay más opción
            // para asegurar el máximo contraste posible
            return if (baseLuminance > WcagContrast.LUMINANCE_THRESHOLD_MID_GRAY) Color.Black else Color.White
        }
    }

    // Si alcanzamos el máximo de iteraciones y no logramos el contraste,
    // retornamos el mejor esfuerzo.
    return adjustedColor
}

/**
 * Calcula la luminancia relativa de un color según WCAG 2.1.
 * Referencia: https://www.w3.org/TR/WCAG21/#dfn-relative-luminance
 */
fun Color.luminance(): Float {
    val r = this.red
    val g = this.green
    val b = this.blue

    val rLinear = r.toLinearChannel()
    val gLinear = g.toLinearChannel()
    val bLinear = b.toLinearChannel()

    return (0.2126f * rLinear) + (0.7152f * gLinear) + (0.0722f * bLinear)
}

/**
 * Convierte un componente de color (R, G o B) de sRGB a su valor lineal.
 * Referencia: https://www.w3.org/TR/WCAG21/#dfn-srgb-luminance-and-red-green-blue-components
 */
private fun Float.toLinearChannel(): Float {
    return if (this <= 0.03928f) {
        this / 12.92f
    } else {
        ((this + 0.055f) / 1.055f).pow(2.4f)
    }
}

/**
 * Calcula la relación de contraste entre dos colores según WCAG 2.1.
 * Referencia: https://www.w3.org/TR/WCAG21/#dfn-contrast-ratio
 */
fun Color.contrastRatio(otherColor: Color): Float {
    val l1 = this.luminance()
    val l2 = otherColor.luminance()

    return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
}

/**
 * Objeto auxiliar para constantes de WCAG.
 */
object WcagContrast {
    const val AA_NORMAL_TEXT = 4.5f  // Mínimo para texto normal (WCAG AA)
    const val AA_LARGE_TEXT = 3.0f   // Mínimo para texto grande (WCAG AA)
    const val AAA_NORMAL_TEXT = 7.0f // Mínimo para texto normal (WCAG AAA)
    const val AAA_LARGE_TEXT = 4.5f  // Mínimo para texto grande (WCAG AAA)

    // Umbral de luminancia para determinar si un color es "claro" o "oscuro"
    // (aproximadamente, un gris medio)
    const val LUMINANCE_THRESHOLD_MID_GRAY = 0.179f // Luminancia de Color(0.5f, 0.5f, 0.5f)
}
