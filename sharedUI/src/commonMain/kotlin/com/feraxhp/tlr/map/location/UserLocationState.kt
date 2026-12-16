package com.feraxhp.tlr.map.location

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable


/**
 * Single precise geographic fix representing the user's current position on the map.
 */
@Immutable
data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float? = null,
    val speedMetersPerSecond: Float? = null,
    val bearingDegrees: Float? = null,
)

/**
 * Platform-backed controller exposing live precise user location, permission status,
 * device location toggle state, and actions to request precise permission or open settings.
 */
@Immutable
data class UserLocationController(
    val location: UserLocation?,
    val hasPermission: Boolean,
    val hasCoarseOnly: Boolean,
    val isLocationEnabled: Boolean,
    val requestPermission: () -> Unit,
    val openLocationSettings: () -> Unit,
)

/**
 * Remembers and manages lifecycle-aware precise location updates and runtime permission state.
 */
@Composable
expect fun rememberUserLocationController(): UserLocationController
