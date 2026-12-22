package com.mewori.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RepeatingTaskAndSpecialDayRangeTest {

    @Test
    fun `repeating task skips excluded single occurrence without removing other days`() {
        val start = LocalDate.of(2026, 6, 1)
        val skipped = LocalDate.of(2026, 6, 3)
        val task = TaskItem(
            id = 1L,
            epochDay = start.toEpochDay(),
            title = "Water plants",
            repeatRule = SpecialDayRepeat.DAILY,
            excludedEpochDays = setOf(skipped.toEpochDay()),
        )

        assertTrue(task.occursOn(LocalDate.of(2026, 6, 1)))
        assertTrue(task.occursOn(LocalDate.of(2026, 6, 2)))
        assertFalse(task.occursOn(skipped))
        assertTrue(task.occursOn(LocalDate.of(2026, 6, 4)))
        assertEquals(
            LocalDate.of(2026, 6, 4),
            task.nextOccurrenceOnOrAfter(skipped),
        )
    }

    @Test
    fun `repeating task stops after repeatEndEpochDay while preserving earlier days`() {
        val start = LocalDate.of(2026, 6, 1)
        val end = LocalDate.of(2026, 6, 5)
        val task = TaskItem(
            id = 2L,
            epochDay = start.toEpochDay(),
            title = "Morning walk",
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = end.toEpochDay(),
        )

        assertTrue(task.occursOn(LocalDate.of(2026, 6, 5)))
        assertFalse(task.occursOn(LocalDate.of(2026, 6, 6)))
        assertNull(task.nextOccurrenceOnOrAfter(LocalDate.of(2026, 6, 6)))
        assertEquals(
            5,
            task.occurrencesInRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)).size,
        )
    }

    @Test
    fun `multi-day special day covers inclusive date range and reports ongoing`() {
        val start = LocalDate.of(2026, 7, 10)
        val end = LocalDate.of(2026, 7, 14)
        val vacation = SpecialDay(
            id = 10L,
            epochDay = start.toEpochDay(),
            endEpochDay = end.toEpochDay(),
            title = "Summer Vacation",
            repeatRule = SpecialDayRepeat.NONE,
        )

        assertTrue(vacation.isMultiDay)
        assertEquals(4L, vacation.spanDays)
        assertFalse(vacation.occursOn(LocalDate.of(2026, 7, 9)))
        assertTrue(vacation.occursOn(LocalDate.of(2026, 7, 10)))
        assertTrue(vacation.occursOn(LocalDate.of(2026, 7, 12)))
        assertTrue(vacation.occursOn(LocalDate.of(2026, 7, 14)))
        assertFalse(vacation.occursOn(LocalDate.of(2026, 7, 15)))

        assertEquals(0L, vacation.daysRemainingFrom(LocalDate.of(2026, 7, 12)))
        assertEquals(LocalDate.of(2026, 7, 12), vacation.nextOccurrenceOnOrAfter(LocalDate.of(2026, 7, 12)))
        assertNull(vacation.nextOccurrenceOnOrAfter(LocalDate.of(2026, 7, 15)))
        assertEquals(
            5,
            vacation.occurrencesInRange(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31)).size,
        )
    }

    @Test
    fun `yearly multi-day special day repeats range next year`() {
        val start = LocalDate.of(2026, 12, 24)
        val end = LocalDate.of(2026, 12, 26)
        val holiday = SpecialDay(
            id = 11L,
            epochDay = start.toEpochDay(),
            endEpochDay = end.toEpochDay(),
            title = "Holiday Break",
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        assertTrue(holiday.occursOn(LocalDate.of(2027, 12, 24)))
        assertTrue(holiday.occursOn(LocalDate.of(2027, 12, 25)))
        assertTrue(holiday.occursOn(LocalDate.of(2027, 12, 26)))
        assertFalse(holiday.occursOn(LocalDate.of(2027, 12, 27)))
        assertEquals(
            3,
            holiday.occurrencesInRange(LocalDate.of(2027, 12, 1), LocalDate.of(2027, 12, 31)).size,
        )
    }

    @Test
    fun `yearly multi-day special day resolves activeOccurrenceStartOn and nextStartOccurrenceOnOrAfter accurately`() {
        val start = LocalDate.of(2026, 12, 24)
        val end = LocalDate.of(2026, 12, 26)
        val holiday = SpecialDay(
            id = 12L,
            epochDay = start.toEpochDay(),
            endEpochDay = end.toEpochDay(),
            title = "Winter Break",
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        // Mid-span in 2027 (Dec 25) must anchor back to Dec 24, 2027 (not slide to Dec 25–27)
        assertEquals(LocalDate.of(2027, 12, 24), holiday.activeOccurrenceStartOn(LocalDate.of(2027, 12, 25)))
        assertEquals(LocalDate.of(2027, 12, 24), holiday.activeOccurrenceStartOn(LocalDate.of(2027, 12, 26)))
        assertNull(holiday.activeOccurrenceStartOn(LocalDate.of(2027, 12, 27)))

        // Next start occurrence on or after Dec 25, 2027 must be Dec 24, 2028
        assertEquals(LocalDate.of(2028, 12, 24), holiday.nextStartOccurrenceOnOrAfter(LocalDate.of(2027, 12, 25)))
        assertEquals(LocalDate.of(2027, 12, 24), holiday.nextStartOccurrenceOnOrAfter(LocalDate.of(2027, 12, 24)))
    }
}
