package com.feraxhp.tlr.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

import com.feraxhp.ktheme.colors.rememberHarmonizedColorRole
import com.feraxhp.ktheme.LocalThemeIsDark

import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap

import com.feraxhp.tlr.map.style.DefaultParkGreenSeed
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.TransitColors
import com.feraxhp.tlr.map.style.TransitLayers
import com.feraxhp.tlr.viewModel.LocalMapVM
import com.feraxhp.tlr.map.MaterialMapStyle
import com.feraxhp.tlr.map.TileSourceConfig
import com.feraxhp.tlr.map.BogotaMapConfig


/**
 * Full-screen edge-to-edge interactive map of Bogotá styled with Material Design 3 colors.
 *
 * Uses an OpenMapTiles-compatible vector style driven by [MaterialTheme.colorScheme] and
 * `ktheme`-harmonized color roles for parks, TransMilenio architectural areas, and SITP stops,
 * layered with official-color TransMilenio trunk corridors and a top-right toggle for SITP zones.
 */
@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    tileSource: TileSourceConfig = BogotaMapConfig.defaultTileSource,
) {
    val mapVM = LocalMapVM.current
    val transitBundle by mapVM.geoJsonBundle.collectAsStateWithLifecycle()
    val selectedStationKey by mapVM.selectedStationKey.collectAsStateWithLifecycle()
    val showSitpZones by mapVM.showSitpZones.collectAsStateWithLifecycle()

    val colorScheme  = MaterialTheme.colorScheme
    val isDark       = LocalThemeIsDark.current.value
    val parkRole     = rememberHarmonizedColorRole(seed = DefaultParkGreenSeed)
    val tmRole       = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.colorSeed)
    val platformRole = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.platformColorSeed)
    val buildingRole = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.buildingColorSeed)
    val tunnelRole   = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.tunnelColorSeed)
    val sitpRole     = rememberHarmonizedColorRole(seed = TransitOverlayConfig.Sitp.colorSeed)
    val loadColor    = MaterialMapStyle.loadBackgroundColor(colorScheme, isDark)

    val transitColors = remember(
        tmRole,
        platformRole,
        buildingRole,
        tunnelRole,
        sitpRole,
        colorScheme,
        loadColor,
        isDark,
    ) {
        val walkwayFill = lerp(
            start = tmRole.color,
            stop = colorScheme.surface,
            fraction = if (isDark) 0.44f else 0.54f,
        )
        val zoneLabelText = lerp(
            start = colorScheme.onSurface,
            stop = colorScheme.onSurfaceVariant,
            fraction = if (isDark) 0.25f else 0.38f,
        )
        TransitColors(
            wagon = tmRole.color,
            wagonLabel = tmRole.onColor,
            platform = platformRole.color,
            building = buildingRole.color,
            entrance = colorScheme.tertiary,
            walkway = walkwayFill,
            walkwayOutline = tmRole.color,
            tunnel = tunnelRole.color,
            selectedHighlight = tmRole.onContainer,
            sitp = sitpRole.color,
            dotHalo = loadColor,
            zoneLabelText = zoneLabelText,
            amenityBadge = colorScheme.surfaceContainerHighest,
            amenityBadgeStroke = colorScheme.outlineVariant,
            amenityIcon = colorScheme.onSurface,
        )
    }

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
    ) {
        TransitLayers(
            bundle = transitBundle,
            colors = transitColors,
            isDark = isDark,
            showSitpZones = showSitpZones,
            selectedStationKey = selectedStationKey,
        )
    }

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

        SitpZonesToggleButton(
            checked = showSitpZones,
            onToggle = mapVM::toggleSitpZones,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp),
        )
    }
}

@Composable
private fun SitpZonesToggleButton(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (checked) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
    )
    val contentColor by animateColorAsState(
        targetValue = if (checked) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
    )

    Surface(
        checked = checked,
        onCheckedChange = { onToggle() },
        modifier = modifier.size(36.dp),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (checked) Icons.Rounded.Layers else Icons.Outlined.Layers,
                contentDescription = if (checked) "Hide SITP zones" else "Show SITP zones",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
