package com.feraxhp.tlr.transit.realtime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.BogotaTransitCalendar
import com.feraxhp.tlr.transit.RouteOperatingStatus
import com.feraxhp.tlr.transit.TransitScheduleEvaluator
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute
import com.feraxhp.tlr.transit.decodePolyline
import com.feraxhp.tlr.transit.distanceMeters


const val MAX_ROUTES_FOR_PREDICTION      = 3
const val FRESHNESS_LIVE_MAX_SECONDS     = 20L
const val FRESHNESS_RECENT_MAX_SECONDS   = 60L
const val FRESHNESS_STALE_MAX_SECONDS    = 300L

private const val METERS_PER_DEG_LAT              = 111_320.0
private const val METERS_PER_DEG_LON_BOG          = 110_950.0
private const val ROAD_SNAP_TOLERANCE_METERS      = 140.0
private const val LOCAL_SNAP_BACKTRACK_METERS     = 50.0
private const val LOCAL_SNAP_MIN_LOOKAHEAD_METERS = 350.0
private const val LOCAL_SNAP_CONFIDENT_METERS     = 60.0
private const val LOCAL_SNAP_PREFERENCE_MARGIN    = 45.0
private const val MIN_TRAVEL_BEARING_METERS       = 25.0
private const val OPPOSITE_BEARING_THRESHOLD_DEG  = 105.0
private const val OPPOSITE_BEARING_PENALTY_METERS = 120.0
private const val MIN_VELOCITY_SAMPLE_DT_SECONDS  = 5L
private const val MAX_VELOCITY_SAMPLE_DT_SECONDS  = 180L
private const val MAX_PLAUSIBLE_SPEED_MPS         = 28.0  // ~100 km/h urban upper sanity cap
private const val MIN_MOVING_SPEED_MPS            = 0.8   // ~2.9 km/h threshold to predict motion
private const val MIN_PREDICTED_OFFSET_METERS     = 4.0
private const val MAX_PREDICTION_HORIZON_SECONDS  = 45.0
private const val MAX_PREDICTION_DISTANCE_METERS  = 350.0
private const val NEXT_STOP_PASS_MARGIN_METERS    = 18.0
private const val MIN_MEASURED_ETA_SPEED_MPS      = 2.0

/**
 * Reliability tier of the latest official TransMilenio GTFS-Realtime snapshot.
 */
enum class LiveFeedFreshness {
    IDLE,
    LOADING,
    LIVE,       // < 20 s
    RECENT,     // 20 s .. < 60 s
    STALE,      // 1 min .. < 5 min
    UNRELIABLE, // >= 5 min or network error
}

/**
 * Computed live state for a single active bus on one of the user's tracked routes.
 */
@Immutable
data class LiveBusState(
    val vehicleId: String,
    val label: String,
    val licensePlate: String,
    val route: TransitRoute,
    val livery: BusLivery,
    val displayLon: Double,
    val displayLat: Double,
    val certainLon: Double,
    val certainLat: Double,
    val bearingDegrees: Double,
    val speedMetersPerSecond: Double?,
    val isPredicted: Boolean,
    val predictedOffsetMeters: Double,
    val isSnappedToRoute: Boolean,
    val delaySeconds: Int?,
    val nextStopKey: String?,
    val nextStopName: String?,
    val distanceToNextStopMeters: Double?,
    val etaToNextStopSeconds: Int?,
    val lastReportTimestampSeconds: Long,
    val predictionTrailCoords: List<Pair<Double, Double>>,
    val alongRouteMeters: Double             = 0.0,
    val bunchingCount: Int                   = 1,
    val hasBusBehind: Boolean                = false,
    val trailingBusDistanceMeters: Double?   = null,
    val gtfsRouteId: String                  = route.id,
    val isCicloviaDetourBus: Boolean         = false,
    val isLastBusOfDay: Boolean              = false,
)

/**
 * Tracked route that currently has zero active live buses in the latest GTFS-Realtime feed.
 */
@Immutable
data class InactiveLiveRoute(
    val routeId: String,
    val shortName: String,
    val colorHex: String,
)

/**
 * Aggregate live tracking UI state exposed to the map overlay, freshness pill, and bus detail card.
 */
@Immutable
data class LiveBusFeedState(
    val isTrackingActive: Boolean                         = false,
    val isPaused: Boolean                                 = false,
    val trackedRouteIds: Set<String>                      = emptySet(),
    val isLoading: Boolean                                = false,
    val isRefreshing: Boolean                             = false,
    val errorMessage: String?                             = null,
    val headerTimestampSeconds: Long?                     = null,
    val lastFetchedEpochMillis: Long?                     = null,
    val ageSeconds: Long?                                 = null,
    val freshness: LiveFeedFreshness                      = LiveFeedFreshness.IDLE,
    val buses: List<LiveBusState>                            = emptyList(),
    val inactiveRoutes: List<InactiveLiveRoute>              = emptyList(),
    val predictionEnabled: Boolean                           = false,
    val selectedVehicleId: String?                           = null,
    val followedVehicleId: String?                           = null,
    val upcomingBoardingArrival: UpcomingBoardingArrival?    = null,
    val approachingSegments: List<ApproachingRouteSegment>   = emptyList(),
    val detectedBoardedBus: DetectedBoardedBus?              = null,
    val liveBusCountByRouteId: Map<String, Int>              = emptyMap(),
    val isCustomServer: Boolean                              = false,
) {
    val inactiveRouteShortNames: List<String>
        get() = inactiveRoutes.map { it.shortName }

    val selectedBus: LiveBusState?
        get() = selectedVehicleId?.let { id -> buses.firstOrNull { it.vehicleId == id } }

    val followedBus: LiveBusState?
        get() = followedVehicleId?.let { id -> buses.firstOrNull { it.vehicleId == id } }
}

