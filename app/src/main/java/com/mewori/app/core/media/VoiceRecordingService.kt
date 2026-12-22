package com.mewori.app.core.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.mewori.app.MainActivity
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.domain.repository.VoiceNoteRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import javax.inject.Inject

data class ActiveVoiceRecording(
    val epochDay: Long,
    val pageIndex: Int,
)

/** Process-wide view of the recording held by [VoiceRecordingService], observed by the screens. */
object VoiceRecordingSession {
    private val _active = MutableStateFlow<ActiveVoiceRecording?>(null)
    val active: StateFlow<ActiveVoiceRecording?> = _active.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    internal fun canStart(): Boolean = _active.value == null && !_isSaving.value

    internal fun update(value: ActiveVoiceRecording?) {
        _active.value = value
    }

    internal fun setSaving(saving: Boolean) {
        _isSaving.value = saving
    }
}

/**
 * Owns microphone recording in a `microphone` foreground service so it keeps running when the
 * screen turns off or the app goes to the background, and saves the voice note itself on stop.
 */
@AndroidEntryPoint
class VoiceRecordingService : Service() {

    @Inject
    lateinit var voiceNoteRepository: VoiceNoteRepository

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var saving = false
    private var lastStartId = 0
    private var recordingStartedAtMillis = 0L
    private val recorder by lazy { VoiceNoteRecorder(this) }
    private val audioManager by lazy { getSystemService(AudioManager::class.java) }
    private var focusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: ActiveVoiceRecording? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_START -> handleStart(
                epochDay = intent.getLongExtra(EXTRA_EPOCH_DAY, 0L),
                pageIndex = intent.getIntExtra(EXTRA_PAGE_INDEX, 0),
                startId = startId,
            )
            ACTION_STOP -> handleStop(startId)
            else -> if (current == null && !saving) stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun handleStart(epochDay: Long, pageIndex: Int, startId: Int) {
        ensureChannel()
        if (recordingStartedAtMillis == 0L) {
            recordingStartedAtMillis = System.currentTimeMillis()
        }
        val inForeground = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                },
            )
        }.isSuccess
        if (current != null || saving) return
        if (!inForeground) {
            shutdown(startId)
            return
        }
        VoicePlaybackService.stop(this)
        requestRecordingAudioFocus()
        acquireWakeLock()
        if (!recorder.startRecording(epochDay)) {
            shutdown(startId)
            return
        }
        current = ActiveVoiceRecording(epochDay, pageIndex)
        VoiceRecordingSession.update(current)
    }

    private fun handleStop(startId: Int) {
        if (!saving && current == null) shutdown(startId) else finishAndPersist()
    }

    /** Stops the recorder and saves the result; never discards a recording that produced a file. */
    private fun finishAndPersist() {
        val recording = current ?: return
        current = null
        VoiceRecordingSession.update(null)
        val result = recorder.stopRecording()
        releaseWakeLock()
        abandonRecordingAudioFocus()
        recordingStartedAtMillis = 0L
        if (result == null) {
            shutdown(lastStartId)
            return
        }
        val timeLabel = MeworiDateFormatter.formatTime(
            time = LocalTime.now(),
            use24Hour = ThemePrefsCache.readUse24HourTime(this),
        )
        val item = VoiceNoteItem(
            epochDay = recording.epochDay,
            pageIndex = recording.pageIndex,
            title = getString(R.string.voice_note_default_title, timeLabel),
            filePath = result.filePath,
            durationMillis = result.durationMillis,
        )
        saving = true
        VoiceRecordingSession.setSaving(true)
        persistScope.launch {
            try {
                withContext(Dispatchers.IO + NonCancellable) {
                    voiceNoteRepository.addVoiceNote(item)
                }
            } catch (error: Exception) {
                android.util.Log.e("VoiceRecordingService", "Could not save voice note", error)
            } finally {
                saving = false
                VoiceRecordingSession.setSaving(false)
                if (current == null) {
                    shutdown(lastStartId)
                }
            }
        }
    }

    private fun shutdown(startId: Int = lastStartId) {
        releaseWakeLock()
        abandonRecordingAudioFocus()
        recordingStartedAtMillis = 0L
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (startId > 0) stopSelf(startId) else stopSelf()
    }

    override fun onDestroy() {
        finishAndPersist()
        releaseWakeLock()
        abandonRecordingAudioFocus()
        super.onDestroy()
    }

    private fun requestRecordingAudioFocus() {
        val manager = audioManager ?: return
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
            .also { focusRequest = it }
        runCatching { manager.requestAudioFocus(request) }
    }

    private fun abandonRecordingAudioFocus() {
        val request = focusRequest ?: return
        runCatching { audioManager?.abandonAudioFocusRequest(request) }
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mewori:voice_recording").apply {
                setReferenceCounted(false)
                acquire(MAX_RECORDING_WAKE_LOCK_MS)
            }
        }.getOrNull()
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            runCatching {
                if (lock.isHeld) lock.release()
            }
        }
        wakeLock = null
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_voice_recording_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_voice_recording_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): android.app.Notification {
        val startedAt = recordingStartedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic_notification)
            .setContentTitle(getString(R.string.voice_recording_notification_title))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent())
            .addAction(0, getString(R.string.voice_note_stop), serviceIntent(ACTION_STOP, REQUEST_STOP))
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, VoiceRecordingService::class.java).setAction(action),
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
        private const val ACTION_START = "com.mewori.app.voice.START"
        private const val ACTION_STOP = "com.mewori.app.voice.STOP"
        private const val EXTRA_EPOCH_DAY = "epoch_day"
        private const val EXTRA_PAGE_INDEX = "page_index"
        private const val CHANNEL_ID = "mewori_voice_recording_channel"
        private const val NOTIFICATION_ID = 7301
        private const val REQUEST_STOP = 7302
        private const val REQUEST_OPEN = 7303
        private const val MAX_RECORDING_WAKE_LOCK_MS = 2 * 60 * 60 * 1000L

        /** Must be called while the app is in the foreground and RECORD_AUDIO is granted. */
        fun start(context: Context, epochDay: Long, pageIndex: Int) {
            if (!VoiceRecordingSession.canStart()) return
            VoicePlaybackService.stop(context)
            val intent = Intent(context, VoiceRecordingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_EPOCH_DAY, epochDay)
                .putExtra(EXTRA_PAGE_INDEX, pageIndex)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            if (VoiceRecordingSession.active.value == null) return
            val intent = Intent(context, VoiceRecordingService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
