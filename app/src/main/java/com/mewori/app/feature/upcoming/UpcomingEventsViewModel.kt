package com.mewori.app.feature.upcoming

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.core.util.CyclePeriodWindow
import com.mewori.app.core.util.CycleStatus
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.domain.repository.CycleLogRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.feature.widget.MeworiWidgetProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

enum class UpcomingFilter {
    ALL,
    TASKS,
    REMINDERS,
    SPECIAL_DAYS,
    CYCLE,
}

enum class PlannedEditorKind {
    TASK,
    REMINDER,
    SPECIAL_DAY,
}

data class UnifiedPlannedEditorState(
    val isVisible: Boolean = false,
    val editingId: Long? = null,
    val kind: PlannedEditorKind = PlannedEditorKind.TASK,
    val title: String = "",
    val notes: String = "",
    val categoryLabel: String = "",
    val endEpochDay: Long? = null,
    val isCheckable: Boolean = true,
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val remindMe: Boolean = true,
    val remindDaysBefore: Int = 3,
    val remindHour: Int = 9,
    val remindMinute: Int = 0,
    val soundUri: String? = null,
    val soundTitle: String? = null,
    val colorArgb: Long? = null,
    val titleError: Boolean = false,
)

sealed interface UpcomingTimelineItem {
    val sortEpochDay: Long

    data class PlannedTask(
        val task: TaskItem,
        override val sortEpochDay: Long,
    ) : UpcomingTimelineItem

    data class PlannedEvent(
        val specialDay: SpecialDay,
        override val sortEpochDay: Long,
    ) : UpcomingTimelineItem

    data class PredictedCycle(
        val window: CyclePeriodWindow,
        override val sortEpochDay: Long = window.startEpochDay,
    ) : UpcomingTimelineItem
}

data class UpcomingEventsUiState(
    val today: LocalDate = LocalDate.now(),
    val activeFilter: UpcomingFilter = UpcomingFilter.ALL,
    val timelineItems: List<UpcomingTimelineItem> = emptyList(),
    val cycleTrackingEnabled: Boolean = false,
    val lastPeriodStartEpochDay: Long? = null,
    val cycleLengthDays: Int = 28,
    val periodDurationDays: Int = 5,
    val cycleStatus: CycleStatus? = null,
    val cycleLogs: List<CycleLog> = emptyList(),
    val cycleIntervalsByLogId: Map<Long, Int> = emptyMap(),
    val averageCycleLengthDays: Int? = null,
    val editorEpochDay: Long = LocalDate.now().toEpochDay(),
    val editorState: UnifiedPlannedEditorState = UnifiedPlannedEditorState(),
    val pageTurnSoundEnabled: Boolean = true,
)

private data class EditorBundle(
    val activeFilter: UpcomingFilter,
    val editorEpochDay: Long,
    val editorState: UnifiedPlannedEditorState,
)

private data class UpcomingPrefsSlice(
    val cycleTrackingEnabled: Boolean,
    val lastPeriodStartEpochDay: Long?,
    val cycleLengthDays: Int,
    val periodDurationDays: Int,
    val pageTurnSoundEnabled: Boolean,
)

