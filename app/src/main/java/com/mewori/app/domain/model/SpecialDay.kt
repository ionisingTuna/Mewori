package com.mewori.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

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
    val recurrence: RecurrenceSchedule
        get() = RecurrenceSchedule(
            startEpochDay = epochDay,
            endEpochDay = endEpochDay,
            repeatRule = repeatRule,
            repeatDaysMask = repeatDaysMask,
        )

    val baseDate: LocalDate
        get() = recurrence.baseDate

    val effectiveEndEpochDay: Long
        get() = recurrence.effectiveEndEpochDay

    val effectiveEndDate: LocalDate
        get() = recurrence.effectiveEndDate

    val spanDays: Long
        get() = recurrence.spanDays

    val isMultiDay: Boolean
        get() = recurrence.isMultiDay

    val effectiveWeekdayMask: Int
        get() = recurrence.effectiveWeekdayMask

    val selectedWeekdays: List<DayOfWeek>
        get() = recurrence.selectedWeekdays

    fun occursOn(date: LocalDate): Boolean = recurrence.occursOn(date)

    fun activeOccurrenceStartOn(date: LocalDate): LocalDate? =
        recurrence.activeOccurrenceStartOn(date)

    fun nextStartOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? =
        recurrence.nextStartOccurrenceOnOrAfter(fromDate)

    fun nextOccurrenceOnOrAfter(fromDate: LocalDate): LocalDate? =
        recurrence.nextOccurrenceOnOrAfter(fromDate)

    fun occurrencesInRange(startDate: LocalDate, endDate: LocalDate): List<LocalDate> =
        recurrence.occurrencesInRange(startDate, endDate)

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
        const val MASK_WEEKDAYS: Int = RecurrenceSchedule.MASK_WEEKDAYS
        const val MASK_WEEKENDS: Int = RecurrenceSchedule.MASK_WEEKENDS
        const val MASK_ALL_DAYS: Int = RecurrenceSchedule.MASK_ALL_DAYS

        fun bitFor(day: DayOfWeek): Int = RecurrenceSchedule.bitFor(day)

        fun effectiveRepeatDaysMask(
            repeatRule: SpecialDayRepeat,
            repeatDaysMask: Int,
            epochDay: Long,
        ): Int = RecurrenceSchedule.effectiveRepeatDaysMask(repeatRule, repeatDaysMask, epochDay)
    }
}
