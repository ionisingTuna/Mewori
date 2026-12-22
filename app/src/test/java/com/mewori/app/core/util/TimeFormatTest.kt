package com.mewori.app.core.util

import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.domain.model.TaskItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale

class TimeFormatTest {

    @Test
    fun `formatTime formats 24-hour clock with leading zeros`() {
        assertEquals("00:00", MeworiDateFormatter.formatTime(0, 0, use24Hour = true))
        assertEquals("09:05", MeworiDateFormatter.formatTime(9, 5, use24Hour = true))
        assertEquals("12:00", MeworiDateFormatter.formatTime(12, 0, use24Hour = true))
        assertEquals("13:45", MeworiDateFormatter.formatTime(13, 45, use24Hour = true))
        assertEquals("23:59", MeworiDateFormatter.formatTime(23, 59, use24Hour = true))
    }

    @Test
    fun `formatTime formats 12-hour AM and PM clock accurately across boundaries`() {
        assertEquals("12:00 AM", MeworiDateFormatter.formatTime(0, 0, use24Hour = false))
        assertEquals("12:30 AM", MeworiDateFormatter.formatTime(0, 30, use24Hour = false))
        assertEquals("1:05 AM", MeworiDateFormatter.formatTime(1, 5, use24Hour = false))
        assertEquals("11:59 AM", MeworiDateFormatter.formatTime(11, 59, use24Hour = false))
        assertEquals("12:00 PM", MeworiDateFormatter.formatTime(12, 0, use24Hour = false))
        assertEquals("12:15 PM", MeworiDateFormatter.formatTime(12, 15, use24Hour = false))
        assertEquals("1:00 PM", MeworiDateFormatter.formatTime(13, 0, use24Hour = false))
        assertEquals("11:59 PM", MeworiDateFormatter.formatTime(23, 59, use24Hour = false))
    }

    @Test
    fun `formatTime clamps out-of-range hour and minute safely`() {
        assertEquals("00:00", MeworiDateFormatter.formatTime(-2, -10, use24Hour = true))
        assertEquals("11:59 PM", MeworiDateFormatter.formatTime(99, 99, use24Hour = false))
    }

    @Test
    fun `formatDateTime respects 12-hour and 24-hour flag`() {
        val instant = Instant.parse("2026-12-22T15:07:00Z")
        val text24 = MeworiDateFormatter.formatDateTime(
            instant = instant,
            zoneId = ZoneOffset.UTC,
            calendarSystem = CalendarSystem.GREGORIAN,
            locale = Locale.US,
            use24Hour = true,
        )
        val text12 = MeworiDateFormatter.formatDateTime(
            instant = instant,
            zoneId = ZoneOffset.UTC,
            calendarSystem = CalendarSystem.GREGORIAN,
            locale = Locale.US,
            use24Hour = false,
        )
        assertEquals(true, text24.endsWith(", 15:07"))
        assertEquals(true, text12.endsWith(", 3:07 PM"))
    }

    @Test
    fun `TaskItem formattedAlarmTime supports both 24-hour and 12-hour formats`() {
        val task = TaskItem(
            epochDay = LocalDate.of(2026, 12, 22).toEpochDay(),
            title = "Evening reminder",
            alarmEnabled = true,
            alarmHour = 21,
            alarmMinute = 5,
        )
        assertEquals("21:05", task.formattedAlarmTime)
        assertEquals("21:05", task.formattedAlarmTime(use24Hour = true))
        assertEquals("9:05 PM", task.formattedAlarmTime(use24Hour = false))

        val disabled = task.copy(alarmEnabled = false)
        assertNull(disabled.formattedAlarmTime(use24Hour = false))
    }

    @Test
    fun `formatTime LocalTime overload matches hour-minute overload`() {
        val t = LocalTime.of(16, 40)
        assertEquals("16:40", MeworiDateFormatter.formatTime(t, use24Hour = true))
        assertEquals("4:40 PM", MeworiDateFormatter.formatTime(t, use24Hour = false))
    }
}
