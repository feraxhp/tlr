package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.Test

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime


class BogotaTransitCalendarTest {

    @Test
    fun computesOfficialColombianHolidaysFor2026AndFutureYears() {
        val holidays2026 = BogotaTransitCalendar.computeColombianHolidays(2026)

        // Fixed dates
        assertTrue(LocalDate(2026, 1, 1) in holidays2026)
        assertTrue(LocalDate(2026, 5, 1) in holidays2026)
        assertTrue(LocalDate(2026, 7, 20) in holidays2026)
        assertTrue(LocalDate(2026, 8, 7) in holidays2026)
        assertTrue(LocalDate(2026, 12, 8) in holidays2026)
        assertTrue(LocalDate(2026, 12, 25) in holidays2026)

        // Easter 2026 is April 5 -> Maundy Thursday Apr 2, Good Friday Apr 3
        assertTrue(LocalDate(2026, 4, 2) in holidays2026)
        assertTrue(LocalDate(2026, 4, 3) in holidays2026)
        assertTrue(LocalDate(2026, 5, 18) in holidays2026)  // Ascensión del Señor
        assertTrue(LocalDate(2026, 6, 8) in holidays2026)   // Corpus Christi
        assertTrue(LocalDate(2026, 6, 15) in holidays2026)  // Sagrado Corazón

        // Ley Emiliani Monday shifts in 2026
        assertTrue(LocalDate(2026, 1, 12) in holidays2026)  // Reyes Magos (Tue Jan 6 -> Mon Jan 12)
        assertTrue(LocalDate(2026, 3, 23) in holidays2026)  // San José (Thu Mar 19 -> Mon Mar 23)
        assertTrue(LocalDate(2026, 6, 29) in holidays2026)  // San Pedro y San Pablo (Mon Jun 29)
        assertTrue(LocalDate(2026, 8, 17) in holidays2026)  // Asunción (Sat Aug 15 -> Mon Aug 17)
        assertTrue(LocalDate(2026, 10, 12) in holidays2026) // Día de la Raza (Mon Oct 12)
        assertTrue(LocalDate(2026, 11, 2) in holidays2026)  // Todos los Santos (Sun Nov 1 -> Mon Nov 2)
        assertTrue(LocalDate(2026, 11, 16) in holidays2026) // Independencia de Cartagena (Wed Nov 11 -> Mon Nov 16)

        // Future year fallback (2027 Easter is March 28 -> Good Friday March 26)
        val holidays2027 = BogotaTransitCalendar.computeColombianHolidays(2027)
        assertTrue(LocalDate(2027, 3, 25) in holidays2027)
        assertTrue(LocalDate(2027, 3, 26) in holidays2027)
        assertTrue(BogotaTransitCalendar.isColombianHoliday(LocalDate(2027, 3, 26)))
    }

    @Test
    fun activatesIdrdCicloviaOnSundaysAndHolidaysExceptJan1Between7AmAnd2Pm() {
        // Sunday at 06:59 -> OFF, 07:00 -> ON, 13:59 -> ON, 14:00 -> OFF
        assertFalse(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 16, 6, 59)))
        assertTrue(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 16, 7, 0)))
        assertTrue(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 16, 13, 59)))
        assertFalse(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 16, 14, 0)))

        // Holiday Monday (Aug 17, 2026) -> ON during 7:00-14:00
        assertTrue(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 17, 10, 30)))

        // Regular Tuesday (Aug 18, 2026) -> OFF
        assertFalse(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 8, 18, 10, 30)))

        // January 1 is excluded by IDRD even though it is a Colombian holiday
        assertFalse(BogotaTransitCalendar.isCicloviaDay(LocalDate(2026, 1, 1)))
        assertFalse(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 1, 1, 10, 0)))

        // December 25 operates normally
        assertTrue(BogotaTransitCalendar.isCicloviaDay(LocalDate(2026, 12, 25)))
        assertTrue(BogotaTransitCalendar.isCicloviaAutoActive(LocalDateTime(2026, 12, 25, 10, 0)))
    }

    @Test
    fun respectsManualCicloviaOverridesAndSwitchesServiceModesAccurately() {
        val regularWednesday = LocalDateTime(2026, 8, 19, 19, 30) // e.g., Ciclovía Nocturna
        val forcedOn = BogotaTransitCalendar.computeCicloviaStatus(
            dateTime = regularWednesday,
            override = CicloviaOverride.FORCE_ON,
            gtfsHolidays = emptySet(),
            affectedRoutesCount = 42,
        )
        assertFalse(forcedOn.isAutoActive)
        assertTrue(forcedOn.isForcedOn)
        assertTrue(forcedOn.isEffectiveActive)
        assertEquals(TransitServiceMode.CICLOVIA, forcedOn.effectiveMode)

        val sundayMorning = LocalDateTime(2026, 8, 16, 10, 0)
        val forcedOff = BogotaTransitCalendar.computeCicloviaStatus(
            dateTime = sundayMorning,
            override = CicloviaOverride.FORCE_OFF,
            gtfsHolidays = emptySet(),
            affectedRoutesCount = 42,
        )
        assertTrue(forcedOff.isAutoActive)
        assertTrue(forcedOff.isForcedOff)
        assertFalse(forcedOff.isEffectiveActive)
        assertEquals(TransitServiceMode.FESTIVO, forcedOff.effectiveMode)

        val sundayAfternoon = LocalDateTime(2026, 8, 16, 15, 0)
        val autoAfterCiclovia = BogotaTransitCalendar.computeCicloviaStatus(
            dateTime = sundayAfternoon,
            override = CicloviaOverride.AUTO,
            gtfsHolidays = emptySet(),
            affectedRoutesCount = 42,
        )
        assertFalse(autoAfterCiclovia.isEffectiveActive)
        assertEquals(TransitServiceMode.FESTIVO, autoAfterCiclovia.effectiveMode)
    }
}
