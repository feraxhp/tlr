package com.feraxhp.tlr.viewModel.map

import kotlinx.coroutines.flow.StateFlow

import com.feraxhp.tlr.transit.MIN_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.MAX_POINT_RADIUS_METERS
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.transit.distanceMeters
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.PointAnchor


private const val POINT_LABEL_NEARBY_LIMIT = 450.0

/**
 * Handles point-to-point (zone-to-zone) search interactions, anchor picking, walking radius
 * clamping, anchor swapping, and friendly landmark label resolution.
 */
internal class MapPointSearchController(
    private val selection: MapSelectionController,
    private val userLocation: StateFlow<UserLocation?>,
    private val stopDirectory: StateFlow<TransitStopDirectory>,
    private val onClearFavoritePointers: () -> Unit,
) {
    /**
     * Toggles point-to-point search mode. When enabled with a live GPS fix already available,
     * automatically binds origin to `"Mi ubicación"` and prepares the map to pick destination.
     */
    fun togglePointSearchMode() {
        onClearFavoritePointers()
        selection.updateInput { current ->
            if (current.pointSearchActive) {
                SelectionInput()
            } else {
                val hasGps = userLocation.value != null
                SelectionInput(
                    pointSearchActive = true,
                    usesMyLocationForOrigin = hasGps,
                    activePickingRole = if (hasGps) PointSearchRole.DESTINATION else PointSearchRole.ORIGIN,
                    isSheetDismissed = false,
                )
            }
        }
    }

    /**
     * Uses a known transit stop's coordinates and name as the next point anchor while
     * point-to-point mode is active.
     */
    fun selectStopAsPoint(stopKey: String) {
        val stop = stopDirectory.value.resolveStop(stopKey) ?: return
        onMapPointSelected(
            longitude = stop.longitude,
            latitude = stop.latitude,
            explicitLabel = stop.name,
        )
    }

    /**
     * Places a point-to-point origin or destination pin at `(longitude, latitude)` from either
     * a map tap while picking or a long-press anywhere on the map.
     */
    fun onMapPointSelected(
        longitude: Double,
        latitude: Double,
        explicitLabel: String? = null,
    ) {
        if (!longitude.isFinite() || !latitude.isFinite()) return
        onClearFavoritePointers()
        val label = explicitLabel?.takeIf { it.isNotBlank() }
            ?: resolveFriendlyPointLabel(longitude, latitude, stopDirectory.value)
        val anchor = PointAnchor(
            longitude = longitude,
            latitude = latitude,
            label = label,
            isMyLocation = false,
        )

        selection.updateInput { current ->
            val hasOrigin = (current.originPoint != null) ||
                (current.usesMyLocationForOrigin && (userLocation.value != null))
            val targetRole = when {
                !current.pointSearchActive        -> PointSearchRole.ORIGIN
                current.activePickingRole != null -> current.activePickingRole
                !hasOrigin                        -> PointSearchRole.ORIGIN
                else                              -> PointSearchRole.DESTINATION
            }

            if (targetRole == PointSearchRole.ORIGIN) {
                val nextPicking = if (current.destinationPoint == null) {
                    PointSearchRole.DESTINATION
                } else {
                    null
                }
                current.copy(
                    selectedStopKeys = emptyList(),
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                    pointSearchActive = true,
                    originPoint = anchor,
                    usesMyLocationForOrigin = false,
                    activePickingRole = nextPicking,
                    isSheetDismissed = false,
                )
            } else {
                current.copy(
                    selectedStopKeys = emptyList(),
                    pinnedRouteIds = emptySet(),
                    showAllSingleStopRoutes = false,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                    pointSearchActive = true,
                    destinationPoint = anchor,
                    activePickingRole = null,
                    isSheetDismissed = false,
                )
            }
        }
    }

    /**
     * Binds the point-to-point origin dynamically to the user's live GPS location.
     */
    fun useMyLocationAsOrigin() {
        selection.updateInput { current ->
            val nextPicking = if (current.destinationPoint == null) {
                PointSearchRole.DESTINATION
            } else {
                null
            }
            current.copy(
                selectedStopKeys = emptyList(),
                pinnedRouteIds = emptySet(),
                showAllSingleStopRoutes = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                inspectedRouteId = null,
                pointSearchActive = true,
                originPoint = null,
                usesMyLocationForOrigin = true,
                activePickingRole = nextPicking,
                isSheetDismissed = false,
            )
        }
    }

    /**
     * Activates map-picking mode for [role] and temporarily hides the sheet so the full map
     * canvas is visible for tapping the exact spot.
     */
    fun startPickingPoint(role: PointSearchRole) {
        selection.updateInput { current ->
            current.copy(
                pointSearchActive = true,
                activePickingRole = role,
                inspectedRouteId = null,
                isSheetDismissed = true,
            )
        }
    }

    fun cancelPickingPoint() {
        selection.updateInput { current ->
            current.copy(
                activePickingRole = null,
                isSheetDismissed = false,
            )
        }
    }

    fun clearPointAnchor(role: PointSearchRole) {
        selection.updateInput { current ->
            when (role) {
                PointSearchRole.ORIGIN -> current.copy(
                    originPoint = null,
                    usesMyLocationForOrigin = false,
                    activePickingRole = PointSearchRole.ORIGIN,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                )
                PointSearchRole.DESTINATION -> current.copy(
                    destinationPoint = null,
                    activePickingRole = PointSearchRole.DESTINATION,
                    selectedJourneyIds = emptySet(),
                    activeJourneyId = null,
                    activeJourneyLegRoutes = emptyMap(),
                    inspectedRouteId = null,
                )
            }
        }
    }

    fun setOriginPointRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS)
        selection.updateInput { current ->
            if (current.originRadiusMeters == clamped) {
                current
            } else {
                current.copy(originRadiusMeters = clamped)
            }
        }
    }

    fun setDestinationPointRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(MIN_POINT_RADIUS_METERS, MAX_POINT_RADIUS_METERS)
        selection.updateInput { current ->
            if (current.destinationRadiusMeters == clamped) {
                current
            } else {
                current.copy(destinationRadiusMeters = clamped)
            }
        }
    }

    /**
     * Swaps origin and destination anchors (and their radii) in point-to-point mode,
     * freezing a live GPS origin into a concrete destination anchor when swapped.
     */
    fun swapPointAnchors() {
        selection.updateInput { current ->
            if (!current.pointSearchActive) return@updateInput current
            val effectiveOrigin = if (current.usesMyLocationForOrigin) {
                userLocation.value?.let { loc ->
                    PointAnchor(
                        longitude = loc.longitude,
                        latitude = loc.latitude,
                        label = "Mi ubicación",
                        isMyLocation = false,
                    )
                } ?: current.originPoint
            } else {
                current.originPoint
            }
            if ((effectiveOrigin == null) && (current.destinationPoint == null)) return@updateInput current

            current.copy(
                originPoint = current.destinationPoint,
                destinationPoint = effectiveOrigin,
                originRadiusMeters = current.destinationRadiusMeters,
                destinationRadiusMeters = current.originRadiusMeters,
                usesMyLocationForOrigin = false,
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                inspectedRouteId = null,
            )
        }
    }
}

/**
 * Generates a friendly neighborhood/landmark label for an arbitrary tapped map coordinate
 * using the closest known TransMilenio station or SITP stop within [POINT_LABEL_NEARBY_LIMIT].
 */
private fun resolveFriendlyPointLabel(
    longitude: Double,
    latitude: Double,
    directory: TransitStopDirectory,
): String {
    var bestName: String? = null
    var bestDist          = POINT_LABEL_NEARBY_LIMIT

    directory.tmStationsByKey.values.forEach { stop ->
        val dist = distanceMeters(longitude, latitude, stop.longitude, stop.latitude)
        if (dist < bestDist) {
            bestDist = dist
            bestName = stop.name
        }
    }
    directory.sitpStopsByKey.values.forEach { stop ->
        val dist = distanceMeters(longitude, latitude, stop.longitude, stop.latitude)
        if (dist < bestDist) {
            bestDist = dist
            bestName = stop.name.ifBlank { stop.stop.cenefa }
        }
    }

    return if (bestName != null) "Cerca de $bestName" else "Punto en el mapa"
}
