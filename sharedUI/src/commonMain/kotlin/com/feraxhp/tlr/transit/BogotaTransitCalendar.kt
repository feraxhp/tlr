package com.feraxhp.tlr.transit

import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime


const val CICLOVIA_START_MINUTE = 7 * 60   // 07:00 a. m.
const val CICLOVIA_END_MINUTE   = 14 * 60  // 02:00 p. m.

/**
 * Official Bogotá transit calendar handling America/Bogota (UTC-5) local time, Colombian public
 * holidays (bundled GTFS `calendar_dates.txt` + deterministic Ley 51/1983 Emiliani & Easter
 * calculation for future years), and IDRD daytime Ciclovía windows.
 */
object BogotaTransitCalendar {

    val bogotaTimeZone: TimeZone = TimeZone.of("America/Bogota")

    @OptIn(ExperimentalTime::class)
    fun nowBogota(clock: Clock = Clock.System): LocalDateTime {
        return clock.now().toLocalDateTime(bogotaTimeZone)
    }

    @OptIn(ExperimentalTime::class)
    fun toBogotaDateTime(epochMillis: Long): LocalDateTime {
        return Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(bogotaTimeZone)
    }

    fun minuteOfDay(dateTime: LocalDateTime): Int {
        return (dateTime.hour * 60) + dateTime.minute
    }

    /**
     * Returns true when [date] is an official Colombian public holiday (matching bundled GTFS
     * holidays for the feed's years, or computed deterministically via fixed dates + Ley Emiliani
     * + Easter for any other year).
     */
    fun isColombianHoliday(
        date: LocalDate,
        gtfsHolidays: Set<LocalDate> = emptySet(),
    ): Boolean {
        if (date in gtfsHolidays) return true
        val gtfsYears = gtfsHolidays.mapTo(HashSet()) { it.year }
        if (date.year in gtfsYears) return false
        return date in computeColombianHolidays(date.year)
    }

    /**
     * Resolves the TransMilenio GTFS service day bucket for [date].
     */
    fun serviceDayType(
        date: LocalDate,
        gtfsHolidays: Set<LocalDate> = emptySet(),
    ): ServiceDayType {
        if ((date.dayOfWeek == DayOfWeek.SUNDAY) || isColombianHoliday(date, gtfsHolidays)) {
            return ServiceDayType.SUNDAY_HOLIDAY
        }
        return if (date.dayOfWeek == DayOfWeek.SATURDAY) {
            ServiceDayType.SATURDAY
        } else {
            ServiceDayType.WEEKDAY
        }
    }

    /**
     * IDRD operates regular daytime Ciclovía every Sunday and Colombian public holiday except
     * January 1 (operates normally on December 25).
     */
    fun isCicloviaDay(
        date: LocalDate,
        gtfsHolidays: Set<LocalDate> = emptySet(),
    ): Boolean {
        if ((date.month.number == 1) && (date.day == 1)) return false
        return (date.dayOfWeek == DayOfWeek.SUNDAY) || isColombianHoliday(date, gtfsHolidays)
    }

    /**
     * Returns true during the official IDRD daytime Ciclovía window (`07:00 <= t < 14:00` Bogotá).
     */
    fun isCicloviaAutoActive(
        dateTime: LocalDateTime,
        gtfsHolidays: Set<LocalDate> = emptySet(),
    ): Boolean {
        if (!isCicloviaDay(dateTime.date, gtfsHolidays)) return false
        val minute = minuteOfDay(dateTime)
        return (minute >= CICLOVIA_START_MINUTE) && (minute < CICLOVIA_END_MINUTE)
    }

