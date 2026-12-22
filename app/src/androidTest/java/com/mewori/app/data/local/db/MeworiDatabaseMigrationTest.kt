package com.mewori.app.data.local.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MeworiDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MeworiDatabase::class.java,
    )

    @Test
    fun database_registersAllSequentialMigrations() {
        assertEquals(MeworiDatabase.SCHEMA_VERSION - 1, DatabaseMigrations.ALL_MIGRATIONS.size)
        for (i in DatabaseMigrations.ALL_MIGRATIONS.indices) {
            assertEquals(i + 1, DatabaseMigrations.ALL_MIGRATIONS[i].startVersion)
            assertEquals(i + 2, DatabaseMigrations.ALL_MIGRATIONS[i].endVersion)
        }
    }

    @Test
    fun migrate5To14_stepByStepThrough6To13_appliesEachIntermediateMigration() {
        val db = helper.createDatabase(TEST_DB_STEPWISE, 5)
        try {
            seedVersion5Data(db)

            // Step through intermediate versions 6..13 (which do not have separate exported schema JSONs)
            // and assert each migration applies its expected schema changes cleanly.
            DatabaseMigrations.MIGRATION_5_6.migrate(db)
            assertTrue("v6 special_days.repeat_rule", tableColumns(db, "special_days").contains("repeat_rule"))

            DatabaseMigrations.MIGRATION_6_7.migrate(db)
            assertTrue("v7 extra_pages table", tableExists(db, "extra_pages"))
            assertTrue("v7 sticker_placements.page_index", tableColumns(db, "sticker_placements").contains("page_index"))

            DatabaseMigrations.MIGRATION_7_8.migrate(db)
            assertTrue("v8 media_attachments table", tableExists(db, "media_attachments"))
            assertTrue("v8 sticker_placements.flip_x", tableColumns(db, "sticker_placements").contains("flip_x"))

            DatabaseMigrations.MIGRATION_8_9.migrate(db)
            assertTrue("v9 daily_pages.mood", tableColumns(db, "daily_pages").contains("mood"))

            DatabaseMigrations.MIGRATION_9_10.migrate(db)
            assertTrue("v10 diary_entries table", tableExists(db, "diary_entries"))

            DatabaseMigrations.MIGRATION_10_11.migrate(db)
            assertTrue("v11 media_attachments.caption", tableColumns(db, "media_attachments").contains("caption"))

            DatabaseMigrations.MIGRATION_11_12.migrate(db)
            assertTrue("v12 tasks.color_argb", tableColumns(db, "tasks").contains("color_argb"))
            assertTrue("v12 special_days.color_argb", tableColumns(db, "special_days").contains("color_argb"))

            DatabaseMigrations.MIGRATION_12_13.migrate(db)
            assertTrue("v13 diary_references table", tableExists(db, "diary_references"))
            assertTrue("v13 voice_notes.page_index", tableColumns(db, "voice_notes").contains("page_index"))

            DatabaseMigrations.MIGRATION_13_14.migrate(db)
            assertTrue("v14 special_days.repeat_days_mask", tableColumns(db, "special_days").contains("repeat_days_mask"))
        } finally {
            db.close()
        }
    }

    @Test
    fun migrate5To18_preservesSchemaAndSeededData() {
        helper.createDatabase(TEST_DB_5_TO_18, 5).use { v5Db ->
            seedVersion5Data(v5Db)
        }

        // Validate cumulative 5->14 migration against exported 14.json schema
        helper.runMigrationsAndValidate(
            TEST_DB_5_TO_18,
            14,
            true,
            *DatabaseMigrations.ALL_MIGRATIONS,
        ).close()

        // Continue 14->18 and validate final schema against 18.json plus preserved seeded rows
        val v18Db = helper.runMigrationsAndValidate(
            TEST_DB_5_TO_18,
            MeworiDatabase.SCHEMA_VERSION,
            true,
            *DatabaseMigrations.ALL_MIGRATIONS,
        )
        try {
            v18Db.query("SELECT note_text, mood FROM daily_pages WHERE epoch_day = 20500").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("v5 note", c.getString(0))
                assertTrue(c.isNull(1))
            }
            v18Db.query(
                "SELECT title, repeat_rule, item_type, is_checkable, repeat_end_epoch_day FROM tasks WHERE id = 1",
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("v5 task", c.getString(0))
                assertEquals("NONE", c.getString(1))
                assertEquals("TASK", c.getString(2))
                assertEquals(1, c.getInt(3))
                assertTrue(c.isNull(4))
            }
            v18Db.query(
                "SELECT title, repeat_rule, repeat_days_mask, end_epoch_day FROM special_days WHERE id = 1",
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Birthday", c.getString(0))
                assertEquals("NONE", c.getString(1))
                assertEquals(0, c.getInt(2))
                assertTrue(c.isNull(3))
            }
            v18Db.query(
                "SELECT page_index, flip_x, surface_type FROM sticker_placements WHERE id = 1",
            ).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
                assertEquals(0, c.getInt(1))
                assertEquals("DAILY_PAGE", c.getString(2))
            }
            v18Db.query("SELECT title, page_index FROM voice_notes WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Memo", c.getString(0))
                assertEquals(0, c.getInt(1))
            }
            assertTrue(tableExists(v18Db, "task_completions"))
            assertTrue(tableExists(v18Db, "cycle_logs"))
            assertTrue(tableExists(v18Db, "task_exclusions"))
            assertTrue(tableExists(v18Db, "diary_extra_pages"))
        } finally {
            v18Db.close()
        }
    }

    @Test
    fun migrateAllExportedSchemasTo18_validateCleanly() {
        for (startVersion in listOf(5, 14, 15, 16, 17)) {
            val dbName = "mewori_migration_${startVersion}_to_18.db"
            helper.createDatabase(dbName, startVersion).close()
            helper.runMigrationsAndValidate(
                dbName,
                MeworiDatabase.SCHEMA_VERSION,
                true,
                *DatabaseMigrations.ALL_MIGRATIONS,
            ).close()
        }
    }

    @Test
    fun migrate14To18_opensCleanlyWithRoom() {
        helper.createDatabase(TEST_DB_14_TO_18, 14).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MeworiDatabase::class.java, TEST_DB_14_TO_18)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
        try {
            val writable = db.openHelper.writableDatabase
            assertEquals(MeworiDatabase.SCHEMA_VERSION, writable.version)
            val missing = runBlocking { db.taskDao().getById(9999L) }
            assertNull(missing)
        } finally {
            db.close()
        }
    }

    private fun seedVersion5Data(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            INSERT INTO daily_pages (epoch_day, template_id, font_asset_name, background_image_uri, note_text, updated_at_millis)
            VALUES (20500, 'LINED', NULL, NULL, 'v5 note', 1700000000000)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO tasks (id, epoch_day, title, notes, is_completed, alarm_enabled, alarm_hour, alarm_minute, sound_uri, sound_title, sort_order, created_at_millis)
            VALUES (1, 20500, 'v5 task', 'details', 0, 1, 9, 30, NULL, NULL, 0, 1700000000000)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO special_days (id, epoch_day, title, category, remind_me, remind_days_before, remind_hour, remind_minute, created_at_millis)
            VALUES (1, 20510, 'Birthday', 'Personal', 1, 3, 9, 0, 1700000000000)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO sticker_placements (id, epoch_day, sticker_id, normalized_x, normalized_y, scale, rotation_degrees)
            VALUES (1, 20500, 'cat_happy', 0.5, 0.5, 1.0, 0.0)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO voice_notes (id, epoch_day, title, file_path, duration_millis, created_at_millis)
            VALUES (1, 20500, 'Memo', '/files/voice_notes/v5.m4a', 4200, 1700000000000)
            """.trimIndent(),
        )
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        db.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(tableName),
        ).use { cursor ->
            return cursor.moveToFirst()
        }
    }

    private fun tableColumns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
        val columns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    columns += cursor.getString(nameIdx)
                }
            }
        }
        return columns
    }

    companion object {
        private const val TEST_DB_STEPWISE = "mewori_migration_5_to_14_stepwise.db"
        private const val TEST_DB_5_TO_18 = "mewori_migration_5_to_18_data.db"
        private const val TEST_DB_14_TO_18 = "mewori_migration_14_to_18_room.db"
    }
}
