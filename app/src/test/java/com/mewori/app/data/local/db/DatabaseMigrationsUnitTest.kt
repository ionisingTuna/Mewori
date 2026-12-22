package com.mewori.app.data.local.db

import org.junit.Assert.assertEquals
import org.junit.Test

class DatabaseMigrationsUnitTest {

    @Test
    fun allMigrations_formContiguousChainFrom1ToCurrentSchemaVersion() {
        val migrations = DatabaseMigrations.ALL_MIGRATIONS
        assertEquals(MeworiDatabase.SCHEMA_VERSION - 1, migrations.size)
        for (i in migrations.indices) {
            assertEquals("startVersion at index $i", i + 1, migrations[i].startVersion)
            assertEquals("endVersion at index $i", i + 2, migrations[i].endVersion)
        }
    }
}
