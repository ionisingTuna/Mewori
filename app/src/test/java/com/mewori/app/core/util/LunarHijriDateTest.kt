package com.mewori.app.core.util

import com.mewori.app.data.local.datastore.CalendarSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class LunarHijriDateTest {

    @Test
    fun roundTripAcrossUmmAlQuraRange_1900To2075() {
        var date = LocalDate.of(1900, 1, 1)
        val end = LocalDate.of(2075, 12, 31)
        var count = 0
        while (!date.isAfter(end)) {
            val lh = LunarHijriDate.fromLocalDate(date)
            assertEquals("Round-trip failed for $date -> $lh", date, lh.toLocalDate())
            date = date.plusDays(1)
            count++
        }
        assertTrue(count > 64_000)
    }

    @Test
    fun roundTripTabularFallbackOutsideUmmAlQuraRange() {
        val outOfRangeDates = listOf(
            LocalDate.of(1800, 1, 1),
            LocalDate.of(1850, 7, 15),
            LocalDate.of(2085, 3, 21),
            LocalDate.of(2150, 12, 31),
        )
        outOfRangeDates.forEach { date ->
            val lh = LunarHijriDate.fromLocalDate(date)
            assertEquals("Tabular fallback round-trip failed for $date -> $lh", date, lh.toLocalDate())
        }
    }

    @Test
    fun monthNamesAndFormatting_turkishEnglishGermanArabic() {
        val ramadanDate = LunarHijriDate(1447, 9, 15).toLocalDate()
        assertEquals(
            "15 Ramazan 1447",
            MeworiDateFormatter.formatFullDate(ramadanDate, CalendarSystem.LUNAR_HIJRI, Locale.forLanguageTag("tr")),
        )
        assertEquals(
            "Ramazan 1447",
            MeworiDateFormatter.formatMonthYear(ramadanDate, CalendarSystem.LUNAR_HIJRI, Locale.forLanguageTag("tr")),
        )
        assertEquals(
            "15 Ramadan 1447",
            MeworiDateFormatter.formatFullDate(ramadanDate, CalendarSystem.LUNAR_HIJRI, Locale.ENGLISH),
        )
        assertEquals(
            "15 رمضان 1447",
            MeworiDateFormatter.formatFullDate(ramadanDate, CalendarSystem.LUNAR_HIJRI, Locale.forLanguageTag("ar")),
        )

        val shabanDate = LunarHijriDate(1447, 8, 1).toLocalDate()
        assertEquals(
            "Şaban 1447",
            MeworiDateFormatter.formatMonthYear(shabanDate, CalendarSystem.LUNAR_HIJRI, Locale.forLanguageTag("tr")),
        )
        assertEquals(
            "Scha'ban 1447",
            MeworiDateFormatter.formatMonthYear(shabanDate, CalendarSystem.LUNAR_HIJRI, Locale.GERMAN),
        )
    }

    @Test
    fun calendarMonthKeyAndGridBuilder_lunarHijriNavigationAndLengths() {
        val dhulHijjah1447 = CalendarMonthKey(1447, 12, CalendarSystem.LUNAR_HIJRI)
        val muharram1448 = dhulHijjah1447.plusMonths(1)
        assertEquals(CalendarMonthKey(1448, 1, CalendarSystem.LUNAR_HIJRI), muharram1448)
        assertEquals(dhulHijjah1447, muharram1448.minusMonths(1))

        val ramadan1447 = CalendarMonthKey(1447, 9, CalendarSystem.LUNAR_HIJRI)
        val expectedLength = ramadan1447.lengthOfMonth()
        assertTrue(expectedLength == 29 || expectedLength == 30)

        val firstDay = ramadan1447.firstDayOfMonth()
        val cells = CalendarGridBuilder.buildMonthDays(
            monthKey = ramadan1447,
            today = firstDay,
            activeEpochDays = setOf(firstDay.toEpochDay()),
            weekStartsOnMonday = true,
        )
        assertTrue(cells.size == 35 || cells.size == 42)
        assertEquals(expectedLength, cells.count { it.isCurrentMonth })
        assertEquals(firstDay, cells.first { it.isCurrentMonth }.date)
        assertEquals(ramadan1447.lastDayOfMonth(), cells.last { it.isCurrentMonth }.date)
        assertTrue(cells.first { it.date == firstDay }.isToday)
    }
}
