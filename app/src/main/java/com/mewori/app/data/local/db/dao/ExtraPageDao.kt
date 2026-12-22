package com.mewori.app.data.local.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.ExtraPageEntity
import kotlinx.coroutines.flow.Flow

data class ExtraPageSearchRow(
    @ColumnInfo(name = "id")
    val id: Long,
    @ColumnInfo(name = "epoch_day")
    val epochDay: Long,
    @ColumnInfo(name = "note_text")
    val noteText: String,
)

@Dao
interface ExtraPageDao {

    @Query("SELECT * FROM extra_pages WHERE epoch_day = :epochDay ORDER BY page_index ASC")
    fun observeByEpochDay(epochDay: Long): Flow<List<ExtraPageEntity>>

    @Query("SELECT * FROM extra_pages ORDER BY epoch_day DESC, page_index ASC")
    fun observeAll(): Flow<List<ExtraPageEntity>>

    @Query(
        """
        SELECT id, epoch_day, note_text FROM extra_pages
        WHERE TRIM(note_text) != ''
        ORDER BY epoch_day DESC, page_index ASC
        """,
    )
    fun observeSearchRows(): Flow<List<ExtraPageSearchRow>>

    @Query("SELECT * FROM extra_pages WHERE epoch_day = :epochDay AND page_index = :pageIndex LIMIT 1")
    suspend fun getPage(epochDay: Long, pageIndex: Int): ExtraPageEntity?

    @Query("SELECT COALESCE(MAX(page_index), 0) FROM extra_pages WHERE epoch_day = :epochDay")
    suspend fun getMaxPageIndex(epochDay: Long): Int

    @Query(
        """
        SELECT DISTINCT epoch_day FROM extra_pages
        WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay
          AND (TRIM(note_text) != '' OR (TRIM(strokes_json) != '' AND TRIM(strokes_json) != '[]'))
        """
    )
    fun observeEpochDaysWithExtraPages(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<Long>>

    @Upsert
    suspend fun upsert(entity: ExtraPageEntity): Long

    @Query("DELETE FROM extra_pages WHERE epoch_day = :epochDay AND page_index = :pageIndex")
    suspend fun deletePage(epochDay: Long, pageIndex: Int)
}
