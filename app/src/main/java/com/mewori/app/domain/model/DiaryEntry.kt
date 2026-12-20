package com.mewori.app.domain.model

data class DiaryEntry(
    val epochDay: Long,
    val title: String = "",
    val content: String = "",
    val mood: DailyMood? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val isBlank: Boolean
        get() = title.isBlank() && content.isBlank() && mood == null
}

data class DiaryExtraPage(
    val id: Long = 0L,
    val epochDay: Long,
    val pageIndex: Int,
    val content: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)
