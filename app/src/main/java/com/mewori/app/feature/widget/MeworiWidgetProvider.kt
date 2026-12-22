package com.mewori.app.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.repository.TaskRepositoryImpl.Companion.toDomain
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.format.DateTimeFormatter

open class MeworiWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        MeworiWidgetRouter.launchProviderUpdate(
            pendingResult = goAsync(),
            context = context,
            kind = MeworiWidgetRouter.WidgetKind.TODAY,
            widgetIds = appWidgetIds,
            scheduleMidnight = true,
        )
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        MeworiWidgetRouter.launchProviderUpdate(
            pendingResult = goAsync(),
            context = context,
            kind = MeworiWidgetRouter.WidgetKind.TODAY,
            widgetIds = intArrayOf(appWidgetId),
            scheduleMidnight = false,
        )
    }

    override fun onEnabled(context: Context) {
        MeworiWidgetRouter.scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        MeworiWidgetRouter.cancelMidnightRefreshIfUnused(context)
    }

    private data class WidgetSummary(
        val dateLabel: String,
        val moodEmoji: String?,
        val countLabel: String,
        val tasksBody: String,
    )

    companion object {
        fun requestUpdate(context: Context) {
            MeworiWidgetRouter.requestUpdateAll(context)
        }

        internal suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val localizedContext = AppLocaleManager.wrapForWidgets(context)
            val summary = loadTodaySummary(context, localizedContext)
            appWidgetIds.forEach { widgetId ->
                updateWidgetView(context, localizedContext, appWidgetManager, widgetId, summary)
            }
        }

        private suspend fun loadTodaySummary(
            appContext: Context,
            localizedContext: Context,
        ): WidgetSummary {
            val today = LocalDate.now()
            val epochDay = today.toEpochDay()
            val locale = AppLocaleManager.resolveWidgetLocale(localizedContext)
            val calendarSystem = ThemePrefsCache.readCalendarSystem(appContext)
            val use24HourTime = ThemePrefsCache.readUse24HourTime(appContext)
            val dateText = MeworiDateFormatter.formatShortDayMonthWeekday(today, calendarSystem, locale)

            return try {
                if (MeworiWidgetRouter.isAppLockedForWidgets(appContext)) {
                    return WidgetSummary(
                        dateLabel = dateText,
                        moodEmoji = null,
                        countLabel = localizedContext.getString(R.string.widget_locked_title),
                        tasksBody = localizedContext.getString(R.string.widget_locked_desc),
                    )
                }
                val db = MeworiWidgetRouter.entryPoint(appContext).database()
                val completedIds = db.taskCompletionDao().getCompletedTaskIdsForDay(epochDay).toHashSet()
                val exclusionsByTask = db.taskExclusionDao().getAll()
                    .groupBy({ it.taskId }, { it.epochDay })
                    .mapValues { (_, days) -> days.toSet() }
                val todayItems = db.taskDao().getAll()
                    .map { it.toDomain(exclusionsByTask[it.id].orEmpty()) }
                    .filter { it.occursOn(today) }
                    .map { item ->
                        val done = if (!item.effectiveCheckable) {
                            false
                        } else if (item.isRepeating) {
                            completedIds.contains(item.id)
                        } else {
                            item.isCompleted
                        }
                        item.copy(isCompleted = done)
                    }
                    .sortedWith(
                        compareBy<TaskItem>(
                            { it.isCompleted },
                            { it.sortOrder },
                            { it.alarmHour == null },
                            { it.alarmHour ?: Int.MAX_VALUE },
                            { it.alarmMinute ?: Int.MAX_VALUE },
                            { it.createdAtMillis },
                        ),
                    )

                val todaySpecials = db.specialDayDao().getAll()
                    .map { entity ->
                        SpecialDay(
                            id = entity.id,
                            epochDay = entity.epochDay,
                            endEpochDay = entity.endEpochDay,
                            title = entity.title,
                            categoryLabel = entity.category,
                            repeatRule = runCatching { SpecialDayRepeat.valueOf(entity.repeatRule) }
                                .getOrDefault(SpecialDayRepeat.NONE),
                            repeatDaysMask = entity.repeatDaysMask,
                        )
                    }
                    .filter { it.occursOn(today) }

                val rawMood = db.diaryEntryDao().getByEpochDay(epochDay)?.mood
                    ?: db.dailyPageDao().getByEpochDay(epochDay)?.mood
                val pageMood = rawMood?.let { DailyMood.fromId(it) }

                val checkableItems = todayItems.filter { it.effectiveCheckable }
                val nonCheckableReminders = todayItems.filterNot { it.effectiveCheckable }
                val pendingCheckable = checkableItems.filterNot { it.isCompleted }

                val displayLines = buildList {
                    todaySpecials.forEach { add("★ ${it.title}") }
                    nonCheckableReminders.forEach { rem ->
                        val timePrefix = rem.formattedAlarmTime(use24HourTime)?.let { "$it " }.orEmpty()
                        add("🔔 $timePrefix${rem.title}")
                    }
                    pendingCheckable.forEach { task ->
                        val timePrefix = task.formattedAlarmTime(use24HourTime)?.let { "$it " }.orEmpty()
                        add("• $timePrefix${task.title}")
                    }
                }

                val lines = if (displayLines.isEmpty()) {
                    if (checkableItems.isEmpty()) {
                        localizedContext.getString(R.string.widget_no_tasks)
                    } else {
                        localizedContext.getString(R.string.widget_all_done)
                    }
                } else {
                    displayLines.take(4).joinToString(separator = "\n")
                }

                val countLabel = if (checkableItems.isEmpty()) {
                    ""
                } else {
                    localizedContext.resources.getQuantityString(
                        R.plurals.widget_task_progress,
                        checkableItems.size,
                        checkableItems.count { it.isCompleted },
                        checkableItems.size,
                    )
                }
                WidgetSummary(
                    dateLabel = dateText,
                    moodEmoji = pageMood?.emoji,
                    countLabel = countLabel,
                    tasksBody = lines,
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                WidgetSummary(
                    dateLabel = dateText,
                    moodEmoji = null,
                    countLabel = "",
                    tasksBody = localizedContext.getString(R.string.widget_no_tasks),
                )
            }
        }

        private fun updateWidgetView(
            appContext: Context,
            localizedContext: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            summary: WidgetSummary,
        ) {
            val views = RemoteViews(appContext.packageName, R.layout.widget_mewori_today)
            val palette = WidgetThemeHelper.resolve(appContext)
            WidgetThemeHelper.applyCardChrome(views, palette)
            WidgetThemeHelper.applyPill(views, R.id.widget_date_pill_bg, R.id.widget_date, palette)
            views.setTextColor(R.id.widget_title, palette.accent)
            views.setTextColor(R.id.widget_count, palette.inkMuted)
            views.setTextColor(R.id.widget_tasks_body, palette.inkPrimary)

            views.setTextViewText(R.id.widget_title, localizedContext.getString(R.string.widget_today_header))
            views.setTextViewText(R.id.widget_date, summary.dateLabel)
            views.setTextViewText(R.id.widget_count, summary.countLabel)
            views.setTextViewText(R.id.widget_tasks_body, summary.tasksBody)
            if (summary.moodEmoji != null) {
                views.setViewVisibility(R.id.widget_mood_badge, View.VISIBLE)
                views.setTextViewText(R.id.widget_mood_badge, summary.moodEmoji)
            } else {
                views.setViewVisibility(R.id.widget_mood_badge, View.GONE)
            }

            views.setOnClickPendingIntent(
                R.id.widget_root,
                MeworiWidgetRouter.launchPendingIntent(appContext, MeworiWidgetRouter.DEST_TODAY, 100),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
