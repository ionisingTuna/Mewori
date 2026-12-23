package com.mewori.app.core.alarm

import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun resolveNextTaskAlarmDate_skipsCompletedRepeatingOccurrencesTodayAndInFuture() {
        val today = LocalDate.of(2026, 12, 13)
        val nowMillis = ZonedDateTime.of(2026, 12, 13, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val dailyTask = TaskItem(
            id = 10L,
            epochDay = today.toEpochDay(),
            title = "Daily meds",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.DAILY,
            alarmEnabled = true,
            alarmHour = 9,
            alarmMinute = 0,
        )

        val completedDays = setOf(
            today.toEpochDay(),
            today.plusDays(1).toEpochDay(),
        )

        assertEquals(
            today.plusDays(2),
            AlarmScheduler.resolveNextTaskAlarmDate(
                task = dailyTask,
                fromDate = today,
                nowMillis = nowMillis,
                zoneId = zone,
                completedEpochDays = completedDays,
            ),
        )
    }

    @Test
    fun shouldAdvanceSpecialDayCycle_onlyAdvancesOnFinalOffsetOrAfterTargetDay() {
        val targetDay = LocalDate.of(2026, 12, 20).toEpochDay()

        assertFalse(
            AlarmScheduler.shouldAdvanceSpecialDayCycle(
                reminderOffset = 1,
                targetEpochDay = targetDay,
                todayEpochDay = targetDay,
            ),
        )
        assertTrue(
            AlarmScheduler.shouldAdvanceSpecialDayCycle(
                reminderOffset = 0,
                targetEpochDay = targetDay,
                todayEpochDay = targetDay,
            ),
        )
        assertTrue(
            AlarmScheduler.shouldAdvanceSpecialDayCycle(
                reminderOffset = 1,
                targetEpochDay = targetDay,
                todayEpochDay = targetDay + 1L,
            ),
        )
    }

    @Test
    fun resolveNextTaskAlarmDate_skipsExcludedDaysAndRespectsRepeatEnd() {
        val today = LocalDate.of(2026, 12, 13)
        val nowMillis = ZonedDateTime.of(2026, 12, 13, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val dailyTask = TaskItem(
            id = 20L,
            epochDay = today.toEpochDay(),
            title = "Daily alarm",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = today.plusDays(2).toEpochDay(),
            excludedEpochDays = setOf(today.toEpochDay()),
            alarmEnabled = true,
            alarmHour = 9,
            alarmMinute = 0,
        )

        // Today is excluded, tomorrow is completed -> next alarm must be day + 2
        assertEquals(
            today.plusDays(2),
            AlarmScheduler.resolveNextTaskAlarmDate(
                task = dailyTask,
                fromDate = today,
                nowMillis = nowMillis,
                zoneId = zone,
                completedEpochDays = setOf(today.plusDays(1).toEpochDay()),
            ),
        )

        // After repeatEndEpochDay -> no alarm scheduled (null)
        assertEquals(
            null,
            AlarmScheduler.resolveNextTaskAlarmDate(
                task = dailyTask,
                fromDate = today.plusDays(3),
                nowMillis = nowMillis,
                zoneId = zone,
            ),
        )
    }

    @Test
    fun resolveNextSpecialDayTargetDate_advancesMultipleOccurrencesWhenDelayed() {
        val originalDay = LocalDate.of(2026, 12, 10)
        val nowMillis = ZonedDateTime.of(2026, 12, 14, 11, 0, 0, 0, zone).toInstant().toEpochMilli()

        val daily = SpecialDay(
            id = 30L,
            epochDay = originalDay.toEpochDay(),
            title = "Daily Sync",
            repeatRule = SpecialDayRepeat.DAILY,
            remindHour = 9,
            remindMinute = 0,
        )
        assertEquals(
            LocalDate.of(2026, 12, 15),
            AlarmScheduler.resolveNextSpecialDayTargetDate(daily, originalDay, nowMillis, zone),
        )
    }

    @Test
    fun resolveNextSpecialDayTargetDate_usesStartDatesForOngoingMultiDayRepeatingEvent() {
        val start = LocalDate.of(2026, 12, 24)
        val end = LocalDate.of(2026, 12, 26)
        val holiday = SpecialDay(
            id = 31L,
            epochDay = start.toEpochDay(),
            endEpochDay = end.toEpochDay(),
            title = "Holiday Break",
            repeatRule = SpecialDayRepeat.YEARLY,
            remindHour = 9,
            remindMinute = 0,
        )

        // Queried on Dec 25 (middle of ongoing 3-day span): next reminder start must be Dec 24, 2027 (not Dec 25, 2026)
        val dec25 = LocalDate.of(2026, 12, 25)
        val nowMillis = ZonedDateTime.of(2026, 12, 25, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(
            LocalDate.of(2027, 12, 24),
            AlarmScheduler.resolveNextSpecialDayTargetDate(holiday, dec25, nowMillis, zone),
        )
    }

    @Test
    fun resolveMissedOneShotTaskTriggerMillis_detectsRecentPastOneShotAlarmsOnly() {
        val day = LocalDate.of(2026, 12, 13)
        val scheduledMillis = ZonedDateTime.of(2026, 12, 13, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val task = TaskItem(
            id = 50L,
            epochDay = day.toEpochDay(),
            title = "Take meds",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.NONE,
            alarmEnabled = true,
            alarmHour = 8,
            alarmMinute = 0,
            isCompleted = false,
        )

        // 2 hours past -> detected as missed
        assertEquals(
            scheduledMillis,
            AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                task = task,
                nowMillis = scheduledMillis + 2L * 60L * 60L * 1000L,
                zoneId = zone,
            ),
        )

        // 25 hours past -> outside 24h lookback -> null
        assertEquals(
            null,
            AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                task = task,
                nowMillis = scheduledMillis + 25L * 60L * 60L * 1000L,
                zoneId = zone,
            ),
        )

        // Still in the future -> null
        assertEquals(
            null,
            AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                task = task,
                nowMillis = scheduledMillis - 60_000L,
                zoneId = zone,
            ),
        )

        // Already completed or repeating -> null
        assertEquals(
            null,
            AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                task = task.copy(isCompleted = true),
                nowMillis = scheduledMillis + 60_000L,
                zoneId = zone,
            ),
        )
        assertEquals(
            null,
            AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                task = task.copy(repeatRule = SpecialDayRepeat.DAILY),
                nowMillis = scheduledMillis + 60_000L,
                zoneId = zone,
            ),
        )
    }

    @Test
    fun bootCompletedReceiver_supportsQuickbootAndDropsLockedBootCompleted() {
        assertTrue(BootCompletedReceiver.isSupportedAction("android.intent.action.BOOT_COMPLETED", 34))
        assertFalse(BootCompletedReceiver.isSupportedAction(BootCompletedReceiver.ACTION_QUICKBOOT_POWERON, 34))
        assertFalse(BootCompletedReceiver.isSupportedAction(BootCompletedReceiver.ACTION_HTC_QUICKBOOT_POWERON, 34))
        assertFalse(BootCompletedReceiver.isSupportedAction("android.intent.action.LOCKED_BOOT_COMPLETED", 34))
        assertFalse(BootCompletedReceiver.isSupportedAction(null, 34))
    }

    @Test
    fun resolveNextSpecialDayReminder_chainsSingleNearestFutureOffsetAndUsesAlarmClockOnlyOnMainDay() {
        val eventDay = LocalDate.of(2026, 12, 20)
        val specialDay = SpecialDay(
            id = 77L,
            epochDay = eventDay.toEpochDay(),
            title = "Birthday",
            repeatRule = SpecialDayRepeat.YEARLY,
            remindMe = true,
            remindDaysBefore = 3,
            remindHour = 9,
            remindMinute = 0,
        )

        // On Dec 15 -> nearest future reminder is offset 3 (Dec 17 09:00), NOT AlarmClock
        val dec15 = ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val first = AlarmScheduler.resolveNextSpecialDayReminder(specialDay, LocalDate.of(2026, 12, 15), dec15, zone)!!
        assertEquals(3, first.reminderOffset)
        assertEquals(eventDay, first.targetDate)
        assertFalse(AlarmScheduler.shouldUseAlarmClock(isSnooze = false, isTaskAlarm = false, reminderOffset = first.reminderOffset))

        // Right after Dec 17 09:00 fires -> chains to offset 2 (Dec 18 09:00)
        val afterDec17 = ZonedDateTime.of(2026, 12, 17, 9, 1, 0, 0, zone).toInstant().toEpochMilli()
        val second = AlarmScheduler.resolveNextSpecialDayReminder(specialDay, LocalDate.of(2026, 12, 17), afterDec17, zone)!!
        assertEquals(2, second.reminderOffset)

        // After Dec 19 09:00 fires -> chains to offset 0 (event day Dec 20 09:00), which DOES use AlarmClock
        val afterDec19 = ZonedDateTime.of(2026, 12, 19, 9, 1, 0, 0, zone).toInstant().toEpochMilli()
        val mainDay = AlarmScheduler.resolveNextSpecialDayReminder(specialDay, LocalDate.of(2026, 12, 19), afterDec19, zone)!!
        assertEquals(0, mainDay.reminderOffset)
        assertTrue(AlarmScheduler.shouldUseAlarmClock(isSnooze = false, isTaskAlarm = false, reminderOffset = mainDay.reminderOffset))
        assertTrue(AlarmScheduler.shouldUseAlarmClock(isSnooze = false, isTaskAlarm = true, reminderOffset = 0))
        assertTrue(AlarmScheduler.shouldUseAlarmClock(isSnooze = true, isTaskAlarm = false, reminderOffset = 2))
    }
}
