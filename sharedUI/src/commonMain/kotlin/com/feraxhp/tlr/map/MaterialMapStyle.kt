package com.feraxhp.tlr.map

import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.put

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

import org.maplibre.compose.style.BaseStyle

import com.feraxhp.tlr.map.style.addPedestrianBridgeLayers
import com.feraxhp.tlr.map.style.addPedestrianTunnelLayers
import com.feraxhp.tlr.map.style.mapLoadBackgroundColor
import com.feraxhp.tlr.map.style.addBackgroundLayer
import com.feraxhp.tlr.map.style.addBoundaryLayers
import com.feraxhp.tlr.map.style.addAerowayLayers
import com.feraxhp.tlr.map.style.addBuildingLayer
import com.feraxhp.tlr.map.style.addLabelLayers
import com.feraxhp.tlr.map.style.addWaterLayers
import com.feraxhp.tlr.map.style.addLandLayers
import com.feraxhp.tlr.map.style.addRailLayers
import com.feraxhp.tlr.map.style.addRoadLayers
import com.feraxhp.tlr.map.style.toMapPalette


/**
 * Generates an OpenMapTiles-compatible MapLibre v8 [BaseStyle.Json] colored from a
 * Material Design 3 [ColorScheme] and a `ktheme`-harmonized park green tone.
 *
 * Tuned as a calm transit basemap so streets remain sharp without heavy outlines and
 * future TransMilenio/SITP routes stand out clearly above it.
 */
object MaterialMapStyle {
    fun build(
        colorScheme: ColorScheme,
        parkGreenContainer: Color,
        isDark: Boolean,
        tileSource: TileSourceConfig = BogotaMapConfig.defaultTileSource,
        showBuildings: Boolean = true,
    ): BaseStyle.Json {
        val palette = colorScheme.toMapPalette(
            parkGreenContainer = parkGreenContainer,
            isDark = isDark,
        )
        val source = tileSource.sourceId

        return BaseStyle.Json {
            put("version", 8)
            put("name", "Material3")
            put("glyphs", tileSource.glyphsUrl)

            putJsonObject("sources") {
                putJsonObject(source) {
                    put("type", "vector")
                    put("url", tileSource.tileJsonUrl)
                }
            }

            putJsonArray("layers") {
                addBackgroundLayer(palette)
                addLandLayers(source, palette)
                addWaterLayers(source, palette)
                addAerowayLayers(source, palette)
                if (showBuildings) {
                    addBuildingLayer(source, palette)
                }
                addPedestrianTunnelLayers(source, palette)
                addRoadLayers(source, palette, isDark)
                addRailLayers(source, palette)
                addPedestrianBridgeLayers(source, palette)
                addBoundaryLayers(source, palette)
                addLabelLayers(source, palette)
            }
        }
    }

    /**
     * Resolves the base map load background matching the generated style's land surface.
     */
    fun loadBackgroundColor(colorScheme: ColorScheme, isDark: Boolean): Color {
        return mapLoadBackgroundColor(colorScheme, isDark)
    }
}
