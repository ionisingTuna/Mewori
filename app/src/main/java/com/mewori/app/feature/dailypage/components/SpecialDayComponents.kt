package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.feature.dailypage.SpecialDayEditorState
import com.mewori.app.ui.components.ConfirmDiscardDraftDialog
import com.mewori.app.ui.components.MeworiDatePickerDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun specialDayRepeatDisplayLabel(specialDay: SpecialDay): String {
    return repeatDisplayLabel(specialDay.repeatRule, specialDay.selectedWeekdays)
}

@Composable
fun repeatDisplayLabel(
    repeatRule: SpecialDayRepeat,
    selectedWeekdays: List<DayOfWeek>,
): String {
    if (repeatRule == SpecialDayRepeat.NONE) return ""
    val base = stringResource(id = repeatRule.labelRes)
    if (repeatRule != SpecialDayRepeat.WEEKLY) return base
    if (selectedWeekdays.isEmpty()) return base
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val daysText = if (selectedWeekdays.size == 1) {
        selectedWeekdays.first().getDisplayName(TextStyle.FULL, locale)
    } else {
        selectedWeekdays.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }
    return "$base ($daysText)"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialDayRepeatSelector(
    repeatRule: SpecialDayRepeat,
    repeatDaysMask: Int,
    onRepeatChange: (SpecialDayRepeat) -> Unit,
    onToggleRepeatDay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val locale = androidx.compose.ui.text.intl.Locale.current.platformLocale

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(id = R.string.special_day_repeat_label),
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SpecialDayRepeat.entries.forEach { repeat ->
                FilterChip(
                    selected = repeatRule == repeat,
                    onClick = { onRepeatChange(repeat) },
                    label = { Text(text = stringResource(id = repeat.labelRes)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.sakuraSoft,
                        selectedLabelColor = colors.sakuraDeep,
                    ),
                )
            }
        }

        if (repeatRule == SpecialDayRepeat.WEEKLY) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(id = R.string.special_day_select_weekdays_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkMuted,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DayOfWeek.entries.forEach { day ->
                        val bit = SpecialDay.bitFor(day)
                        val selected = (repeatDaysMask and bit) != 0
                        val shortLabel = remember(day, locale) {
                            day.getDisplayName(TextStyle.SHORT, locale).take(2)
                        }
                        val fullDayName = remember(day, locale) {
                            day.getDisplayName(TextStyle.FULL, locale)
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colors.sakuraDeep else colors.paperElevated,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.sakuraDeep else colors.paperLine,
                                    shape = CircleShape,
                                )
                                .semantics {
                                    contentDescription = fullDayName
                                    this.selected = selected
                                    role = Role.Checkbox
                                }
                                .clickable { onToggleRepeatDay(bit) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) colors.paperElevated else colors.inkSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpecialDayCountdownCard(
    specialDay: SpecialDay,
    today: LocalDate,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val customAccent = specialDay.colorArgb?.let { Color(it) }
    val cardAccent = customAccent ?: colors.sakuraDeep
    val cardBg = customAccent?.copy(alpha = 0.14f) ?: colors.sakuraSoft.copy(alpha = 0.72f)
    val cardBorder = customAccent?.copy(alpha = 0.55f) ?: colors.sakuraPink
    val daysRemaining = specialDay.daysRemainingFrom(today)
    val isOngoingRange = specialDay.isMultiDay && specialDay.occursOn(today)
    val countdownLabel = when {
        isOngoingRange -> stringResource(id = R.string.special_day_in_progress)
        daysRemaining == 0L -> stringResource(id = R.string.special_day_today)
        daysRemaining == 1L -> stringResource(id = R.string.special_day_tomorrow)
        daysRemaining > 1L -> pluralStringResource(
            R.plurals.special_day_days_left,
            daysRemaining.toInt(),
            daysRemaining,
        )
        else -> stringResource(id = R.string.special_day_passed)
    }

    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current
    val rangeSuffix = if (specialDay.isMultiDay) {
        val startStr = MeworiDateFormatter.formatShortDayMonth(specialDay.baseDate, calendarSystem, currentLocale)
        val endStr = MeworiDateFormatter.formatShortDayMonth(specialDay.effectiveEndDate, calendarSystem, currentLocale)
        " • $startStr – $endStr"
    } else {
        ""
    }
    val repeatDisplay = specialDayRepeatDisplayLabel(specialDay)
    val repeatSuffix = buildString {
        append(rangeSuffix)
        if (repeatDisplay.isNotEmpty()) {
            append(" • ")
            append(repeatDisplay)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEditClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = customAccent ?: colors.sparkleGold,
                modifier = Modifier.size(24.dp),
            )

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = specialDay.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                    )
                    Text(
                        text = countdownLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = cardAccent,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(colors.paperElevated)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (specialDay.remindMe) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = cardAccent,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    val use24HourTime = LocalUse24HourTime.current
                    val reminderInfo = if (specialDay.remindMe) {
                        val formattedRemindTime = MeworiDateFormatter.formatTime(
                            hour = specialDay.remindHour,
                            minute = specialDay.remindMinute,
                            use24Hour = use24HourTime,
                        )
                        if (specialDay.remindDaysBefore == 0) {
                            " • " + stringResource(
                                id = R.string.special_day_remind_same_day,
                                formattedRemindTime,
                            )
                        } else {
                            " • " + pluralStringResource(
                                R.plurals.special_day_remind_days_before,
                                specialDay.remindDaysBefore,
                                specialDay.remindDaysBefore,
                                formattedRemindTime,
                            )
                        }
                    } else {
                        ""
                    }
                    Text(
                        text = "${specialDay.categoryLabel}$repeatSuffix$reminderInfo",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                    )
                }
            }

            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(id = R.string.action_delete),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SpecialDayEditorDialog(
    state: SpecialDayEditorState,
    onTitleChange: (String) -> Unit,
    onCategoryLabelChange: (String) -> Unit,
    onRepeatChange: (SpecialDayRepeat) -> Unit,
    onToggleRepeatDay: (Int) -> Unit,
    onRemindMeChange: (Boolean) -> Unit,
    onDaysBeforeChange: (Int) -> Unit,
    onRemindTimeChange: (Int, Int) -> Unit,
    onColorChange: (Long?) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    startEpochDay: Long = LocalDate.now().toEpochDay(),
    onEndEpochDayChange: (Long?) -> Unit = {},
) {
    if (!state.isVisible) return

    val colors = MeworiThemeTokens.colors
    val dayOptions = listOf(0, 1, 3, 5, 7)
    var showTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    val initialTitle = remember(state.editingId, state.isVisible) { state.title }
    val initialCategory = remember(state.editingId, state.isVisible) { state.categoryLabel }
    val hasUnsavedText = state.title != initialTitle || state.categoryLabel != initialCategory
    var showDiscardConfirm by remember(state.editingId, state.isVisible) { mutableStateOf(false) }
    val requestDismiss = {
        if (hasUnsavedText) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current
    val use24HourTime = LocalUse24HourTime.current

    AlertDialog(
        onDismissRequest = requestDismiss,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = stringResource(id = R.string.special_day_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    label = { Text(text = stringResource(id = R.string.special_day_title_label)) },
                    placeholder = { Text(text = stringResource(id = R.string.special_day_title_hint)) },
                    isError = state.titleError,
                    supportingText = if (state.titleError) {
                        { Text(text = stringResource(id = R.string.special_day_title_error)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.sakuraDeep,
                        unfocusedBorderColor = colors.paperLine,
                        focusedContainerColor = colors.paperElevated,
                        unfocusedContainerColor = colors.paperElevated,
                    ),
                )

                OutlinedTextField(
                    value = state.categoryLabel,
                    onValueChange = onCategoryLabelChange,
                    label = { Text(text = stringResource(id = R.string.special_day_category_label)) },
                    placeholder = { Text(text = stringResource(id = R.string.special_day_category_hint)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.sakuraDeep,
                        unfocusedBorderColor = colors.paperLine,
                        focusedContainerColor = colors.paperElevated,
                        unfocusedContainerColor = colors.paperElevated,
                    ),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showEndDatePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = colors.sakuraDeep,
                            modifier = Modifier.size(16.dp),
                        )
                        val endLabel = state.endEpochDay?.takeIf { it > startEpochDay }?.let {
                            MeworiDateFormatter.formatFullDate(LocalDate.ofEpochDay(it), calendarSystem, currentLocale)
                        } ?: stringResource(id = R.string.special_day_end_date_label)
                        Text(
                            text = endLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                    if (state.endEpochDay != null && state.endEpochDay > startEpochDay) {
                        TextButton(onClick = { onEndEpochDayChange(null) }) {
                            Text(
                                text = stringResource(id = R.string.special_day_clear_end_date),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                            )
                        }
                    }
                }

                ReminderColorPickerRow(
                    selectedColorArgb = state.colorArgb,
                    onColorSelected = onColorChange,
                    modifier = Modifier.fillMaxWidth(),
                )

                SpecialDayRepeatSelector(
                    repeatRule = state.repeatRule,
                    repeatDaysMask = state.repeatDaysMask,
                    onRepeatChange = onRepeatChange,
                    onToggleRepeatDay = onToggleRepeatDay,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(id = R.string.special_day_remind_me_label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkPrimary,
                    )
                    Switch(
                        checked = state.remindMe,
                        onCheckedChange = onRemindMeChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.paperElevated,
                            checkedTrackColor = colors.sakuraDeep,
                        ),
                    )
                }

                if (state.remindMe) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colors.sakuraSoft,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimePicker = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(id = R.string.task_editor_alarm_time_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = MeworiDateFormatter.formatTime(
                                    hour = state.remindHour,
                                    minute = state.remindMinute,
                                    use24Hour = use24HourTime,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.sakuraDeep,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(id = R.string.special_day_days_before_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            dayOptions.forEach { days ->
                                FilterChip(
                                    selected = state.remindDaysBefore == days,
                                    onClick = { onDaysBeforeChange(days) },
                                    label = {
                                        Text(
                                            text = if (days == 0) {
                                                stringResource(id = R.string.special_day_same_day_only)
                                            } else {
                                                pluralStringResource(
                                                    id = R.plurals.special_day_days_option,
                                                    count = days,
                                                    days,
                                                )
                                            },
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.sakuraSoft,
                                        selectedLabelColor = colors.sakuraDeep,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.sakuraDeep,
                    contentColor = colors.paperElevated,
                ),
            ) {
                Text(text = stringResource(id = R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = requestDismiss) {
                Text(
                    text = stringResource(id = R.string.action_cancel),
                    color = colors.inkSecondary,
                )
            }
        },
    )

    if (showDiscardConfirm) {
        ConfirmDiscardDraftDialog(
            onDiscard = {
                showDiscardConfirm = false
                onDismiss()
            },
            onKeepEditing = { showDiscardConfirm = false },
        )
    }

    if (showEndDatePicker) {
        val initialEpoch = state.endEpochDay?.coerceAtLeast(startEpochDay) ?: startEpochDay
        MeworiDatePickerDialog(
            initialEpochDay = initialEpoch,
            minEpochDay = startEpochDay,
            onConfirm = { picked ->
                onEndEpochDayChange(if (picked > startEpochDay) picked else null)
                showEndDatePicker = false
            },
            onDismiss = { showEndDatePicker = false },
        )
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = state.remindHour,
            initialMinute = state.remindMinute,
            is24Hour = use24HourTime,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.paperSurface,
            title = {
                Text(
                    text = stringResource(id = R.string.task_editor_pick_time_title),
                    color = colors.inkPrimary,
                )
            },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemindTimeChange(pickerState.hour, pickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(
                        text = stringResource(id = R.string.action_ok),
                        color = colors.sakuraDeep,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(
                        text = stringResource(id = R.string.action_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
        )
    }
}
