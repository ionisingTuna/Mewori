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

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val localPath = soundUriString?.let { raw ->
            when {
                raw.startsWith("/") -> raw
                raw.startsWith("file://") -> Uri.parse(raw).path
                else -> null
            }
        }?.takeIf { File(it).let { file -> file.exists() && file.length() > 0L } }

        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(audioAttributes)
            if (localPath != null) {
                player.setDataSource(localPath)
            } else {
                val targetUri = soundUriString?.let { Uri.parse(it) } ?: fallbackUri ?: run {
                    player.release()
                    return false
                }
                player.setDataSource(appContext, targetUri)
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
            player.setOnCompletionListener {
                stop()
            }
            player.setOnErrorListener { _, _, _ ->
                stop()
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
            onStoppedCallback = null
            false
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
