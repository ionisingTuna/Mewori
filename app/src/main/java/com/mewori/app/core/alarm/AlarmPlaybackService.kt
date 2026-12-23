package com.mewori.app.core.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.mewori.app.R
import com.mewori.app.core.media.VoicePlaybackService
import com.mewori.app.core.media.VoiceRecordingService
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.domain.model.AlarmHistoryStatus
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.feature.alarm.AlarmAlertActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

@AndroidEntryPoint
class AlarmPlaybackService : Service() {

    @Inject
    lateinit var alarmHistoryRepository: AlarmHistoryRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeGeneration = AtomicLong(0L)
    private var activeRecordJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile
    private var isDestroyed = false
    private var activeTaskId: Long = -1L
    private var activeTitle: String = ""
    private var activeNotes: String = ""
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable {
        val missedId = currentHistoryId
        currentHistoryId = -1L
        val missedTaskId = activeTaskId
        val missedTitle = activeTitle
        val missedNotes = activeNotes
        val appContext = applicationContext
        if (missedId <= 0L) {
            recordPendingEarlyStatus(AlarmHistoryStatus.MISSED)
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            if (missedId > 0L) {
                runCatching {
                    alarmHistoryRepository.updateStatus(missedId, AlarmHistoryStatus.MISSED)
                }
            }
            AlarmNotificationChannels.postMissedAlarmNotification(
                context = appContext,
                taskId = missedTaskId,
                title = missedTitle,
                notes = missedNotes,
            )
        }
        stopSelf()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapContext(newBase))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        VoiceRecordingService.stop(this)
        VoicePlaybackService.stop(this)
        isDestroyed = false
        isRunning = true
        val gen = activeGeneration.incrementAndGet()
        activeRecordJob?.cancel()
        val supersededHistoryId = currentHistoryId
        val supersededTaskId = activeTaskId
        val supersededTitle = activeTitle
        val supersededNotes = activeNotes
        if (supersededHistoryId > 0L) {
            serviceScope.launch {
                withContext(NonCancellable) {
                    runCatching {
                        alarmHistoryRepository.updateStatus(supersededHistoryId, AlarmHistoryStatus.MISSED)
                    }
                    AlarmNotificationChannels.postMissedAlarmNotification(
                        context = applicationContext,
                        taskId = supersededTaskId,
                        title = supersededTitle,
                        notes = supersededNotes,
                    )
                }
            }
        }
        pendingEarlyStatus.set(null)
        currentHistoryId = -1L
        val taskId = intent?.getLongExtra(AlarmExtras.EXTRA_TASK_ID, -1L) ?: -1L
        val title = intent?.getStringExtra(AlarmExtras.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)
        val notes = intent?.getStringExtra(AlarmExtras.EXTRA_TASK_NOTES).orEmpty()
        val epochDay = intent?.getLongExtra(AlarmExtras.EXTRA_EPOCH_DAY, 0L) ?: 0L
        val soundUriString = intent?.getStringExtra(AlarmExtras.EXTRA_SOUND_URI)
        activeTaskId = taskId
        activeTitle = title
        activeNotes = notes

        acquireWakeLock()

