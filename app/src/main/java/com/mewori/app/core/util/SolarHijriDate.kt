package com.mewori.app.core.util

import androidx.compose.runtime.staticCompositionLocalOf
import com.mewori.app.data.local.datastore.CalendarSystem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

val LocalCalendarSystem = staticCompositionLocalOf { CalendarSystem.GREGORIAN }
val LocalUse24HourTime = staticCompositionLocalOf { true }

data class SolarHijriDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<SolarHijriDate> {

    init {
        require(month in 1..12) { "Solar Hijri month must be 1..12, got $month" }
        require(day in 1..lengthOfMonth(year, month)) {
            "Solar Hijri day $day out of range for $year/$month"
        }
    }

    fun toLocalDate(): LocalDate {
        val jdn = j2d(year, month, day)
        return d2g(jdn)
    }

    fun toEpochDay(): Long = toLocalDate().toEpochDay()

    override fun compareTo(other: SolarHijriDate): Int {
        return compareValuesBy(this, other, { it.year }, { it.month }, { it.day })
    }

    companion object {
        // Borkowski astronomical leap-year break points for Solar Hijri (Jalali) calendar.
        private val BREAKS = intArrayOf(
            -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210,
            1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
        )

        private val MONTH_NAMES_LATIN = listOf(
            "Farvardin",
            "Ordibehesht",
            "Khordad",
            "Tir",
            "Mordad",
            "Shahrivar",
            "Mehr",
            "Aban",
            "Azar",
            "Dey",
            "Bahman",
            "Esfand",
        )

        private val MONTH_NAMES_SHORT_LATIN = listOf(
            "Far",
            "Ord",
            "Kho",
            "Tir",
            "Mor",
            "Sha",
            "Meh",
            "Aba",
            "Aza",
            "Dey",
            "Bah",
            "Esf",
        )

        private val MONTH_NAMES_PERSIAN = listOf(
            "فروردین",
            "اردیبهشت",
            "خرداد",
            "تیر",
            "مرداد",
            "شهریور",
            "مهر",
            "آبان",
            "آذر",
            "دی",
            "بهمن",
            "اسفند",
        )

        fun fromLocalDate(date: LocalDate): SolarHijriDate {
            return d2j(g2d(date.year, date.monthValue, date.dayOfMonth))
        }

        fun fromEpochDay(epochDay: Long): SolarHijriDate {
            return fromLocalDate(LocalDate.ofEpochDay(epochDay))
        }

        fun isLeapYear(jy: Int): Boolean {
            return jalCal(jy).leap == 0
        }

        fun lengthOfMonth(jy: Int, jm: Int): Int {
            return when {
                jm in 1..6 -> 31
                jm in 7..11 -> 30
                jm == 12 -> if (isLeapYear(jy)) 30 else 29
                else -> throw IllegalArgumentException("Invalid Solar Hijri month: $jm")
            }
        }

        fun monthName(month: Int, locale: Locale, short: Boolean = false): String {
            val idx = (month - 1).coerceIn(0, 11)
            if (locale.language.equals("fa", ignoreCase = true)) {
                return MONTH_NAMES_PERSIAN[idx]
            }
            return if (short) MONTH_NAMES_SHORT_LATIN[idx] else MONTH_NAMES_LATIN[idx]
        }

        private data class JalCalResult(
            val leap: Int,
            val gy: Int,
            val march: Int,
        )

        private fun jalCal(jy: Int): JalCalResult {
            val bl = BREAKS.size
            val gy = jy + 621
            var leapJ = -14
            var jp = BREAKS[0]
            var jump = 0

            for (i in 1 until bl) {
                val jm = BREAKS[i]
                jump = jm - jp
                if (jy < jm) {
                    break
                }
                leapJ += (jump / 33) * 8 + ((jump % 33) / 4)
                jp = jm
            }
            var n = jy - jp
            leapJ += (n / 33) * 8 + (((n % 33) + 3) / 4)
            if ((jump % 33) == 4 && (jump - n) == 4) {
                leapJ += 1
            }

            val leapG = (gy / 4) - (((gy / 100) + 1) * 3) / 4 - 150
            val march = 20 + leapJ - leapG

            if (jump - n < 6) {
                n = n - jump + ((jump + 4) / 33) * 33
            }
            var leap = ((((n + 1) % 33) - 1) % 4)
            if (leap == -1) {
                leap = 4
            }
            return JalCalResult(leap = leap, gy = gy, march = march)
        }

        private fun j2d(jy: Int, jm: Int, jd: Int): Int {
            val r = jalCal(jy)
            return g2d(r.gy, 3, r.march) + (jm - 1) * 31 - (jm / 7) * (jm - 7) + jd - 1
        }

        private fun d2j(jdn: Int): SolarHijriDate {
            val gDate = d2g(jdn)
            var jy = gDate.year - 621
            val r = jalCal(jy)
            val jdn1f = g2d(gDate.year, 3, r.march)
            var k = jdn - jdn1f
            val jm: Int
            val jd: Int
            if (k >= 0) {
                if (k <= 185) {
                    jm = 1 + k / 31
                    jd = (k % 31) + 1
                    return SolarHijriDate(jy, jm, jd)
                } else {
                    k -= 186
                }
            } else {
                jy -= 1
                k += 179
                if (r.leap == 1) {
                    k += 1
                }
            }
            jm = 7 + k / 30
            jd = (k % 30) + 1
            return SolarHijriDate(jy, jm, jd)
        }

        private fun g2d(gy: Int, gm: Int, gd: Int): Int {
            var d = ((gy + (gm - 8) / 6 + 100100) * 1461) / 4 +
                (153 * ((gm + 9) % 12) + 2) / 5 +
                gd - 34840408
            d = d - (((gy + 100100 + (gm - 8) / 6) / 100) * 3) / 4 + 752
            return d
        }

        private fun d2g(jdn: Int): LocalDate {
            var j = 4 * jdn + 139361631
            j += ((((4 * jdn + 183187720) / 146097) * 3) / 4) * 4 - 3908
            val i = ((j % 1461) / 4) * 5 + 308
            val gd = ((i % 153) / 5) + 1
            val gm = ((i / 153) % 12) + 1
            val gy = (j / 1461) - 100100 + (8 - gm) / 6
            return LocalDate.of(gy, gm, gd)
        }
    }
}

