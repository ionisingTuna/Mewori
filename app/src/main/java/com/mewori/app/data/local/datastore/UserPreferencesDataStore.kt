package com.mewori.app.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mewori.app.core.util.BackupManager
import com.mewori.app.core.util.CycleCalculator
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.db.entity.DailyPageEntity
import com.mewori.app.domain.model.StickerCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val dataStore: DataStore<Preferences>,
) {
    private val prefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .onEach { raw ->
            if (BackupManager.isRestartPending) return@onEach
            val parsed = parsePreferences(raw)
            ThemePrefsCache.saveIfChanged(
                appContext,
                parsed.themeMode,
                parsed.colorTheme,
                parsed.paperToneMode,
                parsed.appLockEnabled,
                parsed.showCornerCat,
                parsed.appIconShowCat,
                parsed.cornerCatStickerId,
            )
            if (ThemePrefsCache.readSnoozeMinutes(appContext) != parsed.alarmSnoozeMinutes) {
                ThemePrefsCache.saveSnoozeMinutes(appContext, parsed.alarmSnoozeMinutes)
            }
            if (ThemePrefsCache.readCalendarSystem(appContext) != parsed.calendarSystem) {
                ThemePrefsCache.saveCalendarSystem(appContext, parsed.calendarSystem)
            }
            if (ThemePrefsCache.readUse24HourTime(appContext) != parsed.use24HourTime) {
                ThemePrefsCache.saveUse24HourTime(appContext, parsed.use24HourTime)
            }
        }
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> parsePreferences(prefs) }
        .shareIn(
            scope = prefsScope,
            started = SharingStarted.Eagerly,
            replay = 1,
        )

    private suspend fun safeEdit(transform: suspend (MutablePreferences) -> Unit) {
        if (BackupManager.isRestartPending) return
        dataStore.edit(transform)
    }

    suspend fun setDefaultTemplateId(templateId: String) {
        safeEdit { prefs -> prefs[Keys.DEFAULT_TEMPLATE_ID] = templateId }
    }

    suspend fun setDefaultFontAssetName(fontAssetName: String?) {
        safeEdit { prefs ->
            if (fontAssetName.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_FONT_ASSET_NAME)
            } else {
                prefs[Keys.DEFAULT_FONT_ASSET_NAME] = fontAssetName
            }
        }
    }

    suspend fun setWeekStartsOnMonday(startsOnMonday: Boolean) {
        safeEdit { prefs -> prefs[Keys.WEEK_STARTS_ON_MONDAY] = startsOnMonday }
    }

    suspend fun setCalendarSystem(calendarSystem: CalendarSystem) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveCalendarSystem(appContext, calendarSystem)
        safeEdit { prefs -> prefs[Keys.CALENDAR_SYSTEM] = calendarSystem.name }
    }

    suspend fun setUse24HourTime(use24Hour: Boolean) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveUse24HourTime(appContext, use24Hour)
        safeEdit { prefs -> prefs[Keys.USE_24_HOUR_TIME] = use24Hour }
    }

    suspend fun setBatteryGuideDismissed(dismissed: Boolean) {
        safeEdit { prefs -> prefs[Keys.BATTERY_GUIDE_DISMISSED] = dismissed }
    }

    suspend fun setPageTurnStyle(style: PageTurnStyle) {
        safeEdit { prefs -> prefs[Keys.PAGE_TURN_STYLE] = style.name }
    }

    suspend fun setPageTurnSoundEnabled(enabled: Boolean) {
        safeEdit { prefs -> prefs[Keys.PAGE_TURN_SOUND_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveThemeMode(appContext, mode)
        safeEdit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorTheme(colorTheme: AppColorTheme) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveColorTheme(appContext, colorTheme)
        safeEdit { prefs ->
            prefs[Keys.APP_COLOR_THEME] = colorTheme.name
            prefs[Keys.DYNAMIC_COLOR_ENABLED] = (colorTheme == AppColorTheme.WALLPAPER)
        }
    }

    suspend fun setPaperToneMode(paperToneMode: PaperToneMode) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.savePaperToneMode(appContext, paperToneMode)
        safeEdit { prefs -> prefs[Keys.PAPER_TONE_MODE] = paperToneMode.name }
    }

    suspend fun setDiaryPaperStyle(style: DiaryPaperStyle) {
        safeEdit { prefs -> prefs[Keys.DIARY_PAPER_STYLE] = style.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        setColorTheme(if (enabled) AppColorTheme.WALLPAPER else AppColorTheme.SAKURA)
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        safeEdit { prefs ->
            val tag = language.tag
            if (tag.isNullOrBlank()) {
                prefs.remove(Keys.APP_LANGUAGE)
            } else {
                prefs[Keys.APP_LANGUAGE] = tag
            }
        }
    }

    suspend fun setShowCornerCat(show: Boolean) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveShowCornerCat(appContext, show)
        safeEdit { prefs -> prefs[Keys.SHOW_CORNER_CAT] = show }
    }

    suspend fun setCornerCatStickerId(stickerId: String) {
        if (BackupManager.isRestartPending) return
        val canonical = StickerCatalog.findById(stickerId)?.id
            ?: UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID
        ThemePrefsCache.saveCornerCatStickerId(appContext, canonical)
        safeEdit { prefs -> prefs[Keys.CORNER_CAT_STICKER_ID] = canonical }
    }

    suspend fun setDefaultAlarmSound(uri: String?, title: String?) {
        safeEdit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.DEFAULT_ALARM_SOUND_URI)
                prefs.remove(Keys.DEFAULT_ALARM_SOUND_TITLE)
            } else {
                prefs[Keys.DEFAULT_ALARM_SOUND_URI] = uri
                if (title.isNullOrBlank()) {
                    prefs.remove(Keys.DEFAULT_ALARM_SOUND_TITLE)
                } else {
                    prefs[Keys.DEFAULT_ALARM_SOUND_TITLE] = title
                }
            }
        }
    }

    suspend fun setAppIconShowCat(showCat: Boolean) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveAppIconShowCat(appContext, showCat)
        safeEdit { prefs -> prefs[Keys.APP_ICON_SHOW_CAT] = showCat }
    }

    suspend fun setLinkPreviewsEnabled(enabled: Boolean) {
        safeEdit { prefs -> prefs[Keys.LINK_PREVIEWS_ENABLED] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        if (BackupManager.isRestartPending) return
        ThemePrefsCache.saveAppLockEnabled(appContext, enabled)
        safeEdit { prefs -> prefs[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun completeOnboarding(enableCycleTracking: Boolean) {
        safeEdit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.CYCLE_TRACKING_ENABLED] = enableCycleTracking
        }
    }

    suspend fun setCycleTrackingEnabled(enabled: Boolean) {
        safeEdit { prefs -> prefs[Keys.CYCLE_TRACKING_ENABLED] = enabled }
    }

    suspend fun setLastPeriodStartEpochDay(epochDay: Long?) {
        safeEdit { prefs ->
            if (epochDay == null) {
                prefs.remove(Keys.LAST_PERIOD_START_EPOCH_DAY)
            } else {
                prefs[Keys.LAST_PERIOD_START_EPOCH_DAY] = epochDay
            }
        }
    }

    suspend fun setCycleLengthDays(days: Int) {
        safeEdit { prefs -> prefs[Keys.CYCLE_LENGTH_DAYS] = CycleCalculator.clampCycleLengthDays(days) }
    }

    suspend fun setPeriodDurationDays(days: Int) {
        safeEdit { prefs -> prefs[Keys.PERIOD_DURATION_DAYS] = days.coerceIn(2, 10) }
    }

    suspend fun setCycleColorArgb(colorArgb: Long) {
        safeEdit { prefs -> prefs[Keys.CYCLE_COLOR_ARGB] = colorArgb }
    }

    suspend fun setFertileColorArgb(colorArgb: Long) {
        safeEdit { prefs -> prefs[Keys.FERTILE_COLOR_ARGB] = colorArgb }
    }

    suspend fun setAlarmSnoozeMinutes(minutes: Int) {
        if (BackupManager.isRestartPending) return
        val sanitized = sanitizeSnoozeMinutes(minutes)
        ThemePrefsCache.saveSnoozeMinutes(appContext, sanitized)
        safeEdit { prefs -> prefs[Keys.ALARM_SNOOZE_MINUTES] = sanitized }
    }

    suspend fun setLastBackupAtMillis(millis: Long?) {
        safeEdit { prefs ->
            if (millis == null) {
                prefs.remove(Keys.LAST_BACKUP_AT_MILLIS)
            } else {
                prefs[Keys.LAST_BACKUP_AT_MILLIS] = millis
            }
        }
    }

    suspend fun setAutoBackupFolderUri(uri: String?) {
        safeEdit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(Keys.AUTO_BACKUP_FOLDER_URI)
                prefs[Keys.AUTO_BACKUP_ENABLED] = false
                prefs.remove(Keys.AUTO_BACKUP_LAST_EXPORTED_AT_MILLIS)
                prefs.remove(Keys.AUTO_BACKUP_LAST_SYNC_SIGNATURE)
            } else {
                val changed = prefs[Keys.AUTO_BACKUP_FOLDER_URI] != uri
                prefs[Keys.AUTO_BACKUP_FOLDER_URI] = uri
                if (changed) {
                    prefs.remove(Keys.AUTO_BACKUP_LAST_EXPORTED_AT_MILLIS)
                    prefs.remove(Keys.AUTO_BACKUP_LAST_SYNC_SIGNATURE)
                }
            }
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        safeEdit { prefs -> prefs[Keys.AUTO_BACKUP_ENABLED] = enabled }
    }

    suspend fun recordAutoBackupSync(exportedAtMillis: Long?, signature: String?) {
        safeEdit { prefs ->
            if (exportedAtMillis != null) {
                prefs[Keys.AUTO_BACKUP_LAST_EXPORTED_AT_MILLIS] = exportedAtMillis
                prefs[Keys.LAST_BACKUP_AT_MILLIS] = exportedAtMillis
            }
            if (!signature.isNullOrBlank()) {
                prefs[Keys.AUTO_BACKUP_LAST_SYNC_SIGNATURE] = signature
            }
        }
    }

    suspend fun acknowledgeAutoImportSignature(signature: String) {
        safeEdit { prefs ->
            prefs[Keys.AUTO_BACKUP_LAST_SYNC_SIGNATURE] = signature
        }
    }

    suspend fun recordRecentSticker(stickerId: String) {
        safeEdit { prefs ->
            val current = parseRecentStickerIds(prefs[Keys.RECENT_STICKER_IDS])
            val updated = mergeRecentStickerIds(current, stickerId)
            if (updated.isEmpty()) {
                prefs.remove(Keys.RECENT_STICKER_IDS)
            } else {
                prefs[Keys.RECENT_STICKER_IDS] = updated.joinToString(",")
            }
        }
    }

    companion object {
        const val MAX_RECENT_STICKERS = 12

        internal fun sanitizeSnoozeMinutes(minutes: Int?): Int {
            return if (minutes != null && minutes in UserPreferences.ALLOWED_SNOOZE_MINUTES) {
                minutes
            } else {
                UserPreferences.DEFAULT_SNOOZE_MINUTES
            }
        }

        internal fun mergeRecentStickerIds(
            current: List<String>,
            stickerId: String,
            maxSize: Int = MAX_RECENT_STICKERS,
        ): List<String> {
            val trimmedInput = stickerId.trim()
            if (trimmedInput.isEmpty()) return current.take(maxSize.coerceAtLeast(0))
            val normalized = StickerCatalog.findById(trimmedInput)?.id ?: trimmedInput
            return buildList {
                add(normalized)
                current.forEach { existing ->
                    val trimmed = existing.trim()
                    if (trimmed.isNotEmpty()) {
                        val canonical = StickerCatalog.findById(trimmed)?.id ?: trimmed
                        if (canonical != normalized && canonical !in this) {
                            add(canonical)
                        }
                    }
                }
            }.take(maxSize.coerceAtLeast(0))
        }

        private fun parseRecentStickerIds(raw: String?): List<String> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { StickerCatalog.findById(it)?.id ?: it }
                .distinct()
                .take(MAX_RECENT_STICKERS)
        }

        private object Keys {
            val DEFAULT_TEMPLATE_ID = stringPreferencesKey("default_template_id")
            val DEFAULT_FONT_ASSET_NAME = stringPreferencesKey("default_font_asset_name")
            val WEEK_STARTS_ON_MONDAY = booleanPreferencesKey("week_starts_on_monday")
            val CALENDAR_SYSTEM = stringPreferencesKey("calendar_system")
            val USE_24_HOUR_TIME = booleanPreferencesKey("use_24_hour_time")
            val BATTERY_GUIDE_DISMISSED = booleanPreferencesKey("battery_guide_dismissed")
            val PAGE_TURN_STYLE = stringPreferencesKey("page_turn_style")
            val PAGE_TURN_SOUND_ENABLED = booleanPreferencesKey("page_turn_sound_enabled")
            val THEME_MODE = stringPreferencesKey("theme_mode")
            val APP_COLOR_THEME = stringPreferencesKey("app_color_theme")
            val PAPER_TONE_MODE = stringPreferencesKey("paper_tone_mode")
            val DIARY_PAPER_STYLE = stringPreferencesKey("diary_paper_style")
            val DYNAMIC_COLOR_ENABLED = booleanPreferencesKey("dynamic_color_enabled")
            val APP_LANGUAGE = stringPreferencesKey("app_language")
            val SHOW_CORNER_CAT = booleanPreferencesKey("show_corner_cat")
            val CORNER_CAT_STICKER_ID = stringPreferencesKey("corner_cat_sticker_id")
            val APP_ICON_SHOW_CAT = booleanPreferencesKey("app_icon_show_cat")
            val LINK_PREVIEWS_ENABLED = booleanPreferencesKey("link_previews_enabled")
            val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
            val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
            val CYCLE_TRACKING_ENABLED = booleanPreferencesKey("cycle_tracking_enabled")
            val LAST_PERIOD_START_EPOCH_DAY = longPreferencesKey("last_period_start_epoch_day")
            val CYCLE_LENGTH_DAYS = intPreferencesKey("cycle_length_days")
            val PERIOD_DURATION_DAYS = intPreferencesKey("period_duration_days")
            val CYCLE_COLOR_ARGB = longPreferencesKey("cycle_color_argb")
            val FERTILE_COLOR_ARGB = longPreferencesKey("fertile_color_argb")
            val RECENT_STICKER_IDS = stringPreferencesKey("recent_sticker_ids")
            val ALARM_SNOOZE_MINUTES = intPreferencesKey("alarm_snooze_minutes")
            val DEFAULT_ALARM_SOUND_URI = stringPreferencesKey("default_alarm_sound_uri")
            val DEFAULT_ALARM_SOUND_TITLE = stringPreferencesKey("default_alarm_sound_title")
            val LAST_BACKUP_AT_MILLIS = longPreferencesKey("last_backup_at_millis")
            val AUTO_BACKUP_FOLDER_URI = stringPreferencesKey("auto_backup_folder_uri")
            val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
            val AUTO_BACKUP_LAST_EXPORTED_AT_MILLIS = longPreferencesKey("auto_backup_last_exported_at_millis")
            val AUTO_BACKUP_LAST_SYNC_SIGNATURE = stringPreferencesKey("auto_backup_last_sync_signature")
        }

        fun parsePreferences(prefs: Preferences): UserPreferences {
            val style = prefs[Keys.PAGE_TURN_STYLE]?.let { raw ->
                runCatching { PageTurnStyle.valueOf(raw) }.getOrNull()
            } ?: PageTurnStyle.HORIZONTAL_FLIP

            val themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
                runCatching { ThemeMode.valueOf(raw) }.getOrNull()
            } ?: ThemeMode.SYSTEM

            val legacyDynamic = prefs[Keys.DYNAMIC_COLOR_ENABLED] ?: false
            val colorTheme = AppColorTheme.fromName(prefs[Keys.APP_COLOR_THEME])
                ?: if (legacyDynamic) AppColorTheme.WALLPAPER else AppColorTheme.SAKURA
            val paperToneMode = PaperToneMode.fromName(prefs[Keys.PAPER_TONE_MODE])
            val diaryPaperStyle = DiaryPaperStyle.fromName(prefs[Keys.DIARY_PAPER_STYLE])
            val appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false
            val appLanguage = AppLanguage.fromTag(prefs[Keys.APP_LANGUAGE])

            return UserPreferences(
                defaultTemplateId = prefs[Keys.DEFAULT_TEMPLATE_ID]
                    ?: DailyPageEntity.DEFAULT_TEMPLATE_ID,
                defaultFontAssetName = prefs[Keys.DEFAULT_FONT_ASSET_NAME],
                weekStartsOnMonday = prefs[Keys.WEEK_STARTS_ON_MONDAY] ?: true,
                calendarSystem = CalendarSystem.fromName(prefs[Keys.CALENDAR_SYSTEM]),
                use24HourTime = prefs[Keys.USE_24_HOUR_TIME] ?: true,
                batteryGuideDismissed = prefs[Keys.BATTERY_GUIDE_DISMISSED] ?: false,
                pageTurnStyle = style,
                pageTurnSoundEnabled = prefs[Keys.PAGE_TURN_SOUND_ENABLED] ?: true,
                themeMode = themeMode,
                colorTheme = colorTheme,
                paperToneMode = paperToneMode,
                diaryPaperStyle = diaryPaperStyle,
                dynamicColorEnabled = colorTheme == AppColorTheme.WALLPAPER,
                appLanguage = appLanguage,
                showCornerCat = prefs[Keys.SHOW_CORNER_CAT] ?: true,
                cornerCatStickerId = prefs[Keys.CORNER_CAT_STICKER_ID]?.takeIf { it.isNotBlank() }
                    ?: UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
                appIconShowCat = prefs[Keys.APP_ICON_SHOW_CAT] ?: true,
                linkPreviewsEnabled = prefs[Keys.LINK_PREVIEWS_ENABLED] ?: true,
                appLockEnabled = appLockEnabled,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                cycleTrackingEnabled = prefs[Keys.CYCLE_TRACKING_ENABLED] ?: false,
                lastPeriodStartEpochDay = prefs[Keys.LAST_PERIOD_START_EPOCH_DAY],
                cycleLengthDays = CycleCalculator.clampCycleLengthDays(prefs[Keys.CYCLE_LENGTH_DAYS] ?: 28),
                periodDurationDays = (prefs[Keys.PERIOD_DURATION_DAYS] ?: 5).coerceIn(2, 10),
                cycleColorArgb = prefs[Keys.CYCLE_COLOR_ARGB] ?: UserPreferences.DEFAULT_CYCLE_COLOR_ARGB,
                fertileColorArgb = prefs[Keys.FERTILE_COLOR_ARGB] ?: UserPreferences.DEFAULT_FERTILE_COLOR_ARGB,
                recentStickerIds = parseRecentStickerIds(prefs[Keys.RECENT_STICKER_IDS]),
                alarmSnoozeMinutes = sanitizeSnoozeMinutes(prefs[Keys.ALARM_SNOOZE_MINUTES]),
                defaultAlarmSoundUri = prefs[Keys.DEFAULT_ALARM_SOUND_URI]?.takeIf { it.isNotBlank() },
                defaultAlarmSoundTitle = prefs[Keys.DEFAULT_ALARM_SOUND_TITLE]?.takeIf { it.isNotBlank() },
                lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT_MILLIS],
                autoBackupFolderUri = prefs[Keys.AUTO_BACKUP_FOLDER_URI]?.takeIf { it.isNotBlank() },
                autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
                autoBackupLastExportedAtMillis = prefs[Keys.AUTO_BACKUP_LAST_EXPORTED_AT_MILLIS],
                autoBackupLastSyncSignature = prefs[Keys.AUTO_BACKUP_LAST_SYNC_SIGNATURE]?.takeIf { it.isNotBlank() },
            )
        }
    }
}
