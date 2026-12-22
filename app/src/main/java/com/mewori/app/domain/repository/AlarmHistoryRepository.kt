package com.mewori.app.domain.repository

import com.mewori.app.domain.model.AlarmHistoryItem
import com.mewori.app.domain.model.AlarmHistoryStatus
import kotlinx.coroutines.flow.Flow

interface AlarmHistoryRepository {
    fun observeHistory(): Flow<List<AlarmHistoryItem>>
    fun observeUnreadCount(): Flow<Int>
    suspend fun recordTriggeredAlarm(
        taskId: Long,
        epochDay: Long,
        title: String,
        notes: String,
        triggeredAtMillis: Long = System.currentTimeMillis(),
    ): Long
    suspend fun updateStatus(id: Long, status: AlarmHistoryStatus)
    suspend fun hasRecordForTaskOnDay(taskId: Long, epochDay: Long): Boolean
    suspend fun markAllAsRead()
    suspend fun deleteItem(id: Long)
    suspend fun clearAll()
}
