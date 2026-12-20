package com.mewori.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.dao.DailyPageDao
import com.mewori.app.data.local.db.entity.DailyPageEntity
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DailyPage
import com.mewori.app.domain.repository.DailyPageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DailyPageRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val database: MeworiDatabase,
    private val dailyPageDao: DailyPageDao,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : DailyPageRepository {

    override fun observePage(epochDay: Long): Flow<DailyPage> {
        val defaultPageStyleFlow = userPreferencesDataStore.preferencesFlow
            .map { prefs -> prefs.defaultTemplateId to prefs.defaultFontAssetName }
            .distinctUntilChanged()
        return combine(
            dailyPageDao.observeByEpochDay(epochDay),
            defaultPageStyleFlow,
        ) { entity, (defaultTemplateId, defaultFontAssetName) ->
            if (entity != null) {
                DailyPage(
                    epochDay = entity.epochDay,
                    templateId = entity.templateId,
                    fontAssetName = entity.fontAssetName,
                    backgroundImageUri = entity.backgroundImageUri,
                    noteText = entity.noteText,
                    mood = entity.mood,
                    updatedAtMillis = entity.updatedAtMillis,
                )
            } else {
                DailyPage(
                    epochDay = epochDay,
                    templateId = defaultTemplateId,
                    fontAssetName = defaultFontAssetName,
                )
            }
        }.distinctUntilChanged()
    }

    override fun observeAllPages(): Flow<List<DailyPage>> {
        return dailyPageDao.observeAll().map { entities ->
            entities.map { entity ->
                DailyPage(
                    epochDay = entity.epochDay,
                    templateId = entity.templateId,
                    fontAssetName = entity.fontAssetName,
                    backgroundImageUri = entity.backgroundImageUri,
                    noteText = entity.noteText,
                    mood = entity.mood,
                    updatedAtMillis = entity.updatedAtMillis,
                )
            }
        }
    }

    override fun observeMoodsInRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<Map<Long, DailyMood>> {
        return dailyPageDao.observeMoodsInRange(startEpochDay, endEpochDay).map { list ->
            buildMap {
                list.forEach { tuple ->
                    val parsed = DailyMood.fromId(tuple.mood)
                    if (parsed != null) {
                        put(tuple.epochDay, parsed)
                    }
                }
            }
        }
    }

    override suspend fun updateNoteText(epochDay: Long, noteText: String) {
        updatePage(epochDay) { it.copy(noteText = noteText) }
    }

    override suspend fun updateTemplate(epochDay: Long, templateId: String) {
        updatePage(epochDay) { it.copy(templateId = templateId) }
    }

    override suspend fun updateBackgroundImage(epochDay: Long, imagePath: String?) {
        var previousPath: String? = null
        updatePage(epochDay) { current ->
            previousPath = current.backgroundImageUri
            current.copy(backgroundImageUri = imagePath)
        }
        val pathToDelete = previousPath
        if (pathToDelete != null && pathToDelete != imagePath) {
            LocalPhotoStorage.deleteLocalImage(appContext, pathToDelete)
        }
    }

    override suspend fun updateFontAsset(epochDay: Long, fontAssetName: String?) {
        updatePage(epochDay) { it.copy(fontAssetName = fontAssetName) }
    }

    override suspend fun updateMood(epochDay: Long, moodId: String?) {
        updatePage(epochDay) { it.copy(mood = moodId) }
    }

    private suspend fun updatePage(
        epochDay: Long,
        transform: (DailyPageEntity) -> DailyPageEntity,
    ) {
        val defaultPrefs = if (dailyPageDao.getByEpochDay(epochDay) == null) {
            userPreferencesDataStore.preferencesFlow.first()
        } else {
            null
        }
        database.withTransaction {
            val existing = dailyPageDao.getByEpochDay(epochDay)
            val base = if (existing != null) {
                existing
            } else {
                val prefs = defaultPrefs ?: userPreferencesDataStore.preferencesFlow.first()
                DailyPageEntity(
                    epochDay = epochDay,
                    templateId = prefs.defaultTemplateId,
                    fontAssetName = prefs.defaultFontAssetName,
                )
            }
            dailyPageDao.upsert(
                transform(base).copy(updatedAtMillis = System.currentTimeMillis()),
            )
        }
    }
}
