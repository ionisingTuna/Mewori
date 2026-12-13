package com.mewori.app.data.local.datastore

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentStickersTest {

    @Test
    fun mergeRecentStickerIds_prependsDeduplicatesAndCapsToMaxSize() {
        val initial = listOf("a", "b", "c")

        val updated = UserPreferencesDataStore.mergeRecentStickerIds(initial, "b", maxSize = 12)
        assertEquals(listOf("b", "a", "c"), updated)

        val ignoredBlank = UserPreferencesDataStore.mergeRecentStickerIds(updated, "   ", maxSize = 12)
        assertEquals(updated, ignoredBlank)

        val existingMax = (1..12).map { "s$it" }
        val capped = UserPreferencesDataStore.mergeRecentStickerIds(existingMax, "new_sticker", maxSize = 12)
        assertEquals(12, capped.size)
        assertEquals("new_sticker", capped.first())
        assertEquals("s11", capped.last())
    }
}
