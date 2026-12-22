package com.mewori.app.feature.calendar.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.feature.calendar.SelectedDayAgenda
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val AGENDA_WHITESPACE_REGEX = Regex("\\s+")

@Composable
fun CalendarDayAgendaCard(
    selectedEpochDay: Long,
    agenda: SelectedDayAgenda,
    todayEpochDay: Long,
    onToggleTask: (Long, TaskItem) -> Unit,
    onQuickAddTask: (Long, String) -> Unit,
    onOpenDailyPage: (Long) -> Unit,
    onOpenDiaryDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val calendarSystem = LocalCalendarSystem.current
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val selectedDate = remember(selectedEpochDay) { LocalDate.ofEpochDay(selectedEpochDay) }
    val dateHeader = remember(selectedDate, currentLocale, calendarSystem) {
        val dateText = MeworiDateFormatter.formatFullDate(selectedDate, calendarSystem, currentLocale)
        val weekdayText = MeworiDateFormatter.formatWeekdayFull(selectedDate, currentLocale)
        "$dateText • $weekdayText"
    }
    var showQuickAddDialog by rememberSaveable { mutableStateOf(false) }
    val isInitialAgendaLoad = agenda.epochDay == Long.MIN_VALUE
    val isAgendaSynced = agenda.epochDay == selectedEpochDay

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateHeader,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selectedEpochDay == todayEpochDay) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.special_day_today),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.sakuraDeep,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.sakuraSoft)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (isInitialAgendaLoad) {
                Spacer(modifier = Modifier.height(20.dp))
            } else if (agenda.isEmpty) {
                Text(
                    text = stringResource(
                        id = if (agenda.hasOtherPageContent) {
                            R.string.calendar_agenda_has_other_content
                        } else {
                            R.string.calendar_agenda_empty
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            } else {
                if (agenda.tasks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(id = R.string.calendar_agenda_tasks_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                        )
                        agenda.tasks.forEach { task ->
                            AgendaTaskRow(
                                task = task,
                                onToggle = { if (isAgendaSynced) onToggleTask(agenda.epochDay, task) },
                                onOpenDay = { if (isAgendaSynced) onOpenDailyPage(agenda.epochDay) },
                            )
                        }
                    }
                }

                if (agenda.reminders.isNotEmpty() || agenda.events.isNotEmpty()) {
                    if (agenda.tasks.isNotEmpty()) {
                        HorizontalDivider(color = colors.paperLine.copy(alpha = 0.7f))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(id = R.string.calendar_agenda_reminders_events_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                        )
                        agenda.reminders.forEach { reminder ->
                            AgendaReminderRow(
                                reminder = reminder,
                                onToggle = if (reminder.effectiveCheckable) {
                                    { if (isAgendaSynced) onToggleTask(agenda.epochDay, reminder) }
                                } else {
                                    null
                                },
                                onOpenDay = { if (isAgendaSynced) onOpenDailyPage(agenda.epochDay) },
                            )
                        }
                        agenda.events.forEach { event ->
                            AgendaSpecialDayRow(
                                specialDay = event,
                                onOpenDay = { if (isAgendaSynced) onOpenDailyPage(agenda.epochDay) },
                            )
                        }
                    }
                }

                agenda.noteSnippet?.let { note ->
                    AgendaNoteSnippetCard(
                        snippet = note,
                        onClick = { if (isAgendaSynced) onOpenDailyPage(agenda.epochDay) },
                    )
                }

                agenda.diaryEntry?.let { entry ->
                    AgendaDiarySnippetCard(
                        entry = entry,
                        onClick = { if (isAgendaSynced) onOpenDiaryDay(agenda.epochDay) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showQuickAddDialog = true },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.sakuraPink),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(id = R.string.calendar_agenda_add_task),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.sakuraDeep,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Button(
                    onClick = { onOpenDailyPage(selectedEpochDay) },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.sakuraDeep,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1.05f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(id = R.string.calendar_agenda_open_daily_page),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (showQuickAddDialog) {
        QuickAddCalendarTaskDialog(
            dateHeader = dateHeader,
            onDismiss = { showQuickAddDialog = false },
            onConfirm = { title ->
                onQuickAddTask(selectedEpochDay, title)
                showQuickAddDialog = false
            },
        )
    }
}

@Composable
private fun AgendaTaskRow(
    task: TaskItem,
    onToggle: () -> Unit,
    onOpenDay: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val tintColor = task.colorArgb?.let { Color(it) } ?: colors.sakuraDeep
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onOpenDay)
            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .toggleable(
                    value = task.isCompleted,
                    role = Role.Checkbox,
                    onValueChange = { onToggle() },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (task.isCompleted) {
                    Icons.Outlined.CheckBox
                } else {
                    Icons.Outlined.CheckBoxOutlineBlank
                },
                contentDescription = stringResource(id = R.string.cd_toggle_task_done),
                tint = if (task.isCompleted) colors.inkMuted else tintColor,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = task.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
            ),
            color = if (task.isCompleted) colors.inkMuted else colors.inkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        task.formattedAlarmTime(LocalUse24HourTime.current)?.let { time ->
            Text(
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.paperElevated)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun AgendaReminderRow(
    reminder: TaskItem,
    onToggle: (() -> Unit)?,
    onOpenDay: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val tintColor = reminder.colorArgb?.let { Color(it) } ?: colors.sakuraDeep
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.paperElevated)
            .clickable(onClick = onOpenDay)
            .padding(
                start = if (onToggle != null) 2.dp else 10.dp,
                end = 10.dp,
                top = if (onToggle != null) 2.dp else 8.dp,
                bottom = if (onToggle != null) 2.dp else 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onToggle != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .toggleable(
                        value = reminder.isCompleted,
                        role = Role.Checkbox,
                        onValueChange = { onToggle() },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (reminder.isCompleted) {
                        Icons.Outlined.CheckBox
                    } else {
                        Icons.Outlined.CheckBoxOutlineBlank
                    },
                    contentDescription = stringResource(id = R.string.cd_toggle_task_done),
                    tint = if (reminder.isCompleted) colors.inkMuted else tintColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            Icon(
                imageVector = Icons.Outlined.NotificationsActive,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(18.dp),
            )
        }
        reminder.formattedAlarmTime(LocalUse24HourTime.current)?.let { time ->
            Text(
                text = time,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = tintColor,
            )
        }
        Text(
            text = reminder.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                textDecoration = if (reminder.effectiveCheckable && reminder.isCompleted) {
                    TextDecoration.LineThrough
                } else {
                    TextDecoration.None
                },
            ),
            color = if (reminder.effectiveCheckable && reminder.isCompleted) {
                colors.inkMuted
            } else {
                colors.inkPrimary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun AgendaSpecialDayRow(
    specialDay: SpecialDay,
    onOpenDay: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val tintColor = specialDay.colorArgb?.let { Color(it) } ?: colors.sparkleGold
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colors.paperElevated)
            .clickable(onClick = onOpenDay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = tintColor,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = specialDay.title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (specialDay.categoryLabel.isNotBlank()) {
                Text(
                    text = specialDay.categoryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AgendaNoteSnippetCard(
    snippet: String,
    onClick: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.paperElevated,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Notes,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(id = R.string.calendar_agenda_note_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                )
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AgendaDiarySnippetCard(
    entry: DiaryEntry,
    onClick: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val diaryPrefix = stringResource(id = R.string.calendar_agenda_diary_label)
    val headline = if (entry.title.isNotBlank()) {
        "$diaryPrefix: ${entry.title.trim()}"
    } else {
        diaryPrefix
    }
    val snippet = remember(entry.content) {
        entry.content.trim().replace(AGENDA_WHITESPACE_REGEX, " ")
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.paperElevated,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = if (snippet.isEmpty()) Alignment.CenterVertically else Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (entry.mood != null) {
                Text(
                    text = entry.mood.emoji,
                    style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                    contentDescription = null,
                    tint = colors.sakuraDeep,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = headline,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (snippet.isNotEmpty()) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAddCalendarTaskDialog(
    dateHeader: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    var taskTitle by rememberSaveable { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    fun submitIfValid() {
        if (submitted) return
        val trimmed = taskTitle.trim()
        if (trimmed.isNotEmpty()) {
            submitted = true
            onConfirm(trimmed)
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paperSurface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(id = R.string.calendar_quick_add_task_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary,
                )
                Text(
                    text = dateHeader,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                )
            }
        },
        text = {
            OutlinedTextField(
                value = taskTitle,
                onValueChange = { taskTitle = it },
                placeholder = {
                    Text(
                        text = stringResource(id = R.string.calendar_quick_add_task_placeholder),
                        color = colors.inkMuted,
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = { submitIfValid() },
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.sakuraDeep,
                    unfocusedBorderColor = colors.paperLine,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary,
                    cursorColor = colors.sakuraDeep,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        },
        confirmButton = {
            Button(
                onClick = { submitIfValid() },
                enabled = taskTitle.isNotBlank() && !submitted,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.sakuraDeep,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(text = stringResource(id = R.string.calendar_quick_add_task_confirm))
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
