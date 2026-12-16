package com.feraxhp.tlr.ui.screens

import kotlin.math.pow
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import com.feraxhp.ktheme.colors.rememberHarmonizedColorRole
import com.feraxhp.navigation.LocalNavigator
import com.feraxhp.ktheme.LocalThemeIsDark
import com.feraxhp.navigation.pop

import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.util.DpPadding
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position

import com.feraxhp.tlr.map.location.rememberUserLocationController
import com.feraxhp.tlr.ui.components.map.BoardedBusSuggestionPill
import com.feraxhp.tlr.ui.components.map.TransitSelectionOverlay
import com.feraxhp.tlr.ui.components.map.TransitSyncStatusPill
import com.feraxhp.tlr.ui.components.map.LiveFeedFreshnessPill
import com.feraxhp.tlr.ui.components.map.FollowingBusPill
import com.feraxhp.tlr.ui.components.map.MapTopAppBar
import com.feraxhp.tlr.map.location.rememberIsOnline
import com.feraxhp.tlr.map.style.INTERACTIVE_LIVE_BUS_LAYER_IDS
import com.feraxhp.tlr.map.style.INTERACTIVE_TRANSIT_LAYER_IDS
import com.feraxhp.tlr.map.style.INTERACTIVE_TM_LAYER_IDS
import com.feraxhp.tlr.map.style.DefaultParkGreenSeed
import com.feraxhp.tlr.map.style.TransitOverlayConfig
import com.feraxhp.tlr.map.style.LiveBusLayers
import com.feraxhp.tlr.map.style.TransitColors
import com.feraxhp.tlr.map.style.TransitLayers
import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.transit.SelectionCameraBounds
import com.feraxhp.tlr.transit.InspectedRouteStop
import com.feraxhp.tlr.transit.ActiveJourneyStop
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.viewModel.LocalMapVM
import com.feraxhp.tlr.map.MaterialMapStyle
import com.feraxhp.tlr.map.TileSourceConfig
import com.feraxhp.tlr.map.BogotaMapConfig


private val STOP_HIT_SLOP             = 18.dp
private val TOP_CONTROLS_OFFSET       = 68.dp
private val CAMERA_TOP_FIT_PADDING    = 124.dp
private const val SINGLE_STOP_FIT_DEG = 0.0022 // ~240m radius (~zoom 15.4)
private const val STOP_FOCUS_DEG      = 0.0014 // ~155m radius (~zoom 16.0)
private const val USER_FOCUS_DEG      = 0.0018 // ~200m radius (~zoom 15.7)
private const val MIN_POINT_FIT_DEG   = 0.0005
private const val BASE_FOCUS_ZOOM     = 15.4
private const val PITCH_3D_THRESHOLD  = 10.0
private const val PITCH_3D_ANGLE      = 52.0
private const val EMPTY_GEOJSON       = """{"type":"FeatureCollection","features":[]}"""

/**
 * Full-screen edge-to-edge interactive map of Bogotá styled with Material Design 3 colors.
 *
 * Uses an OpenMapTiles-compatible vector style driven by [MaterialTheme.colorScheme] and
 * `ktheme`-harmonized color roles for parks, TransMilenio architectural areas, SITP stops,
 * and live zoom-scaled user location, layered with a floating 3-pill top app bar with live
 * transit search, TM-only filtering when starting from a TransMilenio station, auto-fit
 * camera framing, and sync/offline status feedback.
 */
