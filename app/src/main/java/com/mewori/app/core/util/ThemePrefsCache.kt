package com.mewori.app.core.util

import android.content.Context
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.PaperToneMode
import com.mewori.app.data.local.datastore.ThemeMode
import com.mewori.app.data.local.datastore.UserPreferences

data class CachedThemePrefs(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.SAKURA,
    val paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
    val appLockEnabled: Boolean = false,
)

object ThemePrefsCache {

    private const val PREFS_NAME = "mewori_theme_cache"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_COLOR_THEME = "color_theme"
    private const val KEY_PAPER_TONE_MODE = "paper_tone_mode"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_ALARM_SNOOZE_MINUTES = "alarm_snooze_minutes"

    fun read(context: Context): CachedThemePrefs {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mode = sp.getString(KEY_THEME_MODE, null)?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        val palette = AppColorTheme.fromName(sp.getString(KEY_COLOR_THEME, null))
            ?: AppColorTheme.SAKURA
        val paperTone = PaperToneMode.fromName(sp.getString(KEY_PAPER_TONE_MODE, null))
        val appLockEnabled = sp.getBoolean(KEY_APP_LOCK_ENABLED, false)
        return CachedThemePrefs(
            themeMode = mode,
            colorTheme = palette,
            paperToneMode = paperTone,
            appLockEnabled = appLockEnabled,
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

    fun saveIfChanged(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
    ) {
        val current = read(context)
        if (current.themeMode == mode &&
            current.colorTheme == colorTheme &&
            current.paperToneMode == paperToneMode &&
            current.appLockEnabled == appLockEnabled
        ) {
            return
        }
        save(context, mode, colorTheme, paperToneMode, appLockEnabled)
    }

    fun save(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .putString(KEY_COLOR_THEME, colorTheme.name)
            .putString(KEY_PAPER_TONE_MODE, paperToneMode.name)
            .putBoolean(KEY_APP_LOCK_ENABLED, appLockEnabled)
            .apply()
    }

    fun saveSync(
        context: Context,
        mode: ThemeMode,
        colorTheme: AppColorTheme,
        paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
        appLockEnabled: Boolean = false,
        alarmSnoozeMinutes: Int = UserPreferences.DEFAULT_SNOOZE_MINUTES,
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
