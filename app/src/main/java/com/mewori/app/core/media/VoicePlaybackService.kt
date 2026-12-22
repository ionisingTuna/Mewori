package com.mewori.app.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mewori.app.MainActivity
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveVoicePlayback(
    val voiceNoteId: Long,
    val player: VoiceNotePlayer,
    val isPaused: Boolean = false,
)

/** Process-wide view of the voice note played by [VoicePlaybackService], observed by the screens. */
object VoicePlaybackSession {
    private val _active = MutableStateFlow<ActiveVoicePlayback?>(null)
    val active: StateFlow<ActiveVoicePlayback?> = _active.asStateFlow()

    internal fun update(value: ActiveVoicePlayback?) {
        _active.value = value
    }
}

/**
 * Plays voice notes in a `mediaPlayback` foreground service so playback continues with the screen
 * off or the app in the background, with Pause/Resume and Stop in the notification.
 */
class VoicePlaybackService : Service() {

    private val player by lazy { VoiceNotePlayer(applicationContext) }
    private var current: ActiveVoicePlayback? = null
    private var lastStartId = 0
    private var focusRequest: AudioFocusRequest? = null
    private var resumeOnFocusGain = false
    private var noisyReceiverRegistered = false

    private val audioManager by lazy { getSystemService(AudioManager::class.java) }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                handlePause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
            -> {
                if (current?.isPaused == false) {
                    resumeOnFocusGain = true
                    handlePause()
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    handleResume()
                }
            }
        }
    }

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                resumeOnFocusGain = false
                handlePause()
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (intent?.action != ACTION_PLAY && current == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PLAY -> handlePlay(
                voiceNoteId = intent.getLongExtra(EXTRA_ID, 0L),
                filePath = intent.getStringExtra(EXTRA_PATH).orEmpty(),
                startId = startId,
            )
            ACTION_PAUSE -> {
                resumeOnFocusGain = false
                handlePause()
            }
            ACTION_RESUME -> handleResume()
            ACTION_STOP -> shutdown(startId)
            else -> if (current == null) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun handlePlay(voiceNoteId: Long, filePath: String, startId: Int) {
        resumeOnFocusGain = false
        player.stop()
        current = null
        ensureChannel()
        val playback = ActiveVoicePlayback(voiceNoteId, player)
        val inForeground = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(playback),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                } else {
                    0
                },
            )
        }.isSuccess
        if (!inForeground || filePath.isEmpty() || !VoiceRecordingSession.canStart() || !requestFocus()) {
            shutdown(startId)
            return
        }
        val started = player.play(filePath) { shutdown() }
        if (!started) {
            shutdown(startId)
            return
        }
        registerNoisyReceiver()
        publish(playback, notifyNotification = false)
    }

    private fun handlePause() {
        val playback = current ?: return
        if (playback.isPaused || !player.pause()) return
        if (!resumeOnFocusGain) abandonFocus()
        publish(playback.copy(isPaused = true))
    }

    private fun handleResume() {
        val playback = current ?: return
        if (!playback.isPaused) return
        if (!VoiceRecordingSession.canStart() || !requestFocus()) return
        if (!player.resume()) {
            shutdown()
            return
        }
        publish(playback.copy(isPaused = false))
    }

    private fun publish(playback: ActiveVoicePlayback, notifyNotification: Boolean = true) {
        current = playback
        VoicePlaybackSession.update(playback)
        if (notifyNotification) {
            getSystemService(NotificationManager::class.java)
                ?.notify(NOTIFICATION_ID, buildNotification(playback))
        }
    }

    private fun shutdown(startId: Int = lastStartId) {
        player.stop()
        current = null
        VoicePlaybackSession.update(null)
        resumeOnFocusGain = false
        abandonFocus()
        unregisterNoisyReceiver()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (startId > 0) stopSelf(startId) else stopSelf()
    }

    override fun onDestroy() {
        player.stop()
        current = null
        VoicePlaybackSession.update(null)
        abandonFocus()
        unregisterNoisyReceiver()
        super.onDestroy()
    }

    private fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusRequest = it }
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val request = focusRequest ?: return
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        runCatching { unregisterReceiver(noisyReceiver) }
        noisyReceiverRegistered = false
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_voice_playback_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_voice_playback_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(playback: ActiveVoicePlayback): Notification {
        val paused = playback.isPaused
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play_notification)
            .setContentTitle(getString(R.string.voice_playback_notification_title))
            .setContentText(if (paused) getString(R.string.voice_playback_paused) else null)
            .setOngoing(!paused)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())
            .setDeleteIntent(serviceIntent(ACTION_STOP, REQUEST_STOP))
            .addAction(
                0,
                getString(if (paused) R.string.cd_resume_voice_note else R.string.cd_pause_voice_note),
                serviceIntent(if (paused) ACTION_RESUME else ACTION_PAUSE, REQUEST_PAUSE_RESUME),
            )
            .addAction(0, getString(R.string.cd_stop_voice_note), serviceIntent(ACTION_STOP, REQUEST_STOP))
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, VoicePlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openAppIntent(): PendingIntent {
        val launch = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val ACTION_PLAY = "com.mewori.app.voice.playback.PLAY"
        private const val ACTION_PAUSE = "com.mewori.app.voice.playback.PAUSE"
        private const val ACTION_RESUME = "com.mewori.app.voice.playback.RESUME"
        private const val ACTION_STOP = "com.mewori.app.voice.playback.STOP"
        private const val EXTRA_ID = "voice_note_id"
        private const val EXTRA_PATH = "file_path"
        private const val CHANNEL_ID = "mewori_voice_playback_channel"
        private const val NOTIFICATION_ID = 7311
        private const val REQUEST_STOP = 7312
        private const val REQUEST_OPEN = 7313
        private const val REQUEST_PAUSE_RESUME = 7314

        /** Must be called while the app is in the foreground. */
        fun play(context: Context, voiceNoteId: Long, filePath: String) {
            if (!VoiceRecordingSession.canStart()) return
            val intent = Intent(context, VoicePlaybackService::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_ID, voiceNoteId)
                .putExtra(EXTRA_PATH, filePath)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun togglePause(context: Context, voiceNoteId: Long) {
            val active = VoicePlaybackSession.active.value ?: return
            if (active.voiceNoteId != voiceNoteId) return
            if (active.isPaused && !VoiceRecordingSession.canStart()) return
            val intent = Intent(context, VoicePlaybackService::class.java)
                .setAction(if (active.isPaused) ACTION_RESUME else ACTION_PAUSE)
            runCatching { context.startService(intent) }
        }

        fun seekTo(voiceNoteId: Long, positionMillis: Long) {
            val active = VoicePlaybackSession.active.value ?: return
            if (active.voiceNoteId != voiceNoteId) return
            active.player.seekTo(positionMillis)
        }

        fun stop(context: Context) {
            if (VoicePlaybackSession.active.value == null) return
            val intent = Intent(context, VoicePlaybackService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
