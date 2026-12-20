package com.mewori.app.core.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceNotePlayerFormattingTest {

    @Test
    fun formatDurationMillis_formatsEdgeCasesAccurately() {
        assertEquals("00:00", VoiceNotePlayer.formatDurationMillis(-500L))
        assertEquals("00:00", VoiceNotePlayer.formatDurationMillis(0L))
        assertEquals("00:00", VoiceNotePlayer.formatDurationMillis(999L))
        assertEquals("00:01", VoiceNotePlayer.formatDurationMillis(1_000L))
        assertEquals("00:59", VoiceNotePlayer.formatDurationMillis(59_900L))
        assertEquals("01:00", VoiceNotePlayer.formatDurationMillis(60_000L))
        assertEquals("12:05", VoiceNotePlayer.formatDurationMillis((12 * 60 + 5) * 1000L))
        assertEquals("65:30", VoiceNotePlayer.formatDurationMillis((65 * 60 + 30) * 1000L))
    }
}
