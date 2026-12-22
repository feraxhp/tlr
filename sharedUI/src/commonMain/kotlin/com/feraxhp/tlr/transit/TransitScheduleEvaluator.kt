package com.feraxhp.tlr.transit

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus

import com.feraxhp.tlr.transit.favorites.TransitFavorite


const val CLOSING_SOON_THRESHOLD_MINUTES = 30

/**
 * Evaluates live-aware operating status ([RouteOperatingStatus]) for routes and saved favorites
 * using Bogotá local time, bundled/computed Colombian holidays, static GTFS schedules, and
 * real-time bus counts from `positions.pb`.
 */
object TransitScheduleEvaluator {

    fun evaluate(
        route: TransitRoute,
        nowBogota: LocalDateTime,
        gtfsHolidays: Set<LocalDate> = emptySet(),
        activeLiveBusCount: Int = 0,
    ): RouteOperatingStatus {
        val schedule = route.schedule
        if (schedule.isEmpty) return RouteOperatingStatus.Unknown

        val today     = nowBogota.date
        val minute    = BogotaTransitCalendar.minuteOfDay(nowBogota)
        val yesterday = today.minus(1, DateTimeUnit.DAY)

        // 1. Check post-midnight carry-over from yesterday's operating shift (e.g. 24:39 -> 00:39).
        val prevDayType = BogotaTransitCalendar.serviceDayType(yesterday, gtfsHolidays)
        val prevWindows = schedule.windowsFor(prevDayType)
        val prevActive  = prevWindows.lastOrNull { it.containsPostMidnightFromPreviousDay(minute) }
        if (prevActive != null) {
            val remaining = (prevActive.endMinute - MINUTES_PER_DAY) - minute
            return if (remaining <= CLOSING_SOON_THRESHOLD_MINUTES) {
                RouteOperatingStatus.ClosingSoon(
                    closesAtMinute = prevActive.endMinute,
                    isPastStaticClose = false,
                    liveBusCount = activeLiveBusCount,
                )
            } else {
                RouteOperatingStatus.InService(
                    closesAtMinute = prevActive.endMinute,
                    window = prevActive,
                )
            }
        }

        // 2. Check today's operating windows (supporting split peak-hour shifts).
        val todayType    = BogotaTransitCalendar.serviceDayType(today, gtfsHolidays)
        val todayWindows = schedule.windowsFor(todayType)
        val todayActive  = todayWindows.firstOrNull { it.contains(minute) }
        if (todayActive != null) {
            val remaining = todayActive.endMinute - minute
            return if (remaining <= CLOSING_SOON_THRESHOLD_MINUTES) {
                RouteOperatingStatus.ClosingSoon(
                    closesAtMinute = todayActive.endMinute,
                    isPastStaticClose = false,
                    liveBusCount = activeLiveBusCount,
                )
            } else {
                RouteOperatingStatus.InService(
                    closesAtMinute = todayActive.endMinute,
                    window = todayActive,
                )
            }
        }

        // 3. Live-bus override: if static schedule says closed but GTFS-RT still reports live
        //    vehicles on this route, classify as last buses closing soon instead of out of service.
        if (activeLiveBusCount > 0) {
            val referenceClose = todayWindows.lastOrNull { it.endMinute < minute }?.endMinute
                ?: prevWindows.lastOrNull()?.endMinute
                ?: todayWindows.lastOrNull()?.endMinute
                ?: minute
            return RouteOperatingStatus.ClosingSoon(
                closesAtMinute = referenceClose,
                isPastStaticClose = true,
                liveBusCount = activeLiveBusCount,
            )
        }

        // 4. Out of service: find the next upcoming opening window today (before first shift
        //    or during a midday split-schedule gap) or within the next 7 days.
        val nextTodayWindow = todayWindows.firstOrNull { minute < it.startMinute }
        if (nextTodayWindow != null) {
            val openTime = formatMinutesAmPm(nextTodayWindow.startMinute)
            return RouteOperatingStatus.OutOfService(
                nextOpenDayLabel = "Hoy",
                nextOpenMinute = nextTodayWindow.startMinute,
                badgeText = "Abre $openTime",
                detailText = "Fuera de servicio · Abre hoy a las $openTime",
            )
        }

        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        for (offset in 1..7) {
            val candidateDate = today.plus(offset, DateTimeUnit.DAY)
            val candDayType   = BogotaTransitCalendar.serviceDayType(candidateDate, gtfsHolidays)
            val candWindow    = schedule.windowsFor(candDayType).firstOrNull() ?: continue
            val openTime      = formatMinutesAmPm(candWindow.startMinute)

            val (shortDay, fullDay) = if (candidateDate == tomorrow) {
                "mañana" to "mañana"
            } else {
                val short = BogotaTransitCalendar.spanishShortDayName(candidateDate.dayOfWeek)
                val full  = BogotaTransitCalendar.spanishWeekdayName(candidateDate.dayOfWeek).lowercase()
                short to "el $full"
            }

            return RouteOperatingStatus.OutOfService(
                nextOpenDayLabel = shortDay,
                nextOpenMinute = candWindow.startMinute,
                badgeText = if (candidateDate == tomorrow) "Abre $openTime" else "Abre $shortDay $openTime",
                detailText = "Fuera de servicio · Abre $fullDay a las $openTime",
            )
        }

        return RouteOperatingStatus.OutOfService(
            nextOpenDayLabel = null,
            nextOpenMinute = null,
            badgeText = "Fuera de servicio",
            detailText = "Fuera de servicio",
        )
    }

