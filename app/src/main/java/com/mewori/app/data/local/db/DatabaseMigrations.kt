package com.mewori.app.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tasks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `is_completed` INTEGER NOT NULL,
                    `alarm_enabled` INTEGER NOT NULL,
                    `alarm_hour` INTEGER,
                    `alarm_minute` INTEGER,
                    `sound_uri` TEXT,
                    `sound_title` TEXT,
                    `sort_order` INTEGER NOT NULL,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_tasks_epoch_day` ON `tasks` (`epoch_day`)",
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `alarm_history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `task_id` INTEGER NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `triggered_at_millis` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `is_read` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_alarm_history_triggered_at_millis` ON `alarm_history` (`triggered_at_millis`)",
            )
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `special_days` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `remind_me` INTEGER NOT NULL,
                    `remind_days_before` INTEGER NOT NULL,
                    `remind_hour` INTEGER NOT NULL,
                    `remind_minute` INTEGER NOT NULL,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_special_days_epoch_day` ON `special_days` (`epoch_day`)",
            )
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `page_drawings` (
                    `epoch_day` INTEGER NOT NULL PRIMARY KEY,
                    `strokes_json` TEXT NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `sticker_placements` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `sticker_id` TEXT NOT NULL,
                    `normalized_x` REAL NOT NULL,
                    `normalized_y` REAL NOT NULL,
                    `scale` REAL NOT NULL,
                    `rotation_degrees` REAL NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sticker_placements_epoch_day` ON `sticker_placements` (`epoch_day`)",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `voice_notes` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `file_path` TEXT NOT NULL,
                    `duration_millis` INTEGER NOT NULL,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_voice_notes_epoch_day` ON `voice_notes` (`epoch_day`)",
            )
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `special_days` ADD COLUMN `repeat_rule` TEXT NOT NULL DEFAULT 'NONE'",
            )
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `extra_pages` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `page_index` INTEGER NOT NULL,
                    `note_text` TEXT NOT NULL,
                    `strokes_json` TEXT NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_extra_pages_epoch_day_page_index` ON `extra_pages` (`epoch_day`, `page_index`)",
            )
            db.execSQL(
                "ALTER TABLE `sticker_placements` ADD COLUMN `page_index` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `media_attachments` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `page_index` INTEGER NOT NULL,
                    `media_type` TEXT NOT NULL,
                    `file_path` TEXT NOT NULL,
                    `thumbnail_path` TEXT,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_media_attachments_epoch_day` ON `media_attachments` (`epoch_day`)",
            )
            db.execSQL(
                "ALTER TABLE `sticker_placements` ADD COLUMN `flip_x` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `daily_pages` ADD COLUMN `mood` TEXT",
            )
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `diary_entries` (
                    `epoch_day` INTEGER NOT NULL PRIMARY KEY,
                    `title` TEXT NOT NULL,
                    `content` TEXT NOT NULL,
                    `mood` TEXT,
                    `created_at_millis` INTEGER NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `media_attachments` ADD COLUMN `caption` TEXT NOT NULL DEFAULT ''",
            )
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tasks` ADD COLUMN `color_argb` INTEGER")
            db.execSQL("ALTER TABLE `special_days` ADD COLUMN `color_argb` INTEGER")
        }
    }

    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `diary_references` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `source_epoch_day` INTEGER NOT NULL,
                    `target_epoch_day` INTEGER NOT NULL,
                    `note` TEXT NOT NULL,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_diary_references_source_epoch_day` ON `diary_references` (`source_epoch_day`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_diary_references_target_epoch_day` ON `diary_references` (`target_epoch_day`)",
            )
            db.execSQL(
                "ALTER TABLE `voice_notes` ADD COLUMN `page_index` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `special_days` ADD COLUMN `repeat_days_mask` INTEGER NOT NULL DEFAULT 0",
            )
        }
    }

    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat_rule` TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE `tasks` ADD COLUMN `repeat_days_mask` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `tasks` ADD COLUMN `item_type` TEXT NOT NULL DEFAULT 'TASK'")
            db.execSQL("ALTER TABLE `tasks` ADD COLUMN `is_checkable` INTEGER NOT NULL DEFAULT 1")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `task_completions` (
                    `task_id` INTEGER NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `completed_at_millis` INTEGER NOT NULL,
                    PRIMARY KEY(`task_id`, `epoch_day`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_completions_epoch_day` ON `task_completions` (`epoch_day`)",
            )
        }
    }

    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `sticker_placements` ADD COLUMN `surface_type` TEXT NOT NULL DEFAULT 'DAILY_PAGE'",
            )
        }
    }

    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `cycle_logs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `start_epoch_day` INTEGER NOT NULL,
                    `duration_days` INTEGER NOT NULL,
                    `notes` TEXT NOT NULL,
                    `created_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_cycle_logs_start_epoch_day` ON `cycle_logs` (`start_epoch_day`)",
            )
        }
    }

    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `tasks` ADD COLUMN `repeat_end_epoch_day` INTEGER DEFAULT NULL",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `task_exclusions` (
                    `task_id` INTEGER NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    PRIMARY KEY(`task_id`, `epoch_day`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_task_exclusions_epoch_day` ON `task_exclusions` (`epoch_day`)",
            )
            db.execSQL(
                "ALTER TABLE `special_days` ADD COLUMN `end_epoch_day` INTEGER DEFAULT NULL",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `diary_extra_pages` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `epoch_day` INTEGER NOT NULL,
                    `page_index` INTEGER NOT NULL,
                    `content` TEXT NOT NULL,
                    `updated_at_millis` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_diary_extra_pages_epoch_day_page_index` ON `diary_extra_pages` (`epoch_day`, `page_index`)",
            )
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
        MIGRATION_16_17,
        MIGRATION_17_18,
    )
}
