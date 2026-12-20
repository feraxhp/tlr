package com.feraxhp.tlr.transit.realtime

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.distanceMeters
import com.feraxhp.tlr.transit.TransitRoute


const val BUNCHING_DISTANCE_METERS = 100.0

private const val BUNCHING_MAX_HEADING_DIFF_DEGREES = 60.0
private const val BUNCHING_PLANAR_GUARD_METERS      = 140.0
private const val BOARDING_PASS_MARGIN_METERS       = 15.0
private const val MIN_MEASURED_BOARDING_SPEED_MPS   = 2.0
private const val BOARDED_BASE_DISTANCE_METERS      = 55.0
private const val BOARDED_MAX_ACCURACY_BONUS_METERS = 40.0
private const val BOARDED_MAX_DISTANCE_METERS       = 95.0
private const val BOARDED_MOVING_SPEED_MPS          = 1.5f
private const val BOARDED_STREAK_REQUIRED           = 2
private const val BOARDED_STREAK_MIN_SCORE          = 0.55f
private const val BOARDED_INSTANT_MAX_DISTANCE      = 28.0
private const val BOARDED_INSTANT_MIN_SCORE         = 0.72f
private const val BOARDED_MAX_STREAK                = 10
private const val MIN_APPROACHING_SEGMENT_METERS    = 12.0

/**
 * Soonest active bus approaching the user's boarding station along its route geometry.
 */
@Immutable
data class UpcomingBoardingArrival(
    val bus: LiveBusState,
    val boardingStopKey: String,
    val boardingStopName: String,
    val distanceMeters: Double,
    val etaSeconds: Int,
)

/**
 * Boarding or transfer station of an active journey leg for which the closest approaching
 * upstream bus should be connected to the station with a dashed route segment.
 */
@Immutable
data class ApproachingLegTarget(
    val legIndex: Int,
    val routeId: String,
    val stopKey: String,
    val stopName: String,
)

/**
 * Dashed route geometry slice connecting the closest upstream approaching bus on [routeId]
 * up to the target boarding or transfer station [stopKey].
 */
@Immutable
data class ApproachingRouteSegment(
    val legIndex: Int,
    val routeId: String,
    val vehicleId: String,
    val stopKey: String,
    val colorHex: String,
    val coords: List<Pair<Double, Double>>,
)

/**
 * Candidate bus that the user appears to be currently riding based on GPS proximity,
 * travel heading, and speed alignment.
 */
@Immutable
data class DetectedBoardedBus(
    val bus: LiveBusState,
    val distanceMeters: Double,
    val confidenceScore: Float,
)

/**
 * Annotates same-route buses traveling in compatible directions within
 * [BUNCHING_DISTANCE_METERS] (< 100 m) of each other with cluster size and trailing bus info.
 */
fun annotateBunching(buses: List<LiveBusState>): List<LiveBusState> {
    if (buses.size < 2) return buses

    val result         = buses.toMutableList()
    val indicesByRoute = HashMap<String, MutableList<Int>>()
    buses.forEachIndexed { idx, bus ->
        indicesByRoute.getOrPut(bus.route.id) { ArrayList() }.add(idx)
    }

    indicesByRoute.values.forEach { routeIndices ->
        if (routeIndices.size < 2) return@forEach

        val adjacency = HashMap<Int, MutableList<Pair<Int, Double>>>()
        for (aPos in routeIndices.indices) {
            val idxA = routeIndices[aPos]
            val busA = buses[idxA]
            for (bPos in (aPos + 1) until routeIndices.size) {
                val idxB = routeIndices[bPos]
                val busB = buses[idxB]
                val separation = computeBunchingSeparationMeters(busA, busB) ?: continue
                if (separation < BUNCHING_DISTANCE_METERS) {
                    adjacency.getOrPut(idxA) { ArrayList() }.add(idxB to separation)
                    adjacency.getOrPut(idxB) { ArrayList() }.add(idxA to separation)
                }
            }
        }

        val visited = HashSet<Int>()
        routeIndices.forEach { startIdx ->
            if ((startIdx in visited) || (startIdx !in adjacency)) return@forEach

            val component = ArrayList<Int>()
            val queue     = ArrayDeque<Int>()
            queue.add(startIdx)
            visited.add(startIdx)

            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                component.add(curr)
                adjacency[curr].orEmpty().forEach { (neighbor, _) ->
                    if (visited.add(neighbor)) queue.add(neighbor)
                }
            }

            if (component.size < 2) return@forEach

            component.forEach { idxA ->
                val busA        = buses[idxA]
                val neighbors   = adjacency[idxA].orEmpty()
                var minTrailing = Double.POSITIVE_INFINITY

                neighbors.forEach { (idxB, sep) ->
                    val busB = buses[idxB]
                    if (isBusBehind(lead = busA, candidate = busB) && (sep < minTrailing)) {
                        minTrailing = sep
                    }
                }

                result[idxA] = busA.copy(
                    bunchingCount = component.size,
                    hasBusBehind = minTrailing.isFinite(),
                    trailingBusDistanceMeters = minTrailing.takeIf { it.isFinite() },
                )
            }
        }
    }

    return result
}

