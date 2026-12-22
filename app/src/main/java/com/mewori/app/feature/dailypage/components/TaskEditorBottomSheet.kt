package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.components.ConfirmDiscardDraftDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmSoundPreviewPlayer
import com.mewori.app.core.util.LocalUse24HourTime
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.feature.dailypage.TaskEditorState
import com.mewori.app.ui.theme.MeworiThemeTokens

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorBottomSheet(
    state: TaskEditorState,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onItemTypeChange: (PlanItemType) -> Unit,
    onCheckableChange: (Boolean) -> Unit,
    onRepeatChange: (SpecialDayRepeat) -> Unit,
    onToggleRepeatDay: (Int) -> Unit,
    onAlarmEnabledChange: (Boolean) -> Unit,
    onAlarmTimeChange: (Int, Int) -> Unit,
    onPickSystemRingtone: () -> Unit,
    onPickDeviceAudio: () -> Unit,
    onResetSound: () -> Unit,
    onColorChange: (Long?) -> Unit,
    onSaveClick: () -> Unit,
    onDeleteClick: (() -> Unit)?,
    onDismiss: () -> Unit,
    skipDeleteConfirm: Boolean = false,
) {
    if (!state.isVisible) return

    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val initialTitle = remember(state.editingTaskId, state.isVisible) { state.title }
    val initialNotes = remember(state.editingTaskId, state.isVisible) { state.notes }
    val hasUnsavedText = state.title != initialTitle || state.notes != initialNotes
    val latestHasUnsavedText by rememberUpdatedState(hasUnsavedText)
    var showDiscardConfirm by remember(state.editingTaskId, state.isVisible) { mutableStateOf(false) }
    var showDeleteConfirm by remember(state.editingTaskId, state.isVisible) { mutableStateOf(false) }
    val confirmSheetValueChange = remember(state.editingTaskId, state.isVisible) {
        { targetValue: SheetValue ->
            if (targetValue == SheetValue.Hidden && latestHasUnsavedText) {
                showDiscardConfirm = true
                false
            } else {
                true
            }
        }
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = confirmSheetValueChange,
    )
    var showTimePicker by remember { mutableStateOf(false) }
    val soundPreviewPlayer = remember(context) { AlarmSoundPreviewPlayer(context) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    val requestDismiss = {
        if (hasUnsavedText) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    DisposableEffect(soundPreviewPlayer) {
        onDispose {
            soundPreviewPlayer.stop()
            isPreviewPlaying = false
        }
    }

    DisposableEffect(lifecycleOwner, soundPreviewPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && isPreviewPlaying) {
                soundPreviewPlayer.stop()
                isPreviewPlaying = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.isVisible, state.alarmEnabled, state.soundUri) {
        if (isPreviewPlaying) {
            soundPreviewPlayer.stop()
            isPreviewPlaying = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = requestDismiss,
        sheetState = sheetState,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Text(
                text = stringResource(
                    id = if (state.editingTaskId == null) {
                        if (state.itemType == PlanItemType.REMINDER) {
                            R.string.reminder_editor_new_title
                        } else {
                            R.string.task_editor_new_title
                        }
                    } else {
                        if (state.itemType == PlanItemType.REMINDER) {
                            R.string.reminder_editor_edit_title
                        } else {
                            R.string.task_editor_edit_title
                        }
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = state.itemType == PlanItemType.TASK,
                    onClick = { onItemTypeChange(PlanItemType.TASK) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.CheckBox,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(text = stringResource(id = R.string.plan_type_task)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.sakuraSoft,
                        selectedLabelColor = colors.sakuraDeep,
                        selectedLeadingIconColor = colors.sakuraDeep,
                    ),
                )
                FilterChip(
                    selected = state.itemType == PlanItemType.REMINDER,
                    onClick = { onItemTypeChange(PlanItemType.REMINDER) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(text = stringResource(id = R.string.plan_type_reminder)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.sakuraSoft,
                        selectedLabelColor = colors.sakuraDeep,
                        selectedLeadingIconColor = colors.sakuraDeep,
                    ),
                )
            }

            if (state.itemType == PlanItemType.REMINDER) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.paperElevated,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCheckableChange(!state.isCheckable) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = stringResource(id = R.string.reminder_checkable_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = stringResource(id = R.string.reminder_checkable_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                        Switch(
                            checked = state.isCheckable,
                            onCheckedChange = onCheckableChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.paperElevated,
                                checkedTrackColor = colors.sakuraDeep,
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.title,
                onValueChange = onTitleChange,
                label = {
                    Text(
                        text = stringResource(
                            id = if (state.itemType == PlanItemType.REMINDER) {
                                R.string.plan_type_reminder
                            } else {
                                R.string.task_editor_title_label
                            },
                        ),
                    )
                },
                placeholder = { Text(text = stringResource(id = R.string.task_editor_title_hint)) },
                isError = state.titleError,
                supportingText = if (state.titleError) {
                    { Text(text = stringResource(id = R.string.task_editor_title_error)) }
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
                value = state.notes,
                onValueChange = onNotesChange,
                label = { Text(text = stringResource(id = R.string.task_editor_notes_label)) },
                placeholder = { Text(text = stringResource(id = R.string.task_editor_notes_hint)) },
                minLines = 2,
                maxLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.sakuraDeep,
                    unfocusedBorderColor = colors.paperLine,
                    focusedContainerColor = colors.paperElevated,
                    unfocusedContainerColor = colors.paperElevated,
                ),
            )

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

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = colors.paperElevated,
                border = BorderStroke(1.dp, colors.paperLine),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = colors.sakuraDeep,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(id = R.string.task_editor_alarm_toggle),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.inkPrimary,
                            )
                        }
                        Switch(
                            checked = state.alarmEnabled,
                            onCheckedChange = onAlarmEnabledChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.paperElevated,
                                checkedTrackColor = colors.sakuraDeep,
                            ),
                        )
                    }

                    if (state.alarmEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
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
                                        hour = state.alarmHour,
                                        minute = state.alarmMinute,
                                        use24Hour = LocalUse24HourTime.current,
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.sakuraDeep,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.soundTitle
                                    ?: stringResource(id = R.string.task_editor_sound_default),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    if (isPreviewPlaying) {
                                        soundPreviewPlayer.stop()
                                        isPreviewPlaying = false
                                    } else {
                                        isPreviewPlaying = soundPreviewPlayer.play(state.soundUri) {
                                            isPreviewPlaying = false
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) {
                                        Icons.Outlined.Stop
                                    } else {
                                        Icons.Outlined.PlayArrow
                                    },
                                    contentDescription = stringResource(
                                        id = if (isPreviewPlaying) {
                                            R.string.cd_stop_preview_alarm_sound
                                        } else {
                                            R.string.cd_preview_alarm_sound
                                        },
                                    ),
                                    tint = colors.sakuraDeep,
                                )
                            }
                            if (state.soundUri != null) {
                                TextButton(onClick = onResetSound) {
                                    Text(
                                        text = stringResource(id = R.string.task_editor_sound_reset),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkMuted,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isPreviewPlaying) {
                                        soundPreviewPlayer.stop()
                                        isPreviewPlaying = false
                                    }
                                    onPickSystemRingtone()
                                },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, colors.paperLine),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    tint = colors.sakuraDeep,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.task_editor_pick_ringtone),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkPrimary,
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    if (isPreviewPlaying) {
                                        soundPreviewPlayer.stop()
                                        isPreviewPlaying = false
                                    }
                                    onPickDeviceAudio()
                                },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, colors.paperLine),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LibraryMusic,
                                    contentDescription = null,
                                    tint = colors.sakuraDeep,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(id = R.string.task_editor_pick_song),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkPrimary,
                                )
                            }
                        }
                    }
                }
            }
            }

            HorizontalDivider(color = colors.paperLine)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDeleteClick != null) {
                    TextButton(
                        onClick = {
                            if (skipDeleteConfirm) {
                                onDeleteClick()
                            } else {
                                showDeleteConfirm = true
                            }
                        },
                    ) {
                        Text(
                            text = stringResource(id = R.string.action_delete),
                            color = colors.alarmCoral,
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = requestDismiss,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.paperLine),
                ) {
                    Text(
                        text = stringResource(id = R.string.action_cancel),
                        color = colors.inkSecondary,
                    )
                }
                Button(
                    onClick = onSaveClick,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.sakuraDeep,
                        contentColor = colors.paperElevated,
                    ),
                ) {
                    Text(text = stringResource(id = R.string.action_save))
                }
            }
        }
    }

    if (showDiscardConfirm) {
        ConfirmDiscardDraftDialog(
            onDiscard = {
                showDiscardConfirm = false
                onDismiss()
            },
            onKeepEditing = { showDiscardConfirm = false },
        )
    }

    if (showDeleteConfirm && onDeleteClick != null) {
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_task_message),
            onConfirm = {
                showDeleteConfirm = false
                onDeleteClick()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = state.alarmHour,
            initialMinute = state.alarmMinute,
            is24Hour = LocalUse24HourTime.current,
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
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAlarmTimeChange(timePickerState.hour, timePickerState.minute)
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
