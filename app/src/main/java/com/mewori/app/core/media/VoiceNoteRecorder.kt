package com.mewori.app.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

data class RecordedVoiceResult(
    val filePath: String,
    val durationMillis: Long,
)

class VoiceNoteRecorder(context: Context) {

    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMillis: Long = 0L

    val isRecording: Boolean
        get() = recorder != null

    fun startRecording(epochDay: Long): Boolean {
        stopAndRelease()
        val dir = File(appContext.filesDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "voice_${epochDay}_${System.currentTimeMillis()}.m4a")

        val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        return runCatching {
            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(96_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = instance
            outputFile = file
            startTimeMillis = System.currentTimeMillis()
            true
        }.getOrElse {
            runCatching { instance.release() }
            runCatching { if (file.exists()) file.delete() }
            false
        }
    }

    fun stopRecording(): RecordedVoiceResult? {
        val active = recorder ?: return null
        val file = outputFile
        val duration = (System.currentTimeMillis() - startTimeMillis).coerceAtLeast(500L)
        recorder = null
        outputFile = null

        return runCatching {
            active.stop()
            active.release()
            if (file != null && file.exists()) {
                RecordedVoiceResult(filePath = file.absolutePath, durationMillis = duration)
            } else {
                null
            }
        }.getOrElse {
            runCatching { active.release() }
            runCatching { file?.delete() }
            null
        }
    }

    fun stopAndRelease() {
        recorder?.run {
            runCatching { stop() }
            runCatching { release() }
        }
        recorder = null
        val abandoned = outputFile
        outputFile = null
        if (abandoned != null) {
            runCatching { if (abandoned.exists()) abandoned.delete() }
        }
    }
}

class VoiceNotePlayer(private val wakeContext: Context? = null) {
    private var mediaPlayer: MediaPlayer? = null
    private var paused: Boolean = false
    private var cachedDurationMs: Long = 0L

    fun play(
        filePath: String,
        onCompleted: () -> Unit,
    ): Boolean {
        stop()
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            wakeContext?.let { player.setWakeMode(it, android.os.PowerManager.PARTIAL_WAKE_LOCK) }
            player.setDataSource(filePath)
            player.setOnCompletionListener {
                stop()
                onCompleted()
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
                onCompleted()
                true
            }
            player.prepare()
            cachedDurationMs = player.duration.toLong().coerceAtLeast(0L)
            player.start()
            paused = false
            mediaPlayer = player
            true
        } catch (_: Throwable) {
            runCatching { player.release() }
            false
        }
    }

    fun pause(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching {
            if (player.isPlaying) {
                player.pause()
                paused = true
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun resume(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching {
            if (paused) {
                player.start()
                paused = false
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun seekTo(positionMillis: Long) {
        val player = mediaPlayer ?: return
        runCatching {
            val maxDuration = player.duration.coerceAtLeast(0)
            val target = positionMillis.toInt().coerceIn(0, maxDuration)
            player.seekTo(target)
        }
    }

    fun currentPositionMillis(): Long {
        val player = mediaPlayer ?: return 0L
        return runCatching { player.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    }

    fun durationMillis(): Long {
        val player = mediaPlayer ?: return cachedDurationMs
        return runCatching {
            player.duration.toLong().coerceAtLeast(0L).also { if (it > 0L) cachedDurationMs = it }
        }.getOrDefault(cachedDurationMs)
    }

    fun isPlaying(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching { player.isPlaying }.getOrDefault(false)
    }

    fun isPaused(): Boolean = mediaPlayer != null && paused

    fun stop() {
        val current = mediaPlayer
        mediaPlayer = null
        paused = false
        cachedDurationMs = 0L
        current?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    companion object {
        fun formatDurationMillis(millis: Long): String {
            val totalSeconds = (millis.coerceAtLeast(0L) / 1000L).toInt()
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return java.util.Locale.US.let { String.format(it, "%02d:%02d", minutes, seconds) }
        }
    }
}
