package com.mewori.app.feature.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.core.util.CalendarGridBuilder
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.core.util.CyclePeriodWindow
import com.mewori.app.core.util.CycleStatus
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.domain.model.CalendarDay
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.domain.repository.CalendarRepository
import com.mewori.app.domain.repository.CycleLogRepository
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.feature.widget.MeworiWidgetProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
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
        get() = displayedMonth == YearMonth.from(today)
}

private data class CalendarCycleInputs(
    val month: YearMonth,
    val today: LocalDate,
    val prefs: UserPreferences,
    val cycleLogs: List<CycleLog>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val calendarRepository: CalendarRepository,
    private val dailyPageRepository: DailyPageRepository,
    private val specialDayRepository: SpecialDayRepository,
    private val taskRepository: TaskRepository,
    private val cycleLogRepository: CycleLogRepository,
    private val alarmHistoryRepository: AlarmHistoryRepository,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : ViewModel() {

    private val displayedMonthFlow = MutableStateFlow(YearMonth.now())
    private val todayFlow = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<CalendarUiState> = combine(
        displayedMonthFlow,
        todayFlow,
        userPreferencesDataStore.preferencesFlow,
        cycleLogRepository.observeAllLogs(),
    ) { month, today, prefs, cycleLogs ->
        CalendarCycleInputs(month, today, prefs, cycleLogs)
    }.flatMapLatest { (month, today, prefs, cycleLogs) ->
        val (gridStart, gridEnd) = CalendarGridBuilder.gridDateRange(
            yearMonth = month,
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

        val calendarDataFlow = combine(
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
            Triple(activeDays, moodMap, specialDays)
        }
        val upcomingAndUnreadFlow = combine(
            specialDayRepository.observeUpcoming(fromEpochDay = today.toEpochDay(), limit = 8),
            taskRepository.observeUpcoming(
                fromEpochDay = today.toEpochDay(),
                limit = 8,
                includeCompleted = false,
            ),
            alarmHistoryRepository.observeUnreadCount(),
        ) { upcomingSpecialDays, upcomingTasks, unreadCount ->
            Triple(upcomingSpecialDays, upcomingTasks, unreadCount)
        }

        combine(
            calendarDataFlow,
            upcomingAndUnreadFlow,
        ) { (activeDays, moodMap, specialDays), (upcomingSpecialDays, upcomingTasks, unreadCount) ->
            val monthDays = CalendarGridBuilder.buildMonthDays(
                yearMonth = month,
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

            CalendarUiState(
                displayedMonth = month,
                today = today,
                weekStartsOnMonday = prefs.weekStartsOnMonday,
                pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
                days = monthDays,
                monthlyMoodCounts = moodCounts,
                upcomingItems = buildUpcomingItems(
                    tasks = upcomingTasks,
                    specialDays = upcomingSpecialDays,
                    today = today,
                ),
                nextPredictedCycle = nextPredicted,
                cycleStatus = cycleStatus,
                cycleTrackingEnabled = prefs.cycleTrackingEnabled,
                cycleColorArgb = prefs.cycleColorArgb,
                fertileColorArgb = prefs.fertileColorArgb,
                showOnboarding = !prefs.onboardingCompleted,
                unreadNotificationCount = unreadCount,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(
            days = CalendarGridBuilder.buildMonthDays(
                yearMonth = YearMonth.now(),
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
        displayedMonthFlow.value = displayedMonthFlow.value.minusMonths(1)
    }

    fun onNextMonth() {
        displayedMonthFlow.value = displayedMonthFlow.value.plusMonths(1)
    }

    fun onRefreshToday() {
        todayFlow.value = LocalDate.now()
    }

    fun onJumpToToday() {
        val now = LocalDate.now()
        todayFlow.value = now
        displayedMonthFlow.value = YearMonth.from(now)
    }

    companion object {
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
