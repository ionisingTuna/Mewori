package com.mewori.app.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.entity.DiaryEntryEntity
import com.mewori.app.data.local.db.entity.MediaAttachmentEntity
import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.PenToolType
import com.mewori.app.domain.model.PlacedSticker
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.StrokePoint
import com.mewori.app.domain.model.TaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RepositoryAndCalendarInstrumentedTest {

    @Test
    fun roomUpsertUpdate_repositoriesReturnPersistedId() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MeworiDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val prefsFile = File(context.cacheDir, "task_repo_test_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { prefsFile }
        val userPrefs = UserPreferencesDataStore(context, dataStore)
        val taskRepo = TaskRepositoryImpl(
            context,
            db,
            db.taskDao(),
            db.taskCompletionDao(),
            db.taskExclusionDao(),
            userPrefs,
        )
        val specialDayRepo = SpecialDayRepositoryImpl(context, db.specialDayDao())
        val stickerRepo = StickerRepositoryImpl(db.stickerPlacementDao())

        try {
            val insertedTaskId = taskRepo.saveTask(TaskItem(epochDay = 20200L, title = "Initial task"))
            assertTrue(insertedTaskId > 0L)
            val updatedTaskId = taskRepo.saveTask(
                TaskItem(id = insertedTaskId, epochDay = 20200L, title = "Updated task"),
            )
            assertEquals(insertedTaskId, updatedTaskId)

            val insertedDayId = specialDayRepo.save(SpecialDay(epochDay = 20200L, title = "Initial day"))
            assertTrue(insertedDayId > 0L)
            val updatedDayId = specialDayRepo.save(
                SpecialDay(id = insertedDayId, epochDay = 20200L, title = "Updated day"),
            )
            assertEquals(insertedDayId, updatedDayId)

            val insertedStickerId = stickerRepo.saveSticker(
                PlacedSticker(epochDay = 20200L, stickerId = "cat_sakura"),
            )
            assertTrue(insertedStickerId > 0L)
            val updatedStickerId = stickerRepo.saveSticker(
                PlacedSticker(id = insertedStickerId, epochDay = 20200L, stickerId = "cat_sakura", scale = 1.4f),
            )
            assertEquals(insertedStickerId, updatedStickerId)
        } finally {
            scope.cancel()
            db.close()
            prefsFile.delete()
        }
    }

    @Test
    fun deletedExtraPage_isNotResurrectedByLateNoteOrStrokeWrites() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MeworiDatabase::class.java).build()
        val extraPageRepo = ExtraPageRepositoryImpl(db, db.extraPageDao())

        try {
            val pageIndex = extraPageRepo.addNewPage(20200L)
            assertEquals(1, extraPageRepo.observeExtraPages(20200L).first().size)

            extraPageRepo.deletePage(20200L, pageIndex)
            extraPageRepo.updateNoteText(20200L, pageIndex, "late note flush")
            extraPageRepo.saveStrokes(
                epochDay = 20200L,
                pageIndex = pageIndex,
                strokes = listOf(
                    DrawingStroke(
                        id = 1L,
                        tool = PenToolType.PEN,
                        colorArgb = 0xFF000000L,
                        strokeWidthDp = 4f,
                        alpha = 1f,
                        points = listOf(StrokePoint(0.2f, 0.3f)),
                    ),
                ),
            )

            assertTrue(extraPageRepo.observeExtraPages(20200L).first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun calendarActiveEpochDays_includesExtraPagesMediaStickersAndDiaryEntries() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MeworiDatabase::class.java).build()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val prefsFile = File(context.cacheDir, "calendar_repo_test_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { prefsFile }
        val userPrefs = UserPreferencesDataStore(context, dataStore)

        val taskRepo = TaskRepositoryImpl(
            context,
            db,
            db.taskDao(),
            db.taskCompletionDao(),
            db.taskExclusionDao(),
            userPrefs,
        )
        val extraPageRepo = ExtraPageRepositoryImpl(db, db.extraPageDao())
        val stickerRepo = StickerRepositoryImpl(db.stickerPlacementDao())
        val calendarRepo = CalendarRepositoryImpl(
            dailyPageDao = db.dailyPageDao(),
            taskRepository = taskRepo,
            pageDrawingDao = db.pageDrawingDao(),
            voiceNoteDao = db.voiceNoteDao(),
            extraPageDao = db.extraPageDao(),
            mediaAttachmentDao = db.mediaAttachmentDao(),
            stickerPlacementDao = db.stickerPlacementDao(),
            diaryEntryDao = db.diaryEntryDao(),
            diaryExtraPageDao = db.diaryExtraPageDao(),
            userPreferencesDataStore = userPrefs,
        )

        try {
            val extraIdx = extraPageRepo.addNewPage(20301L)
            extraPageRepo.updateNoteText(20301L, extraIdx, "Extra page text")

            db.mediaAttachmentDao().insert(
                MediaAttachmentEntity(
                    epochDay = 20302L,
                    mediaType = "PHOTO",
                    filePath = "/tmp/fake_photo.jpg",
                ),
            )
            stickerRepo.saveSticker(PlacedSticker(epochDay = 20303L, stickerId = "cat_sakura"))
            db.diaryEntryDao().upsert(DiaryEntryEntity(epochDay = 20304L, title = "Hello", mood = null))

            val activeDays = calendarRepo.observeActiveEpochDays(20300L, 20310L).first()
            assertTrue(activeDays.contains(20301L))
            assertTrue(activeDays.contains(20302L))
            assertTrue(activeDays.contains(20303L))
            assertTrue(activeDays.contains(20304L))
            assertFalse(activeDays.contains(20305L))
        } finally {
            scope.cancel()
            db.close()
            prefsFile.delete()
        }
    }
}
