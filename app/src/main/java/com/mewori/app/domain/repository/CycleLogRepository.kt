package com.mewori.app.domain.repository

import com.mewori.app.domain.model.CycleLog
import kotlinx.coroutines.flow.Flow

interface CycleLogRepository {
    fun observeAllLogs(): Flow<List<CycleLog>>
    suspend fun logPeriodStart(startEpochDay: Long, durationDays: Int)
    suspend fun setLatestPeriodStart(startEpochDay: Long, durationDays: Int)
    suspend fun updateDuration(logId: Long, durationDays: Int)
    suspend fun updateLatestOrDefaultDuration(durationDays: Int)
    suspend fun deleteLog(logId: Long)
}
