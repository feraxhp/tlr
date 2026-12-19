package com.feraxhp.tlr.transit.favorites

import kotlin.time.ExperimentalTime
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

import co.touchlab.kermit.Logger
import com.russhwolf.settings.Settings


private const val KEY_TRANSIT_FAVORITES_JSON = "transit_favorites_v1_json"

@Serializable
private data class FavoritesEnvelope(
    val version: Int = 1,
    val items: List<TransitFavorite> = emptyList(),
)

/**
 * Local persistent store for user-bookmarked transit stations, routes, and multi-leg
 * journeys. Backed by Multiplatform [Settings] rather than `TransitDatabase` so user
 * favorites survive transit cache refreshes and schema upgrades untouched.
 */
@OptIn(ExperimentalTime::class)
class TransitFavoritesRepository(
    private val settings: Settings = Settings(),
    private val nowMillisProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val logger = Logger.withTag("TransitFavoritesRepository")
    private val json   = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var idSequence: Long = 0L

    private val _favorites = MutableStateFlow(loadInitial())
    val favorites: StateFlow<List<TransitFavorite>> = _favorites.asStateFlow()

    /**
     * Finds an existing saved favorite matching [candidate] by its canonical transit identity.
     */
    fun findMatch(candidate: FavoriteCandidate): TransitFavorite? =
        findMatchIn(_favorites.value, candidate)

    /**
     * Saves [candidate] to favorites (or returns the existing bookmark if already saved).
     */
    fun add(
        candidate: FavoriteCandidate,
        customName: String? = null,
    ): TransitFavorite {
        val current  = _favorites.value
        val existing = findMatchIn(current, candidate)
        if (existing != null) return existing

        val now       = nowMillisProvider()
        val id        = nextUniqueId(now)
        val cleanName = customName?.trim()?.takeIf { it.isNotEmpty() } ?: candidate.defaultName

        val created: TransitFavorite = when (candidate) {
            is FavoriteCandidate.Station -> TransitFavorite.Station(
                id = id,
                name = cleanName,
                stopKey = candidate.stopKey,
                zoneLetter = candidate.zoneLetter,
                isTm = candidate.isTm,
                subtitle = candidate.subtitle,
                createdAtMillis = now,
            )
            is FavoriteCandidate.Route -> TransitFavorite.Route(
                id = id,
                name = cleanName,
                routeId = candidate.routeId,
                shortName = candidate.shortName,
                longName = candidate.longName,
                colorHex = candidate.colorHex,
                agencyLabel = candidate.agencyLabel,
                createdAtMillis = now,
            )
            is FavoriteCandidate.Journey -> TransitFavorite.Journey(
                id = id,
                name = cleanName,
                journeyId = candidate.journeyId,
                stopKeys = candidate.stopKeys,
                originName = candidate.originName,
                destinationName = candidate.destinationName,
                legs = candidate.legs,
                sitpDestinationRadiusMeters = candidate.sitpDestinationRadiusMeters,
                createdAtMillis = now,
            )
        }

        val updated = listOf(created) + current
        commit(updated)
        return created
    }

    /**
     * Updates the display name of the favorite identified by [favoriteId].
     */
    fun rename(
        favoriteId: String,
        newName: String,
    ): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false

        val current = _favorites.value
        val index   = current.indexOfFirst { it.id == favoriteId }
        if (index < 0) return false

        val updatedItem = when (val item = current[index]) {
            is TransitFavorite.Station -> item.copy(name = trimmed)
            is TransitFavorite.Route   -> item.copy(name = trimmed)
            is TransitFavorite.Journey -> item.copy(name = trimmed)
        }

        val updated = current.toMutableList().apply { set(index, updatedItem) }
        commit(updated)
        return true
    }

    /**
     * Removes the favorite identified by [favoriteId].
     */
    fun delete(favoriteId: String): Boolean {
        val current = _favorites.value
        val updated = current.filterNot { it.id == favoriteId }
        if (updated.size == current.size) return false
        commit(updated)
        return true
    }

    /**
     * Replaces the saved route legs and journey metadata of an existing favorite journey
     * while preserving its user-chosen [TransitFavorite.name] and identity.
     */
    fun replaceJourney(
        favoriteId: String,
        candidate: FavoriteCandidate.Journey,
    ): TransitFavorite.Journey? {
        val current  = _favorites.value
        val index    = current.indexOfFirst { it.id == favoriteId }
        if (index < 0) return null
        val existing = current[index] as? TransitFavorite.Journey ?: return null

        val replaced = existing.copy(
            journeyId = candidate.journeyId,
            stopKeys = candidate.stopKeys,
            originName = candidate.originName,
            destinationName = candidate.destinationName,
            legs = candidate.legs,
            sitpDestinationRadiusMeters = candidate.sitpDestinationRadiusMeters,
        )
        val updated = current.toMutableList().apply { set(index, replaced) }
        commit(updated)
        return replaced
    }

    private fun nextUniqueId(nowMillis: Long): String {
        idSequence++
        return "fav_${nowMillis}_$idSequence"
    }

    private fun loadInitial(): List<TransitFavorite> {
        val raw = settings.getStringOrNull(KEY_TRANSIT_FAVORITES_JSON) ?: return emptyList()
        return runCatching {
            json.decodeFromString(FavoritesEnvelope.serializer(), raw).items
        }.onFailure { err ->
            logger.w(err) { "Failed to decode persisted transit favorites; starting empty" }
        }.getOrDefault(emptyList())
    }

    private fun commit(items: List<TransitFavorite>) {
        _favorites.value = items
        runCatching {
            val encoded = json.encodeToString(
                FavoritesEnvelope.serializer(),
                FavoritesEnvelope(items = items),
            )
            settings.putString(KEY_TRANSIT_FAVORITES_JSON, encoded)
        }.onFailure { err ->
            logger.w(err) { "Failed to persist transit favorites" }
        }
    }

    companion object {
        fun findMatchIn(
            favorites: List<TransitFavorite>,
            candidate: FavoriteCandidate,
        ): TransitFavorite? = when (candidate) {
            is FavoriteCandidate.Station -> favorites.firstOrNull { fav ->
                (fav is TransitFavorite.Station) && (fav.stopKey == candidate.stopKey)
            }
            is FavoriteCandidate.Route -> favorites.firstOrNull { fav ->
                (fav is TransitFavorite.Route) && (fav.routeId == candidate.routeId)
            }
            is FavoriteCandidate.Journey -> favorites.firstOrNull { fav ->
                (fav is TransitFavorite.Journey) && matchesJourney(fav, candidate)
            }
        }

        private fun matchesJourney(
            saved: TransitFavorite.Journey,
            candidate: FavoriteCandidate.Journey,
        ): Boolean {
            if (saved.stopKeys != candidate.stopKeys) return false
            if (saved.legs.size != candidate.legs.size) return false
            return saved.legs.indices.all { idx ->
                val a = saved.legs[idx]
                val b = candidate.legs[idx]
                (a.routeId == b.routeId) &&
                    (a.fromStopKey == b.fromStopKey) &&
                    (a.toStopKey == b.toStopKey)
            }
        }
    }
}
