package com.mewori.app.core.util

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import com.mewori.app.data.local.datastore.AppIconVariant

/**
 * Manages switching the active launcher activity-alias and synchronizing the Recents icon.
 */
object AppIconManager {

    @Volatile
    private var lastAppliedVariant: AppIconVariant? = null

    internal fun isEffectivelyEnabled(componentState: Int, defaultEnabled: Boolean): Boolean {
        return when (componentState) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> defaultEnabled
            else -> defaultEnabled
        }
    }

    /**
     * Enables the launcher alias matching [variant] first, then disables all other aliases
     * so the launcher never momentarily sees zero enabled entry points.
     */
    fun applyIcon(context: Context, variant: AppIconVariant) {
        if (lastAppliedVariant == variant) return
        runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val packageName = appContext.packageName

            val targetComponent = ComponentName(packageName, variant.aliasClassName)
            val targetState = pm.getComponentEnabledSetting(targetComponent)
            if (!isEffectivelyEnabled(targetState, defaultEnabled = (variant == AppIconVariant.CAT_SAKURA))) {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }

            AppIconVariant.entries.forEach { entry ->
                if (entry != variant) {
                    val component = ComponentName(packageName, entry.aliasClassName)
                    val currentState = pm.getComponentEnabledSetting(component)
                    if (isEffectivelyEnabled(currentState, defaultEnabled = (entry == AppIconVariant.CAT_SAKURA))) {
                        pm.setComponentEnabledSetting(
                            component,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }
            lastAppliedVariant = variant
        }
    }

    /**
     * Reads the currently enabled launcher alias from [PackageManager], defaulting to [AppIconVariant.CAT_SAKURA].
     */
    fun currentActiveVariant(context: Context): AppIconVariant {
        return runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val packageName = appContext.packageName

            AppIconVariant.entries.firstOrNull { entry ->
                val state = pm.getComponentEnabledSetting(ComponentName(packageName, entry.aliasClassName))
                isEffectivelyEnabled(state, defaultEnabled = (entry == AppIconVariant.CAT_SAKURA))
            } ?: AppIconVariant.CAT_SAKURA
        }.getOrDefault(AppIconVariant.CAT_SAKURA)
    }

    /**
     * Updates the Recents / Overview task icon for [activity] to match [variant].
     */
    @Suppress("DEPRECATION")
    fun applyTaskDescription(activity: Activity, variant: AppIconVariant) {
        runCatching {
            val taskDescription = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityManager.TaskDescription.Builder()
                    .setIcon(variant.mipmapRes)
                    .build()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ActivityManager.TaskDescription(null, variant.mipmapRes)
            } else {
                val bitmap = BitmapFactory.decodeResource(activity.resources, variant.foregroundRes)
                ActivityManager.TaskDescription(null, bitmap)
            }
            activity.setTaskDescription(taskDescription)
        }
    }
}