    /**
     * Computes the complete [CicloviaStatus] snapshot for UI pills, top-bar indicator,
     * info dialog, and route variant projection.
     */
    fun computeCicloviaStatus(
        dateTime: LocalDateTime,
        override: CicloviaOverride,
        gtfsHolidays: Set<LocalDate>,
        affectedRoutesCount: Int,
    ): CicloviaStatus {
        val today        = dateTime.date
        val minute       = minuteOfDay(dateTime)
        val isHoliday    = isColombianHoliday(today, gtfsHolidays)
        val isCiclDay    = isCicloviaDay(today, gtfsHolidays)
        val isAutoActive = isCiclDay && (minute >= CICLOVIA_START_MINUTE) && (minute < CICLOVIA_END_MINUTE)

        val isEffectiveActive = when (override) {
            CicloviaOverride.AUTO      -> isAutoActive
            CicloviaOverride.FORCE_ON  -> true
            CicloviaOverride.FORCE_OFF -> false
        }

        val dayType = serviceDayType(today, gtfsHolidays)
        val effectiveMode = when {
            isEffectiveActive                        -> TransitServiceMode.CICLOVIA
            dayType == ServiceDayType.SUNDAY_HOLIDAY -> TransitServiceMode.FESTIVO
            else                                     -> TransitServiceMode.NORMAL
        }

        val todayDayLabel = when {
            isHoliday && (today.dayOfWeek == DayOfWeek.SUNDAY) -> "Domingo festivo"
            isHoliday                                          -> "Festivo"
            today.dayOfWeek == DayOfWeek.SUNDAY                -> "Domingo"
            else                                               -> spanishWeekdayName(today.dayOfWeek)
        }

        val nextDate  = findNextCicloviaDate(dateTime, gtfsHolidays)
        val nextLabel = buildNextCicloviaLabel(
            today = today,
            nextDate = nextDate,
            isAutoActive = isAutoActive,
            gtfsHolidays = gtfsHolidays,
        )

        return CicloviaStatus(
            isAutoActive = isAutoActive,
            override = override,
            isEffectiveActive = isEffectiveActive,
            effectiveMode = effectiveMode,
            isTodayHoliday = isHoliday,
            isTodayCicloviaDay = isCiclDay,
            todayDayLabel = todayDayLabel,
            nextCicloviaDate = nextDate,
            nextCicloviaLabel = nextLabel,
            affectedRoutesCount = affectedRoutesCount,
        )
    }

    fun findNextCicloviaDate(
        dateTime: LocalDateTime,
        gtfsHolidays: Set<LocalDate> = emptySet(),
    ): LocalDate? {
        val today  = dateTime.date
        val minute = minuteOfDay(dateTime)
        if (isCicloviaDay(today, gtfsHolidays) && (minute < CICLOVIA_END_MINUTE)) {
            return today
        }
        var cursor = today.plus(1, DateTimeUnit.DAY)
        repeat(14) {
            if (isCicloviaDay(cursor, gtfsHolidays)) return cursor
            cursor = cursor.plus(1, DateTimeUnit.DAY)
        }
        return null
    }

    /**
     * Parses ISO `YYYY-MM-DD` holiday dates from the bundled GTFS JSON into a fast lookup set.
     */
    fun parseHolidayDates(rawDates: List<String>): Set<LocalDate> {
        if (rawDates.isEmpty()) return emptySet()
        return buildSet(rawDates.size) {
            rawDates.forEach { raw ->
                runCatching { LocalDate.parse(raw.trim()) }.getOrNull()?.let(::add)
            }
        }
    }

    /**
     * Deterministic Colombian public holiday calendar for [year]:
     * - Fixed dates: Jan 1, May 1, Jul 20, Aug 7, Dec 8, Dec 25.
     * - Easter-anchored: Maundy Thursday (-3), Good Friday (-2), Ascension (+43),
     *   Corpus Christi (+64), Sacred Heart (+71).
     * - Ley 51/1983 Emiliani Monday-shifted dates: Epiphany (Jan 6), St. Joseph (Mar 19),
     *   St. Peter & St. Paul (Jun 29), Assumption (Aug 15), Columbus Day (Oct 12),
     *   All Saints (Nov 1), Cartagena Independence (Nov 11).
     */
    fun computeColombianHolidays(year: Int): Set<LocalDate> {
        val easter = computeEasterSunday(year)
        return buildSet(18) {
            // Fixed holidays
            add(LocalDate(year, 1, 1))
            add(LocalDate(year, 5, 1))
            add(LocalDate(year, 7, 20))
            add(LocalDate(year, 8, 7))
            add(LocalDate(year, 12, 8))
            add(LocalDate(year, 12, 25))

            // Ley Emiliani Monday-shifted holidays
            add(nextOrSameMonday(LocalDate(year, 1, 6)))
            add(nextOrSameMonday(LocalDate(year, 3, 19)))
            add(nextOrSameMonday(LocalDate(year, 6, 29)))
            add(nextOrSameMonday(LocalDate(year, 8, 15)))
            add(nextOrSameMonday(LocalDate(year, 10, 12)))
            add(nextOrSameMonday(LocalDate(year, 11, 1)))
            add(nextOrSameMonday(LocalDate(year, 11, 11)))

            // Easter-relative holidays
            add(easter.minus(3, DateTimeUnit.DAY)) // Jueves Santo
            add(easter.minus(2, DateTimeUnit.DAY)) // Viernes Santo
            add(nextOrSameMonday(easter.plus(39, DateTimeUnit.DAY))) // Ascensión del Señor
            add(nextOrSameMonday(easter.plus(60, DateTimeUnit.DAY))) // Corpus Christi
            add(nextOrSameMonday(easter.plus(68, DateTimeUnit.DAY))) // Sagrado Corazón
        }
    }

