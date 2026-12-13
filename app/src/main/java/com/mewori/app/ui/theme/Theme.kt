package com.mewori.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mewori.app.data.local.datastore.AppColorTheme
import com.mewori.app.data.local.datastore.PaperToneMode

@Immutable
data class MeworiExtendedColors(
    val paperCream: Color,
    val paperSurface: Color,
    val paperElevated: Color,
    val paperLine: Color,
    val paperMarginPink: Color,
    val notebookPaper: Color,
    val notebookRule: Color,
    val notebookMargin: Color,
    val notebookBorder: Color,
    val sakuraPink: Color,
    val sakuraSoft: Color,
    val sakuraDeep: Color,
    val highlighterPink: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val catBlack: Color,
    val sparkleGold: Color,
    val softMint: Color,
    val softLavender: Color,
    val alarmCoral: Color,
    val templateSakuraPaper: Color,
    val templateLavenderPaper: Color,
    val templateLavenderMargin: Color,
)

val MeworiPalette = MeworiExtendedColors(
    paperCream = Color(0xFFFFF3E3),
    paperSurface = Color(0xFFFFF8EE),
    paperElevated = Color(0xFFFFFBF5),
    paperLine = Color(0xFFE7D6C4),
    paperMarginPink = Color(0xFFF0B4C2),
    notebookPaper = Color(0xFFFFF7EB),
    notebookRule = Color(0xFFE6D6C4),
    notebookMargin = Color(0xFFF0B4C2),
    notebookBorder = Color(0xFFE4D3BF),
    sakuraPink = Color(0xFFF4A8BC),
    sakuraSoft = Color(0xFFFDE2EA),
    sakuraDeep = Color(0xFFD67A95),
    highlighterPink = Color(0x88F9B8C9),
    inkPrimary = Color(0xFF3A2D2C),
    inkSecondary = Color(0xFF6E5855),
    inkMuted = Color(0xFFA28C88),
    catBlack = Color(0xFF1E1A1A),
    sparkleGold = Color(0xFFF4CE74),
    softMint = Color(0xFFCDE8DA),
    softLavender = Color(0xFFE4D9F2),
    alarmCoral = Color(0xFFE87E84),
    templateSakuraPaper = Color(0xFFFFF1F4),
    templateLavenderPaper = Color(0xFFF6F1FC),
    templateLavenderMargin = Color(0xFFCBB8EA),
)

val MeworiDarkPalette = MeworiExtendedColors(
    paperCream = Color(0xFF1B1718),
    paperSurface = Color(0xFF251F21),
    paperElevated = Color(0xFF2F282A),
    paperLine = Color(0xFF3A3134),
    paperMarginPink = Color(0xFF7D4B5A),
    notebookPaper = Color(0xFF1F1B1A),
    notebookRule = Color(0xFF342E2C),
    notebookMargin = Color(0xFF7D4B5A),
    notebookBorder = Color(0xFF3B3234),
    sakuraPink = Color(0xFFE99CB2),
    sakuraSoft = Color(0xFF422A33),
    sakuraDeep = Color(0xFFF2A4BA),
    highlighterPink = Color(0x66E99CB2),
    inkPrimary = Color(0xFFF7ECE6),
    inkSecondary = Color(0xFFCBB7B0),
    inkMuted = Color(0xFF94807A),
    catBlack = Color(0xFF120F10),
    sparkleGold = Color(0xFFF2CC6F),
    softMint = Color(0xFF2B463C),
    softLavender = Color(0xFF382F47),
    alarmCoral = Color(0xFFF08A90),
    templateSakuraPaper = Color(0xFF22191C),
    templateLavenderPaper = Color(0xFF1D1A24),
    templateLavenderMargin = Color(0xFF5D4D78),
)

