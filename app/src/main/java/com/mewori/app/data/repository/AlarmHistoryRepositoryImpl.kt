package com.mewori.app.data.repository

import com.mewori.app.data.local.db.dao.AlarmHistoryDao
import com.mewori.app.data.local.db.entity.AlarmHistoryEntity
import com.mewori.app.domain.model.AlarmHistoryItem
import com.mewori.app.domain.model.AlarmHistoryStatus
import com.mewori.app.domain.repository.AlarmHistoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmHistoryRepositoryImpl @Inject constructor(
    private val alarmHistoryDao: AlarmHistoryDao,
) : AlarmHistoryRepository {

    override fun observeHistory(): Flow<List<AlarmHistoryItem>> {
        return alarmHistoryDao.observeAll().map { entities ->
            entities.map { entity ->
                AlarmHistoryItem(
                    id = entity.id,
                    taskId = entity.taskId,
                    epochDay = entity.epochDay,
                    title = entity.title,
                    notes = entity.notes,
                    triggeredAtMillis = entity.triggeredAtMillis,
                    status = runCatching { AlarmHistoryStatus.valueOf(entity.status) }
                        .getOrDefault(AlarmHistoryStatus.MISSED),
                    isRead = entity.isRead,
                )
            }
        }
    }

    override fun observeUnreadCount(): Flow<Int> {
        return alarmHistoryDao.observeUnreadCount()
    }

    override suspend fun recordTriggeredAlarm(
        taskId: Long,
        epochDay: Long,
        title: String,
        notes: String,
        triggeredAtMillis: Long,
    ): Long {
        return alarmHistoryDao.insert(
            AlarmHistoryEntity(
                taskId = taskId,
                epochDay = epochDay,
                title = title,
                notes = notes,
                triggeredAtMillis = triggeredAtMillis,
                status = AlarmHistoryEntity.STATUS_MISSED,
                isRead = false,
            ),
        )
    }

    override suspend fun updateStatus(id: Long, status: AlarmHistoryStatus) {
        alarmHistoryDao.updateStatus(
            id = id,
            status = status.name,
            isRead = status != AlarmHistoryStatus.MISSED,
        )
    }

    override suspend fun hasRecordForTaskOnDay(taskId: Long, epochDay: Long): Boolean {
        return alarmHistoryDao.countForTaskOnDay(taskId, epochDay) > 0
    }

    override suspend fun markAllAsRead() {
        alarmHistoryDao.markAllAsRead()
    }

    override suspend fun deleteItem(id: Long) {
        alarmHistoryDao.deleteById(id)
    }

    override suspend fun clearAll() {
        alarmHistoryDao.clearAll()
    }
}