@Composable
fun MapScreen(
    modifier: Modifier = Modifier,
    tileSource: TileSourceConfig = BogotaMapConfig.defaultTileSource,
) {
    val mapVM              = LocalMapVM.current
    val navigator          = LocalNavigator.current
    val locationController = rememberUserLocationController()
    val isOnline           = rememberIsOnline()

    val syncState by mapVM.syncState.collectAsStateWithLifecycle()
    val transitBundle by mapVM.geoJsonBundle.collectAsStateWithLifecycle()
    val selectionState by mapVM.selectionState.collectAsStateWithLifecycle()
    val selectionGeoJson by mapVM.selectionGeoJson.collectAsStateWithLifecycle()
    val liveBusState by mapVM.liveBusState.collectAsStateWithLifecycle()
    val liveBusGeoJson by mapVM.liveBusGeoJson.collectAsStateWithLifecycle()
    val showSitpZones by mapVM.showSitpZones.collectAsStateWithLifecycle()
    val showTrunkLines by mapVM.showTrunkLines.collectAsStateWithLifecycle()
    val searchQuery by mapVM.searchQuery.collectAsStateWithLifecycle()
    val searchResults by mapVM.searchResults.collectAsStateWithLifecycle()
    val nearbyStops by mapVM.nearbyStops.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapVM) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapVM.setRealtimePollingActive(true)
                Lifecycle.Event.ON_STOP  -> mapVM.setRealtimePollingActive(false)
                else                     -> Unit
            }
        }
        mapVM.setRealtimePollingActive(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapVM.setRealtimePollingActive(false)
        }
    }

    val coroutineScope   = rememberCoroutineScope()
    val colorScheme      = MaterialTheme.colorScheme
    val isDark           = LocalThemeIsDark.current.value
    val parkRole         = rememberHarmonizedColorRole(seed = DefaultParkGreenSeed)
    val tmRole           = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.colorSeed)
    val platformRole     = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.platformColorSeed)
    val buildingRole     = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.buildingColorSeed)
    val tunnelRole       = rememberHarmonizedColorRole(seed = TransitOverlayConfig.TransMilenio.tunnelColorSeed)
    val sitpRole         = rememberHarmonizedColorRole(seed = TransitOverlayConfig.Sitp.colorSeed)
    val userLocationRole = rememberHarmonizedColorRole(seed = TransitOverlayConfig.UserLocation.colorSeed)
    val transferRole     = rememberHarmonizedColorRole(seed = TransitOverlayConfig.Selection.transferHighlightSeed)
    val originZoneRole   = rememberHarmonizedColorRole(seed = TransitOverlayConfig.Selection.originZoneSeed)
    val loadColor        = MaterialMapStyle.loadBackgroundColor(colorScheme, isDark)

    var sheetHeightDp             by remember { mutableStateOf(0.dp) }
    var isSearchActive            by remember { mutableStateOf(false) }
    var askedLocationOnEnter      by rememberSaveable { mutableStateOf(false) }
    var pendingCenterOnUser       by remember { mutableStateOf(false) }
    var needsRouteRecenter        by remember { mutableStateOf(false) }
    var isMapReadyToMount         by remember { mutableStateOf(false) }
    var detailLayersStage         by remember { mutableIntStateOf(0) }

    val isTmOnlyMode        by rememberUpdatedState(selectionState.isTmOnlyMode)
    val isPointSearchActive by rememberUpdatedState(selectionState.pointSearch.isActive)
    val activePickingRole   by rememberUpdatedState(selectionState.pointSearch.activePickingRole)

    // Let the navigation transition paint its initial chrome frames before initializing native
    // MapLibre GL, then progressively feed close-zoom detail GeoJSON layers so initial zoom
    // stays fluid without blocking the main thread on 7,400+ invisible SITP stops.
    LaunchedEffect(Unit) {
        withFrameNanos {}
        withFrameNanos {}
        isMapReadyToMount = true
        delay(180.milliseconds)
        detailLayersStage = 1
        delay(220.milliseconds)
        detailLayersStage = 2
    }

    // Prompt gently once when opening the map after initial render settles.
    LaunchedEffect(isMapReadyToMount) {
        if (!isMapReadyToMount) return@LaunchedEffect
        if (!askedLocationOnEnter && !locationController.hasPermission) {
            delay(350.milliseconds)
            askedLocationOnEnter = true
            locationController.requestPermission()
        }
    }

    // Publish live precise coordinates to MapVM so empty search ranks nearby stations.
    LaunchedEffect(locationController.location) {
        mapVM.updateUserLocation(locationController.location)
    }

    val userLocationGeoJson = remember(locationController.location) {
        buildUserLocationGeoJson(locationController.location)
    }

    val transitColors = remember(
        tmRole,
        platformRole,
        buildingRole,
        tunnelRole,
        sitpRole,
        userLocationRole,
        transferRole,
        originZoneRole,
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
            selectedHighlight = colorScheme.primary,
            transferHighlight = transferRole.color,
            originZone = originZoneRole.color,
            sitp = sitpRole.color,
            userLocation = userLocationRole.color,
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

    val shouldLoadDetailedStations = (detailLayersStage >= 1) || selectionState.hasSelection
    val shouldLoadSitpStops        = (detailLayersStage >= 2) || selectionState.hasSelection
    val shouldMountLiveBusLayers   = liveBusState.isTrackingActive || liveBusState.buses.isNotEmpty()

    val mapState = rememberMapState(
        baseStyle = baseStyle,
        initialCameraPosition = BogotaMapConfig.initialCameraPosition,
    ) {
        TransitLayers(
            bundle = transitBundle,
            colors = transitColors,
            isDark = isDark,
            showSitpZones = showSitpZones,
            showTrunkLines = showTrunkLines,
            showSitpStops = !selectionState.isTmOnlyMode,
            loadDetailedStations = shouldLoadDetailedStations,
            loadSitpStops = shouldLoadSitpStops,
            userLocationGeoJson = userLocationGeoJson,
            selectionBundle = selectionGeoJson,
            selectedTmStationKeys = selectionState.selectedTmStationKeys,
            transferTmStationKeys = selectionState.transferTmStationKeys,
        )

        if (shouldMountLiveBusLayers) {
            LiveBusLayers(
                bundle = liveBusGeoJson,
                dotHaloColor = transitColors.dotHalo,
                labelTextColor = colorScheme.onSurface,
                selectedHaloColor = colorScheme.primary,
            )
        }
    }

    val cameraFitAnimation = remember {
        CameraAnimation.Ease(from = CameraAnimation.Ease.Standard) {
            duration = 480.milliseconds
        }
    }

    val mapInteractions = remember(mapState, mapVM, coroutineScope) {
        MapInteractions(MapInteractions.Standard) {
            callbacks {
                click {
                    onEvent { event ->
                        if (isPointSearchActive && (activePickingRole != null)) {
                            val pos = event.position
                            if (pos != null) {
                                mapVM.onMapPointSelected(pos.longitude, pos.latitude)
                                return@onEvent ClickResult.Consume
                            }
                        }

                        val offset = event.screenOffset
                        val hitBox = DpRect(
                            left = offset.x - STOP_HIT_SLOP,
                            top = offset.y - STOP_HIT_SLOP,
                            right = offset.x + STOP_HIT_SLOP,
                            bottom = offset.y + STOP_HIT_SLOP,
                        )
                        val queryLayers = if (isTmOnlyMode) {
                            INTERACTIVE_TM_LAYER_IDS
                        } else {
                            INTERACTIVE_TRANSIT_LAYER_IDS
                        }
                        coroutineScope.launch {
                            // 1. Prioritize tapping any live 3D bus / badge above underlying stops.
                            val busFeatures = mapState.queryRenderedFeatures(
                                rect = hitBox,
                                layerIds = INTERACTIVE_LIVE_BUS_LAYER_IDS,
                            )
                            val vehicleId = busFeatures.firstNotNullOfOrNull { feature ->
                                feature.properties?.get("vehicleId")?.jsonPrimitive?.contentOrNull
                            }
                            if (vehicleId != null) {
                                mapVM.selectLiveBus(vehicleId)
                                return@launch
                            }

                            // 2. Otherwise check stations and stops underneath.
                            val features = mapState.queryRenderedFeatures(
                                rect = hitBox,
                                layerIds = queryLayers,
                            )
                            val stopKey = features.firstNotNullOfOrNull { feature ->
                                val props = feature.properties ?: return@firstNotNullOfOrNull null
                                props["stationKey"]?.jsonPrimitive?.contentOrNull
                                    ?: props["stopKey"]?.jsonPrimitive?.contentOrNull
                            }
                            if (stopKey != null) {
                                mapVM.clearSelectedLiveBus()
                                mapVM.onStopTapped(stopKey)
                            }
                        }
                        ClickResult.Pass
                    }
                }
                longClick {
                    onEvent { event ->
                        val pos = event.position
                        if (pos != null) {
                            mapVM.onMapPointSelected(pos.longitude, pos.latitude)
                            ClickResult.Consume
                        } else {
                            ClickResult.Pass
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(loadColor),
    ) {
        val screenHeight = maxHeight

        fun computeBottomFitPadding(sheetVisible: Boolean, hasSelection: Boolean): Dp {
            if (!sheetVisible) return if (hasSelection) 84.dp else 28.dp
            val estimated = if (sheetHeightDp > 0.dp) {
                sheetHeightDp
            } else {
                (screenHeight * 0.46f).coerceIn(300.dp, 440.dp)
            }
            return estimated.coerceAtMost(screenHeight * 0.56f) + 24.dp
        }

        fun focusCoordinates(lon: Double, lat: Double, deltaDeg: Double) {
            coroutineScope.launch {
                val bottomPad = computeBottomFitPadding(
                    sheetVisible = selectionState.isSheetVisible,
                    hasSelection = selectionState.hasSelection,
                )
                val targetBox = BoundingBox(
                    west = lon - deltaDeg,
                    south = lat - deltaDeg,
                    east = lon + deltaDeg,
                    north = lat + deltaDeg,
                )
                mapState.animateCameraToBounds(
                    boundingBox = targetBox,
                    fit = CameraFit(
                        bearing = mapState.cameraPosition.bearing,
                        pitch = mapState.cameraPosition.pitch,
                        cameraPadding = DpPadding.Zero,
                        fitPadding = DpPadding(
                            left = 44.dp,
                            top = CAMERA_TOP_FIT_PADDING,
                            right = 68.dp,
                            bottom = bottomPad,
                        ),
                    ),
                    animation = cameraFitAnimation,
                )
            }
        }

        // Complete a pending recenter-on-user action as soon as the first GPS fix arrives.
        LaunchedEffect(pendingCenterOnUser, locationController.location) {
            val loc = locationController.location
            if (pendingCenterOnUser && (loc != null)) {
                pendingCenterOnUser = false
                focusCoordinates(loc.longitude, loc.latitude, USER_FOCUS_DEG)
            }
        }

        fun fitSelectionBounds(targetBounds: SelectionCameraBounds) {
            coroutineScope.launch {
                val bottomPad = computeBottomFitPadding(
                    sheetVisible = selectionState.isSheetVisible,
                    hasSelection = selectionState.hasSelection,
                )
                val fit = CameraFit(
                    bearing = mapState.cameraPosition.bearing,
                    pitch = mapState.cameraPosition.pitch,
                    cameraPadding = DpPadding.Zero,
                    fitPadding = DpPadding(
                        left = 44.dp,
                        top = CAMERA_TOP_FIT_PADDING,
                        right = 68.dp,
                        bottom = bottomPad,
                    ),
                )
                val targetBox = if (targetBounds.isSinglePoint) {
                    val centerLon   = (targetBounds.minLon + targetBounds.maxLon) * 0.5
                    val centerLat   = (targetBounds.minLat + targetBounds.maxLat) * 0.5
                    val currentZoom = mapState.cameraPosition.zoom
                    val zoomScale   = if (currentZoom > BASE_FOCUS_ZOOM) {
                        2.0.pow(BASE_FOCUS_ZOOM - currentZoom)
                    } else {
                        1.0
                    }
                    val delta = (SINGLE_STOP_FIT_DEG * zoomScale).coerceIn(MIN_POINT_FIT_DEG, SINGLE_STOP_FIT_DEG)
                    BoundingBox(
                        west = centerLon - delta,
                        south = centerLat - delta,
                        east = centerLon + delta,
                        north = centerLat + delta,
                    )
                } else {
                    BoundingBox(
                        west = targetBounds.minLon,
                        south = targetBounds.minLat,
                        east = targetBounds.maxLon,
                        north = targetBounds.maxLat,
                    )
                }
                needsRouteRecenter = false
                mapState.animateCameraToBounds(
                    boundingBox = targetBox,
                    fit = fit,
                    animation = cameraFitAnimation,
                )
            }
        }

        // Auto-frame the active station, route, journey, or inspected route above the sheet
        // (radius slider tweaks keep the user's current zoom & pan and highlight "Centrar ruta").
        val bounds = selectionState.cameraBounds
        LaunchedEffect(bounds?.key) {
            if (bounds == null) {
                needsRouteRecenter = false
                return@LaunchedEffect
            }
            fitSelectionBounds(bounds)
        }

        // Release Follow Bus mode immediately whenever the user drags or zooms the map manually.
        LaunchedEffect(
            liveBusState.followedVehicleId,
            mapState.isCameraMoving,
            mapState.cameraMoveReason,
        ) {
            if (
                (liveBusState.followedVehicleId != null) &&
                mapState.isCameraMoving &&
                (mapState.cameraMoveReason == CameraMoveReason.Gesture)
            ) {
                mapVM.stopFollowingLiveBus()
            }
        }

        // Smoothly keep the camera centered on the followed bus while preserving user zoom.
        val followedBus = liveBusState.followedBus
        LaunchedEffect(followedBus?.vehicleId, followedBus?.displayLon, followedBus?.displayLat) {
            val bus = followedBus ?: return@LaunchedEffect
            val bottomPad = computeBottomFitPadding(
                sheetVisible = selectionState.isSheetVisible,
                hasSelection = selectionState.hasSelection,
            )
            val targetZoom = if (mapState.cameraPosition.zoom < 14.8) 15.6 else null
            mapState.animateCamera(
                update = CameraUpdate(
                    center = Position(longitude = bus.displayLon, latitude = bus.displayLat),
                    zoom = targetZoom,
                    padding = DpPadding(
                        left = 24.dp,
                        top = CAMERA_TOP_FIT_PADDING * 0.5f,
                        right = 56.dp,
                        bottom = bottomPad,
                    ),
                ),
                animation = CameraAnimation.Ease(from = CameraAnimation.Ease.Standard) {
                    duration = 650.milliseconds
                },
            )
        }

        fun focusStopFromTimeline(stop: InspectedRouteStop) {
            val lon = stop.longitude ?: return
            val lat = stop.latitude ?: return
            focusCoordinates(lon, lat, STOP_FOCUS_DEG)
        }

        fun focusActiveJourneyStop(stop: ActiveJourneyStop) {
            val lon = stop.longitude ?: return
            val lat = stop.latitude ?: return
            focusCoordinates(lon, lat, STOP_FOCUS_DEG)
        }

        fun focusLiveBus(bus: LiveBusState) {
            mapVM.selectLiveBus(bus.vehicleId)
            focusCoordinates(bus.displayLon, bus.displayLat, STOP_FOCUS_DEG)
        }

        fun onMyLocationClick() {
            when {
                !locationController.hasPermission -> {
                    pendingCenterOnUser = true
                    locationController.requestPermission()
                }
                !locationController.isLocationEnabled -> {
                    pendingCenterOnUser = true
                    locationController.openLocationSettings()
                }
                locationController.location != null -> {
                    val loc = locationController.location
                    focusCoordinates(loc.longitude, loc.latitude, USER_FOCUS_DEG)
                }
                else -> {
                    pendingCenterOnUser = true
                }
            }
        }

        fun onUseMyLocationAsOriginClick() {
            when {
                !locationController.hasPermission -> {
                    locationController.requestPermission()
                    mapVM.useMyLocationAsOrigin()
                }
                !locationController.isLocationEnabled -> {
                    locationController.openLocationSettings()
                    mapVM.useMyLocationAsOrigin()
                }
                else -> {
                    mapVM.useMyLocationAsOrigin()
                }
            }
        }

        if (isMapReadyToMount) {
            MaplibreMap(
                modifier = Modifier.fillMaxSize(),
                state = mapState,
                cameraConstraints = BogotaMapConfig.cameraConstraints,
                interactions = mapInteractions,
                uiOptions = uiOptions,
                overlay = { include(MapOverlay.None) },
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = TOP_CONTROLS_OFFSET, end = 72.dp),
        ) {
            TransitSyncStatusPill(
                syncState = syncState,
                onRetry = mapVM::forceRefresh,
                isOnline = isOnline,
            )

            LiveFeedFreshnessPill(
                feedState = liveBusState,
                onTogglePause = mapVM::toggleRealtimePaused,
                onRefreshClick = mapVM::refreshLiveBusesNow,
                isOnline = isOnline,
            )

            val activeFollowedBus = liveBusState.followedBus
            AnimatedVisibility(
                visible = activeFollowedBus != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                activeFollowedBus?.let { bus ->
                    FollowingBusPill(
                        bus = bus,
                        onOpenBusDetail = { mapVM.selectLiveBus(bus.vehicleId) },
                        onStopFollowing = mapVM::stopFollowingLiveBus,
                    )
                }
            }

            val detectedBoarded = liveBusState.detectedBoardedBus
            AnimatedVisibility(
                visible = (detectedBoarded != null) && (activeFollowedBus == null),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                detectedBoarded?.let { detected ->
                    BoardedBusSuggestionPill(
                        detected = detected,
                        onFollow = { mapVM.followLiveBus(detected.bus.vehicleId) },
                        onDismiss = { mapVM.dismissBoardedBusSuggestion(detected.bus.vehicleId) },
                    )
                }
            }

            AnimatedVisibility(
                visible = locationController.hasCoarseOnly && !locationController.hasPermission,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = locationController.requestPermission)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationDisabled,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Activar ubicación precisa",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            val pickingRole = selectionState.pointSearch.activePickingRole
            AnimatedVisibility(
                visible = selectionState.pointSearch.isActive && (pickingRole != null),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val isOriginPick = pickingRole == PointSearchRole.ORIGIN
                val pillColor    = if (isOriginPick) transitColors.originZone else transitColors.sitp
                Surface(
                    shape = CircleShape,
                    color = pillColor,
                    contentColor = Color.White,
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PinDrop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (isOriginPick) {
                                "Toca el mapa para fijar el origen"
                            } else {
                                "Toca el mapa para fijar el destino"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(onClick = mapVM::cancelPickingPoint),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancelar selección",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !isSearchActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = TOP_CONTROLS_OFFSET, end = 14.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MapLayerToggleButton(
                    checked = showSitpZones,
                    onToggle = mapVM::toggleSitpZones,
                    checkedIcon = Icons.Rounded.Layers,
                    uncheckedIcon = Icons.Outlined.Layers,
                    contentDescription = if (showSitpZones) "Ocultar zonas SITP" else "Mostrar zonas SITP",
                )

                MapLayerToggleButton(
                    checked = showTrunkLines,
                    onToggle = mapVM::toggleTrunkLines,
                    checkedIcon = Icons.Rounded.Route,
                    uncheckedIcon = Icons.Outlined.Route,
                    contentDescription = if (showTrunkLines) "Ocultar troncales" else "Mostrar troncales",
                )

            val locationReady = locationController.hasPermission && locationController.isLocationEnabled
            val locationIcon  = when {
                !locationReady                       -> Icons.Rounded.LocationDisabled
                locationController.location != null  -> Icons.Rounded.MyLocation
                else                                 -> Icons.Rounded.LocationSearching
            }
            MapLayerToggleButton(
                checked = locationReady && (locationController.location != null),
                onToggle = ::onMyLocationClick,
                checkedIcon = locationIcon,
                uncheckedIcon = locationIcon,
                contentDescription = "Mi ubicación",
            )

            MapLayerToggleButton(
                checked = selectionState.pointSearch.isActive,
                onToggle = mapVM::togglePointSearchMode,
                checkedIcon = Icons.Rounded.PinDrop,
                uncheckedIcon = Icons.Outlined.PinDrop,
                contentDescription = "Buscar rutas por zonas",
            )

            val is3dTilted = mapState.cameraPosition.pitch >= PITCH_3D_THRESHOLD
            MapCameraDimensionButton(
                is3d = is3dTilted,
                onToggle = {
                    val targetPitch = if (is3dTilted) 0.0 else PITCH_3D_ANGLE
                    coroutineScope.launch {
                        mapState.animateCamera(
                            update = CameraUpdate(pitch = targetPitch),
                            animation = CameraAnimation.Ease(from = CameraAnimation.Ease.Standard) {
                                duration = 380.milliseconds
                            },
                        )
                    }
                },
            )

                AnimatedVisibility(
                    visible = bounds != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    MapLayerToggleButton(
                        checked = needsRouteRecenter,
                        onToggle = { bounds?.let(::fitSelectionBounds) },
                        checkedIcon = Icons.Rounded.CenterFocusStrong,
                        uncheckedIcon = Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Centrar ruta",
                    )
                }
            }
        }

        TransitSelectionOverlay(
            selectionState = selectionState,
            liveBusState = liveBusState,
            transferAccentColor = transitColors.transferHighlight,
            originZoneColor = transitColors.originZone,
            sitpColor = transitColors.sitp,
            onTogglePinRoute = mapVM::togglePinRoute,
            onToggleShowAllRoutes = mapVM::toggleShowAllSingleStopRoutes,
            onSelectJourney = mapVM::selectJourney,
            onCloseActiveJourney = mapVM::closeActiveJourney,
            onSelectActiveJourneyLegRoute = mapVM::selectActiveJourneyLegRoute,
            onFocusActiveJourneyStop = ::focusActiveJourneyStop,
            onFocusLiveBus = ::focusLiveBus,
            onCenterLiveBus = { bus -> focusCoordinates(bus.displayLon, bus.displayLat, STOP_FOCUS_DEG) },
            onToggleFollowLiveBus = { bus -> mapVM.toggleFollowLiveBus(bus.vehicleId) },
            onCloseLiveBusDetail = mapVM::clearSelectedLiveBus,
            onOpenRouteDetail = mapVM::openRouteDetail,
            onCloseRouteDetail = mapVM::closeRouteDetail,
            onFocusRouteStop = ::focusStopFromTimeline,
            onToggleStopPreservingInspection = mapVM::toggleStopPreservingInspection,
            onClearPinnedRoutes = mapVM::clearPinnedRoutes,
            onRemoveStop = mapVM::removeSelectedStop,
            onReorderStop = mapVM::reorderSelectedStop,
            onReverseStopOrder = mapVM::reverseStopOrder,
            onSitpDestinationRadiusChange = { radius ->
                needsRouteRecenter = true
                mapVM.setSitpDestinationRadius(radius)
            },
            onUseMyLocationAsOrigin = ::onUseMyLocationAsOriginClick,
            onPickPointOnMap = mapVM::startPickingPoint,
            onClearPoint = mapVM::clearPointAnchor,
            onOriginPointRadiusChange = { radius ->
                needsRouteRecenter = true
                mapVM.setOriginPointRadius(radius)
            },
            onDestinationPointRadiusChange = { radius ->
                needsRouteRecenter = true
                mapVM.setDestinationPointRadius(radius)
            },
            onSwapPointAnchors = mapVM::swapPointAnchors,
            onClearSelection = mapVM::clearSelection,
            onDismissSheet = mapVM::dismissSheet,
            onShowSheet = mapVM::showSheet,
            onSheetHeightChanged = { sheetHeightDp = it },
        )

        // Semi-transparent scrim blocking taps behind the search overlay and closing it on tap outside.
        AnimatedVisibility(
            visible = isSearchActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            isSearchActive = false
                            mapVM.clearSearchQuery()
                        },
                    ),
            )
        }

        // Floating 3-pill top app bar rendered on top so its search dropdown sits above map controls.
        val barTitle = when {
            selectionState.pointSearch.isActive -> "Mapa · Zonas"
            selectionState.isTmOnlyMode         -> "Mapa · TM"
            else                                -> "Mapa"
        }
        MapTopAppBar(
            title = barTitle,
            isSearchActive = isSearchActive,
            searchQuery = searchQuery,
            searchResults = searchResults,
            nearbyStops = nearbyStops,
            isTmOnlyMode = selectionState.isTmOnlyMode,
            onBackClick = { navigator.pop() },
            onOpenSearch = { isSearchActive = true },
            onCloseSearch = {
                isSearchActive = false
                mapVM.clearSearchQuery()
            },
            onSearchQueryChange = mapVM::updateSearchQuery,
            onSelectStop = mapVM::onStopTapped,
            onSelectRoute = mapVM::openRouteDetail,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 8.dp, end = 12.dp),
        )
    }
}

private fun buildUserLocationGeoJson(location: UserLocation?): String {
    if (location == null) return EMPTY_GEOJSON
    if (!location.longitude.isFinite() || !location.latitude.isFinite()) return EMPTY_GEOJSON
    return """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[${location.longitude},${location.latitude}]},"properties":{}}]}"""
}

@Composable
private fun MapLayerToggleButton(
    checked: Boolean,
    onToggle: () -> Unit,
    checkedIcon: ImageVector,
    uncheckedIcon: ImageVector,
    contentDescription: String,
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
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (checked) checkedIcon else uncheckedIcon,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun MapCameraDimensionButton(
    is3d: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = if (is3d) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
    )
    val contentColor by animateColorAsState(
        targetValue = if (is3d) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
    )
    val description = if (is3d) "Cambiar a vista 2D" else "Cambiar a vista 3D"

    Surface(
        checked = is3d,
        onCheckedChange = { onToggle() },
        modifier = modifier
            .size(44.dp)
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = if (is3d) "3D" else "2D",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