        val initialNotification = buildAlarmNotification(
            taskId = taskId,
            historyId = -1L,
            title = title,
            notes = notes,
            epochDay = epochDay,
            soundUri = soundUriString,
        )

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, FOREGROUND_NOTIFICATION_ID, initialNotification, serviceType)
        broadcastAlarmUpdated(
            taskId = taskId,
            historyId = -1L,
            title = title,
            notes = notes,
            epochDay = epochDay,
            soundUri = soundUriString,
        )

        activeRecordJob = serviceScope.launch {
            withContext(NonCancellable) {
                val historyId = runCatching {
                    alarmHistoryRepository.recordTriggeredAlarm(
                        taskId = taskId,
                        epochDay = epochDay,
                        title = title,
                        notes = notes,
                    )
                }.getOrDefault(-1L)
                if (historyId <= 0L) return@withContext
                val (earlyStatus, notifySupersededMissed) = withContext(Dispatchers.Main.immediate) {
                    if (activeGeneration.get() != gen) {
                        return@withContext AlarmHistoryStatus.MISSED to true
                    }
                    val pending = pendingEarlyStatus.getAndSet(null)
                    if (pending != null || isDestroyed) {
                        return@withContext pending to false
                    }
                    currentHistoryId = historyId
                    val updatedNotification = buildAlarmNotification(
                        taskId = taskId,
                        historyId = historyId,
                        title = title,
                        notes = notes,
                        epochDay = epochDay,
                        soundUri = soundUriString,
                        isUpdate = true,
                    )
                    getSystemService(NotificationManager::class.java)
                        ?.notify(FOREGROUND_NOTIFICATION_ID, updatedNotification)
                    broadcastAlarmUpdated(
                        taskId = taskId,
                        historyId = historyId,
                        title = title,
                        notes = notes,
                        epochDay = epochDay,
                        soundUri = soundUriString,
                    )
                    null to false
                }
                if (earlyStatus != null) {
                    runCatching {
                        alarmHistoryRepository.updateStatus(historyId, earlyStatus)
                    }
                }
                if (notifySupersededMissed) {
                    AlarmNotificationChannels.postMissedAlarmNotification(
                        context = applicationContext,
                        taskId = taskId,
                        title = title,
                        notes = notes,
                    )
                }
            }
        }

        startAlarmSound(soundUriString)
        startVibration()

        timeoutHandler.removeCallbacks(autoStopRunnable)
        timeoutHandler.postDelayed(autoStopRunnable, AUTO_STOP_TIMEOUT_MS)

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isDestroyed = true
        isRunning = false
        currentHistoryId = -1L
        timeoutHandler.removeCallbacks(autoStopRunnable)
        stopAlarmSound()
        stopVibration()
        releaseWakeLock()
        runCatching {
            getSystemService(NotificationManager::class.java)?.cancel(FOREGROUND_NOTIFICATION_ID)
        }
        sendBroadcast(
            Intent(AlarmExtras.ACTION_ALARM_STOPPED).setPackage(packageName),
        )
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun broadcastAlarmUpdated(
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
    ) {
        sendBroadcast(
            Intent(AlarmExtras.ACTION_ALARM_UPDATED).setPackage(packageName).apply {
                putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
                putExtra(AlarmExtras.EXTRA_HISTORY_ID, historyId)
                putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
                putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
                putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
                putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
            },
        )
    }

    private fun buildAlarmNotification(
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
        isUpdate: Boolean = false,
    ): android.app.Notification {
        val alertIntent = createFullScreenPendingIntent(taskId, historyId, title, notes, epochDay, soundUri)
        val builder = NotificationCompat.Builder(this, AlarmNotificationChannels.ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(title)
            .setContentText(
                notes.ifBlank { getString(R.string.alarm_notification_default_text) },
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(alertIntent)
            .setFullScreenIntent(alertIntent, true)
        if (isUpdate) {
            builder.setSilent(true)
        }
        return builder
            .addAction(
                0,
                getString(R.string.alarm_action_dismiss),
                createActionPendingIntent(
                    action = AlarmExtras.ACTION_ALARM_DISMISS,
                    requestCode = REQUEST_CODE_DISMISS,
                    taskId = taskId,
                    historyId = historyId,
                    title = title,
                    notes = notes,
                    epochDay = epochDay,
                    soundUri = soundUri,
                ),
            )
            .addAction(
                0,
                getString(R.string.alarm_action_snooze, ThemePrefsCache.readSnoozeMinutes(this)),
                createActionPendingIntent(
                    action = AlarmExtras.ACTION_ALARM_SNOOZE,
                    requestCode = REQUEST_CODE_SNOOZE,
                    taskId = taskId,
                    historyId = historyId,
                    title = title,
                    notes = notes,
                    epochDay = epochDay,
                    soundUri = soundUri,
                ),
            )
            .build()
    }

    private fun createFullScreenPendingIntent(
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
    ): PendingIntent {
        val fullScreenIntent = Intent(this, AlarmAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
            putExtra(AlarmExtras.EXTRA_HISTORY_ID, historyId)
            putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
            putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
            putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
            putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
        }
        return PendingIntent.getActivity(
            this,
            REQUEST_CODE_FULL_SCREEN,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createActionPendingIntent(
        action: String,
        requestCode: Int,
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
    ): PendingIntent {
        val intent = Intent(this, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
            putExtra(AlarmExtras.EXTRA_HISTORY_ID, historyId)
            putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
            putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
            putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
            putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
        }
        return PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = runCatching {
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mewori:alarm_playback").apply {
                setReferenceCounted(false)
                acquire(AUTO_STOP_TIMEOUT_MS + 5_000L)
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

    private fun startAlarmSound(soundUriString: String?) {
        stopAlarmSound()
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
        }?.takeIf { java.io.File(it).let { f -> f.exists() && f.length() > 0L } }

        if (localPath != null) {
            if (!prepareAsyncLocalFile(localPath, audioAttributes, fallbackUri) && fallbackUri != null) {
                prepareAsyncPlayer(fallbackUri, audioAttributes, null)
            }
            return
        }

        val candidateUri = soundUriString?.let { Uri.parse(it) } ?: fallbackUri ?: return
        if (!prepareAsyncPlayer(candidateUri, audioAttributes, fallbackUri)) {
            if (fallbackUri != null && fallbackUri != candidateUri) {
                prepareAsyncPlayer(fallbackUri, audioAttributes, null)
            }
        }
    }

    private fun prepareAsyncLocalFile(
        filePath: String,
        audioAttributes: AudioAttributes,
        fallbackUri: Uri?,
    ): Boolean {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(audioAttributes)
            player.setDataSource(filePath)
            player.isLooping = true
            player.setOnPreparedListener { ready ->
                if (isDestroyed || mediaPlayer !== ready) {
                    runCatching { ready.release() }
                } else {
                    runCatching { ready.start() }.onFailure {
                        stopAlarmSound()
                    }
                }
            }
            player.setOnErrorListener { failed, _, _ ->
                if (mediaPlayer === failed) {
                    stopAlarmSound()
                } else {
                    runCatching { failed.release() }
                }
                if (!isDestroyed && fallbackUri != null) {
                    prepareAsyncPlayer(fallbackUri, audioAttributes, null)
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
            false
        }
    }

    private fun prepareAsyncPlayer(
        uri: Uri,
        audioAttributes: AudioAttributes,
        fallbackUri: Uri?,
    ): Boolean {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(audioAttributes)
            player.setDataSource(applicationContext, uri)
            player.isLooping = true
            player.setOnPreparedListener { ready ->
                if (isDestroyed || mediaPlayer !== ready) {
                    runCatching { ready.release() }
                } else {
                    runCatching { ready.start() }.onFailure {
                        stopAlarmSound()
                    }
                }
            }
            player.setOnErrorListener { failed, _, _ ->
                if (mediaPlayer === failed) {
                    stopAlarmSound()
                } else {
                    runCatching { failed.release() }
                }
                if (!isDestroyed && fallbackUri != null && fallbackUri != uri) {
                    prepareAsyncPlayer(fallbackUri, audioAttributes, null)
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
            false
        }
    }

    private fun stopAlarmSound() {
        val current = mediaPlayer
        mediaPlayer = null
        current?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    private fun startVibration() {
        val activeVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        } ?: return

        vibrator = activeVibrator
        if (activeVibrator.hasVibrator()) {
            val effect = VibrationEffect.createWaveform(longArrayOf(0L, 450L, 450L), 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                activeVibrator.vibrate(effect, attrs)
            } else {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                activeVibrator.vibrate(effect, attrs)
            }
        }
    }

    private fun stopVibration() {
        vibrator?.cancel()
        vibrator = null
    }

    companion object {
        const val FOREGROUND_NOTIFICATION_ID = 4001
        private const val REQUEST_CODE_FULL_SCREEN = 4002
        private const val REQUEST_CODE_DISMISS = 4003
        private const val REQUEST_CODE_SNOOZE = 4004
        private const val AUTO_STOP_TIMEOUT_MS = 60_000L

        @Volatile
        var isRunning: Boolean = false

        @Volatile
        var currentHistoryId: Long = -1L

        private val pendingEarlyStatus = AtomicReference<AlarmHistoryStatus?>(null)

        fun recordPendingEarlyStatus(status: AlarmHistoryStatus) {
            pendingEarlyStatus.set(status)
        }

        fun clearActiveHistoryId(expectedHistoryId: Long) {
            if (expectedHistoryId <= 0L || currentHistoryId == expectedHistoryId) {
                currentHistoryId = -1L
            }
        }
    }
}
