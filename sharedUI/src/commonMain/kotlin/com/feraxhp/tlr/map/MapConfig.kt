package com.feraxhp.tlr.map

import androidx.compose.runtime.Immutable

import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.map.CameraConstraints
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position


/**
 * Configurable endpoints for OpenMapTiles-compatible vector tiles and font glyphs.
 *
 * Defaults to OpenFreeMap (OSM data) and can be pointed to a self-hosted CDN TileJSON
 * or PMTiles endpoint without modifying the Material 3 map style definition.
 */
@Immutable
data class TileSourceConfig(
    val sourceId: String    = "openmaptiles",
    val tileJsonUrl: String = "https://tiles.openfreemap.org/planet",
    val glyphsUrl: String   = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf",
)

/**
 * Default geographic framing and camera limits for Bogotá and the Sabana metropolitan area.
 */
object BogotaMapConfig {
    private const val CENTER_LATITUDE  = 4.6533
    private const val CENTER_LONGITUDE = -74.0836
    private const val INITIAL_ZOOM     = 12.2
    private const val MIN_ZOOM         = 9.5
    private const val MAX_ZOOM         = 19.0

    private const val BOUNDS_WEST  = -74.45
    private const val BOUNDS_SOUTH = 4.35
    private const val BOUNDS_EAST  = -73.85
    private const val BOUNDS_NORTH = 4.95

    val defaultTileSource = TileSourceConfig()

    val initialCameraPosition = CameraPosition(
        center = Position(
            longitude = CENTER_LONGITUDE,
            latitude = CENTER_LATITUDE,
        ),
        zoom = INITIAL_ZOOM,
    )

    val cameraConstraints = CameraConstraints {
        minZoom = MIN_ZOOM
        maxZoom = MAX_ZOOM
        boundingBox = BoundingBox(
            west = BOUNDS_WEST,
            south = BOUNDS_SOUTH,
            east = BOUNDS_EAST,
            north = BOUNDS_NORTH,
        )
    }
}
