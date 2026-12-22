package com.mewori.app.domain.model

import com.mewori.app.core.util.MeworiDateFormatter
import java.time.DayOfWeek
import java.time.LocalDate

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

    val recurrence: RecurrenceSchedule
        get() = RecurrenceSchedule(
            startEpochDay = epochDay,
            repeatRule = repeatRule,
            repeatDaysMask = repeatDaysMask,
            repeatEndEpochDay = repeatEndEpochDay,
            excludedEpochDays = excludedEpochDays,
        )

    val effectiveWeekdayMask: Int
        get() = recurrence.effectiveWeekdayMask

    val selectedWeekdays: List<DayOfWeek>
        get() = recurrence.selectedWeekdays

    fun occursOn(date: LocalDate): Boolean = recurrence.occursOn(date)

    fun nextOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? =
        recurrence.nextOccurrenceOnOrAfter(fromDate)

    fun occurrencesInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> =
        recurrence.occurrencesInRange(startDate, endDate)
}
