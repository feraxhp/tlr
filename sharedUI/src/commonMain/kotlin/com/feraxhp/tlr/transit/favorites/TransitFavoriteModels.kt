package com.feraxhp.tlr.transit.favorites

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

import androidx.compose.runtime.Immutable

import com.feraxhp.tlr.transit.realtime.LiveBusState
import com.feraxhp.tlr.transit.ActiveJourneyDetail
import com.feraxhp.tlr.transit.TransferHubGroup
import com.feraxhp.tlr.transit.JourneyOption
import com.feraxhp.tlr.transit.SelectedStop
import com.feraxhp.tlr.transit.TransitRoute


/**
 * Persisted bus leg belonging to a favorite journey, capturing the exact chosen route
 * and its boarding/alighting stop pair so the journey can be restored without recalculation.
 */
@Immutable
@Serializable
data class SavedJourneyLeg(
    val fromStopKey: String,
    val toStopKey: String,
    val fromStopName: String,
    val toStopName: String,
    val routeId: String,
    val routeShortName: String,
    val routeColorHex: String,
)

/**
 * User-saved transit bookmark persisted locally across app restarts.
 */
@Immutable
@Serializable
sealed interface TransitFavorite {
    val id: String
    val name: String
    val createdAtMillis: Long

    @Immutable
    @Serializable
    @SerialName("station")
    data class Station(
        override val id: String,
        override val name: String,
        val stopKey: String,
        val zoneLetter: String,
        val isTm: Boolean,
        val subtitle: String,
        override val createdAtMillis: Long,
    ) : TransitFavorite

    @Immutable
    @Serializable
    @SerialName("route")
    data class Route(
        override val id: String,
        override val name: String,
        val routeId: String,
        val shortName: String,
        val longName: String,
        val colorHex: String,
        val agencyLabel: String,
        override val createdAtMillis: Long,
    ) : TransitFavorite

    @Immutable
    @Serializable
    @SerialName("journey")
    data class Journey(
        override val id: String,
        override val name: String,
        val journeyId: String,
        val stopKeys: List<String>,
        val originName: String,
        val destinationName: String,
        val legs: List<SavedJourneyLeg>,
        val sitpDestinationRadiusMeters: Int = 0,
        override val createdAtMillis: Long,
    ) : TransitFavorite {
        val isTransfer: Boolean get() = legs.size > 1
        val legRouteIds: List<String> get() = legs.map { it.routeId }
        val routeSummary: String get() = legs.joinToString(" → ") { it.routeShortName }
    }
}

/**
 * Transient target inspected by the long-press favorites context menu before saving,
 * renaming, deleting, or replacing an existing favorite.
 */
@Immutable
sealed interface FavoriteCandidate {
    val defaultName: String
    val subtitle: String

    @Immutable
    data class Station(
        val stopKey: String,
        override val defaultName: String,
        val zoneLetter: String,
        val isTm: Boolean,
        override val subtitle: String,
    ) : FavoriteCandidate

    @Immutable
    data class Route(
        val routeId: String,
        val shortName: String,
        val longName: String,
        val colorHex: String,
        val agencyLabel: String,
    ) : FavoriteCandidate {
        override val defaultName: String
            get() = if (longName.isNotBlank()) "$shortName · $longName" else shortName

        override val subtitle: String
            get() = agencyLabel
    }

    @Immutable
    data class Journey(
        val journeyId: String,
        val stopKeys: List<String>,
        val originName: String,
        val destinationName: String,
        val legs: List<SavedJourneyLeg>,
        val sitpDestinationRadiusMeters: Int = 0,
    ) : FavoriteCandidate {
        val isTransfer: Boolean get() = legs.size > 1
        val routeSummary: String get() = legs.joinToString(" → ") { it.routeShortName }

        override val defaultName: String
            get() = if (originName.isNotBlank() && destinationName.isNotBlank()) {
                "$originName → $destinationName"
            } else {
                routeSummary
            }

        override val subtitle: String
            get() = if (isTransfer) "Transbordo · $routeSummary" else "Directo · $routeSummary"
    }

