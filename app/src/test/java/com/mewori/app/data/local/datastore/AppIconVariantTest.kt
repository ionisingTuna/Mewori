package com.mewori.app.data.local.datastore

import android.content.pm.PackageManager
import com.mewori.app.core.util.AppIconManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconVariantTest {

    @Test
    fun `all 14 variants have unique namespace-prefixed alias class names`() {
        assertEquals(14, AppIconVariant.entries.size)
        val aliases = AppIconVariant.entries.map { it.aliasClassName }
        assertEquals(14, aliases.distinct().size)
        assertTrue(aliases.all { it.startsWith("com.mewori.app.") })
    }

    @Test
    fun `fromName returns default CAT_SAKURA on null blank or unknown`() {
        assertEquals(AppIconVariant.CAT_SAKURA, AppIconVariant.fromName(null))
        assertEquals(AppIconVariant.CAT_SAKURA, AppIconVariant.fromName(""))
        assertEquals(AppIconVariant.CAT_SAKURA, AppIconVariant.fromName("UNKNOWN_ICON"))
        assertEquals(AppIconVariant.NOCAT_OCEAN, AppIconVariant.fromName("NOCAT_OCEAN"))
    }

    @Test
    fun `resolve covers all 7 non-wallpaper palettes in both cat and minimal styles`() {
        val palettes = AppColorTheme.entries.filterNot { it == AppColorTheme.WALLPAPER }
        assertEquals(7, palettes.size)
        palettes.forEach { palette ->
            val withCat = AppIconVariant.resolve(palette, showCat = true)
            assertEquals(palette, withCat.colorTheme)
            assertTrue(withCat.showCat)

            val minimal = AppIconVariant.resolve(palette, showCat = false)
            assertEquals(palette, minimal.colorTheme)
            assertFalse(minimal.showCat)
        }
    }

    @Test
    fun `resolve falls back to sakura when colorTheme is WALLPAPER`() {
        assertEquals(AppIconVariant.CAT_SAKURA, AppIconVariant.resolve(AppColorTheme.WALLPAPER, showCat = true))
        assertEquals(AppIconVariant.NOCAT_SAKURA, AppIconVariant.resolve(AppColorTheme.WALLPAPER, showCat = false))
    }

    @Test
    fun `UserPreferences resolvedAppIconVariant follows colorTheme and appIconShowCat`() {
        val catOcean = UserPreferences(colorTheme = AppColorTheme.OCEAN, appIconShowCat = true)
        assertEquals(AppIconVariant.CAT_OCEAN, catOcean.resolvedAppIconVariant)

        val noCatSage = UserPreferences(colorTheme = AppColorTheme.SAGE, appIconShowCat = false)
        assertEquals(AppIconVariant.NOCAT_SAGE, noCatSage.resolvedAppIconVariant)

        val wallpaperNoCat = UserPreferences(colorTheme = AppColorTheme.WALLPAPER, appIconShowCat = false)
        assertEquals(AppIconVariant.NOCAT_SAKURA, wallpaperNoCat.resolvedAppIconVariant)
    }

    @Test
    fun `AppIconManager isEffectivelyEnabled resolves DEFAULT, ENABLED, and DISABLED accurately`() {
        assertTrue(AppIconManager.isEffectivelyEnabled(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, defaultEnabled = true))
        assertFalse(AppIconManager.isEffectivelyEnabled(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, defaultEnabled = false))
        assertTrue(AppIconManager.isEffectivelyEnabled(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, defaultEnabled = false))
        assertFalse(AppIconManager.isEffectivelyEnabled(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, defaultEnabled = true))
    }
}