private data class RouteStopProjection(
    val stopKey: String,
    val stopName: String,
    val alongMeters: Double,
    val lon: Double,
    val lat: Double,
)

private class IndexedRoutePolyline(
    val coords: List<Pair<Double, Double>>,
    val cumulativeMeters: DoubleArray,
    val totalLengthMeters: Double,
    val stops: List<RouteStopProjection>,
)

private data class SnappedSample(
    val vehicleId: String,
    val label: String,
    val licensePlate: String,
    val route: TransitRoute,
    val gtfsRouteId: String,
    val tripId: String,
    val livery: BusLivery,
    val certainLon: Double,
    val certainLat: Double,
    val alongMeters: Double,
    val bearingDegrees: Double,
    val speedMetersPerSecond: Double?,
    val isSnappedToRoute: Boolean,
    val currentStopSequence: Int?,
    val vehicleTimestampSeconds: Long,
    val predictionAnchorSeconds: Double,
    val delaySeconds: Int?,
)

private data class PolylineProjection(
    val lon: Double,
    val lat: Double,
    val alongMeters: Double,
    val perpDistanceMeters: Double,
    val tangentBearingDegrees: Double,
)

/**
 * Pure, deterministic real-time vehicle tracking engine:
 * 1. Road-snaps raw GPS reports onto the route's decoded street polyline (within 140 m).
 * 2. Infers along-route velocity and direction across consecutive official polls when
 *    TransMilenio leaves `speed` / `bearing` unset in `positions.pb`.
 * 3. Smoothly advances buses along curved street polylines ONLY when `<= 3` unique routes
 *    are tracked; when `> 3` routes are active, strictly displays real road-snapped positions.
 * 4. Computes next upcoming stop, remaining distance, ETA, schedule adherence (`delay`),
 *    and official feed freshness tier (`<20s`, `<60s`, `<5m`, `>=5m`).
 */
class LiveBusTracker {
    private val polylineCache = HashMap<String, IndexedRoutePolyline>()
    private val lastSamples   = HashMap<String, SnappedSample>()

    private var activeSamples: List<SnappedSample> = emptyList()
    private var latestTripUpdates: GtfsRtTripUpdatesSnapshot? = null
    private var lastHeaderTimestampSeconds: Long? = null
    private var lastFetchedEpochMillis: Long?     = null

    fun clear() {
        lastSamples.clear()
        activeSamples = emptyList()
        latestTripUpdates = null
        lastHeaderTimestampSeconds = null
        lastFetchedEpochMillis = null
    }

    fun ingestTripUpdates(snapshot: GtfsRtTripUpdatesSnapshot) {
        latestTripUpdates = snapshot
        if (activeSamples.isEmpty()) return

        activeSamples = activeSamples.map { sample ->
            val delay = resolveDelaySeconds(sample.vehicleId, sample.tripId, snapshot)
            if (delay == sample.delaySeconds) sample else sample.copy(delaySeconds = delay)
        }
        activeSamples.forEach { sample ->
            lastSamples[sample.vehicleId] = sample
        }
    }