private val MeworiLightColorScheme = lightColorScheme(
    primary = MeworiPalette.sakuraDeep,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = MeworiPalette.sakuraSoft,
    onPrimaryContainer = MeworiPalette.inkPrimary,
    secondary = MeworiPalette.sakuraPink,
    onSecondary = MeworiPalette.inkPrimary,
    secondaryContainer = Color(0xFFF9E9DF),
    onSecondaryContainer = MeworiPalette.inkPrimary,
    tertiary = MeworiPalette.softLavender,
    onTertiary = MeworiPalette.inkPrimary,
    background = MeworiPalette.paperCream,
    onBackground = MeworiPalette.inkPrimary,
    surface = MeworiPalette.paperSurface,
    onSurface = MeworiPalette.inkPrimary,
    surfaceVariant = Color(0xFFF6E8D8),
    onSurfaceVariant = MeworiPalette.inkSecondary,
    surfaceDim = Color(0xFFF5E6D5),
    surfaceBright = MeworiPalette.paperElevated,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = MeworiPalette.paperElevated,
    surfaceContainer = MeworiPalette.paperSurface,
    surfaceContainerHigh = Color(0xFFFBEEDF),
    surfaceContainerHighest = Color(0xFFF6E6D4),
    outline = MeworiPalette.paperLine,
    outlineVariant = Color(0xFFEEE1D3),
    error = MeworiPalette.alarmCoral,
    onError = Color(0xFFFFFFFF),
)

private val MeworiDarkColorScheme = darkColorScheme(
    primary = MeworiDarkPalette.sakuraDeep,
    onPrimary = Color(0xFF26181C),
    primaryContainer = MeworiDarkPalette.sakuraSoft,
    onPrimaryContainer = MeworiDarkPalette.inkPrimary,
    secondary = MeworiDarkPalette.sakuraPink,
    onSecondary = Color(0xFF26181C),
    secondaryContainer = Color(0xFF33282B),
    onSecondaryContainer = MeworiDarkPalette.inkPrimary,
    tertiary = MeworiDarkPalette.softLavender,
    onTertiary = MeworiDarkPalette.inkPrimary,
    background = MeworiDarkPalette.paperCream,
    onBackground = MeworiDarkPalette.inkPrimary,
    surface = MeworiDarkPalette.paperSurface,
    onSurface = MeworiDarkPalette.inkPrimary,
    surfaceVariant = Color(0xFF2C2527),
    onSurfaceVariant = MeworiDarkPalette.inkSecondary,
    surfaceDim = Color(0xFF151213),
    surfaceBright = MeworiDarkPalette.paperElevated,
    surfaceContainerLowest = Color(0xFF120F10),
    surfaceContainerLow = Color(0xFF1E191B),
    surfaceContainer = MeworiDarkPalette.paperSurface,
    surfaceContainerHigh = MeworiDarkPalette.paperElevated,
    surfaceContainerHighest = Color(0xFF383032),
    outline = MeworiDarkPalette.paperLine,
    outlineVariant = Color(0xFF332B2E),
    error = MeworiDarkPalette.alarmCoral,
    onError = Color(0xFF26181C),
)

val MeworiTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

val MeworiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalMeworiColors = staticCompositionLocalOf { MeworiPalette }
val LocalMeworiIsDarkTheme = staticCompositionLocalOf { false }

object MeworiThemeTokens {
    val colors: MeworiExtendedColors
        @Composable
        get() = LocalMeworiColors.current

    val isDarkTheme: Boolean
        @Composable
        get() = LocalMeworiIsDarkTheme.current
}

private data class MaterialPaletteSeed(
    val primaryLight: Color,
    val primaryDark: Color,
    val secondaryLight: Color,
    val secondaryDark: Color,
    val tertiaryLight: Color,
    val tertiaryDark: Color,
)

