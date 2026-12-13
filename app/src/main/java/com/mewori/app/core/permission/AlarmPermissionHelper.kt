package com.mewori.app.core.permission

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class AlarmPermissionStatus(
    val hasNotificationPermission: Boolean,
    val canScheduleExactAlarms: Boolean,
    val canUseFullScreenIntent: Boolean,
) {
    val allGranted: Boolean
        get() = hasNotificationPermission && canScheduleExactAlarms && canUseFullScreenIntent
}

object AlarmPermissionHelper {

    fun checkStatus(context: Context): AlarmPermissionStatus {
        val runtimeGranted = hasRuntimeNotificationPermission(context)
        val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val hasNotifications = runtimeGranted && notificationsEnabled

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }

        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val canFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager?.canUseFullScreenIntent() == true
        } else {
            true
        }

        return AlarmPermissionStatus(
            hasNotificationPermission = hasNotifications,
            canScheduleExactAlarms = canExact,
            canUseFullScreenIntent = canFullScreen,
        )
    }

    fun hasRuntimeNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun shouldShowNotificationRationale(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val activity = context.findActivity() ?: return false
        return ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun exactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsSettingsIntent(context)
        }
    }

    fun fullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            appDetailsSettingsIntent(context)
        }
    }

    fun appNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }

    fun appDetailsSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        return launchSettingsWithFallback(context, exactAlarmSettingsIntent(context))
    }

    fun openFullScreenIntentSettings(context: Context): Boolean {
        return launchSettingsWithFallback(context, fullScreenIntentSettingsIntent(context))
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        return launchSettingsWithFallback(context, appNotificationSettingsIntent(context))
    }

    fun openAppDetailsSettings(context: Context): Boolean {
        return runCatching {
            context.startActivity(prepareIntent(context, appDetailsSettingsIntent(context)))
            true
        }.getOrDefault(false)
    }

    private fun launchSettingsWithFallback(context: Context, primary: Intent): Boolean {
        val launched = runCatching {
            context.startActivity(prepareIntent(context, primary))
            true
        }.getOrDefault(false)
        if (launched) return true
        if (primary.action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) return false
        return runCatching {
            context.startActivity(prepareIntent(context, appDetailsSettingsIntent(context)))
            true
        }.getOrDefault(false)
    }

    private fun prepareIntent(context: Context, intent: Intent): Intent = intent.apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
