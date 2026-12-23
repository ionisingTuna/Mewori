package com.mewori.app.core.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mewori.app.MainActivity
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlarmScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val alarmManager: AlarmManager?
        get() = context.getSystemService(AlarmManager::class.java)

    fun scheduleTaskAlarm(
        task: TaskItem,
        fromDate: LocalDate = LocalDate.now(),
        completedEpochDays: Set<Long> = emptySet(),
        cancelExistingSnooze: Boolean = false,
    ): Boolean {
        if (cancelExistingSnooze) {
            cancelByRequestCode(requestCodeForSnooze(task.id))
        }
        val hour = task.alarmHour ?: run {
            cancelTaskAlarm(task.id)
            return false
        }
        val minute = task.alarmMinute ?: run {
            cancelTaskAlarm(task.id)
            return false
        }
        val nowMillis = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        val targetDate = resolveNextTaskAlarmDate(
            task = task,
            fromDate = fromDate,
            nowMillis = nowMillis,
            zoneId = zoneId,
            completedEpochDays = completedEpochDays,
        ) ?: run {
            cancelByRequestCode(requestCodeForTask(task.id))
            if (!task.isRepeating || cancelExistingSnooze) {
                cancelByRequestCode(requestCodeForSnooze(task.id))
            }
            return false
        }

        val triggerAtMillis = targetDate
            .atTime(hour, minute)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        return scheduleExactClock(
            requestCode = requestCodeForTask(task.id),
            triggerAtMillis = triggerAtMillis,
            taskId = task.id,
            title = task.title,
            notes = task.notes,
            epochDay = targetDate.toEpochDay(),
            soundUri = task.soundUri,
            useAlarmClock = shouldUseAlarmClock(
                isSnooze = false,
                isTaskAlarm = task.itemType == PlanItemType.TASK,
                reminderOffset = 0,
            ),
        )
    }

    fun scheduleNextRepeatingTaskAlarm(
        task: TaskItem,
        triggeredEpochDay: Long = LocalDate.now().toEpochDay(),
        completedEpochDays: Set<Long> = emptySet(),
    ): Boolean {
        if (!task.alarmEnabled || !task.isRepeating) return false
        val nextFrom = LocalDate.ofEpochDay(triggeredEpochDay).plusDays(1)
        return scheduleTaskAlarm(
            task = task,
            fromDate = nextFrom,
            completedEpochDays = completedEpochDays,
            cancelExistingSnooze = false,
        )
    }

    fun scheduleSnooze(
        taskId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
        delayMinutes: Int = AlarmExtras.DEFAULT_SNOOZE_MINUTES,
    ): Boolean {
        val triggerAtMillis = System.currentTimeMillis() + delayMinutes * 60_000L
        return scheduleExactClock(
            requestCode = requestCodeForSnooze(taskId),
            triggerAtMillis = triggerAtMillis,
            taskId = taskId,
            title = title,
            notes = notes,
            epochDay = epochDay,
            soundUri = soundUri,
            isSnooze = true,
        )
    }

    fun cancelTaskAlarm(taskId: Long) {
        cancelByRequestCode(requestCodeForTask(taskId))
        cancelByRequestCode(requestCodeForSnooze(taskId))
    }

    fun scheduleSpecialDayReminders(
        specialDay: SpecialDay,
        fromDate: LocalDate = LocalDate.now(),
        cancelExistingSnooze: Boolean = true,
    ) {
        cancelSpecialDayReminders(specialDay.id, cancelSnooze = cancelExistingSnooze)
        if (!specialDay.remindMe) return

        val nowMillis = System.currentTimeMillis()
        val next = resolveNextSpecialDayReminder(
            specialDay = specialDay,
            fromDate = fromDate,
            nowMillis = nowMillis,
        ) ?: return
        val localizedContext = AppLocaleManager.wrapForWidgets(context)
        val offset = next.reminderOffset

        val countdownNote = when (offset) {
            0 -> localizedContext.getString(
                R.string.alarm_special_day_today,
                specialDay.title,
                specialDay.categoryLabel,
            )
            1 -> localizedContext.getString(
                R.string.alarm_special_day_tomorrow,
                specialDay.title,
            )
            else -> localizedContext.resources.getQuantityString(
                R.plurals.alarm_special_day_days_left,
                offset,
                specialDay.title,
                offset,
            )
        }

        scheduleExactClock(
            requestCode = requestCodeForSpecialDay(specialDay.id, offset),
            triggerAtMillis = next.triggerAtMillis,
            taskId = -specialDay.id,
            title = specialDay.title,
            notes = countdownNote,
            epochDay = next.targetDate.toEpochDay(),
            soundUri = null,
            reminderOffset = offset,
            useAlarmClock = shouldUseAlarmClock(
                isSnooze = false,
                isTaskAlarm = false,
                reminderOffset = offset,
            ),
        )
    }

    fun scheduleNextRepeatingSpecialDayReminder(
        specialDay: SpecialDay,
        triggeredEpochDay: Long = LocalDate.now().toEpochDay(),
    ) {
        if (!specialDay.remindMe || specialDay.repeatRule == SpecialDayRepeat.NONE) return
        val afterTriggered = LocalDate.ofEpochDay(triggeredEpochDay).plusDays(1)
        val today = LocalDate.now()
        val nextFrom = if (afterTriggered.isAfter(today)) afterTriggered else today
        scheduleSpecialDayReminders(
            specialDay = specialDay,
            fromDate = nextFrom,
            cancelExistingSnooze = false,
        )
    }

    fun cancelSpecialDayReminders(
        specialDayId: Long,
        cancelSnooze: Boolean = true,
    ) {
        for (offset in 0..MAX_SPECIAL_DAY_OFFSETS) {
            cancelByRequestCode(requestCodeForSpecialDay(specialDayId, offset))
        }
        if (cancelSnooze) {
            cancelByRequestCode(requestCodeForSnooze(-specialDayId))
        }
    }

    private fun cancelByRequestCode(requestCode: Int) {
        val manager = alarmManager ?: return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmExtras.ACTION_ALARM_TRIGGER
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            manager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleExactClock(
        requestCode: Int,
        triggerAtMillis: Long,
        taskId: Long,
        title: String,
        notes: String,
        epochDay: Long,
        soundUri: String?,
        isSnooze: Boolean = false,
        reminderOffset: Int = 0,
        useAlarmClock: Boolean = true,
    ): Boolean {
        val manager = alarmManager ?: return false

        val triggerIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmExtras.ACTION_ALARM_TRIGGER
            putExtra(AlarmExtras.EXTRA_TASK_ID, taskId)
            putExtra(AlarmExtras.EXTRA_TASK_TITLE, title)
            putExtra(AlarmExtras.EXTRA_TASK_NOTES, notes)
            putExtra(AlarmExtras.EXTRA_EPOCH_DAY, epochDay)
            putExtra(AlarmExtras.EXTRA_SOUND_URI, soundUri)
            putExtra(AlarmExtras.EXTRA_IS_SNOOZE, isSnooze)
            putExtra(AlarmExtras.EXTRA_REMINDER_OFFSET, reminderOffset)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            triggerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val canUseExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
        if (canUseExact) {
            if (useAlarmClock) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    REQUEST_CODE_ALARM_CLOCK_SHOW,
                    Intent(context, MainActivity::class.java).apply {
                        action = ACTION_ALARM_CLOCK_SHOW
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
                val exactOk = runCatching {
                    manager.setAlarmClock(clockInfo, pendingIntent)
                    true
                }.getOrDefault(false)
                if (exactOk) return true
            } else {
                val exactOk = runCatching {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                    true
                }.getOrDefault(false)
                if (exactOk) return true
            }
        }

        return runCatching {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            true
        }.getOrDefault(false)
    }

    private fun requestCodeForTask(taskId: Long): Int {
        return (taskId % 1_000_000L).toInt()
    }

    private fun requestCodeForSpecialDay(specialDayId: Long, dayOffset: Int): Int {
        val base = 1_500_000
        return base + ((specialDayId % 10_000L).toInt() * 32) + dayOffset
    }

    companion object {
        private const val REQUEST_CODE_ALARM_CLOCK_SHOW = 3_000_000
        private const val ACTION_ALARM_CLOCK_SHOW = "com.tempestian.mewori.action.ALARM_CLOCK_SHOW"
        private const val MAX_SPECIAL_DAY_OFFSETS = 14
        private const val MAX_REPEATING_SKIP_OCCURRENCES = 366
        internal const val MISSED_ALARM_LOOKBACK_MS = 24L * 60L * 60L * 1000L

        internal fun resolveMissedOneShotTaskTriggerMillis(
            task: TaskItem,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
            maxLookbackMillis: Long = MISSED_ALARM_LOOKBACK_MS,
        ): Long? {
            if (!task.alarmEnabled || task.isRepeating) return null
            if (task.effectiveCheckable && task.isCompleted) return null
            val hour = task.alarmHour ?: return null
            val minute = task.alarmMinute ?: return null
            val triggerAtMillis = LocalDate.ofEpochDay(task.epochDay)
                .atTime(hour, minute)
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()
            if (triggerAtMillis > nowMillis) return null
            val elapsed = nowMillis - triggerAtMillis
            return if (elapsed <= maxLookbackMillis) triggerAtMillis else null
        }

        internal fun resolveNextTaskAlarmDate(
            task: TaskItem,
            fromDate: LocalDate,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
            completedEpochDays: Set<Long> = emptySet(),
        ): LocalDate? {
            val hour = task.alarmHour ?: return null
            val minute = task.alarmMinute ?: return null
            if (!task.alarmEnabled || (!task.isRepeating && task.effectiveCheckable && task.isCompleted)) {
                return null
            }
            var targetDate = task.nextOccurrenceOnOrAfter(fromDate) ?: return null
            if (!task.isRepeating) {
                val triggerAtMillis = targetDate
                    .atTime(hour, minute)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
                return if (triggerAtMillis > nowMillis) targetDate else null
            }
            var attempts = 0
            while (attempts < MAX_REPEATING_SKIP_OCCURRENCES) {
                val triggerAtMillis = targetDate
                    .atTime(hour, minute)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
                val isCompletedOccurrence = task.effectiveCheckable &&
                    completedEpochDays.contains(targetDate.toEpochDay())
                if (triggerAtMillis > nowMillis && !isCompletedOccurrence) {
                    return targetDate
                }
                targetDate = task.nextOccurrenceOnOrAfter(targetDate.plusDays(1)) ?: return null
                attempts++
            }
            return null
        }

        internal fun shouldAdvanceSpecialDayCycle(
            reminderOffset: Int,
            targetEpochDay: Long,
            todayEpochDay: Long,
        ): Boolean {
            return (reminderOffset == 0 && todayEpochDay >= targetEpochDay) || todayEpochDay > targetEpochDay
        }

        internal fun requestCodeForSnooze(taskId: Long): Int {
            return if (taskId >= 0L) {
                2_000_000 + (taskId % 250_000L).toInt()
            } else {
                2_250_000 + (kotlin.math.abs(taskId) % 250_000L).toInt()
            }
        }

        internal data class NextSpecialDayReminder(
            val targetDate: LocalDate,
            val reminderOffset: Int,
            val triggerAtMillis: Long,
        )

        internal fun shouldUseAlarmClock(
            isSnooze: Boolean,
            isTaskAlarm: Boolean,
            reminderOffset: Int,
        ): Boolean {
            if (isSnooze) return true
            if (isTaskAlarm) return true
            return reminderOffset == 0
        }

        internal fun resolveNextSpecialDayReminder(
            specialDay: SpecialDay,
            fromDate: LocalDate,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): NextSpecialDayReminder? {
            if (!specialDay.remindMe) return null
            val targetDate = resolveNextSpecialDayTargetDate(specialDay, fromDate, nowMillis, zoneId) ?: return null
            val daysBefore = specialDay.remindDaysBefore.coerceIn(0, MAX_SPECIAL_DAY_OFFSETS)
            for (offset in daysBefore downTo 0) {
                val reminderDate = targetDate.minusDays(offset.toLong())
                val triggerMillis = reminderDate
                    .atTime(specialDay.remindHour, specialDay.remindMinute)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
                if (triggerMillis > nowMillis) {
                    return NextSpecialDayReminder(
                        targetDate = targetDate,
                        reminderOffset = offset,
                        triggerAtMillis = triggerMillis,
                    )
                }
            }
            return null
        }

        internal fun resolveNextSpecialDayTargetDate(
            specialDay: SpecialDay,
            fromDate: LocalDate,
            nowMillis: Long,
            zoneId: ZoneId = ZoneId.systemDefault(),
        ): LocalDate? {
            if (specialDay.repeatRule == SpecialDayRepeat.NONE) {
                return specialDay.nextStartOccurrenceOnOrAfter(fromDate)
            }
            var targetDate = specialDay.nextStartOccurrenceOnOrAfter(fromDate) ?: return null
            var attempts = 0
            while (attempts < MAX_REPEATING_SKIP_OCCURRENCES) {
                val occurrenceTriggerMillis = targetDate
                    .atTime(specialDay.remindHour, specialDay.remindMinute)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
                if (occurrenceTriggerMillis > nowMillis) {
                    return targetDate
                }
                targetDate = specialDay.nextStartOccurrenceOnOrAfter(targetDate.plusDays(1)) ?: return null
                attempts++
            }
            return null
        }
    }
}
