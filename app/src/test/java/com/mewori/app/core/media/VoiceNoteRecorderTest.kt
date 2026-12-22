package com.mewori.app.core.media

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceNoteRecorderTest {

    @Test
    fun resolveRecordedDurationMillis_prefersActualFileDurationOverElapsedFallback() {
        assertEquals(
            4_320L,
            VoiceNoteRecorder.resolveRecordedDurationMillis(
                extractedFileDurationMs = 4_320L,
                monotonicElapsedMs = 5_100L,
            ),
        )
        assertEquals(
            3_000L,
            VoiceNoteRecorder.resolveRecordedDurationMillis(
                extractedFileDurationMs = 0L,
                monotonicElapsedMs = 3_000L,
            ),
        )
        assertEquals(
            VoiceNoteRecorder.MIN_DURATION_FALLBACK_MS,
            VoiceNoteRecorder.resolveRecordedDurationMillis(
                extractedFileDurationMs = 0L,
                monotonicElapsedMs = 120L,
            ),
        )
    }
}
