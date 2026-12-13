package com.mewori.app.core.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

object AppLocaleManager {

    private const val PREFS_NAME = "mewori_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "app_language_tag"

    fun readLanguageTag(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, null)
            ?.takeIf { it.isNotBlank() }
    }

    fun saveLanguageTag(context: Context, tag: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (tag.isNullOrBlank()) {
            editor.remove(KEY_LANGUAGE_TAG)
        } else {
            editor.putString(KEY_LANGUAGE_TAG, tag)
        }
        editor.apply()
    }

    fun saveLanguageTagSync(context: Context, tag: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (tag.isNullOrBlank()) {
            editor.remove(KEY_LANGUAGE_TAG)
        } else {
            editor.putString(KEY_LANGUAGE_TAG, tag)
        }
        editor.commit()
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val tag = readLanguageTag(base)
        val locale = if (tag.isNullOrBlank()) {
            Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun applyLanguage(context: Context, tag: String?) {
        val previous = readLanguageTag(context)
        saveLanguageTag(context, tag)

        val targetLocale = if (tag.isNullOrBlank()) {
            Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
        Locale.setDefault(targetLocale)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val newList = if (tag.isNullOrBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
            localeManager?.applicationLocales = newList
        } else if (previous != tag) {
            context.findActivity()?.recreate()
        }
    }

    fun syncRestoredLanguage(context: Context, tag: String?) {
        saveLanguageTagSync(context, tag)

        val targetLocale = if (tag.isNullOrBlank()) {
            Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
        Locale.setDefault(targetLocale)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val newList = if (tag.isNullOrBlank()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(tag)
            }
            localeManager?.applicationLocales = newList
        }
    }

    fun currentEffectiveLanguageTag(context: Context): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val appLocales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            return if (appLocales != null && !appLocales.isEmpty) {
                appLocales[0]?.toLanguageTag()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }
        return readLanguageTag(context)
    }

    fun wrapForWidgets(base: Context): Context {
        val locale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val appLocales = base.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (appLocales != null && !appLocales.isEmpty) {
                appLocales[0]
            } else {
                Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
            }
        } else {
            val tag = readLanguageTag(base)
            if (!tag.isNullOrBlank()) {
                Locale.forLanguageTag(tag)
            } else {
                Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()
            }
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun resolveWidgetLocale(localizedContext: Context): Locale {
        return localizedContext.resources.configuration.locales[0] ?: Locale.getDefault()
    }

    private fun Context.findActivity(): Activity? {
        var current: Context? = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