    fun ingestPositions(
        snapshot: GtfsRtPositionsSnapshot,
        activeRouteIds: Set<String>,
        routeIndex: TransitRouteIndex,
        directory: TransitStopDirectory,
    ) {
        if (snapshot.headerTimestampSeconds > 0L) {
            lastHeaderTimestampSeconds = snapshot.headerTimestampSeconds
        }
        lastFetchedEpochMillis = snapshot.fetchedAtEpochMillis

        val fetchedSec = snapshot.fetchedAtEpochMillis / 1000.0
        val anchorSec  = if (
            (snapshot.headerTimestampSeconds > 0L) &&
            (abs(fetchedSec - snapshot.headerTimestampSeconds.toDouble()) <= 45.0)
        ) {
            snapshot.headerTimestampSeconds.toDouble()
        } else {
            fetchedSec
        }

        val updated = ArrayList<SnappedSample>()
        val seenIds = HashSet<String>(snapshot.vehicles.size * 2)

        snapshot.vehicles.forEach { raw ->
            val route = routeIndex.routeByGtfsId[raw.gtfsRouteId] ?: return@forEach
            if (route.id !in activeRouteIds) return@forEach
            if (!seenIds.add(raw.vehicleId)) return@forEach

            val polyline   = getOrBuildPolyline(route, raw.gtfsRouteId, directory)
            val prev       = lastSamples[raw.vehicleId]?.takeIf {
                (it.route.id == route.id) && (it.gtfsRouteId == raw.gtfsRouteId)
            }
            val reportTs   = if (raw.timestampSeconds > 0L) raw.timestampSeconds else snapshot.headerTimestampSeconds
            val projection = projectVehicleOntoPolyline(
                pointLon = raw.longitude,
                pointLat = raw.latitude,
                polyline = polyline,
                prev = prev,
                reportTs = reportTs,
                feedBearingDegrees = raw.bearingDegrees?.toDouble(),
            )
            val isSnapped  = (projection != null) && (projection.perpDistanceMeters <= ROAD_SNAP_TOLERANCE_METERS)

            val certainLon = if (isSnapped) projection.lon else raw.longitude
            val certainLat = if (isSnapped) projection.lat else raw.latitude
            val along      = projection?.alongMeters ?: 0.0

            val speedMps = inferSpeedMetersPerSecond(
                raw = raw,
                prev = prev,
                isSnapped = isSnapped,
                projection = projection,
                alongMeters = along,
                certainLon = certainLon,
                certainLat = certainLat,
                reportTs = reportTs,
                anchorSec = anchorSec,
            )

            val bearing = inferBearingDegrees(
                raw = raw,
                prev = prev,
                isSnapped = isSnapped,
                projection = projection,
                certainLon = certainLon,
                certainLat = certainLat,
            )

            val sampleAnchorSec = if (
                (reportTs > 0L) &&
                (reportTs.toDouble() <= anchorSec) &&
                ((anchorSec - reportTs.toDouble()) <= MAX_PREDICTION_HORIZON_SECONDS)
            ) {
                reportTs.toDouble()
            } else {
                anchorSec
            }

            val delay = resolveDelaySeconds(raw.vehicleId, raw.tripId, latestTripUpdates)
                ?: prev?.delaySeconds

            val sample = SnappedSample(
                vehicleId = raw.vehicleId,
                label = raw.label,
                licensePlate = raw.licensePlate,
                route = route,
                gtfsRouteId = raw.gtfsRouteId,
                tripId = raw.tripId,
                livery = BusLiveryResolver.resolve(route.agency, raw.label),
                certainLon = certainLon,
                certainLat = certainLat,
                alongMeters = along,
                bearingDegrees = bearing,
                speedMetersPerSecond = speedMps,
                isSnappedToRoute = isSnapped,
                currentStopSequence = raw.currentStopSequence,
                vehicleTimestampSeconds = reportTs,
                predictionAnchorSeconds = sampleAnchorSec,
                delaySeconds = delay,
            )
            updated.add(sample)
            lastSamples[raw.vehicleId] = sample
        }

        // Prune stale history entries no longer present in the tracked routes.
        if (lastSamples.size > seenIds.size * 3 + 32) {
            val iterator = lastSamples.entries.iterator()
            while (iterator.hasNext()) {
                if (iterator.next().key !in seenIds) iterator.remove()
            }
        }

        updated.sortWith(compareBy({ it.route.agency.sortOrder }, { it.route.shortName }, { it.vehicleId }))
        activeSamples = updated
    }

