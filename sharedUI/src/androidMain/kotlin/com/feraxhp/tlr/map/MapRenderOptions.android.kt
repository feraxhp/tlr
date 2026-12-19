package com.feraxhp.tlr.map

import androidx.compose.ui.graphics.Color

import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions


actual fun buildMapUiOptions(loadColor: Color): MapUiOptions = MapUiOptions {
    this.loadColor = loadColor
    this.renderMode = AndroidRenderMode.Texture
}
