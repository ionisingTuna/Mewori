package com.mewori.app.data.local.datastore

import androidx.annotation.DrawableRes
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

enum class AppIconVariant(
    val colorTheme: AppColorTheme,
    val showCat: Boolean,
    val aliasClassName: String,
    @DrawableRes val foregroundRes: Int,
    @DrawableRes val mipmapRes: Int,
) {
    CAT_SAKURA(
        colorTheme = AppColorTheme.SAKURA,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatSakura",
        foregroundRes = R.drawable.ic_launcher_foreground,
        mipmapRes = R.mipmap.ic_launcher,
    ),
    CAT_CRIMSON(
        colorTheme = AppColorTheme.CRIMSON,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatCrimson",
        foregroundRes = R.drawable.ic_launcher_cat_crimson_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_crimson,
    ),
    CAT_CORAL(
        colorTheme = AppColorTheme.CORAL,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatCoral",
        foregroundRes = R.drawable.ic_launcher_cat_coral_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_coral,
    ),
    CAT_AMBER(
        colorTheme = AppColorTheme.AMBER,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatAmber",
        foregroundRes = R.drawable.ic_launcher_cat_amber_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_amber,
    ),
    CAT_SAGE(
        colorTheme = AppColorTheme.SAGE,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatSage",
        foregroundRes = R.drawable.ic_launcher_cat_sage_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_sage,
    ),
    CAT_OCEAN(
        colorTheme = AppColorTheme.OCEAN,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatOcean",
        foregroundRes = R.drawable.ic_launcher_cat_ocean_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_ocean,
    ),
    CAT_LAVENDER(
        colorTheme = AppColorTheme.LAVENDER,
        showCat = true,
        aliasClassName = "com.mewori.app.LauncherCatLavender",
        foregroundRes = R.drawable.ic_launcher_cat_lavender_foreground,
        mipmapRes = R.mipmap.ic_launcher_cat_lavender,
    ),
    NOCAT_SAKURA(
        colorTheme = AppColorTheme.SAKURA,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatSakura",
        foregroundRes = R.drawable.ic_launcher_nocat_sakura_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_sakura,
    ),
    NOCAT_CRIMSON(
        colorTheme = AppColorTheme.CRIMSON,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatCrimson",
        foregroundRes = R.drawable.ic_launcher_nocat_crimson_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_crimson,
    ),
    NOCAT_CORAL(
        colorTheme = AppColorTheme.CORAL,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatCoral",
        foregroundRes = R.drawable.ic_launcher_nocat_coral_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_coral,
    ),
    NOCAT_AMBER(
        colorTheme = AppColorTheme.AMBER,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatAmber",
        foregroundRes = R.drawable.ic_launcher_nocat_amber_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_amber,
    ),
    NOCAT_SAGE(
        colorTheme = AppColorTheme.SAGE,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatSage",
        foregroundRes = R.drawable.ic_launcher_nocat_sage_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_sage,
    ),
    NOCAT_OCEAN(
        colorTheme = AppColorTheme.OCEAN,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatOcean",
        foregroundRes = R.drawable.ic_launcher_nocat_ocean_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_ocean,
    ),
    NOCAT_LAVENDER(
        colorTheme = AppColorTheme.LAVENDER,
        showCat = false,
        aliasClassName = "com.mewori.app.LauncherNoCatLavender",
        foregroundRes = R.drawable.ic_launcher_nocat_lavender_foreground,
        mipmapRes = R.mipmap.ic_launcher_nocat_lavender,
    );

    companion object {
        fun fromName(raw: String?): AppIconVariant {
            if (raw.isNullOrBlank()) return CAT_SAKURA
            return entries.firstOrNull { it.name == raw } ?: CAT_SAKURA
        }

        fun resolve(colorTheme: AppColorTheme, showCat: Boolean): AppIconVariant {
            val targetPalette = if (colorTheme == AppColorTheme.WALLPAPER) {
                AppColorTheme.SAKURA
            } else {
                colorTheme
            }
            return entries.firstOrNull {
                it.colorTheme == targetPalette && it.showCat == showCat
            } ?: if (showCat) CAT_SAKURA else NOCAT_SAKURA
        }
    }
}

enum class CalendarSystem {
    GREGORIAN,
    SOLAR_HIJRI,
    LUNAR_HIJRI;

    companion object {
        fun fromName(raw: String?): CalendarSystem {
            if (raw.isNullOrBlank()) return GREGORIAN
            return entries.firstOrNull { it.name == raw } ?: GREGORIAN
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
    val calendarSystem: CalendarSystem = CalendarSystem.GREGORIAN,
    val use24HourTime: Boolean = true,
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
    val cornerCatStickerId: String = DEFAULT_CORNER_CAT_STICKER_ID,
    val appIconShowCat: Boolean = true,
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
    val defaultAlarmSoundUri: String? = null,
    val defaultAlarmSoundTitle: String? = null,
    val lastBackupAtMillis: Long? = null,
    val autoBackupFolderUri: String? = null,
    val autoBackupEnabled: Boolean = false,
    val autoBackupLastExportedAtMillis: Long? = null,
    val autoBackupLastSyncSignature: String? = null,
) {
    val resolvedAppIconVariant: AppIconVariant
        get() = AppIconVariant.resolve(colorTheme, appIconShowCat)

    companion object {
        const val DEFAULT_CORNER_CAT_STICKER_ID: String = "cat_sakura"
        const val DEFAULT_CYCLE_COLOR_ARGB: Long = 0xFFD63864L
        const val DEFAULT_FERTILE_COLOR_ARGB: Long = 0xFF7E57C2L
        const val DEFAULT_SNOOZE_MINUTES: Int = 5
        val ALLOWED_SNOOZE_MINUTES: List<Int> = listOf(5, 10, 15)
    }
}
