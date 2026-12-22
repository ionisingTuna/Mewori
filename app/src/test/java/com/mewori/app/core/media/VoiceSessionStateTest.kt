package com.mewori.app.core.media

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionStateTest {

    @After
    fun tearDown() {
        VoiceRecordingSession.update(null)
        VoiceRecordingSession.setSaving(false)
        VoicePlaybackSession.update(null)
    }

    @Test
    fun `recording session blocks new starts while active or saving`() {
        assertTrue(VoiceRecordingSession.canStart())

        VoiceRecordingSession.update(ActiveVoiceRecording(epochDay = 20_500L, pageIndex = -1))
        assertFalse(VoiceRecordingSession.canStart())

        VoiceRecordingSession.update(null)
        VoiceRecordingSession.setSaving(true)
        assertFalse(VoiceRecordingSession.canStart())

        VoiceRecordingSession.setSaving(false)
        assertTrue(VoiceRecordingSession.canStart())
    }

    @Test
    fun `playback session tracks active note and pause state transitions`() {
        val player = VoiceNotePlayer()
        assertNull(VoicePlaybackSession.active.value)

        val playing = ActiveVoicePlayback(voiceNoteId = 42L, player = player, isPaused = false)
        VoicePlaybackSession.update(playing)
        assertEquals(42L, VoicePlaybackSession.active.value?.voiceNoteId)
        assertFalse(VoicePlaybackSession.active.value?.isPaused ?: true)

        VoicePlaybackSession.update(playing.copy(isPaused = true))
        assertTrue(VoicePlaybackSession.active.value?.isPaused ?: false)

        VoicePlaybackSession.update(null)
        assertNull(VoicePlaybackSession.active.value)
    }
}
