package com.mewori.app.core.alarm

import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmSchedulerLogicTest {

    private val zone = ZoneId.of("Europe/Istanbul")

    @Test
    fun requestCodeForSnooze_neverCollidesBetweenTasksAndSpecialDays() {
        val ids = listOf(1L, 42L, 999L)
        ids.forEach { id ->
            val taskSnoozeCode = AlarmScheduler.requestCodeForSnooze(id)
            val specialDaySnoozeCode = AlarmScheduler.requestCodeForSnooze(-id)
            assertNotEquals(taskSnoozeCode, specialDaySnoozeCode)
            assertTrue(taskSnoozeCode in 2_000_000..2_249_999)
            assertTrue(specialDaySnoozeCode in 2_250_000..2_499_999)
        }
    }

    @Test
    fun resolveNextSpecialDayTargetDate_advancesPastTodayWhenRepeatingTimePassed() {
        val today = LocalDate.of(2026, 12, 13)
        val nowMillis = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        val daily = SpecialDay(
            id = 1L,
            epochDay = today.toEpochDay(),
            title = "Daily",
            repeatRule = SpecialDayRepeat.DAILY,
            remindHour = 9,
            remindMinute = 0,
        )
        assertEquals(
            today.plusDays(1),
            AlarmScheduler.resolveNextSpecialDayTargetDate(daily, today, nowMillis, zone),
        )

        val weekly = daily.copy(repeatRule = SpecialDayRepeat.WEEKLY)
        assertEquals(
            today.plusWeeks(1),
            AlarmScheduler.resolveNextSpecialDayTargetDate(weekly, today, nowMillis, zone),
        )

        val monthly = daily.copy(repeatRule = SpecialDayRepeat.MONTHLY)
        assertEquals(
            today.plusMonths(1),
            AlarmScheduler.resolveNextSpecialDayTargetDate(monthly, today, nowMillis, zone),
        )

        val yearly = daily.copy(repeatRule = SpecialDayRepeat.YEARLY)
        assertEquals(
            today.plusYears(1),
            AlarmScheduler.resolveNextSpecialDayTargetDate(yearly, today, nowMillis, zone),
        )
    }

    @Test
    fun resolveNextSpecialDayTargetDate_keepsTodayWhenReminderTimeInFuture() {
        val today = LocalDate.of(2026, 12, 13)
        val nowMillis = ZonedDateTime.of(2026, 12, 13, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val daily = SpecialDay(
            id = 2L,
            epochDay = today.toEpochDay(),
            title = "Morning",
            repeatRule = SpecialDayRepeat.DAILY,
            remindHour = 9,
            remindMinute = 0,
        )

        assertEquals(
            today,
            AlarmScheduler.resolveNextSpecialDayTargetDate(daily, today, nowMillis, zone),
        )
    }

    @Test
    fun resolveNextSpecialDayTargetDate_doesNotAdvanceNonRepeatingSpecialDay() {
        val today = LocalDate.of(2026, 12, 13)
        val nowMillis = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val oneTime = SpecialDay(
            id = 3L,
            epochDay = today.toEpochDay(),
            title = "Once",
            repeatRule = SpecialDayRepeat.NONE,
            remindHour = 9,
            remindMinute = 0,
        )

        assertEquals(
            today,
            AlarmScheduler.resolveNextSpecialDayTargetDate(oneTime, today, nowMillis, zone),
        )
    }
}
