package com.mewori.app.core.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File

class AlarmSoundPreviewPlayer(
    private val context: Context,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var mediaPlayer: MediaPlayer? = null
    private var onStoppedCallback: (() -> Unit)? = null

    private val autoStopRunnable = Runnable {
        stop()
    }

    fun play(
        soundUriString: String?,
        onStopped: () -> Unit,
    ): Boolean {
        stop()
        val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val isFilePathLike = soundUriString != null &&
            (soundUriString.startsWith("/") || soundUriString.startsWith("file://"))

        if (isFilePathLike) {
            val rawPath = if (soundUriString.startsWith("file://")) {
                Uri.parse(soundUriString).path
            } else {
                soundUriString
            }
            val validFile = rawPath?.takeIf { path ->
                File(path).let { file -> file.exists() && file.length() > 0L }
            }
            return if (validFile != null) {
                startPlayback(
                    localPath = validFile,
                    targetUri = null,
                    fallbackUri = fallbackUri,
                    allowFallback = fallbackUri != null,
                    onStopped = onStopped,
                )
            } else if (fallbackUri != null) {
                startPlayback(
                    localPath = null,
                    targetUri = fallbackUri,
                    fallbackUri = null,
                    allowFallback = false,
                    onStopped = onStopped,
                )
            } else {
                false
            }
        }

        val targetUri = soundUriString?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: fallbackUri
            ?: return false
        val allowFallback = fallbackUri != null && targetUri != fallbackUri
        return startPlayback(
            localPath = null,
            targetUri = targetUri,
            fallbackUri = fallbackUri,
            allowFallback = allowFallback,
            onStopped = onStopped,
        )
    }

    private fun startPlayback(
        localPath: String?,
        targetUri: Uri?,
        fallbackUri: Uri?,
        allowFallback: Boolean,
        onStopped: () -> Unit,
    ): Boolean {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(audioAttributes)
            if (localPath != null) {
                player.setDataSource(localPath)
            } else if (targetUri != null) {
                player.setDataSource(appContext, targetUri)
            } else {
                player.release()
                return false
            }
            player.isLooping = false
            onStoppedCallback = onStopped
            player.setOnPreparedListener { ready ->
                if (mediaPlayer !== ready) {
                    runCatching { ready.release() }
                } else {
                    runCatching { ready.start() }.onSuccess {
                        mainHandler.postDelayed(autoStopRunnable, PREVIEW_TIMEOUT_MS)
                    }.onFailure {
                        stop()
                    }
                }
            }
            player.setOnCompletionListener { mp ->
                if (mediaPlayer === mp) {
                    stop()
                } else {
                    runCatching { mp.release() }
                }
            }
            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnErrorListener true
                }
                if (allowFallback && fallbackUri != null) {
                    mediaPlayer = null
                    runCatching { mp.release() }
                    val fallbackStarted = startPlayback(
                        localPath = null,
                        targetUri = fallbackUri,
                        fallbackUri = null,
                        allowFallback = false,
                        onStopped = onStopped,
                    )
                    if (!fallbackStarted) {
                        onStoppedCallback = onStopped
                        stop()
                    }
                } else {
                    stop()
                }
                true
            }
            mediaPlayer = player
            player.prepareAsync()
            true
        } catch (_: Throwable) {
            if (mediaPlayer === player) {
                mediaPlayer = null
            }
            runCatching { player.release() }
            if (allowFallback && fallbackUri != null) {
                startPlayback(
                    localPath = null,
                    targetUri = fallbackUri,
                    fallbackUri = null,
                    allowFallback = false,
                    onStopped = onStopped,
                )
            } else {
                onStoppedCallback = null
                false
            }
        }
    }

    fun stop() {
        mainHandler.removeCallbacks(autoStopRunnable)
        val current = mediaPlayer
        mediaPlayer = null
        current?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        val callback = onStoppedCallback
        onStoppedCallback = null
        callback?.invoke()
    }

    companion object {
        private const val PREVIEW_TIMEOUT_MS = 6_000L
    }
}
