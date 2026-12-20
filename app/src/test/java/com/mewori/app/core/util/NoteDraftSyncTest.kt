package com.mewori.app.core.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteDraftSyncTest {

    @Test
    fun pendingSaveQueue_ignoresOwnAutosaveEchoAndClearsQueue() {
        val queue = PendingSaveQueue<String>()
        queue.enqueue("Hello middle world")

        assertFalse(queue.isEmpty)
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Hello middle world",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertTrue(queue.isEmpty)
    }

    @Test
    fun pendingSaveQueue_overlappingSaves_waitsUntilNewestSaveAcknowledged() {
        val queue = PendingSaveQueue<String>()
        queue.enqueue("Hello A")
        queue.enqueue("Hello AB")
        queue.enqueue("Hello ABC")

        // Stale pre-save emission arrives: must NOT overwrite newer local text
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Hello ",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertFalse(queue.isEmpty)

        // First save arrives while newer saves are still in flight
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Hello A",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertFalse(queue.isEmpty)

        // Room coalesced "Hello AB" and emitted final "Hello ABC": clears both remaining entries
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Hello ABC",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertTrue(queue.isEmpty)

        // Subsequent external update (e.g. backup restore) is accepted when idle
        assertTrue(
            queue.shouldApplyIncoming(
                incoming = "Restored from backup",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
    }

    @Test
    fun pendingSaveQueue_enqueueIfChanged_skipsNoOpWhenBackspacedToPersistedValue() {
        val queue = PendingSaveQueue<String>()
        // User typed a char then backspaced back to persisted "Hello" before debounce
        queue.enqueueIfChanged(snapshot = "Hello", currentPersisted = "Hello")
        assertTrue(queue.isEmpty)

        // External change is immediately accepted because no ghost save was left pending
        assertTrue(
            queue.shouldApplyIncoming(
                incoming = "External update",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
    }

    @Test
    fun pendingSaveQueue_enqueueIfChanged_stillEnqueuesWhenEarlierSaveInFlight() {
        val queue = PendingSaveQueue<String>()
        queue.enqueueIfChanged(snapshot = "HelloX", currentPersisted = "Hello")
        // Before Room emits "HelloX", user backspaces back to "Hello" and saves again
        queue.enqueueIfChanged(snapshot = "Hello", currentPersisted = "Hello")
        assertFalse(queue.isEmpty)

        // Room emits "HelloX": must NOT overwrite local "Hello"
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "HelloX",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertFalse(queue.isEmpty)

        // Room finally emits "Hello": acknowledged and queue cleared
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Hello",
                hasLocalEdits = false,
                isDraftDirty = false,
            ),
        )
        assertTrue(queue.isEmpty)
    }

    @Test
    fun pendingSaveQueue_blocksExternalApplyWhileLocalEditsDirty() {
        val queue = PendingSaveQueue<String>()
        assertFalse(
            queue.shouldApplyIncoming(
                incoming = "Older DB value",
                hasLocalEdits = true,
                isDraftDirty = true,
            ),
        )
    }

    @Test
    fun applyIncomingText_identicalTextReturnsSameInstancePreservingMidCursor() {
        val current = TextFieldValue(
            text = "First line\nSecond line",
            selection = TextRange(5),
        )
        val result = NoteDraftSync.applyIncomingText(
            current = current,
            incomingText = "First line\nSecond line",
            isInitialHydration = false,
        )
        assertSame(current, result)
        assertEquals(TextRange(5), result.selection)
    }

    @Test
    fun applyIncomingText_initialHydrationPlacesCursorAtEnd() {
        val current = TextFieldValue(text = "", selection = TextRange(0))
        val result = NoteDraftSync.applyIncomingText(
            current = current,
            incomingText = "Loaded note text",
            isInitialHydration = true,
        )
        assertEquals("Loaded note text", result.text)
        assertEquals(TextRange("Loaded note text".length), result.selection)
    }

    @Test
    fun applyIncomingText_subsequentExternalSyncPreservesAndClampsSelection() {
        val current = TextFieldValue(
            text = "Long paragraph being edited in the middle",
            selection = TextRange(12, 18),
        )
        val longerResult = NoteDraftSync.applyIncomingText(
            current = current,
            incomingText = "Long paragraph being edited in the middle plus more",
            isInitialHydration = false,
        )
        assertEquals(TextRange(12, 18), longerResult.selection)

        val shorterResult = NoteDraftSync.applyIncomingText(
            current = current,
            incomingText = "Short",
            isInitialHydration = false,
        )
        assertEquals(TextRange(5, 5), shorterResult.selection)
    }
}