    /**
     * Evaluates Ciclovía detour impact (including omitted stops on saved journeys) and current
     * service availability for a persisted [TransitFavorite].
     */
    fun evaluateFavoriteAlert(
        favorite: TransitFavorite,
        routeIndex: TransitRouteIndex,
        cicloviaStatus: CicloviaStatus,
        nowBogota: LocalDateTime,
        liveBusCountByRouteId: Map<String, Int>,
    ): FavoriteServiceAlert {
        return when (favorite) {
            is TransitFavorite.Station -> FavoriteServiceAlert()

            is TransitFavorite.Route -> {
                val route = routeIndex.resolveRoute(favorite.routeId) ?: return FavoriteServiceAlert()
                val status = evaluate(
                    route = route,
                    nowBogota = nowBogota,
                    gtfsHolidays = routeIndex.holidayDates,
                    activeLiveBusCount = liveBusCountByRouteId[route.id] ?: 0,
                )
                val cicloviaAffected = cicloviaStatus.isEffectiveActive && route.hasCicloviaVariant
                FavoriteServiceAlert(
                    affectedByCiclovia = cicloviaAffected,
                    cicloviaStopsAffected = false,
                    cicloviaAffectedCodes = if (cicloviaAffected) listOf(route.shortName) else emptyList(),
                    outOfServiceBadge = (status as? RouteOperatingStatus.OutOfService)?.badgeText,
                    isClosingSoon = status.isClosingSoon,
                )
            }

            is TransitFavorite.Journey -> {
                val affectedCodes   = ArrayList<String>(favorite.legs.size)
                var stopsAffected   = false
                var firstOutBadge: String? = null
                var anyClosingSoon  = false

                favorite.legs.forEach { leg ->
                    val route = routeIndex.resolveRoute(leg.routeId) ?: return@forEach
                    if (cicloviaStatus.isEffectiveActive && route.hasCicloviaVariant) {
                        affectedCodes.add(route.shortName)
                        if ((leg.fromStopKey !in route.stopKeySet) || (leg.toStopKey !in route.stopKeySet)) {
                            stopsAffected = true
                        }
                    }
                    val status = evaluate(
                        route = route,
                        nowBogota = nowBogota,
                        gtfsHolidays = routeIndex.holidayDates,
                        activeLiveBusCount = liveBusCountByRouteId[route.id] ?: 0,
                    )
                    when (status) {
                        is RouteOperatingStatus.OutOfService -> {
                            if (firstOutBadge == null) firstOutBadge = status.badgeText
                        }
                        is RouteOperatingStatus.ClosingSoon -> {
                            anyClosingSoon = true
                        }
                        else -> Unit
                    }
                }

                FavoriteServiceAlert(
                    affectedByCiclovia = affectedCodes.isNotEmpty(),
                    cicloviaStopsAffected = stopsAffected,
                    cicloviaAffectedCodes = affectedCodes.distinct(),
                    outOfServiceBadge = firstOutBadge,
                    isClosingSoon = anyClosingSoon && (firstOutBadge == null),
                )
            }
        }
    }
}