private data class ComputedUpcomingTimeline(
    val allItems: List<UpcomingTimelineItem>,
    val cycleTrackingEnabled: Boolean,
    val lastPeriodStartEpochDay: Long?,
    val cycleLengthDays: Int,
    val periodDurationDays: Int,
    val cycleStatus: CycleStatus?,
    val cycleLogs: List<CycleLog>,
    val cycleIntervalsByLogId: Map<Long, Int>,
    val averageCycleLengthDays: Int?,
    val pageTurnSoundEnabled: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class UpcomingEventsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val specialDayRepository: SpecialDayRepository,
    private val taskRepository: TaskRepository,
    private val cycleLogRepository: CycleLogRepository,
    private val userPreferencesDataStore: UserPreferencesDataStore,
    private val alarmScheduler: AlarmScheduler,
) : ViewModel() {

    private val todayFlow = MutableStateFlow(LocalDate.now())
    private val activeFilterFlow = MutableStateFlow(UpcomingFilter.ALL)
    private val editorEpochDayFlow = MutableStateFlow(LocalDate.now().toEpochDay())
    private val editorStateFlow = MutableStateFlow(UnifiedPlannedEditorState())
    private var isSavingEvent = false
    private val pendingImportedSoundPaths = mutableSetOf<String>()

    private val upcomingPrefsFlow = userPreferencesDataStore.preferencesFlow
        .map { prefs ->
            UpcomingPrefsSlice(
                cycleTrackingEnabled = prefs.cycleTrackingEnabled,
                lastPeriodStartEpochDay = prefs.lastPeriodStartEpochDay,
                cycleLengthDays = prefs.cycleLengthDays,
                periodDurationDays = prefs.periodDurationDays,
                pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
            )
        }
        .distinctUntilChanged()

    val uiState: StateFlow<UpcomingEventsUiState> = todayFlow.flatMapLatest { today ->
        val editorBundleFlow = combine(
            activeFilterFlow,
            editorEpochDayFlow,
            editorStateFlow,
        ) { filter, epochDay, editorState ->
            EditorBundle(filter, epochDay, editorState)
        }

        val computedTimelineFlow = combine(
            specialDayRepository.observeUpcoming(fromEpochDay = today.toEpochDay(), limit = 200),
            taskRepository.observeUpcoming(fromEpochDay = today.toEpochDay(), limit = 200),
            upcomingPrefsFlow,
            cycleLogRepository.observeAllLogs(),
        ) { upcomingEvents, upcomingTasks, prefs, cycleLogs ->
            val eventItems = upcomingEvents.map { event ->
                val nextDate = event.nextOccurrenceOnOrAfter(today) ?: LocalDate.ofEpochDay(event.epochDay)
                UpcomingTimelineItem.PlannedEvent(
                    specialDay = event,
                    sortEpochDay = nextDate.toEpochDay(),
                )
            }

            val taskItems = upcomingTasks.map { (task, nextEpochDay) ->
                UpcomingTimelineItem.PlannedTask(
                    task = task,
                    sortEpochDay = nextEpochDay,
                )
            }

            val effectiveLastStart = CycleCalculator.effectiveLastStartEpochDay(
                logs = cycleLogs,
                fallbackLastStartEpochDay = prefs.lastPeriodStartEpochDay,
            )
            val effectiveDuration = CycleCalculator.effectivePeriodDurationDays(
                logs = cycleLogs,
                fallbackDurationDays = prefs.periodDurationDays,
            )
            val averageCycleLengthDays = CycleCalculator.computeAverageCycleLengthDays(cycleLogs)
            val intervalsByLogId = CycleCalculator.computeCycleIntervalsByLogId(cycleLogs)

            val cycleItems = if (prefs.cycleTrackingEnabled) {
                CycleCalculator.upcomingPredictedWindows(
                    lastStartEpochDay = effectiveLastStart,
                    cycleLengthDays = prefs.cycleLengthDays,
                    periodDurationDays = effectiveDuration,
                    fromDate = today,
                    count = 3,
                ).map { window ->
                    UpcomingTimelineItem.PredictedCycle(
                        window = window,
                        sortEpochDay = maxOf(window.startEpochDay, today.toEpochDay()),
                    )
                }
            } else {
                emptyList()
            }

            val cycleStatus = if (prefs.cycleTrackingEnabled) {
                CycleCalculator.currentStatus(
                    lastStartEpochDay = effectiveLastStart,
                    cycleLengthDays = prefs.cycleLengthDays,
                    periodDurationDays = effectiveDuration,
                    today = today,
                )
            } else {
                null
            }

            val allItems = (taskItems + eventItems + cycleItems).sortedWith(
                compareBy<UpcomingTimelineItem>(
                    { it.sortEpochDay },
                    {
                        when (it) {
                            is UpcomingTimelineItem.PlannedTask ->
                                if (it.task.effectiveCheckable && it.task.isCompleted) 2 else 0
                            is UpcomingTimelineItem.PlannedEvent -> 1
                            is UpcomingTimelineItem.PredictedCycle -> 1
                        }
                    },
                ),
            )

            ComputedUpcomingTimeline(
                allItems = allItems,
                cycleTrackingEnabled = prefs.cycleTrackingEnabled,
                lastPeriodStartEpochDay = effectiveLastStart,
                cycleLengthDays = prefs.cycleLengthDays,
                periodDurationDays = effectiveDuration,
                cycleStatus = cycleStatus,
                cycleLogs = cycleLogs,
                cycleIntervalsByLogId = intervalsByLogId,
                averageCycleLengthDays = averageCycleLengthDays,
                pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
            )
        }.flowOn(Dispatchers.Default)

        combine(computedTimelineFlow, editorBundleFlow) { timeline, editorBundle ->
            val effectiveFilter = if (!timeline.cycleTrackingEnabled && editorBundle.activeFilter == UpcomingFilter.CYCLE) {
                UpcomingFilter.ALL
            } else {
                editorBundle.activeFilter
            }

            val filteredItems = when (effectiveFilter) {
                UpcomingFilter.ALL -> timeline.allItems
                UpcomingFilter.TASKS -> timeline.allItems.filter {
                    it is UpcomingTimelineItem.PlannedTask && it.task.itemType == PlanItemType.TASK
                }
                UpcomingFilter.REMINDERS -> timeline.allItems.filter {
                    it is UpcomingTimelineItem.PlannedTask && it.task.itemType == PlanItemType.REMINDER
                }
                UpcomingFilter.SPECIAL_DAYS -> timeline.allItems.filterIsInstance<UpcomingTimelineItem.PlannedEvent>()
                UpcomingFilter.CYCLE -> timeline.allItems.filterIsInstance<UpcomingTimelineItem.PredictedCycle>()
            }

            UpcomingEventsUiState(
                today = today,
                activeFilter = effectiveFilter,
                timelineItems = filteredItems,
                cycleTrackingEnabled = timeline.cycleTrackingEnabled,
                lastPeriodStartEpochDay = timeline.lastPeriodStartEpochDay,
                cycleLengthDays = timeline.cycleLengthDays,
                periodDurationDays = timeline.periodDurationDays,
                cycleStatus = timeline.cycleStatus,
                cycleLogs = timeline.cycleLogs,
                cycleIntervalsByLogId = timeline.cycleIntervalsByLogId,
                averageCycleLengthDays = timeline.averageCycleLengthDays,
                editorEpochDay = editorBundle.editorEpochDay,
                editorState = editorBundle.editorState,
                pageTurnSoundEnabled = timeline.pageTurnSoundEnabled,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UpcomingEventsUiState(),
    )

    fun onRefreshToday() {
        todayFlow.value = LocalDate.now()
    }

    fun onFilterChange(filter: UpcomingFilter) {
        activeFilterFlow.value = filter
    }

    fun onTogglePlannedTaskCompleted(task: TaskItem, occurrenceEpochDay: Long) {
        if (!task.effectiveCheckable) return
        val newCompleted = !task.isCompleted
        viewModelScope.launch {
            taskRepository.setTaskCompletedForDay(
                taskId = task.id,
                epochDay = occurrenceEpochDay,
                completed = newCompleted,
            )
            if (!task.isRepeating) {
                if (newCompleted) {
                    alarmScheduler.cancelTaskAlarm(task.id)
                } else if (task.alarmEnabled) {
                    alarmScheduler.scheduleTaskAlarm(task.copy(isCompleted = false))
                }
            } else if (task.alarmEnabled && occurrenceEpochDay >= LocalDate.now().toEpochDay()) {
                val fullTask = taskRepository.getTaskById(task.id) ?: task
                val todayEpoch = LocalDate.now().toEpochDay()
                val completedDays = taskRepository.getCompletedEpochDaysFrom(fullTask.id, todayEpoch)
                alarmScheduler.scheduleTaskAlarm(
                    task = fullTask,
                    completedEpochDays = completedDays,
                    cancelExistingSnooze = newCompleted && occurrenceEpochDay == todayEpoch,
                )
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onOpenNewEventEditor() {
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorEpochDayFlow.value = LocalDate.now().toEpochDay()
        val defaultKind = when (activeFilterFlow.value) {
            UpcomingFilter.REMINDERS -> PlannedEditorKind.REMINDER
            UpcomingFilter.SPECIAL_DAYS -> PlannedEditorKind.SPECIAL_DAY
            else -> PlannedEditorKind.TASK
        }
        editorStateFlow.value = UnifiedPlannedEditorState(
            isVisible = true,
            kind = defaultKind,
            isCheckable = defaultKind == PlannedEditorKind.TASK,
            remindMe = defaultKind != PlannedEditorKind.TASK,
        )
        viewModelScope.launch {
            val prefs = userPreferencesDataStore.preferencesFlow.first()
            val defaultUri = prefs.defaultAlarmSoundUri
            val defaultTitle = prefs.defaultAlarmSoundTitle
            if (defaultUri != null) {
                editorStateFlow.update { current ->
                    if (current.isVisible && current.editingId == null && current.soundUri == null) {
                        current.copy(soundUri = defaultUri, soundTitle = defaultTitle)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun onOpenEditTaskEditor(task: TaskItem) {
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorEpochDayFlow.value = task.epochDay
        val kind = if (task.itemType == PlanItemType.REMINDER) {
            PlannedEditorKind.REMINDER
        } else {
            PlannedEditorKind.TASK
        }
        editorStateFlow.value = UnifiedPlannedEditorState(
            isVisible = true,
            editingId = task.id,
            kind = kind,
            title = task.title,
            notes = task.notes,
            isCheckable = task.effectiveCheckable,
            repeatRule = task.repeatRule,
            repeatDaysMask = SpecialDay.effectiveRepeatDaysMask(task.repeatRule, task.repeatDaysMask, task.epochDay),
            remindMe = task.alarmEnabled,
            remindHour = task.alarmHour ?: 9,
            remindMinute = task.alarmMinute ?: 0,
            soundUri = task.soundUri,
            soundTitle = task.soundTitle,
            colorArgb = task.colorArgb,
            titleError = false,
        )
    }

    fun onOpenEditEventEditor(specialDay: SpecialDay) {
        viewModelScope.launch {
            val persisted = if (specialDay.id > 0L) {
                specialDayRepository.getById(specialDay.id) ?: specialDay
            } else {
                specialDay
            }
            editorEpochDayFlow.value = persisted.epochDay
            editorStateFlow.value = UnifiedPlannedEditorState(
                isVisible = true,
                editingId = persisted.id,
                kind = PlannedEditorKind.SPECIAL_DAY,
                title = persisted.title,
                categoryLabel = persisted.categoryLabel,
                endEpochDay = persisted.endEpochDay,
                isCheckable = false,
                repeatRule = persisted.repeatRule,
                repeatDaysMask = SpecialDay.effectiveRepeatDaysMask(persisted.repeatRule, persisted.repeatDaysMask, persisted.epochDay),
                remindMe = persisted.remindMe,
                remindDaysBefore = persisted.remindDaysBefore,
                remindHour = persisted.remindHour,
                remindMinute = persisted.remindMinute,
                colorArgb = persisted.colorArgb,
                titleError = false,
            )
        }
    }

    fun onDismissEditor() {
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorStateFlow.value = UnifiedPlannedEditorState()
    }

    fun onEditorSoundImported(localPath: String, soundTitle: String) {
        pendingImportedSoundPaths += localPath
        onEditorSoundSelected(localPath, soundTitle)
    }

    fun onEditorSoundSelected(soundUri: String?, soundTitle: String?) {
        cleanupPendingImportedSounds(keepSoundUri = soundUri)
        editorStateFlow.update {
            it.copy(soundUri = soundUri, soundTitle = soundTitle)
        }
    }

    private fun cleanupPendingImportedSounds(keepSoundUri: String?) {
        val stale = pendingImportedSoundPaths.filter { it != keepSoundUri }
        if (stale.isEmpty()) return
        pendingImportedSoundPaths.removeAll(stale.toSet())
        viewModelScope.launch {
            stale.forEach { taskRepository.deleteUnusedSoundFileIfOrphaned(it) }
        }
    }

    fun onEditorEpochDayChange(epochDay: Long) {
        val oldEpochDay = editorEpochDayFlow.value
        editorEpochDayFlow.value = epochDay
        if (oldEpochDay == epochDay) return
        val oldDefaultBit = SpecialDay.bitFor(LocalDate.ofEpochDay(oldEpochDay).dayOfWeek)
        val newDefaultBit = SpecialDay.bitFor(LocalDate.ofEpochDay(epochDay).dayOfWeek)
        editorStateFlow.update { current ->
            val adjustedEnd = current.endEpochDay?.takeIf { it > epochDay }
            if (current.repeatRule == SpecialDayRepeat.WEEKLY &&
                (current.repeatDaysMask == 0 || current.repeatDaysMask == oldDefaultBit)
            ) {
                current.copy(repeatDaysMask = newDefaultBit, endEpochDay = adjustedEnd)
            } else {
                current.copy(endEpochDay = adjustedEnd)
            }
        }
    }

    fun onEditorEndEpochDayChange(endEpochDay: Long?) {
        val startEpoch = editorEpochDayFlow.value
        val sanitized = endEpochDay?.takeIf { it > startEpoch }
        editorStateFlow.update { it.copy(endEpochDay = sanitized) }
    }

    fun onEditorKindChange(kind: PlannedEditorKind) {
        editorStateFlow.update { current ->
            if (current.editingId != null) return@update current
            current.copy(
                kind = kind,
                isCheckable = kind == PlannedEditorKind.TASK,
                remindMe = kind != PlannedEditorKind.TASK,
            )
        }
    }

    fun onEditorTitleChange(title: String) {
        editorStateFlow.update { it.copy(title = title, titleError = false) }
    }

    fun onEditorNotesChange(notes: String) {
        editorStateFlow.update { it.copy(notes = notes) }
    }

    fun onEditorCategoryChange(label: String) {
        editorStateFlow.update { it.copy(categoryLabel = label) }
    }

    fun onEditorCheckableChange(checkable: Boolean) {
        editorStateFlow.update { current ->
            if (current.kind == PlannedEditorKind.REMINDER) {
                current.copy(isCheckable = checkable)
            } else {
                current
            }
        }
    }

    fun onEditorRepeatChange(repeat: SpecialDayRepeat) {
        val defaultBit = SpecialDay.bitFor(LocalDate.ofEpochDay(editorEpochDayFlow.value).dayOfWeek)
        editorStateFlow.update { current ->
            val nextMask = when (repeat) {
                SpecialDayRepeat.WEEKLY -> if (current.repeatDaysMask != 0) current.repeatDaysMask else defaultBit
                SpecialDayRepeat.WEEKDAYS -> SpecialDay.MASK_WEEKDAYS
                SpecialDayRepeat.WEEKENDS -> SpecialDay.MASK_WEEKENDS
                else -> 0
            }
            current.copy(repeatRule = repeat, repeatDaysMask = nextMask)
        }
    }

    fun onEditorToggleRepeatDay(dayBit: Int) {
        val anchorEpochDay = editorEpochDayFlow.value
        editorStateFlow.update { current ->
            val baseMask = SpecialDay.effectiveRepeatDaysMask(
                current.repeatRule,
                current.repeatDaysMask,
                anchorEpochDay,
            )
            val toggled = baseMask xor dayBit
            if (toggled == 0) current else current.copy(repeatDaysMask = toggled)
        }
    }

    fun onEditorRemindMeChange(remindMe: Boolean) {
        editorStateFlow.update { it.copy(remindMe = remindMe) }
    }

    fun onEditorDaysBeforeChange(days: Int) {
        editorStateFlow.update { it.copy(remindDaysBefore = days) }
    }

    fun onEditorRemindTimeChange(hour: Int, minute: Int) {
        editorStateFlow.update { it.copy(remindHour = hour, remindMinute = minute) }
    }

    fun onEditorColorChange(colorArgb: Long?) {
        editorStateFlow.update { it.copy(colorArgb = colorArgb) }
    }

    fun onSaveEvent() {
        if (isSavingEvent) return
        val current = editorStateFlow.value
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorStateFlow.update { it.copy(titleError = true) }
            return
        }
        val epochDay = editorEpochDayFlow.value
        val effectiveMask = if (current.repeatRule == SpecialDayRepeat.WEEKLY) {
            SpecialDay.effectiveRepeatDaysMask(SpecialDayRepeat.WEEKLY, current.repeatDaysMask, epochDay)
        } else {
            0
        }

        isSavingEvent = true
        viewModelScope.launch {
            try {
                when (current.kind) {
                    PlannedEditorKind.TASK,
                    PlannedEditorKind.REMINDER,
                    -> {
                        val itemType = if (current.kind == PlannedEditorKind.REMINDER) {
                            PlanItemType.REMINDER
                        } else {
                            PlanItemType.TASK
                        }
                        val effectiveCheckable = itemType == PlanItemType.TASK || current.isCheckable
                        val existing = current.editingId?.let { taskRepository.getTaskById(it) }
                        val toSave = if (existing != null) {
                            val effectiveRepeatEnd = if (current.repeatRule == SpecialDayRepeat.NONE) {
                                null
                            } else {
                                existing.repeatEndEpochDay?.takeIf { it >= epochDay }
                            }
                            val effectiveExclusions = if (current.repeatRule == SpecialDayRepeat.NONE) {
                                emptySet()
                            } else {
                                existing.excludedEpochDays
                            }
                            existing.copy(
                                epochDay = epochDay,
                                title = trimmedTitle,
                                notes = current.notes.trim(),
                                itemType = itemType,
                                isCheckable = effectiveCheckable,
                                repeatRule = current.repeatRule,
                                repeatDaysMask = effectiveMask,
                                repeatEndEpochDay = effectiveRepeatEnd,
                                excludedEpochDays = effectiveExclusions,
                                alarmEnabled = current.remindMe,
                                alarmHour = if (current.remindMe) current.remindHour else null,
                                alarmMinute = if (current.remindMe) current.remindMinute else null,
                                soundUri = if (current.remindMe) current.soundUri else null,
                                soundTitle = if (current.remindMe) current.soundTitle else null,
                                colorArgb = current.colorArgb,
                            )
                        } else {
                            TaskItem(
                                epochDay = epochDay,
                                title = trimmedTitle,
                                notes = current.notes.trim(),
                                itemType = itemType,
                                isCheckable = effectiveCheckable,
                                repeatRule = current.repeatRule,
                                repeatDaysMask = effectiveMask,
                                alarmEnabled = current.remindMe,
                                alarmHour = if (current.remindMe) current.remindHour else null,
                                alarmMinute = if (current.remindMe) current.remindMinute else null,
                                soundUri = if (current.remindMe) current.soundUri else null,
                                soundTitle = if (current.remindMe) current.soundTitle else null,
                                colorArgb = current.colorArgb,
                            )
                        }
                        val savedId = taskRepository.saveTask(toSave)
                        cleanupPendingImportedSounds(keepSoundUri = toSave.soundUri)
                        pendingImportedSoundPaths.clear()
                        val effectiveId = if (toSave.id != 0L) toSave.id else savedId
                        val finalTask = toSave.copy(id = effectiveId)
                        if (finalTask.alarmEnabled && (finalTask.isRepeating || !finalTask.effectiveCheckable || !finalTask.isCompleted)) {
                            val completedDays = if (finalTask.isRepeating) {
                                taskRepository.getCompletedEpochDaysFrom(finalTask.id, LocalDate.now().toEpochDay())
                            } else {
                                emptySet()
                            }
                            alarmScheduler.scheduleTaskAlarm(
                                task = finalTask,
                                completedEpochDays = completedDays,
                                cancelExistingSnooze = true,
                            )
                        } else {
                            alarmScheduler.cancelTaskAlarm(effectiveId)
                        }
                    }

                    PlannedEditorKind.SPECIAL_DAY -> {
                        val cleanCategory = current.categoryLabel.trim()
                            .ifEmpty { appContext.getString(R.string.special_day_default_category) }
                        val existing = current.editingId?.let { specialDayRepository.getById(it) }
                        val toSave = if (existing != null) {
                            existing.copy(
                                epochDay = epochDay,
                                endEpochDay = current.endEpochDay?.takeIf { it > epochDay },
                                title = trimmedTitle,
                                categoryLabel = cleanCategory,
                                repeatRule = current.repeatRule,
                                repeatDaysMask = effectiveMask,
                                remindMe = current.remindMe,
                                remindDaysBefore = current.remindDaysBefore,
                                remindHour = current.remindHour,
                                remindMinute = current.remindMinute,
                                colorArgb = current.colorArgb,
                            )
                        } else {
                            SpecialDay(
                                epochDay = epochDay,
                                endEpochDay = current.endEpochDay?.takeIf { it > epochDay },
                                title = trimmedTitle,
                                categoryLabel = cleanCategory,
                                repeatRule = current.repeatRule,
                                repeatDaysMask = effectiveMask,
                                remindMe = current.remindMe,
                                remindDaysBefore = current.remindDaysBefore,
                                remindHour = current.remindHour,
                                remindMinute = current.remindMinute,
                                colorArgb = current.colorArgb,
                            )
                        }
                        val savedId = specialDayRepository.save(toSave)
                        val effectiveId = if (toSave.id != 0L) toSave.id else savedId
                        alarmScheduler.scheduleSpecialDayReminders(toSave.copy(id = effectiveId))
                    }
                }
                editorStateFlow.value = UnifiedPlannedEditorState()
                MeworiWidgetProvider.requestUpdate(appContext)
            } finally {
                isSavingEvent = false
            }
        }
    }

    fun onDeleteTask(taskId: Long) {
        viewModelScope.launch {
            alarmScheduler.cancelTaskAlarm(taskId)
            taskRepository.deleteTask(taskId)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteRepeatingTaskOccurrence(taskId: Long, epochDay: Long) {
        viewModelScope.launch {
            taskRepository.deleteRepeatingTaskOccurrence(taskId, epochDay)
            rescheduleRepeatingTaskAlarm(taskId)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteRepeatingTaskFromDay(taskId: Long, fromEpochDay: Long) {
        viewModelScope.launch {
            taskRepository.deleteRepeatingTaskFromDay(taskId, fromEpochDay)
            rescheduleRepeatingTaskAlarm(taskId)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    private suspend fun rescheduleRepeatingTaskAlarm(taskId: Long) {
        val updated = taskRepository.getTaskById(taskId)
        if (updated == null || !updated.alarmEnabled) {
            alarmScheduler.cancelTaskAlarm(taskId)
            return
        }
        val completedDays = taskRepository.getCompletedEpochDaysFrom(taskId, LocalDate.now().toEpochDay())
        alarmScheduler.scheduleTaskAlarm(
            task = updated,
            completedEpochDays = completedDays,
            cancelExistingSnooze = true,
        )
    }

    fun onDeleteEvent(id: Long) {
        viewModelScope.launch {
            alarmScheduler.cancelSpecialDayReminders(id)
            specialDayRepository.delete(id)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onSetLastPeriodStart(epochDay: Long) {
        viewModelScope.launch {
            cycleLogRepository.logPeriodStart(
                startEpochDay = epochDay,
                durationDays = uiState.value.periodDurationDays,
            )
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onUpdateCycleLogDuration(logId: Long, durationDays: Int) {
        viewModelScope.launch {
            cycleLogRepository.updateDuration(logId, durationDays)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteCycleLog(logId: Long) {
        viewModelScope.launch {
            cycleLogRepository.deleteLog(logId)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onSetCycleLength(days: Int) {
        viewModelScope.launch {
            userPreferencesDataStore.setCycleLengthDays(days)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onSetPeriodDuration(days: Int) {
        viewModelScope.launch {
            cycleLogRepository.updateLatestOrDefaultDuration(days)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }
}
