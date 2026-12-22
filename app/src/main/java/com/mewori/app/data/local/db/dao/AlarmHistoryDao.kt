package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.mewori.app.data.local.db.entity.AlarmHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AlarmHistoryDao {

    @Query("SELECT * FROM alarm_history ORDER BY triggered_at_millis DESC LIMIT 200")
    fun observeAll(): Flow<List<AlarmHistoryEntity>>

    @Query("SELECT COUNT(*) FROM alarm_history WHERE is_read = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM alarm_history WHERE task_id = :taskId AND epoch_day = :epochDay")
    suspend fun countForTaskOnDay(taskId: Long, epochDay: Long): Int

    @Insert
    suspend fun insert(entry: AlarmHistoryEntity): Long

    @Query("UPDATE alarm_history SET status = :status, is_read = :isRead WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, isRead: Boolean)

    @Query("UPDATE alarm_history SET is_read = 1 WHERE is_read = 0")
    suspend fun markAllAsRead()

    @Query("DELETE FROM alarm_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM alarm_history")
    suspend fun clearAll()
}
