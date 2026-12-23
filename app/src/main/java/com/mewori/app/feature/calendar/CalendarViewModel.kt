package com.mewori.app.feature.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.CalendarGridBuilder
import com.mewori.app.core.util.CalendarMonthKey
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.core.util.CyclePeriodWindow
import com.mewori.app.core.util.CycleStatus
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.domain.model.CalendarDay
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.domain.repository.CalendarRepository
import com.mewori.app.domain.repository.CycleLogRepository
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.DiaryRepository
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

sealed interface CalendarUpcomingItem {
    val sortEpochDay: Long

    data class PlannedTask(
        val task: TaskItem,
        override val sortEpochDay: Long,
    ) : CalendarUpcomingItem

    data class PlannedEvent(
        val specialDay: SpecialDay,
        override val sortEpochDay: Long,
    ) : CalendarUpcomingItem
}

data class SelectedDayAgenda(
    val epochDay: Long,
    val tasks: List<TaskItem> = emptyList(),
    val reminders: List<TaskItem> = emptyList(),
    val events: List<SpecialDay> = emptyList(),
    val noteSnippet: String? = null,
    val diaryEntry: DiaryEntry? = null,
    val hasOtherPageContent: Boolean = false,
) {
    val isEmpty: Boolean
        get() = tasks.isEmpty() &&
            reminders.isEmpty() &&
            events.isEmpty() &&
            noteSnippet == null &&
            diaryEntry == null
}

data class CalendarUiState(
    val displayedMonth: CalendarMonthKey = CalendarMonthKey.fromDate(LocalDate.now(), CalendarSystem.GREGORIAN),
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
    val today: LocalDate = LocalDate.now(),
    val selectedEpochDay: Long = LocalDate.now().toEpochDay(),
    val selectedDayAgenda: SelectedDayAgenda = SelectedDayAgenda(epochDay = Long.MIN_VALUE),
    val weekStartsOnMonday: Boolean = true,
    val pageTurnSoundEnabled: Boolean = true,
    val days: List<CalendarDay> = emptyList(),
    val monthlyMoodCounts: Map<DailyMood, Int> = emptyMap(),
    val upcomingItems: List<CalendarUpcomingItem> = emptyList(),
    val nextPredictedCycle: CyclePeriodWindow? = null,
    val cycleStatus: CycleStatus? = null,
    val cycleTrackingEnabled: Boolean = false,
    val cycleColorArgb: Long = UserPreferences.DEFAULT_CYCLE_COLOR_ARGB,
    val fertileColorArgb: Long = UserPreferences.DEFAULT_FERTILE_COLOR_ARGB,
    val showOnboarding: Boolean = false,
    val unreadNotificationCount: Int = 0,
) {
    val isCurrentMonthDisplayed: Boolean
        get() = displayedMonth == CalendarMonthKey.fromDate(today, calendarSystem)
}

private data class CalendarRelevantPrefs(
    val calendarSystem: CalendarSystem,
    val weekStartsOnMonday: Boolean,
    val pageTurnSoundEnabled: Boolean,
    val cycleTrackingEnabled: Boolean,
    val lastPeriodStartEpochDay: Long?,
    val cycleLengthDays: Int,
    val periodDurationDays: Int,
    val cycleColorArgb: Long,
    val fertileColorArgb: Long,
    val onboardingCompleted: Boolean,
)

private data class CalendarMonthInputs(
    val month: CalendarMonthKey,
    val today: LocalDate,
    val prefs: CalendarRelevantPrefs,
    val cycleLogs: List<CycleLog>,
)

private data class CalendarMonthGridBundle(
    val month: CalendarMonthKey,
    val today: LocalDate,
    val prefs: CalendarRelevantPrefs,
    val days: List<CalendarDay>,
    val monthlyMoodCounts: Map<DailyMood, Int>,
)

