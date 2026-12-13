package com.mewori.app.feature.diary

import com.mewori.app.domain.model.DiaryEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DiaryOnThisDayTest {

    @Test
    fun findOnThisDayEntries_matchesOnlyPriorYearsWithSameMonthAndDay() {
        val today = LocalDate.of(2026, 12, 13)
        val entries = listOf(
            DiaryEntry(epochDay = today.toEpochDay(), title = "Today"),
            DiaryEntry(epochDay = LocalDate.of(2026, 11, 13).toEpochDay(), title = "Last month"),
            DiaryEntry(epochDay = LocalDate.of(2025, 12, 14).toEpochDay(), title = "Wrong day"),
            DiaryEntry(epochDay = LocalDate.of(2023, 12, 13).toEpochDay(), title = "Three years ago"),
            DiaryEntry(epochDay = LocalDate.of(2025, 12, 13).toEpochDay(), title = "One year ago"),
            DiaryEntry(epochDay = LocalDate.of(2027, 12, 13).toEpochDay(), title = "Future year"),
        )

        val result = DiaryViewModel.findOnThisDayEntries(entries, today)

        assertEquals(
            listOf(
                LocalDate.of(2025, 12, 13).toEpochDay(),
                LocalDate.of(2023, 12, 13).toEpochDay(),
            ),
            result.map { it.epochDay },
        )
    }
}
