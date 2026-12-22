package com.feraxhp.tlr.viewModel.map

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDateTime

import com.feraxhp.tlr.transit.favorites.TransitFavoritesRepository
import com.feraxhp.tlr.transit.favorites.FavoriteCandidate
import com.feraxhp.tlr.transit.favorites.TransitFavorite
import com.feraxhp.tlr.transit.TransitScheduleEvaluator
import com.feraxhp.tlr.transit.FavoriteServiceAlert
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.CicloviaStatus


/**
 * Shared mutable pointers tracking which saved journey is currently open or being
 * recalculated so selection controllers can clear them without cyclic references.
 */
internal class FavoritePointerState {
    val activeJourneyId = MutableStateFlow<String?>(null)
    val recalculatingId = MutableStateFlow<String?>(null)

    fun clearActive() {
        activeJourneyId.value = null
    }

    fun clearAll() {
        activeJourneyId.value = null
        recalculatingId.value = null
    }
}

/**
 * Manages persisted transit favorites (stations, routes, and multi-leg journeys),
 * active/recalculating favorite pointers, rotated route ID resolution, and live
 * Ciclovía / schedule service alerts for saved items.
 */
internal class MapFavoritesController(
    scope: CoroutineScope,
    private val favoritesRepository: TransitFavoritesRepository,
    private val pointers: FavoritePointerState,
    private val baseRouteIndex: StateFlow<TransitRouteIndex>,
    effectiveRouteIndex: StateFlow<TransitRouteIndex>,
    cicloviaStatus: StateFlow<CicloviaStatus>,
    bogotaNow: StateFlow<LocalDateTime>,
    liveBusCountByRouteId: Flow<Map<String, Int>>,
    private val selection: MapSelectionController,
    private val onClearSelectedLiveBus: () -> Unit,
) {
    val favorites: StateFlow<List<TransitFavorite>> = favoritesRepository.favorites

    val activeFavoriteJourney: StateFlow<TransitFavorite.Journey?> = combine(
        pointers.activeJourneyId,
        favorites,
    ) { activeId, list ->
        if (activeId == null) {
            null
        } else {
            list.firstOrNull { it.id == activeId } as? TransitFavorite.Journey
        }
    }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val recalculatingFavorite: StateFlow<TransitFavorite.Journey?> = combine(
        pointers.recalculatingId,
        favorites,
    ) { recalcId, list ->
        if (recalcId == null) {
            null
        } else {
            list.firstOrNull { it.id == recalcId } as? TransitFavorite.Journey
        }
    }
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val favoriteServiceAlerts: StateFlow<Map<String, FavoriteServiceAlert>> = combine(
        favorites,
        effectiveRouteIndex,
        cicloviaStatus,
        bogotaNow,
        liveBusCountByRouteId,
    ) { savedFavorites, routeIndex, ciclovia, nowBogota, liveCounts ->
        if (savedFavorites.isEmpty() || routeIndex.routes.isEmpty()) return@combine emptyMap()
        buildMap(savedFavorites.size) {
            savedFavorites.forEach { fav ->
                val alert = TransitScheduleEvaluator.evaluateFavoriteAlert(
                    favorite = fav,
                    routeIndex = routeIndex,
                    cicloviaStatus = ciclovia,
                    nowBogota = nowBogota,
                    liveBusCountByRouteId = liveCounts,
                )
                if (alert.hasAnyAlert) {
                    put(fav.id, alert)
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyMap(),
        )

    /**
     * Opens a saved [TransitFavorite] directly on the map:
     * - [TransitFavorite.Station] selects the stop.
     * - [TransitFavorite.Route] opens Route Detail inspection and tracks its live buses.
     * - [TransitFavorite.Journey] restores the saved stops and chosen leg routes into Active
     *   Journey mode without recalculating or overwriting the favorite.
     */
    fun openFavorite(favorite: TransitFavorite) {
        onClearSelectedLiveBus()
        pointers.recalculatingId.value = null

        when (favorite) {
            is TransitFavorite.Station -> {
                pointers.activeJourneyId.value = null
                selection.replaceInput(
                    SelectionInput(
                        selectedStopKeys = listOf(favorite.stopKey),
                        isSheetDismissed = false,
                    ),
                )
            }
            is TransitFavorite.Route -> {
                pointers.activeJourneyId.value = null
                val resolvedId = baseRouteIndex.value.resolveRoute(favorite.routeId)?.id
                    ?: favorite.routeId
                selection.replaceInput(
                    SelectionInput(
                        inspectedRouteId = resolvedId,
                        isSheetDismissed = false,
                    ),
                )
            }
            is TransitFavorite.Journey -> {
                pointers.activeJourneyId.value = favorite.id
                val legOverrides = favorite.legs.mapIndexed { idx, leg -> idx to leg.routeId }.toMap()
                selection.replaceInput(
                    SelectionInput(
                        selectedStopKeys = favorite.stopKeys,
                        selectedJourneyIds = setOf(favorite.journeyId),
                        activeJourneyId = favorite.journeyId,
                        activeJourneyLegRoutes = legOverrides,
                        savedJourneyLegs = favorite.legs,
                        sitpDestinationRadiusMeters = favorite.sitpDestinationRadiusMeters,
                        isSheetDismissed = false,
                    ),
                )
            }
        }
    }

    /**
     * Exits the currently opened favorite journey and shows recalculated journey options for
     * its stops without modifying the saved favorite.
     */
    fun recalculateActiveFavoriteJourney() {
        val activeFav = activeFavoriteJourney.value ?: return
        onClearSelectedLiveBus()
        pointers.recalculatingId.value = activeFav.id
        pointers.activeJourneyId.value = null
        selection.updateInput { current ->
            current.copy(
                selectedJourneyIds = emptySet(),
                activeJourneyId = null,
                activeJourneyLegRoutes = emptyMap(),
                savedJourneyLegs = emptyList(),
                inspectedRouteId = null,
                isSheetDismissed = false,
            )
        }
    }

    fun dismissRecalculatingFavorite() {
        pointers.recalculatingId.value = null
    }

    fun findMatchingFavorite(candidate: FavoriteCandidate): TransitFavorite? =
        favoritesRepository.findMatch(candidate)

    fun addFavorite(
        candidate: FavoriteCandidate,
        customName: String? = null,
    ): TransitFavorite = favoritesRepository.add(candidate, customName)

    fun renameFavorite(
        favoriteId: String,
        newName: String,
    ): Boolean = favoritesRepository.rename(favoriteId, newName)

    fun deleteFavorite(favoriteId: String): Boolean {
        val deleted = favoritesRepository.delete(favoriteId)
        if (deleted) {
            if (pointers.activeJourneyId.value == favoriteId) {
                pointers.activeJourneyId.value = null
            }
            if (pointers.recalculatingId.value == favoriteId) {
                pointers.recalculatingId.value = null
            }
        }
        return deleted
    }

    fun replaceFavoriteJourney(
        favoriteId: String,
        candidate: FavoriteCandidate.Journey,
    ): TransitFavorite.Journey? {
        val replaced = favoritesRepository.replaceJourney(favoriteId, candidate) ?: return null
        pointers.recalculatingId.value = null
        openFavorite(replaced)
        return replaced
    }
}
