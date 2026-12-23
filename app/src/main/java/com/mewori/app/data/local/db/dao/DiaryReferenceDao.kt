package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mewori.app.data.local.db.entity.DiaryReferenceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryReferenceDao {

    @Query("SELECT * FROM diary_references WHERE source_epoch_day = :epochDay ORDER BY created_at_millis DESC")
    fun observeOutgoing(epochDay: Long): Flow<List<DiaryReferenceEntity>>

    @Query("SELECT * FROM diary_references WHERE target_epoch_day = :epochDay ORDER BY source_epoch_day DESC")
    fun observeIncoming(epochDay: Long): Flow<List<DiaryReferenceEntity>>

    @Query(
        "SELECT id FROM diary_references " +
            "WHERE source_epoch_day = :sourceEpochDay AND target_epoch_day = :targetEpochDay " +
            "LIMIT 1",
    )
    suspend fun findIdByPair(sourceEpochDay: Long, targetEpochDay: Long): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DiaryReferenceEntity): Long

    @Query("DELETE FROM diary_references WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM diary_references WHERE source_epoch_day = :epochDay OR target_epoch_day = :epochDay")
    suspend fun deleteForDay(epochDay: Long)
}
