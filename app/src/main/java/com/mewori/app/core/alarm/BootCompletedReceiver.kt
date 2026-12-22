package com.mewori.app.core.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.feature.widget.MeworiWidgetRouter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject
    lateinit var taskRepository: TaskRepository

    @Inject
    lateinit var specialDayRepository: SpecialDayRepository

    @Inject
    lateinit var alarmScheduler: AlarmScheduler

    @Inject
    lateinit var alarmHistoryRepository: AlarmHistoryRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (!isSupportedAction(intent.action, Build.VERSION.SDK_INT)) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val nowMillis = System.currentTimeMillis()
                val completedByTask = taskRepository.getCompletedEpochDaysMapFrom(LocalDate.now().toEpochDay())
                taskRepository.getAllActiveAlarmTasks().forEach { task ->
                    val scheduled = alarmScheduler.scheduleTaskAlarm(
                        task = task,
                        completedEpochDays = completedByTask[task.id].orEmpty(),
                        cancelExistingSnooze = false,
                    )
                    if (!scheduled) {
                        val missedAt = AlarmScheduler.resolveMissedOneShotTaskTriggerMillis(
                            task = task,
                            nowMillis = nowMillis,
                        )
                        if (missedAt != null && !alarmHistoryRepository.hasRecordForTaskOnDay(task.id, task.epochDay)) {
                            alarmHistoryRepository.recordTriggeredAlarm(
                                taskId = task.id,
                                epochDay = task.epochDay,
                                title = task.title,
                                notes = task.notes,
                                triggeredAtMillis = missedAt,
                            )
                            AlarmNotificationChannels.postMissedAlarmNotification(
                                context = context,
                                taskId = task.id,
                                title = task.title,
                                notes = task.notes,
                            )
                        }
                    }
                }
                specialDayRepository.getAllActiveReminders().forEach { specialDay ->
                    alarmScheduler.scheduleSpecialDayReminders(
                        specialDay = specialDay,
                        cancelExistingSnooze = false,
                    )
                }
                withTimeoutOrNull(8_000L) {
                    MeworiWidgetRouter.updateAllNow(context)
                }
                MeworiWidgetRouter.scheduleMidnightRefreshNow(context)
            } catch (_: Throwable) {
                // Ignore recovery errors in boot receiver
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        internal const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        internal const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"

        private val VALID_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_QUICKBOOT_POWERON,
            ACTION_HTC_QUICKBOOT_POWERON,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
        )

        internal fun isSupportedAction(action: String?, sdkInt: Int): Boolean {
            if (action == null) return false
            if (action in VALID_ACTIONS) return true
            return sdkInt >= Build.VERSION_CODES.S &&
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        }
    }
}