    fun projectState(
        activeRouteIds: Set<String>,
        nowEpochMillis: Long,
        directory: TransitStopDirectory,
        isLoading: Boolean,
        isRefreshing: Boolean,
        errorMessage: String?,
        selectedVehicleId: String?,
        isCustomServer: Boolean,
        isPaused: Boolean = false,
        followedVehicleId: String? = null,
        boardingStopKey: String? = null,
        boardingStopName: String? = null,
        approachingTargets: List<ApproachingLegTarget> = emptyList(),
        routeIndex: TransitRouteIndex = TransitRouteIndex.Empty,
    ): LiveBusFeedState {
        if (activeRouteIds.isEmpty()) {
            return LiveBusFeedState(
                isTrackingActive = false,
                isPaused = isPaused,
                freshness = LiveFeedFreshness.IDLE,
                isCustomServer = isCustomServer,
            )
        }

        val matchingSamples   = activeSamples.filter { it.route.id in activeRouteIds }
        val predictionEnabled = !isPaused && (activeRouteIds.size <= MAX_ROUTES_FOR_PREDICTION)
        val nowSecondsDouble  = nowEpochMillis / 1000.0
        val nowEpochSeconds   = nowEpochMillis / 1000L

        val bunchedBuses = annotateBunching(
            matchingSamples.map { sample ->
                val polyline = getOrBuildPolyline(sample.route, sample.gtfsRouteId, directory)
                buildLiveBusState(
                    sample = sample,
                    polyline = polyline,
                    predictionEnabled = predictionEnabled,
                    nowSecondsDouble = nowSecondsDouble,
                )
            },
        )
        val projectedBuses = annotateLastBusOfDay(
            buses = bunchedBuses,
            nowEpochMillis = nowEpochMillis,
            routeIndex = routeIndex,
        )
        val liveCountsByRoute = projectedBuses.groupingBy { it.route.id }.eachCount()

        val officialTs = lastHeaderTimestampSeconds ?: lastFetchedEpochMillis?.div(1000L)
        val ageSeconds = officialTs?.let { (nowEpochSeconds - it).coerceAtLeast(0L) }
        val freshness  = computeFreshness(
            ageSeconds = ageSeconds,
            isLoading = isLoading,
            hasError = errorMessage != null,
            hasData = officialTs != null,
        )

        val validSelectedId = selectedVehicleId?.takeIf { id ->
            projectedBuses.any { it.vehicleId == id }
        }
        val validFollowedId = followedVehicleId?.takeIf { id ->
            projectedBuses.any { it.vehicleId == id }
        }
        val upcomingBoarding = if (!boardingStopKey.isNullOrBlank() && !boardingStopName.isNullOrBlank()) {
            findNextBoardingBusForBus(
                buses = projectedBuses,
                boardingStopKey = boardingStopKey,
                boardingStopName = boardingStopName,
                stopAlongPositions = { bus, key ->
                    stopAlongMetersFor(bus.route, key, directory, bus.gtfsRouteId)
                },
            )
        } else {
            null
        }
        val approachingSegments = if (approachingTargets.isNotEmpty()) {
            findApproachingRouteSegmentsForBus(
                buses = projectedBuses,
                targets = approachingTargets,
                stopAlongPositions = { bus, key ->
                    stopAlongMetersFor(bus.route, key, directory, bus.gtfsRouteId)
                },
                sliceRouteCoords = { bus, startMeters, endMeters ->
                    sliceRouteCoordsFor(bus.route, startMeters, endMeters, directory, bus.gtfsRouteId)
                },
            )
        } else {
            emptyList()
        }
        val inactiveRoutes = if ((officialTs != null) && !isLoading && (errorMessage == null)) {
            val routesWithBuses = projectedBuses.mapTo(HashSet()) { it.route.id }
            activeRouteIds
                .asSequence()
                .filter { it !in routesWithBuses }
                .mapNotNull { id ->
                    val route = routeIndex.resolveRoute(id)
                    when {
                        route != null && route.shortName.isNotBlank() -> InactiveLiveRoute(
                            routeId = route.id,
                            shortName = route.shortName,
                            colorHex = route.colorHex,
                        )
                        routeIndex.routes.isEmpty() -> InactiveLiveRoute(
                            routeId = id,
                            shortName = id,
                            colorHex = "",
                        )
                        else -> null
                    }
                }
                .distinctBy { it.routeId }
                .sortedBy { it.shortName }
                .toList()
        } else {
            emptyList()
        }

        return LiveBusFeedState(
            isTrackingActive = true,
            isPaused = isPaused,
            trackedRouteIds = activeRouteIds,
            isLoading = isLoading,
            isRefreshing = isRefreshing,
            errorMessage = errorMessage,
            headerTimestampSeconds = lastHeaderTimestampSeconds,
            lastFetchedEpochMillis = lastFetchedEpochMillis,
            ageSeconds = ageSeconds,
            freshness = freshness,
            buses = projectedBuses,
            inactiveRoutes = inactiveRoutes,
            predictionEnabled = predictionEnabled,
            selectedVehicleId = validSelectedId,
            followedVehicleId = validFollowedId,
            upcomingBoardingArrival = upcomingBoarding,
            approachingSegments = approachingSegments,
            liveBusCountByRouteId = liveCountsByRoute,
            isCustomServer = isCustomServer,
        )
    }

    private fun annotateLastBusOfDay(
        buses: List<LiveBusState>,
        nowEpochMillis: Long,
        routeIndex: TransitRouteIndex,
    ): List<LiveBusState> {
        if (buses.isEmpty()) return buses

        val nowBogota = BogotaTransitCalendar.toBogotaDateTime(nowEpochMillis)
        val grouped   = buses.groupBy { it.route.id }
        val lastIds   = HashSet<String>()

        grouped.values.forEach { routeBuses ->
            val route  = routeBuses.first().route
            val status = TransitScheduleEvaluator.evaluate(
                route = route,
                nowBogota = nowBogota,
                gtfsHolidays = routeIndex.holidayDates,
                activeLiveBusCount = routeBuses.size,
            )
            if (status !is RouteOperatingStatus.ClosingSoon) return@forEach

            // Identify the rearmost bus along the route (the final departure of the day),
            // or the sole remaining active vehicle.
            val candidatePool = routeBuses.filter { it.isSnappedToRoute }.ifEmpty { routeBuses }
            val lastBus       = if (candidatePool.size == 1) {
                candidatePool.first()
            } else {
                candidatePool.minByOrNull { it.alongRouteMeters }
            }
            if (lastBus != null) {
                lastIds.add(lastBus.vehicleId)
            }
        }

        if (lastIds.isEmpty()) return buses
        return buses.map { bus ->
            if (bus.vehicleId in lastIds) bus.copy(isLastBusOfDay = true) else bus
        }
    }

    internal fun stopAlongMetersFor(
        route: TransitRoute,
        stopKey: String,
        directory: TransitStopDirectory,
        gtfsRouteId: String = route.id,
    ): List<Double> {
        val polyline = getOrBuildPolyline(route, gtfsRouteId, directory)
        return polyline.stops.mapNotNull { stop ->
            if (stop.stopKey == stopKey) stop.alongMeters else null
        }
    }