data class LunarHijriDate(
    val year: Int,
    val month: Int,
    val day: Int,
) : Comparable<LunarHijriDate> {

    init {
        require(month in 1..12) { "Lunar Hijri month must be 1..12, got $month" }
        require(day in 1..lengthOfMonth(year, month)) {
            "Lunar Hijri day $day out of range for $year/$month"
        }
    }

    fun toLocalDate(): LocalDate {
        runCatching { LocalDate.from(HijrahDate.of(year, month, day)) }
            .getOrNull()
            ?.let { return it }
        return jdnToGregorian(tabularToJdn(year, month, day))
    }

    fun toEpochDay(): Long = toLocalDate().toEpochDay()

    override fun compareTo(other: LunarHijriDate): Int {
        return compareValuesBy(this, other, { it.year }, { it.month }, { it.day })
    }

    companion object {
        private const val ISLAMIC_EPOCH_JDN = 1_948_440L

        private val MONTH_NAMES_TR = listOf(
            "Muharrem",
            "Safer",
            "Rebiülevvel",
            "Rebiülahir",
            "Cemaziyelevvel",
            "Cemaziyelahir",
            "Recep",
            "Şaban",
            "Ramazan",
            "Şevval",
            "Zilkade",
            "Zilhicce",
        )

        private val MONTH_NAMES_SHORT_TR = listOf(
            "Muh",
            "Saf",
            "R.Ev",
            "R.Ah",
            "C.Ev",
            "C.Ah",
            "Rec",
            "Şab",
            "Ram",
            "Şev",
            "Zka",
            "Zhi",
        )

        private val MONTH_NAMES_EN = listOf(
            "Muharram",
            "Safar",
            "Rabi' al-Awwal",
            "Rabi' al-Thani",
            "Jumada al-Ula",
            "Jumada al-Akhirah",
            "Rajab",
            "Sha'ban",
            "Ramadan",
            "Shawwal",
            "Dhu al-Qa'dah",
            "Dhu al-Hijjah",
        )

        private val MONTH_NAMES_SHORT_EN = listOf(
            "Muh",
            "Saf",
            "Rab I",
            "Rab II",
            "Jum I",
            "Jum II",
            "Raj",
            "Sha",
            "Ram",
            "Shw",
            "DhQ",
            "DhH",
        )

        private val MONTH_NAMES_DE = listOf(
            "Muharram",
            "Safar",
            "Rabi' al-awwal",
            "Rabi' ath-thani",
            "Dschumada l-ula",
            "Dschumada th-thaniya",
            "Radschab",
            "Scha'ban",
            "Ramadan",
            "Schauwal",
            "Dhu l-Qa'da",
            "Dhu l-Hiddscha",
        )

        private val MONTH_NAMES_AR = listOf(
            "محرم",
            "صفر",
            "ربيع الأول",
            "ربيع الآخر",
            "جمادى الأولى",
            "جمادى الآخرة",
            "رجب",
            "شعبان",
            "رمضان",
            "شوال",
            "ذو القعدة",
            "ذو الحجة",
        )

        fun fromLocalDate(date: LocalDate): LunarHijriDate {
            runCatching { HijrahDate.from(date) }
                .getOrNull()
                ?.let { hd ->
                    return LunarHijriDate(
                        year = hd.get(ChronoField.YEAR),
                        month = hd.get(ChronoField.MONTH_OF_YEAR),
                        day = hd.get(ChronoField.DAY_OF_MONTH),
                    )
                }
            return jdnToTabular(gregorianToJdn(date))
        }

        fun fromEpochDay(epochDay: Long): LunarHijriDate {
            return fromLocalDate(LocalDate.ofEpochDay(epochDay))
        }

        fun lengthOfMonth(year: Int, month: Int): Int {
            require(month in 1..12) { "Invalid Lunar Hijri month: $month" }
            runCatching { HijrahDate.of(year, month, 1).lengthOfMonth() }
                .getOrNull()
                ?.let { return it }
            return when {
                month == 12 -> if (isTabularLeapYear(year)) 30 else 29
                month % 2 == 1 -> 30
                else -> 29
            }
        }

        fun monthName(month: Int, locale: Locale, short: Boolean = false): String {
            val idx = (month - 1).coerceIn(0, 11)
            return when (locale.language.lowercase(Locale.ROOT)) {
                "tr" -> if (short) MONTH_NAMES_SHORT_TR[idx] else MONTH_NAMES_TR[idx]
                "ar" -> MONTH_NAMES_AR[idx]
                "de" -> if (short) MONTH_NAMES_SHORT_EN[idx] else MONTH_NAMES_DE[idx]
                else -> if (short) MONTH_NAMES_SHORT_EN[idx] else MONTH_NAMES_EN[idx]
            }
        }

        private fun isTabularLeapYear(year: Int): Boolean {
            val mod = Math.floorMod(11 * year + 14, 30)
            return mod < 11
        }

        private fun tabularToJdn(year: Int, month: Int, day: Int): Long {
            val y = year.toLong()
            val m = month.toLong()
            val d = day.toLong()
            val leapDays = Math.floorDiv(3L + 11L * y, 30L)
            return d + kotlin.math.ceil(29.5 * (m - 1)).toLong() + (y - 1L) * 354L + leapDays + ISLAMIC_EPOCH_JDN - 1L
        }

        private fun jdnToTabular(jdn: Long): LunarHijriDate {
            val year = Math.floorDiv(30L * (jdn - ISLAMIC_EPOCH_JDN) + 10_646L, 10_631L).toInt()
            val startOfYear = tabularToJdn(year, 1, 1)
            val month = minOf(12, kotlin.math.ceil((jdn - 29.0 - startOfYear) / 29.5).toInt() + 1).coerceAtLeast(1)
            val day = (jdn - tabularToJdn(year, month, 1) + 1L).toInt()
            return LunarHijriDate(year, month, day)
        }

        private fun gregorianToJdn(date: LocalDate): Long {
            return date.toEpochDay() + 2_440_588L
        }

        private fun jdnToGregorian(jdn: Long): LocalDate {
            return LocalDate.ofEpochDay(jdn - 2_440_588L)
        }
    }
}

