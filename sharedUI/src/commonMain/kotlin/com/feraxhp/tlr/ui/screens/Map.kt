package com.feraxhp.tlr.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

import com.feraxhp.ktheme.colors.rememberHarmonizedColorRole
import com.feraxhp.ktheme.LocalThemeIsDark

import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap

import com.feraxhp.tlr.map.style.DefaultParkGreenSeed
import com.feraxhp.tlr.map.MaterialMapStyle
import com.feraxhp.tlr.map.TileSourceConfig
import com.feraxhp.tlr.map.BogotaMapConfig


/**
 * Full-screen edge-to-edge interactive map of Bogotá styled with Material Design 3 colors.
 *
 * Uses an OpenMapTiles-compatible vector style driven by [MaterialTheme.colorScheme] and a
 * `ktheme`-harmonized green role for parks so the map adapts smoothly to light, dark, and
 * dynamic palettes while keeping a clean canvas for transit layers.
 */
@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    tileSource: TileSourceConfig = BogotaMapConfig.defaultTileSource,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = LocalThemeIsDark.current.value
    val parkRole = rememberHarmonizedColorRole(seed = DefaultParkGreenSeed)
    val loadColor = MaterialMapStyle.loadBackgroundColor(colorScheme, isDark)

    val baseStyle = remember(colorScheme, parkRole.container, isDark, tileSource) {
        MaterialMapStyle.build(
            colorScheme = colorScheme,
            parkGreenContainer = parkRole.container,
            isDark = isDark,
            tileSource = tileSource,
        )
    }
    val uiOptions = remember(loadColor) {
        MapUiOptions {
            this.loadColor = loadColor
        }
    }

    val mapState = rememberMapState(
        baseStyle = baseStyle,
        initialCameraPosition = BogotaMapConfig.initialCameraPosition,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(loadColor),
    ) {
        MaplibreMap(
            modifier = Modifier.fillMaxSize(),
            state = mapState,
            cameraConstraints = BogotaMapConfig.cameraConstraints,
            interactions = MapInteractions.Standard,
            uiOptions = uiOptions,
            overlay = { include(MapOverlay.None) },
        )
    }
}
