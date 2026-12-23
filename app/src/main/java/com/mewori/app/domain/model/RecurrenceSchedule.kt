package com.mewori.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * Shared recurrence engine used by both [TaskItem] and [SpecialDay].
 *
 * Supports single-day and multi-day spans, weekday bitmasks, month-end / leap-day clamping,
 * inclusive end dates ([repeatEndEpochDay]), and skipped single occurrences ([excludedEpochDays]).
 */
data class RecurrenceSchedule(
    val startEpochDay: Long,
    val endEpochDay: Long? = null,
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val repeatEndEpochDay: Long? = null,
    val excludedEpochDays: Set<Long> = emptySet(),
) {
    val baseDate: LocalDate
        get() = LocalDate.ofEpochDay(startEpochDay)

    val effectiveEndEpochDay: Long
        get() = endEpochDay?.takeIf { it >= startEpochDay } ?: startEpochDay

    val effectiveEndDate: LocalDate
        get() = LocalDate.ofEpochDay(effectiveEndEpochDay)

    val spanDays: Long
        get() = (effectiveEndEpochDay - startEpochDay).coerceAtLeast(0L)

    val isMultiDay: Boolean
        get() = spanDays > 0L

    val effectiveWeekdayMask: Int
        get() = effectiveRepeatDaysMask(repeatRule, repeatDaysMask, startEpochDay)

    val selectedWeekdays: List<DayOfWeek>
        get() {
            val mask = effectiveWeekdayMask
            if (mask == 0) return emptyList()
            return DayOfWeek.entries.filter { (mask and bitFor(it)) != 0 }
        }

    fun occursOn(date: LocalDate): Boolean = activeOccurrenceStartOn(date) != null

    fun activeOccurrenceStartOn(date: LocalDate): LocalDate? {
        val start = baseDate
        if (date.isBefore(start)) return null
        val span = spanDays
        if (repeatRule == SpecialDayRepeat.NONE) {
            if (date.isAfter(effectiveEndDate)) return null
            if (!isStartEligible(start)) return null
            return start
        }
        if (span == 0L) {
            return if (isStartEligible(date) && matchesStartDate(date, start)) date else null
        }
        val searchSpan = minOf(span, MAX_MULTI_DAY_SPAN)
        for (offset in 0L..searchSpan) {
            val candidateStart = date.minusDays(offset)
            if (!candidateStart.isBefore(start) &&
                isStartEligible(candidateStart) &&
                matchesStartDate(candidateStart, start)
            ) {
                return candidateStart
            }
        }
        return null
    }

    fun nextStartOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        var cursor = fromDate
        var attempts = 0
        while (attempts < MAX_EXCLUSION_SKIPS) {
            val candidate = nextRawStartOccurrenceOnOrAfter(cursor) ?: return null
            val candidateEpoch = candidate.toEpochDay()
            if (repeatEndEpochDay != null && candidateEpoch > repeatEndEpochDay) {
                return null
            }
            if (repeatRule == SpecialDayRepeat.NONE || candidateEpoch !in excludedEpochDays) {
                return candidate
            }
            if (repeatRule == SpecialDayRepeat.NONE) return null
            cursor = candidate.plusDays(1)
            attempts++
        }
        return null
    }

    fun nextOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        if (isMultiDay) {
            val start = baseDate
            if (repeatRule == SpecialDayRepeat.NONE) {
                if (!isStartEligible(start)) return null
                val end = effectiveEndDate
                return when {
                    fromDate.isAfter(end) -> null
                    fromDate.isBefore(start) -> start
                    else -> fromDate
                }
            }
            if (occursOn(fromDate)) {
                return fromDate
            }
        }
        return nextStartOccurrenceOnOrAfter(fromDate)
    }

    fun occurrencesInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> {
        if (endDate.isBefore(startDate)) return emptyList()
        if (!isMultiDay) {
            val result = mutableListOf<LocalDate>()
            var cursor = nextStartOccurrenceOnOrAfter(startDate)
            while (cursor != null && !cursor.isAfter(endDate)) {
                result += cursor
                cursor = if (repeatRule == SpecialDayRepeat.NONE) {
                    null
                } else {
                    nextStartOccurrenceOnOrAfter(cursor.plusDays(1))
                }
            }
            return result
        }
        if (repeatRule == SpecialDayRepeat.NONE) {
            if (!isStartEligible(baseDate)) return emptyList()
            val rangeStart = maxOf(startDate, baseDate)
            val rangeEnd = minOf(endDate, effectiveEndDate)
            if (rangeEnd.isBefore(rangeStart)) return emptyList()
            val result = mutableListOf<LocalDate>()
            var cursor = rangeStart
            while (!cursor.isAfter(rangeEnd)) {
                result += cursor
                cursor = cursor.plusDays(1)
            }
            return result
        }
        val result = mutableListOf<LocalDate>()
        var cursor = startDate
        while (!cursor.isAfter(endDate)) {
            if (occursOn(cursor)) {
                result += cursor
                cursor = cursor.plusDays(1)
            } else {
                val next = nextOccurrenceOnOrAfter(cursor) ?: break
                if (next.isAfter(endDate)) break
                cursor = next
            }
        }
        return result
    }

    private fun isStartEligible(candidateStart: LocalDate): Boolean {
        val epoch = candidateStart.toEpochDay()
        if (repeatEndEpochDay != null && epoch > repeatEndEpochDay) return false
        if (repeatRule != SpecialDayRepeat.NONE && epoch in excludedEpochDays) return false
        return true
    }

    private fun matchesStartDate(date: LocalDate, start: LocalDate): Boolean {
        return when (repeatRule) {
            SpecialDayRepeat.NONE -> date == start
            SpecialDayRepeat.DAILY -> true
            SpecialDayRepeat.WEEKDAYS,
            SpecialDayRepeat.WEEKENDS,
            SpecialDayRepeat.WEEKLY,
            -> (effectiveWeekdayMask and bitFor(date.dayOfWeek)) != 0
            SpecialDayRepeat.MONTHLY -> {
                val targetDay = minOf(start.dayOfMonth, date.lengthOfMonth())
                date.dayOfMonth == targetDay
            }
            SpecialDayRepeat.YEARLY -> {
                if (date.month != start.month) return false
                val targetDay = minOf(start.dayOfMonth, date.lengthOfMonth())
                date.dayOfMonth == targetDay
            }
        }
    }

    private fun nextRawStartOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        val start = baseDate
        val anchor = if (fromDate.isBefore(start)) start else fromDate
        return when (repeatRule) {
            SpecialDayRepeat.NONE -> if (!start.isBefore(fromDate)) start else null
            SpecialDayRepeat.DAILY -> anchor
            SpecialDayRepeat.WEEKDAYS,
            SpecialDayRepeat.WEEKENDS,
            SpecialDayRepeat.WEEKLY,
            -> {
                val mask = effectiveWeekdayMask
                if (mask == 0) return null
                for (offset in 0L..6L) {
                    val candidate = anchor.plusDays(offset)
                    if ((mask and bitFor(candidate.dayOfWeek)) != 0) {
                        return candidate
                    }
                }
                null
            }
            SpecialDayRepeat.MONTHLY -> {
                if (!start.isBefore(fromDate)) return start
                var ym = YearMonth.from(fromDate)
                var candidate = ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
                if (candidate.isBefore(fromDate)) {
                    ym = ym.plusMonths(1)
                    candidate = ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
                }
                candidate
            }
            SpecialDayRepeat.YEARLY -> {
                if (!start.isBefore(fromDate)) return start
                var year = fromDate.year
                var ym = YearMonth.of(year, start.month)
                var candidate = ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
                if (candidate.isBefore(fromDate)) {
                    year += 1
                    ym = YearMonth.of(year, start.month)
                    candidate = ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
                }
                candidate
            }
        }
    }

    companion object {
        private const val MAX_MULTI_DAY_SPAN: Long = 366L
        private const val MAX_EXCLUSION_SKIPS: Int = 366

        const val MASK_WEEKDAYS: Int = 0b0011111
        const val MASK_WEEKENDS: Int = 0b1100000
        const val MASK_ALL_DAYS: Int = 0b1111111

        fun bitFor(day: DayOfWeek): Int = 1 shl (day.value - 1)

        fun effectiveRepeatDaysMask(
            repeatRule: SpecialDayRepeat,
            repeatDaysMask: Int,
            epochDay: Long,
        ): Int {
            return when (repeatRule) {
                SpecialDayRepeat.WEEKDAYS -> MASK_WEEKDAYS
                SpecialDayRepeat.WEEKENDS -> MASK_WEEKENDS
                SpecialDayRepeat.WEEKLY -> {
                    val masked = repeatDaysMask and MASK_ALL_DAYS
                    if (masked != 0) masked else bitFor(LocalDate.ofEpochDay(epochDay).dayOfWeek)
                }
                else -> 0
            }
        }
    }
}
