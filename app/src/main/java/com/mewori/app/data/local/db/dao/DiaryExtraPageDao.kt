package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.DiaryExtraPageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryExtraPageDao {

    @Query("SELECT * FROM diary_extra_pages ORDER BY epoch_day DESC, page_index ASC")
    fun observeAll(): Flow<List<DiaryExtraPageEntity>>

    @Query("SELECT * FROM diary_extra_pages WHERE epoch_day = :epochDay ORDER BY page_index ASC")
    fun observeByEpochDay(epochDay: Long): Flow<List<DiaryExtraPageEntity>>

    @Query("SELECT * FROM diary_extra_pages WHERE epoch_day = :epochDay ORDER BY page_index ASC")
    suspend fun getByEpochDay(epochDay: Long): List<DiaryExtraPageEntity>

    @Query("SELECT * FROM diary_extra_pages WHERE epoch_day = :epochDay AND page_index = :pageIndex LIMIT 1")
    suspend fun getByDayAndIndex(epochDay: Long, pageIndex: Int): DiaryExtraPageEntity?

    @Query("SELECT COALESCE(MAX(page_index), 0) FROM diary_extra_pages WHERE epoch_day = :epochDay")
    suspend fun getMaxPageIndex(epochDay: Long): Int

    @Upsert
    suspend fun upsert(entity: DiaryExtraPageEntity): Long

    @Query("DELETE FROM diary_extra_pages WHERE epoch_day = :epochDay AND page_index = :pageIndex")
    suspend fun deleteByDayAndIndex(epochDay: Long, pageIndex: Int)

    @Query(
        "SELECT DISTINCT epoch_day FROM diary_extra_pages " +
            "WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay " +
            "AND TRIM(content) != ''",
    )
    fun observeEpochDaysWithDiaryExtraPages(startEpochDay: Long, endEpochDay: Long): Flow<List<Long>>

    @Query("DELETE FROM diary_extra_pages WHERE epoch_day = :epochDay")
    suspend fun deleteAllForDay(epochDay: Long)
}