private data class CalendarGlobalBundle(
    val upcomingItems: List<CalendarUpcomingItem>,
    val nextPredictedCycle: CyclePeriodWindow?,
    val cycleStatus: CycleStatus?,
    val unreadNotificationCount: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val calendarRepository: CalendarRepository,
    private val dailyPageRepository: DailyPageRepository,
    private val diaryRepository: DiaryRepository,
    private val specialDayRepository: SpecialDayRepository,
    private val taskRepository: TaskRepository,
    private val cycleLogRepository: CycleLogRepository,
    private val alarmHistoryRepository: AlarmHistoryRepository,
    private val alarmScheduler: AlarmScheduler,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : ViewModel() {

    private val initialCalendarSystem = ThemePrefsCache.readCalendarSystem(appContext)
    private val displayedMonthFlow = MutableStateFlow(
        CalendarMonthKey.fromDate(LocalDate.now(), initialCalendarSystem),
    )
    private val activeCalendarSystemFlow = MutableStateFlow(initialCalendarSystem)
    private val todayFlow = MutableStateFlow(LocalDate.now())
    private val selectedEpochDayFlow = MutableStateFlow(LocalDate.now().toEpochDay())

    init {
        viewModelScope.launch {
            userPreferencesDataStore.preferencesFlow
                .map { it.calendarSystem }
                .distinctUntilChanged()
                .collect { system ->
                    val previousSystem = activeCalendarSystemFlow.value
                    activeCalendarSystemFlow.value = system
                    if (previousSystem != system || displayedMonthFlow.value.calendarSystem != system) {
                        displayedMonthFlow.value = CalendarMonthKey.fromDate(
                            LocalDate.ofEpochDay(selectedEpochDayFlow.value),
                            system,
                        )
                    }
                }
        }
    }

    private val selectedDayAgendaFlow = selectedEpochDayFlow.flatMapLatest { epochDay ->
        combine(
            taskRepository.observeTasksForDay(epochDay),
            specialDayRepository.observeForDay(epochDay),
            dailyPageRepository.observePage(epochDay),
            diaryRepository.observeEntry(epochDay),
            calendarRepository.observeActiveEpochDays(epochDay, epochDay),
        ) { dayTasks, dayEvents, dailyPage, diaryEntry, activeDays ->
            buildSelectedDayAgenda(
                epochDay = epochDay,
                dayTasks = dayTasks,
                dayEvents = dayEvents,
                noteText = dailyPage.noteText,
                diaryEntry = diaryEntry,
                hasActiveDayContent = epochDay in activeDays,
            )
        }
    }

    private val calendarPrefsFlow = userPreferencesDataStore.preferencesFlow
        .map { prefs ->
            CalendarRelevantPrefs(
                calendarSystem = prefs.calendarSystem,
                weekStartsOnMonday = prefs.weekStartsOnMonday,
                pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
                cycleTrackingEnabled = prefs.cycleTrackingEnabled,
                lastPeriodStartEpochDay = prefs.lastPeriodStartEpochDay,
                cycleLengthDays = prefs.cycleLengthDays,
                periodDurationDays = prefs.periodDurationDays,
                cycleColorArgb = prefs.cycleColorArgb,
                fertileColorArgb = prefs.fertileColorArgb,
                onboardingCompleted = prefs.onboardingCompleted,
            )
        }
        .distinctUntilChanged()

    private val allCycleLogsFlow = cycleLogRepository.observeAllLogs()

    private val monthGridFlow = combine(
        displayedMonthFlow,
        todayFlow,
        calendarPrefsFlow,
        allCycleLogsFlow,
    ) { month, today, prefs, cycleLogs ->
        activeCalendarSystemFlow.value = prefs.calendarSystem
        val effectiveMonth = if (month.calendarSystem == prefs.calendarSystem) {
            month
        } else {
            CalendarMonthKey.fromDate(LocalDate.ofEpochDay(selectedEpochDayFlow.value), prefs.calendarSystem)
        }
        CalendarMonthInputs(effectiveMonth, today, prefs, cycleLogs)
    }.flatMapLatest { (month, today, prefs, cycleLogs) ->
        val (gridStart, gridEnd) = CalendarGridBuilder.gridDateRange(
            monthKey = month,
            weekStartsOnMonday = prefs.weekStartsOnMonday,
        )
        val effectiveLastStart = CycleCalculator.effectiveLastStartEpochDay(
            logs = cycleLogs,
            fallbackLastStartEpochDay = prefs.lastPeriodStartEpochDay,
        )
        val effectiveDuration = CycleCalculator.effectivePeriodDurationDays(
            logs = cycleLogs,
            fallbackDurationDays = prefs.periodDurationDays,
        )
        val loggedPeriodDays = if (prefs.cycleTrackingEnabled) {
            CycleCalculator.loggedPeriodEpochDays(
                logs = cycleLogs,
                fallbackLastStartEpochDay = prefs.lastPeriodStartEpochDay,
                fallbackDurationDays = prefs.periodDurationDays,
            )
        } else {
            emptySet()
        }
        val predictedPeriodDays = if (prefs.cycleTrackingEnabled) {
            CycleCalculator.predictedPeriodEpochDaysInRange(
                lastStartEpochDay = effectiveLastStart,
                cycleLengthDays = prefs.cycleLengthDays,
                periodDurationDays = effectiveDuration,
                rangeStartEpochDay = gridStart.toEpochDay(),
                rangeEndEpochDay = gridEnd.toEpochDay(),
            )
        } else {
            emptySet()
        }
        val fertileDays = if (prefs.cycleTrackingEnabled) {
            CycleCalculator.predictedFertileEpochDaysInRange(
                lastStartEpochDay = effectiveLastStart,
                cycleLengthDays = prefs.cycleLengthDays,
                rangeStartEpochDay = gridStart.toEpochDay(),
                rangeEndEpochDay = gridEnd.toEpochDay(),
                periodDurationDays = effectiveDuration,
            )
        } else {
            emptySet()
        }

        combine(
            calendarRepository.observeActiveEpochDays(
                startEpochDay = gridStart.toEpochDay(),
                endEpochDay = gridEnd.toEpochDay(),
            ),
            dailyPageRepository.observeMoodsInRange(
                startEpochDay = gridStart.toEpochDay(),
                endEpochDay = gridEnd.toEpochDay(),
            ),
            specialDayRepository.observeSpecialEpochDays(
                startEpochDay = gridStart.toEpochDay(),
                endEpochDay = gridEnd.toEpochDay(),
            ),
        ) { activeDays, moodMap, specialDays ->
            val monthDays = CalendarGridBuilder.buildMonthDays(
                monthKey = month,
                today = today,
                activeEpochDays = activeDays,
                specialEpochDays = specialDays,
                periodEpochDays = loggedPeriodDays,
                predictedPeriodEpochDays = predictedPeriodDays,
                fertileEpochDays = fertileDays,
                moodByEpochDay = moodMap,
                weekStartsOnMonday = prefs.weekStartsOnMonday,
            )
            val moodCounts = monthDays
                .mapNotNull { day -> if (day.isCurrentMonth) day.mood else null }
                .groupingBy { it }
                .eachCount()

            CalendarMonthGridBundle(
                month = month,
                today = today,
                prefs = prefs,
                days = monthDays,
                monthlyMoodCounts = moodCounts,
            )
        }
    }.flowOn(Dispatchers.Default)

    private val globalCalendarFlow = combine(
        todayFlow,
        calendarPrefsFlow,
        allCycleLogsFlow,
        ::Triple,
    ).flatMapLatest { (today, prefs, cycleLogs) ->
        val effectiveLastStart = CycleCalculator.effectiveLastStartEpochDay(
            logs = cycleLogs,
            fallbackLastStartEpochDay = prefs.lastPeriodStartEpochDay,
        )
        val effectiveDuration = CycleCalculator.effectivePeriodDurationDays(
            logs = cycleLogs,
            fallbackDurationDays = prefs.periodDurationDays,
        )
        val nextPredicted = if (prefs.cycleTrackingEnabled) {
            CycleCalculator.upcomingPredictedWindows(
                lastStartEpochDay = effectiveLastStart,
                cycleLengthDays = prefs.cycleLengthDays,
                periodDurationDays = effectiveDuration,
                fromDate = today,
                count = 1,
            ).firstOrNull()
        } else {
            null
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
        combine(
            specialDayRepository.observeUpcoming(fromEpochDay = today.toEpochDay(), limit = 8),
            taskRepository.observeUpcoming(
                fromEpochDay = today.toEpochDay(),
                limit = 8,
                includeCompleted = false,
            ),
            alarmHistoryRepository.observeUnreadCount(),
        ) { upcomingSpecialDays, upcomingTasks, unreadCount ->
            CalendarGlobalBundle(
                upcomingItems = buildUpcomingItems(
                    tasks = upcomingTasks,
                    specialDays = upcomingSpecialDays,
                    today = today,
                ),
                nextPredictedCycle = nextPredicted,
                cycleStatus = cycleStatus,
                unreadNotificationCount = unreadCount,
            )
        }
    }.flowOn(Dispatchers.Default)

    private val monthCalendarFlow = combine(
        monthGridFlow,
        globalCalendarFlow,
    ) { grid, global ->
        CalendarUiState(
            displayedMonth = grid.month,
            calendarSystem = grid.prefs.calendarSystem,
            today = grid.today,
            weekStartsOnMonday = grid.prefs.weekStartsOnMonday,
            pageTurnSoundEnabled = grid.prefs.pageTurnSoundEnabled,
            days = grid.days,
            monthlyMoodCounts = grid.monthlyMoodCounts,
            upcomingItems = global.upcomingItems,
            nextPredictedCycle = global.nextPredictedCycle,
            cycleStatus = global.cycleStatus,
            cycleTrackingEnabled = grid.prefs.cycleTrackingEnabled,
            cycleColorArgb = grid.prefs.cycleColorArgb,
            fertileColorArgb = grid.prefs.fertileColorArgb,
            showOnboarding = !grid.prefs.onboardingCompleted,
            unreadNotificationCount = global.unreadNotificationCount,
        )
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        monthCalendarFlow,
        selectedEpochDayFlow,
        selectedDayAgendaFlow,
    ) { calendarState, selectedEpochDay, agenda ->
        calendarState.copy(
            selectedEpochDay = selectedEpochDay,
            selectedDayAgenda = agenda,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(
            displayedMonth = CalendarMonthKey.fromDate(LocalDate.now(), initialCalendarSystem),
            calendarSystem = initialCalendarSystem,
            days = CalendarGridBuilder.buildMonthDays(
                monthKey = CalendarMonthKey.fromDate(LocalDate.now(), initialCalendarSystem),
                today = LocalDate.now(),
                activeEpochDays = emptySet(),
                weekStartsOnMonday = true,
            ),
        ),
    )

    fun onCompleteOnboarding(enableCycleTracking: Boolean) {
        viewModelScope.launch {
            userPreferencesDataStore.completeOnboarding(enableCycleTracking)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onPreviousMonth() {
        val current = displayedMonthFlow.value
        val system = activeCalendarSystemFlow.value
        val aligned = if (current.calendarSystem == system) {
            current
        } else {
            CalendarMonthKey.fromDate(LocalDate.ofEpochDay(selectedEpochDayFlow.value), system)
        }
        displayedMonthFlow.value = aligned.minusMonths(1)
    }

    fun onNextMonth() {
        val current = displayedMonthFlow.value
        val system = activeCalendarSystemFlow.value
        val aligned = if (current.calendarSystem == system) {
            current
        } else {
            CalendarMonthKey.fromDate(LocalDate.ofEpochDay(selectedEpochDayFlow.value), system)
        }
        displayedMonthFlow.value = aligned.plusMonths(1)
    }

    fun onRefreshToday() {
        val previousToday = todayFlow.value
        val previousTodayEpoch = previousToday.toEpochDay()
        val now = LocalDate.now()
        todayFlow.value = now
        val system = activeCalendarSystemFlow.value
        if (selectedEpochDayFlow.value == previousTodayEpoch && now.toEpochDay() != previousTodayEpoch) {
            selectedEpochDayFlow.value = now.toEpochDay()
            if (displayedMonthFlow.value == CalendarMonthKey.fromDate(previousToday, system)) {
                displayedMonthFlow.value = CalendarMonthKey.fromDate(now, system)
            }
        }
    }

    fun onJumpToToday() {
        val now = LocalDate.now()
        todayFlow.value = now
        displayedMonthFlow.value = CalendarMonthKey.fromDate(now, activeCalendarSystemFlow.value)
        selectedEpochDayFlow.value = now.toEpochDay()
    }

    fun onSelectDay(epochDay: Long) {
        selectedEpochDayFlow.value = epochDay
        val targetMonth = CalendarMonthKey.fromDate(
            LocalDate.ofEpochDay(epochDay),
            activeCalendarSystemFlow.value,
        )
        if (targetMonth != displayedMonthFlow.value) {
            displayedMonthFlow.value = targetMonth
        }
    }

    fun onToggleTaskCompleted(epochDay: Long, task: TaskItem) {
        if (!task.effectiveCheckable) return
        val newCompleted = !task.isCompleted
        viewModelScope.launch {
            taskRepository.setTaskCompletedForDay(
                taskId = task.id,
                epochDay = epochDay,
                completed = newCompleted,
            )
            if (!task.isRepeating) {
                if (newCompleted) {
                    alarmScheduler.cancelTaskAlarm(task.id)
                } else if (task.alarmEnabled) {
                    alarmScheduler.scheduleTaskAlarm(task.copy(isCompleted = false))
                }
            } else if (task.alarmEnabled && epochDay >= LocalDate.now().toEpochDay()) {
                val todayEpoch = LocalDate.now().toEpochDay()
                val fullTask = taskRepository.getTaskById(task.id) ?: return@launch
                val completedDays = taskRepository.getCompletedEpochDaysFrom(fullTask.id, todayEpoch)
                alarmScheduler.scheduleTaskAlarm(
                    task = fullTask,
                    completedEpochDays = completedDays,
                    cancelExistingSnooze = newCompleted && epochDay == todayEpoch,
                )
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onQuickAddTask(epochDay: Long, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            taskRepository.saveTask(
                TaskItem(
                    epochDay = epochDay,
                    title = trimmed,
                    itemType = PlanItemType.TASK,
                    isCheckable = true,
                ),
            )
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        internal fun buildSelectedDayAgenda(
            epochDay: Long,
            dayTasks: List<TaskItem>,
            dayEvents: List<SpecialDay>,
            noteText: String = "",
            diaryEntry: DiaryEntry? = null,
            hasActiveDayContent: Boolean = false,
        ): SelectedDayAgenda {
            val (reminders, tasks) = dayTasks.partition { it.itemType == PlanItemType.REMINDER }
            val normalizedNote = noteText.trim().replace(WHITESPACE_REGEX, " ").ifEmpty { null }
            val visibleDiary = diaryEntry?.takeUnless { it.isBlank }
            val hasVisibleItems = tasks.isNotEmpty() ||
                reminders.isNotEmpty() ||
                dayEvents.isNotEmpty() ||
                normalizedNote != null ||
                visibleDiary != null
            return SelectedDayAgenda(
                epochDay = epochDay,
                tasks = tasks,
                reminders = reminders,
                events = dayEvents,
                noteSnippet = normalizedNote,
                diaryEntry = visibleDiary,
                hasOtherPageContent = !hasVisibleItems && hasActiveDayContent,
            )
        }
        internal fun buildUpcomingItems(
            tasks: List<Pair<TaskItem, Long>>,
            specialDays: List<SpecialDay>,
            today: LocalDate,
            limit: Int = 4,
        ): List<CalendarUpcomingItem> {
            val taskItems = tasks.mapNotNull { (task, nextEpochDay) ->
                if (task.effectiveCheckable && task.isCompleted) {
                    null
                } else {
                    CalendarUpcomingItem.PlannedTask(
                        task = task,
                        sortEpochDay = nextEpochDay,
                    )
                }
            }
            val eventItems = specialDays.map { special ->
                val nextDay = special.nextOccurrenceOnOrAfter(today)?.toEpochDay() ?: special.epochDay
                CalendarUpcomingItem.PlannedEvent(
                    specialDay = special,
                    sortEpochDay = nextDay,
                )
            }
            return (taskItems + eventItems)
                .sortedWith(
                    compareBy<CalendarUpcomingItem>(
                        { it.sortEpochDay },
                        {
                            when (it) {
                                is CalendarUpcomingItem.PlannedTask -> 0
                                is CalendarUpcomingItem.PlannedEvent -> 1
                            }
                        },
                        {
                            when (it) {
                                is CalendarUpcomingItem.PlannedTask -> it.task.alarmHour ?: Int.MAX_VALUE
                                is CalendarUpcomingItem.PlannedEvent -> Int.MAX_VALUE
                            }
                        },
                        {
                            when (it) {
                                is CalendarUpcomingItem.PlannedTask -> it.task.alarmMinute ?: Int.MAX_VALUE
                                is CalendarUpcomingItem.PlannedEvent -> Int.MAX_VALUE
                            }
                        },
                        {
                            when (it) {
                                is CalendarUpcomingItem.PlannedTask -> it.task.title
                                is CalendarUpcomingItem.PlannedEvent -> it.specialDay.title
                            }
                        },
                    ),
                )
                .take(limit)
        }
    }
}
