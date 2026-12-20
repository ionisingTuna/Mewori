package com.mewori.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.dao.ExtraPageDao
import com.mewori.app.data.local.db.dao.MediaAttachmentDao
import com.mewori.app.data.local.db.dao.PageDrawingDao
import com.mewori.app.data.local.db.dao.StickerPlacementDao
import com.mewori.app.data.local.db.dao.VoiceNoteDao
import com.mewori.app.data.local.db.entity.ExtraPageEntity
import com.mewori.app.data.local.db.entity.MediaAttachmentEntity
import com.mewori.app.data.local.db.entity.PageDrawingEntity
import com.mewori.app.data.local.db.entity.StickerPlacementEntity
import com.mewori.app.data.local.db.entity.VoiceNoteEntity
import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.ExtraPage
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.domain.model.PlacedSticker
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.domain.repository.ExtraPageRepository
import com.mewori.app.domain.repository.MediaAttachmentRepository
import com.mewori.app.domain.repository.PageDrawingRepository
import com.mewori.app.domain.repository.StickerRepository
import com.mewori.app.domain.repository.VoiceNoteRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PageDrawingRepositoryImpl @Inject constructor(
    private val pageDrawingDao: PageDrawingDao,
) : PageDrawingRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeStrokes(epochDay: Long): Flow<List<DrawingStroke>> {
        return pageDrawingDao.observeByEpochDay(epochDay).map { entity ->
            if (entity == null || entity.strokesJson.isBlank()) {
                emptyList()
            } else {
                runCatching {
                    json.decodeFromString<List<DrawingStroke>>(entity.strokesJson)
                }.getOrDefault(emptyList())
            }
        }
    }

    override suspend fun saveStrokes(epochDay: Long, strokes: List<DrawingStroke>) {
        if (strokes.isEmpty()) {
            pageDrawingDao.deleteByEpochDay(epochDay)
        } else {
            val encoded = json.encodeToString(strokes)
            pageDrawingDao.upsert(
                PageDrawingEntity(
                    epochDay = epochDay,
                    strokesJson = encoded,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }
}

@Singleton
class StickerRepositoryImpl @Inject constructor(
    private val stickerPlacementDao: StickerPlacementDao,
) : StickerRepository {

    override fun observeStickers(
        epochDay: Long,
        surfaceType: com.mewori.app.domain.model.StickerSurfaceType,
    ): Flow<List<PlacedSticker>> {
        return stickerPlacementDao.observeByEpochDayAndSurface(epochDay, surfaceType.name).map { entities ->
            entities.map { entity ->
                PlacedSticker(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    surfaceType = com.mewori.app.domain.model.StickerSurfaceType.fromName(entity.surfaceType),
                    stickerId = entity.stickerId,
                    normalizedX = entity.normalizedX,
                    normalizedY = entity.normalizedY,
                    scale = entity.scale,
                    rotationDegrees = entity.rotationDegrees,
                    flipX = entity.flipX,
                )
            }
        }
    }

    override suspend fun saveSticker(sticker: PlacedSticker): Long {
        val upsertedId = stickerPlacementDao.upsert(
            StickerPlacementEntity(
                id = sticker.id,
                epochDay = sticker.epochDay,
                pageIndex = sticker.pageIndex,
                surfaceType = sticker.surfaceType.name,
                stickerId = sticker.stickerId,
                normalizedX = sticker.normalizedX,
                normalizedY = sticker.normalizedY,
                scale = sticker.scale,
                rotationDegrees = sticker.rotationDegrees,
                flipX = sticker.flipX,
            ),
        )
        return if (upsertedId > 0L) upsertedId else sticker.id
    }

    override suspend fun deleteSticker(id: Long) {
        stickerPlacementDao.deleteById(id)
    }

    override suspend fun deleteStickersForPage(
        epochDay: Long,
        pageIndex: Int,
        surfaceType: com.mewori.app.domain.model.StickerSurfaceType,
    ) {
        stickerPlacementDao.deleteByPage(epochDay, pageIndex, surfaceType.name)
    }
}

@Singleton
class VoiceNoteRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val database: MeworiDatabase,
    private val voiceNoteDao: VoiceNoteDao,
) : VoiceNoteRepository {

    override fun observeAllVoiceNotes(): Flow<List<VoiceNoteItem>> {
        return voiceNoteDao.observeAll().map { entities ->
            entities.map { entity ->
                VoiceNoteItem(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    title = entity.title,
                    filePath = entity.filePath,
                    durationMillis = entity.durationMillis,
                    createdAtMillis = entity.createdAtMillis,
                )
            }
        }
    }

    override fun observeVoiceNotes(epochDay: Long): Flow<List<VoiceNoteItem>> {
        return voiceNoteDao.observeByEpochDay(epochDay).map { entities ->
            entities.map { entity ->
                VoiceNoteItem(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    title = entity.title,
                    filePath = entity.filePath,
                    durationMillis = entity.durationMillis,
                    createdAtMillis = entity.createdAtMillis,
                )
            }
        }
    }

    override suspend fun addVoiceNote(item: VoiceNoteItem): Long {
        return voiceNoteDao.insert(
            VoiceNoteEntity(
                epochDay = item.epochDay,
                pageIndex = item.pageIndex,
                title = item.title,
                filePath = item.filePath,
                durationMillis = item.durationMillis,
                createdAtMillis = item.createdAtMillis,
            ),
        )
    }

    override suspend fun deleteVoiceNote(item: VoiceNoteItem) {
        voiceNoteDao.deleteById(item.id)
        LocalPhotoStorage.deleteLocalFiles(appContext, item.filePath)
    }

    override suspend fun deleteVoiceNotesForPage(epochDay: Long, pageIndex: Int) {
        val paths = database.withTransaction {
            val items = voiceNoteDao.getByPage(epochDay, pageIndex)
            voiceNoteDao.deleteByPage(epochDay, pageIndex)
            items.map { it.filePath }
        }
        if (paths.isNotEmpty()) {
            LocalPhotoStorage.deleteLocalFiles(appContext, *paths.toTypedArray())
        }
    }
}

@Singleton
class ExtraPageRepositoryImpl @Inject constructor(
    private val database: MeworiDatabase,
    private val extraPageDao: ExtraPageDao,
) : ExtraPageRepository {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeExtraPages(epochDay: Long): Flow<List<ExtraPage>> {
        return extraPageDao.observeByEpochDay(epochDay).map { entities ->
            entities.map { entity ->
                val strokes = if (entity.strokesJson.isBlank()) {
                    emptyList()
                } else {
                    runCatching {
                        json.decodeFromString<List<DrawingStroke>>(entity.strokesJson)
                    }.getOrDefault(emptyList())
                }
                ExtraPage(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    noteText = entity.noteText,
                    strokes = strokes,
                    updatedAtMillis = entity.updatedAtMillis,
                )
            }
        }
    }

    override suspend fun addNewPage(epochDay: Long): Int = database.withTransaction {
        val nextIndex = extraPageDao.getMaxPageIndex(epochDay) + 1
        extraPageDao.upsert(
            ExtraPageEntity(
                epochDay = epochDay,
                pageIndex = nextIndex,
                noteText = "",
                strokesJson = "[]",
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
        nextIndex
    }

    override suspend fun updateNoteText(epochDay: Long, pageIndex: Int, noteText: String) {
        database.withTransaction {
            val existing = extraPageDao.getPage(epochDay, pageIndex) ?: return@withTransaction
            extraPageDao.upsert(
                existing.copy(
                    noteText = noteText,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun saveStrokes(epochDay: Long, pageIndex: Int, strokes: List<DrawingStroke>) {
        val encoded = json.encodeToString(strokes)
        database.withTransaction {
            val existing = extraPageDao.getPage(epochDay, pageIndex) ?: return@withTransaction
            extraPageDao.upsert(
                existing.copy(
                    strokesJson = encoded,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun deletePage(epochDay: Long, pageIndex: Int) {
        extraPageDao.deletePage(epochDay, pageIndex)
    }
}

@Singleton
class MediaAttachmentRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val database: MeworiDatabase,
    private val mediaAttachmentDao: MediaAttachmentDao,
) : MediaAttachmentRepository {

    override fun observeAllAttachments(): Flow<List<MediaAttachment>> {
        return mediaAttachmentDao.observeAll().map { entities ->
            entities.map { entity ->
                MediaAttachment(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    type = MediaType.fromRaw(entity.mediaType),
                    filePath = entity.filePath,
                    thumbnailPath = entity.thumbnailPath,
                    caption = entity.caption,
                    createdAtMillis = entity.createdAtMillis,
                )
            }
        }
    }

    override fun observeAttachments(epochDay: Long): Flow<List<MediaAttachment>> {
        return mediaAttachmentDao.observeByEpochDay(epochDay).map { entities ->
            entities.map { entity ->
                MediaAttachment(
                    id = entity.id,
                    epochDay = entity.epochDay,
                    pageIndex = entity.pageIndex,
                    type = MediaType.fromRaw(entity.mediaType),
                    filePath = entity.filePath,
                    thumbnailPath = entity.thumbnailPath,
                    caption = entity.caption,
                    createdAtMillis = entity.createdAtMillis,
                )
            }
        }
    }

    override suspend fun addAttachment(item: MediaAttachment): Long {
        return mediaAttachmentDao.insert(
            MediaAttachmentEntity(
                epochDay = item.epochDay,
                pageIndex = item.pageIndex,
                mediaType = item.type.name,
                filePath = item.filePath,
                thumbnailPath = item.thumbnailPath,
                caption = item.caption,
                createdAtMillis = item.createdAtMillis,
            ),
        )
    }

    override suspend fun updateCaption(id: Long, caption: String) {
        mediaAttachmentDao.updateCaption(id, caption.trim())
    }

    override suspend fun deleteAttachment(item: MediaAttachment) {
        mediaAttachmentDao.deleteById(item.id)
        LocalPhotoStorage.deleteLocalFiles(appContext, item.filePath, item.thumbnailPath)
    }

    override suspend fun deleteAttachmentsForPage(epochDay: Long, pageIndex: Int) {
        val paths = database.withTransaction {
            val items = mediaAttachmentDao.getByPage(epochDay, pageIndex)
            mediaAttachmentDao.deleteByPage(epochDay, pageIndex)
            items.flatMap { listOfNotNull(it.filePath, it.thumbnailPath) }
        }
        if (paths.isNotEmpty()) {
            LocalPhotoStorage.deleteLocalFiles(appContext, *paths.toTypedArray())
        }
    }
}
