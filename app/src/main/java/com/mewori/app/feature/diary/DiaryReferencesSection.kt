package com.mewori.app.feature.diary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.ui.components.MeworiDatePickerDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DiaryReferencesSection(
    outgoingReferences: List<ResolvedDiaryReference>,
    incomingReferences: List<ResolvedDiaryReference>,
    onAddReferenceClick: () -> Unit,
    onOpenLinkedDay: (Long) -> Unit,
    onDeleteReference: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(id = R.string.diary_references_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = onAddReferenceClick,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.sakuraPink),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddLink,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = stringResource(id = R.string.diary_references_add),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.sakuraDeep,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }

            if (outgoingReferences.isEmpty() && incomingReferences.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.diary_references_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            } else {
                if (outgoingReferences.isNotEmpty()) {
                    Text(
                        text = stringResource(id = R.string.diary_references_outgoing),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                    outgoingReferences.forEach { ref ->
                        DiaryReferenceCard(
                            reference = ref,
                            dateLabel = MeworiDateFormatter.formatFullDate(
                                LocalDate.ofEpochDay(ref.linkedEpochDay),
                                calendarSystem,
                                currentLocale,
                            ),
                            canDelete = true,
                            onOpen = { onOpenLinkedDay(ref.linkedEpochDay) },
                            onDelete = { onDeleteReference(ref.id) },
                        )
                    }
                }

                if (incomingReferences.isNotEmpty()) {
                    if (outgoingReferences.isNotEmpty()) {
                        HorizontalDivider(color = colors.paperLine)
                    }
                    Text(
                        text = stringResource(id = R.string.diary_references_incoming),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                    incomingReferences.forEach { ref ->
                        DiaryReferenceCard(
                            reference = ref,
                            dateLabel = MeworiDateFormatter.formatFullDate(
                                LocalDate.ofEpochDay(ref.linkedEpochDay),
                                calendarSystem,
                                currentLocale,
                            ),
                            canDelete = false,
                            onOpen = { onOpenLinkedDay(ref.linkedEpochDay) },
                            onDelete = {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryReferenceCard(
    reference: ResolvedDiaryReference,
    dateLabel: String,
    canDelete: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val fallbackTitle = stringResource(id = R.string.diary_untitled)
    val displayTitle = reference.linkedTitle.ifBlank {
        reference.linkedSnippet.ifBlank { fallbackTitle }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.paperElevated,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.sakuraDeep,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.sakuraSoft)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    reference.linkedMood?.let { mood ->
                        Text(
                            text = mood.emoji,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }

                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (reference.note.isNotBlank()) {
                    Text(
                        text = reference.note,
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = colors.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (canDelete) {
                IconButton(
                    onClick = onDelete,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(id = R.string.action_delete),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = colors.sakuraDeep,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiaryReferencePickerDialog(
    currentEpochDay: Long,
    linkableDays: List<LinkableDayItem>,
    alreadyLinkedEpochDays: Set<Long>,
    onConfirm: (targetEpochDay: Long, note: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current
    val dateFormatter = remember(currentLocale) {
        DateTimeFormatter.ofPattern("d MMM yyyy, EEE", currentLocale)
    }
    val fullDateFormatter = remember(currentLocale) {
        DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", currentLocale)
    }
    val dotDateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    val shortDotDateFormatter = remember { DateTimeFormatter.ofPattern("d.M.yyyy") }
    val slashDateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM/yyyy") }

    var searchQuery by remember { mutableStateOf("") }
    var selectedEpochDay by remember { mutableStateOf<Long?>(null) }
    var noteText by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    val availableDays = remember(
        linkableDays,
        alreadyLinkedEpochDays,
        searchQuery,
        dateFormatter,
        fullDateFormatter,
        currentLocale,
    ) {
        val needle = searchQuery.trim().lowercase(currentLocale)
        linkableDays.filter { item ->
            if (item.epochDay in alreadyLinkedEpochDays) return@filter false
            if (needle.isEmpty()) return@filter true
            val localDate = LocalDate.ofEpochDay(item.epochDay)
            val dateCandidates = listOf(
                MeworiDateFormatter.formatFullDateWithWeekday(localDate, calendarSystem, currentLocale),
                MeworiDateFormatter.formatFullDate(localDate, calendarSystem, currentLocale),
                localDate.format(dateFormatter),
                localDate.format(fullDateFormatter),
                localDate.format(dotDateFormatter),
                localDate.format(shortDotDateFormatter),
                localDate.format(slashDateFormatter),
                localDate.toString(),
            )
            item.title.lowercase(currentLocale).contains(needle) ||
                item.snippet.lowercase(currentLocale).contains(needle) ||
                dateCandidates.any { it.lowercase(currentLocale).contains(needle) }
        }
    }

    var submitted by remember(currentEpochDay) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.paperSurface,
        title = {
            Text(
                text = stringResource(id = R.string.diary_references_picker_title),
                color = colors.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(text = stringResource(id = R.string.diary_references_search_hint))
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = colors.sakuraDeep,
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.sakuraPink),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = selectedEpochDay
                            ?.takeIf { picked -> availableDays.none { it.epochDay == picked } }
                            ?.let {
                                MeworiDateFormatter.formatFullDateWithWeekday(
                                    LocalDate.ofEpochDay(it),
                                    calendarSystem,
                                    currentLocale,
                                )
                            }
                            ?: stringResource(id = R.string.diary_references_pick_date),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.sakuraDeep,
                    )
                }

                if (availableDays.isEmpty()) {
                    Text(
                        text = stringResource(id = R.string.diary_references_no_entries),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(
                            items = availableDays,
                            key = { it.epochDay },
                        ) { item ->
                            val isSelected = selectedEpochDay == item.epochDay
                            val dateLabel = MeworiDateFormatter.formatFullDateWithWeekday(
                                LocalDate.ofEpochDay(item.epochDay),
                                calendarSystem,
                                currentLocale,
                            )
                            val fallbackTitle = stringResource(id = R.string.diary_untitled)
                            val previewTitle = item.title.ifBlank {
                                item.snippet.lineSequence().firstOrNull { it.isNotBlank() }?.take(50)
                                    ?: fallbackTitle
                            }
                            val sourceLabel = if (item.hasDiaryEntry) {
                                stringResource(id = R.string.diary_references_source_diary)
                            } else {
                                stringResource(id = R.string.diary_references_source_planner)
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) colors.sakuraSoft else colors.paperElevated,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) colors.sakuraDeep else colors.paperLine,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedEpochDay = item.epochDay },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = dateLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = colors.sakuraDeep,
                                        )
                                        Text(
                                            text = sourceLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.inkMuted,
                                        )
                                        item.mood?.let { mood ->
                                            Text(text = mood.emoji, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text(
                                        text = previewTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    singleLine = false,
                    maxLines = 2,
                    label = {
                        Text(text = stringResource(id = R.string.diary_references_note_hint))
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (submitted) return@Button
                    val target = selectedEpochDay ?: return@Button
                    submitted = true
                    onConfirm(target, noteText)
                },
                enabled = !submitted &&
                    selectedEpochDay != null &&
                    selectedEpochDay != currentEpochDay &&
                    selectedEpochDay !in alreadyLinkedEpochDays,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.sakuraDeep,
                    contentColor = colors.paperElevated,
                ),
            ) {
                Text(text = stringResource(id = R.string.diary_references_link_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(id = R.string.action_cancel), color = colors.inkSecondary)
            }
        },
    )

    if (showDatePicker) {
        MeworiDatePickerDialog(
            initialEpochDay = selectedEpochDay ?: currentEpochDay,
            onConfirm = { pickedDay ->
                if (pickedDay != currentEpochDay && pickedDay !in alreadyLinkedEpochDays) {
                    selectedEpochDay = pickedDay
                }
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}
