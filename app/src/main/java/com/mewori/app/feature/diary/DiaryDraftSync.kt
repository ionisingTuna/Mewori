package com.mewori.app.feature.diary

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.mewori.app.domain.model.DailyMood

internal data class DiaryPersistedSnapshot(
    val title: String,
    val content: String,
    val mood: DailyMood?,
) {
    /** Matches [com.mewori.app.data.repository.DiaryRepositoryImpl.saveEntry] blank-entry deletion semantics. */
    fun normalizedForPersistence(): DiaryPersistedSnapshot {
        return if (title.isBlank() && content.isBlank() && mood == null) {
            DiaryPersistedSnapshot(title = "", content = "", mood = null)
        } else {
            this
        }
    }
}

internal data class DiarySyncDecision(
    val applyIncoming: Boolean,
    val nextAwaiting: DiaryPersistedSnapshot?,
)

internal object DiaryDraftSync {

    fun decideIncomingSync(
        incoming: DiaryPersistedSnapshot,
        awaiting: DiaryPersistedSnapshot?,
        hasLocalEdits: Boolean,
        isDraftDirty: Boolean,
    ): DiarySyncDecision {
        if (awaiting != null) {
            val normalizedIncoming = incoming.normalizedForPersistence()
            val normalizedExpected = awaiting.normalizedForPersistence()
            return if (normalizedIncoming == normalizedExpected) {
                DiarySyncDecision(applyIncoming = false, nextAwaiting = null)
            } else {
                DiarySyncDecision(applyIncoming = false, nextAwaiting = awaiting)
            }
        }
        if (hasLocalEdits || isDraftDirty) {
            return DiarySyncDecision(applyIncoming = false, nextAwaiting = null)
        }
        return DiarySyncDecision(applyIncoming = true, nextAwaiting = null)
    }

    fun applyIncomingContent(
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
