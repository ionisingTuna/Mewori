package com.mewori.app.feature.diary

import com.mewori.app.core.util.LunarHijriDate
import com.mewori.app.core.util.SolarHijriDate
import com.mewori.app.data.local.datastore.CalendarSystem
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

    @Test
    fun findOnThisDayEntries_solarHijriMatchesNowruzAcrossGregorianShift() {
        // 1 Farvardin 1405 = 2026-03-21, 1 Farvardin 1404 = 2025-03-21, 1 Farvardin 1403 = 2024-03-20
        val nowruz1405 = SolarHijriDate(1405, 1, 1).toLocalDate()
        val nowruz1404 = SolarHijriDate(1404, 1, 1).toLocalDate()
        val nowruz1403 = SolarHijriDate(1403, 1, 1).toLocalDate()
        val nowruz1406 = SolarHijriDate(1406, 1, 1).toLocalDate()
        val wrongGregorianSameDay = LocalDate.of(2024, 3, 21) // 2 Farvardin 1403, NOT 1 Farvardin!

        val entries = listOf(
            DiaryEntry(epochDay = nowruz1405.toEpochDay(), title = "Today 1405"),
            DiaryEntry(epochDay = nowruz1404.toEpochDay(), title = "Nowruz 1404"),
            DiaryEntry(epochDay = nowruz1403.toEpochDay(), title = "Nowruz 1403"),
            DiaryEntry(epochDay = nowruz1406.toEpochDay(), title = "Future 1406"),
            DiaryEntry(epochDay = wrongGregorianSameDay.toEpochDay(), title = "2 Farvardin 1403"),
        )

        val result = DiaryViewModel.findOnThisDayEntries(
            entries = entries,
            today = nowruz1405,
            calendarSystem = CalendarSystem.SOLAR_HIJRI,
        )

        assertEquals(
            listOf(nowruz1404.toEpochDay(), nowruz1403.toEpochDay()),
            result.map { it.epochDay },
        )
    }

    @Test
    fun findOnThisDayEntries_lunarHijriMatchesSameRamadanDayInPriorYears() {
        val ramadan1447 = LunarHijriDate(1447, 9, 1).toLocalDate()
        val ramadan1446 = LunarHijriDate(1446, 9, 1).toLocalDate()
        val ramadan1445 = LunarHijriDate(1445, 9, 1).toLocalDate()
        val ramadan1448 = LunarHijriDate(1448, 9, 1).toLocalDate()
        val shaban1446 = LunarHijriDate(1446, 8, 1).toLocalDate()

        val entries = listOf(
            DiaryEntry(epochDay = ramadan1447.toEpochDay(), title = "Ramadan 1447"),
            DiaryEntry(epochDay = ramadan1446.toEpochDay(), title = "Ramadan 1446"),
            DiaryEntry(epochDay = ramadan1445.toEpochDay(), title = "Ramadan 1445"),
            DiaryEntry(epochDay = ramadan1448.toEpochDay(), title = "Ramadan 1448"),
            DiaryEntry(epochDay = shaban1446.toEpochDay(), title = "Shaban 1446"),
        )

        val result = DiaryViewModel.findOnThisDayEntries(
            entries = entries,
            today = ramadan1447,
            calendarSystem = CalendarSystem.LUNAR_HIJRI,
        )

        assertEquals(
            listOf(ramadan1446.toEpochDay(), ramadan1445.toEpochDay()),
            result.map { it.epochDay },
        )
    }
}
