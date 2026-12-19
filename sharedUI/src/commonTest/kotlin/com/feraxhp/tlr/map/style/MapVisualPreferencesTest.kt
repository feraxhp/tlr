package com.feraxhp.tlr.map.style

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

import com.russhwolf.settings.Settings

import com.feraxhp.tlr.transit.realtime.OFFICIAL_GTFS_RT_BASE_URL
import com.feraxhp.tlr.transit.realtime.TransitRealtimePreferences


class MapVisualPreferencesTest {

    @Test
    fun loadsDefaultsAndPersistsUpdatedSettingsAcrossRestarts() {
        val backing = TestInMemorySettings()
        val prefs   = MapVisualPreferences(settings = backing)

        val initial = prefs.settingsFlow.value
        assertTrue(initial.isDefault)
        assertTrue(initial.defaultShowTrunkLines)
        assertFalse(initial.defaultShowSitpZones)
        assertTrue(initial.showStationBadges)
        assertTrue(initial.show3dBuildings)
        assertEquals(TransitOverlayConfig.Sitp.Zones.fillOpacity, initial.sitpZonesOpacity)
        assertEquals(TransitOverlayConfig.TransMilenio.TrunkLines.opacity, initial.trunkLinesOpacity)

        prefs.update {
            it.copy(
                defaultShowTrunkLines = false,
                defaultShowSitpZones  = true,
                showStationBadges     = false,
                show3dBuildings       = false,
                sitpZonesOpacity      = 0.65f,
                trunkLinesOpacity     = 0.85f,
                tmStationsMinZoom     = 10.5f,
                sitpStopsMinZoom      = 14.5f,
                footprints3dMinZoom   = 15.0f,
            )
        }

        assertFalse(prefs.settingsFlow.value.isDefault)

        val reloaded = MapVisualPreferences(settings = backing).settingsFlow.value
        assertFalse(reloaded.defaultShowTrunkLines)
        assertTrue(reloaded.defaultShowSitpZones)
        assertFalse(reloaded.showStationBadges)
        assertFalse(reloaded.show3dBuildings)
        assertEquals(0.65f, reloaded.sitpZonesOpacity)
        assertEquals(0.85f, reloaded.trunkLinesOpacity)
        assertEquals(10.5f, reloaded.tmStationsMinZoom)
        assertEquals(14.5f, reloaded.sitpStopsMinZoom)
        assertEquals(15.0f, reloaded.footprints3dMinZoom)

        val reset = prefs.resetToDefaults()
        assertTrue(reset.isDefault)
        assertTrue(MapVisualPreferences(settings = backing).settingsFlow.value.isDefault)
    }

    @Test
    fun clampsOutOfRangeValuesAndPreservesStrictlyAscendingZoomGap() {
        val sanitized = MapVisualSettings(
            sitpZonesOpacity    = 5.0f,
            trunkLinesOpacity   = -1.0f,
            tmStationsMinZoom   = 13.2f,
            sitpStopsMinZoom    = 20.0f,
            footprints3dMinZoom = 13.0f,
        ).sanitized()

        assertEquals(MapVisualSettings.SITP_ZONES_OPACITY_RANGE.endInclusive, sanitized.sitpZonesOpacity)
        assertEquals(MapVisualSettings.TRUNK_LINES_OPACITY_RANGE.start, sanitized.trunkLinesOpacity)
        assertEquals(MapVisualSettings.SITP_STOPS_MIN_ZOOM_RANGE.endInclusive, sanitized.sitpStopsMinZoom)
        assertTrue(
            sanitized.footprints3dMinZoom >= (sanitized.tmStationsMinZoom + MapVisualSettings.MIN_DOT_TO_FOOTPRINT_ZOOM_GAP),
            "Footprints min zoom must stay strictly above TM overview dots min zoom",
        )
    }

    @Test
    fun persistsRealtimePreferencesAndNormalizesCustomProxyConfig() {
        val backing = TestInMemorySettings()
        val prefs   = TransitRealtimePreferences(settings = backing)

        val defaultConfig = prefs.loadConfig()
        assertEquals(OFFICIAL_GTFS_RT_BASE_URL, defaultConfig.normalizedBaseUrl)
        assertFalse(defaultConfig.isCustomServer)
        assertFalse(defaultConfig.supportsRouteFiltering)
        assertFalse(defaultConfig.dataSaverMode)
        assertTrue(defaultConfig.useHeadContentLengthGuard)

        prefs.dataSaverMode             = true
        prefs.useHeadContentLengthGuard = false
        prefs.customBaseUrl             = "https://proxy.example.com/gtfs/"
        prefs.supportsRouteFiltering    = true

        val reloaded = TransitRealtimePreferences(settings = backing).loadConfig()
        assertTrue(reloaded.isCustomServer)
        assertEquals("https://proxy.example.com/gtfs", reloaded.normalizedBaseUrl)
        assertTrue(reloaded.supportsRouteFiltering)
        assertTrue(reloaded.dataSaverMode)
        assertFalse(reloaded.useHeadContentLengthGuard)

        prefs.customBaseUrl          = null
        prefs.supportsRouteFiltering = false
        val backToOfficial = TransitRealtimePreferences(settings = backing).loadConfig()
        assertFalse(backToOfficial.isCustomServer)
        assertFalse(backToOfficial.supportsRouteFiltering)
        assertEquals(OFFICIAL_GTFS_RT_BASE_URL, backToOfficial.normalizedBaseUrl)
    }
}

private class TestInMemorySettings : Settings {
    private val map = mutableMapOf<String, Any>()

    override val keys: Set<String> get() = map.keys
    override val size: Int get() = map.size

    override fun clear() { map.clear() }
    override fun remove(key: String) { map.remove(key) }
    override fun hasKey(key: String): Boolean = key in map

    override fun putInt(key: String, value: Int) { map[key] = value }
    override fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
    override fun getIntOrNull(key: String): Int? = map[key] as? Int

    override fun putLong(key: String, value: Long) { map[key] = value }
    override fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
    override fun getLongOrNull(key: String): Long? = map[key] as? Long

    override fun putString(key: String, value: String) { map[key] = value }
    override fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
    override fun getStringOrNull(key: String): String? = map[key] as? String

    override fun putFloat(key: String, value: Float) { map[key] = value }
    override fun getFloat(key: String, defaultValue: Float): Float = map[key] as? Float ?: defaultValue
    override fun getFloatOrNull(key: String): Float? = map[key] as? Float

    override fun putDouble(key: String, value: Double) { map[key] = value }
    override fun getDouble(key: String, defaultValue: Double): Double = map[key] as? Double ?: defaultValue
    override fun getDoubleOrNull(key: String): Double? = map[key] as? Double

    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
    override fun getBooleanOrNull(key: String): Boolean? = map[key] as? Boolean
}
