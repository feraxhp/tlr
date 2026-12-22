package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.test.Test

import kotlinx.datetime.LocalDateTime

import com.feraxhp.tlr.transit.favorites.SavedJourneyLeg
import com.feraxhp.tlr.transit.favorites.TransitFavorite


class TransitScheduleEvaluatorTest {

    private fun sampleRoute(
        id: String = "r1",
        shortName: String = "B75",
        schedule: RouteSchedule = RouteSchedule(
            weekday = TimeWindowMinutes(startMinute = 4 * 60, endMinute = 23 * 60),
            saturday = TimeWindowMinutes(startMinute = 4 * 60 + 30, endMinute = 22 * 60 + 30),
            sundayHoliday = TimeWindowMinutes(startMinute = 5 * 60, endMinute = 22 * 60),
        ),
        stops: List<TransitRouteStop> = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:2", null),
        ),
        cicloviaGtfsIds: Set<String> = emptySet(),
        variantGeometries: Map<String, RouteVariantGeometry> = emptyMap(),
    ): TransitRoute = TransitRoute(
        id = id,
        gtfsRouteIds = setOf(id) + cicloviaGtfsIds,
        shortName = shortName,
        longName = "Portal Norte",
        agency = TransitAgency.TRANSMILENIO,
        colorHex = "#D32F2F",
        stops = stops,
        encodedPolyline = "",
        stopKeySet = stops.mapTo(HashSet()) { it.stopKey },
        wagonByStopKey = emptyMap(),
        schedule = schedule,
        cicloviaGtfsIds = cicloviaGtfsIds,
        variantGeometriesByGtfsId = variantGeometries,
    )

    @Test
    fun evaluatesInServiceClosingSoonAndOutOfServiceWindows() {
        val route = sampleRoute()

        // Wednesday 10:00 -> InService
        val active = TransitScheduleEvaluator.evaluate(
            route = route,
            nowBogota = LocalDateTime(2026, 8, 19, 10, 0),
        )
        assertIs<RouteOperatingStatus.InService>(active)

        // Wednesday 22:40 -> ClosingSoon (20 min left before 23:00)
        val closing = TransitScheduleEvaluator.evaluate(
            route = route,
            nowBogota = LocalDateTime(2026, 8, 19, 22, 40),
            activeLiveBusCount = 2,
        )
        assertIs<RouteOperatingStatus.ClosingSoon>(closing)
        assertFalse(closing.isPastStaticClose)
        assertEquals(2, closing.liveBusCount)

        // Wednesday 23:15 with 0 live buses -> OutOfService, opens tomorrow at 4:00 a. m.
        val closed = TransitScheduleEvaluator.evaluate(
            route = route,
            nowBogota = LocalDateTime(2026, 8, 19, 23, 15),
            activeLiveBusCount = 0,
        )
        assertIs<RouteOperatingStatus.OutOfService>(closed)
        assertEquals("Abre 4:00 a. m.", closed.badgeText)

        // Wednesday 03:30 -> OutOfService, opens today at 4:00 a. m.
        val beforeOpen = TransitScheduleEvaluator.evaluate(
            route = route,
            nowBogota = LocalDateTime(2026, 8, 19, 3, 30),
        )
        assertIs<RouteOperatingStatus.OutOfService>(beforeOpen)
        assertEquals("Abre 4:00 a. m.", beforeOpen.badgeText)
    }

    @Test
    fun handlesPostMidnightCarryOverAndLiveBusOverrideAfterStaticClose() {
        val lateRoute = sampleRoute(
            schedule = RouteSchedule(
                weekday = TimeWindowMinutes(startMinute = 5 * 60, endMinute = 24 * 60 + 45),
                saturday = TimeWindowMinutes(startMinute = 5 * 60, endMinute = 23 * 60),
                sundayHoliday = null,
            ),
        )

        // Thursday 00:10 belongs to Wednesday's 05:00-24:45 shift (35 min remaining -> InService)
        val carryOverActive = TransitScheduleEvaluator.evaluate(
            route = lateRoute,
            nowBogota = LocalDateTime(2026, 8, 20, 0, 10),
        )
        assertIs<RouteOperatingStatus.InService>(carryOverActive)

        // Thursday 00:30 -> 15 min remaining -> ClosingSoon
        val carryOverClosing = TransitScheduleEvaluator.evaluate(
            route = lateRoute,
            nowBogota = LocalDateTime(2026, 8, 20, 0, 30),
        )
        assertIs<RouteOperatingStatus.ClosingSoon>(carryOverClosing)

        // Sunday 10:00 (weekday+sat only route) with live buses still finishing -> ClosingSoon override
        val liveOverride = TransitScheduleEvaluator.evaluate(
            route = lateRoute,
            nowBogota = LocalDateTime(2026, 8, 16, 10, 0),
            activeLiveBusCount = 1,
        )
        assertIs<RouteOperatingStatus.ClosingSoon>(liveOverride)
        assertTrue(liveOverride.isPastStaticClose)

        // Sunday 10:00 with 0 live buses -> OutOfService; Monday Aug 17 2026 is a holiday -> opens Tuesday!
        val opensAfterHoliday = TransitScheduleEvaluator.evaluate(
            route = lateRoute,
            nowBogota = LocalDateTime(2026, 8, 16, 10, 0),
            activeLiveBusCount = 0,
        )
        assertIs<RouteOperatingStatus.OutOfService>(opensAfterHoliday)
        assertEquals("Abre mar 5:00 a. m.", opensAfterHoliday.badgeText)
    }

    @Test
    fun detectsCicloviaDetourAndOmittedStopsOnSavedFavorites() {
        val regularStops = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:2", null),
            TransitRouteStop("tm:4", null),
        )
        val cicloviaStops = listOf(
            TransitRouteStop("tm:1", null),
            TransitRouteStop("tm:3", null),
            TransitRouteStop("tm:4", null),
        )
        val mk86 = sampleRoute(
            id = "13179",
            shortName = "MK86",
            stops = regularStops,
            cicloviaGtfsIds = setOf("13821"),
            variantGeometries = mapOf(
                "13821" to RouteVariantGeometry(
                    stops = cicloviaStops,
                    encodedPolyline = "",
                    kind = RouteVariantKind.CICLOVIA,
                ),
            ),
        )
        val baseIndex = TransitRouteIndex(version = "test", routes = listOf(mk86))
        val cicloviaIndex = baseIndex.forServiceMode(TransitServiceMode.CICLOVIA)
        val cicloviaActive = BogotaTransitCalendar.computeCicloviaStatus(
            dateTime = LocalDateTime(2026, 8, 16, 10, 0),
            override = CicloviaOverride.AUTO,
            gtfsHolidays = emptySet(),
            affectedRoutesCount = 1,
        )

        val savedJourneyUsingClosedStop = TransitFavorite.Journey(
            id = "fav-j1",
            name = "Casa al centro",
            journeyId = "j1",
            stopKeys = listOf("tm:1", "tm:2"),
            originName = "Inicio",
            destinationName = "Cra 7",
            legs = listOf(
                SavedJourneyLeg(
                    fromStopKey = "tm:1",
                    toStopKey = "tm:2",
                    fromStopName = "Inicio",
                    toStopName = "Cra 7",
                    routeId = "13179",
                    routeShortName = "MK86",
                    routeColorHex = "#E91E63",
                ),
            ),
            createdAtMillis = 1_000L,
        )

        val alert = TransitScheduleEvaluator.evaluateFavoriteAlert(
            favorite = savedJourneyUsingClosedStop,
            routeIndex = cicloviaIndex,
            cicloviaStatus = cicloviaActive,
            nowBogota = LocalDateTime(2026, 8, 16, 10, 0),
            liveBusCountByRouteId = emptyMap(),
        )
        assertTrue(alert.affectedByCiclovia)
        assertTrue(alert.cicloviaStopsAffected)
        assertEquals(listOf("MK86"), alert.cicloviaAffectedCodes)

        // When boarding & alighting stops are both preserved on Ciclovía variant, stopsAffected is false
        val savedJourneyPreservedStops = savedJourneyUsingClosedStop.copy(
            id = "fav-j2",
            stopKeys = listOf("tm:1", "tm:4"),
            destinationName = "Destino",
            legs = listOf(
                savedJourneyUsingClosedStop.legs.first().copy(toStopKey = "tm:4", toStopName = "Destino"),
            ),
        )
        val alertPreserved = TransitScheduleEvaluator.evaluateFavoriteAlert(
            favorite = savedJourneyPreservedStops,
            routeIndex = cicloviaIndex,
            cicloviaStatus = cicloviaActive,
            nowBogota = LocalDateTime(2026, 8, 16, 10, 0),
            liveBusCountByRouteId = emptyMap(),
        )
        assertTrue(alertPreserved.affectedByCiclovia)
        assertFalse(alertPreserved.cicloviaStopsAffected)
    }

    @Test
    fun evaluatesSplitPeakHourScheduleWithMiddayOutOfServiceWindow() {
        val b27 = sampleRoute(
            id = "14080",
            shortName = "B27",
            schedule = RouteSchedule(
                weekdayWindows = listOf(
                    TimeWindowMinutes(startMinute = 5 * 60, endMinute = 10 * 60 + 22),
                    TimeWindowMinutes(startMinute = 16 * 60, endMinute = 21 * 60 + 14),
                ),
                saturdayWindows = emptyList(),
                sundayHolidayWindows = emptyList(),
            ),
        )

        // Morning peak active (08:30) -> InService until 10:22 a. m.
        val morningActive = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 8, 30),
        )
        assertIs<RouteOperatingStatus.InService>(morningActive)
        assertEquals(10 * 60 + 22, morningActive.closesAtMinute)

        // Morning peak closing soon (10:05 -> 17 min left)
        val morningClosing = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 10, 5),
        )
        assertIs<RouteOperatingStatus.ClosingSoon>(morningClosing)
        assertEquals(10 * 60 + 22, morningClosing.closesAtMinute)
        assertFalse(morningClosing.isPastStaticClose)

        // Midday shutdown (14:41, 0 live buses) -> OutOfService, reopens today at 4:00 p. m.
        val middayOut = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 14, 41),
            activeLiveBusCount = 0,
        )
        assertIs<RouteOperatingStatus.OutOfService>(middayOut)
        assertEquals("Hoy", middayOut.nextOpenDayLabel)
        assertEquals(16 * 60, middayOut.nextOpenMinute)
        assertEquals("Abre 4:00 p. m.", middayOut.badgeText)
        assertEquals("Fuera de servicio · Abre hoy a las 4:00 p. m.", middayOut.detailText)

        // Midday lingering bus right after morning shift (10:35, 1 live bus) -> ClosingSoon override
        val middayLiveOverride = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 10, 35),
            activeLiveBusCount = 1,
        )
        assertIs<RouteOperatingStatus.ClosingSoon>(middayLiveOverride)
        assertTrue(middayLiveOverride.isPastStaticClose)
        assertEquals(10 * 60 + 22, middayLiveOverride.closesAtMinute)

        // Evening peak active (17:30) -> InService until 9:14 p. m.
        val eveningActive = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 17, 30),
        )
        assertIs<RouteOperatingStatus.InService>(eveningActive)
        assertEquals(21 * 60 + 14, eveningActive.closesAtMinute)

        // After evening close (22:00 Tuesday) -> OutOfService, opens tomorrow at 5:00 a. m.
        val nightClosed = TransitScheduleEvaluator.evaluate(
            route = b27,
            nowBogota = LocalDateTime(2026, 12, 22, 22, 0),
        )
        assertIs<RouteOperatingStatus.OutOfService>(nightClosed)
        assertEquals("mañana", nightClosed.nextOpenDayLabel)
        assertEquals(5 * 60, nightClosed.nextOpenMinute)
        assertEquals("Abre 5:00 a. m.", nightClosed.badgeText)

        assertEquals(
            "5:00 a. m. – 10:22 a. m.\n4:00 p. m. – 9:14 p. m.",
            b27.schedule.formatDayRange(ServiceDayType.WEEKDAY),
        )
    }

    @Test
    fun parsesSplitScheduleJsonAndUnionsCicloviaSundayGapWhenDeduplicated() {
        val rawJson = """
            {
              "version": "20261222",
              "holidays": [],
              "routes": [
                {
                  "id": "14080",
                  "s": "B27",
                  "n": "Portal Norte",
                  "a": 1,
                  "c": "#67B42F",
                  "p": ["tm:2304", "tm:2000"],
                  "h": {"w": [300, 1274]},
                  "hs": {"w": [300, 622, 960, 1274]}
                },
                {
                  "id": "14102",
                  "s": "M86",
                  "n": "M86 Fundacion Santa Fe",
                  "a": 6,
                  "c": "#8D2C87",
                  "p": ["tm:100", "tm:200", "tm:300"],
                  "h": {"h": [270, 1319]},
                  "hs": {"h": [270, 447, 828, 1319]}
                },
                {
                  "id": "13821",
                  "s": "M86",
                  "n": "M86 Fundacion Santa Fe Ciclovia",
                  "a": 6,
                  "c": "#8D2C87",
                  "p": ["tm:100", "tm:250", "tm:300"],
                  "h": {"h": [390, 871]}
                }
              ]
            }
        """.trimIndent()

        val index = parseTransitRouteIndexJson(rawJson)

        val b27 = index.routes.first { it.shortName == "B27" }
        assertEquals(
            listOf(
                TimeWindowMinutes(startMinute = 300, endMinute = 622),
                TimeWindowMinutes(startMinute = 960, endMinute = 1274),
            ),
            b27.schedule.windowsFor(ServiceDayType.WEEKDAY),
        )

        // Regular M86 split around Ciclovía (04:30-07:27 + 13:48-21:59) + Ciclovía (06:30-14:31)
        // must union into one continuous Sunday window (04:30-21:59), while preserving cicloviaSchedule.
        val m86 = index.routes.first { it.shortName == "M86" }
        assertEquals(
            listOf(TimeWindowMinutes(startMinute = 270, endMinute = 1319)),
            m86.schedule.windowsFor(ServiceDayType.SUNDAY_HOLIDAY),
        )
        assertEquals(
            listOf(TimeWindowMinutes(startMinute = 390, endMinute = 871)),
            m86.cicloviaSchedule?.windowsFor(ServiceDayType.SUNDAY_HOLIDAY),
        )
    }
}
