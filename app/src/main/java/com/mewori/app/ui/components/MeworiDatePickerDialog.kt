package com.mewori.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.util.CalendarGridBuilder
import com.mewori.app.core.util.CalendarMonthKey
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeworiDatePickerDialog(
    initialEpochDay: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
    minEpochDay: Long? = null,
    maxEpochDay: Long? = null,
    weekStartsOnMonday: Boolean = true,
) {
    val calendarSystem = LocalCalendarSystem.current
    if (calendarSystem == CalendarSystem.GREGORIAN) {
        val minMillis = minEpochDay?.let { it * 86_400_000L }
        val maxMillis = maxEpochDay?.let { it * 86_400_000L }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialEpochDay * 86_400_000L,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    if (minMillis != null && utcTimeMillis < minMillis) return false
                    if (maxMillis != null && utcTimeMillis > maxMillis) return false
                    return true
                }
            },
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            var picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                            if (minEpochDay != null) picked = picked.coerceAtLeast(minEpochDay)
                            if (maxEpochDay != null) picked = picked.coerceAtMost(maxEpochDay)
                            onConfirm(picked)
                        }
                    },
                ) {
                    Text(text = stringResource(id = R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(id = R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
        return
    }

    val colors = MeworiThemeTokens.colors
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val initialClamped = remember(initialEpochDay, minEpochDay, maxEpochDay) {
        var clamped = initialEpochDay
        if (minEpochDay != null) clamped = clamped.coerceAtLeast(minEpochDay)
        if (maxEpochDay != null) clamped = clamped.coerceAtMost(maxEpochDay)
        clamped
    }
    var selectedEpochDay by remember(initialClamped) { mutableLongStateOf(initialClamped) }
    var displayedMonth by remember(initialClamped, calendarSystem) {
        mutableStateOf(
            CalendarMonthKey.fromDate(LocalDate.ofEpochDay(initialClamped), calendarSystem),
        )
    }
    val today = remember { LocalDate.now() }
    val days = remember(displayedMonth, weekStartsOnMonday) {
        CalendarGridBuilder.buildMonthDays(
            monthKey = displayedMonth,
            today = today,
            activeEpochDays = emptySet(),
            weekStartsOnMonday = weekStartsOnMonday,
        )
    }
    val weekdays = remember(weekStartsOnMonday) {
        if (weekStartsOnMonday) {
            listOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
                DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY,
            )
        } else {
            listOf(
                DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY,
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = MeworiDateFormatter.formatFullDate(
                        LocalDate.ofEpochDay(selectedEpochDay),
                        calendarSystem,
                        locale,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.sakuraDeep,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(id = R.string.cd_previous_month),
                            tint = colors.inkPrimary,
                        )
                    }
                    Text(
                        text = MeworiDateFormatter.formatMonthYear(displayedMonth, locale),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                    )
                    IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(id = R.string.cd_next_month),
                            tint = colors.inkPrimary,
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdays.forEach { dow ->
                        Text(
                            text = MeworiDateFormatter.formatWeekdayShort(dow, locale).take(2),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                days.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { cell ->
                            val epoch = cell.date.toEpochDay()
                            val allowed = (minEpochDay == null || epoch >= minEpochDay) &&
                                (maxEpochDay == null || epoch <= maxEpochDay)
                            val isSelected = epoch == selectedEpochDay
                            val dayNum = MeworiDateFormatter.dayOfMonth(cell.date, calendarSystem)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected -> colors.sakuraDeep
                                            cell.isToday -> colors.sakuraSoft
                                            else -> androidx.compose.ui.graphics.Color.Transparent
                                        },
                                    )
                                    .alpha(
                                        when {
                                            !allowed -> 0.28f
                                            !cell.isCurrentMonth -> 0.45f
                                            else -> 1f
                                        },
                                    )
                                    .clickable(enabled = allowed) {
                                        selectedEpochDay = epoch
                                        if (!cell.isCurrentMonth) {
                                            displayedMonth = CalendarMonthKey.fromDate(cell.date, calendarSystem)
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = dayNum.toString(),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isSelected || cell.isToday) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    color = when {
                                        isSelected -> colors.paperElevated
                                        cell.isToday -> colors.sakuraDeep
                                        else -> colors.inkPrimary
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    var picked = selectedEpochDay
                    if (minEpochDay != null) picked = picked.coerceAtLeast(minEpochDay)
                    if (maxEpochDay != null) picked = picked.coerceAtMost(maxEpochDay)
                    onConfirm(picked)
                },
            ) {
                Text(
                    text = stringResource(id = R.string.action_ok),
                    color = colors.sakuraDeep,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(id = R.string.action_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
    )
}
