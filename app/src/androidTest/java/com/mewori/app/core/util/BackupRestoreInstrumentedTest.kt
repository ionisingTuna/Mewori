package com.mewori.app.core.util

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.PaperToneMode
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.db.DatabaseMigrations
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.entity.DailyPageEntity
import com.mewori.app.data.local.db.entity.MediaAttachmentEntity
import com.mewori.app.data.local.db.entity.TaskEntity
import com.mewori.app.data.local.db.entity.VoiceNoteEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileInputStream

@RunWith(AndroidJUnit4::class)
class BackupRestoreInstrumentedTest {

    private fun deleteDatabaseFiles(dbFile: File) {
        dbFile.delete()
        File("${dbFile.absolutePath}-wal").delete()
        File("${dbFile.absolutePath}-shm").delete()
        File("${dbFile.absolutePath}-journal").delete()
    }

    @Test
    fun verifyStagedSqliteDatabase_acceptsValidMeworiDbAndRejectsForeignOrCorruptDb() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "mewori_test_verify.db"
        val dbFile = context.getDatabasePath(dbName)
        val foreignFile = File(context.cacheDir, "foreign_test.db")
        val corruptFile = File(context.cacheDir, "corrupt_test.db")
        deleteDatabaseFiles(dbFile)
        foreignFile.delete()
        corruptFile.delete()

        val db = Room.databaseBuilder(context, MeworiDatabase::class.java, dbName)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
        try {
            db.dailyPageDao().upsert(DailyPageEntity(epochDay = 20001L, noteText = "Verified"))
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } finally {
            db.close()
        }

