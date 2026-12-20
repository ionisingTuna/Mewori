package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.TaskExclusionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskExclusionDao {

    @Query("SELECT task_id FROM task_exclusions WHERE epoch_day = :epochDay")
    fun observeExcludedTaskIdsForDay(epochDay: Long): Flow<List<Long>>

    @Query("SELECT * FROM task_exclusions WHERE epoch_day >= :fromEpochDay")
    fun observeFromDay(fromEpochDay: Long): Flow<List<TaskExclusionEntity>>

    @Query("SELECT * FROM task_exclusions WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay")
    fun observeForRange(startEpochDay: Long, endEpochDay: Long): Flow<List<TaskExclusionEntity>>

    @Query("SELECT epoch_day FROM task_exclusions WHERE task_id = :taskId")
    suspend fun getExcludedEpochDaysForTask(taskId: Long): List<Long>

    @Query("SELECT * FROM task_exclusions")
    suspend fun getAll(): List<TaskExclusionEntity>

    @Upsert
    suspend fun upsert(entity: TaskExclusionEntity)

    @Query("DELETE FROM task_exclusions WHERE task_id = :taskId")
    suspend fun deleteForTask(taskId: Long)
}
