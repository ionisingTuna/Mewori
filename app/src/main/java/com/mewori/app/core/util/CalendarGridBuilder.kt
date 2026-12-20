package com.mewori.app.core.util

import com.mewori.app.domain.model.CalendarDay
import com.mewori.app.domain.model.DailyMood
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

object CalendarGridBuilder {

    fun gridDateRange(
        yearMonth: YearMonth,
        weekStartsOnMonday: Boolean,
    ): Pair<LocalDate, LocalDate> {
        return gridDateRange(
            monthKey = CalendarMonthKey(
                year = yearMonth.year,
                month = yearMonth.monthValue,
                calendarSystem = com.mewori.app.data.local.datastore.CalendarSystem.GREGORIAN,
            ),
            weekStartsOnMonday = weekStartsOnMonday,
        )
    }

    fun gridDateRange(
        monthKey: CalendarMonthKey,
        weekStartsOnMonday: Boolean,
    ): Pair<LocalDate, LocalDate> {
        val firstOfMonth = monthKey.firstDayOfMonth()
        val leadingDays = leadingOffset(firstOfMonth.dayOfWeek, weekStartsOnMonday)
        val gridStart = firstOfMonth.minusDays(leadingDays.toLong())
        val totalCells = calculateTotalCells(leadingDays, monthKey.lengthOfMonth())
        val gridEnd = gridStart.plusDays((totalCells - 1).toLong())
        return gridStart to gridEnd
    }

    fun buildMonthDays(
        yearMonth: YearMonth,
        today: LocalDate,
        activeEpochDays: Set<Long>,
        specialEpochDays: Set<Long> = emptySet(),
        periodEpochDays: Set<Long> = emptySet(),
        predictedPeriodEpochDays: Set<Long> = emptySet(),
        fertileEpochDays: Set<Long> = emptySet(),
        moodByEpochDay: Map<Long, DailyMood> = emptyMap(),
        weekStartsOnMonday: Boolean = true,
    ): List<CalendarDay> {
        return buildMonthDays(
            monthKey = CalendarMonthKey(
                year = yearMonth.year,
                month = yearMonth.monthValue,
                calendarSystem = com.mewori.app.data.local.datastore.CalendarSystem.GREGORIAN,
            ),
            today = today,
            activeEpochDays = activeEpochDays,
            specialEpochDays = specialEpochDays,
            periodEpochDays = periodEpochDays,
            predictedPeriodEpochDays = predictedPeriodEpochDays,
            fertileEpochDays = fertileEpochDays,
            moodByEpochDay = moodByEpochDay,
            weekStartsOnMonday = weekStartsOnMonday,
        )
    }

    fun buildMonthDays(
        monthKey: CalendarMonthKey,
        today: LocalDate,
        activeEpochDays: Set<Long>,
        specialEpochDays: Set<Long> = emptySet(),
        periodEpochDays: Set<Long> = emptySet(),
        predictedPeriodEpochDays: Set<Long> = emptySet(),
        fertileEpochDays: Set<Long> = emptySet(),
        moodByEpochDay: Map<Long, DailyMood> = emptyMap(),
        weekStartsOnMonday: Boolean = true,
    ): List<CalendarDay> {
        val (gridStart, gridEnd) = gridDateRange(monthKey, weekStartsOnMonday)
        val result = mutableListOf<CalendarDay>()
        var current = gridStart
        while (!current.isAfter(gridEnd)) {
            val epochDay = current.toEpochDay()
            result += CalendarDay(
                date = current,
                isCurrentMonth = monthKey.contains(current),
                isToday = current == today,
                hasContent = epochDay in activeEpochDays,
                hasSpecialDay = epochDay in specialEpochDays,
                isPeriodDay = epochDay in periodEpochDays,
                isPredictedPeriodDay = epochDay in predictedPeriodEpochDays,
                isFertileDay = epochDay in fertileEpochDays,
                mood = moodByEpochDay[epochDay],
            )
            current = current.plusDays(1)
        }
        return result
    }

    private fun leadingOffset(
        dayOfWeek: DayOfWeek,
        weekStartsOnMonday: Boolean,
    ): Int {
        return if (weekStartsOnMonday) {
            dayOfWeek.value - 1
        } else {
            dayOfWeek.value % 7
        }
    }

    private fun calculateTotalCells(
        leadingDays: Int,
        monthLength: Int,
    ): Int {
        val raw = leadingDays + monthLength
        return if (raw <= 35) 35 else 42
    }
}
