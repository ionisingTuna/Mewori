package com.mewori.app.core.util

import android.content.Context
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.AppIconVariant
import com.mewori.app.data.local.datastore.CalendarSystem
import com.mewori.app.data.local.datastore.PaperToneMode
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.datastore.UserPreferences

data class CachedThemePrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.SAKURA,
    val paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
    val appLockEnabled: Boolean = false,
    val showCornerCat: Boolean = true,
    val appIconShowCat: Boolean = true,
    val cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
) {
    val resolvedAppIconVariant: AppIconVariant
        get() = AppIconVariant.resolve(colorTheme, appIconShowCat)
}

object ThemePrefsCache {

    private const val PREFS_NAME = "mewori_theme_cache"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_PAPER_TONE_MODE = "paper_tone_mode"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_ALARM_SNOOZE_MINUTES = "alarm_snooze_minutes"
    private const val KEY_SHOW_CORNER_CAT = "show_corner_cat"
    private const val KEY_CORNER_CAT_STICKER_ID = "corner_cat_sticker_id"
    private const val KEY_APP_ICON_SHOW_CAT = "app_icon_show_cat"
    private const val KEY_CALENDAR_SYSTEM = "calendar_system"
    private const val KEY_USE_24_HOUR_TIME = "use_24_hour_time"

    fun read(context: Context): CachedThemePrefs {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = sp.getString(KEY_THEME_MODE, null)?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val palette = AppColorTheme.fromName(sp.getString(KEY_COLOR_THEME, null))
            ?: AppColorTheme.SAKURA
        val paperTone = PaperToneMode.fromName(sp.getString(KEY_PAPER_TONE_MODE, null))
        val appLockEnabled = sp.getBoolean(KEY_APP_LOCK_ENABLED, false)
        val showCornerCat = sp.getBoolean(KEY_SHOW_CORNER_CAT, true)
        val appIconShowCat = sp.getBoolean(KEY_APP_ICON_SHOW_CAT, true)
        val cornerCatStickerId = sp.getString(KEY_CORNER_CAT_STICKER_ID, null)?.takeIf { it.isNotBlank() }
            ?: UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID
        return CachedThemePrefs(
            themeMode = mode,
            colorTheme = palette,
            paperToneMode = paperTone,
            appLockEnabled = appLockEnabled,
            showCornerCat = showCornerCat,
            appIconShowCat = appIconShowCat,
            cornerCatStickerId = cornerCatStickerId,
        )
    }

    fun saveThemeMode(context: Context, mode: ThemeMode) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .apply()
    }

    fun saveColorTheme(context: Context, colorTheme: AppColorTheme) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COLOR_THEME, colorTheme.name)
            .apply()
    }

    fun savePaperToneMode(context: Context, paperToneMode: PaperToneMode) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PAPER_TONE_MODE, paperToneMode.name)
            .apply()
    }

    fun saveAppLockEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APP_LOCK_ENABLED, enabled)
            .apply()
    }

    fun saveShowCornerCat(context: Context, show: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_CORNER_CAT, show)
            .apply()
    }

    fun saveCornerCatStickerId(context: Context, stickerId: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CORNER_CAT_STICKER_ID, stickerId)
            .apply()
    }

    fun saveAppIconShowCat(context: Context, showCat: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_APP_ICON_SHOW_CAT, showCat)
            .apply()
    }

    fun readSnoozeMinutes(context: Context): Int {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_ALARM_SNOOZE_MINUTES, UserPreferences.DEFAULT_SNOOZE_MINUTES)
        return if (raw in UserPreferences.ALLOWED_SNOOZE_MINUTES) {
            raw
        } else {
            UserPreferences.DEFAULT_SNOOZE_MINUTES
        }
    }

    fun saveSnoozeMinutes(context: Context, minutes: Int) {
        val sanitized = if (minutes in UserPreferences.ALLOWED_SNOOZE_MINUTES) {
            minutes
        } else {
            UserPreferences.DEFAULT_SNOOZE_MINUTES
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_ALARM_SNOOZE_MINUTES, sanitized)
            .apply()
    }

    fun readCalendarSystem(context: Context): CalendarSystem {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CALENDAR_SYSTEM, null)
        return CalendarSystem.fromName(raw)
    }

    fun saveCalendarSystem(context: Context, calendarSystem: CalendarSystem) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CALENDAR_SYSTEM, calendarSystem.name)
            .apply()
    }

    fun readUse24HourTime(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_USE_24_HOUR_TIME, true)
    }

    fun saveUse24HourTime(context: Context, use24Hour: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_USE_24_HOUR_TIME, use24Hour)
            .apply()
    }

    fun saveIfChanged(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
        showCornerCat: Boolean = true,
        appIconShowCat: Boolean = true,
        cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
    ) {
        val current = read(context)
        if (current.themeMode == mode &&
            current.colorTheme == colorTheme &&
            current.paperToneMode == paperToneMode &&
            current.appLockEnabled == appLockEnabled &&
            current.showCornerCat == showCornerCat &&
            current.appIconShowCat == appIconShowCat &&
            current.cornerCatStickerId == cornerCatStickerId
        ) {
            return
        }
        save(context, mode, colorTheme, paperToneMode, appLockEnabled, showCornerCat, appIconShowCat, cornerCatStickerId)
    }

    fun save(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
        showCornerCat: Boolean = true,
        appIconShowCat: Boolean = true,
        cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .putString(KEY_COLOR_THEME, colorTheme.name)
            .putString(KEY_PAPER_TONE_MODE, paperToneMode.name)
            .putBoolean(KEY_APP_LOCK_ENABLED, appLockEnabled)
            .putBoolean(KEY_SHOW_CORNER_CAT, showCornerCat)
            .putBoolean(KEY_APP_ICON_SHOW_CAT, appIconShowCat)
            .putString(KEY_CORNER_CAT_STICKER_ID, cornerCatStickerId)
            .apply()
    }

    fun saveSync(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
        alarmSnoozeMinutes: Int = UserPreferences.DEFAULT_SNOOZE_MINUTES,
        showCornerCat: Boolean = true,
        appIconShowCat: Boolean = true,
        cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
        calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
        use24HourTime: Boolean = true,
    ) {
        val sanitizedSnooze = if (alarmSnoozeMinutes in UserPreferences.ALLOWED_SNOOZE_MINUTES) {
            alarmSnoozeMinutes
        } else {
            UserPreferences.DEFAULT_SNOOZE_MINUTES
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .putString(KEY_COLOR_THEME, colorTheme.name)
            .putString(KEY_PAPER_TONE_MODE, paperToneMode.name)
            .putBoolean(KEY_APP_LOCK_ENABLED, appLockEnabled)
            .putInt(KEY_ALARM_SNOOZE_MINUTES, sanitizedSnooze)
            .putBoolean(KEY_SHOW_CORNER_CAT, showCornerCat)
            .putBoolean(KEY_APP_ICON_SHOW_CAT, appIconShowCat)
            .putString(KEY_CORNER_CAT_STICKER_ID, cornerCatStickerId)
            .putString(KEY_CALENDAR_SYSTEM, calendarSystem.name)
            .putBoolean(KEY_USE_24_HOUR_TIME, use24HourTime)
            .commit()
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }

    fun clearSync(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }
}