        try {
            assertTrue(BackupManager.verifyStagedSqliteDatabase(dbFile))

            val foreignDb = SQLiteDatabase.openOrCreateDatabase(foreignFile, null)
            try {
                foreignDb.execSQL("CREATE TABLE other_table (id INTEGER PRIMARY KEY)")
                foreignDb.execSQL("PRAGMA user_version = ${BackupManager.CURRENT_DB_SCHEMA_VERSION}")
            } finally {
                foreignDb.close()
            }
            assertFalse(BackupManager.verifyStagedSqliteDatabase(foreignFile))

            val header = ByteArray(BackupManager.SQLITE_HEADER_SIZE)
            val magic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            System.arraycopy(magic, 0, header, 0, magic.size)
            val v = BackupManager.CURRENT_DB_SCHEMA_VERSION
            header[60] = ((v ushr 24) and 0xFF).toByte()
            header[61] = ((v ushr 16) and 0xFF).toByte()
            header[62] = ((v ushr 8) and 0xFF).toByte()
            header[63] = (v and 0xFF).toByte()
            corruptFile.writeBytes(header + ByteArray(512) { 0x5A })
            assertFalse(BackupManager.verifyStagedSqliteDatabase(corruptFile))
        } finally {
            deleteDatabaseFiles(dbFile)
            deleteDatabaseFiles(foreignFile)
            corruptFile.delete()
        }
    }

    @Test
    fun rebindRestoredMediaPaths_rewritesAllTablesAndPreservesContentUris() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "mewori_test_rebind.db"
        val dbFile = context.getDatabasePath(dbName)
        val targetFilesDir = File(context.cacheDir, "rebound_files_target").apply {
            deleteRecursively()
            mkdirs()
        }
        deleteDatabaseFiles(dbFile)

        val contentSoundUri = "content://media/internal/audio/media/7"

        val db = Room.databaseBuilder(context, MeworiDatabase::class.java, dbName)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
        try {
            db.dailyPageDao().upsert(
                DailyPageEntity(
                    epochDay = 20100L,
                    backgroundImageUri = "/data/user/99/com.tempestian.mewori.debug/files/page_images/bg_1.jpg",
                ),
            )
            db.mediaAttachmentDao().insert(
                MediaAttachmentEntity(
                    epochDay = 20100L,
                    mediaType = "VIDEO",
                    filePath = "/data/user/99/com.tempestian.mewori/files/note_media/vid_1.mp4",
                    thumbnailPath = "/data/user/99/com.tempestian.mewori/files/note_media/thumb_1.jpg",
                ),
            )
            db.voiceNoteDao().insert(
                VoiceNoteEntity(
                    epochDay = 20100L,
                    title = "Voice",
                    filePath = "voice_notes/v1.m4a",
                ),
            )
            db.taskDao().upsert(
                TaskEntity(
                    epochDay = 20100L,
                    title = "Owned sound",
                    soundUri = "file:///data/user/99/com.tempestian.mewori/files/alarm_sounds/bell.mp3",
                ),
            )
            db.taskDao().upsert(
                TaskEntity(
                    epochDay = 20100L,
                    title = "System sound",
                    soundUri = contentSoundUri,
                ),
            )
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } finally {
            db.close()
        }

        try {
            assertTrue(BackupManager.rebindRestoredMediaPaths(dbFile, targetFilesDir))

            val reopened = Room.databaseBuilder(context, MeworiDatabase::class.java, dbName)
                .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                .build()
            try {
                val page = reopened.dailyPageDao().getByEpochDay(20100L)
                assertEquals(
                    File(targetFilesDir, "page_images/bg_1.jpg").absolutePath,
                    page?.backgroundImageUri,
                )

                val media = reopened.mediaAttachmentDao().getByPage(20100L, 0).single()
                assertEquals(
                    File(targetFilesDir, "note_media/vid_1.mp4").absolutePath,
                    media.filePath,
                )
                assertEquals(
                    File(targetFilesDir, "note_media/thumb_1.jpg").absolutePath,
                    media.thumbnailPath,
                )

                val voice = reopened.voiceNoteDao().getByPage(20100L, 0).single()
                assertEquals(
                    File(targetFilesDir, "voice_notes/v1.m4a").absolutePath,
                    voice.filePath,
                )

                val tasks = reopened.taskDao().getByEpochDay(20100L).associateBy { it.title }
                assertEquals(
                    File(targetFilesDir, "alarm_sounds/bell.mp3").absolutePath,
                    tasks.getValue("Owned sound").soundUri,
                )
                assertEquals(contentSoundUri, tasks.getValue("System sound").soundUri)
            } finally {
                reopened.close()
            }
        } finally {
            deleteDatabaseFiles(dbFile)
            targetFilesDir.deleteRecursively()
        }
    }

    @Test
    fun exportBackup_producesVerifiedMeworiArchiveWithValidSqlite() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "mewori_test_export.db"
        val dbFile = context.getDatabasePath(dbName)
        val archiveFile = File(context.cacheDir, "mewori_export_test.mewori")
        val stagingDir = File(context.cacheDir, "mewori_export_extract_test")
        deleteDatabaseFiles(dbFile)
        archiveFile.delete()
        stagingDir.deleteRecursively()

        val db = Room.databaseBuilder(context, MeworiDatabase::class.java, dbName)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
        try {
            db.dailyPageDao().upsert(DailyPageEntity(epochDay = 20150L, noteText = "Backup test note"))

            val exported = BackupManager.exportBackup(context, db, Uri.fromFile(archiveFile))
            assertTrue(exported)
            assertTrue(archiveFile.exists() && archiveFile.length() > BackupManager.MAGIC_HEADER.size)

            stagingDir.mkdirs()
            val verified = FileInputStream(archiveFile).use { stream ->
                BackupManager.extractAndVerifyArchive(stream, stagingDir)
            }
            assertTrue(verified)

            val extractedDb = File(stagingDir, BackupManager.DB_ENTRY)
            assertTrue(BackupManager.verifyStagedSqliteDatabase(extractedDb))
        } finally {
            db.close()
            deleteDatabaseFiles(dbFile)
            archiveFile.delete()
            stagingDir.deleteRecursively()
        }
    }

    @Test
    fun themePrefsCacheAndLocaleSync_persistSynchronously() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val originalTheme = ThemePrefsCache.read(context)
        val originalTag = AppLocaleManager.readLanguageTag(context)

        try {
            ThemePrefsCache.saveSync(
                context = context,
                mode = ThemeMode.AMOLED,
                colorTheme = AppColorTheme.OCEAN,
                paperToneMode = PaperToneMode.THEME_MATCHED,
                appLockEnabled = true,
            )
            val saved = ThemePrefsCache.read(context)
            assertEquals(ThemeMode.AMOLED, saved.themeMode)
            assertEquals(AppColorTheme.OCEAN, saved.colorTheme)
            assertEquals(PaperToneMode.THEME_MATCHED, saved.paperToneMode)
            assertTrue(saved.appLockEnabled)

            AppLocaleManager.syncRestoredLanguage(context, "tr")
            assertEquals("tr", AppLocaleManager.currentEffectiveLanguageTag(context)?.take(2))
            val widgetLocale = AppLocaleManager.resolveWidgetLocale(AppLocaleManager.wrapForWidgets(context))
            assertEquals("tr", widgetLocale.language)
        } finally {
            ThemePrefsCache.saveSync(
                context = context,
                mode = originalTheme.themeMode,
                colorTheme = originalTheme.colorTheme,
                paperToneMode = originalTheme.paperToneMode,
                appLockEnabled = originalTheme.appLockEnabled,
            )
            AppLocaleManager.syncRestoredLanguage(context, originalTag)
        }
    }
}