/**
 * Finds the soonest approaching bus that has not yet passed [boardingStopKey] along its route.
 */
fun findNextBoardingBus(
    buses: List<LiveBusState>,
    boardingStopKey: String,
    boardingStopName: String,
    stopAlongPositions: (TransitRoute, String) -> List<Double>,
): UpcomingBoardingArrival? {
    return findNextBoardingBusForBus(
        buses = buses,
        boardingStopKey = boardingStopKey,
        boardingStopName = boardingStopName,
        stopAlongPositions = { bus, key -> stopAlongPositions(bus.route, key) },
    )
}

internal fun findNextBoardingBusForBus(
    buses: List<LiveBusState>,
    boardingStopKey: String,
    boardingStopName: String,
    stopAlongPositions: (LiveBusState, String) -> List<Double>,
): UpcomingBoardingArrival? {
    if (buses.isEmpty() || boardingStopKey.isBlank()) return null

    var best: UpcomingBoardingArrival? = null

    buses.forEach { bus ->
        if (!bus.isSnappedToRoute) return@forEach
        val hasVariantGeometry = bus.route.geometryForGtfsId(bus.gtfsRouteId) != null
        if (!hasVariantGeometry && (boardingStopKey !in bus.route.stopKeySet)) return@forEach

        val stopAlongs = stopAlongPositions(bus, boardingStopKey)
        if (stopAlongs.isEmpty()) return@forEach

        val targetAlong = stopAlongs
            .filter { it >= bus.alongRouteMeters - BOARDING_PASS_MARGIN_METERS }
            .minOrNull()
            ?: return@forEach

        val remainingMeters = (targetAlong - bus.alongRouteMeters).coerceAtLeast(0.0)
        val cruiseSpeed     = bus.speedMetersPerSecond
            ?.takeIf { it >= MIN_MEASURED_BOARDING_SPEED_MPS }
            ?: fallbackCruiseSpeedMps(bus.route.agency)

        val etaSeconds = if (remainingMeters <= BOARDING_PASS_MARGIN_METERS) {
            0
        } else {
            (remainingMeters / cruiseSpeed).roundToInt().coerceAtLeast(10)
        }

        val candidate = UpcomingBoardingArrival(
            bus = bus,
            boardingStopKey = boardingStopKey,
            boardingStopName = boardingStopName,
            distanceMeters = remainingMeters,
            etaSeconds = etaSeconds,
        )

        val currentBest = best
        if (
            (currentBest == null) ||
            (candidate.etaSeconds < currentBest.etaSeconds) ||
            ((candidate.etaSeconds == currentBest.etaSeconds) && (candidate.distanceMeters < currentBest.distanceMeters))
        ) {
            best = candidate
        }
    }

    return best
}

/**
 * Computes dashed route geometry slices from the closest upstream snapped bus up to each
 * boarding or transfer station in [targets].
 *
 * For every leg target, only buses assigned to [ApproachingLegTarget.routeId] that have not
 * yet passed [ApproachingLegTarget.stopKey] are considered; the closest upstream vehicle
 * wins, and its route polyline is sliced from the bus's current projected position up to
 * the station.
 */
fun findApproachingRouteSegments(
    buses: List<LiveBusState>,
    targets: List<ApproachingLegTarget>,
    stopAlongPositions: (TransitRoute, String) -> List<Double>,
    sliceRouteCoords: (TransitRoute, Double, Double) -> List<Pair<Double, Double>>,
): List<ApproachingRouteSegment> {
    return findApproachingRouteSegmentsForBus(
        buses = buses,
        targets = targets,
        stopAlongPositions = { bus, key -> stopAlongPositions(bus.route, key) },
        sliceRouteCoords = { bus, start, end -> sliceRouteCoords(bus.route, start, end) },
    )
}