data class CalendarMonthKey(
    val year: Int,
    val month: Int,
    val calendarSystem: CalendarSystem,
) {
    fun firstDayOfMonth(): LocalDate {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> LocalDate.of(year, month, 1)
            CalendarSystem.SOLAR_HIJRI -> SolarHijriDate(year, month, 1).toLocalDate()
            CalendarSystem.LUNAR_HIJRI -> LunarHijriDate(year, month, 1).toLocalDate()
        }
    }

    fun lengthOfMonth(): Int {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> YearMonth.of(year, month).lengthOfMonth()
            CalendarSystem.SOLAR_HIJRI -> SolarHijriDate.lengthOfMonth(year, month)
            CalendarSystem.LUNAR_HIJRI -> LunarHijriDate.lengthOfMonth(year, month)
        }
    }

    fun lastDayOfMonth(): LocalDate {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> LocalDate.of(year, month, lengthOfMonth())
            CalendarSystem.SOLAR_HIJRI -> SolarHijriDate(year, month, lengthOfMonth()).toLocalDate()
            CalendarSystem.LUNAR_HIJRI -> LunarHijriDate(year, month, lengthOfMonth()).toLocalDate()
        }
    }

    fun plusMonths(delta: Int): CalendarMonthKey {
        val totalMonths = (year * 12 + (month - 1)) + delta
        val nextYear = Math.floorDiv(totalMonths, 12)
        val nextMonth = Math.floorMod(totalMonths, 12) + 1
        return CalendarMonthKey(nextYear, nextMonth, calendarSystem)
    }

    fun minusMonths(delta: Int): CalendarMonthKey = plusMonths(-delta)

    fun contains(date: LocalDate): Boolean {
        return fromDate(date, calendarSystem) == this
    }

    fun toGregorianYearMonth(): YearMonth {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> YearMonth.of(year, month)
            CalendarSystem.SOLAR_HIJRI,
            CalendarSystem.LUNAR_HIJRI,
            -> YearMonth.from(firstDayOfMonth())
        }
    }

    companion object {
        fun fromDate(date: LocalDate, calendarSystem: CalendarSystem): CalendarMonthKey {
            return when (calendarSystem) {
                CalendarSystem.GREGORIAN -> CalendarMonthKey(date.year, date.monthValue, calendarSystem)
                CalendarSystem.SOLAR_HIJRI -> {
                    val sh = SolarHijriDate.fromLocalDate(date)
                    CalendarMonthKey(sh.year, sh.month, calendarSystem)
                }
                CalendarSystem.LUNAR_HIJRI -> {
                    val lh = LunarHijriDate.fromLocalDate(date)
                    CalendarMonthKey(lh.year, lh.month, calendarSystem)
                }
            }
        }

        fun fromYearMonth(yearMonth: YearMonth, calendarSystem: CalendarSystem): CalendarMonthKey {
            return fromDate(yearMonth.atDay(1), calendarSystem)
        }
    }
}

