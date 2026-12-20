package com.mewori.app.core.util

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Tracks in-flight local saves for a single editor session so delayed, coalesced, or out-of-order
 * Room emissions never overwrite newer local edits or jump the text cursor to the end.
 */
internal class PendingSaveQueue<T>(
    private val normalize: (T) -> T = { it },
    private val maxQueueSize: Int = 16,
) {
    private val pending = ArrayDeque<T>()

    val isEmpty: Boolean
        get() = pending.isEmpty()

    fun enqueue(snapshot: T) {
        val normalized = normalize(snapshot)
        if (pending.lastOrNull() == normalized) return
        if (pending.size >= maxQueueSize) {
            pending.removeFirst()
        }
        pending.addLast(normalized)
    }

    /**
     * Enqueues [snapshot] only when Room is expected to emit a changed value.
     * If no saves are in flight and [snapshot] already equals [currentPersisted] (e.g., user typed
     * a character and backspaced it before debounce), skipping avoids leaving a stale entry in
     * [pending] when Compose's keyed LaunchedEffect does not re-trigger.
     */
    fun enqueueIfChanged(snapshot: T, currentPersisted: T) {
        val normalized = normalize(snapshot)
        if (pending.isEmpty() && normalized == normalize(currentPersisted)) return
        enqueue(snapshot)
    }

    fun clear() {
        pending.clear()
    }

    /**
     * Returns true ONLY if [incoming] is safe to apply to the local editor state.
     * Any emission matching an in-flight save is acknowledged (dropping itself and older
     * coalesced saves); while newer saves remain in flight or local edits are dirty, returns false.
     */
    fun shouldApplyIncoming(
        incoming: T,
        hasLocalEdits: Boolean,
        isDraftDirty: Boolean,
    ): Boolean {
        val normalizedIncoming = normalize(incoming)
        if (pending.isNotEmpty()) {
            val matchIndex = pending.indexOfLast { it == normalizedIncoming }
            if (matchIndex >= 0) {
                repeat(matchIndex + 1) { pending.removeFirst() }
            }
            return false
        }
        return !hasLocalEdits && !isDraftDirty
    }
}

internal object NoteDraftSync {
    fun applyIncomingText(
        current: TextFieldValue,
        incomingText: String,
        isInitialHydration: Boolean,
    ): TextFieldValue {
        if (current.text == incomingText) {
            return current
        }
        val nextSelection = if (isInitialHydration) {
            TextRange(incomingText.length)
        } else {
            val start = current.selection.start.coerceIn(0, incomingText.length)
            val end = current.selection.end.coerceIn(0, incomingText.length)
            TextRange(start, end)
        }
        return TextFieldValue(
            text = incomingText,
            selection = nextSelection,
        )
    }
}
