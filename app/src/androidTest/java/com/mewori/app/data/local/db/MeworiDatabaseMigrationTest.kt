package com.mewori.app.data.local.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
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
        assertEquals(16, DatabaseMigrations.ALL_MIGRATIONS.size)
        for (i in DatabaseMigrations.ALL_MIGRATIONS.indices) {
            assertEquals(i + 1, DatabaseMigrations.ALL_MIGRATIONS[i].startVersion)
            assertEquals(i + 2, DatabaseMigrations.ALL_MIGRATIONS[i].endVersion)
        }
    }

    @Test
    fun migrate5To17_preservesSchemaIntegrity() {
        helper.createDatabase(TEST_DB, 5).close()
        helper.runMigrationsAndValidate(
            TEST_DB,
            17,
            true,
            *DatabaseMigrations.ALL_MIGRATIONS,
        ).close()
    }

    @Test
    fun migrate14To17_opensCleanlyWithRoom() {
        helper.createDatabase(TEST_DB_14, 14).close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, MeworiDatabase::class.java, TEST_DB_14)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
        try {
            db.openHelper.writableDatabase
        } finally {
            db.close()
        }
    }

    companion object {
        private const val TEST_DB = "mewori_migration_5_to_17.db"
        private const val TEST_DB_14 = "mewori_migration_14_to_17.db"
    }
}
