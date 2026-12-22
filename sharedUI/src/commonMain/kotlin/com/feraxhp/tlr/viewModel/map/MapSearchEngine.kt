package com.feraxhp.tlr.viewModel.map

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

import com.feraxhp.tlr.viewModel.MapSearchResults
import com.feraxhp.tlr.viewModel.NearbyStopItem
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.distanceMeters
import com.feraxhp.tlr.map.location.UserLocation
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


private const val MAX_SEARCH_STOPS  = 18
private const val MAX_SEARCH_ROUTES = 14
private const val MAX_NEARBY_STOPS  = 5

/**
 * Coordinates live accent-insensitive transit search across routes, stations, and SITP stops,
 * as well as GPS-ranked nearby stop suggestions.
 */
internal class MapSearchEngine(
    scope: CoroutineScope,
    userLocation: StateFlow<UserLocation?>,
    isTmOnlyFlow: Flow<Boolean>,
    stopDirectory: StateFlow<TransitStopDirectory>,
    effectiveRouteIndex: StateFlow<TransitRouteIndex>,
) {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val nearbyStops: StateFlow<List<NearbyStopItem>> = combine(
        userLocation,
        isTmOnlyFlow,
        stopDirectory,
    ) { location, tmOnly, directory ->
        if (location == null) return@combine emptyList()
        findNearbyStops(
            location = location,
            tmOnly = tmOnly,
            directory = directory,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val searchResults: StateFlow<MapSearchResults> = combine(
        _searchQuery,
        isTmOnlyFlow,
        stopDirectory,
        effectiveRouteIndex,
    ) { rawQuery, tmOnly, directory, routeIndex ->
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) {
            return@combine MapSearchResults(query = "", isTmOnlyFiltered = tmOnly)
        }
        val normalized = normalizeSearchText(trimmed)
        searchTransitNetwork(
            rawQuery = trimmed,
            normalizedQuery = normalized,
            tmOnly = tmOnly,
            directory = directory,
            routeIndex = routeIndex,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = MapSearchResults(),
        )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearSearchQuery() {
        _searchQuery.value = ""
    }
}

private fun findNearbyStops(
    location: UserLocation,
    tmOnly: Boolean,
    directory: TransitStopDirectory,
): List<NearbyStopItem> {
    if (!location.longitude.isFinite() || !location.latitude.isFinite()) return emptyList()

    val candidates = ArrayList<NearbyStopItem>(
        directory.tmStationsByKey.size + if (tmOnly) 0 else directory.sitpStopsByKey.size,
    )

    directory.tmStationsByKey.values.forEach { stop ->
        val dist = distanceMeters(location.longitude, location.latitude, stop.longitude, stop.latitude)
        candidates.add(NearbyStopItem(stop = stop, distanceMeters = dist))
    }

    if (!tmOnly) {
        directory.sitpStopsByKey.values.forEach { stop ->
            val dist = distanceMeters(location.longitude, location.latitude, stop.longitude, stop.latitude)
            candidates.add(NearbyStopItem(stop = stop, distanceMeters = dist))
        }
    }

    if (candidates.isEmpty()) return emptyList()
    candidates.sortBy { it.distanceMeters }
    return if (candidates.size > MAX_NEARBY_STOPS) {
        candidates.subList(0, MAX_NEARBY_STOPS)
    } else {
        candidates
    }
}

private fun searchTransitNetwork(
    rawQuery: String,
    normalizedQuery: String,
    tmOnly: Boolean,
    directory: TransitStopDirectory,
    routeIndex: TransitRouteIndex,
): MapSearchResults {
    val matchedRoutes = routeIndex.routes
        .asSequence()
        .mapNotNull { route ->
            val score = scoreRouteSearchMatch(route, normalizedQuery) ?: return@mapNotNull null
            score to route
        }
        .sortedWith(
            compareBy(
                { it.first },
                { it.second.agency.sortOrder },
                { it.second.shortName.length },
                { it.second.shortName },
            ),
        )
        .take(MAX_SEARCH_ROUTES)
        .map { it.second }
        .toList()

    val scoredStops = ArrayList<Pair<Int, SelectedStop>>()

    directory.tmStationsByKey.values.forEach { stop ->
        val nameNorm = normalizeSearchText(stop.name)
        val numNorm  = normalizeSearchText(stop.station.stationNumber)
        val addrNorm = normalizeSearchText(stop.address)
        val score = when {
            nameNorm == normalizedQuery          -> 0
            numNorm == normalizedQuery           -> 0
            nameNorm.startsWith(normalizedQuery) -> 1
            nameNorm.contains(normalizedQuery)   -> 2
            numNorm.startsWith(normalizedQuery)  -> 2
            addrNorm.contains(normalizedQuery)   -> 4
            else                                 -> return@forEach
        }
        scoredStops.add(score to stop)
    }

    if (!tmOnly) {
        directory.sitpStopsByKey.values.forEach { stop ->
            val cenefaNorm = normalizeSearchText(stop.stop.cenefa)
            val nameNorm   = normalizeSearchText(stop.name)
            val addrNorm   = normalizeSearchText(stop.address)
            val score = when {
                cenefaNorm == normalizedQuery          -> 1
                cenefaNorm.startsWith(normalizedQuery) -> 2
                nameNorm.startsWith(normalizedQuery)   -> 3
                nameNorm.contains(normalizedQuery)     -> 5
                addrNorm.contains(normalizedQuery)     -> 6
                else                                   -> return@forEach
            }
            scoredStops.add(score to stop)
        }
    }

    val matchedStops = scoredStops
        .sortedWith(
            compareBy(
                { it.first },
                { if (it.second is SelectedStop.TransMilenio) 0 else 1 },
                { it.second.name.length },
                { it.second.name },
            ),
        )
        .take(MAX_SEARCH_STOPS)
        .map { it.second }

    return MapSearchResults(
        query = rawQuery,
        routes = matchedRoutes,
        stops = matchedStops,
        isTmOnlyFiltered = tmOnly,
    )
}

/**
 * Scores a [TransitRoute] against an already-normalized search query across its canonical
 * `shortName`, paired/absorbed `aliasShortNames`, and `longName`. Lower scores rank higher.
 */
internal fun scoreRouteSearchMatch(
    route: TransitRoute,
    normalizedQuery: String,
): Int? {
    val shortNorm = normalizeSearchText(route.shortName)
    if (shortNorm == normalizedQuery) return 0

    var bestAliasScore = Int.MAX_VALUE
    route.aliasShortNames.forEach { alias ->
        val aliasNorm = normalizeSearchText(alias)
        val candidate = when {
            aliasNorm == normalizedQuery          -> 1
            aliasNorm.startsWith(normalizedQuery) -> 3
            aliasNorm.contains(normalizedQuery)   -> 5
            else                                  -> Int.MAX_VALUE
        }
        if (candidate < bestAliasScore) bestAliasScore = candidate
    }
    if (bestAliasScore == 1) return 1

    if (shortNorm.startsWith(normalizedQuery)) return 2
    if (bestAliasScore == 3) return 3
    if (shortNorm.contains(normalizedQuery)) return 4
    if (bestAliasScore == 5) return 5

    val longNorm = normalizeSearchText(route.longName)
    return when {
        longNorm.startsWith(normalizedQuery) -> 6
        longNorm.contains(normalizedQuery)   -> 7
        else                                 -> null
    }
}

/**
 * Lowercases and strips common Spanish diacritics for fast accent-insensitive matching
 * across Kotlin Multiplatform targets (no `java.text.Normalizer` dependency).
 */
private fun normalizeSearchText(input: String): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder(input.length)
    for (ch in input) {
        if (ch in '\u0300'..'\u036F') continue
        val mapped = when (ch.lowercaseChar()) {
            'á', 'à', 'ä', 'â' -> 'a'
            'é', 'è', 'ë', 'ê' -> 'e'
            'í', 'ì', 'ï', 'î' -> 'i'
            'ó', 'ò', 'ö', 'ô' -> 'o'
            'ú', 'ù', 'ü', 'û' -> 'u'
            'ñ'                -> 'n'
            else               -> ch.lowercaseChar()
        }
        sb.append(mapped)
    }
    return sb.toString()
}
