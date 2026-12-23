package com.mewori.app.data.repository

import androidx.room.withTransaction
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.dao.CycleLogDao
import com.mewori.app.data.local.db.entity.CycleLogEntity
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.repository.CycleLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CycleLogRepositoryImpl @Inject constructor(
    private val database: MeworiDatabase,
    private val cycleLogDao: CycleLogDao,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : CycleLogRepository {

    override fun observeAllLogs(): Flow<List<CycleLog>> {
        return cycleLogDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun logPeriodStart(startEpochDay: Long, durationDays: Int) {
        val clampedDuration = durationDays.coerceIn(2, 10)
        val currentPrefs = userPreferencesDataStore.preferencesFlow.first()
        database.withTransaction {
            val existingAll = cycleLogDao.getAll()
            val legacyStart = currentPrefs.lastPeriodStartEpochDay
            if (existingAll.isEmpty() && legacyStart != null && legacyStart != startEpochDay) {
                cycleLogDao.upsert(
                    CycleLogEntity(
                        startEpochDay = legacyStart,
                        durationDays = currentPrefs.periodDurationDays.coerceIn(2, 10),
                    ),
                )
            }
            val existingForDate = cycleLogDao.getByStartEpochDay(startEpochDay)
            if (existingForDate != null) {
                cycleLogDao.upsert(existingForDate.copy(durationDays = clampedDuration))
            } else {
                cycleLogDao.upsert(
                    CycleLogEntity(
                        startEpochDay = startEpochDay,
                        durationDays = clampedDuration,
                    ),
                )
            }
        }
        syncCyclePreferencesFromLogs()
    }

    override suspend fun setLatestPeriodStart(startEpochDay: Long, durationDays: Int) {
        val clampedDuration = durationDays.coerceIn(2, 10)
        val currentPrefs = userPreferencesDataStore.preferencesFlow.first()
        database.withTransaction {
            val existingAll = cycleLogDao.getAll()
            if (existingAll.isEmpty()) {
                val legacyStart = currentPrefs.lastPeriodStartEpochDay
                if (legacyStart != null && legacyStart < startEpochDay) {
                    cycleLogDao.upsert(
                        CycleLogEntity(
                            startEpochDay = legacyStart,
                            durationDays = currentPrefs.periodDurationDays.coerceIn(2, 10),
                        ),
                    )
                }
                cycleLogDao.upsert(
                    CycleLogEntity(
                        startEpochDay = startEpochDay,
                        durationDays = clampedDuration,
                    ),
                )
            } else {
                val latest = existingAll.first()
                when {
                    startEpochDay > latest.startEpochDay -> {
                        cycleLogDao.upsert(
                            CycleLogEntity(
                                startEpochDay = startEpochDay,
                                durationDays = clampedDuration,
                            ),
                        )
                    }
                    startEpochDay == latest.startEpochDay -> {
                        cycleLogDao.upsert(latest.copy(durationDays = clampedDuration))
                    }
                    else -> {
                        val secondLatest = existingAll.getOrNull(1)
                        val replacesLatestOnly = secondLatest == null || startEpochDay >= secondLatest.startEpochDay
                        if (replacesLatestOnly) {
                            cycleLogDao.deleteById(latest.id)
                        }
                        val existingForDate = cycleLogDao.getByStartEpochDay(startEpochDay)
                        if (existingForDate != null) {
                            cycleLogDao.upsert(existingForDate.copy(durationDays = clampedDuration))
                        } else {
                            cycleLogDao.upsert(
                                CycleLogEntity(
                                    startEpochDay = startEpochDay,
                                    durationDays = clampedDuration,
                                ),
                            )
                        }
                    }
                }
            }
        }
        syncCyclePreferencesFromLogs()
    }

    override suspend fun updateDuration(logId: Long, durationDays: Int) {
        val clampedDuration = durationDays.coerceIn(2, 10)
        val existing = cycleLogDao.getById(logId) ?: return
        cycleLogDao.upsert(existing.copy(durationDays = clampedDuration))
        val updated = cycleLogDao.getAll().map { it.toDomain() }
        if (updated.firstOrNull()?.id == logId) {
            userPreferencesDataStore.setPeriodDurationDays(clampedDuration)
        }
    }

    override suspend fun updateLatestOrDefaultDuration(durationDays: Int) {
        val clampedDuration = durationDays.coerceIn(2, 10)
        database.withTransaction {
            val latest = cycleLogDao.getAll().firstOrNull()
            if (latest != null) {
                cycleLogDao.upsert(latest.copy(durationDays = clampedDuration))
            }
        }
        userPreferencesDataStore.setPeriodDurationDays(clampedDuration)
    }

    override suspend fun deleteLog(logId: Long) {
        cycleLogDao.deleteById(logId)
        syncCyclePreferencesFromLogs()
    }

    private suspend fun syncCyclePreferencesFromLogs() {
        val logs = cycleLogDao.getAll().map { it.toDomain() }
        val latest = logs.firstOrNull()
        userPreferencesDataStore.setLastPeriodStartEpochDay(latest?.startEpochDay)
        if (latest != null) {
            userPreferencesDataStore.setPeriodDurationDays(latest.durationDays)
        }
        CycleCalculator.computeAverageCycleLengthDays(logs)?.let { avgCycleLength ->
            userPreferencesDataStore.setCycleLengthDays(avgCycleLength)
        }
    }

    private fun CycleLogEntity.toDomain(): CycleLog = CycleLog(
        id = id,
        startEpochDay = startEpochDay,
        durationDays = durationDays,
        notes = notes,
        createdAtMillis = createdAtMillis,
    )
}
