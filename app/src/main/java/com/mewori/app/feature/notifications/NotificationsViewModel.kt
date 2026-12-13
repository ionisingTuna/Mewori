package com.mewori.app.feature.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mewori.app.domain.model.AlarmHistoryItem
import com.mewori.app.domain.repository.AlarmHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val alarmHistoryRepository: AlarmHistoryRepository,
) : ViewModel() {

    val historyItems: StateFlow<List<AlarmHistoryItem>> = alarmHistoryRepository
        .observeHistory()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            alarmHistoryRepository.observeUnreadCount().collect { unread ->
                if (unread > 0) {
                    alarmHistoryRepository.markAllAsRead()
                }
            }
        }
    }

    fun onDeleteItem(id: Long) {
        viewModelScope.launch {
            alarmHistoryRepository.deleteItem(id)
        }
    }

    fun onClearAll() {
        viewModelScope.launch {
            alarmHistoryRepository.clearAll()
        }
    }
}