    internal fun sliceRouteCoordsFor(
        route: TransitRoute,
        startMeters: Double,
        endMeters: Double,
        directory: TransitStopDirectory,
        gtfsRouteId: String = route.id,
    ): List<Pair<Double, Double>> {
        val polyline = getOrBuildPolyline(route, gtfsRouteId, directory)
        return slicePolylineCoords(polyline, startMeters, endMeters)
    }

    private fun buildLiveBusState(
        sample: SnappedSample,
        polyline: IndexedRoutePolyline,
        predictionEnabled: Boolean,
        nowSecondsDouble: Double,
    ): LiveBusState {
        val speed      = sample.speedMetersPerSecond
        val canPredict = predictionEnabled &&
            sample.isSnappedToRoute &&
            (polyline.totalLengthMeters > 0.0) &&
            (speed != null) &&
            (speed >= MIN_MOVING_SPEED_MPS)

        var displayLon            = sample.certainLon
        var displayLat            = sample.certainLat
        var displayBearing        = sample.bearingDegrees
        var displayAlong          = sample.alongMeters
        var predictedOffsetMeters = 0.0
        var isPredicted           = false
        var trailCoords           = emptyList<Pair<Double, Double>>()

        if (canPredict) {
            val elapsed = (nowSecondsDouble - sample.predictionAnchorSeconds)
                .coerceIn(0.0, MAX_PREDICTION_HORIZON_SECONDS)
            val rawAdvance = (speed * elapsed).coerceAtMost(MAX_PREDICTION_DISTANCE_METERS)
            val targetAlong = (sample.alongMeters + rawAdvance).coerceAtMost(polyline.totalLengthMeters)
            val actualAdvance = (targetAlong - sample.alongMeters).coerceAtLeast(0.0)

            if (actualAdvance >= MIN_PREDICTED_OFFSET_METERS) {
                val point = samplePolylineAtDistance(polyline, targetAlong)
                displayLon            = point.lon
                displayLat            = point.lat
                displayBearing        = point.bearingDegrees
                displayAlong          = targetAlong
                predictedOffsetMeters = actualAdvance
                isPredicted           = true
                trailCoords           = slicePolylineCoords(polyline, sample.alongMeters, targetAlong)
            }
        }

        val nextStop = findNextStop(
            sample = sample,
            polyline = polyline,
            currentAlongMeters = displayAlong,
            currentLon = displayLon,
            currentLat = displayLat,
        )

        val etaSeconds = nextStop?.second?.let { distMeters ->
            val cruiseSpeed = if ((speed != null) && (speed >= MIN_MEASURED_ETA_SPEED_MPS)) {
                speed
            } else {
                fallbackCruiseSpeedMps(sample.route.agency)
            }
            (distMeters / cruiseSpeed).roundToInt().coerceAtLeast(10)
        }

        return LiveBusState(
            vehicleId = sample.vehicleId,
            label = sample.label,
            licensePlate = sample.licensePlate,
            route = sample.route,
            livery = sample.livery,
            displayLon = displayLon,
            displayLat = displayLat,
            certainLon = sample.certainLon,
            certainLat = sample.certainLat,
            bearingDegrees = displayBearing,
            speedMetersPerSecond = sample.speedMetersPerSecond,
            isPredicted = isPredicted,
            predictedOffsetMeters = predictedOffsetMeters,
            isSnappedToRoute = sample.isSnappedToRoute,
            delaySeconds = sample.delaySeconds,
            nextStopKey = nextStop?.first?.stopKey,
            nextStopName = nextStop?.first?.stopName,
            distanceToNextStopMeters = nextStop?.second,
            etaToNextStopSeconds = etaSeconds,
            lastReportTimestampSeconds = sample.vehicleTimestampSeconds,
            predictionTrailCoords = trailCoords,
            alongRouteMeters = displayAlong,
            gtfsRouteId = sample.gtfsRouteId,
            isCicloviaDetourBus = sample.route.isCicloviaGtfsId(sample.gtfsRouteId),
        )
    }

    private fun findNextStop(
        sample: SnappedSample,
        polyline: IndexedRoutePolyline,
        currentAlongMeters: Double,
        currentLon: Double,
        currentLat: Double,
    ): Pair<RouteStopProjection, Double>? {
        val stops = polyline.stops
        if (stops.isEmpty()) return null

        if (sample.isSnappedToRoute) {
            val ahead = stops.firstOrNull { it.alongMeters > currentAlongMeters + NEXT_STOP_PASS_MARGIN_METERS }
            if (ahead != null) {
                return ahead to (ahead.alongMeters - currentAlongMeters).coerceAtLeast(0.0)
            }
        }

        val seq = sample.currentStopSequence
        if ((seq != null) && (seq in 1..stops.size)) {
            val stop = stops[(seq - 1).coerceIn(0, stops.lastIndex)]
            val dist = distanceMeters(currentLon, currentLat, stop.lon, stop.lat)
            return stop to dist
        }

        var nearest: RouteStopProjection? = null
        var nearestDist                   = Double.POSITIVE_INFINITY
        stops.forEach { stop ->
            val dist = distanceMeters(currentLon, currentLat, stop.lon, stop.lat)
            if (dist < nearestDist) {
                nearestDist = dist
                nearest     = stop
            }
        }
        return nearest?.let { it to nearestDist }
    }