internal fun findApproachingRouteSegmentsForBus(
    buses: List<LiveBusState>,
    targets: List<ApproachingLegTarget>,
    stopAlongPositions: (LiveBusState, String) -> List<Double>,
    sliceRouteCoords: (LiveBusState, Double, Double) -> List<Pair<Double, Double>>,
): List<ApproachingRouteSegment> {
    if (buses.isEmpty() || targets.isEmpty()) return emptyList()

    val segments = ArrayList<ApproachingRouteSegment>(targets.size)

    targets.forEach { target ->
        if (target.routeId.isBlank() || target.stopKey.isBlank()) return@forEach

        var bestBus: LiveBusState? = null
        var bestTargetAlong        = Double.POSITIVE_INFINITY
        var bestRemaining          = Double.POSITIVE_INFINITY

        buses.forEach { bus ->
            if (!bus.isSnappedToRoute) return@forEach
            if (bus.route.id != target.routeId) return@forEach
            val hasVariantGeometry = bus.route.geometryForGtfsId(bus.gtfsRouteId) != null
            if (!hasVariantGeometry && (target.stopKey !in bus.route.stopKeySet)) return@forEach

            val stopAlongs = stopAlongPositions(bus, target.stopKey)
            if (stopAlongs.isEmpty()) return@forEach

            val targetAlong = stopAlongs
                .filter { it > bus.alongRouteMeters + MIN_APPROACHING_SEGMENT_METERS }
                .minOrNull()
                ?: return@forEach

            val remaining = targetAlong - bus.alongRouteMeters
            if (remaining < bestRemaining) {
                bestRemaining   = remaining
                bestTargetAlong = targetAlong
                bestBus         = bus
            }
        }

        val chosenBus = bestBus ?: return@forEach
        val coords    = sliceRouteCoords(chosenBus, chosenBus.alongRouteMeters, bestTargetAlong)
        if (coords.size >= 2) {
            segments.add(
                ApproachingRouteSegment(
                    legIndex = target.legIndex,
                    routeId = target.routeId,
                    vehicleId = chosenBus.vehicleId,
                    stopKey = target.stopKey,
                    colorHex = chosenBus.route.colorHex,
                    coords = coords,
                ),
            )
        }
    }

    return segments
}

/**
 * Stateful multi-sample matcher that detects when the user is riding one of the tracked buses
 * by combining GPS proximity, movement heading alignment, and speed compatibility.
 */
class BoardedBusDetector {
    private val streakByVehicleId = HashMap<String, Int>()

    fun clear() {
        streakByVehicleId.clear()
    }

    fun evaluate(
        buses: List<LiveBusState>,
        userLocation: UserLocation?,
        dismissedVehicleId: String?,
        followedVehicleId: String?,
    ): DetectedBoardedBus? {
        if ((userLocation == null) || buses.isEmpty()) {
            streakByVehicleId.clear()
            return null
        }

        val accuracyBonus = (userLocation.accuracyMeters ?: 15f)
            .toDouble()
            .coerceIn(0.0, BOARDED_MAX_ACCURACY_BONUS_METERS)
        val maxDistance = (BOARDED_BASE_DISTANCE_METERS + accuracyBonus)
            .coerceAtMost(BOARDED_MAX_DISTANCE_METERS)

        val activeIds = HashSet<String>(buses.size * 2)
        var bestMatch: DetectedBoardedBus? = null

        buses.forEach { bus ->
            activeIds.add(bus.vehicleId)

            val distDisplay = distanceMeters(
                userLocation.longitude,
                userLocation.latitude,
                bus.displayLon,
                bus.displayLat,
            )
            val distCertain = distanceMeters(
                userLocation.longitude,
                userLocation.latitude,
                bus.certainLon,
                bus.certainLat,
            )
            val minDist = minOf(distDisplay, distCertain)

            if (minDist > maxDistance) {
                streakByVehicleId.remove(bus.vehicleId)
                return@forEach
            }

            val score = scoreCandidate(
                bus = bus,
                userLocation = userLocation,
                distanceMeters = minDist,
                maxDistance = maxDistance,
            )

            val prevStreak = streakByVehicleId[bus.vehicleId] ?: 0
            val nextStreak = if (score >= BOARDED_STREAK_MIN_SCORE) {
                (prevStreak + 1).coerceAtMost(BOARDED_MAX_STREAK)
            } else {
                (prevStreak - 1).coerceAtLeast(0)
            }

            if (nextStreak > 0) {
                streakByVehicleId[bus.vehicleId] = nextStreak
            } else {
                streakByVehicleId.remove(bus.vehicleId)
            }

            if ((bus.vehicleId == dismissedVehicleId) || (bus.vehicleId == followedVehicleId)) {
                return@forEach
            }

            val qualifies = ((nextStreak >= BOARDED_STREAK_REQUIRED) && (score >= BOARDED_STREAK_MIN_SCORE)) ||
                ((minDist <= BOARDED_INSTANT_MAX_DISTANCE) && (score >= BOARDED_INSTANT_MIN_SCORE))
            if (!qualifies) return@forEach

            val candidate = DetectedBoardedBus(
                bus = bus,
                distanceMeters = minDist,
                confidenceScore = score,
            )

            val currentBest = bestMatch
            if (
                (currentBest == null) ||
                (candidate.confidenceScore > currentBest.confidenceScore) ||
                ((candidate.confidenceScore == currentBest.confidenceScore) && (candidate.distanceMeters < currentBest.distanceMeters))
            ) {
                bestMatch = candidate
            }
        }

        val iterator = streakByVehicleId.keys.iterator()
        while (iterator.hasNext()) {
            if (iterator.next() !in activeIds) iterator.remove()
        }

        return bestMatch
    }

