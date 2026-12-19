package com.feraxhp.tlr.map.style

import kotlin.math.roundToInt

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp


/**
 * Botanical green seed intended to be harmonized with the active theme via `ktheme`
 * so parks and reserves carry a subtle natural tint without overpowering transit overlays.
 */
val DefaultParkGreenSeed = Color(0xFF3E7B47)

internal data class MapPalette(
    val land: String,
    val urbanArea: String,
    val natureReserve: String,
    val woodCover: String,
    val urbanPark: String,
    val water: String,
    val waterway: String,
    val buildingFill: String,
    val buildingOutline: String,
    val aerowayArea: String,
    val aerowayRunway: String,
    val path: String,
    val pedestrianBridge: String,
    val pedestrianBridgeCasing: String,
    val pedestrianTunnel: String,
    val pedestrianTunnelCasing: String,
    val minorRoad: String,
    val majorRoad: String,
    val majorRoadCasing: String,
    val primaryRoad: String,
    val primaryRoadCasing: String,
    val motorway: String,
    val motorwayCasing: String,
    val railBase: String,
    val railDash: String,
    val boundary: String,
    val textPrimary: String,
    val textSecondary: String,
    val textWater: String,
    val textHalo: String,
)

internal fun mapLoadBackgroundColor(colorScheme: ColorScheme, isDark: Boolean): Color {
    return if (isDark) colorScheme.surfaceContainerLowest else colorScheme.surfaceContainerLow
}

internal fun ColorScheme.toMapPalette(
    parkGreenContainer: Color,
    isDark: Boolean,
): MapPalette {
    val land = mapLoadBackgroundColor(this, isDark)
    val urban = if (isDark) {
        lerp(land, surfaceContainerLow, 0.55f)
    } else {
        lerp(land, surfaceContainerHigh, 0.45f)
    }

    // Dark-mode container is tone 30; light-mode container is tone 90 (already very light).
    val natureReserve = lerp(land, parkGreenContainer, if (isDark) 0.42f else 0.55f)
    val woodCover     = lerp(land, parkGreenContainer, if (isDark) 0.55f else 0.70f)
    val urbanPark     = lerp(land, parkGreenContainer, if (isDark) 0.78f else 0.99f)

    val water    = lerp(primaryContainer, secondaryContainer, 0.30f)
    val waterway = lerp(primary, primaryContainer, 0.50f)

    val buildingFill    = if (isDark) lerp(land, surfaceContainer, 0.65f) else surfaceContainerHigh
    val buildingOutline = if (isDark) {
        lerp(land, surfaceContainerHigh, 0.45f)
    } else {
        lerp(surfaceContainerHighest, outlineVariant, 0.55f)
    }

    val minorRoad   = if (isDark) lerp(land, surfaceContainerHigh, 0.72f) else surfaceContainerLowest
    val majorRoad   = if (isDark) surfaceContainerHighest else surfaceContainerLowest
    val primaryRoad = if (isDark) {
        lerp(secondaryContainer, surfaceContainerHighest, 0.40f)
    } else {
        lerp(secondaryContainer, primaryContainer, 0.35f)
    }
    val motorway = if (isDark) {
        lerp(primaryContainer, secondaryContainer, 0.35f)
    } else {
        lerp(primaryContainer, primary, 0.18f)
    }

    // Dark-mode casings stay darker than the road fill; light-mode casings keep roads legible at all zooms.
    val majorCasing = if (isDark) {
        lerp(majorRoad, land, 0.72f)
    } else {
        lerp(outlineVariant, outline, 0.25f)
    }
    val primaryCasing = if (isDark) {
        lerp(primaryRoad, land, 0.68f)
    } else {
        lerp(secondary, outlineVariant, 0.45f)
    }
    val motorwayCasing = if (isDark) {
        lerp(motorway, land, 0.62f)
    } else {
        lerp(primary, outlineVariant, 0.35f)
    }

    return MapPalette(
        land              = land.toHex(),
        urbanArea         = urban.toHex(),
        natureReserve     = natureReserve.toHex(),
        woodCover         = woodCover.toHex(),
        urbanPark         = urbanPark.toHex(),
        water             = water.toHex(),
        waterway          = waterway.toHex(),
        buildingFill      = buildingFill.toHex(),
        buildingOutline   = buildingOutline.toHex(),
        aerowayArea       = surfaceContainerHigh.toHex(),
        aerowayRunway     = surfaceContainerHighest.toHex(),
        path                   = lerp(land, if (isDark) surfaceContainerHigh else outlineVariant, 0.60f).toRgba(0.75f),
        pedestrianBridge       = (if (isDark) lerp(surfaceContainerHighest, onSurface, 0.25f) else surfaceContainerLowest).toHex(),
        pedestrianBridgeCasing = (if (isDark) land else outline).toRgba(if (isDark) 0.90f else 0.78f),
        pedestrianTunnel       = (if (isDark) lerp(secondary, surfaceContainerHighest, 0.35f) else lerp(secondary, surfaceContainerHigh, 0.35f)).toRgba(if (isDark) 0.72f else 0.65f),
        pedestrianTunnelCasing = (if (isDark) land else surfaceContainerLowest).toRgba(0.75f),
        minorRoad              = minorRoad.toHex(),
        majorRoad         = majorRoad.toHex(),
        majorRoadCasing   = majorCasing.toRgba(if (isDark) 0.75f else 0.65f),
        primaryRoad       = primaryRoad.toHex(),
        primaryRoadCasing = primaryCasing.toRgba(if (isDark) 0.80f else 0.72f),
        motorway          = motorway.toHex(),
        motorwayCasing    = motorwayCasing.toRgba(if (isDark) 0.85f else 0.78f),
        railBase          = tertiary.toRgba(0.45f),
        railDash          = land.toHex(),
        boundary          = outline.toRgba(0.35f),
        textPrimary       = onSurface.toHex(),
        textSecondary     = onSurfaceVariant.toHex(),
        textWater         = onPrimaryContainer.toHex(),
        textHalo          = land.toRgba(0.88f),
    )
}

private fun Color.toHex(): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return "#${r.toHexByte()}${g.toHexByte()}${b.toHexByte()}"
}

private fun Color.toRgba(alphaOverride: Float = alpha): String {
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    val a = (alphaOverride.coerceIn(0f, 1f) * 100f).roundToInt() / 100.0
    return "rgba($r, $g, $b, $a)"
}

private fun Int.toHexByte(): String = toString(16).padStart(2, '0')
