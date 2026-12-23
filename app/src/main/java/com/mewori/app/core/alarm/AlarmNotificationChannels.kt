package com.mewori.app.core.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import androidx.core.app.NotificationCompat
import com.mewori.app.MainActivity
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager

object AlarmNotificationChannels {
    private const val LEGACY_ALARM_CHANNEL_ID = "mewori_alarm_channel"
    const val ALARM_CHANNEL_ID = "mewori_alarm_channel_v2"
    const val MISSED_ALARM_CHANNEL_ID = "mewori_missed_alarm_channel"
    private const val MISSED_NOTIFICATION_BASE_ID = 4600

    fun createAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.deleteNotificationChannel(LEGACY_ALARM_CHANNEL_ID) }

        val alarmAudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            context.getString(R.string.channel_alarms_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alarms_desc)
            setSound(null, alarmAudioAttributes)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        val missedChannel = NotificationChannel(
            MISSED_ALARM_CHANNEL_ID,
            context.getString(R.string.channel_missed_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.channel_missed_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(missedChannel)
    }

    fun postMissedAlarmNotification(
        context: Context,
        taskId: Long,
        title: String,
        notes: String,
    ) {
        createAll(context)
        val localizedContext = AppLocaleManager.wrapForWidgets(context)
        val safeTitle = title.ifBlank { localizedContext.getString(R.string.app_name) }
        val notificationId = MISSED_NOTIFICATION_BASE_ID + (kotlin.math.abs(taskId) % 500L).toInt()

        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, MISSED_ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notification)
            .setContentTitle(localizedContext.getString(R.string.alarm_missed_notification_title, safeTitle))
            .setContentText(notes.ifBlank { localizedContext.getString(R.string.alarm_missed_notification_text) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        runCatching {
            context.getSystemService(NotificationManager::class.java)?.notify(notificationId, notification)
        }
    }
}
