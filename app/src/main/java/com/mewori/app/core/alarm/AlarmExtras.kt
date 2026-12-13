package com.mewori.app.core.alarm

object AlarmExtras {
    const val ACTION_ALARM_TRIGGER = "com.tempestian.mewori.action.ALARM_TRIGGER"
    const val ACTION_ALARM_DISMISS = "com.tempestian.mewori.action.ALARM_DISMISS"
    const val ACTION_ALARM_SNOOZE = "com.tempestian.mewori.action.ALARM_SNOOZE"
    const val ACTION_ALARM_STOPPED = "com.tempestian.mewori.action.ALARM_STOPPED"
    const val ACTION_ALARM_UPDATED = "com.tempestian.mewori.action.ALARM_UPDATED"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_TASK_TITLE = "extra_task_title"
    const val EXTRA_TASK_NOTES = "extra_task_notes"
    const val EXTRA_EPOCH_DAY = "extra_epoch_day"
    const val EXTRA_SOUND_URI = "extra_sound_uri"
    const val EXTRA_HISTORY_ID = "extra_history_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_REMINDER_OFFSET = "extra_reminder_offset"

    const val DEFAULT_SNOOZE_MINUTES = 5
}
