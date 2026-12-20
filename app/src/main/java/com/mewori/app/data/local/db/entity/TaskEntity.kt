package com.mewori.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tasks",
    indices = [Index(value = ["epoch_day"])],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "epoch_day")
    val epochDay: Long,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "notes")
    val notes: String = "",
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean = false,
    @ColumnInfo(name = "alarm_enabled")
    val alarmEnabled: Boolean = false,
    @ColumnInfo(name = "alarm_hour")
    val alarmHour: Int? = null,
    @ColumnInfo(name = "alarm_minute")
    val alarmMinute: Int? = null,
    @ColumnInfo(name = "sound_uri")
    val soundUri: String? = null,
    @ColumnInfo(name = "sound_title")
    val soundTitle: String? = null,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "color_argb")
    val colorArgb: Long? = null,
    @ColumnInfo(name = "repeat_rule")
    val repeatRule: String = "NONE",
    @ColumnInfo(name = "repeat_days_mask")
    val repeatDaysMask: Int = 0,
    @ColumnInfo(name = "repeat_end_epoch_day")
    val repeatEndEpochDay: Long? = null,
    @ColumnInfo(name = "item_type")
    val itemType: String = "TASK",
    @ColumnInfo(name = "is_checkable")
    val isCheckable: Boolean = true,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = System.currentTimeMillis(),
)
