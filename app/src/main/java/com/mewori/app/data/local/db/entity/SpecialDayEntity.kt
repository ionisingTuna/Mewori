package com.mewori.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "special_days",
    indices = [Index(value = ["epoch_day"])],
)
data class SpecialDayEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "epoch_day")
    val epochDay: Long,
    @ColumnInfo(name = "end_epoch_day")
    val endEpochDay: Long? = null,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "category")
    val category: String = CATEGORY_OTHER,
    @ColumnInfo(name = "repeat_rule")
    val repeatRule: String = REPEAT_NONE,
    @ColumnInfo(name = "repeat_days_mask")
    val repeatDaysMask: Int = 0,
    @ColumnInfo(name = "remind_me")
    val remindMe: Boolean = true,
    @ColumnInfo(name = "remind_days_before")
    val remindDaysBefore: Int = 3,
    @ColumnInfo(name = "remind_hour")
    val remindHour: Int = 9,
    @ColumnInfo(name = "remind_minute")
    val remindMinute: Int = 0,
    @ColumnInfo(name = "color_argb")
    val colorArgb: Long? = null,
    @ColumnInfo(name = "created_at_millis")
    val createdAtMillis: Long = System.currentTimeMillis(),
) {
    companion object {
        const val CATEGORY_BIRTHDAY = "BIRTHDAY"
        const val CATEGORY_VALENTINES = "VALENTINES"
        const val CATEGORY_ANNIVERSARY = "ANNIVERSARY"
        const val CATEGORY_MEETING = "MEETING"
        const val CATEGORY_EXAM = "EXAM"
        const val CATEGORY_OTHER = "OTHER"

        const val REPEAT_NONE = "NONE"
        const val REPEAT_MONTHLY = "MONTHLY"
        const val REPEAT_YEARLY = "YEARLY"
    }
}
