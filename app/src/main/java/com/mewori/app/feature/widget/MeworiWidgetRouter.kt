package com.mewori.app.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mewori.app.MainActivity
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.util.EnumMap
import java.util.concurrent.atomic.AtomicBoolean

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun database(): MeworiDatabase
    fun userPreferencesDataStore(): UserPreferencesDataStore
}

object MeworiWidgetRouter {
    const val EXTRA_WIDGET_DESTINATION = "mewori_widget_destination"
    const val DEST_TODAY = "today"
    const val DEST_UPCOMING = "upcoming"
    const val DEST_DIARY_TODAY = "diary_today"
    const val DEST_CYCLE = "cycle"
    const val DEST_SETTINGS = "settings"
    const val ACTION_WIDGET_MIDNIGHT_REFRESH = "com.tempestian.mewori.action.WIDGET_MIDNIGHT_REFRESH"
    private const val REQUEST_CODE_MIDNIGHT_REFRESH = 9001

    enum class WidgetKind(val providerClass: Class<out AppWidgetProvider>) {
        TODAY(com.tempestian.mewori.widget.MeworiWidgetProvider::class.java),
        PLANNED(com.tempestian.mewori.widget.MeworiPlannedWidgetProvider::class.java),
        DIARY_MOOD(com.tempestian.mewori.widget.MeworiDiaryMoodWidgetProvider::class.java),
        CYCLE(com.tempestian.mewori.widget.MeworiCycleWidgetProvider::class.java),
    }

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutexes = EnumMap<WidgetKind, Mutex>(WidgetKind::class.java).apply {
        WidgetKind.entries.forEach { put(it, Mutex()) }
    }
    private val dirtyFlags = EnumMap<WidgetKind, AtomicBoolean>(WidgetKind::class.java).apply {
        WidgetKind.entries.forEach { put(it, AtomicBoolean(false)) }
    }