    companion object {
        fun fromStop(stop: SelectedStop): Station {
            val isTm     = stop is SelectedStop.TransMilenio
            val subtitle = when (stop) {
                is SelectedStop.TransMilenio -> buildString {
                    append(if (stop.isPortal) "Portal TransMilenio" else "Estación TransMilenio")
                    if (stop.zoneLetter.isNotBlank()) {
                        append(" · Zona ")
                        append(stop.zoneLetter)
                    }
                }
                is SelectedStop.Sitp -> buildString {
                    append("Paradero SITP")
                    if (stop.stop.cenefa.isNotBlank()) {
                        append(" · ")
                        append(stop.stop.cenefa)
                    }
                }
            }
            return Station(
                stopKey = stop.stopKey,
                defaultName = stop.name.ifBlank { stop.stopKey },
                zoneLetter = stop.zoneLetter,
                isTm = isTm,
                subtitle = subtitle,
            )
        }

        fun fromRoute(route: TransitRoute): Route = Route(
            routeId = route.id,
            shortName = route.shortName,
            longName = route.longName,
            colorHex = route.colorHex,
            agencyLabel = route.agency.label,
        )

        fun fromLiveBus(bus: LiveBusState): Route = fromRoute(bus.route)

        fun fromDirectJourney(
            journey: JourneyOption,
            selectedStopKeys: List<String>,
            sitpDestinationRadiusMeters: Int,
        ): Journey {
            val legs = journey.legs.map { leg ->
                SavedJourneyLeg(
                    fromStopKey = leg.fromStopKey,
                    toStopKey = leg.toStopKey,
                    fromStopName = leg.fromStopName,
                    toStopName = leg.toStopName,
                    routeId = leg.route.id,
                    routeShortName = leg.route.shortName,
                    routeColorHex = leg.route.colorHex,
                )
            }
            val effectiveKeys = selectedStopKeys.ifEmpty {
                listOfNotNull(legs.firstOrNull()?.fromStopKey, legs.lastOrNull()?.toStopKey)
            }
            return Journey(
                journeyId = journey.id,
                stopKeys = effectiveKeys,
                originName = legs.firstOrNull()?.fromStopName.orEmpty(),
                destinationName = legs.lastOrNull()?.toStopName.orEmpty(),
                legs = legs,
                sitpDestinationRadiusMeters = sitpDestinationRadiusMeters,
            )
        }

        fun fromTransferHub(
            group: TransferHubGroup,
            selectedStopKeys: List<String>,
            sitpDestinationRadiusMeters: Int,
        ): Journey {
            val legs = group.bestJourney.legs.map { leg ->
                SavedJourneyLeg(
                    fromStopKey = leg.fromStopKey,
                    toStopKey = leg.toStopKey,
                    fromStopName = leg.fromStopName,
                    toStopName = leg.toStopName,
                    routeId = leg.route.id,
                    routeShortName = leg.route.shortName,
                    routeColorHex = leg.route.colorHex,
                )
            }
            val effectiveKeys = selectedStopKeys.ifEmpty {
                listOfNotNull(legs.firstOrNull()?.fromStopKey, legs.lastOrNull()?.toStopKey)
            }
            return Journey(
                journeyId = group.id,
                stopKeys = effectiveKeys,
                originName = legs.firstOrNull()?.fromStopName.orEmpty(),
                destinationName = legs.lastOrNull()?.toStopName.orEmpty(),
                legs = legs,
                sitpDestinationRadiusMeters = sitpDestinationRadiusMeters,
            )
        }

        fun fromActiveJourney(
            detail: ActiveJourneyDetail,
            selectedStopKeys: List<String>,
            sitpDestinationRadiusMeters: Int,
        ): Journey {
            val legs = detail.legs.map { leg ->
                SavedJourneyLeg(
                    fromStopKey = leg.fromStopKey,
                    toStopKey = leg.toStopKey,
                    fromStopName = leg.fromStopName,
                    toStopName = leg.toStopName,
                    routeId = leg.activeRoute.id,
                    routeShortName = leg.activeRoute.shortName,
                    routeColorHex = leg.activeRoute.colorHex,
                )
            }
            val effectiveKeys = selectedStopKeys.ifEmpty {
                listOfNotNull(legs.firstOrNull()?.fromStopKey, legs.lastOrNull()?.toStopKey)
            }
            return Journey(
                journeyId = detail.id,
                stopKeys = effectiveKeys,
                originName = legs.firstOrNull()?.fromStopName.orEmpty(),
                destinationName = legs.lastOrNull()?.toStopName.orEmpty(),
                legs = legs,
                sitpDestinationRadiusMeters = sitpDestinationRadiusMeters,
            )
        }

        fun fromFavorite(favorite: TransitFavorite): FavoriteCandidate = when (favorite) {
            is TransitFavorite.Station -> Station(
                stopKey = favorite.stopKey,
                defaultName = favorite.name,
                zoneLetter = favorite.zoneLetter,
                isTm = favorite.isTm,
                subtitle = favorite.subtitle,
            )
            is TransitFavorite.Route -> Route(
                routeId = favorite.routeId,
                shortName = favorite.shortName,
                longName = favorite.longName,
                colorHex = favorite.colorHex,
                agencyLabel = favorite.agencyLabel,
            )
            is TransitFavorite.Journey -> Journey(
                journeyId = favorite.journeyId,
                stopKeys = favorite.stopKeys,
                originName = favorite.originName,
                destinationName = favorite.destinationName,
                legs = favorite.legs,
                sitpDestinationRadiusMeters = favorite.sitpDestinationRadiusMeters,
            )
        }
    }
}
