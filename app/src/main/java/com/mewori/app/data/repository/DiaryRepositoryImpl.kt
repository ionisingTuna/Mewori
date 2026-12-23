package com.mewori.app.data.repository

import androidx.room.withTransaction
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.dao.DiaryEntryDao
import com.mewori.app.data.local.db.dao.DiaryExtraPageDao
import com.mewori.app.data.local.db.dao.DiaryReferenceDao
import com.mewori.app.data.local.db.entity.DiaryEntryEntity
import com.mewori.app.data.local.db.entity.DiaryExtraPageEntity
import com.mewori.app.data.local.db.entity.DiaryReferenceEntity
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.DiaryExtraPage
import com.mewori.app.domain.model.DiaryReference
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.DiaryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiaryRepositoryImpl @Inject constructor(
    private val database: MeworiDatabase,
    private val diaryEntryDao: DiaryEntryDao,
    private val diaryExtraPageDao: DiaryExtraPageDao,
    private val diaryReferenceDao: DiaryReferenceDao,
    private val dailyPageRepository: DailyPageRepository,
) : DiaryRepository {

    override fun observeAllEntries(): Flow<List<DiaryEntry>> {
        return combine(
            diaryEntryDao.observeAll().distinctUntilChanged(),
            diaryExtraPageDao.observeAll().distinctUntilChanged(),
        ) { entries, extraPages ->
            val byDay = LinkedHashMap<Long, DiaryEntry>(entries.size)
            entries.forEach { entity ->
                byDay[entity.epochDay] = entity.toDomain()
            }
            extraPages
                .groupBy { it.epochDay }
                .forEach { (day, pages) ->
                    val firstNonBlank = pages.firstOrNull { it.content.isNotBlank() } ?: return@forEach
                    if (!byDay.containsKey(day)) {
                        val minUpdated = pages.minOf { it.updatedAtMillis }
                        val maxUpdated = pages.maxOf { it.updatedAtMillis }
                        byDay[day] = DiaryEntry(
                            epochDay = day,
                            title = "",
                            content = firstNonBlank.content,
                            mood = null,
                            createdAtMillis = minUpdated,
                            updatedAtMillis = maxUpdated,
                        )
                    }
                }
            byDay.values.sortedByDescending { it.epochDay }
        }.distinctUntilChanged()
    }

    override fun observeEntry(epochDay: Long): Flow<DiaryEntry?> {
        return diaryEntryDao.observeByEpochDay(epochDay).map { it?.toDomain() }
    }

    override fun observeExtraPages(epochDay: Long): Flow<List<DiaryExtraPage>> {
        return diaryExtraPageDao.observeByEpochDay(epochDay).map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun observeOutgoingReferences(epochDay: Long): Flow<List<DiaryReference>> {
        return diaryReferenceDao.observeOutgoing(epochDay).map { list ->
            list.map { it.toDomain() }
        }
    }

    override fun observeIncomingReferences(epochDay: Long): Flow<List<DiaryReference>> {
        return diaryReferenceDao.observeIncoming(epochDay).map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun addReference(
        sourceEpochDay: Long,
        targetEpochDay: Long,
        note: String,
    ): Long {
        if (sourceEpochDay == targetEpochDay) return -1L
        return database.withTransaction {
            val existingId = diaryReferenceDao.findIdByPair(sourceEpochDay, targetEpochDay)
            if (existingId != null) return@withTransaction existingId
            diaryReferenceDao.insert(
                DiaryReferenceEntity(
                    sourceEpochDay = sourceEpochDay,
                    targetEpochDay = targetEpochDay,
                    note = note.trim(),
                ),
            )
        }
    }

    override suspend fun deleteReference(id: Long) {
        diaryReferenceDao.deleteById(id)
    }

    override suspend fun saveEntry(entry: DiaryEntry) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existing = diaryEntryDao.getByEpochDay(entry.epochDay)
            if (entry.isBlank) {
                diaryEntryDao.deleteByEpochDay(entry.epochDay)
                if (existing?.mood != null) {
                    dailyPageRepository.updateMood(entry.epochDay, null)
                }
                return@withTransaction
            }
            val newMoodId = entry.mood?.id
            diaryEntryDao.upsert(
                DiaryEntryEntity(
                    epochDay = entry.epochDay,
                    title = entry.title,
                    content = entry.content,
                    mood = newMoodId,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                ),
            )
            if (newMoodId != null && (existing == null || existing.mood != newMoodId)) {
                dailyPageRepository.updateMood(entry.epochDay, newMoodId)
            } else if (existing?.mood != null && newMoodId == null) {
                dailyPageRepository.updateMood(entry.epochDay, null)
            }
        }
    }

    override suspend fun addExtraPage(epochDay: Long): Int {
        return database.withTransaction {
            val nextIndex = diaryExtraPageDao.getMaxPageIndex(epochDay) + 1
            diaryExtraPageDao.upsert(
                DiaryExtraPageEntity(
                    epochDay = epochDay,
                    pageIndex = nextIndex,
                    content = "",
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
            nextIndex
        }
    }

    override suspend fun saveExtraPageContent(epochDay: Long, pageIndex: Int, content: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val existing = diaryExtraPageDao.getByDayAndIndex(epochDay, pageIndex) ?: return@withTransaction
            diaryExtraPageDao.upsert(
                DiaryExtraPageEntity(
                    id = existing.id,
                    epochDay = epochDay,
                    pageIndex = pageIndex,
                    content = content,
                    updatedAtMillis = now,
                ),
            )
        }
    }

    override suspend fun deleteExtraPage(epochDay: Long, pageIndex: Int) {
        diaryExtraPageDao.deleteByDayAndIndex(epochDay, pageIndex)
    }

    override suspend fun deleteEntry(epochDay: Long) {
        database.withTransaction {
            diaryEntryDao.deleteByEpochDay(epochDay)
            diaryExtraPageDao.deleteAllForDay(epochDay)
            diaryReferenceDao.deleteForDay(epochDay)
            dailyPageRepository.updateMood(epochDay, null)
        }
    }

    private fun DiaryExtraPageEntity.toDomain(): DiaryExtraPage {
        return DiaryExtraPage(
            id = id,
            epochDay = epochDay,
            pageIndex = pageIndex,
            content = content,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun DiaryEntryEntity.toDomain(): DiaryEntry {
        return DiaryEntry(
            epochDay = epochDay,
            title = title,
            content = content,
            mood = DailyMood.fromId(mood),
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun DiaryReferenceEntity.toDomain(): DiaryReference {
        return DiaryReference(
            id = id,
            sourceEpochDay = sourceEpochDay,
            targetEpochDay = targetEpochDay,
            note = note,
            createdAtMillis = createdAtMillis,
        )
    }
}