    private fun inferSpeedMetersPerSecond(
        raw: GtfsRtVehiclePosition,
        prev: SnappedSample?,
        isSnapped: Boolean,
        projection: PolylineProjection?,
        alongMeters: Double,
        certainLon: Double,
        certainLat: Double,
        reportTs: Long,
        anchorSec: Double,
    ): Double? {
        val feedSpeed = raw.speedMetersPerSecond?.toDouble()
        if ((feedSpeed != null) && feedSpeed.isFinite() && (feedSpeed > 0.0) && (feedSpeed <= MAX_PLAUSIBLE_SPEED_MPS)) {
            return feedSpeed
        }

        if (prev == null) return null

        val dt = reportTs - prev.vehicleTimestampSeconds
        if (dt !in MIN_VELOCITY_SAMPLE_DT_SECONDS..MAX_VELOCITY_SAMPLE_DT_SECONDS) {
            if ((dt == 0L) && (reportTs > 0L) && ((anchorSec - reportTs.toDouble()) > MAX_PREDICTION_HORIZON_SECONDS)) {
                return null
            }
            return prev.speedMetersPerSecond
        }

        val sameCarriageway = isSnapped &&
            prev.isSnappedToRoute &&
            (projection != null) &&
            (angularDifferenceDegrees(prev.bearingDegrees, projection.tangentBearingDegrees) <= OPPOSITE_BEARING_THRESHOLD_DEG)

        val movedMeters = if (sameCarriageway) {
            alongMeters - prev.alongMeters
        } else {
            distanceMeters(prev.certainLon, prev.certainLat, certainLon, certainLat)
        }

        if (movedMeters < 0.0) return 0.0
        val rawSpeed = movedMeters / dt.toDouble()
        if (rawSpeed > MAX_PLAUSIBLE_SPEED_MPS) return prev.speedMetersPerSecond
        if (rawSpeed < MIN_MOVING_SPEED_MPS) return 0.0

        val prevSpeed = prev.speedMetersPerSecond
        return if ((prevSpeed != null) && (prevSpeed >= MIN_MOVING_SPEED_MPS)) {
            (rawSpeed * 0.72) + (prevSpeed * 0.28)
        } else {
            rawSpeed
        }
    }

    private fun inferBearingDegrees(
        raw: GtfsRtVehiclePosition,
        prev: SnappedSample?,
        isSnapped: Boolean,
        projection: PolylineProjection?,
        certainLon: Double,
        certainLat: Double,
    ): Double {
        val feedBearing = raw.bearingDegrees?.toDouble()
        if ((feedBearing != null) && feedBearing.isFinite()) {
            return normalizeBearing(feedBearing)
        }

        if (isSnapped && (projection != null)) {
            return projection.tangentBearingDegrees
        }

        if (prev != null) {
            val moved = distanceMeters(prev.certainLon, prev.certainLat, certainLon, certainLat)
            if (moved >= 5.0) {
                return computeBearingDegrees(prev.certainLon, prev.certainLat, certainLon, certainLat)
            }
        }

        return projection?.tangentBearingDegrees ?: prev?.bearingDegrees ?: 0.0
    }

    private fun getOrBuildPolyline(
        route: TransitRoute,
        gtfsRouteId: String,
        directory: TransitStopDirectory,
    ): IndexedRoutePolyline {
        val variant  = route.geometryForGtfsId(gtfsRouteId)
        val cacheKey = if (variant != null) "${route.id}:$gtfsRouteId" else route.id
        val cached   = polylineCache[cacheKey]
        if ((cached != null) && (cached.stops.isNotEmpty() || directory.locationsByKey.isEmpty())) {
            return cached
        }

        val encoded = variant?.encodedPolyline ?: route.encodedPolyline
        val stops   = variant?.stops?.ifEmpty { route.stops } ?: route.stops
        val coords  = decodePolyline(encoded)
        val cum     = DoubleArray(coords.size)
        var total   = 0.0
        for (i in 1 until coords.size) {
            val (lonA, latA) = coords[i - 1]
            val (lonB, latB) = coords[i]
            total += distanceMeters(lonA, latA, lonB, latB)
            cum[i] = total
        }

        val tempPoly = IndexedRoutePolyline(
            coords = coords,
            cumulativeMeters = cum,
            totalLengthMeters = total,
            stops = emptyList(),
        )

        var lastAlong = 0.0
        val stopProjs = ArrayList<RouteStopProjection>(stops.size)
        stops.forEach { stop ->
            val loc = directory.resolveLocation(stop.stopKey) ?: return@forEach
            val proj = if (coords.size >= 2) {
                projectOntoPolyline(loc.longitude, loc.latitude, tempPoly, minAlongMeters = lastAlong)
                    ?: projectOntoPolyline(loc.longitude, loc.latitude, tempPoly)
            } else {
                null
            }
            val stopAlong = proj?.alongMeters?.coerceAtLeast(lastAlong) ?: lastAlong
            lastAlong = stopAlong
            stopProjs.add(
                RouteStopProjection(
                    stopKey = stop.stopKey,
                    stopName = loc.name,
                    alongMeters = stopAlong,
                    lon = loc.longitude,
                    lat = loc.latitude,
                ),
            )
        }

        val built = IndexedRoutePolyline(
            coords = coords,
            cumulativeMeters = cum,
            totalLengthMeters = total,
            stops = stopProjs,
        )
        polylineCache[cacheKey] = built
        return built
    }

