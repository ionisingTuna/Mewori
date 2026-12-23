package com.mewori.app.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.mewori.app.core.util.LocalPhotoStorage
import java.io.File

data class RecordedVoiceResult(
    val filePath: String,
    val durationMillis: Long,
)

class VoiceNoteRecorder(context: Context) {

    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startElapsedRealtimeMs: Long = 0L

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
            startElapsedRealtimeMs = SystemClock.elapsedRealtime()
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
        val elapsedFallbackMs = (SystemClock.elapsedRealtime() - startElapsedRealtimeMs).coerceAtLeast(0L)
        recorder = null
        outputFile = null

        return runCatching {
            active.stop()
            active.release()
            if (file != null && file.exists()) {
                val extractedDurationMs = LocalPhotoStorage.extractAudioDurationMillis(file.absolutePath)
                val duration = resolveRecordedDurationMillis(extractedDurationMs, elapsedFallbackMs)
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

    companion object {
        internal const val MIN_DURATION_FALLBACK_MS = 500L

        internal fun resolveRecordedDurationMillis(
            extractedFileDurationMs: Long,
            monotonicElapsedMs: Long,
        ): Long {
            return if (extractedFileDurationMs > 0L) {
                extractedFileDurationMs
            } else {
                monotonicElapsedMs.coerceAtLeast(MIN_DURATION_FALLBACK_MS)
            }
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
    private var prepared: Boolean = false
    private var paused: Boolean = false
    private var cachedDurationMs: Long = 0L
    private var pendingSeekMs: Long? = null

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
            player.setOnPreparedListener { ready ->
                if (mediaPlayer !== ready) {
                    runCatching { ready.release() }
                    return@setOnPreparedListener
                }
                prepared = true
                cachedDurationMs = runCatching { ready.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
                val seekTarget = pendingSeekMs
                pendingSeekMs = null
                if (seekTarget != null) {
                    runCatching {
                        val maxDur = cachedDurationMs.toInt().coerceAtLeast(0)
                        ready.seekTo(seekTarget.toInt().coerceIn(0, maxDur))
                    }
                }
                if (!paused) {
                    runCatching { ready.start() }.onFailure {
                        stop()
                        onCompleted()
                    }
                }
            }
            player.setOnCompletionListener { mp ->
                if (mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnCompletionListener
                }
                stop()
                onCompleted()
            }
            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnErrorListener true
                }
                stop()
                onCompleted()
                true
            }
            prepared = false
            paused = false
            pendingSeekMs = null
            mediaPlayer = player
            player.prepareAsync()
            true
        } catch (_: Throwable) {
            if (mediaPlayer === player) {
                mediaPlayer = null
                prepared = false
            }
            runCatching { player.release() }
            false
        }
    }

    fun pause(): Boolean {
        val player = mediaPlayer ?: return false
        if (!prepared) {
            paused = true
            return true
        }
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
        if (!prepared) {
            paused = false
            return true
        }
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
        if (!prepared) {
            pendingSeekMs = positionMillis.coerceAtLeast(0L)
            return
        }
        runCatching {
            val maxDuration = player.duration.coerceAtLeast(0)
            val target = positionMillis.toInt().coerceIn(0, maxDuration)
            player.seekTo(target)
        }
    }

    fun currentPositionMillis(): Long {
        val player = mediaPlayer ?: return 0L
        if (!prepared) return pendingSeekMs ?: 0L
        return runCatching { player.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    }

    fun durationMillis(): Long {
        val player = mediaPlayer ?: return cachedDurationMs
        if (!prepared) return cachedDurationMs
        return runCatching {
            player.duration.toLong().coerceAtLeast(0L).also { if (it > 0L) cachedDurationMs = it }
        }.getOrDefault(cachedDurationMs)
    }

    fun isPlaying(): Boolean {
        val player = mediaPlayer ?: return false
        if (!prepared) return !paused
        return runCatching { player.isPlaying }.getOrDefault(false)
    }

    fun isPaused(): Boolean = mediaPlayer != null && paused

    fun stop() {
        val current = mediaPlayer
        mediaPlayer = null
        prepared = false
        paused = false
        cachedDurationMs = 0L
        pendingSeekMs = null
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
