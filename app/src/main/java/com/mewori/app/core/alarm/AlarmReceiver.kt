package com.mewori.app.core.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mewori.app.MainActivity
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.domain.model.AlarmHistoryStatus
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.TaskRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var alarmScheduler: AlarmScheduler

    @Inject
    lateinit var alarmHistoryRepository: AlarmHistoryRepository

    @Inject
    lateinit var specialDayRepository: SpecialDayRepository

    @Inject
    lateinit var taskRepository: TaskRepository

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(AlarmExtras.EXTRA_TASK_ID, -1L)
        val historyId = intent.getLongExtra(AlarmExtras.EXTRA_HISTORY_ID, -1L)
        val title = intent.getStringExtra(AlarmExtras.EXTRA_TASK_TITLE).orEmpty()
        val notes = intent.getStringExtra(AlarmExtras.EXTRA_TASK_NOTES).orEmpty()
        val epochDay = intent.getLongExtra(AlarmExtras.EXTRA_EPOCH_DAY, 0L)
        val soundUri = intent.getStringExtra(AlarmExtras.EXTRA_SOUND_URI)

        when (intent.action) {
            AlarmExtras.ACTION_ALARM_TRIGGER -> {
                val serviceIntent = Intent(context, AlarmPlaybackService::class.java).apply {
                    action = AlarmExtras.ACTION_ALARM_TRIGGER
                    putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
                    putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
                    putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
                    putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
                    putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
                }
                val serviceStarted = runCatching {
                    ContextCompat.startForegroundService(context, serviceIntent)
                    true
                }.getOrDefault(false)

                val isSnooze = intent.getBooleanExtra(AlarmExtras.EXTRA_IS_SNOOZE, false)
                val reminderOffset = intent.getIntExtra(AlarmExtras.EXTRA_REMINDER_OFFSET, 0)
                val isSpecialDay = taskId < 0L && intent.hasExtra(AlarmExtras.EXTRA_TASK_ID)
                val isTask = taskId > 0L
                val isOccurrenceOrPassed = AlarmScheduler.shouldAdvanceSpecialDayCycle(
                    reminderOffset = reminderOffset,
                    targetEpochDay = epochDay,
                    todayEpochDay = LocalDate.now().toEpochDay(),
                )
                val needsReschedule = !isSnooze && (isSpecialDay || isTask)

                if (!serviceStarted || needsReschedule) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            if (!serviceStarted) {
                                val safeTitle = title.ifBlank { context.getString(R.string.app_name) }
                                val fallbackHistoryId = runCatching {
                                    alarmHistoryRepository.recordTriggeredAlarm(
                                        taskId = taskId,
                                        epochDay = epochDay,
                                        title = safeTitle,
                                        notes = notes,
                                    )
                                }.getOrDefault(-1L)
                                postFallbackAlarmNotification(
                                    context = context,
                                    taskId = taskId,
                                    historyId = fallbackHistoryId,
                                    title = safeTitle,
                                    notes = notes,
                                    epochDay = epochDay,
                                    soundUri = soundUri,
                                )
                            }

                            if (!isSnooze && isSpecialDay) {
                                val specialDay = specialDayRepository.getById(-taskId)
                                if (specialDay != null && specialDay.remindMe) {
                                    if (isOccurrenceOrPassed) {
                                        if (specialDay.repeatRule != SpecialDayRepeat.NONE) {
                                            alarmScheduler.scheduleNextRepeatingSpecialDayReminder(
                                                specialDay = specialDay,
                                                triggeredEpochDay = epochDay,
                                            )
                                        }
                                    } else {
                                        alarmScheduler.scheduleSpecialDayReminders(
                                            specialDay = specialDay,
                                            fromDate = LocalDate.now(),
                                            cancelExistingSnooze = false,
                                        )
                                    }
                                }
                            } else if (!isSnooze && isTask) {
                                val task = taskRepository.getTaskById(taskId)
                                if (task != null && task.isRepeating) {
                                    val resolvedEpoch = if (epochDay > 0L) epochDay else LocalDate.now().toEpochDay()
                                    val nextFromEpoch = LocalDate.ofEpochDay(resolvedEpoch).plusDays(1).toEpochDay()
                                    val completedDays = taskRepository.getCompletedEpochDaysFrom(task.id, nextFromEpoch)
                                    alarmScheduler.scheduleNextRepeatingTaskAlarm(
                                        task = task,
                                        triggeredEpochDay = resolvedEpoch,
                                        completedEpochDays = completedDays,
                                    )
                                }
                            }
                        } catch (_: Throwable) {
                            // Ignore DB/scheduling failure in broadcast receiver
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            AlarmExtras.ACTION_ALARM_DISMISS -> {
                cancelFallbackAlarmNotification(context, taskId)
                runCatching {
                    context.getSystemService(NotificationManager::class.java)
                        ?.cancel(AlarmPlaybackService.FOREGROUND_NOTIFICATION_ID)
                }
                val effectiveHistoryId = if (historyId > 0L) historyId else AlarmPlaybackService.currentHistoryId
                if (effectiveHistoryId <= 0L) {
                    AlarmPlaybackService.recordPendingEarlyStatus(AlarmHistoryStatus.DISMISSED)
                } else {
                    AlarmPlaybackService.clearActiveHistoryId(effectiveHistoryId)
                }
                context.stopService(Intent(context, AlarmPlaybackService::class.java))
                if (effectiveHistoryId > 0L) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            alarmHistoryRepository.updateStatus(effectiveHistoryId, AlarmHistoryStatus.DISMISSED)
                        } catch (_: Throwable) {
                            // Ignore DB update failure
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }

            AlarmExtras.ACTION_ALARM_SNOOZE -> {
                cancelFallbackAlarmNotification(context, taskId)
                runCatching {
                    context.getSystemService(NotificationManager::class.java)
                        ?.cancel(AlarmPlaybackService.FOREGROUND_NOTIFICATION_ID)
                }
                val effectiveHistoryId = if (historyId > 0L) historyId else AlarmPlaybackService.currentHistoryId
                if (effectiveHistoryId <= 0L) {
                    AlarmPlaybackService.recordPendingEarlyStatus(AlarmHistoryStatus.SNOOZED)
                } else {
                    AlarmPlaybackService.clearActiveHistoryId(effectiveHistoryId)
                }
                context.stopService(Intent(context, AlarmPlaybackService::class.java))
                val snoozeMinutes = intent.getIntExtra(AlarmExtras.EXTRA_SNOOZE_MINUTES, -1)
                    .takeIf { it in UserPreferences.ALLOWED_SNOOZE_MINUTES }
                    ?: ThemePrefsCache.readSnoozeMinutes(context)
                if (taskId != 0L && intent.hasExtra(AlarmExtras.EXTRA_TASK_ID)) {
                    alarmScheduler.scheduleSnooze(
                        taskId = taskId,
                        title = title,
                        notes = notes,
                        epochDay = epochDay,
                        soundUri = soundUri,
                        delayMinutes = snoozeMinutes,
                    )
                }
                if (effectiveHistoryId > 0L) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            alarmHistoryRepository.updateStatus(effectiveHistoryId, AlarmHistoryStatus.SNOOZED)
                        } catch (_: Throwable) {
                            // Ignore DB update failure
                        } finally {
                            pendingResult.finish()
                        }
                    }
                }
            }
        }
    }

    private fun postFallbackAlarmNotification(
        context: Context,
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
    ) {
        AlarmNotificationChannels.createAll(context)
        val idOffset = (kotlin.math.abs(taskId) % 500L).toInt()
        val notificationId = FALLBACK_NOTIFICATION_BASE_ID + idOffset

        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = createFallbackActionIntent(
            context = context,
            action = AlarmExtras.ACTION_ALARM_DISMISS,
            requestCode = FALLBACK_DISMISS_BASE_CODE + idOffset,
            taskId = taskId,
            historyId = historyId,
            title = title,
            notes = notes,
            epochDay = epochDay,
            soundUri = soundUri,
        )
        val snoozeIntent = createFallbackActionIntent(
            context = context,
            action = AlarmExtras.ACTION_ALARM_SNOOZE,
            requestCode = FALLBACK_SNOOZE_BASE_CODE + idOffset,
            taskId = taskId,
            historyId = historyId,
            title = title,
            notes = notes,
            epochDay = epochDay,
            soundUri = soundUri,
        )

        val localizedContext = AppLocaleManager.wrapForWidgets(context)
        val snoozeMinutes = ThemePrefsCache.readSnoozeMinutes(context)
        val notification = NotificationCompat.Builder(context, AlarmNotificationChannels.MISSED_ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(title.ifBlank { localizedContext.getString(R.string.app_name) })
            .setContentText(notes.ifBlank { localizedContext.getString(R.string.alarm_notification_default_text) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, localizedContext.getString(R.string.alarm_action_dismiss), dismissIntent)
            .addAction(0, localizedContext.getString(R.string.alarm_action_snooze, snoozeMinutes), snoozeIntent)
            .build()

        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(notificationId, notification)
        }
    }

    private fun cancelFallbackAlarmNotification(context: Context, taskId: Long) {
        val idOffset = (kotlin.math.abs(taskId) % 500L).toInt()
        val notificationId = FALLBACK_NOTIFICATION_BASE_ID + idOffset
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
        }
    }

    private fun createFallbackActionIntent(
        context: Context,
        action: String,
        requestCode: Int,
        taskId: Long,
        historyId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
            putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
            putExtra(AlarmExtras.EXTRA_HISTORY_ID, historyId)
            putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
            putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
            putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
            putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val FALLBACK_NOTIFICATION_BASE_ID = 4100
        private const val FALLBACK_DISMISS_BASE_CODE = 4200
        private const val FALLBACK_SNOOZE_BASE_CODE = 4700
    }
}
