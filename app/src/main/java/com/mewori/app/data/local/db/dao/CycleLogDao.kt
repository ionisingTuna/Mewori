package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.CycleLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CycleLogDao {

    @Query("SELECT * FROM cycle_logs ORDER BY start_epoch_day DESC")
    fun observeAll(): Flow<List<CycleLogEntity>>

    @Query("SELECT * FROM cycle_logs ORDER BY start_epoch_day DESC")
    suspend fun getAll(): List<CycleLogEntity>

    @Query("SELECT * FROM cycle_logs WHERE start_epoch_day = :startEpochDay LIMIT 1")
    suspend fun getByStartEpochDay(startEpochDay: Long): CycleLogEntity?

    @Query("SELECT * FROM cycle_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CycleLogEntity?

    @Upsert
    suspend fun upsert(entity: CycleLogEntity): Long

    @Query("DELETE FROM cycle_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}
