package com.mewori.app.data.local.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "task_exclusions",
    primaryKeys = ["task_id", "epoch_day"],
    indices = [Index(value = ["epoch_day"])],
)
data class TaskExclusionEntity(
    @ColumnInfo(name = "task_id")
    val taskId: Long,
    @ColumnInfo(name = "epoch_day")
    val epochDay: Long,
)
