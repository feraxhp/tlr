package com.feraxhp.tlr.transit

import kotlinx.datetime.LocalDate

import androidx.compose.runtime.Immutable


const val MINUTES_PER_DAY = 24 * 60

/**
 * Canonical Bogotá transit schedule day category matching official TransMilenio GTFS calendars.
 */
@Immutable
enum class ServiceDayType(
    val gtfsKey: String,
    val label: String,
    val shortLabel: String,
) {
    WEEKDAY(gtfsKey = "w", label = "Lunes a viernes", shortLabel = "L–V"),
    SATURDAY(gtfsKey = "s", label = "Sábados", shortLabel = "Sáb"),
    SUNDAY_HOLIDAY(gtfsKey = "h", label = "Domingos y festivos", shortLabel = "Dom/Fest"),
}

/**
 * Distinguishes the operational geometry variant of a deduplicated route.
 */
@Immutable
enum class RouteVariantKind {
    REGULAR,
    CICLOVIA,
    FESTIVO,
}

/**
 * Effective operational mode applied when projecting route geometries and stop lists.
 */
@Immutable
enum class TransitServiceMode {
    NORMAL,
    FESTIVO,
    CICLOVIA,
}

/**
 * User session override for Bogotá Ciclovía mode.
 */
@Immutable
enum class CicloviaOverride {
    AUTO,
    FORCE_ON,
    FORCE_OFF,
}

/**
 * Daily operating interval measured in minutes from midnight (`0` = `00:00`, `1440` = `24:00`).
 * Supports GTFS post-midnight end times (`> 1440`, e.g., `1479` = `12:39 a. m.` next day).
 */
@Immutable
data class TimeWindowMinutes(
    val startMinute: Int,
    val endMinute: Int,
) {
    fun contains(minuteOfDay: Int): Boolean {
        return (minuteOfDay >= startMinute) && (minuteOfDay <= endMinute)
    }

    fun containsPostMidnightFromPreviousDay(minuteOfDay: Int): Boolean {
        return (endMinute >= MINUTES_PER_DAY) && (minuteOfDay <= (endMinute - MINUTES_PER_DAY))
    }

    fun merge(other: TimeWindowMinutes): TimeWindowMinutes {
        return TimeWindowMinutes(
            startMinute = minOf(startMinute, other.startMinute),
            endMinute = maxOf(endMinute, other.endMinute),
        )
    }

    fun formatRange(): String {
        return "${formatMinutesAmPm(startMinute)} – ${formatMinutesAmPm(endMinute)}"
    }
}

private const val SCHEDULE_GAP_MERGE_TOLERANCE_MINUTES = 60

/**
 * Aggregated static operating schedule across weekday, Saturday, and Sunday/holiday calendars.
 *
 * Each day bucket holds one or more sorted, disjoint [TimeWindowMinutes] blocks so routes with
 * split peak-hour schedules (e.g. `05:00-10:22` and `16:00-21:14` on `B27`) accurately report
 * midday out-of-service windows while remaining compatible with single-window routes.
 */
@Immutable
data class RouteSchedule(
    val weekdayWindows: List<TimeWindowMinutes>,
    val saturdayWindows: List<TimeWindowMinutes>,
    val sundayHolidayWindows: List<TimeWindowMinutes>,
) {
    constructor(
        weekday: TimeWindowMinutes?       = null,
        saturday: TimeWindowMinutes?      = null,
        sundayHoliday: TimeWindowMinutes? = null,
    ) : this(
        weekdayWindows = listOfNotNull(weekday),
        saturdayWindows = listOfNotNull(saturday),
        sundayHolidayWindows = listOfNotNull(sundayHoliday),
    )

    val isEmpty: Boolean
        get() = weekdayWindows.isEmpty() && saturdayWindows.isEmpty() && sundayHolidayWindows.isEmpty()

    fun windowsFor(dayType: ServiceDayType): List<TimeWindowMinutes> = when (dayType) {
        ServiceDayType.WEEKDAY        -> weekdayWindows
        ServiceDayType.SATURDAY       -> saturdayWindows
        ServiceDayType.SUNDAY_HOLIDAY -> sundayHolidayWindows
    }

    fun formatDayRange(dayType: ServiceDayType): String? {
        val windows = windowsFor(dayType)
        if (windows.isEmpty()) return null
        return windows.joinToString(separator = "\n") { it.formatRange() }
    }

    fun merge(other: RouteSchedule): RouteSchedule {
        if (other.isEmpty) return this
        if (this.isEmpty) return other
        return RouteSchedule(
            weekdayWindows = mergeWindows(weekdayWindows, other.weekdayWindows),
            saturdayWindows = mergeWindows(saturdayWindows, other.saturdayWindows),
            sundayHolidayWindows = mergeWindows(sundayHolidayWindows, other.sundayHolidayWindows),
        )
    }

    companion object {
        val Empty = RouteSchedule(
            weekdayWindows = emptyList(),
            saturdayWindows = emptyList(),
            sundayHolidayWindows = emptyList(),
        )

        fun normalizeWindows(windows: List<TimeWindowMinutes>): List<TimeWindowMinutes> {
            if (windows.size <= 1) return windows
            val sorted = windows.sortedWith(
                compareBy(TimeWindowMinutes::startMinute, TimeWindowMinutes::endMinute),
            )
            val merged = ArrayList<TimeWindowMinutes>(sorted.size)
            for (window in sorted) {
                val last = merged.lastOrNull()
                if ((last == null) || (window.startMinute > (last.endMinute + SCHEDULE_GAP_MERGE_TOLERANCE_MINUTES))) {
                    merged.add(window)
                } else {
                    merged[merged.lastIndex] = last.merge(window)
                }
            }
            return merged
        }

        private fun mergeWindows(
            a: List<TimeWindowMinutes>,
            b: List<TimeWindowMinutes>,
        ): List<TimeWindowMinutes> = when {
            a.isEmpty() -> normalizeWindows(b)
            b.isEmpty() -> normalizeWindows(a)
            else        -> normalizeWindows(a + b)
        }
    }
}