private fun buildMaterialColorScheme(
    seed: MaterialPaletteSeed,
    darkTheme: Boolean,
    amoledBlack: Boolean = false,
): ColorScheme {
    return if (darkTheme) {
        val bg = if (amoledBlack) Color.Black else lerp(Color(0xFF161416), seed.primaryDark, 0.06f)
        val surf = if (amoledBlack) lerp(Color(0xFF0A090B), seed.primaryDark, 0.04f) else lerp(Color(0xFF211D20), seed.primaryDark, 0.08f)
        val surfVar = if (amoledBlack) lerp(Color(0xFF141215), seed.primaryDark, 0.06f) else lerp(Color(0xFF2B262A), seed.primaryDark, 0.10f)
        val outline = if (amoledBlack) lerp(Color(0xFF2B262A), seed.primaryDark, 0.16f) else lerp(Color(0xFF3E373B), seed.primaryDark, 0.14f)
        val outlineVar = if (amoledBlack) lerp(Color(0xFF221E21), seed.primaryDark, 0.12f) else lerp(Color(0xFF332D31), seed.primaryDark, 0.10f)
        val onSurf = Color(0xFFF5EFEA)
        val onSurfVar = Color(0xFFCBBDB8)
        darkColorScheme(
            primary = seed.primaryDark,
            onPrimary = Color(0xFF160E10),
            primaryContainer = lerp(if (amoledBlack) Color(0xFF140F12) else Color(0xFF241E22), seed.primaryDark, 0.28f),
            onPrimaryContainer = onSurf,
            secondary = seed.secondaryDark,
            onSecondary = Color(0xFF160E10),
            secondaryContainer = lerp(if (amoledBlack) Color(0xFF141013) else Color(0xFF252024), seed.secondaryDark, 0.24f),
            onSecondaryContainer = onSurf,
            tertiary = seed.tertiaryDark,
            onTertiary = Color(0xFF160E10),
            tertiaryContainer = lerp(if (amoledBlack) Color(0xFF141017) else Color(0xFF252028), seed.tertiaryDark, 0.24f),
            onTertiaryContainer = onSurf,
            background = bg,
            onBackground = onSurf,
            surface = surf,
            onSurface = onSurf,
            surfaceVariant = surfVar,
            onSurfaceVariant = onSurfVar,
            surfaceDim = bg,
            surfaceBright = if (amoledBlack) lerp(Color(0xFF1C191F), seed.primaryDark, 0.08f) else lerp(Color(0xFF363035), seed.primaryDark, 0.10f),
            surfaceContainerLowest = if (amoledBlack) Color.Black else lerp(Color(0xFF121012), seed.primaryDark, 0.04f),
            surfaceContainerLow = if (amoledBlack) lerp(Color(0xFF070608), seed.primaryDark, 0.03f) else lerp(Color(0xFF1C181B), seed.primaryDark, 0.06f),
            surfaceContainer = if (amoledBlack) lerp(Color(0xFF0C0B0E), seed.primaryDark, 0.05f) else surf,
            surfaceContainerHigh = if (amoledBlack) lerp(Color(0xFF131116), seed.primaryDark, 0.07f) else lerp(Color(0xFF292428), seed.primaryDark, 0.09f),
            surfaceContainerHighest = if (amoledBlack) lerp(Color(0xFF1B181E), seed.primaryDark, 0.09f) else lerp(Color(0xFF322C31), seed.primaryDark, 0.11f),
            outline = outline,
            outlineVariant = outlineVar,
            error = MeworiDarkPalette.alarmCoral,
            onError = Color(0xFF26181C),
        )
    } else {
        val bg = lerp(Color(0xFFFFFAF5), seed.primaryLight, 0.055f)
        val surf = lerp(Color(0xFFFFFDFE), seed.primaryLight, 0.03f)
        val surfVar = lerp(Color(0xFFF6EFEA), seed.primaryLight, 0.07f)
        val outline = lerp(Color(0xFFE4D8CE), seed.primaryLight, 0.12f)
        val outlineVar = lerp(Color(0xFFEDE2D9), seed.primaryLight, 0.08f)
        val onSurf = Color(0xFF2E2626)
        val onSurfVar = Color(0xFF665857)
        lightColorScheme(
            primary = seed.primaryLight,
            onPrimary = Color.White,
            primaryContainer = lerp(Color.White, seed.primaryLight, 0.18f),
            onPrimaryContainer = onSurf,
            secondary = seed.secondaryLight,
            onSecondary = onSurf,
            secondaryContainer = lerp(Color.White, seed.secondaryLight, 0.20f),
            onSecondaryContainer = onSurf,
            tertiary = seed.tertiaryLight,
            onTertiary = onSurf,
            tertiaryContainer = lerp(Color.White, seed.tertiaryLight, 0.22f),
            onTertiaryContainer = onSurf,
            background = bg,
            onBackground = onSurf,
            surface = surf,
            onSurface = onSurf,
            surfaceVariant = surfVar,
            onSurfaceVariant = onSurfVar,
            surfaceDim = lerp(Color(0xFFF1E7E0), seed.primaryLight, 0.06f),
            surfaceBright = lerp(Color.White, seed.primaryLight, 0.015f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = lerp(Color(0xFFFFFBF8), seed.primaryLight, 0.025f),
            surfaceContainer = surf,
            surfaceContainerHigh = lerp(Color(0xFFF9F1EC), seed.primaryLight, 0.055f),
            surfaceContainerHighest = surfVar,
            outline = outline,
            outlineVariant = outlineVar,
            error = MeworiPalette.alarmCoral,
            onError = Color.White,
        )
    }
}

private fun presetSeedFor(colorTheme: AppColorTheme): MaterialPaletteSeed? = when (colorTheme) {
    AppColorTheme.CRIMSON -> MaterialPaletteSeed(
        primaryLight = Color(0xFFC44354),
        primaryDark = Color(0xFFF28B99),
        secondaryLight = Color(0xFFE07A86),
        secondaryDark = Color(0xFFE8A0AA),
        tertiaryLight = Color(0xFFD98B6C),
        tertiaryDark = Color(0xFFEFB198),
    )
    AppColorTheme.CORAL -> MaterialPaletteSeed(
        primaryLight = Color(0xFFD46854),
        primaryDark = Color(0xFFF59F8E),
        secondaryLight = Color(0xFFE89B82),
        secondaryDark = Color(0xFFF0B7A4),
        tertiaryLight = Color(0xFFD9A86C),
        tertiaryDark = Color(0xFFEEC592),
    )
    AppColorTheme.AMBER -> MaterialPaletteSeed(
        primaryLight = Color(0xFFBA7F24),
        primaryDark = Color(0xFFF0C06B),
        secondaryLight = Color(0xFFD9A95B),
        secondaryDark = Color(0xFFE8C688),
        tertiaryLight = Color(0xFF7CA37D),
        tertiaryDark = Color(0xFFA6C9A7),
    )
    AppColorTheme.SAGE -> MaterialPaletteSeed(
        primaryLight = Color(0xFF4B876F),
        primaryDark = Color(0xFF8CD0B4),
        secondaryLight = Color(0xFF7AB099),
        secondaryDark = Color(0xFFA3D2BE),
        tertiaryLight = Color(0xFF6B92B3),
        tertiaryDark = Color(0xFF9EC2E0),
    )
    AppColorTheme.OCEAN -> MaterialPaletteSeed(
        primaryLight = Color(0xFF457BA6),
        primaryDark = Color(0xFF8CC2EC),
        secondaryLight = Color(0xFF78A7CC),
        secondaryDark = Color(0xFFA4CBE8),
        tertiaryLight = Color(0xFF8C7BB8),
        tertiaryDark = Color(0xFFBEB0E6),
    )
    AppColorTheme.LAVENDER -> MaterialPaletteSeed(
        primaryLight = Color(0xFF7A61B3),
        primaryDark = Color(0xFFC4B0F5),
        secondaryLight = Color(0xFFA38ED4),
        secondaryDark = Color(0xFFD0C2F2),
        tertiaryLight = Color(0xFFD17FA4),
        tertiaryDark = Color(0xFFEDA6C5),
    )
    AppColorTheme.SAKURA,
    AppColorTheme.WALLPAPER,
    -> null
}

private fun ColorScheme.toMeworiExtendedColors(
    darkTheme: Boolean,
    amoledBlack: Boolean = false,
    paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
): MeworiExtendedColors {
    val base = if (darkTheme) MeworiDarkPalette else MeworiPalette
    val bg = if (darkTheme && amoledBlack) Color.Black else background
    val surf = if (darkTheme && amoledBlack) lerp(Color(0xFF0B0A0C), primary, 0.04f) else surface
    val elevated = when {
        darkTheme && amoledBlack -> lerp(Color(0xFF151316), primary, 0.06f)
        darkTheme -> lerp(surf, onSurface, 0.06f)
        else -> lerp(surf, Color.White, 0.45f)
    }
    val line = if (darkTheme && amoledBlack) lerp(Color(0xFF242024), primary, 0.14f) else outlineVariant
    val classicMode = paperToneMode == PaperToneMode.CLASSIC_NOTEBOOK
    val notebookPaper = when {
        classicMode && darkTheme && amoledBlack -> Color(0xFF0B0B0D)
        classicMode && darkTheme -> lerp(Color(0xFF1F1B1A), primary, 0.03f)
        classicMode -> lerp(Color(0xFFFFF7EB), primary, 0.025f)
        else -> bg
    }
    val notebookRule = when {
        classicMode && darkTheme && amoledBlack -> Color(0xFF1F2024)
        classicMode && darkTheme -> Color(0xFF342E2C)
        classicMode -> Color(0xFFE5D6C3)
        else -> line
    }
    val notebookMargin = lerp(primary, notebookPaper, if (darkTheme) 0.45f else 0.42f)
    val notebookBorder = when {
        classicMode && darkTheme && amoledBlack -> lerp(Color(0xFF232227), primary, 0.14f)
        classicMode && darkTheme -> lerp(Color(0xFF393232), primary, 0.12f)
        classicMode -> lerp(Color(0xFFE3D4C0), primary, 0.14f)
        else -> outline
    }
    return base.copy(
        paperCream = bg,
        paperSurface = surf,
        paperElevated = elevated,
        paperLine = line,
        paperMarginPink = lerp(primary, bg, 0.42f),
        notebookPaper = notebookPaper,
        notebookRule = notebookRule,
        notebookMargin = notebookMargin,
        notebookBorder = notebookBorder,
        sakuraPink = secondary,
        sakuraSoft = primaryContainer,
        sakuraDeep = primary,
        highlighterPink = primary.copy(alpha = if (darkTheme) 0.36f else 0.44f),
        inkPrimary = onSurface,
        inkSecondary = onSurfaceVariant,
        inkMuted = onSurfaceVariant.copy(alpha = 0.72f),
        softLavender = tertiaryContainer,
        softMint = secondaryContainer,
        templateSakuraPaper = lerp(notebookPaper, primaryContainer, if (darkTheme && amoledBlack) 0.08f else if (darkTheme) 0.14f else 0.25f),
        templateLavenderPaper = lerp(notebookPaper, tertiaryContainer, if (darkTheme && amoledBlack) 0.08f else if (darkTheme) 0.14f else 0.25f),
        templateLavenderMargin = lerp(tertiary, notebookPaper, 0.35f),
    )
}

@Composable
fun MeworiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledBlack: Boolean = false,
    colorTheme: AppColorTheme = AppColorTheme.SAKURA,
    paperToneMode: PaperToneMode = PaperToneMode.CLASSIC_NOTEBOOK,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useAmoled = darkTheme && amoledBlack
    val useDynamicWallpaper = colorTheme == AppColorTheme.WALLPAPER &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val presetSeed = presetSeedFor(colorTheme)

    val rawColorScheme = when {
        useDynamicWallpaper && darkTheme -> dynamicDarkColorScheme(context)
        useDynamicWallpaper && !darkTheme -> dynamicLightColorScheme(context)
        presetSeed != null -> buildMaterialColorScheme(presetSeed, darkTheme, useAmoled)
        darkTheme -> MeworiDarkColorScheme
        else -> MeworiLightColorScheme
    }
    val colorScheme = if (useAmoled) {
        rawColorScheme.copy(
            background = Color.Black,
            surface = lerp(Color(0xFF0B0A0C), rawColorScheme.primary, 0.04f),
            surfaceVariant = lerp(Color(0xFF151316), rawColorScheme.primary, 0.06f),
            surfaceDim = Color.Black,
            surfaceBright = lerp(Color(0xFF1C191F), rawColorScheme.primary, 0.08f),
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = lerp(Color(0xFF070608), rawColorScheme.primary, 0.03f),
            surfaceContainer = lerp(Color(0xFF0C0B0E), rawColorScheme.primary, 0.05f),
            surfaceContainerHigh = lerp(Color(0xFF131116), rawColorScheme.primary, 0.07f),
            surfaceContainerHighest = lerp(Color(0xFF1B181E), rawColorScheme.primary, 0.09f),
            outline = lerp(Color(0xFF2D272C), rawColorScheme.primary, 0.16f),
            outlineVariant = lerp(Color(0xFF221E22), rawColorScheme.primary, 0.12f),
        )
    } else {
        rawColorScheme
    }
    val extendedColors = when {
        useDynamicWallpaper || presetSeed != null || useAmoled || paperToneMode == PaperToneMode.THEME_MATCHED ->
            colorScheme.toMeworiExtendedColors(darkTheme, useAmoled, paperToneMode)
        darkTheme -> MeworiDarkPalette
        else -> MeworiPalette
    }

    CompositionLocalProvider(
        LocalMeworiColors provides extendedColors,
        LocalMeworiIsDarkTheme provides darkTheme,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MeworiTypography,
            shapes = MeworiShapes,
            content = content,
        )
    }
}