    private fun resolveDelaySeconds(
        vehicleId: String,
        tripId: String,
        snapshot: GtfsRtTripUpdatesSnapshot?,
    ): Int? {
        if (snapshot == null) return null
        return snapshot.updatesByVehicleId[vehicleId]?.delaySeconds
            ?: snapshot.updatesByTripId[tripId]?.delaySeconds
    }

    companion object {
        fun computeFreshness(
            ageSeconds: Long?,
            isLoading: Boolean,
            hasError: Boolean,
            hasData: Boolean,
        ): LiveFeedFreshness {
            if (!hasData) {
                return when {
                    hasError  -> LiveFeedFreshness.UNRELIABLE
                    isLoading -> LiveFeedFreshness.LOADING
                    else      -> LiveFeedFreshness.IDLE
                }
            }
            val age = ageSeconds ?: return LiveFeedFreshness.UNRELIABLE
            if (hasError && (age >= FRESHNESS_STALE_MAX_SECONDS)) return LiveFeedFreshness.UNRELIABLE
            return when {
                age < FRESHNESS_LIVE_MAX_SECONDS   -> LiveFeedFreshness.LIVE
                age < FRESHNESS_RECENT_MAX_SECONDS -> LiveFeedFreshness.RECENT
                age < FRESHNESS_STALE_MAX_SECONDS  -> LiveFeedFreshness.STALE
                else                               -> LiveFeedFreshness.UNRELIABLE
            }
        }
    }
}

private data class SampledPoint(
    val lon: Double,
    val lat: Double,
    val bearingDegrees: Double,
)

internal fun fallbackCruiseSpeedMps(agency: TransitAgency): Double = when (agency) {
    TransitAgency.TRANSMILENIO,
    TransitAgency.DUAL,
    -> 7.2
    TransitAgency.TRANSMICABLE -> 4.2
    else -> 5.0
}

private fun projectVehicleOntoPolyline(
    pointLon: Double,
    pointLat: Double,
    polyline: IndexedRoutePolyline,
    prev: SnappedSample?,
    reportTs: Long,
    feedBearingDegrees: Double?,
): PolylineProjection? {
    val validFeedBearing = feedBearingDegrees?.takeIf { it.isFinite() }?.let(::normalizeBearing)
    val preferredBearing = validFeedBearing ?: prev?.let { previous ->
        val moved = distanceMeters(previous.certainLon, previous.certainLat, pointLon, pointLat)
        if (moved >= MIN_TRAVEL_BEARING_METERS) {
            computeBearingDegrees(previous.certainLon, previous.certainLat, pointLon, pointLat)
        } else {
            null
        }
    }

    val globalProj = projectOntoPolyline(
        pointLon = pointLon,
        pointLat = pointLat,
        polyline = polyline,
        preferredBearingDegrees = preferredBearing,
    )
    if ((prev == null) || !prev.isSnappedToRoute) return globalProj

    if (
        (preferredBearing != null) &&
        (angularDifferenceDegrees(prev.bearingDegrees, preferredBearing) > OPPOSITE_BEARING_THRESHOLD_DEG)
    ) {
        return globalProj
    }

    val dt = reportTs - prev.vehicleTimestampSeconds
    if ((dt < 0L) || (dt > MAX_VELOCITY_SAMPLE_DT_SECONDS)) return globalProj

    val maxForward = ((dt.toDouble() * MAX_PLAUSIBLE_SPEED_MPS) + 120.0)
        .coerceAtLeast(LOCAL_SNAP_MIN_LOOKAHEAD_METERS)
    val minAlong   = (prev.alongMeters - LOCAL_SNAP_BACKTRACK_METERS).coerceAtLeast(0.0)
    val maxAlong   = prev.alongMeters + maxForward

    val localProj = projectOntoPolyline(
        pointLon = pointLon,
        pointLat = pointLat,
        polyline = polyline,
        minAlongMeters = minAlong,
        maxAlongMeters = maxAlong,
        preferredBearingDegrees = preferredBearing,
    ) ?: return globalProj

    val localWithinRoad = localProj.perpDistanceMeters <= ROAD_SNAP_TOLERANCE_METERS
    val localConfident  = localProj.perpDistanceMeters <= LOCAL_SNAP_CONFIDENT_METERS
    val localNearGlobal = (globalProj == null) ||
        (localProj.perpDistanceMeters <= globalProj.perpDistanceMeters + LOCAL_SNAP_PREFERENCE_MARGIN)

    return if (localWithinRoad && (localConfident || localNearGlobal)) localProj else globalProj
}

