package com.feraxhp.tlr.map.style

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow

import androidx.compose.runtime.Immutable

import com.russhwolf.settings.Settings


/**
 * User-configurable visual parameters for Bogotá's basemap and transit overlays.
 *
 * Defaults match [TransitOverlayConfig] so unmodified installations behave identically
 * to the tuned baseline. All numeric ranges are sanitized to keep MapLibre zoom
 * interpolation stops strictly ascending.
 */
@Immutable
data class MapVisualSettings(
    val defaultShowTrunkLines: Boolean = true,
    val defaultShowSitpZones: Boolean  = false,
    val showStationBadges: Boolean     = true,
    val show3dBuildings: Boolean       = true,
    val sitpZonesOpacity: Float        = TransitOverlayConfig.Sitp.Zones.fillOpacity,
    val trunkLinesOpacity: Float       = TransitOverlayConfig.TransMilenio.TrunkLines.opacity,
    val tmStationsMinZoom: Float       = TransitOverlayConfig.TransMilenio.stationDotMinZoom,
    val sitpStopsMinZoom: Float        = TransitOverlayConfig.Sitp.appearAtZoom,
    val footprints3dMinZoom: Float     = TransitOverlayConfig.TransMilenio.Footprint.appearAtZoom,
) {
    companion object {
        val SITP_ZONES_OPACITY_RANGE    = 0.05f..0.85f
        val TRUNK_LINES_OPACITY_RANGE   = 0.15f..1.00f
        val TM_STATIONS_MIN_ZOOM_RANGE  = 9.5f..13.2f
        val SITP_STOPS_MIN_ZOOM_RANGE   = 11.5f..15.5f
        val FOOTPRINTS_3D_MIN_ZOOM_RANGE = 13.0f..16.0f
        const val MIN_DOT_TO_FOOTPRINT_ZOOM_GAP = 0.7f
    }

    /**
     * Returns a copy whose numeric fields are clamped to safe rendering bounds and
     * ordered so overview station dots always dissolve cleanly before 3D footprints.
     */
    fun sanitized(): MapVisualSettings {
        val safeTmMinZoom = tmStationsMinZoom.coerceIn(TM_STATIONS_MIN_ZOOM_RANGE)
        val safeFootprintZoom = footprints3dMinZoom
            .coerceIn(FOOTPRINTS_3D_MIN_ZOOM_RANGE)
            .coerceAtLeast(safeTmMinZoom + MIN_DOT_TO_FOOTPRINT_ZOOM_GAP)
        return copy(
            sitpZonesOpacity    = sitpZonesOpacity.coerceIn(SITP_ZONES_OPACITY_RANGE),
            trunkLinesOpacity   = trunkLinesOpacity.coerceIn(TRUNK_LINES_OPACITY_RANGE),
            tmStationsMinZoom   = safeTmMinZoom,
            sitpStopsMinZoom    = sitpStopsMinZoom.coerceIn(SITP_STOPS_MIN_ZOOM_RANGE),
            footprints3dMinZoom = safeFootprintZoom,
        )
    }

    val isDefault: Boolean
        get() = this == MapVisualSettings()
}

/**
 * Persistent storage for [MapVisualSettings] backed by multiplatform [Settings].
 */
class MapVisualPreferences(
    private val settings: Settings = Settings(),
) {
    companion object {
        private const val KEY_DEFAULT_SHOW_TRUNK_LINES = "map_default_show_trunk_lines"
        private const val KEY_DEFAULT_SHOW_SITP_ZONES  = "map_default_show_sitp_zones"
        private const val KEY_SHOW_STATION_BADGES      = "map_show_station_badges"
        private const val KEY_SHOW_3D_BUILDINGS        = "map_show_3d_buildings"
        private const val KEY_SITP_ZONES_OPACITY       = "map_sitp_zones_opacity"
        private const val KEY_TRUNK_LINES_OPACITY      = "map_trunk_lines_opacity"
        private const val KEY_TM_STATIONS_MIN_ZOOM     = "map_tm_stations_min_zoom"
        private const val KEY_SITP_STOPS_MIN_ZOOM      = "map_sitp_stops_min_zoom"
        private const val KEY_FOOTPRINTS_3D_MIN_ZOOM   = "map_footprints_3d_min_zoom"
    }

    private val _settingsFlow = MutableStateFlow(load())
    val settingsFlow: StateFlow<MapVisualSettings> = _settingsFlow.asStateFlow()

    fun load(): MapVisualSettings {
        val defaults = MapVisualSettings()
        return MapVisualSettings(
            defaultShowTrunkLines = settings.getBoolean(KEY_DEFAULT_SHOW_TRUNK_LINES, defaults.defaultShowTrunkLines),
            defaultShowSitpZones  = settings.getBoolean(KEY_DEFAULT_SHOW_SITP_ZONES, defaults.defaultShowSitpZones),
            showStationBadges     = settings.getBoolean(KEY_SHOW_STATION_BADGES, defaults.showStationBadges),
            show3dBuildings       = settings.getBoolean(KEY_SHOW_3D_BUILDINGS, defaults.show3dBuildings),
            sitpZonesOpacity      = settings.getFloat(KEY_SITP_ZONES_OPACITY, defaults.sitpZonesOpacity),
            trunkLinesOpacity     = settings.getFloat(KEY_TRUNK_LINES_OPACITY, defaults.trunkLinesOpacity),
            tmStationsMinZoom     = settings.getFloat(KEY_TM_STATIONS_MIN_ZOOM, defaults.tmStationsMinZoom),
            sitpStopsMinZoom      = settings.getFloat(KEY_SITP_STOPS_MIN_ZOOM, defaults.sitpStopsMinZoom),
            footprints3dMinZoom   = settings.getFloat(KEY_FOOTPRINTS_3D_MIN_ZOOM, defaults.footprints3dMinZoom),
        ).sanitized()
    }

    fun update(transform: (MapVisualSettings) -> MapVisualSettings): MapVisualSettings {
        val next = transform(_settingsFlow.value).sanitized()
        persist(next)
        _settingsFlow.value = next
        return next
    }

    fun resetToDefaults(): MapVisualSettings {
        val defaults = MapVisualSettings()
        persist(defaults)
        _settingsFlow.value = defaults
        return defaults
    }

    private fun persist(value: MapVisualSettings) {
        settings.putBoolean(KEY_DEFAULT_SHOW_TRUNK_LINES, value.defaultShowTrunkLines)
        settings.putBoolean(KEY_DEFAULT_SHOW_SITP_ZONES, value.defaultShowSitpZones)
        settings.putBoolean(KEY_SHOW_STATION_BADGES, value.showStationBadges)
        settings.putBoolean(KEY_SHOW_3D_BUILDINGS, value.show3dBuildings)
        settings.putFloat(KEY_SITP_ZONES_OPACITY, value.sitpZonesOpacity)
        settings.putFloat(KEY_TRUNK_LINES_OPACITY, value.trunkLinesOpacity)
        settings.putFloat(KEY_TM_STATIONS_MIN_ZOOM, value.tmStationsMinZoom)
        settings.putFloat(KEY_SITP_STOPS_MIN_ZOOM, value.sitpStopsMinZoom)
        settings.putFloat(KEY_FOOTPRINTS_3D_MIN_ZOOM, value.footprints3dMinZoom)
    }
}
