package com.mewori.app.domain.model

data class CycleLog(
    val id: Long = 0L,
    val startEpochDay: Long,
    val durationDays: Int,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)
