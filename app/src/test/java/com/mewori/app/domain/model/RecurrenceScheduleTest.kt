package com.mewori.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RecurrenceScheduleTest {

    @Test
    fun weeklySchedule_defaultsToStartWeekdayWhenMaskIsZero() {
        val wednesday = LocalDate.of(2026, 4, 8)
        val schedule = RecurrenceSchedule(
            startEpochDay = wednesday.toEpochDay(),
            repeatRule = SpecialDayRepeat.WEEKLY,
            repeatDaysMask = 0,
        )

        assertEquals(listOf(DayOfWeek.WEDNESDAY), schedule.selectedWeekdays)
        assertTrue(schedule.occursOn(wednesday))
        assertTrue(schedule.occursOn(wednesday.plusWeeks(2)))
        assertFalse(schedule.occursOn(wednesday.plusDays(1)))
    }

    @Test
    fun monthlySchedule_clampsEndOfMonthAcrossShortMonths() {
        val jan31 = LocalDate.of(2026, 1, 31)
        val schedule = RecurrenceSchedule(
            startEpochDay = jan31.toEpochDay(),
            repeatRule = SpecialDayRepeat.MONTHLY,
        )

        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            schedule.occurrencesInRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30)),
        )
    }

    @Test
    fun yearlySchedule_clampsLeapDayToFeb28OnNonLeapYears() {
        val leapDay = LocalDate.of(2024, 2, 29)
        val schedule = RecurrenceSchedule(
            startEpochDay = leapDay.toEpochDay(),
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        assertTrue(schedule.occursOn(LocalDate.of(2025, 2, 28)))
        assertEquals(LocalDate.of(2026, 2, 28), schedule.nextOccurrenceOnOrAfter(LocalDate.of(2025, 3, 1)))
        assertEquals(LocalDate.of(2028, 2, 29), schedule.nextOccurrenceOnOrAfter(LocalDate.of(2027, 3, 1)))
    }

    @Test
    fun exclusionsAndRepeatEnd_skipDeletedDatesAndStopAtBoundary() {
        val start = LocalDate.of(2026, 5, 1)
        val skip = LocalDate.of(2026, 5, 2)
        val end = LocalDate.of(2026, 5, 4)
        val schedule = RecurrenceSchedule(
            startEpochDay = start.toEpochDay(),
            repeatRule = SpecialDayRepeat.DAILY,
            repeatEndEpochDay = end.toEpochDay(),
            excludedEpochDays = setOf(skip.toEpochDay()),
        )

        assertFalse(schedule.occursOn(skip))
        assertEquals(LocalDate.of(2026, 5, 3), schedule.nextOccurrenceOnOrAfter(skip))
        assertNull(schedule.nextOccurrenceOnOrAfter(LocalDate.of(2026, 5, 5)))
        assertEquals(
            listOf(
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 3),
                LocalDate.of(2026, 5, 4),
            ),
            schedule.occurrencesInRange(start, LocalDate.of(2026, 5, 10)),
        )
    }

    @Test
    fun multiDayYearlySchedule_resolvesActiveOccurrenceStartAndRange() {
        val start = LocalDate.of(2026, 6, 10)
        val end = LocalDate.of(2026, 6, 12)
        val schedule = RecurrenceSchedule(
            startEpochDay = start.toEpochDay(),
            endEpochDay = end.toEpochDay(),
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        assertTrue(schedule.isMultiDay)
        assertEquals(2L, schedule.spanDays)
        assertEquals(LocalDate.of(2027, 6, 10), schedule.activeOccurrenceStartOn(LocalDate.of(2027, 6, 12)))
        assertEquals(LocalDate.of(2027, 6, 11), schedule.nextOccurrenceOnOrAfter(LocalDate.of(2027, 6, 11)))
        assertEquals(LocalDate.of(2028, 6, 10), schedule.nextStartOccurrenceOnOrAfter(LocalDate.of(2027, 6, 11)))
    }

    @Test
    fun nonRepeatingSchedule_ignoresStaleExcludedEpochDays() {
        val start = LocalDate.of(2026, 12, 23)
        val schedule = RecurrenceSchedule(
            startEpochDay = start.toEpochDay(),
            repeatRule = SpecialDayRepeat.NONE,
            excludedEpochDays = setOf(start.toEpochDay()),
        )

        assertTrue(schedule.occursOn(start))
        assertEquals(start, schedule.activeOccurrenceStartOn(start))
        assertEquals(start, schedule.nextStartOccurrenceOnOrAfter(start))
        assertEquals(start, schedule.nextOccurrenceOnOrAfter(start))
        assertEquals(listOf(start), schedule.occurrencesInRange(start, start.plusDays(5)))
    }
}
