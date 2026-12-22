package com.mewori.app.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.widget.RemoteViews
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.domain.model.DailyMood
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.format.TextStyle

open class MeworiDiaryMoodWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        MeworiWidgetRouter.launchProviderUpdate(
            pendingResult = goAsync(),
            context = context,
            kind = MeworiWidgetRouter.WidgetKind.DIARY_MOOD,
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
            kind = MeworiWidgetRouter.WidgetKind.DIARY_MOOD,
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

    private data class WeeklyDiarySummary(
        val subtitle: String,
        val ctaLabel: String,
        val daySlots: List<Pair<String, String>>,
    )

    companion object {
        internal suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val localizedContext = AppLocaleManager.wrapForWidgets(context)
            val summary = loadWeeklyMoodSummary(context, localizedContext)
            appWidgetIds.forEach { widgetId ->
                updateWidgetView(context, localizedContext, appWidgetManager, widgetId, summary)
            }
        }

        private suspend fun loadWeeklyMoodSummary(
            appContext: Context,
            localizedContext: Context,
        ): WeeklyDiarySummary {
            val today = LocalDate.now()
            val startDate = today.minusDays(6)
            val locale = AppLocaleManager.resolveWidgetLocale(localizedContext)
            val days = (0L..6L).map { offset -> startDate.plusDays(offset) }

            return try {
                if (MeworiWidgetRouter.isAppLockedForWidgets(appContext)) {
                    val lockedSlots = days.map { date ->
                        date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) to "🔒"
                    }
                    return WeeklyDiarySummary(
                        subtitle = localizedContext.getString(R.string.widget_locked_desc),
                        ctaLabel = localizedContext.getString(R.string.widget_locked_open),
                        daySlots = lockedSlots,
                    )
                }
                val db = MeworiWidgetRouter.entryPoint(appContext).database()
                val diaryEntries = db.diaryEntryDao().getInRange(startDate.toEpochDay(), today.toEpochDay())
                val pageMoods = db.dailyPageDao().getMoodsInRange(startDate.toEpochDay(), today.toEpochDay())

                val moodByDay = mutableMapOf<Long, DailyMood>()
                pageMoods.forEach { tuple ->
                    DailyMood.fromId(tuple.mood)?.let { moodByDay[tuple.epochDay] = it }
                }
                diaryEntries.forEach { entry ->
                    DailyMood.fromId(entry.mood)?.let { moodByDay[entry.epochDay] = it }
                }

                val todayEntry = diaryEntries.firstOrNull { it.epochDay == today.toEpochDay() }
                val hasWrittenToday = todayEntry != null &&
                    (todayEntry.title.isNotBlank() || todayEntry.content.isNotBlank())

                val todayTitle = todayEntry?.title?.takeIf { it.isNotBlank() }
                val subtitle = when {
                    hasWrittenToday && todayTitle != null -> todayTitle
                    hasWrittenToday -> localizedContext.getString(R.string.widget_diary_written_today)
                    else -> localizedContext.getString(R.string.widget_diary_weekly_prompt)
                }
                val cta = if (hasWrittenToday) {
                    localizedContext.getString(R.string.widget_diary_open_today)
                } else {
                    localizedContext.getString(R.string.widget_diary_write_now)
                }

                val slots = days.map { date ->
                    val shortDay = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                    val emoji = moodByDay[date.toEpochDay()]?.emoji ?: "·"
                    shortDay to emoji
                }
                WeeklyDiarySummary(subtitle = subtitle, ctaLabel = cta, daySlots = slots)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                val slots = days.map { date ->
                    date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale) to "·"
                }
                WeeklyDiarySummary(
                    subtitle = localizedContext.getString(R.string.widget_diary_weekly_prompt),
                    ctaLabel = localizedContext.getString(R.string.widget_diary_write_now),
                    daySlots = slots,
                )
            }
        }

        private fun updateWidgetView(
            appContext: Context,
            localizedContext: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int,
            summary: WeeklyDiarySummary,
        ) {
            val views = RemoteViews(appContext.packageName, R.layout.widget_mewori_diary_mood)
            val palette = WidgetThemeHelper.resolve(appContext)
            WidgetThemeHelper.applyCardChrome(views, palette)
            WidgetThemeHelper.applyPill(views, R.id.widget_diary_cta_bg, R.id.widget_diary_cta, palette)
            WidgetThemeHelper.applyInnerCard(views, palette)
            views.setTextColor(R.id.widget_diary_header, palette.accent)
            views.setTextColor(R.id.widget_diary_subtitle, palette.inkSecondary)

            views.setTextViewText(R.id.widget_diary_header, localizedContext.getString(R.string.widget_diary_title))
            views.setTextViewText(R.id.widget_diary_subtitle, summary.subtitle)
            views.setTextViewText(R.id.widget_diary_cta, summary.ctaLabel)

            val dayIds = listOf(
                R.id.widget_mood_day_0 to R.id.widget_mood_emoji_0,
                R.id.widget_mood_day_1 to R.id.widget_mood_emoji_1,
                R.id.widget_mood_day_2 to R.id.widget_mood_emoji_2,
                R.id.widget_mood_day_3 to R.id.widget_mood_emoji_3,
                R.id.widget_mood_day_4 to R.id.widget_mood_emoji_4,
                R.id.widget_mood_day_5 to R.id.widget_mood_emoji_5,
                R.id.widget_mood_day_6 to R.id.widget_mood_emoji_6,
            )
            dayIds.forEachIndexed { idx, (dayId, emojiId) ->
                val slot = summary.daySlots.getOrNull(idx)
                if (slot != null) {
                    val color = if (idx == 6) palette.accent else palette.inkMuted
                    views.setTextColor(dayId, color)
                    views.setTextColor(emojiId, color)
                    views.setTextViewText(dayId, slot.first)
                    views.setTextViewText(emojiId, slot.second)
                }
            }

            views.setOnClickPendingIntent(
                R.id.widget_diary_root,
                MeworiWidgetRouter.launchPendingIntent(appContext, MeworiWidgetRouter.DEST_DIARY_TODAY, 102),
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
