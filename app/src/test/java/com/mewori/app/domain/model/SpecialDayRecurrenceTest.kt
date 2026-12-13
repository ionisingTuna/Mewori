package com.mewori.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class SpecialDayRecurrenceTest {

    @Test
    fun yearlyLeapDayEvent_clampsToFeb28InNonLeapYearsAndPreservesFeb29InLeapYears() {
        val leapEvent = SpecialDay(
            id = 1L,
            epochDay = LocalDate.of(2024, 2, 29).toEpochDay(),
            title = "Leap Birthday",
            repeatRule = SpecialDayRepeat.YEARLY,
        )

        assertTrue(leapEvent.occursOn(LocalDate.of(2024, 2, 29)))
        assertTrue(leapEvent.occursOn(LocalDate.of(2025, 2, 28)))
        assertFalse(leapEvent.occursOn(LocalDate.of(2023, 2, 28)))
        assertEquals(
            LocalDate.of(2025, 2, 28),
            leapEvent.nextOccurrenceOnOrAfter(LocalDate.of(2025, 1, 1)),
        )
        assertEquals(
            LocalDate.of(2028, 2, 29),
            leapEvent.nextOccurrenceOnOrAfter(LocalDate.of(2027, 3, 1)),
        )
    }

    @Test
    fun monthly31stEvent_clampsToMonthEndInShortMonths() {
        val monthly = SpecialDay(
            id = 2L,
            epochDay = LocalDate.of(2026, 1, 31).toEpochDay(),
            title = "Rent",
            repeatRule = SpecialDayRepeat.MONTHLY,
        )

        val occurrences = monthly.occurrencesInRange(
            startDate = LocalDate.of(2026, 1, 1),
            endDate = LocalDate.of(2026, 4, 30),
        )
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 31),
                LocalDate.of(2026, 2, 28),
                LocalDate.of(2026, 3, 31),
                LocalDate.of(2026, 4, 30),
            ),
            occurrences,
        )
    }

    @Test
    fun weeklyCustomMask_matchesOnlySelectedDaysOnOrAfterBaseDate() {
        val mask = SpecialDay.bitFor(DayOfWeek.MONDAY) or SpecialDay.bitFor(DayOfWeek.WEDNESDAY)
        val weekly = SpecialDay(
            id = 3L,
            epochDay = LocalDate.of(2026, 6, 1).toEpochDay(), // Monday
            title = "Standup",
            repeatRule = SpecialDayRepeat.WEEKLY,
            repeatDaysMask = mask,
        )

        assertTrue(weekly.occursOn(LocalDate.of(2026, 6, 1)))
        assertFalse(weekly.occursOn(LocalDate.of(2026, 6, 2)))
        assertTrue(weekly.occursOn(LocalDate.of(2026, 6, 3)))
        assertEquals(
            LocalDate.of(2026, 6, 8),
            weekly.nextOccurrenceOnOrAfter(LocalDate.of(2026, 6, 4)),
        )
    }

    @Test
    fun effectiveRepeatDaysMask_normalizesLegacyWeeklyZeroAndPresetRules() {
        val wednesdayEpochDay = LocalDate.of(2026, 6, 3).toEpochDay() // Wednesday
        val wedBit = SpecialDay.bitFor(DayOfWeek.WEDNESDAY)
        val friBit = SpecialDay.bitFor(DayOfWeek.FRIDAY)

        assertEquals(
            wedBit,
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.WEEKLY, 0, wednesdayEpochDay),
        )
        assertEquals(
            friBit,
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.WEEKLY, friBit, wednesdayEpochDay),
        )
        assertEquals(
            SpecialDay.MASK_WEEKDAYS,
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.WEEKDAYS, 0, wednesdayEpochDay),
        )
        assertEquals(
            SpecialDay.MASK_WEEKENDS,
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.WEEKENDS, 0, wednesdayEpochDay),
        )
        assertEquals(
            0,
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.NONE, friBit, wednesdayEpochDay),
        )
    }
}