object MeworiDateFormatter {

    fun dayOfMonth(date: LocalDate, calendarSystem: CalendarSystem): Int {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> date.dayOfMonth
            CalendarSystem.SOLAR_HIJRI -> SolarHijriDate.fromLocalDate(date).day
            CalendarSystem.LUNAR_HIJRI -> LunarHijriDate.fromLocalDate(date).day
        }
    }

    fun formatMonthYear(
        monthKey: CalendarMonthKey,
        locale: Locale,
    ): String {
        return when (monthKey.calendarSystem) {
            CalendarSystem.GREGORIAN -> {
                val ym = YearMonth.of(monthKey.year, monthKey.month)
                val monthName = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
                "$monthName ${ym.year}"
            }
            CalendarSystem.SOLAR_HIJRI -> {
                val monthName = SolarHijriDate.monthName(monthKey.month, locale, short = false)
                "$monthName ${monthKey.year}"
            }
            CalendarSystem.LUNAR_HIJRI -> {
                val monthName = LunarHijriDate.monthName(monthKey.month, locale, short = false)
                "$monthName ${monthKey.year}"
            }
        }
    }

    fun formatMonthYear(
        date: LocalDate,
        calendarSystem: CalendarSystem,
        locale: Locale,
    ): String = formatMonthYear(CalendarMonthKey.fromDate(date, calendarSystem), locale)

    fun formatFullDate(
        date: LocalDate,
        calendarSystem: CalendarSystem,
        locale: Locale,
    ): String {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
            CalendarSystem.SOLAR_HIJRI -> {
                val sh = SolarHijriDate.fromLocalDate(date)
                "${sh.day} ${SolarHijriDate.monthName(sh.month, locale, short = false)} ${sh.year}"
            }
            CalendarSystem.LUNAR_HIJRI -> {
                val lh = LunarHijriDate.fromLocalDate(date)
                "${lh.day} ${LunarHijriDate.monthName(lh.month, locale, short = false)} ${lh.year}"
            }
        }
    }

    fun formatFullDateWithWeekday(
        date: LocalDate,
        calendarSystem: CalendarSystem,
        locale: Locale,
    ): String {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> date.format(DateTimeFormatter.ofPattern("d MMM yyyy, EEE", locale))
            CalendarSystem.SOLAR_HIJRI -> {
                val sh = SolarHijriDate.fromLocalDate(date)
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                "${sh.day} ${SolarHijriDate.monthName(sh.month, locale, short = false)} ${sh.year}, $weekday"
            }
            CalendarSystem.LUNAR_HIJRI -> {
                val lh = LunarHijriDate.fromLocalDate(date)
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                "${lh.day} ${LunarHijriDate.monthName(lh.month, locale, short = false)} ${lh.year}, $weekday"
            }
        }
    }

    fun formatShortDayMonth(
        date: LocalDate,
        calendarSystem: CalendarSystem,
        locale: Locale,
    ): String {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> date.format(DateTimeFormatter.ofPattern("d MMM", locale))
            CalendarSystem.SOLAR_HIJRI -> {
                val sh = SolarHijriDate.fromLocalDate(date)
                "${sh.day} ${SolarHijriDate.monthName(sh.month, locale, short = false)}"
            }
            CalendarSystem.LUNAR_HIJRI -> {
                val lh = LunarHijriDate.fromLocalDate(date)
                "${lh.day} ${LunarHijriDate.monthName(lh.month, locale, short = false)}"
            }
        }
    }

    fun formatShortDayMonthWeekday(
        date: LocalDate,
        calendarSystem: CalendarSystem,
        locale: Locale,
    ): String {
        return when (calendarSystem) {
            CalendarSystem.GREGORIAN -> date.format(DateTimeFormatter.ofPattern("d MMM, EEE", locale))
            CalendarSystem.SOLAR_HIJRI -> {
                val sh = SolarHijriDate.fromLocalDate(date)
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                "${sh.day} ${SolarHijriDate.monthName(sh.month, locale, short = false)}, $weekday"
            }
            CalendarSystem.LUNAR_HIJRI -> {
                val lh = LunarHijriDate.fromLocalDate(date)
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                "${lh.day} ${LunarHijriDate.monthName(lh.month, locale, short = false)}, $weekday"
            }
        }
    }

    fun formatTime(
        hour: Int,
        minute: Int,
        use24Hour: Boolean = true,
    ): String {
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMinute = minute.coerceIn(0, 59)
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", clampedHour, clampedMinute)
        } else {
            val period = if (clampedHour < 12) "AM" else "PM"
            val hour12 = when (val mod = clampedHour % 12) {
                0 -> 12
                else -> mod
            }
            String.format(Locale.US, "%d:%02d %s", hour12, clampedMinute, period)
        }
    }

    fun formatTime(
        time: LocalTime,
        use24Hour: Boolean = true,
    ): String = formatTime(time.hour, time.minute, use24Hour)

    fun formatDateTime(
        instant: Instant,
        zoneId: ZoneId,
        calendarSystem: CalendarSystem,
        locale: Locale,
        use24Hour: Boolean = true,
    ): String {
        val zoned = instant.atZone(zoneId)
        val timeText = formatTime(zoned.toLocalTime(), use24Hour)
        return "${formatFullDate(zoned.toLocalDate(), calendarSystem, locale)}, $timeText"
    }

    fun formatWeekdayFull(date: LocalDate, locale: Locale): String {
        return date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    fun formatDayNumber(date: LocalDate, calendarSystem: CalendarSystem): String {
        return "%02d".format(dayOfMonth(date, calendarSystem))
    }

    fun formatWeekdayShort(dayOfWeek: DayOfWeek, locale: Locale): String {
        return dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    }
}
