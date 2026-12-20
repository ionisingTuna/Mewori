package com.mewori.app.core.util

import com.mewori.app.data.local.datastore.CalendarSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class SolarHijriDateTest {

    @Test
    fun `known Gregorian dates convert accurately to Solar Hijri`() {
        // Nowruz 1379 (2000-03-20)
        assertEquals(SolarHijriDate(1379, 1, 1), SolarHijriDate.fromLocalDate(LocalDate.of(2000, 3, 20)))
        // Nowruz 1403 (2024-03-20, leap year)
        assertEquals(SolarHijriDate(1403, 1, 1), SolarHijriDate.fromLocalDate(LocalDate.of(2024, 3, 20)))
        // 30 Esfand 1403 (leap day = 2025-03-20)
        assertEquals(SolarHijriDate(1403, 12, 30), SolarHijriDate.fromLocalDate(LocalDate.of(2025, 3, 20)))
        // Nowruz 1404 (2025-03-21)
        assertEquals(SolarHijriDate(1404, 1, 1), SolarHijriDate.fromLocalDate(LocalDate.of(2025, 3, 21)))
        // Nowruz 1405 (2026-03-21)
        assertEquals(SolarHijriDate(1405, 1, 1), SolarHijriDate.fromLocalDate(LocalDate.of(2026, 3, 21)))
        // 2026-12-20 = 29 Azar 1405
        assertEquals(SolarHijriDate(1405, 9, 29), SolarHijriDate.fromLocalDate(LocalDate.of(2026, 12, 20)))
    }

    @Test
    fun `leap year detection matches Solar Hijri calendar`() {
        assertTrue(SolarHijriDate.isLeapYear(1399))
        assertFalse(SolarHijriDate.isLeapYear(1400))
        assertFalse(SolarHijriDate.isLeapYear(1401))
        assertFalse(SolarHijriDate.isLeapYear(1402))
        assertTrue(SolarHijriDate.isLeapYear(1403))
        assertFalse(SolarHijriDate.isLeapYear(1404))
        assertEquals(30, SolarHijriDate.lengthOfMonth(1403, 12))
        assertEquals(29, SolarHijriDate.lengthOfMonth(1404, 12))
    }

    @Test
    fun `round trip conversion is exact for every day from 1900 to 2100`() {
        var current = LocalDate.of(1900, 1, 1)
        val end = LocalDate.of(2100, 12, 31)
        var previous: SolarHijriDate? = null
        while (!current.isAfter(end)) {
            val sh = SolarHijriDate.fromLocalDate(current)
            assertEquals("Round-trip mismatch for $current -> $sh", current, sh.toLocalDate())
            if (previous != null) {
                assertTrue("Expected monotonic increment from $previous to $sh", sh > previous)
            }
            previous = sh
            current = current.plusDays(1)
        }
    }

    @Test
    fun `CalendarMonthKey navigation works across Solar Hijri year boundaries`() {
        val esfand1403 = CalendarMonthKey(1403, 12, CalendarSystem.SOLAR_HIJRI)
        assertEquals(30, esfand1403.lengthOfMonth())
        val farvardin1404 = esfand1403.plusMonths(1)
        assertEquals(CalendarMonthKey(1404, 1, CalendarSystem.SOLAR_HIJRI), farvardin1404)
        assertEquals(LocalDate.of(2025, 3, 21), farvardin1404.firstDayOfMonth())
        assertEquals(esfand1403, farvardin1404.minusMonths(1))
    }

    @Test
    fun `MeworiDateFormatter formats Solar Hijri dates consistently`() {
        val date = LocalDate.of(2026, 12, 20)
        assertEquals(
            "29 Azar 1405",
            MeworiDateFormatter.formatFullDate(date, CalendarSystem.SOLAR_HIJRI, Locale.ENGLISH),
        )
        assertEquals(
            "Azar 1405",
            MeworiDateFormatter.formatMonthYear(date, CalendarSystem.SOLAR_HIJRI, Locale.ENGLISH),
        )
        assertEquals(29, MeworiDateFormatter.dayOfMonth(date, CalendarSystem.SOLAR_HIJRI))
    }
}
