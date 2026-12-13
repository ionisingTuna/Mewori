package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.mewori.app.data.local.db.entity.MediaAttachmentEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaAttachmentDao {

    @Query("SELECT * FROM media_attachments ORDER BY epoch_day DESC, created_at_millis DESC")
    fun observeAll(): Flow<List<MediaAttachmentEntity>>

    @Query("SELECT * FROM media_attachments WHERE epoch_day = :epochDay ORDER BY created_at_millis ASC")
    fun observeByEpochDay(epochDay: Long): Flow<List<MediaAttachmentEntity>>

    @Query(
        """
        SELECT DISTINCT epoch_day FROM media_attachments
        WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    fun observeEpochDaysWithMedia(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<Long>>

    @Query("SELECT * FROM media_attachments WHERE epoch_day = :epochDay AND page_index = :pageIndex")
    suspend fun getByPage(epochDay: Long, pageIndex: Int): List<MediaAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MediaAttachmentEntity): Long

    @Query("UPDATE media_attachments SET caption = :caption WHERE id = :id")
    suspend fun updateCaption(id: Long, caption: String)

    @Query("DELETE FROM media_attachments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM media_attachments WHERE epoch_day = :epochDay AND page_index = :pageIndex")
    suspend fun deleteByPage(epochDay: Long, pageIndex: Int)
}