private fun projectOntoPolyline(
    pointLon: Double,
    pointLat: Double,
    polyline: IndexedRoutePolyline,
    minAlongMeters: Double = 0.0,
    maxAlongMeters: Double = Double.POSITIVE_INFINITY,
    preferredBearingDegrees: Double? = null,
): PolylineProjection? {
    val coords = polyline.coords
    if (coords.size < 2) return null

    var bestScore   = Double.POSITIVE_INFINITY
    var bestDist    = Double.POSITIVE_INFINITY
    var bestLon     = pointLon
    var bestLat     = pointLat
    var bestAlong   = 0.0
    var bestBearing = 0.0

    for (i in 0 until coords.lastIndex) {
        if (polyline.cumulativeMeters[i] - 1.0 > maxAlongMeters) break
        val segEndAlong = polyline.cumulativeMeters[i + 1]
        if (segEndAlong + 1.0 < minAlongMeters) continue

        val (aLon, aLat) = coords[i]
        val (bLon, bLat) = coords[i + 1]
        val dx    = (bLon - aLon) * METERS_PER_DEG_LON_BOG
        val dy    = (bLat - aLat) * METERS_PER_DEG_LAT
        val lenSq = (dx * dx) + (dy * dy)
        val t     = if (lenSq <= 1e-6) {
            0.0
        } else {
            val px = (pointLon - aLon) * METERS_PER_DEG_LON_BOG
            val py = (pointLat - aLat) * METERS_PER_DEG_LAT
            (((px * dx) + (py * dy)) / lenSq).coerceIn(0.0, 1.0)
        }

        val projLon  = aLon + ((bLon - aLon) * t)
        val projLat  = aLat + ((bLat - aLat) * t)
        val segLen   = hypot(dx, dy)
        val along    = polyline.cumulativeMeters[i] + (segLen * t)
        if ((along + 1.0 < minAlongMeters) || (along - 1.0 > maxAlongMeters)) continue

        val segBearing = computeBearingDegrees(aLon, aLat, bLon, bLat)
        val dist       = distanceMeters(pointLon, pointLat, projLon, projLat)
        val score      = if (
            (preferredBearingDegrees != null) &&
            (angularDifferenceDegrees(preferredBearingDegrees, segBearing) > OPPOSITE_BEARING_THRESHOLD_DEG)
        ) {
            dist + OPPOSITE_BEARING_PENALTY_METERS
        } else {
            dist
        }

        if (score < bestScore) {
            bestScore   = score
            bestDist    = dist
            bestLon     = projLon
            bestLat     = projLat
            bestAlong   = along
            bestBearing = segBearing
        }
    }

    return if (bestDist.isFinite()) {
        PolylineProjection(
            lon = bestLon,
            lat = bestLat,
            alongMeters = bestAlong,
            perpDistanceMeters = bestDist,
            tangentBearingDegrees = bestBearing,
        )
    } else {
        null
    }
}

private fun samplePolylineAtDistance(
    polyline: IndexedRoutePolyline,
    targetMeters: Double,
): SampledPoint {
    val coords = polyline.coords
    if (coords.isEmpty()) return SampledPoint(0.0, 0.0, 0.0)
    if (coords.size == 1) return SampledPoint(coords[0].first, coords[0].second, 0.0)

    val clamped = targetMeters.coerceIn(0.0, polyline.totalLengthMeters)
    val cum     = polyline.cumulativeMeters
    var segIdx  = coords.lastIndex - 1

    for (i in 0 until coords.lastIndex) {
        if (clamped <= cum[i + 1]) {
            segIdx = i
            break
        }
    }

    val segStart     = cum[segIdx]
    val segLen       = (cum[segIdx + 1] - segStart).coerceAtLeast(1e-6)
    val t            = ((clamped - segStart) / segLen).coerceIn(0.0, 1.0)
    val (aLon, aLat) = coords[segIdx]
    val (bLon, bLat) = coords[segIdx + 1]

    return SampledPoint(
        lon = aLon + ((bLon - aLon) * t),
        lat = aLat + ((bLat - aLat) * t),
        bearingDegrees = computeBearingDegrees(aLon, aLat, bLon, bLat),
    )
}

private fun slicePolylineCoords(
    polyline: IndexedRoutePolyline,
    startMeters: Double,
    endMeters: Double,
): List<Pair<Double, Double>> {
    val coords = polyline.coords
    if ((coords.size < 2) || (endMeters <= startMeters)) return emptyList()

    val startPoint = samplePolylineAtDistance(polyline, startMeters)
    val endPoint   = samplePolylineAtDistance(polyline, endMeters)
    val result     = ArrayList<Pair<Double, Double>>(8)
    result.add(startPoint.lon to startPoint.lat)

    val cum = polyline.cumulativeMeters
    for (i in 1 until coords.lastIndex) {
        val d = cum[i]
        if ((d > startMeters + 1.0) && (d < endMeters - 1.0)) {
            result.add(coords[i])
        }
    }

    result.add(endPoint.lon to endPoint.lat)
    return result
}

private fun computeBearingDegrees(
    fromLon: Double,
    fromLat: Double,
    toLon: Double,
    toLat: Double,
): Double {
    val dx = (toLon - fromLon) * METERS_PER_DEG_LON_BOG
    val dy = (toLat - fromLat) * METERS_PER_DEG_LAT
    if ((abs(dx) < 1e-6) && (abs(dy) < 1e-6)) return 0.0
    val rad = atan2(dx, dy)
    return normalizeBearing(rad * (180.0 / PI))
}

private fun normalizeBearing(degrees: Double): Double {
    val mod = degrees % 360.0
    return if (mod < 0.0) mod + 360.0 else mod
}
