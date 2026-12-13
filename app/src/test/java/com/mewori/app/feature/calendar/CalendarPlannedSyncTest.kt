package com.mewori.app.feature.calendar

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
}