    fun entryPoint(context: Context): WidgetEntryPoint {
        return EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        )
    }

    private const val WIDGET_LAUNCH_REQUEST_CODE_BASE = 9_100

    fun launchPendingIntent(
        context: Context,
        destination: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.tempestian.mewori.action.WIDGET_LAUNCH.$destination"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_DESTINATION, destination)
        }
        return PendingIntent.getActivity(
            context,
            WIDGET_LAUNCH_REQUEST_CODE_BASE + requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    internal fun launchProviderUpdate(
        pendingResult: BroadcastReceiver.PendingResult,
        context: Context,
        kind: WidgetKind,
        widgetIds: IntArray,
        scheduleMidnight: Boolean,
    ) {
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                try {
                    withTimeoutOrNull(8_000L) {
                        updateKindNow(appContext, kind, widgetIds)
                    }
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
                if (scheduleMidnight) {
                    try {
                        scheduleMidnightRefreshNow(appContext)
                    } catch (t: Throwable) {
                        if (t is kotlinx.coroutines.CancellationException) throw t
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal suspend fun updateKindNow(
        context: Context,
        kind: WidgetKind,
        explicitIds: IntArray? = null,
    ) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val initialIds = mergeWidgetIds(
            manager.getAppWidgetIds(ComponentName(appContext, kind.providerClass)),
            explicitIds,
        )
        if (initialIds.isEmpty()) return

        val dirty = dirtyFlags.getValue(kind)
        val mutex = mutexes.getValue(kind)
        dirty.set(true)
        mutex.withLock {
            while (dirty.getAndSet(false)) {
                val resolvedIds = mergeWidgetIds(
                    manager.getAppWidgetIds(ComponentName(appContext, kind.providerClass)),
                    explicitIds,
                )
                if (resolvedIds.isNotEmpty()) {
                    dispatchUpdate(appContext, manager, kind, resolvedIds)
                }
            }
        }
    }

    suspend fun updateAllNow(context: Context) {
        val appContext = context.applicationContext
        WidgetKind.entries.forEach { kind ->
            updateKindNow(appContext, kind)
        }
    }

    fun requestUpdateAll(context: Context) {
        val appContext = context.applicationContext
        widgetScope.launch {
            val manager = AppWidgetManager.getInstance(appContext)
            var anyActive = false
            WidgetKind.entries.forEach { kind ->
                val ids = manager.getAppWidgetIds(ComponentName(appContext, kind.providerClass))
                if (ids.isNotEmpty()) {
                    anyActive = true
                    dirtyFlags.getValue(kind).set(true)
                    widgetScope.launch {
                        updateKindNow(appContext, kind)
                    }
                }
            }
            if (anyActive) {
                scheduleMidnightRefreshLocked(appContext)
            } else {
                cancelMidnightRefresh(appContext)
            }
        }
    }

    fun hasAnyActiveWidgets(context: Context): Boolean {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        return WidgetKind.entries.any { kind ->
            manager.getAppWidgetIds(ComponentName(appContext, kind.providerClass)).isNotEmpty()
        }
    }

    fun scheduleMidnightRefresh(context: Context) {
        val appContext = context.applicationContext
        widgetScope.launch {
            scheduleMidnightRefreshNow(appContext)
        }
    }

    suspend fun scheduleMidnightRefreshNow(context: Context) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            cancelMidnightRefresh(appContext)
            return@withContext
        }
        scheduleMidnightRefreshLocked(appContext)
    }

    internal fun shouldUseExactMidnightRefresh(sdkInt: Int, canScheduleExactAlarms: Boolean): Boolean {
        return sdkInt < Build.VERSION_CODES.S || canScheduleExactAlarms
    }

    private fun scheduleMidnightRefreshLocked(appContext: Context) {
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pi = midnightPendingIntent(appContext, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            ?: return
        val triggerAtMillis = nextMidnightTriggerMillis()
        val canExact = shouldUseExactMidnightRefresh(
            sdkInt = Build.VERSION.SDK_INT,
            canScheduleExactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms(),
        )
        val exactScheduled = if (canExact) {
            runCatching {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                true
            }.getOrDefault(false)
        } else {
            false
        }
        if (!exactScheduled) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }.onFailure {
                runCatching {
                    alarmManager.set(AlarmManager.RTC, triggerAtMillis, pi)
                }
            }
        }
    }

    fun cancelMidnightRefresh(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pi = midnightPendingIntent(appContext, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            ?: return
        alarmManager.cancel(pi)
        pi.cancel()
    }

    fun cancelMidnightRefreshIfUnused(context: Context) {
        val appContext = context.applicationContext
        if (!hasAnyActiveWidgets(appContext)) {
            cancelMidnightRefresh(appContext)
        }
    }

    internal fun shouldRedactWidgetContent(appLockEnabled: Boolean): Boolean = appLockEnabled

    internal suspend fun isAppLockedForWidgets(appContext: Context): Boolean {
        val enabled = runCatching {
            entryPoint(appContext).userPreferencesDataStore().preferencesFlow.first().appLockEnabled
        }.getOrElse {
            runCatching { ThemePrefsCache.read(appContext).appLockEnabled }.getOrDefault(false)
        }
        return shouldRedactWidgetContent(enabled)
    }

    internal fun nextMidnightTriggerMillis(now: ZonedDateTime = ZonedDateTime.now()): Long {
        return now.toLocalDate()
            .plusDays(1)
            .atStartOfDay(now.zone)
            .toInstant()
            .toEpochMilli() + 5_000L
    }

    private fun midnightPendingIntent(context: Context, flags: Int): PendingIntent? {
        val intent = Intent(context, WidgetMidnightRefreshReceiver::class.java).apply {
            action = ACTION_WIDGET_MIDNIGHT_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MIDNIGHT_REFRESH,
            intent,
            flags,
        )
    }

    private fun mergeWidgetIds(currentIds: IntArray, explicitIds: IntArray?): IntArray {
        if (explicitIds == null || explicitIds.isEmpty()) return currentIds
        if (currentIds.isEmpty()) return explicitIds.distinct().toIntArray()
        return (currentIds.asSequence() + explicitIds.asSequence()).distinct().toList().toIntArray()
    }

    private suspend fun dispatchUpdate(
        context: Context,
        manager: AppWidgetManager,
        kind: WidgetKind,
        widgetIds: IntArray,
    ) {
        when (kind) {
            WidgetKind.TODAY -> MeworiWidgetProvider.updateWidgets(context, manager, widgetIds)
            WidgetKind.PLANNED -> MeworiPlannedWidgetProvider.updateWidgets(context, manager, widgetIds)
            WidgetKind.DIARY_MOOD -> MeworiDiaryMoodWidgetProvider.updateWidgets(context, manager, widgetIds)
            WidgetKind.CYCLE -> MeworiCycleWidgetProvider.updateWidgets(context, manager, widgetIds)
        }
    }
}
