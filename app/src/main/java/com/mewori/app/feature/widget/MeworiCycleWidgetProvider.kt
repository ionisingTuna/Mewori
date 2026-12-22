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
import com.mewori.app.core.util.CyclePhase
import com.mewori.app.domain.model.CycleLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate

open class MeworiCycleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        MeworiWidgetRouter.launchProviderUpdate(
            pendingResult = goAsync(),
            context = context,
            kind = MeworiWidgetRouter.WidgetKind.CYCLE,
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
            kind = MeworiWidgetRouter.WidgetKind.CYCLE,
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

    internal data class CycleWidgetSummary(
        val phaseLabel: String,
        val headline: String,
        val subtitle: String,
        val progressPercent: Int,
        val showProgress: Boolean,
        val openSettingsOnClick: Boolean = false,
    )

    companion object {
        internal suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val localizedContext = AppLocaleManager.wrapForWidgets(context)
            val summary = loadCycleSummary(context, localizedContext)
            appWidgetIds.forEach { widgetId ->
                updateWidgetView(context, localizedContext, appWidgetManager, widgetId, summary)
            }
        }

        private suspend fun loadCycleSummary(
            appContext: Context,
            localizedContext: Context,
        ): CycleWidgetSummary {
            return try {
                val entryPoint = MeworiWidgetRouter.entryPoint(appContext)
                val prefs = entryPoint.userPreferencesDataStore().preferencesFlow.first()
                if (MeworiWidgetRouter.shouldRedactWidgetContent(prefs.appLockEnabled)) {
                    return CycleWidgetSummary(
                        phaseLabel = "",
                        headline = localizedContext.getString(R.string.widget_locked_title),
                        subtitle = localizedContext.getString(R.string.widget_locked_desc),
                        progressPercent = 0,
                        showProgress = false,
                        openSettingsOnClick = false,
                    )
                }
                if (!prefs.cycleTrackingEnabled) {
                    return CycleWidgetSummary(
                        phaseLabel = "",
                        headline = localizedContext.getString(R.string.widget_cycle_disabled_title),
                        subtitle = localizedContext.getString(R.string.widget_cycle_disabled_desc),
                        progressPercent = 0,
                        showProgress = false,
                        openSettingsOnClick = true,
                    )
                }
                val cycleLogs = entryPoint.database().cycleLogDao().getAll().map { entity ->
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
                val status = CycleCalculator.currentStatus(
                    lastStartEpochDay = effectiveLastStart,
                    cycleLengthDays = prefs.cycleLengthDays,
                    periodDurationDays = effectiveDuration,
                    today = LocalDate.now(),
                ) ?: return CycleWidgetSummary(
                    phaseLabel = "",
                    headline = localizedContext.getString(R.string.cycle_not_set),
                    subtitle = localizedContext.getString(R.string.widget_cycle_set_prompt),
                    progressPercent = 0,
                    showProgress = false,
                )

                val phaseLabel = when (status.phase) {
                    CyclePhase.MENSTRUAL -> localizedContext.getString(R.string.cycle_phase_menstrual)
                    CyclePhase.FOLLICULAR -> localizedContext.getString(R.string.cycle_phase_follicular)
                    CyclePhase.FERTILE -> localizedContext.getString(R.string.cycle_phase_fertile)
                    CyclePhase.LUTEAL -> localizedContext.getString(R.string.cycle_phase_luteal)
                    CyclePhase.LATE -> localizedContext.getString(R.string.cycle_phase_late)
                }
                val headline = when {
                    status.lateDays > 0L -> localizedContext.resources.getQuantityString(
                        R.plurals.cycle_late_days_headline,
                        status.lateDays.toInt(),
                        status.lateDays,
                    )
                    status.daysUntilNextPeriod == 0L -> localizedContext.getString(R.string.cycle_expected_today_headline)
                    else -> localizedContext.resources.getQuantityString(
                        R.plurals.cycle_days_until_next_headline,
                        status.daysUntilNextPeriod.toInt(),
                        status.daysUntilNextPeriod,
                    )
                }
                val subtitle = localizedContext.getString(
                    R.string.cycle_day_progress_short,
                    status.cycleDay,
                    status.cycleLengthDays,
                )
                CycleWidgetSummary(
                    phaseLabel = phaseLabel,
                    headline = headline,
                    subtitle = subtitle,
                    progressPercent = (status.progressFraction * 100f).toInt().coerceIn(0, 100),
                    showProgress = true,
                )
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                errorSummary(
                    headline = localizedContext.getString(R.string.widget_cycle_error_title),
                    subtitle = localizedContext.getString(R.string.widget_cycle_error_desc),
                )
            }
        }

        internal fun errorSummary(headline: String, subtitle: String): CycleWidgetSummary {
            return CycleWidgetSummary(
                phaseLabel = "",
                headline = headline,
                subtitle = subtitle,
                progressPercent = 0,
                showProgress = false,
                openSettingsOnClick = false,
            )
        }

        private fun updateWidgetView(
            appContext: Context,
            localizedContext: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            summary: CycleWidgetSummary,
        ) {
            val views = RemoteViews(appContext.packageName, R.layout.widget_mewori_cycle)
            val palette = WidgetThemeHelper.resolve(appContext)
            WidgetThemeHelper.applyCardChrome(views, palette)
            WidgetThemeHelper.applyPill(views, R.id.widget_cycle_phase_bg, R.id.widget_cycle_phase, palette)
            WidgetThemeHelper.applyProgressColors(views, R.id.widget_cycle_progress, palette)
            views.setTextColor(R.id.widget_cycle_header, palette.accent)
            views.setTextColor(R.id.widget_cycle_headline, palette.inkPrimary)
            views.setTextColor(R.id.widget_cycle_sub, palette.inkSecondary)

            views.setTextViewText(R.id.widget_cycle_header, localizedContext.getString(R.string.widget_cycle_name))
            if (summary.phaseLabel.isNotBlank()) {
                views.setViewVisibility(R.id.widget_cycle_phase_container, View.VISIBLE)
                views.setTextViewText(R.id.widget_cycle_phase, summary.phaseLabel)
            } else {
                views.setViewVisibility(R.id.widget_cycle_phase_container, View.GONE)
            }
            views.setTextViewText(R.id.widget_cycle_headline, summary.headline)
            views.setTextViewText(R.id.widget_cycle_sub, summary.subtitle)
            views.setViewVisibility(
                R.id.widget_cycle_progress,
                if (summary.showProgress) View.VISIBLE else View.GONE,
            )
            views.setProgressBar(R.id.widget_cycle_progress, 100, summary.progressPercent, false)

            val clickDestination = if (summary.openSettingsOnClick) {
                MeworiWidgetRouter.DEST_SETTINGS
            } else {
                MeworiWidgetRouter.DEST_CYCLE
            }
            val clickRequestCode = if (summary.openSettingsOnClick) 104 else 103
            views.setOnClickPendingIntent(
                R.id.widget_cycle_root,
                MeworiWidgetRouter.launchPendingIntent(appContext, clickDestination, clickRequestCode),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
