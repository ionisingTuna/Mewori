package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.TaskCompletionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskCompletionDao {

    @Query("SELECT task_id FROM task_completions WHERE epoch_day = :epochDay")
    fun observeCompletedTaskIdsForDay(epochDay: Long): Flow<List<Long>>

    @Query("SELECT task_id FROM task_completions WHERE epoch_day = :epochDay")
    suspend fun getCompletedTaskIdsForDay(epochDay: Long): List<Long>

    @Query("SELECT * FROM task_completions")
    fun observeAll(): Flow<List<TaskCompletionEntity>>

    @Query("SELECT * FROM task_completions WHERE epoch_day >= :fromEpochDay")
    fun observeFromDay(fromEpochDay: Long): Flow<List<TaskCompletionEntity>>

    @Query("SELECT * FROM task_completions WHERE epoch_day >= :fromEpochDay")
    suspend fun getFromDay(fromEpochDay: Long): List<TaskCompletionEntity>

    @Query("SELECT epoch_day FROM task_completions WHERE task_id = :taskId AND epoch_day >= :fromEpochDay")
    suspend fun getCompletedEpochDaysForTaskFrom(taskId: Long, fromEpochDay: Long): List<Long>

    @Upsert
    suspend fun upsert(entity: TaskCompletionEntity)

    @Query("DELETE FROM task_completions WHERE task_id = :taskId AND epoch_day = :epochDay")
    suspend fun deleteForDay(taskId: Long, epochDay: Long)

    @Query("DELETE FROM task_completions WHERE task_id = :taskId")
    suspend fun deleteForTask(taskId: Long)
}