    private fun scoreCandidate(
        bus: LiveBusState,
        userLocation: UserLocation,
        distanceMeters: Double,
        maxDistance: Double,
    ): Float {
        var score = ((1.0 - (distanceMeters / maxDistance)).coerceIn(0.0, 1.0) * 0.65)
        if (distanceMeters <= 25.0) score += 0.15

        val userSpeed   = userLocation.speedMetersPerSecond
        val userBearing = userLocation.bearingDegrees
        if ((userSpeed != null) && (userSpeed >= BOARDED_MOVING_SPEED_MPS) && (userBearing != null)) {
            val headingDiff = angularDifferenceDegrees(userBearing.toDouble(), bus.bearingDegrees)
            score += when {
                headingDiff <= 45.0  -> 0.25
                headingDiff <= 80.0  -> 0.05
                headingDiff >= 110.0 -> -0.45
                else                 -> -0.15
            }
        }

        val busSpeed = bus.speedMetersPerSecond
        if ((userSpeed != null) && (userSpeed >= 2.0f) && (busSpeed != null) && (busSpeed >= 2.0)) {
            val speedDiff = abs(userSpeed.toDouble() - busSpeed)
            score += when {
                speedDiff <= 4.0 -> 0.15
                speedDiff <= 7.0 -> 0.05
                else             -> -0.15
            }
        }

        return score.coerceIn(0.0, 1.0).toFloat()
    }
}

private fun computeBunchingSeparationMeters(
    busA: LiveBusState,
    busB: LiveBusState,
): Double? {
    val headingDiff = angularDifferenceDegrees(busA.bearingDegrees, busB.bearingDegrees)
    if (headingDiff > BUNCHING_MAX_HEADING_DIFF_DEGREES) return null

    val planar = distanceMeters(busA.displayLon, busA.displayLat, busB.displayLon, busB.displayLat)
    return if (busA.isSnappedToRoute && busB.isSnappedToRoute && (planar <= BUNCHING_PLANAR_GUARD_METERS)) {
        abs(busA.alongRouteMeters - busB.alongRouteMeters)
    } else {
        planar
    }
}

private fun isBusBehind(
    lead: LiveBusState,
    candidate: LiveBusState,
): Boolean {
    if (lead.isSnappedToRoute && candidate.isSnappedToRoute) {
        return candidate.alongRouteMeters < lead.alongRouteMeters - 1.0
    }
    val rad     = lead.bearingDegrees * (PI / 180.0)
    val fwdEast = sin(rad)
    val fwdNorth = cos(rad)
    val dEast   = candidate.displayLon - lead.displayLon
    val dNorth  = candidate.displayLat - lead.displayLat
    return ((dEast * fwdEast) + (dNorth * fwdNorth)) < 0.0
}

internal fun angularDifferenceDegrees(
    bearingA: Double,
    bearingB: Double,
): Double {
    val diff = abs((bearingA - bearingB) % 360.0)
    return if (diff > 180.0) 360.0 - diff else diff
}
