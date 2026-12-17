package com.mewori.app.feature.calendar

import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalendarDayAgendaTest {

    @Test
    fun `buildSelectedDayAgenda splits tasks and reminders and retains events and non-blank diary`() {
        val epochDay = LocalDate.of(2026, 12, 15).toEpochDay()
        val task = TaskItem(
            id = 1L,
            epochDay = epochDay,
            title = "Prep for OS exam",
            itemType = PlanItemType.TASK,
        )
        val reminder = TaskItem(
            id = 2L,
            epochDay = epochDay,
            title = "Study group",
            itemType = PlanItemType.REMINDER,
            isCheckable = false,
            alarmEnabled = true,
            alarmHour = 11,
            alarmMinute = 0,
        )
        val event = SpecialDay(
            id = 3L,
            epochDay = epochDay,
            title = "Project demo",
        )
        val diary = DiaryEntry(
            epochDay = epochDay,
            title = "Great evening",
            content = "Had a great time studying together.",
            mood = DailyMood.HAPPY,
        )

        val agenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = listOf(task, reminder),
            dayEvents = listOf(event),
            diaryEntry = diary,
        )

        assertEquals(epochDay, agenda.epochDay)
        assertEquals(listOf(task), agenda.tasks)
        assertEquals(listOf(reminder), agenda.reminders)
        assertEquals(listOf(event), agenda.events)
        assertEquals(diary, agenda.diaryEntry)
        assertFalse(agenda.isEmpty)
    }

    @Test
    fun `buildSelectedDayAgenda ignores blank diary entry and reports isEmpty when nothing exists`() {
        val epochDay = LocalDate.of(2026, 12, 16).toEpochDay()
        val blankDiary = DiaryEntry(epochDay = epochDay, title = "   ", content = "", mood = null)

        val agenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = emptyList(),
            dayEvents = emptyList(),
            noteText = "   \n\t  ",
            diaryEntry = blankDiary,
        )

        assertNull(agenda.noteSnippet)
        assertNull(agenda.diaryEntry)
        assertTrue(agenda.isEmpty)
    }

    @Test
    fun `buildSelectedDayAgenda normalizes freeform daily note and marks agenda non-empty`() {
        val epochDay = LocalDate.of(2026, 12, 18).toEpochDay()
        val agenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = emptyList(),
            dayEvents = emptyList(),
            noteText = "  Buy   groceries\nfor dinner  ",
            diaryEntry = null,
        )

        assertEquals("Buy groceries for dinner", agenda.noteSnippet)
        assertFalse(agenda.isEmpty)
    }

    @Test
    fun `buildSelectedDayAgenda keeps mood-only diary entry`() {
        val epochDay = LocalDate.of(2026, 12, 17).toEpochDay()
        val moodOnlyDiary = DiaryEntry(epochDay = epochDay, title = "", content = "", mood = DailyMood.CALM)

        val agenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = emptyList(),
            dayEvents = emptyList(),
            diaryEntry = moodOnlyDiary,
        )

        assertEquals(moodOnlyDiary, agenda.diaryEntry)
        assertFalse(agenda.isEmpty)
    }

    @Test
    fun `buildSelectedDayAgenda flags hasOtherPageContent only when no agenda items exist`() {
        val epochDay = LocalDate.of(2026, 12, 19).toEpochDay()
        val drawingOnlyAgenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = emptyList(),
            dayEvents = emptyList(),
            noteText = "",
            diaryEntry = null,
            hasActiveDayContent = true,
        )
        assertTrue(drawingOnlyAgenda.isEmpty)
        assertTrue(drawingOnlyAgenda.hasOtherPageContent)

        val noteAndDrawingAgenda = CalendarViewModel.buildSelectedDayAgenda(
            epochDay = epochDay,
            dayTasks = emptyList(),
            dayEvents = emptyList(),
            noteText = "Sketch ideas",
            diaryEntry = null,
            hasActiveDayContent = true,
        )
        assertFalse(noteAndDrawingAgenda.isEmpty)
        assertFalse(noteAndDrawingAgenda.hasOtherPageContent)
    }
}
