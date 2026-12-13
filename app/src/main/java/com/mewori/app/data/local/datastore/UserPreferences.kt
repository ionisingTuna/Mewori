package com.mewori.app.data.local.datastore

import androidx.annotation.StringRes
import com.mewori.app.R
import com.mewori.app.data.local.db.entity.DailyPageEntity

enum class PageTurnStyle {
    HORIZONTAL_FLIP,
    VERTICAL_SCROLL,
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

enum class PaperToneMode {
    CLASSIC_NOTEBOOK,
    THEME_MATCHED;

    companion object {
        fun fromName(raw: String?): PaperToneMode {
            if (raw.isNullOrBlank()) return CLASSIC_NOTEBOOK
            return entries.firstOrNull { it.name == raw } ?: CLASSIC_NOTEBOOK
        }
    }
}

enum class DiaryPaperStyle {
    LINED,
    DOTTED,
    PLAIN;

    companion object {
        fun fromName(raw: String?): DiaryPaperStyle {
            if (raw.isNullOrBlank()) return LINED
            return entries.firstOrNull { it.name == raw } ?: LINED
        }
    }
}

enum class AppColorTheme(
    @StringRes val labelRes: Int,
    val previewColorArgb: Long,
) {
    WALLPAPER(R.string.palette_wallpaper, 0xFFD67A95L),
    SAKURA(R.string.palette_sakura, 0xFFD67A95L),
    CRIMSON(R.string.palette_crimson, 0xFFC94A5AL),
    CORAL(R.string.palette_coral, 0xFFD86F5CL),
    AMBER(R.string.palette_amber, 0xFFC58A2BL),
    SAGE(R.string.palette_sage, 0xFF4E8A72L),
    OCEAN(R.string.palette_ocean, 0xFF4A7FA8L),
    LAVENDER(R.string.palette_lavender, 0xFF7D63B5L);

    companion object {
        fun fromName(raw: String?): AppColorTheme? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.name == raw }
        }
    }
}

enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    TURKISH("tr"),
    ENGLISH("en"),
    GERMAN("de");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val primary = tag.trim().lowercase().substringBefore('-').substringBefore('_')
            return entries.firstOrNull { it.tag == primary } ?: SYSTEM
        }
    }
}

data class UserPreferences(
    val defaultTemplateId: String = DailyPageEntity.DEFAULT_TEMPLATE_ID,
    val defaultFontAssetName: String? = null,
    val weekStartsOnMonday: Boolean = true,
    val batteryGuideDismissed: Boolean = false,
    val pageTurnStyle: PageTurnStyle = PageTurnStyle.HORIZONTAL_FLIP,
    val pageTurnSoundEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorTheme: AppColorTheme = AppColorTheme.SAKURA,
    val paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
    val diaryPaperStyle: DiaryPaperStyle = DiaryPaperStyle.LINED,
    val dynamicColorEnabled: Boolean = false,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val showCornerCat: Boolean = true,
    val linkPreviewsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val cycleTrackingEnabled: Boolean = false,
    val lastPeriodStartEpochDay: Long? = null,
    val cycleLengthDays: Int = 28,
    val periodDurationDays: Int = 5,
    val cycleColorArgb: Long = DEFAULT_CYCLE_COLOR_ARGB,
    val fertileColorArgb: Long = DEFAULT_FERTILE_COLOR_ARGB,
    val recentStickerIds: List<String> = emptyList(),
    val alarmSnoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val lastBackupAtMillis: Long? = null,
) {
    companion object {
        const val DEFAULT_CYCLE_COLOR_ARGB: Long = 0xFFD63864L
        const val DEFAULT_FERTILE_COLOR_ARGB: Long = 0xFF7E57C2L
        const val DEFAULT_SNOOZE_MINUTES: Int = 5
        val ALLOWED_SNOOZE_MINUTES: List<Int> = listOf(5, 10, 15)
    }
}
