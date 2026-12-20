package com.mewori.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CalendarGridBuilderTest {

    @Test
    fun buildMonthDays_mondayStart_marksTodayContentAndSpecialDay() {
        val month = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 5)
        val specialDate = LocalDate.of(2026, 12, 20)

        val days = CalendarGridBuilder.buildMonthDays(
            yearMonth = month,
            today = today,
            activeEpochDays = setOf(today.toEpochDay()),
            specialEpochDays = setOf(specialDate.toEpochDay()),
            weekStartsOnMonday = true,
        )

        assertTrue(days.size == 35 || days.size == 42)
        assertEquals(1, days.count { it.isToday })

        val todayCell = days.first { it.date == today }
        assertTrue(todayCell.isCurrentMonth)
        assertTrue(todayCell.hasContent)
        assertFalse(todayCell.hasSpecialDay)

        val specialCell = days.first { it.date == specialDate }
        assertTrue(specialCell.hasSpecialDay)
    }

    @Test
    fun buildMonthDays_sundayStart_startsGridOnSunday() {
        val month = YearMonth.of(2026, 2)
        val days = CalendarGridBuilder.buildMonthDays(
            yearMonth = month,
            today = LocalDate.of(2026, 2, 1),
            activeEpochDays = emptySet(),
            weekStartsOnMonday = false,
        )

        assertEquals(7, days.first().date.dayOfWeek.value)
        assertEquals(28, days.count { it.isCurrentMonth })
    }

    @Test
    fun buildMonthDays_solarHijriFarvardin_has31CurrentMonthDaysAndValidGrid() {
        val monthKey = CalendarMonthKey(
            year = 1405,
            month = 1,
            calendarSystem = com.mewori.app.data.local.datastore.CalendarSystem.SOLAR_HIJRI,
        )
        val nowruz = SolarHijriDate(1405, 1, 1).toLocalDate()
        val days = CalendarGridBuilder.buildMonthDays(
            monthKey = monthKey,
            today = nowruz,
            activeEpochDays = setOf(nowruz.toEpochDay()),
            weekStartsOnMonday = true,
        )

        assertTrue(days.size == 35 || days.size == 42)
        assertEquals(1, days.first().date.dayOfWeek.value)
        assertEquals(31, days.count { it.isCurrentMonth })
        assertEquals(nowruz, days.first { it.isCurrentMonth }.date)
        assertEquals(SolarHijriDate(1405, 1, 31).toLocalDate(), days.last { it.isCurrentMonth }.date)
        assertTrue(days.first { it.date == nowruz }.isToday)
        assertTrue(days.first { it.date == nowruz }.hasContent)
    }

    @Test
    fun buildMonthDays_solarHijriEsfandLeapVsCommonYear_has30Vs29Days() {
        val leapEsfand = CalendarMonthKey(
            year = 1403,
            month = 12,
            calendarSystem = com.mewori.app.data.local.datastore.CalendarSystem.SOLAR_HIJRI,
        )
        val commonEsfand = CalendarMonthKey(
            year = 1404,
            month = 12,
            calendarSystem = com.mewori.app.data.local.datastore.CalendarSystem.SOLAR_HIJRI,
        )

        val leapDays = CalendarGridBuilder.buildMonthDays(
            monthKey = leapEsfand,
            today = SolarHijriDate(1403, 12, 1).toLocalDate(),
            activeEpochDays = emptySet(),
            weekStartsOnMonday = false,
        )
        val commonDays = CalendarGridBuilder.buildMonthDays(
            monthKey = commonEsfand,
            today = SolarHijriDate(1404, 12, 1).toLocalDate(),
            activeEpochDays = emptySet(),
            weekStartsOnMonday = false,
        )

        assertEquals(7, leapDays.first().date.dayOfWeek.value)
        assertEquals(30, leapDays.count { it.isCurrentMonth })
        assertEquals(29, commonDays.count { it.isCurrentMonth })
    }
}
