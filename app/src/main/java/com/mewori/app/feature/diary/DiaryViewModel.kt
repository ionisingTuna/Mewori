package com.mewori.app.feature.diary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import java.time.YearMonth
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
) : ViewModel() {

    private val moodFilterFlow = MutableStateFlow<DailyMood?>(null)
    private val todayFlow = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<DiaryFeedUiState> = combine(
        diaryRepository.observeAllEntries(),
        moodFilterFlow,
        todayFlow,
    ) { allEntries, selectedMood, today ->
        val filtered = if (selectedMood == null) {
            allEntries
        } else {
            allEntries.filter { it.mood == selectedMood }
        }
        val counts = allEntries
            .mapNotNull { it.mood }
            .groupingBy { it }
            .eachCount()
        val currentMonth = YearMonth.from(today)
        val thisMonthCount = allEntries.count {
            YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) == currentMonth
        }
        val topMood = counts.maxByOrNull { it.value }?.key
        val onThisDayEntries = findOnThisDayEntries(allEntries, today)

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
        ): List<DiaryEntry> {
            return entries
                .filter { entry ->
                    val entryDate = LocalDate.ofEpochDay(entry.epochDay)
                    entryDate.year < today.year &&
                        entryDate.monthValue == today.monthValue &&
                        entryDate.dayOfMonth == today.dayOfMonth
                }
                .sortedByDescending { it.epochDay }
        }
    }
}