    fun spanishShortDayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY    -> "lun"
        DayOfWeek.TUESDAY   -> "mar"
        DayOfWeek.WEDNESDAY -> "mié"
        DayOfWeek.THURSDAY  -> "jue"
        DayOfWeek.FRIDAY    -> "vie"
        DayOfWeek.SATURDAY  -> "sáb"
        DayOfWeek.SUNDAY    -> "dom"
    }

    fun spanishWeekdayName(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
        DayOfWeek.MONDAY    -> "Lunes"
        DayOfWeek.TUESDAY   -> "Martes"
        DayOfWeek.WEDNESDAY -> "Miércoles"
        DayOfWeek.THURSDAY  -> "Jueves"
        DayOfWeek.FRIDAY    -> "Viernes"
        DayOfWeek.SATURDAY  -> "Sábado"
        DayOfWeek.SUNDAY    -> "Domingo"
    }

    private fun buildNextCicloviaLabel(
        today: LocalDate,
        nextDate: LocalDate?,
        isAutoActive: Boolean,
        gtfsHolidays: Set<LocalDate>,
    ): String {
        if (nextDate == null) return "Domingos y festivos · 7:00 a. m. – 2:00 p. m."
        if (isAutoActive && (nextDate == today)) {
            return "Activa hoy · 7:00 a. m. – 2:00 p. m."
        }
        val dayPrefix = when (nextDate) {
            today                           -> "Hoy"
            today.plus(1, DateTimeUnit.DAY) -> "Mañana"
            else                            -> {
                val baseDay = spanishWeekdayName(nextDate.dayOfWeek)
                val holidayTag = if (isColombianHoliday(nextDate, gtfsHolidays) && (nextDate.dayOfWeek != DayOfWeek.SUNDAY)) {
                    " festivo"
                } else {
                    ""
                }
                "$baseDay$holidayTag ${nextDate.day} ${spanishShortMonth(nextDate.month.number)}"
            }
        }
        return "$dayPrefix · 7:00 a. m. – 2:00 p. m."
    }

    private fun spanishShortMonth(monthNumber: Int): String = when (monthNumber) {
        1    -> "ene"
        2    -> "feb"
        3    -> "mar"
        4    -> "abr"
        5    -> "may"
        6    -> "jun"
        7    -> "jul"
        8    -> "ago"
        9    -> "sep"
        10   -> "oct"
        11   -> "nov"
        else -> "dic"
    }

    private fun nextOrSameMonday(date: LocalDate): LocalDate {
        val delta = when (date.dayOfWeek) {
            DayOfWeek.MONDAY    -> 0
            DayOfWeek.TUESDAY   -> 6
            DayOfWeek.WEDNESDAY -> 5
            DayOfWeek.THURSDAY  -> 4
            DayOfWeek.FRIDAY    -> 3
            DayOfWeek.SATURDAY  -> 2
            DayOfWeek.SUNDAY    -> 1
        }
        return if (delta == 0) date else date.plus(delta, DateTimeUnit.DAY)
    }

    /**
     * Anonymous Gregorian (Butcher-Meeus) algorithm for Easter Sunday.
     */
    private fun computeEasterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = ((19 * a) + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + (2 * e) + (2 * i) - h - k) % 7
        val m = (a + (11 * h) + (22 * l)) / 451
        val month = (h + l - (7 * m) + 114) / 31
        val day   = ((h + l - (7 * m) + 114) % 31) + 1
        return LocalDate(year, month, day)
    }
}
