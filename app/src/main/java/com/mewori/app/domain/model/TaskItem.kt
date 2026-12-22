package com.mewori.app.domain.model

import com.mewori.app.core.util.MeworiDateFormatter
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class PlanItemType {
    TASK,
    REMINDER;

    companion object {
        fun fromName(raw: String?): PlanItemType {
            if (raw.isNullOrBlank()) return TASK
            return entries.firstOrNull { it.name == raw } ?: TASK
        }
    }
}

data class TaskItem(
    val id: Long = 0L,
    val epochDay: Long,
    val title: String,
    val notes: String = "",
    val isCompleted: Boolean = false,
    val alarmEnabled: Boolean = false,
    val alarmHour: Int? = null,
    val alarmMinute: Int? = null,
    val soundUri: String? = null,
    val soundTitle: String? = null,
    val sortOrder: Int = 0,
    val colorArgb: Long? = null,
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val repeatEndEpochDay: Long? = null,
    val excludedEpochDays: Set<Long> = emptySet(),
    val itemType: PlanItemType = PlanItemType.TASK,
    val isCheckable: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    val baseDate: LocalDate
        get() = LocalDate.ofEpochDay(epochDay)

    val effectiveCheckable: Boolean
        get() = itemType == PlanItemType.TASK || isCheckable

    val isRepeating: Boolean
        get() = repeatRule != SpecialDayRepeat.NONE

    val formattedAlarmTime: String?
        get() = formattedAlarmTime(use24Hour = true)

    fun formattedAlarmTime(use24Hour: Boolean): String? {
        return if (alarmEnabled && alarmHour != null && alarmMinute != null) {
            MeworiDateFormatter.formatTime(alarmHour, alarmMinute, use24Hour)
        } else {
            null
        }
    }

    val effectiveWeekdayMask: Int
        get() = when (repeatRule) {
            SpecialDayRepeat.WEEKDAYS -> SpecialDay.MASK_WEEKDAYS
            SpecialDayRepeat.WEEKENDS -> SpecialDay.MASK_WEEKENDS
            SpecialDayRepeat.WEEKLY -> {
                val masked = repeatDaysMask and SpecialDay.MASK_ALL_DAYS
                if (masked != 0) masked else SpecialDay.bitFor(baseDate.dayOfWeek)
            }
            else -> 0
        }

    val selectedWeekdays: List<DayOfWeek>
        get() {
            val mask = effectiveWeekdayMask
            if (mask == 0) return emptyList()
            return DayOfWeek.entries.filter { (mask and SpecialDay.bitFor(it)) != 0 }
        }

    fun occursOn(date: LocalDate): Boolean {
        val start = baseDate
        if (date.isBefore(start)) return false
        val targetEpoch = date.toEpochDay()
        if (repeatEndEpochDay != null && targetEpoch > repeatEndEpochDay) return false
        if (targetEpoch in excludedEpochDays) return false
        return matchesRecurrencePattern(date, start)
    }

    private fun matchesRecurrencePattern(date: LocalDate, start: LocalDate): Boolean {
        return when (repeatRule) {
            SpecialDayRepeat.NONE -> date == start
            SpecialDayRepeat.DAILY -> true
            SpecialDayRepeat.WEEKDAYS,
            SpecialDayRepeat.WEEKENDS,
            SpecialDayRepeat.WEEKLY,
            -> (effectiveWeekdayMask and SpecialDay.bitFor(date.dayOfWeek)) != 0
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

    fun nextOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
        var cursor = fromDate
        var attempts = 0
        while (attempts < MAX_EXCLUSION_SKIPS) {
            val candidate = nextRawOccurrenceOnOrAfter(cursor) ?: return null
            val candidateEpoch = candidate.toEpochDay()
            if (repeatEndEpochDay != null && candidateEpoch > repeatEndEpochDay) {
                return null
            }
            if (candidateEpoch !in excludedEpochDays) {
                return candidate
            }
            if (repeatRule == SpecialDayRepeat.NONE) return null
            cursor = candidate.plusDays(1)
            attempts++
        }
        return null
    }

    private fun nextRawOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? {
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
                    if ((mask and SpecialDay.bitFor(candidate.dayOfWeek)) != 0) {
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
        private const val MAX_EXCLUSION_SKIPS = 366
    }

    fun occurrencesInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> {
        if (endDate.isBefore(startDate)) return emptyList()
        val result = mutableListOf<LocalDate>()
        var cursor = nextOccurrenceOnOrAfter(startDate)
        while (cursor != null && !cursor.isAfter(endDate)) {
            result += cursor
            cursor = if (repeatRule == SpecialDayRepeat.NONE) {
                null
            } else {
                nextOccurrenceOnOrAfter(cursor.plusDays(1))
            }
        }
        return result
    }
}
