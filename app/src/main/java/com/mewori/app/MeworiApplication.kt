package com.mewori.app

import android.app.Application
import android.content.res.Configuration
import com.mewori.app.core.alarm.AlarmNotificationChannels
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.util.BackupManager
import com.mewori.app.core.util.LocalBitmapCache
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.feature.widget.MeworiWidgetRouter
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltAndroidApp
class MeworiApplication : Application() {

    @Inject
    lateinit var taskRepository: TaskRepository

    @Inject
    lateinit var specialDayRepository: SpecialDayRepository

    @Inject
    lateinit var alarmScheduler: AlarmScheduler

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        AlarmNotificationChannels.createAll(this)
        if (BackupManager.detectInstalledDatabaseDowngradeVersion(this) != null) {
            return
        }
        MeworiWidgetRouter.requestUpdateAll(this)
        MeworiWidgetRouter.scheduleMidnightRefresh(this)

        if (BackupManager.needsAlarmsReschedule(this)) {
            appScope.launch {
                runCatching {
                    val completedByTask = taskRepository.getCompletedEpochDaysMapFrom(LocalDate.now().toEpochDay())
                    taskRepository.getAllActiveAlarmTasks().forEach { task ->
                        alarmScheduler.scheduleTaskAlarm(
                            task = task,
                            completedEpochDays = completedByTask[task.id].orEmpty(),
                            cancelExistingSnooze = false,
                        )
                    }
                    specialDayRepository.getAllActiveReminders().forEach { specialDay ->
                        alarmScheduler.scheduleSpecialDayReminders(
                            specialDay = specialDay,
                            cancelExistingSnooze = false,
                        )
                    }
                    MeworiWidgetRouter.updateAllNow(this@MeworiApplication)
                    BackupManager.clearAlarmsNeedReschedule(this@MeworiApplication)
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        MeworiWidgetRouter.requestUpdateAll(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        LocalBitmapCache.trimMemory(level)
    }
}
