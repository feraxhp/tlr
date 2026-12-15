package com.feraxhp.tlr.transit.data

import com.russhwolf.settings.Settings


/**
 * Stores lightweight server fingerprints for each TransMilenio GIS dataset so full
 * downloads only trigger when upstream data actually changes.
 */
class TransitSyncMetadata(private val settings: Settings = Settings()) {
    companion object {
        private const val KEY_TM_STATIONS_FP    = "transit_tm_stations_fingerprint"
        private const val KEY_TM_WAGONS_FP      = "transit_tm_wagons_fingerprint"
        private const val KEY_TM_TRUNK_LINES_FP = "transit_tm_trunk_lines_fingerprint"
        private const val KEY_SITP_STOPS_FP     = "transit_sitp_stops_fingerprint"
        private const val KEY_SITP_ZONES_FP     = "transit_sitp_zones_fingerprint"
    }

    var tmStationsFingerprint: String?
        get() = settings.getStringOrNull(KEY_TM_STATIONS_FP)
        set(value) = setOrRemove(KEY_TM_STATIONS_FP, value)

    var tmWagonsFingerprint: String?
        get() = settings.getStringOrNull(KEY_TM_WAGONS_FP)
        set(value) = setOrRemove(KEY_TM_WAGONS_FP, value)

    var tmTrunkLinesFingerprint: String?
        get() = settings.getStringOrNull(KEY_TM_TRUNK_LINES_FP)
        set(value) = setOrRemove(KEY_TM_TRUNK_LINES_FP, value)

    var sitpStopsFingerprint: String?
        get() = settings.getStringOrNull(KEY_SITP_STOPS_FP)
        set(value) = setOrRemove(KEY_SITP_STOPS_FP, value)

    var sitpZonesFingerprint: String?
        get() = settings.getStringOrNull(KEY_SITP_ZONES_FP)
        set(value) = setOrRemove(KEY_SITP_ZONES_FP, value)

    private fun setOrRemove(key: String, value: String?) {
        if (value == null) settings.remove(key) else settings.putString(key, value)
    }
}
