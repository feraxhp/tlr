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
import androidx.compose.material.icons.outlined.PedalBike
import androidx.compose.material.icons.rounded.PedalBike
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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.blur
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
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position

import com.feraxhp.tlr.map.location.rememberUserLocationController
import com.feraxhp.tlr.ui.components.map.FavoriteContextMenuOverlay
import com.feraxhp.tlr.ui.components.map.FavoriteContextMenuRequest
import com.feraxhp.tlr.ui.components.map.BoardedBusSuggestionPill
import com.feraxhp.tlr.ui.components.map.TransitSelectionOverlay
import com.feraxhp.tlr.ui.components.map.InactiveLiveRoutesPill
import com.feraxhp.tlr.ui.components.map.GtfsOutdatedWarningPill
import com.feraxhp.tlr.ui.components.map.TransitSyncStatusPill
import com.feraxhp.tlr.ui.components.map.LiveFeedFreshnessPill
import com.feraxhp.tlr.ui.components.map.CicloviaInfoDialog
import com.feraxhp.tlr.ui.components.map.FollowingBusPill
import com.feraxhp.tlr.ui.components.map.MapTopAppBar
import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.map.location.rememberIsOnline
import com.feraxhp.tlr.map.style.INTERACTIVE_LIVE_BUS_LAYER_IDS
import com.feraxhp.tlr.map.style.INTERACTIVE_TRANSIT_LAYER_IDS
import com.feraxhp.tlr.map.style.INTERACTIVE_TM_LAYER_IDS
import com.feraxhp.tlr.map.style.CicloviaCorridorsLayer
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
import com.feraxhp.tlr.transit.sync.GtfsSyncStatus
import com.feraxhp.tlr.transit.TransitSyncState
import com.feraxhp.tlr.transit.CicloviaOverride
import com.feraxhp.tlr.transit.PointSearchRole
import com.feraxhp.tlr.viewModel.LocalMapVM
import com.feraxhp.tlr.map.buildMapUiOptions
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
    val haptic             = LocalHapticFeedback.current
    val locationController = rememberUserLocationController()
    val isOnline           = rememberIsOnline()

    val syncState by mapVM.syncState.collectAsStateWithLifecycle()
    val gtfsSyncStatus by mapVM.gtfsSyncStatus.collectAsStateWithLifecycle()
    val transitBundle by mapVM.geoJsonBundle.collectAsStateWithLifecycle()
    val selectionState by mapVM.selectionState.collectAsStateWithLifecycle()
    val selectionGeoJson by mapVM.selectionGeoJson.collectAsStateWithLifecycle()
    val liveBusState by mapVM.liveBusState.collectAsStateWithLifecycle()
    val liveBusGeoJson by mapVM.liveBusGeoJson.collectAsStateWithLifecycle()
    val showSitpZones by mapVM.showSitpZones.collectAsStateWithLifecycle()
    val showTrunkLines by mapVM.showTrunkLines.collectAsStateWithLifecycle()
    val mapVisualSettings by mapVM.mapVisualSettings.collectAsStateWithLifecycle()
    val searchQuery by mapVM.searchQuery.collectAsStateWithLifecycle()
    val searchResults by mapVM.searchResults.collectAsStateWithLifecycle()
    val nearbyStops by mapVM.nearbyStops.collectAsStateWithLifecycle()
    val favorites by mapVM.favorites.collectAsStateWithLifecycle()
    val activeFavoriteJourney by mapVM.activeFavoriteJourney.collectAsStateWithLifecycle()
    val recalculatingFavorite by mapVM.recalculatingFavorite.collectAsStateWithLifecycle()
    val cicloviaStatus by mapVM.cicloviaStatus.collectAsStateWithLifecycle()
    val cicloviaCorridorsGeoJson by mapVM.cicloviaCorridorsGeoJson.collectAsStateWithLifecycle()
    val routeOperatingStatuses by mapVM.routeOperatingStatuses.collectAsStateWithLifecycle()
    val favoriteServiceAlerts by mapVM.favoriteServiceAlerts.collectAsStateWithLifecycle()
    val hideOutOfServiceJourneys by mapVM.hideOutOfServiceJourneys.collectAsStateWithLifecycle()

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

    var sheetHeightDp        by remember { mutableStateOf(0.dp) }
    var isSearchActive       by remember { mutableStateOf(false) }
    var showCicloviaDialog   by remember { mutableStateOf(false) }
    var contextMenuRequest   by remember { mutableStateOf<FavoriteContextMenuRequest?>(null) }
    var askedLocationOnEnter by rememberSaveable { mutableStateOf(false) }
    var pendingCenterOnUser  by remember { mutableStateOf(false) }
    var needsRouteRecenter   by remember { mutableStateOf(false) }
    var isMapReadyToMount    by remember { mutableStateOf(false) }
    var controlsEntered      by remember { mutableStateOf(false) }
    var detailLayersStage    by remember { mutableIntStateOf(0) }

    val contextMenuBlur by animateDpAsState(
        targetValue = if (contextMenuRequest != null) 14.dp else 0.dp,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "favorite_context_menu_blur",
    )

    fun openFavoriteContextMenuForCandidate(candidate: FavoriteCandidate) {
        val existing      = mapVM.findMatchingFavorite(candidate)
        val replaceTarget = if (candidate is FavoriteCandidate.Journey) {
            mapVM.recalculatingFavorite.value?.takeIf { it.id != existing?.id }
        } else {
            null
        }
        contextMenuRequest = FavoriteContextMenuRequest(
            candidate = candidate,
            existingFavorite = existing,
            replaceTarget = replaceTarget,
        )
    }

    fun openFavoriteContextMenuForSaved(favorite: TransitFavorite) {
        contextMenuRequest = FavoriteContextMenuRequest(
            candidate = FavoriteCandidate.fromFavorite(favorite),
            existingFavorite = favorite,
            replaceTarget = null,
        )
    }

    val isTmOnlyMode        by rememberUpdatedState(selectionState.isTmOnlyMode)
    val isPointSearchActive by rememberUpdatedState(selectionState.pointSearch.isActive)
    val activePickingRole   by rememberUpdatedState(selectionState.pointSearch.activePickingRole)

    // Let the navigation transition paint its initial chrome frames before initializing native
    // MapLibre GL, then choreograph the floating chrome entrance and progressively feed
    // close-zoom detail GeoJSON layers so initial zoom stays fluid.
    LaunchedEffect(Unit) {
        withFrameNanos {}
        withFrameNanos {}
        isMapReadyToMount = true
        delay(60.milliseconds)
        controlsEntered = true
        delay(120.milliseconds)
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

    // Automatically re-verify transit & GTFS updates when connectivity recovers after being offline.
    var wasOffline by remember { mutableStateOf(!isOnline) }
    LaunchedEffect(isOnline) {
        if (!isOnline) {
            wasOffline = true
        } else if (wasOffline) {
            wasOffline = false
            val needsTransitRetry = syncState is TransitSyncState.Error
            val needsGtfsRetry    = (gtfsSyncStatus is GtfsSyncStatus.OutdatedWarning) ||
                (gtfsSyncStatus is GtfsSyncStatus.Idle)
            if (needsTransitRetry) {
                mapVM.checkTransitUpdates()
            } else if (needsGtfsRetry) {
                mapVM.retryGtfsSync()
            }
        }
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

    val baseStyle = remember(
        colorScheme,
        parkRole.container,
        isDark,
        tileSource,
        mapVisualSettings.show3dBuildings,
    ) {
        MaterialMapStyle.build(
            colorScheme = colorScheme,
            parkGreenContainer = parkRole.container,
            isDark = isDark,
            tileSource = tileSource,
            showBuildings = mapVisualSettings.show3dBuildings,
        )
    }
    val uiOptions = remember(loadColor) {
        buildMapUiOptions(loadColor = loadColor)
    }

    val shouldLoadDetailedStations = (detailLayersStage >= 1) || selectionState.hasSelection
    val shouldLoadSitpStops        = (detailLayersStage >= 2) || selectionState.hasSelection
    val shouldMountLiveBusLayers   = liveBusState.isTrackingActive || liveBusState.buses.isNotEmpty()

    val mapState = rememberMapState(
        baseStyle = baseStyle,
        initialCameraPosition = BogotaMapConfig.initialCameraPosition,
    ) {
        if (cicloviaStatus.isEffectiveActive && cicloviaCorridorsGeoJson.isNotEmpty()) {
            CicloviaCorridorsLayer(
                corridorsGeoJson = cicloviaCorridorsGeoJson,
                isDark = isDark,
            )
        }

        TransitLayers(
            bundle = transitBundle,
            colors = transitColors,
            isDark = isDark,
            showSitpZones = showSitpZones,
            showTrunkLines = showTrunkLines,
            showSitpStops = !selectionState.isTmOnlyMode,
            loadDetailedStations = shouldLoadDetailedStations,
            loadSitpStops = shouldLoadSitpStops,
            visualSettings = mapVisualSettings,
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

    val mapInteractions = remember(mapState, mapVM, coroutineScope, haptic) {
        MapInteractions(MapInteractions.Standard) {
            callbacks {
                click {
                    onEvent { event ->
                        if (isPointSearchActive && (activePickingRole != null)) {
                            val pos = event.position
                            if (pos != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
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
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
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
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                mapVM.clearSelectedLiveBus()
                                mapVM.onStopTapped(stopKey)
                            }
                        }
                        ClickResult.Pass
                    }
                }
                longClick {
                    onEvent { event ->
                        val pos    = event.position
                        val offset = event.screenOffset
                        if (isPointSearchActive) {
                            if (pos != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                mapVM.onMapPointSelected(pos.longitude, pos.latitude)
                                return@onEvent ClickResult.Consume
                            }
                            return@onEvent ClickResult.Pass
                        }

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
                            // 1. Long-pressing a live bus opens the blurred favorites menu for its route.
                            val busFeatures = mapState.queryRenderedFeatures(
                                rect = hitBox,
                                layerIds = INTERACTIVE_LIVE_BUS_LAYER_IDS,
                            )
                            val vehicleId = busFeatures.firstNotNullOfOrNull { feature ->
                                feature.properties?.get("vehicleId")?.jsonPrimitive?.contentOrNull
                            }
                            val hitBus = vehicleId?.let { id ->
                                mapVM.liveBusState.value.buses.firstOrNull { it.vehicleId == id }
                            }
                            if (hitBus != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openFavoriteContextMenuForCandidate(FavoriteCandidate.fromLiveBus(hitBus))
                                return@launch
                            }

                            // 2. Long-pressing a station or stop opens the blurred favorites menu for it.
                            val features = mapState.queryRenderedFeatures(
                                rect = hitBox,
                                layerIds = queryLayers,
                            )
                            val stopKey = features.firstNotNullOfOrNull { feature ->
                                val props = feature.properties ?: return@firstNotNullOfOrNull null
                                props["stationKey"]?.jsonPrimitive?.contentOrNull
                                    ?: props["stopKey"]?.jsonPrimitive?.contentOrNull
                            }
                            val hitStop = stopKey?.let(mapVM::findStopByKey)
                            if (hitStop != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openFavoriteContextMenuForCandidate(FavoriteCandidate.fromStop(hitStop))
                                return@launch
                            }

                            // 3. Long-pressing an empty map spot keeps point-to-point pin drop working.
                            if (pos != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                mapVM.onMapPointSelected(pos.longitude, pos.latitude)
                            }
                        }
                        ClickResult.Consume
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (contextMenuBlur > 0.dp) Modifier.blur(contextMenuBlur) else Modifier,
                ),
        ) {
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

        val pillEnter = remember {
            expandVertically(
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = tween(durationMillis = 180))
        }
        val pillExit = remember {
            shrinkVertically(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = tween(durationMillis = 140))
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = TOP_CONTROLS_OFFSET, end = 72.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
        ) {
            TransitSyncStatusPill(
                syncState = syncState,
                onRetry = mapVM::forceRefresh,
                isOnline = isOnline,
            )

            GtfsOutdatedWarningPill(
                gtfsSyncStatus = gtfsSyncStatus,
                onRetry = mapVM::retryGtfsSync,
                isOnline = isOnline,
            )

            LiveFeedFreshnessPill(
                feedState = liveBusState,
                onTogglePause = mapVM::toggleRealtimePaused,
                onRefreshClick = mapVM::refreshLiveBusesNow,
                isOnline = isOnline,
            )

            InactiveLiveRoutesPill(
                feedState = liveBusState,
                isOnline = isOnline,
                onHideInactiveRoutes = mapVM::hideInactiveRoutes,
            )

            val activeFollowedBus = liveBusState.followedBus
            AnimatedVisibility(
                visible = activeFollowedBus != null,
                enter = pillEnter,
                exit = pillExit,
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
                enter = pillEnter,
                exit = pillExit,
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
                enter = pillEnter,
                exit = pillExit,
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
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                locationController.requestPermission()
                            }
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
                enter = pillEnter,
                exit = pillExit,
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
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    mapVM.cancelPickingPoint()
                                },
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

        val showRightControls = controlsEntered && !isSearchActive
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = TOP_CONTROLS_OFFSET, end = 14.dp),
        ) {
            StaggeredMapControl(visible = showRightControls, delayMillis = 0) {
                MapLayerToggleButton(
                    checked = showSitpZones,
                    onToggle = mapVM::toggleSitpZones,
                    checkedIcon = Icons.Rounded.Layers,
                    uncheckedIcon = Icons.Outlined.Layers,
                    contentDescription = if (showSitpZones) "Ocultar zonas SITP" else "Mostrar zonas SITP",
                )
            }

            StaggeredMapControl(visible = showRightControls, delayMillis = 55) {
                MapLayerToggleButton(
                    checked = showTrunkLines,
                    onToggle = mapVM::toggleTrunkLines,
                    checkedIcon = Icons.Rounded.Route,
                    uncheckedIcon = Icons.Outlined.Route,
                    contentDescription = if (showTrunkLines) "Ocultar troncales" else "Mostrar troncales",
                )
            }

            StaggeredMapControl(visible = showRightControls, delayMillis = 110) {
                MapLayerToggleButton(
                    checked = cicloviaStatus.isEffectiveActive,
                    onToggle = mapVM::toggleCicloviaMode,
                    checkedIcon = Icons.Rounded.PedalBike,
                    uncheckedIcon = Icons.Outlined.PedalBike,
                    contentDescription = if (cicloviaStatus.isEffectiveActive) {
                        "Desactivar modo Ciclovía"
                    } else {
                        "Activar modo Ciclovía"
                    },
                )
            }

            val locationReady = locationController.hasPermission && locationController.isLocationEnabled
            val locationIcon  = when {
                !locationReady                       -> Icons.Rounded.LocationDisabled
                locationController.location != null  -> Icons.Rounded.MyLocation
                else                                 -> Icons.Rounded.LocationSearching
            }
            StaggeredMapControl(visible = showRightControls, delayMillis = 165) {
                MapLayerToggleButton(
                    checked = locationReady && (locationController.location != null),
                    onToggle = ::onMyLocationClick,
                    checkedIcon = locationIcon,
                    uncheckedIcon = locationIcon,
                    contentDescription = "Mi ubicación",
                    isToggleHaptic = false,
                )
            }

            StaggeredMapControl(visible = showRightControls, delayMillis = 220) {
                MapLayerToggleButton(
                    checked = selectionState.pointSearch.isActive,
                    onToggle = mapVM::togglePointSearchMode,
                    checkedIcon = Icons.Rounded.PinDrop,
                    uncheckedIcon = Icons.Outlined.PinDrop,
                    contentDescription = "Buscar rutas por zonas",
                )
            }

            val is3dTilted = mapState.cameraPosition.pitch >= PITCH_3D_THRESHOLD
            StaggeredMapControl(visible = showRightControls, delayMillis = 275) {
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
            }

            StaggeredMapControl(
                visible = showRightControls && (bounds != null),
                delayMillis = 330,
                collapseWhenHidden = true,
            ) {
                MapLayerToggleButton(
                    checked = needsRouteRecenter,
                    onToggle = { bounds?.let(::fitSelectionBounds) },
                    checkedIcon = Icons.Rounded.CenterFocusStrong,
                    uncheckedIcon = Icons.Rounded.CenterFocusStrong,
                    contentDescription = "Centrar ruta",
                    isToggleHaptic = false,
                )
            }
        }

        TransitSelectionOverlay(
            selectionState = selectionState,
            liveBusState = liveBusState,
            activeFavoriteJourney = activeFavoriteJourney,
            recalculatingFavorite = recalculatingFavorite,
            transferAccentColor = transitColors.transferHighlight,
            originZoneColor = transitColors.originZone,
            sitpColor = transitColors.sitp,
            routeStatuses = routeOperatingStatuses,
            activeFavoriteAlert = activeFavoriteJourney?.let { favoriteServiceAlerts[it.id] },
            isCicloviaModeActive = cicloviaStatus.isEffectiveActive,
            hideOutOfServiceJourneys = hideOutOfServiceJourneys,
            onToggleHideOutOfServiceJourneys = mapVM::toggleHideOutOfServiceJourneys,
            onActivateCicloviaMode = { mapVM.setCicloviaOverride(CicloviaOverride.FORCE_ON) },
            onTogglePinRoute = mapVM::togglePinRoute,
            onToggleShowAllRoutes = mapVM::toggleShowAllSingleStopRoutes,
            onSelectJourney = mapVM::selectJourney,
            onCloseActiveJourney = mapVM::closeActiveJourney,
            onSelectActiveJourneyLegRoute = mapVM::selectActiveJourneyLegRoute,
            onRecalculateActiveFavorite = mapVM::recalculateActiveFavoriteJourney,
            onDismissRecalculatingFavorite = mapVM::dismissRecalculatingFavorite,
            onLongPressCandidate = ::openFavoriteContextMenuForCandidate,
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
            enter = fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = fadeOut(animationSpec = tween(durationMillis = 140)),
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
        AnimatedVisibility(
            visible = controlsEntered,
            enter = fadeIn(animationSpec = tween(durationMillis = 220)) +
                slideInVertically(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    initialOffsetY = { -it },
                ),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            MapTopAppBar(
                title = barTitle,
                isSearchActive = isSearchActive,
                searchQuery = searchQuery,
                searchResults = searchResults,
                nearbyStops = nearbyStops,
                favorites = favorites,
                isTmOnlyMode = selectionState.isTmOnlyMode,
                cicloviaStatus = cicloviaStatus,
                routeStatuses = routeOperatingStatuses,
                favoriteAlerts = favoriteServiceAlerts,
                onOpenCicloviaInfo = { showCicloviaDialog = true },
                onBackClick = { navigator.pop() },
                onOpenSearch = { isSearchActive = true },
                onCloseSearch = {
                    isSearchActive = false
                    mapVM.clearSearchQuery()
                },
                onSearchQueryChange = mapVM::updateSearchQuery,
                onSelectStop = mapVM::onStopTapped,
                onSelectRoute = mapVM::openRouteDetail,
                onSelectFavorite = mapVM::openFavorite,
                onLongPressCandidate = ::openFavoriteContextMenuForCandidate,
                onLongPressFavorite = ::openFavoriteContextMenuForSaved,
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(start = 12.dp, top = 8.dp, end = 12.dp),
            )
        }
        }

        FavoriteContextMenuOverlay(
            request = contextMenuRequest,
            onDismiss = { contextMenuRequest = null },
            onAddFavorite = { candidate -> mapVM.addFavorite(candidate) },
            onRenameFavorite = { id, newName -> mapVM.renameFavorite(id, newName) },
            onDeleteFavorite = { id -> mapVM.deleteFavorite(id) },
            onReplaceFavoriteJourney = { id, journey ->
                mapVM.replaceFavoriteJourney(id, journey)
            },
        )

        if (showCicloviaDialog) {
            CicloviaInfoDialog(
                status = cicloviaStatus,
                onToggleManualMode = mapVM::toggleCicloviaMode,
                onResetToAuto = mapVM::resetCicloviaToAuto,
                onDismiss = { showCicloviaDialog = false },
            )
        }
    }
}

@Composable
private fun StaggeredMapControl(
    visible: Boolean,
    delayMillis: Int,
    collapseWhenHidden: Boolean = false,
    content: @Composable () -> Unit,
) {
    val density    = LocalDensity.current
    val offscreenX = with(density) { 80.dp.toPx() }
    val progress   = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            if (delayMillis > 0) {
                delay(delayMillis.milliseconds)
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 380,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 160,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }

    val value = progress.value
    if (collapseWhenHidden && !visible && (value <= 0.001f)) return

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                translationX = (1f - value) * offscreenX
                alpha = (value * 1.45f).coerceIn(0f, 1f)
            },
    ) {
        if (visible || (value > 0.001f)) {
            content()
        }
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
    isToggleHaptic: Boolean = true,
) {
    val colorScheme       = MaterialTheme.colorScheme
    val haptic            = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "map_control_press_scale",
    )
    val containerColor by animateColorAsState(
        targetValue = if (checked) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        label = "map_control_container_color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (checked) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        label = "map_control_content_color",
    )

    Surface(
        checked = checked,
        onCheckedChange = { nextChecked ->
            val feedback = when {
                !isToggleHaptic -> HapticFeedbackType.ContextClick
                nextChecked     -> HapticFeedbackType.ToggleOn
                else            -> HapticFeedbackType.ToggleOff
            }
            haptic.performHapticFeedback(feedback)
            onToggle()
        },
        interactionSource = interactionSource,
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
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
    val colorScheme       = MaterialTheme.colorScheme
    val haptic            = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "map_dimension_press_scale",
    )
    val containerColor by animateColorAsState(
        targetValue = if (is3d) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        label = "map_dimension_container_color",
    )
    val contentColor by animateColorAsState(
        targetValue = if (is3d) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        label = "map_dimension_content_color",
    )
    val description = if (is3d) "Cambiar a vista 2D" else "Cambiar a vista 3D"

    Surface(
        checked = is3d,
        onCheckedChange = { nextIs3d ->
            haptic.performHapticFeedback(
                if (nextIs3d) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
            )
            onToggle()
        },
        interactionSource = interactionSource,
        modifier = modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics { contentDescription = description },
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 3.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = is3d,
                transitionSpec = {
                    val direction = if (targetState) 1 else -1
                    (
                        slideInVertically(
                            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                            initialOffsetY = { it * direction },
                        ) + fadeIn(animationSpec = tween(durationMillis = 160))
                    ) togetherWith (
                        slideOutVertically(
                            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                            targetOffsetY = { -it * direction },
                        ) + fadeOut(animationSpec = tween(durationMillis = 120))
                    )
                },
                label = "map_camera_dimension_label",
            ) { tilted ->
                Text(
                    text = if (tilted) "3D" else "2D",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
