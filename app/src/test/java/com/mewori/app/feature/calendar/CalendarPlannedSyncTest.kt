package com.mewori.app.feature.calendar

import com.mewori.app.data.repository.TaskRepositoryImpl
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class CalendarPlannedSyncTest {

    @Test
    fun buildUpcomingItems_mergesTasksRemindersAndSpecialDaysAndSkipsCompletedOneTimeTasks() {
        val today = LocalDate.of(2026, 12, 13)
        val tomorrow = today.plusDays(1).toEpochDay()
        val dayAfter = today.plusDays(2).toEpochDay()

        val activeTask = TaskItem(
            id = 1L,
            epochDay = dayAfter,
            title = "Write release notes",
            itemType = PlanItemType.TASK,
        )
        val completedTask = TaskItem(
            id = 2L,
            epochDay = today.toEpochDay(),
            title = "Already done",
            isCompleted = true,
            itemType = PlanItemType.TASK,
        )
        val reminder = TaskItem(
            id = 3L,
            epochDay = tomorrow,
            title = "Pay rent",
            itemType = PlanItemType.REMINDER,
            isCheckable = false,
            alarmEnabled = true,
            alarmHour = 9,
            alarmMinute = 0,
        )
        val specialDay = SpecialDay(
            id = 4L,
            epochDay = tomorrow,
            title = "Anniversary",
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        val result = CalendarViewModel.buildUpcomingItems(
            tasks = listOf(
                activeTask to dayAfter,
                completedTask to today.toEpochDay(),
                reminder to tomorrow,
            ),
            specialDays = listOf(specialDay),
            today = today,
            limit = 4,
        )

        assertEquals(3, result.size)
        assertEquals("Pay rent", (result[0] as CalendarUpcomingItem.PlannedTask).task.title)
        assertEquals("Anniversary", (result[1] as CalendarUpcomingItem.PlannedEvent).specialDay.title)
        assertEquals("Write release notes", (result[2] as CalendarUpcomingItem.PlannedTask).task.title)
    }

    @Test
    fun occurrencesInRange_expandsRepeatingTasksAndSpecialDaysAcrossMonth() {
        val monthStart = LocalDate.of(2026, 12, 1)
        val monthEnd = LocalDate.of(2026, 12, 31)

        val weeklyTask = TaskItem(
            id = 10L,
            epochDay = LocalDate.of(2026, 12, 13).toEpochDay(), // Sunday
            title = "Weekly review",
            repeatRule = SpecialDayRepeat.WEEKLY,
            repeatDaysMask = SpecialDay.bitFor(DayOfWeek.SUNDAY),
        )
        val monthlyEvent = SpecialDay(
            id = 11L,
            epochDay = LocalDate.of(2026, 10, 15).toEpochDay(),
            title = "Monthly bill",
            repeatRule = SpecialDayRepeat.MONTHLY,
        )

        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 13),
                LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 27),
            ),
            weeklyTask.occurrencesInRange(monthStart, monthEnd),
        )
        assertEquals(
            listOf(LocalDate.of(2026, 12, 15)),
            monthlyEvent.occurrencesInRange(monthStart, monthEnd),
        )
    }

    @Test
    fun resolveUpcomingTasks_pendingModeDoesNotStarveFutureTasksAndAdvancesCompletedRepeatingTasks() {
        val today = LocalDate.of(2026, 12, 13)
        val todayEpoch = today.toEpochDay()
        val tomorrow = today.plusDays(1).toEpochDay()

        val completedToday = (1L..8L).map { idx ->
            TaskItem(
                id = idx,
                epochDay = todayEpoch,
                title = "Done $idx",
                isCompleted = true,
                itemType = PlanItemType.TASK,
            )
        }
        val tomorrowTask = TaskItem(
            id = 20L,
            epochDay = tomorrow,
            title = "Tomorrow pending",
            isCompleted = false,
            itemType = PlanItemType.TASK,
        )
        val dailyTask = TaskItem(
            id = 21L,
            epochDay = todayEpoch,
            title = "Daily stretch",
            repeatRule = SpecialDayRepeat.DAILY,
            itemType = PlanItemType.TASK,
        )

        val pendingResult = TaskRepositoryImpl.resolveUpcomingTasks(
            tasks = completedToday + tomorrowTask + dailyTask,
            completionKeys = setOf(21L to todayEpoch),
            fromDate = today,
            limit = 8,
            includeCompleted = false,
        )
        assertEquals(2, pendingResult.size)
        assertEquals(
            setOf("Tomorrow pending" to tomorrow, "Daily stretch" to tomorrow),
            pendingResult.map { it.first.title to it.second }.toSet(),
        )
        assertEquals(false, pendingResult.first { it.first.id == 21L }.first.isCompleted)

        val fullUpcomingResult = TaskRepositoryImpl.resolveUpcomingTasks(
            tasks = listOf(dailyTask, tomorrowTask),
            completionKeys = setOf(21L to todayEpoch),
            fromDate = today,
            limit = 8,
            includeCompleted = true,
        )
        assertEquals(todayEpoch, fullUpcomingResult.first { it.first.id == 21L }.second)
        assertEquals(true, fullUpcomingResult.first { it.first.id == 21L }.first.isCompleted)
    }
}
