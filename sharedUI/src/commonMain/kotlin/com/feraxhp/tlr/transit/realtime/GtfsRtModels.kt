package com.feraxhp.tlr.transit.realtime

import androidx.compose.runtime.Immutable

import com.russhwolf.settings.Settings


const val OFFICIAL_GTFS_RT_BASE_URL        = "https://gtfs.transmilenio.gov.co"
const val OFFICIAL_GTFS_RT_REFRESH_SECONDS = 26L

/**
 * Runtime connection and bandwidth settings for the GTFS-Realtime vehicle and trip-update
 * client.
 *
 * Defaults directly to TransMilenio's official public GTFS-RT server without requiring any
 * third-party backend. When pointed to a custom filtering proxy server, enables `?routes=`
 * query filtering and conditional `ETag` / `304 Not Modified` caching automatically.
 */
@Immutable
data class TransitRealtimeConfig(
    val baseUrl: String                    = OFFICIAL_GTFS_RT_BASE_URL,
    val supportsRouteFiltering: Boolean    = false,
    val dataSaverMode: Boolean             = false,
    val useHeadContentLengthGuard: Boolean = true,
) {
    val normalizedBaseUrl: String
        get() = baseUrl.trim().trimEnd('/').ifEmpty { OFFICIAL_GTFS_RT_BASE_URL }

    val isCustomServer: Boolean
        get() = normalizedBaseUrl != OFFICIAL_GTFS_RT_BASE_URL
}

/**
 * Persistent storage for real-time feed preferences, ready to be bound to a future Settings
 * screen without changing any networking or ViewModel logic.
 */
class TransitRealtimePreferences(
    private val settings: Settings = Settings(),
) {
    companion object {
        private const val KEY_CUSTOM_BASE_URL  = "transit_rt_custom_base_url"
        private const val KEY_ROUTE_FILTERING  = "transit_rt_supports_route_filtering"
        private const val KEY_DATA_SAVER_MODE  = "transit_rt_data_saver_mode"
        private const val KEY_HEAD_GUARD       = "transit_rt_head_guard"
    }

    var customBaseUrl: String?
        get() = settings.getStringOrNull(KEY_CUSTOM_BASE_URL)?.trim()?.takeIf { it.isNotEmpty() }
        set(value) {
            val cleaned = value?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }
            if (cleaned == null) {
                settings.remove(KEY_CUSTOM_BASE_URL)
            } else {
                settings.putString(KEY_CUSTOM_BASE_URL, cleaned)
            }
        }

    var supportsRouteFiltering: Boolean
        get() = settings.getBoolean(KEY_ROUTE_FILTERING, defaultValue = customBaseUrl != null)
        set(value) = settings.putBoolean(KEY_ROUTE_FILTERING, value)

    var dataSaverMode: Boolean
        get() = settings.getBoolean(KEY_DATA_SAVER_MODE, defaultValue = false)
        set(value) = settings.putBoolean(KEY_DATA_SAVER_MODE, value)

    var useHeadContentLengthGuard: Boolean
        get() = settings.getBoolean(KEY_HEAD_GUARD, defaultValue = true)
        set(value) = settings.putBoolean(KEY_HEAD_GUARD, value)

    fun loadConfig(): TransitRealtimeConfig {
        val url = customBaseUrl ?: OFFICIAL_GTFS_RT_BASE_URL
        val custom = url != OFFICIAL_GTFS_RT_BASE_URL
        return TransitRealtimeConfig(
            baseUrl = url,
            supportsRouteFiltering = custom && supportsRouteFiltering,
            dataSaverMode = dataSaverMode,
            useHeadContentLengthGuard = useHeadContentLengthGuard,
        )
    }
}

/**
 * Raw vehicle position entity decoded from GTFS-Realtime `positions.pb`.
 */
@Immutable
data class GtfsRtVehiclePosition(
    val vehicleId: String,
    val label: String,
    val licensePlate: String,
    val gtfsRouteId: String,
    val tripId: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float?,
    val speedMetersPerSecond: Float?,
    val currentStopSequence: Int?,
    val stopId: String?,
    val timestampSeconds: Long,
)

/**
 * Schedule adherence update decoded from GTFS-Realtime `tripupdates.pb`.
 *
 * [delaySeconds] follows GTFS-RT signed semantics: positive values mean behind schedule
 * (`+4 min atrasado`), negative values mean ahead of schedule (`-2 min adelantado`).
 */
@Immutable
data class GtfsRtTripUpdate(
    val tripId: String,
    val gtfsRouteId: String,
    val vehicleId: String,
    val delaySeconds: Int?,
    val nextStopSequence: Int?,
    val nextStopId: String?,
    val timestampSeconds: Long,
)

/**
 * Decoded vehicle positions feed snapshot alongside HTTP caching metadata.
 */
@Immutable
data class GtfsRtPositionsSnapshot(
    val headerTimestampSeconds: Long,
    val fetchedAtEpochMillis: Long,
    val vehicles: List<GtfsRtVehiclePosition>,
    val etag: String?        = null,
    val contentLength: Long? = null,
)

/**
 * Decoded trip-updates feed snapshot indexed by both `vehicleId` and `tripId` for O(1) lookup.
 */
@Immutable
data class GtfsRtTripUpdatesSnapshot(
    val headerTimestampSeconds: Long,
    val fetchedAtEpochMillis: Long,
    val updatesByVehicleId: Map<String, GtfsRtTripUpdate>,
    val updatesByTripId: Map<String, GtfsRtTripUpdate>,
    val etag: String?        = null,
    val contentLength: Long? = null,
)
