package com.mewori.app.feature.diary

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.mewori.app.domain.model.DailyMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryDraftSyncTest {

    @Test
    fun `applyIncomingContent preserves cursor when text is unchanged`() {
        val current = TextFieldValue(text = "Hello world", selection = TextRange(5))

        val updated = DiaryDraftSync.applyIncomingContent(
            current = current,
            incomingText = "Hello world",
            isInitialHydration = false,
        )

        assertEquals(TextRange(5), updated.selection)
        assertEquals("Hello world", updated.text)
    }

    @Test
    fun `applyIncomingContent clamps cursor instead of jumping to end after initial hydration`() {
        val current = TextFieldValue(text = "Hello dear world", selection = TextRange(5))

        val updated = DiaryDraftSync.applyIncomingContent(
            current = current,
            incomingText = "Hello kind world",
            isInitialHydration = false,
        )

        assertEquals(TextRange(5), updated.selection)
        assertEquals("Hello kind world", updated.text)
    }

    @Test
    fun `applyIncomingContent places cursor at end only during initial hydration`() {
        val current = TextFieldValue(text = "", selection = TextRange(0))

        val updated = DiaryDraftSync.applyIncomingContent(
            current = current,
            incomingText = "Loaded diary text",
            isInitialHydration = true,
        )

        assertEquals(TextRange("Loaded diary text".length), updated.selection)
    }

    @Test
    fun `decideIncomingSync clears awaiting when blank whitespace entry normalizes to empty`() {
        val awaiting = DiaryPersistedSnapshot(title = "  ", content = "   ", mood = null)
        val incoming = DiaryPersistedSnapshot(title = "", content = "", mood = null)

        val decision = DiaryDraftSync.decideIncomingSync(
            incoming = incoming,
            awaiting = awaiting,
            hasLocalEdits = false,
            isDraftDirty = false,
        )

        assertFalse(decision.applyIncoming)
        assertNull(decision.nextAwaiting)
    }

    @Test
    fun `decideIncomingSync ignores stale emission while awaiting newer save`() {
        val awaiting = DiaryPersistedSnapshot(title = "Day", content = "Hello XY world", mood = DailyMood.CALM)
        val staleIncoming = DiaryPersistedSnapshot(title = "Day", content = "Hello X world", mood = DailyMood.CALM)

        val decision = DiaryDraftSync.decideIncomingSync(
            incoming = staleIncoming,
            awaiting = awaiting,
            hasLocalEdits = false,
            isDraftDirty = false,
        )

        assertFalse(decision.applyIncoming)
        assertEquals(awaiting, decision.nextAwaiting)
    }

    @Test
    fun `decideIncomingSync blocks overwrite while draft is dirty or has local edits`() {
        val incoming = DiaryPersistedSnapshot(title = "Old", content = "Old", mood = null)

        val dirtyDecision = DiaryDraftSync.decideIncomingSync(
            incoming = incoming,
            awaiting = null,
            hasLocalEdits = false,
            isDraftDirty = true,
        )
        assertFalse(dirtyDecision.applyIncoming)

        val editingDecision = DiaryDraftSync.decideIncomingSync(
            incoming = incoming,
            awaiting = null,
            hasLocalEdits = true,
            isDraftDirty = false,
        )
        assertFalse(editingDecision.applyIncoming)

        val cleanDecision = DiaryDraftSync.decideIncomingSync(
            incoming = incoming,
            awaiting = null,
            hasLocalEdits = false,
            isDraftDirty = false,
        )
        assertTrue(cleanDecision.applyIncoming)
    }
}
