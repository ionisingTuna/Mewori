package com.mewori.app.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.data.repository.TaskRepositoryImpl.Companion.toDomain
import com.mewori.app.domain.model.CycleLog
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate

open class MeworiPlannedWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        MeworiWidgetRouter.launchProviderUpdate(
            pendingResult = goAsync(),
            context = context,
            kind = MeworiWidgetRouter.WidgetKind.PLANNED,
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
            kind = MeworiWidgetRouter.WidgetKind.PLANNED,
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

    private data class PlannedWidgetItem(
        val title: String,
        val badge: String,
        val customColorInt: Int?,
        val sortEpochDay: Long,
    )

    companion object {
        private const val MAX_REPEATING_SKIP_OCCURRENCES = 14

        private data class PlannedWidgetState(
            val totalCount: Int,
            val items: List<PlannedWidgetItem>,
            val isLocked: Boolean = false,
        )

        internal suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val localizedContext = AppLocaleManager.wrapForWidgets(context)
            val state = loadUpcomingEvents(context, localizedContext)
            appWidgetIds.forEach { widgetId ->
                updateWidgetView(context, localizedContext, appWidgetManager, widgetId, state)
            }
        }

        private suspend fun loadUpcomingEvents(
            appContext: Context,
            localizedContext: Context,
        ): PlannedWidgetState {
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()
            return try {
                val entryPoint = MeworiWidgetRouter.entryPoint(appContext)
                val db = entryPoint.database()
                val prefs = entryPoint.userPreferencesDataStore().preferencesFlow.first()
                if (MeworiWidgetRouter.shouldRedactWidgetContent(prefs.appLockEnabled)) {
                    return PlannedWidgetState(totalCount = 0, items = emptyList(), isLocked = true)
                }

                val completedKeys = db.taskCompletionDao().getFromDay(todayEpoch)
                    .mapTo(HashSet()) { it.taskId to it.epochDay }
                val exclusionsByTask = db.taskExclusionDao().getAll()
                    .groupBy({ it.taskId }, { it.epochDay })
                    .mapValues { (_, days) -> days.toSet() }

                val taskItems = db.taskDao().getAll()
                    .map { it.toDomain(exclusionsByTask[it.id].orEmpty()) }
                    .mapNotNull { task ->
                        var nextDate = task.nextOccurrenceOnOrAfter(today) ?: return@mapNotNull null
                        var nextEpoch = nextDate.toEpochDay()
                        if (task.effectiveCheckable) {
                            if (task.isRepeating) {
                                var attempts = 0
                                while (completedKeys.contains(task.id to nextEpoch) && attempts < MAX_REPEATING_SKIP_OCCURRENCES) {
                                    nextDate = task.nextOccurrenceOnOrAfter(nextDate.plusDays(1)) ?: return@mapNotNull null
                                    nextEpoch = nextDate.toEpochDay()
                                    attempts++
                                }
                                if (completedKeys.contains(task.id to nextEpoch)) {
                                    return@mapNotNull null
                                }
                            } else if (task.isCompleted) {
                                return@mapNotNull null
                            }
                        }
                        val prefix = if (task.itemType == PlanItemType.REMINDER) "🔔 " else "✓ "
                        val daysLeft = nextEpoch - todayEpoch
                        PlannedWidgetItem(
                            title = "$prefix${task.title}",
                            badge = formatBadge(localizedContext, daysLeft),
                            customColorInt = task.colorArgb?.toInt(),
                            sortEpochDay = nextEpoch,
                        )
                    }

                val specialItems = db.specialDayDao().getAll()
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
                            remindMe = entity.remindMe,
                            remindDaysBefore = entity.remindDaysBefore,
                            remindHour = entity.remindHour,
                            remindMinute = entity.remindMinute,
                            colorArgb = entity.colorArgb,
                            createdAtMillis = entity.createdAtMillis,
                        )
                    }
                    .mapNotNull { day ->
                        val nextDate = day.nextOccurrenceOnOrAfter(today) ?: return@mapNotNull null
                        val daysLeft = nextDate.toEpochDay() - todayEpoch
                        PlannedWidgetItem(
                            title = "★ ${day.title}",
                            badge = formatBadge(localizedContext, daysLeft),
                            customColorInt = day.colorArgb?.toInt(),
                            sortEpochDay = nextDate.toEpochDay(),
                        )
                    }

                val cycleItems = if (prefs.cycleTrackingEnabled) {
                    val cycleLogs = db.cycleLogDao().getAll().map { entity ->
                        CycleLog(
                            id = entity.id,
                            startEpochDay = entity.startEpochDay,
                            durationDays = entity.durationDays,
                            notes = entity.notes,
                            createdAtMillis = entity.createdAtMillis,
                        )
                    }
                    val effectiveLastStart = CycleCalculator.effectiveLastStartEpochDay(
                        logs = cycleLogs,
                        fallbackLastStartEpochDay = prefs.lastPeriodStartEpochDay,
                    )
                    val effectiveDuration = CycleCalculator.effectivePeriodDurationDays(
                        logs = cycleLogs,
                        fallbackDurationDays = prefs.periodDurationDays,
                    )
                    CycleCalculator.upcomingPredictedWindows(
                        lastStartEpochDay = effectiveLastStart,
                        cycleLengthDays = prefs.cycleLengthDays,
                        periodDurationDays = effectiveDuration,
                        fromDate = today,
                        count = 1,
                    ).map { window ->
                        val daysLeft = (window.startEpochDay - todayEpoch).coerceAtLeast(0L)
                        PlannedWidgetItem(
                            title = "♥ ${localizedContext.getString(R.string.cycle_predicted_title)}",
                            badge = formatBadge(localizedContext, daysLeft),
                            customColorInt = prefs.cycleColorArgb.toInt(),
                            sortEpochDay = maxOf(window.startEpochDay, todayEpoch),
                        )
                    }
                } else {
                    emptyList()
                }

                val allSorted = (taskItems + specialItems + cycleItems).sortedBy { it.sortEpochDay }
                PlannedWidgetState(totalCount = allSorted.size, items = allSorted.take(4))
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                PlannedWidgetState(totalCount = 0, items = emptyList())
            }
        }

        private fun formatBadge(localizedContext: Context, daysLeft: Long): String = when (daysLeft) {
            0L -> localizedContext.getString(R.string.special_day_today)
            1L -> localizedContext.getString(R.string.special_day_tomorrow)
            else -> localizedContext.resources.getQuantityString(
                R.plurals.special_day_days_left,
                daysLeft.toInt(),
                daysLeft,
            )
        }

        private fun updateWidgetView(
            appContext: Context,
            localizedContext: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            state: PlannedWidgetState,
        ) {
            val views = RemoteViews(appContext.packageName, R.layout.widget_mewori_planned)
            val palette = WidgetThemeHelper.resolve(appContext)
            WidgetThemeHelper.applyCardChrome(views, palette)
            WidgetThemeHelper.applyPill(views, R.id.widget_planned_count_bg, R.id.widget_planned_count, palette)
            views.setTextColor(R.id.widget_planned_header, palette.accent)
            views.setTextColor(R.id.widget_planned_empty, palette.inkSecondary)

            views.setTextViewText(R.id.widget_planned_header, localizedContext.getString(R.string.widget_planned_name))
            views.setTextViewText(
                R.id.widget_planned_empty,
                localizedContext.getString(
                    if (state.isLocked) R.string.widget_locked_desc else R.string.widget_planned_empty,
                ),
            )
            views.setTextViewText(
                R.id.widget_planned_count,
                if (state.isLocked) localizedContext.getString(R.string.widget_locked_title) else state.totalCount.toString(),
            )

            val rowIds = listOf(
                Triple(R.id.widget_planned_row_1, R.id.widget_planned_dot_1, R.id.widget_planned_title_1 to R.id.widget_planned_badge_1),
                Triple(R.id.widget_planned_row_2, R.id.widget_planned_dot_2, R.id.widget_planned_title_2 to R.id.widget_planned_badge_2),
                Triple(R.id.widget_planned_row_3, R.id.widget_planned_dot_3, R.id.widget_planned_title_3 to R.id.widget_planned_badge_3),
                Triple(R.id.widget_planned_row_4, R.id.widget_planned_dot_4, R.id.widget_planned_title_4 to R.id.widget_planned_badge_4),
            )

            if (state.items.isEmpty()) {
                views.setViewVisibility(R.id.widget_planned_empty, View.VISIBLE)
                views.setViewVisibility(R.id.widget_planned_list, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_planned_empty, View.GONE)
                views.setViewVisibility(R.id.widget_planned_list, View.VISIBLE)
                rowIds.forEachIndexed { index, (rowId, dotId, textPair) ->
                    val item = state.items.getOrNull(index)
                    if (item != null) {
                        views.setViewVisibility(rowId, View.VISIBLE)
                        views.setTextColor(dotId, item.customColorInt ?: palette.accent)
                        views.setTextColor(textPair.first, palette.inkPrimary)
                        views.setTextColor(textPair.second, palette.inkSecondary)
                        views.setTextViewText(textPair.first, item.title)
                        views.setTextViewText(textPair.second, item.badge)
                    } else {
                        views.setViewVisibility(rowId, View.GONE)
                    }
                }
            }

            views.setOnClickPendingIntent(
                R.id.widget_planned_root,
                MeworiWidgetRouter.launchPendingIntent(appContext, MeworiWidgetRouter.DEST_UPCOMING, 101),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