/**
 * Snapshot of current Bogotá Ciclovía state combining automatic IDRD calendar rules
 * (`Sundays & Colombian holidays 07:00–14:00`, excluding Jan 1) with any user override.
 */
@Immutable
data class CicloviaStatus(
    val isAutoActive: Boolean,
    val override: CicloviaOverride,
    val isEffectiveActive: Boolean,
    val effectiveMode: TransitServiceMode,
    val isTodayHoliday: Boolean,
    val isTodayCicloviaDay: Boolean,
    val todayDayLabel: String,
    val nextCicloviaDate: LocalDate?,
    val nextCicloviaLabel: String,
    val affectedRoutesCount: Int,
) {
    val isForcedOn: Boolean
        get() = isEffectiveActive && !isAutoActive && (override == CicloviaOverride.FORCE_ON)

    val isForcedOff: Boolean
        get() = !isEffectiveActive && isAutoActive && (override == CicloviaOverride.FORCE_OFF)

    val pillLabel: String
        get() = when {
            isAutoActive && isEffectiveActive -> "Ciclovía · 7:00 a. m. – 2:00 p. m."
            isForcedOn                        -> "Ciclovía · Modo manual"
            else                              -> ""
        }

    companion object {
        val Default = CicloviaStatus(
            isAutoActive = false,
            override = CicloviaOverride.AUTO,
            isEffectiveActive = false,
            effectiveMode = TransitServiceMode.NORMAL,
            isTodayHoliday = false,
            isTodayCicloviaDay = false,
            todayDayLabel = "Hoy",
            nextCicloviaDate = null,
            nextCicloviaLabel = "Domingos y festivos · 7:00 a. m. – 2:00 p. m.",
            affectedRoutesCount = 0,
        )
    }
}

/**
 * Real-time-aware operating status for a single canonical [TransitRoute].
 */
@Immutable
sealed interface RouteOperatingStatus {
    val isOutOfService: Boolean
        get() = this is OutOfService

    val isClosingSoon: Boolean
        get() = this is ClosingSoon

    @Immutable
    data class InService(
        val closesAtMinute: Int,
        val window: TimeWindowMinutes,
    ) : RouteOperatingStatus {
        val summaryText: String
            get() = "En servicio · Hasta ${formatMinutesAmPm(closesAtMinute)}"
    }

    @Immutable
    data class ClosingSoon(
        val closesAtMinute: Int,
        val isPastStaticClose: Boolean,
        val liveBusCount: Int,
    ) : RouteOperatingStatus {
        val badgeText: String
            get() = "Últimos buses"

        val summaryText: String
            get() = if (isPastStaticClose) {
                "Últimos buses · Pronta a cerrarse"
            } else {
                "Últimos buses · Cierra ${formatMinutesAmPm(closesAtMinute)}"
            }
    }

    @Immutable
    data class OutOfService(
        val nextOpenDayLabel: String?,
        val nextOpenMinute: Int?,
        val badgeText: String,
        val detailText: String,
    ) : RouteOperatingStatus

    @Immutable
    data object Unknown : RouteOperatingStatus
}

/**
 * Alert metadata attached to a saved favorite route or journey reflecting active Ciclovía
 * detours (including affected stops) and current out-of-service windows.
 */
@Immutable
data class FavoriteServiceAlert(
    val affectedByCiclovia: Boolean      = false,
    val cicloviaStopsAffected: Boolean   = false,
    val cicloviaAffectedCodes: List<String> = emptyList(),
    val outOfServiceBadge: String?       = null,
    val isClosingSoon: Boolean           = false,
) {
    val hasAnyAlert: Boolean
        get() = affectedByCiclovia || (outOfServiceBadge != null) || isClosingSoon
}

/**
 * Formats minutes from midnight in Bogotá 12-hour Spanish notation (e.g. `420` -> `"7:00 a. m."`,
 * `840` -> `"2:00 p. m."`, `1479` -> `"12:39 a. m."`).
 */
fun formatMinutesAmPm(totalMinutes: Int): String {
    val normalized = ((totalMinutes % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    val hour24     = normalized / 60
    val minute     = normalized % 60
    val isPm       = hour24 >= 12
    val hour12     = when (val h = hour24 % 12) {
        0    -> 12
        else -> h
    }
    val minStr = minute.toString().padStart(2, '0')
    val suffix = if (isPm) "p. m." else "a. m."
    return "$hour12:$minStr $suffix"
}
