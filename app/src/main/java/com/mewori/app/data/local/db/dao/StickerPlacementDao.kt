package com.mewori.app.data.local.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mewori.app.data.local.db.entity.StickerPlacementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StickerPlacementDao {

    @Query(
        "SELECT * FROM sticker_placements WHERE epoch_day = :epochDay AND surface_type = :surfaceType ORDER BY id ASC",
    )
    fun observeByEpochDayAndSurface(epochDay: Long, surfaceType: String): Flow<List<StickerPlacementEntity>>

    @Query(
        """
        SELECT DISTINCT epoch_day FROM sticker_placements
        WHERE epoch_day BETWEEN :startEpochDay AND :endEpochDay
        """
    )
    fun observeEpochDaysWithStickers(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<Long>>

    @Upsert
    suspend fun upsert(entity: StickerPlacementEntity): Long

    @Query("DELETE FROM sticker_placements WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query(
        "DELETE FROM sticker_placements WHERE epoch_day = :epochDay AND page_index = :pageIndex AND surface_type = :surfaceType",
    )
    suspend fun deleteByPage(epochDay: Long, pageIndex: Int, surfaceType: String = "DAILY_PAGE")
}
