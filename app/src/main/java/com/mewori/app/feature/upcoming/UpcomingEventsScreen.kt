package com.mewori.app.feature.upcoming

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmSoundPickerHelper
import com.mewori.app.core.alarm.AlarmSoundPreviewPlayer
import com.mewori.app.core.permission.AlarmPermissionDialog
import com.mewori.app.core.permission.AlarmPermissionHelper
import com.mewori.app.core.util.CyclePhase
import com.mewori.app.core.util.CycleStatus
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.core.media.PageTurnSoundPlayer
import com.mewori.app.feature.dailypage.components.ReminderColorPickerRow
import com.mewori.app.feature.dailypage.components.SpecialDayRepeatSelector
import com.mewori.app.feature.dailypage.components.repeatDisplayLabel
import com.mewori.app.feature.dailypage.components.specialDayRepeatDisplayLabel
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.components.ConfirmDiscardDraftDialog
import com.mewori.app.ui.components.RepeatingTaskDeleteDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingEventsScreen(
    onBackClick: (() -> Unit)?,
    onOpenDayClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UpcomingEventsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val soundPlayer = remember(context) { PageTurnSoundPlayer.get(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onRefreshToday()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showPeriodDatePicker by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var permissionStatus by remember { mutableStateOf(AlarmPermissionHelper.checkStatus(context)) }
    var pendingDeleteTask by remember { mutableStateOf<Pair<com.mewori.app.domain.model.TaskItem, Long>?>(null) }
    var pendingDeleteEventId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteCycleLogId by remember { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = AlarmSoundPickerHelper.extractRingtoneUri(result.data)
            if (uri != null) {
                val title = AlarmSoundPickerHelper.resolveSoundTitle(context, uri)
                viewModel.onEditorSoundSelected(uri.toString(), title)
            }
        }
    }

    val deviceAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                AlarmSoundPickerHelper.takePersistableReadPermission(context, uri)
                val title = AlarmSoundPickerHelper.resolveSoundTitle(context, uri)
                scope.launch {
                    val importedPath = LocalPhotoStorage.importAlarmSound(context, uri)
                    if (importedPath != null) {
                        viewModel.onEditorSoundImported(importedPath, title)
                    } else {
                        viewModel.onEditorSoundSelected(uri.toString(), title)
                    }
                }
            }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        permissionStatus = AlarmPermissionHelper.checkStatus(context)
        if (permissionStatus.allGranted) showPermissionDialog = false
    }

    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val dateFormatter = remember(currentLocale) {
        DateTimeFormatter.ofPattern("d MMM yyyy, EEE", currentLocale)
    }
    val shortDateFormatter = remember(currentLocale) {
        DateTimeFormatter.ofPattern("d MMM", currentLocale)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.upcoming_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.inkPrimary,
                    )
                },
                navigationIcon = {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(id = R.string.cd_back),
                                tint = colors.inkPrimary,
                            )
                        }
                    }
                },
                actions = {
                    FilledIconButton(
                        onClick = viewModel::onOpenNewEventEditor,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = colors.sakuraDeep,
                            contentColor = colors.paperElevated,
                        ),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(id = R.string.upcoming_add_event),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (uiState.cycleTrackingEnabled) {
                item(key = "cycle_summary") {
                    CycleTrackerCard(
                        lastPeriodStartEpochDay = uiState.lastPeriodStartEpochDay,
                        cycleLengthDays = uiState.cycleLengthDays,
                        periodDurationDays = uiState.periodDurationDays,
                        cycleStatus = uiState.cycleStatus,
                        cycleLogs = uiState.cycleLogs,
                        cycleIntervalsByLogId = uiState.cycleIntervalsByLogId,
                        averageCycleLengthDays = uiState.averageCycleLengthDays,
                        dateFormatter = dateFormatter,
                        shortDateFormatter = shortDateFormatter,
                        onLogToday = { viewModel.onSetLastPeriodStart(uiState.today.toEpochDay()) },
                        onPickDate = { showPeriodDatePicker = true },
                        onCycleLengthChange = viewModel::onSetCycleLength,
                        onPeriodDurationChange = viewModel::onSetPeriodDuration,
                        onUpdateCycleLogDuration = viewModel::onUpdateCycleLogDuration,
                        onDeleteCycleLog = { logId -> pendingDeleteCycleLogId = logId },
                    )
                }
            }

            item(key = "filter_chips") {
                val filterOptions = buildList {
                    add(UpcomingFilter.ALL to R.string.upcoming_filter_all)
                    add(UpcomingFilter.TASKS to R.string.upcoming_filter_tasks)
                    add(UpcomingFilter.REMINDERS to R.string.upcoming_filter_reminders)
                    add(UpcomingFilter.SPECIAL_DAYS to R.string.upcoming_filter_special_days)
                    if (uiState.cycleTrackingEnabled) {
                        add(UpcomingFilter.CYCLE to R.string.upcoming_filter_cycle)
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(filterOptions, key = { it.first.name }) { (filter, labelRes) ->
                        FilterChip(
                            selected = uiState.activeFilter == filter,
                            onClick = { viewModel.onFilterChange(filter) },
                            label = { Text(text = stringResource(id = labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.sakuraSoft,
                                selectedLabelColor = colors.sakuraDeep,
                            ),
                        )
                    }
                }
            }

            if (uiState.timelineItems.isEmpty()) {
                item(key = "empty_upcoming") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = colors.paperSurface,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(id = R.string.upcoming_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = stringResource(id = R.string.upcoming_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.timelineItems,
                    key = { item ->
                        when (item) {
                            is UpcomingTimelineItem.PlannedTask -> "task_${item.task.id}_${item.sortEpochDay}"
                            is UpcomingTimelineItem.PlannedEvent -> "event_${item.specialDay.id}"
                            is UpcomingTimelineItem.PredictedCycle -> "cycle_${item.window.startEpochDay}"
                        }
                    },
                ) { item ->
                    when (item) {
                        is UpcomingTimelineItem.PlannedTask -> {
                            val task = item.task
                            val daysLeft = (item.sortEpochDay - uiState.today.toEpochDay()).coerceAtLeast(0L)
                            val badge = when {
                                daysLeft == 0L -> stringResource(id = R.string.special_day_today)
                                daysLeft == 1L -> stringResource(id = R.string.special_day_tomorrow)
                                else -> pluralStringResource(
                                    R.plurals.special_day_days_left,
                                    daysLeft.toInt(),
                                    daysLeft,
                                )
                            }
                            val nextDateLabel = LocalDate.ofEpochDay(item.sortEpochDay).format(dateFormatter)
                            val repeatDisplay = repeatDisplayLabel(task.repeatRule, task.selectedWeekdays)
                            val typeLabel = if (task.itemType == PlanItemType.REMINDER) {
                                stringResource(id = R.string.plan_type_reminder)
                            } else {
                                stringResource(id = R.string.plan_type_task)
                            }
                            val subtitleParts = buildList {
                                add(nextDateLabel)
                                add(typeLabel)
                                task.formattedAlarmTime?.let { add(it) }
                                if (repeatDisplay.isNotEmpty()) add(repeatDisplay)
                            }.joinToString(" • ")

                            val customAccent = task.colorArgb?.let { Color(it) }
                            val badgeFg = customAccent ?: colors.sakuraDeep
                            val badgeBg = customAccent?.copy(alpha = 0.16f) ?: colors.sakuraSoft
                            val isDone = task.effectiveCheckable && task.isCompleted

                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = colors.paperSurface,
                                border = BorderStroke(
                                    1.dp,
                                    customAccent?.copy(alpha = 0.55f) ?: colors.paperLine,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onOpenEditTaskEditor(task) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (customAccent != null) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(customAccent),
                                        )
                                    }
                                    if (task.effectiveCheckable) {
                                        Checkbox(
                                            checked = isDone,
                                            onCheckedChange = {
                                                if (uiState.pageTurnSoundEnabled && !isDone) {
                                                    soundPlayer.playCheckComplete()
                                                }
                                                viewModel.onTogglePlannedTaskCompleted(task, item.sortEpochDay)
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = badgeFg,
                                                uncheckedColor = colors.inkMuted,
                                                checkmarkColor = colors.paperElevated,
                                            ),
                                            modifier = Modifier.size(28.dp),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(badgeBg),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.NotificationsActive,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                                            ),
                                            color = if (isDone) colors.inkMuted else colors.inkPrimary,
                                        )
                                        Text(
                                            text = subtitleParts,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                        )
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeFg,
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .background(badgeBg)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                    IconButton(
                                        onClick = { pendingDeleteTask = task to item.sortEpochDay },
                                    ) {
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

                        is UpcomingTimelineItem.PlannedEvent -> {
                            val event = item.specialDay
                            val daysLeft = event.daysRemainingFrom(uiState.today)
                            val isOngoingRange = event.isMultiDay && event.occursOn(uiState.today)
                            val badge = when {
                                isOngoingRange -> stringResource(id = R.string.special_day_in_progress)
                                daysLeft == 0L -> stringResource(id = R.string.special_day_today)
                                daysLeft == 1L -> stringResource(id = R.string.special_day_tomorrow)
                                else -> pluralStringResource(
                                    R.plurals.special_day_days_left,
                                    daysLeft.toInt(),
                                    daysLeft,
                                )
                            }
                            val nextDateLabel = if (event.isMultiDay) {
                                "${event.baseDate.format(dateFormatter)} – ${event.effectiveEndDate.format(dateFormatter)}"
                            } else {
                                LocalDate.ofEpochDay(item.sortEpochDay).format(dateFormatter)
                            }
                            val repeatDisplay = specialDayRepeatDisplayLabel(event)
                            val repeatText = if (repeatDisplay.isNotEmpty()) {
                                " • $repeatDisplay"
                            } else {
                                ""
                            }

                            val customAccent = event.colorArgb?.let { Color(it) }
                            val badgeFg = customAccent ?: colors.sakuraDeep
                            val badgeBg = customAccent?.copy(alpha = 0.16f) ?: colors.sakuraSoft

                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = colors.paperSurface,
                                border = BorderStroke(
                                    1.dp,
                                    customAccent?.copy(alpha = 0.55f) ?: colors.paperLine,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.onOpenEditEventEditor(event) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (customAccent != null) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(customAccent),
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = customAccent ?: colors.sparkleGold,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = event.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.inkPrimary,
                                        )
                                        Text(
                                            text = "$nextDateLabel • ${event.categoryLabel}$repeatText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                        )
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeFg,
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .background(badgeBg)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                    IconButton(
                                        onClick = { pendingDeleteEventId = event.id },
                                    ) {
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

                        is UpcomingTimelineItem.PredictedCycle -> {
                            val window = item.window
                            val rawDaysLeft = window.daysRemainingFrom(uiState.today)
                            val isOngoing = rawDaysLeft < 0L
                            val badge = when {
                                isOngoing -> stringResource(id = R.string.cycle_predicted_in_progress)
                                rawDaysLeft == 0L -> stringResource(id = R.string.special_day_today)
                                rawDaysLeft == 1L -> stringResource(id = R.string.special_day_tomorrow)
                                else -> pluralStringResource(
                                    R.plurals.special_day_days_left,
                                    rawDaysLeft.toInt(),
                                    rawDaysLeft,
                                )
                            }
                            val startLabel = LocalDate.ofEpochDay(window.startEpochDay).format(dateFormatter)
                            val subtitleText = if (isOngoing) {
                                "$startLabel – ${LocalDate.ofEpochDay(window.endEpochDay).format(dateFormatter)}"
                            } else {
                                startLabel
                            }

                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = colors.sakuraSoft.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, colors.alarmCoral.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenDayClick(if (isOngoing) uiState.today.toEpochDay() else window.startEpochDay)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = null,
                                        tint = colors.alarmCoral,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(id = R.string.cycle_predicted_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = colors.inkPrimary,
                                        )
                                        Text(
                                            text = subtitleText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkSecondary,
                                        )
                                    }
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.alarmCoral,
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.extraSmall)
                                            .background(colors.paperElevated)
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPeriodDatePicker) {
        val today = uiState.today
        val todayEpoch = today.toEpochDay()
        val todayUtcMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val initialMillis = (uiState.lastPeriodStartEpochDay ?: todayEpoch).coerceAtMost(todayEpoch) * 86_400_000L
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayUtcMillis
                override fun isSelectableYear(year: Int): Boolean = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { showPeriodDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                                .coerceAtMost(todayEpoch)
                            viewModel.onSetLastPeriodStart(picked)
                        }
                        showPeriodDatePicker = false
                    },
                ) {
                    Text(text = stringResource(id = R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showPeriodDatePicker = false }) {
                    Text(text = stringResource(id = R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    PlannedEventEditorDialog(
        state = uiState.editorState,
        epochDay = uiState.editorEpochDay,
        dateFormatter = dateFormatter,
        onEpochDayChange = viewModel::onEditorEpochDayChange,
        onEndEpochDayChange = viewModel::onEditorEndEpochDayChange,
        onKindChange = { kind ->
            viewModel.onEditorKindChange(kind)
            if (kind != PlannedEditorKind.TASK) {
                val status = AlarmPermissionHelper.checkStatus(context)
                permissionStatus = status
                if (!status.allGranted) showPermissionDialog = true
            }
        },
        onTitleChange = viewModel::onEditorTitleChange,
        onNotesChange = viewModel::onEditorNotesChange,
        onCategoryChange = viewModel::onEditorCategoryChange,
        onCheckableChange = viewModel::onEditorCheckableChange,
        onRepeatChange = viewModel::onEditorRepeatChange,
        onToggleRepeatDay = viewModel::onEditorToggleRepeatDay,
        onRemindMeChange = { enabled ->
            viewModel.onEditorRemindMeChange(enabled)
            if (enabled) {
                val status = AlarmPermissionHelper.checkStatus(context)
                permissionStatus = status
                if (!status.allGranted) showPermissionDialog = true
            }
        },
        onDaysBeforeChange = viewModel::onEditorDaysBeforeChange,
        onRemindTimeChange = viewModel::onEditorRemindTimeChange,
        onPickSystemRingtone = {
            ringtonePickerLauncher.launch(
                AlarmSoundPickerHelper.buildRingtonePickerIntent(
                    context = context,
                    currentUriString = uiState.editorState.soundUri,
                ),
            )
        },
        onPickDeviceAudio = {
            deviceAudioPickerLauncher.launch(
                AlarmSoundPickerHelper.buildSafAudioPickerIntent(),
            )
        },
        onResetSound = { viewModel.onEditorSoundSelected(null, null) },
        onColorChange = viewModel::onEditorColorChange,
        onSave = {
            if (uiState.pageTurnSoundEnabled && uiState.editorState.title.isNotBlank()) {
                soundPlayer.playCheckComplete()
            }
            viewModel.onSaveEvent()
        },
        onDismiss = viewModel::onDismissEditor,
    )

    pendingDeleteTask?.let { (task, occurrenceEpochDay) ->
        if (task.isRepeating) {
            RepeatingTaskDeleteDialog(
                onDeleteOnlyThis = {
                    viewModel.onDeleteRepeatingTaskOccurrence(task.id, occurrenceEpochDay)
                    pendingDeleteTask = null
                },
                onDeleteThisAndFuture = {
                    viewModel.onDeleteRepeatingTaskFromDay(task.id, occurrenceEpochDay)
                    pendingDeleteTask = null
                },
                onDeleteEntireSeries = {
                    viewModel.onDeleteTask(task.id)
                    pendingDeleteTask = null
                },
                onDismiss = { pendingDeleteTask = null },
            )
        } else {
            ConfirmDeleteDialog(
                message = stringResource(id = R.string.confirm_delete_task_message),
                onConfirm = {
                    viewModel.onDeleteTask(task.id)
                    pendingDeleteTask = null
                },
                onDismiss = { pendingDeleteTask = null },
            )
        }
    }

    pendingDeleteEventId?.let { eventId ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_special_day_message),
            onConfirm = {
                viewModel.onDeleteEvent(eventId)
                pendingDeleteEventId = null
            },
            onDismiss = { pendingDeleteEventId = null },
        )
    }

    pendingDeleteCycleLogId?.let { logId ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_cycle_log_message),
            onConfirm = {
                viewModel.onDeleteCycleLog(logId)
                pendingDeleteCycleLogId = null
            },
            onDismiss = { pendingDeleteCycleLogId = null },
        )
    }

    if (showPermissionDialog) {
        AlarmPermissionDialog(
            status = permissionStatus,
            onRequestNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenExactAlarmSettings = {
                AlarmPermissionHelper.openExactAlarmSettings(context)
            },
            onOpenFullScreenSettings = {
                AlarmPermissionHelper.openFullScreenIntentSettings(context)
            },
            onDismiss = {
                permissionStatus = AlarmPermissionHelper.checkStatus(context)
                showPermissionDialog = false
            },
        )
    }
}

@Composable
private fun CycleTrackerCard(
    lastPeriodStartEpochDay: Long?,
    cycleLengthDays: Int,
    periodDurationDays: Int,
    cycleStatus: CycleStatus?,
    cycleLogs: List<CycleLog>,
    cycleIntervalsByLogId: Map<Long, Int>,
    averageCycleLengthDays: Int?,
    dateFormatter: DateTimeFormatter,
    shortDateFormatter: DateTimeFormatter,
    onLogToday: () -> Unit,
    onPickDate: () -> Unit,
    onCycleLengthChange: (Int) -> Unit,
    onPeriodDurationChange: (Int) -> Unit,
    onUpdateCycleLogDuration: (Long, Int) -> Unit,
    onDeleteCycleLog: (Long) -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    var editingLog by remember { mutableStateOf<CycleLog?>(null) }
    var editingDuration by remember { mutableStateOf(5) }
    val lastDateLabel = lastPeriodStartEpochDay?.let {
        LocalDate.ofEpochDay(it).format(dateFormatter)
    } ?: stringResource(id = R.string.cycle_not_set)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.alarmCoral.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FavoriteBorder,
                        contentDescription = null,
                        tint = colors.alarmCoral,
                    )
                    Text(
                        text = stringResource(id = R.string.cycle_card_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary,
                    )
                }

                if (cycleStatus != null) {
                    val phaseLabel = when (cycleStatus.phase) {
                        CyclePhase.MENSTRUAL -> stringResource(id = R.string.cycle_phase_menstrual)
                        CyclePhase.FOLLICULAR -> stringResource(id = R.string.cycle_phase_follicular)
                        CyclePhase.FERTILE -> stringResource(id = R.string.cycle_phase_fertile)
                        CyclePhase.LUTEAL -> stringResource(id = R.string.cycle_phase_luteal)
                        CyclePhase.LATE -> stringResource(id = R.string.cycle_phase_late)
                    }
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.alarmCoral,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.sakuraSoft)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (cycleStatus != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.paperElevated,
                    border = BorderStroke(1.dp, colors.paperLine),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            val headline = when {
                                cycleStatus.lateDays > 0L -> pluralStringResource(
                                    R.plurals.cycle_late_days_headline,
                                    cycleStatus.lateDays.toInt(),
                                    cycleStatus.lateDays,
                                )
                                cycleStatus.daysUntilNextPeriod == 0L -> stringResource(
                                    id = R.string.cycle_expected_today_headline,
                                )
                                else -> pluralStringResource(
                                    R.plurals.cycle_days_until_next_headline,
                                    cycleStatus.daysUntilNextPeriod.toInt(),
                                    cycleStatus.daysUntilNextPeriod,
                                )
                            }
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = colors.inkPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    id = R.string.cycle_day_progress_short,
                                    cycleStatus.cycleDay,
                                    cycleStatus.cycleLengthDays,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.sakuraDeep,
                            )
                        }

                        LinearProgressIndicator(
                            progress = { cycleStatus.progressFraction },
                            color = colors.alarmCoral,
                            trackColor = colors.sakuraSoft,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp)),
                        )

                        val ovulationLabel = LocalDate.ofEpochDay(cycleStatus.estimatedOvulationEpochDay)
                            .format(shortDateFormatter)
                        Text(
                            text = stringResource(id = R.string.cycle_ovulation_estimate, ovulationLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkSecondary,
                        )
                    }
                }
            }

            Text(
                text = stringResource(id = R.string.cycle_last_start_label, lastDateLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onLogToday,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alarmCoral,
                        contentColor = colors.paperElevated,
                    ),
                ) {
                    Text(
                        text = stringResource(id = R.string.cycle_started_today),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = onPickDate,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, colors.sakuraPink),
                ) {
                    Text(
                        text = stringResource(id = R.string.cycle_pick_date),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.sakuraDeep,
                    )
                }
            }

            HorizontalDivider(color = colors.paperLine)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.cycle_length_label, cycleLengthDays, cycleLengthDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onCycleLengthChange(cycleLengthDays - 1) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(id = R.string.cd_decrease),
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { onCycleLengthChange(cycleLengthDays + 1) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(id = R.string.cd_increase),
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pluralStringResource(R.plurals.cycle_duration_label, periodDurationDays, periodDurationDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onPeriodDurationChange(periodDurationDays - 1) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = stringResource(id = R.string.cd_decrease),
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = { onPeriodDurationChange(periodDurationDays + 1) },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(id = R.string.cd_increase),
                            tint = colors.inkPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (averageCycleLengthDays != null) {
                Text(
                    text = pluralStringResource(
                        R.plurals.cycle_average_summary,
                        averageCycleLengthDays,
                        averageCycleLengthDays,
                        cycleLogs.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.sakuraDeep,
                )
            }

            if (cycleLogs.isNotEmpty()) {
                HorizontalDivider(color = colors.paperLine)
                Text(
                    text = stringResource(id = R.string.cycle_history_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cycleLogs.take(6).forEach { log ->
                        val startLabel = LocalDate.ofEpochDay(log.startEpochDay).format(dateFormatter)
                        val durationText = pluralStringResource(
                            R.plurals.cycle_log_duration_days,
                            log.durationDays,
                            log.durationDays,
                        )
                        val intervalDays = cycleIntervalsByLogId[log.id]
                        val metaText = if (intervalDays != null) {
                            "$durationText • " + stringResource(
                                id = R.string.cycle_log_interval_short,
                                intervalDays,
                            )
                        } else {
                            durationText
                        }

                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = colors.paperElevated,
                            border = BorderStroke(1.dp, colors.paperLine),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    editingLog = log
                                    editingDuration = log.durationDays
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = startLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.inkPrimary,
                                    )
                                    Text(
                                        text = metaText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkSecondary,
                                    )
                                }
                                IconButton(onClick = { onDeleteCycleLog(log.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(id = R.string.cd_delete_cycle_log),
                                        tint = colors.inkMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = stringResource(id = R.string.cycle_estimate_disclaimer),
                style = MaterialTheme.typography.labelSmall,
                color = colors.inkMuted,
            )
        }
    }

    editingLog?.let { targetLog ->
        AlertDialog(
            onDismissRequest = { editingLog = null },
            containerColor = colors.paperSurface,
            title = {
                Text(
                    text = stringResource(id = R.string.cycle_log_edit_duration_title),
                    color = colors.inkPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = LocalDate.ofEpochDay(targetLog.startEpochDay).format(dateFormatter),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.cycle_log_duration_days,
                                editingDuration,
                                editingDuration,
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { editingDuration = (editingDuration - 1).coerceIn(2, 10) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = stringResource(id = R.string.cd_decrease),
                                    tint = colors.inkPrimary,
                                )
                            }
                            IconButton(
                                onClick = { editingDuration = (editingDuration + 1).coerceIn(2, 10) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(id = R.string.cd_increase),
                                    tint = colors.inkPrimary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCycleLogDuration(targetLog.id, editingDuration)
                        editingLog = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alarmCoral,
                        contentColor = colors.paperElevated,
                    ),
                ) {
                    Text(text = stringResource(id = R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingLog = null }) {
                    Text(
                        text = stringResource(id = R.string.action_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PlannedEventEditorDialog(
    state: UnifiedPlannedEditorState,
    epochDay: Long,
    dateFormatter: DateTimeFormatter,
    onEpochDayChange: (Long) -> Unit,
    onEndEpochDayChange: (Long?) -> Unit,
    onKindChange: (PlannedEditorKind) -> Unit,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onCheckableChange: (Boolean) -> Unit,
    onRepeatChange: (SpecialDayRepeat) -> Unit,
    onToggleRepeatDay: (Int) -> Unit,
    onRemindMeChange: (Boolean) -> Unit,
    onDaysBeforeChange: (Int) -> Unit,
    onRemindTimeChange: (Int, Int) -> Unit,
    onPickSystemRingtone: () -> Unit,
    onPickDeviceAudio: () -> Unit,
    onResetSound: () -> Unit,
    onColorChange: (Long?) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.isVisible) return

    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val initialTitle = remember(state.editingId, state.isVisible) { state.title }
    val initialNotes = remember(state.editingId, state.isVisible) { state.notes }
    val hasUnsavedText = state.title != initialTitle || state.notes != initialNotes
    var showDiscardConfirm by remember(state.editingId, state.isVisible) { mutableStateOf(false) }
    val soundPreviewPlayer = remember(context) { AlarmSoundPreviewPlayer(context) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    val dayOptions = listOf(0, 1, 3, 5, 7)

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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isVisible, state.remindMe, state.soundUri) {
        if (isPreviewPlaying) {
            soundPreviewPlayer.stop()
            isPreviewPlaying = false
        }
    }

    val requestDismiss = {
        if (hasUnsavedText) {
            showDiscardConfirm = true
        } else {
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = requestDismiss,
        containerColor = colors.paperSurface,
        shape = MaterialTheme.shapes.large,
        title = {
            val titleRes = if (state.editingId == null) {
                R.string.upcoming_add_event
            } else {
                when (state.kind) {
                    PlannedEditorKind.TASK -> R.string.task_editor_edit_title
                    PlannedEditorKind.REMINDER -> R.string.reminder_editor_edit_title
                    PlannedEditorKind.SPECIAL_DAY -> R.string.upcoming_edit_event
                }
            }
            Text(
                text = stringResource(id = titleRes),
                style = MaterialTheme.typography.titleLarge,
                color = colors.inkPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.editingId == null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val kinds = listOf(
                            Triple(PlannedEditorKind.TASK, R.string.plan_type_task, Icons.Outlined.CheckBox),
                            Triple(PlannedEditorKind.REMINDER, R.string.plan_type_reminder, Icons.Outlined.NotificationsActive),
                            Triple(PlannedEditorKind.SPECIAL_DAY, R.string.plan_type_special_day, Icons.Rounded.Star),
                        )
                        kinds.forEach { (kind, labelRes, icon) ->
                            FilterChip(
                                selected = state.kind == kind,
                                onClick = { onKindChange(kind) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = { Text(text = stringResource(id = labelRes)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.sakuraSoft,
                                    selectedLabelColor = colors.sakuraDeep,
                                    selectedLeadingIconColor = colors.sakuraDeep,
                                ),
                            )
                        }
                    }
                }

                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, colors.sakuraPink),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = null,
                            tint = colors.sakuraDeep,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = LocalDate.ofEpochDay(epochDay).format(dateFormatter),
                            color = colors.inkPrimary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }

                    if (state.kind == PlannedEditorKind.SPECIAL_DAY) {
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
                                val endText = state.endEpochDay?.takeIf { it > epochDay }?.let {
                                    LocalDate.ofEpochDay(it).format(dateFormatter)
                                } ?: stringResource(id = R.string.special_day_end_date_label)
                                Text(
                                    text = endText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.inkPrimary,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            if (state.endEpochDay != null && state.endEpochDay > epochDay) {
                                TextButton(onClick = { onEndEpochDayChange(null) }) {
                                    Text(
                                        text = stringResource(id = R.string.special_day_clear_end_date),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkMuted,
                                    )
                                }
                            }
                        }
                    }

                OutlinedTextField(
                    value = state.title,
                    onValueChange = onTitleChange,
                    label = { Text(text = stringResource(id = R.string.special_day_title_label)) },
                    placeholder = {
                        Text(
                            text = stringResource(
                                id = when (state.kind) {
                                    PlannedEditorKind.TASK -> R.string.task_editor_title_hint
                                    PlannedEditorKind.REMINDER -> R.string.reminder_title_hint
                                    PlannedEditorKind.SPECIAL_DAY -> R.string.special_day_title_hint
                                },
                            ),
                        )
                    },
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

                if (state.kind == PlannedEditorKind.SPECIAL_DAY) {
                    OutlinedTextField(
                        value = state.categoryLabel,
                        onValueChange = onCategoryChange,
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
                } else {
                    OutlinedTextField(
                        value = state.notes,
                        onValueChange = onNotesChange,
                        label = { Text(text = stringResource(id = R.string.task_editor_notes_label)) },
                        placeholder = { Text(text = stringResource(id = R.string.task_editor_notes_hint)) },
                        minLines = 2,
                        maxLines = 3,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.sakuraDeep,
                            unfocusedBorderColor = colors.paperLine,
                            focusedContainerColor = colors.paperElevated,
                            unfocusedContainerColor = colors.paperElevated,
                        ),
                    )
                }

                if (state.kind == PlannedEditorKind.REMINDER) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colors.paperElevated,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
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
                        text = stringResource(
                            id = if (state.kind == PlannedEditorKind.SPECIAL_DAY) {
                                R.string.special_day_remind_me_label
                            } else {
                                R.string.task_editor_alarm_toggle
                            },
                        ),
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
                    if (state.kind == PlannedEditorKind.SPECIAL_DAY) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            dayOptions.forEach { days ->
                                val label = if (days == 0) {
                                    stringResource(id = R.string.special_day_same_day_only)
                                } else {
                                    pluralStringResource(id = R.plurals.special_day_days_option, count = days, days)
                                }
                                FilterChip(
                                    selected = state.remindDaysBefore == days,
                                    onClick = { onDaysBeforeChange(days) },
                                    label = { Text(text = label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.sakuraSoft,
                                        selectedLabelColor = colors.sakuraDeep,
                                    ),
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, colors.sakuraPink),
                    ) {
                        Text(
                            text = String.format(
                                androidx.compose.ui.text.intl.Locale.current.platformLocale,
                                "%02d:%02d",
                                state.remindHour,
                                state.remindMinute,
                            ),
                            color = colors.sakuraDeep,
                        )
                    }

                    if (state.kind != PlannedEditorKind.SPECIAL_DAY) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(id = R.string.task_editor_pick_ringtone),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(id = R.string.task_editor_pick_song),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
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
                Text(text = stringResource(id = R.string.action_cancel), color = colors.inkSecondary)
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

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = epochDay * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                            onEpochDayChange(picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(text = stringResource(id = R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(text = stringResource(id = R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndDatePicker) {
        val minEndMillis = epochDay * 86_400_000L
        val initialMillis = (state.endEpochDay?.coerceAtLeast(epochDay) ?: epochDay) * 86_400_000L
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= minEndMillis
            },
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                            onEndEpochDayChange(if (picked > epochDay) picked else null)
                        }
                        showEndDatePicker = false
                    },
                ) {
                    Text(text = stringResource(id = R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(text = stringResource(id = R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = state.remindHour,
            initialMinute = state.remindMinute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = colors.paperSurface,
            title = { Text(text = stringResource(id = R.string.task_editor_pick_time_title)) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemindTimeChange(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(text = stringResource(id = R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(text = stringResource(id = R.string.action_cancel))
                }
            },
        )
    }
}
