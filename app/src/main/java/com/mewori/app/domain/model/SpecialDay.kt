package com.mewori.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class SpecialDayRepeat(@androidx.annotation.StringRes val labelRes: Int) {
    NONE(com.mewori.app.R.string.repeat_none),
    DAILY(com.mewori.app.R.string.repeat_daily),
    WEEKDAYS(com.mewori.app.R.string.repeat_weekdays),
    WEEKENDS(com.mewori.app.R.string.repeat_weekends),
    WEEKLY(com.mewori.app.R.string.repeat_weekly),
    MONTHLY(com.mewori.app.R.string.repeat_monthly),
    YEARLY(com.mewori.app.R.string.repeat_yearly),
}

data class SpecialDay(
    val id: Long = 0L,
    val epochDay: Long,
    val endEpochDay: Long? = null,
    val title: String,
    val categoryLabel: String = "",
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val remindMe: Boolean = true,
    val remindDaysBefore: Int = 3,
    val remindHour: Int = 9,
    val remindMinute: Int = 0,
    val colorArgb: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val baseDate: LocalDate
        get() = LocalDate.ofEpochDay(epochDay)

    val effectiveEndEpochDay: Long
        get() = endEpochDay?.takeIf { it >= epochDay } ?: epochDay

    val effectiveEndDate: LocalDate
        get() = LocalDate.ofEpochDay(effectiveEndEpochDay)

    val spanDays: Long
        get() = (effectiveEndEpochDay - epochDay).coerceAtLeast(0L)

    val isMultiDay: Boolean
        get() = spanDays > 0L

    val effectiveWeekdayMask: Int
        get() = effectiveRepeatDaysMask(repeatRule, repeatDaysMask, epochDay)

    val selectedWeekdays: List<DayOfWeek>
        get() {
            val mask = effectiveWeekdayMask
            if (mask == 0) return emptyList()
            return DayOfWeek.entries.filter { (mask and bitFor(it)) != 0 }
        }

    fun occursOn(date: LocalDate): Boolean {
        val start = baseDate
        if (date.isBefore(start)) return false
        val span = spanDays
        if (repeatRule == SpecialDayRepeat.NONE) {
            return !date.isBefore(start) && !date.isAfter(effectiveEndDate)
        }
        if (span == 0L) {
            return matchesStartDate(date, start)
        }
        // Multi-day repeating event (e.g. yearly holiday range): check if any start within [date - span, date] matches
        val searchSpan = minOf(span, MAX_MULTI_DAY_SPAN)
        for (offset in 0L..searchSpan) {
            val candidateStart = date.minusDays(offset)
            if (!candidateStart.isBefore(start) && matchesStartDate(candidateStart, start)) {
                return true
            }
        }
        return false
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

    fun activeOccurrenceStartOn(date: LocalDate): LocalDate? {
        val start = baseDate
        if (date.isBefore(start)) return null
        val span = spanDays
        if (repeatRule == SpecialDayRepeat.NONE) {
            return if (!date.isAfter(effectiveEndDate)) start else null
        }
        if (span == 0L) {
            return if (matchesStartDate(date, start)) date else null
        }
        val searchSpan = minOf(span, MAX_MULTI_DAY_SPAN)
        for (offset in 0L..searchSpan) {
            val candidateStart = date.minusDays(offset)
            if (!candidateStart.isBefore(start) && matchesStartDate(candidateStart, start)) {
                return candidateStart
            }
        }
        return null
    }

    fun nextStartOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        val start = baseDate
        if (repeatRule == SpecialDayRepeat.NONE) {
            return if (!start.isBefore(fromDate)) start else null
        }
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

    fun nextOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        val start = baseDate
        if (repeatRule == SpecialDayRepeat.NONE) {
            val end = effectiveEndDate
            return when {
                fromDate.isAfter(end) -> null
                fromDate.isBefore(start) -> start
                else -> fromDate
            }
        }
        if (isMultiDay && occursOn(fromDate)) {
            return fromDate
        }
        return nextStartOccurrenceOnOrAfter(fromDate)
    }

    fun occurrencesInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> {
        if (endDate.isBefore(startDate)) return emptyList()
        if (repeatRule == SpecialDayRepeat.NONE) {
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

    fun daysRemainingFrom(today: LocalDate = LocalDate.now()): Long {
        if (isMultiDay && occursOn(today)) {
            return 0L
        }
        val next = nextOccurrenceOnOrAfter(today)
        return if (next != null) {
            next.toEpochDay() - today.toEpochDay()
        } else {
            epochDay - today.toEpochDay()
        }
    }

    companion object {
        private const val MAX_MULTI_DAY_SPAN: Long = 366L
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
