package com.mewori.app.data.repository

import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TaskRepositoryUpcomingExclusionsTest {

    @Test
    fun resolveUpcomingTasks_skipsExcludedCompletedAndStopsAtRepeatEnd() {
        val today = LocalDate.of(2026, 12, 13)
        val excludedAndEnded = TaskItem(
            id = 1L,
            epochDay = today.minusDays(2).toEpochDay(),
            title = "Stretch",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = today.plusDays(2).toEpochDay(),
            excludedEpochDays = setOf(today.toEpochDay()),
        )
        val alreadyEnded = TaskItem(
            id = 2L,
            epochDay = today.minusDays(5).toEpochDay(),
            title = "Finished series",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = today.minusDays(1).toEpochDay(),
        )

        val upcoming = TaskRepositoryImpl.resolveUpcomingTasks(
            tasks = listOf(excludedAndEnded, alreadyEnded),
            completionKeys = setOf(1L to today.plusDays(1).toEpochDay()),
            fromDate = today,
            limit = 10,
            includeCompleted = false,
        )

        assertEquals(1, upcoming.size)
        assertEquals(1L, upcoming.first().first.id)
        assertEquals(today.plusDays(2).toEpochDay(), upcoming.first().second)
    }

    @Test
    fun resolveUpcomingTasks_returnsEmptyWhenAllRemainingDaysCompletedBeforeEnd() {
        val today = LocalDate.of(2026, 12, 13)
        val task = TaskItem(
            id = 3L,
            epochDay = today.toEpochDay(),
            title = "Short habit",
            itemType = PlanItemType.TASK,
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = today.plusDays(1).toEpochDay(),
        )

        val upcoming = TaskRepositoryImpl.resolveUpcomingTasks(
            tasks = listOf(task),
            completionKeys = setOf(
                3L to today.toEpochDay(),
                3L to today.plusDays(1).toEpochDay(),
            ),
            fromDate = today,
            limit = 10,
            includeCompleted = false,
        )

        assertTrue(upcoming.isEmpty())
    }
}
