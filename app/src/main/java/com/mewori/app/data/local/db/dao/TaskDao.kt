package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.TaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    @Query(
        """
        SELECT * FROM tasks
        WHERE epoch_day = :epochDay
        ORDER BY is_completed ASC,
                 sort_order ASC,
                 CASE WHEN alarm_hour IS NULL THEN 1 ELSE 0 END ASC,
                 alarm_hour ASC,
                 alarm_minute ASC,
                 created_at_millis ASC
        """
    )
    fun observeByEpochDay(epochDay: Long): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT * FROM tasks
        WHERE epoch_day = :epochDay
        ORDER BY is_completed ASC, sort_order ASC, created_at_millis ASC
        """
    )
    suspend fun getByEpochDay(epochDay: Long): List<TaskEntity>

    @Query("SELECT * FROM tasks ORDER BY epoch_day DESC, created_at_millis DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT * FROM tasks
        WHERE epoch_day = :epochDay
           OR (repeat_rule != 'NONE' AND epoch_day <= :epochDay AND (repeat_end_epoch_day IS NULL OR repeat_end_epoch_day >= :epochDay))
        """
    )
    fun observeForDay(epochDay: Long): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT * FROM tasks
        WHERE (epoch_day BETWEEN :startEpochDay AND :endEpochDay)
           OR (repeat_rule != 'NONE' AND epoch_day <= :endEpochDay AND (repeat_end_epoch_day IS NULL OR repeat_end_epoch_day >= :startEpochDay))
        """
    )
    fun observeForRange(startEpochDay: Long, endEpochDay: Long): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT * FROM tasks
        WHERE epoch_day >= :fromEpochDay
           OR (repeat_rule != 'NONE' AND (repeat_end_epoch_day IS NULL OR repeat_end_epoch_day >= :fromEpochDay))
        """
    )
    fun observeFromDayOrRepeating(fromEpochDay: Long): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY epoch_day ASC, created_at_millis ASC")
    suspend fun getAll(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getById(taskId: Long): TaskEntity?

    @Query(
        """
        SELECT * FROM tasks
        WHERE alarm_enabled = 1
          AND (is_completed = 0 OR repeat_rule != 'NONE' OR is_checkable = 0)
          AND alarm_hour IS NOT NULL
          AND alarm_minute IS NOT NULL
        """
    )
    suspend fun getAllActiveAlarmTasks(): List<TaskEntity>

    @Query(
        """
        SELECT DISTINCT epoch_day FROM tasks
        WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    fun observeEpochDaysWithTasks(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM tasks WHERE sound_uri = :soundUri AND id != :excludeTaskId")
    suspend fun countTasksUsingSound(soundUri: String, excludeTaskId: Long): Int

    @Upsert
    suspend fun upsert(task: TaskEntity): Long

    @Query("UPDATE tasks SET is_completed = :completed WHERE id = :taskId")
    suspend fun setCompleted(taskId: Long, completed: Boolean)

    @Query("SELECT COALESCE(MAX(sort_order), -1) FROM tasks WHERE epoch_day = :epochDay")
    suspend fun getMaxSortOrderForDay(epochDay: Long): Int

    @Query("SELECT * FROM tasks WHERE epoch_day = :epochDay OR (repeat_rule != 'NONE' AND epoch_day <= :epochDay)")
    suspend fun getCandidatesForDay(epochDay: Long): List<TaskEntity>

    @Query("UPDATE tasks SET sort_order = :sortOrder WHERE id = :taskId")
    suspend fun updateSortOrder(taskId: Long, sortOrder: Int)

    @Query("UPDATE tasks SET repeat_end_epoch_day = :endEpochDay WHERE id = :taskId")
    suspend fun updateRepeatEndEpochDay(taskId: Long, endEpochDay: Long?)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: Long)
}
