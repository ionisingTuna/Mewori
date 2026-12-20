package com.mewori.app.feature.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.core.util.CalendarMonthKey
import com.mewori.app.core.util.LunarHijriDate
import com.mewori.app.core.util.SolarHijriDate
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.repository.DiaryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class DiaryFeedUiState(
    val todayEpochDay: Long = LocalDate.now().toEpochDay(),
    val selectedMoodFilter: DailyMood? = null,
    val totalEntries: Int = 0,
    val thisMonthEntries: Int = 0,
    val topMood: DailyMood? = null,
    val onThisDayEntries: List<DiaryEntry> = emptyList(),
    val entries: List<DiaryEntry> = emptyList(),
    val moodCounts: Map<DailyMood, Int> = emptyMap(),
)

@HiltViewModel
class DiaryViewModel @Inject constructor(
    diaryRepository: DiaryRepository,
    userPreferencesDataStore: UserPreferencesDataStore,
) : ViewModel() {

    private val moodFilterFlow = MutableStateFlow<DailyMood?>(null)
    private val todayFlow = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<DiaryFeedUiState> = combine(
        diaryRepository.observeAllEntries(),
        moodFilterFlow,
        todayFlow,
        userPreferencesDataStore.preferencesFlow,
    ) { allEntries, selectedMood, today, prefs ->
        val filtered = if (selectedMood == null) {
            allEntries
        } else {
            allEntries.filter { it.mood == selectedMood }
        }
        val counts = allEntries
            .mapNotNull { it.mood }
            .groupingBy { it }
            .eachCount()
        val currentMonth = CalendarMonthKey.fromDate(today, prefs.calendarSystem)
        val thisMonthCount = allEntries.count {
            CalendarMonthKey.fromDate(LocalDate.ofEpochDay(it.epochDay), prefs.calendarSystem) == currentMonth
        }
        val topMood = counts.maxByOrNull { it.value }?.key
        val onThisDayEntries = findOnThisDayEntries(allEntries, today, prefs.calendarSystem)

        DiaryFeedUiState(
            todayEpochDay = today.toEpochDay(),
            selectedMoodFilter = selectedMood,
            totalEntries = allEntries.size,
            thisMonthEntries = thisMonthCount,
            topMood = topMood,
            onThisDayEntries = onThisDayEntries,
            entries = filtered,
            moodCounts = counts,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DiaryFeedUiState(),
    )

    fun onRefreshToday() {
        todayFlow.value = LocalDate.now()
    }

    fun onToggleMoodFilter(mood: DailyMood?) {
        moodFilterFlow.value = if (moodFilterFlow.value == mood) null else mood
    }

    companion object {
        /**
         * Returns diary entries written on the same calendar month and day in earlier years only.
         */
        internal fun findOnThisDayEntries(
            entries: List<DiaryEntry>,
            today: LocalDate,
            calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        ): List<DiaryEntry> {
            return when (calendarSystem) {
                CalendarSystem.GREGORIAN -> entries.filter { entry ->
                    val entryDate = LocalDate.ofEpochDay(entry.epochDay)
                    entryDate.year < today.year &&
                        entryDate.monthValue == today.monthValue &&
                        entryDate.dayOfMonth == today.dayOfMonth
                }
                CalendarSystem.SOLAR_HIJRI -> {
                    val todaySh = SolarHijriDate.fromLocalDate(today)
                    entries.filter { entry ->
                        val entrySh = SolarHijriDate.fromEpochDay(entry.epochDay)
                        entrySh.year < todaySh.year &&
                            entrySh.month == todaySh.month &&
                            entrySh.day == todaySh.day
                    }
                }
                CalendarSystem.LUNAR_HIJRI -> {
                    val todayLh = LunarHijriDate.fromLocalDate(today)
                    entries.filter { entry ->
                        val entryLh = LunarHijriDate.fromEpochDay(entry.epochDay)
                        entryLh.year < todayLh.year &&
                            entryLh.month == todayLh.month &&
                            entryLh.day == todayLh.day
                    }
                }
            }.sortedByDescending { it.epochDay }
        }
    }
}
