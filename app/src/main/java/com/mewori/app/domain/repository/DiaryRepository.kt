package com.mewori.app.domain.repository

import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.DiaryExtraPage
import com.mewori.app.domain.model.DiaryReference
import kotlinx.coroutines.flow.Flow

interface DiaryRepository {
    fun observeAllEntries(): Flow<List<DiaryEntry>>
    fun observeEntry(epochDay: Long): Flow<DiaryEntry?>
    fun observeExtraPages(epochDay: Long): Flow<List<DiaryExtraPage>>
    fun observeOutgoingReferences(epochDay: Long): Flow<List<DiaryReference>>
    fun observeIncomingReferences(epochDay: Long): Flow<List<DiaryReference>>
    suspend fun addReference(sourceEpochDay: Long, targetEpochDay: Long, note: String): Long
    suspend fun deleteReference(id: Long)
    suspend fun saveEntry(entry: DiaryEntry)
    suspend fun addExtraPage(epochDay: Long): Int
    suspend fun saveExtraPageContent(epochDay: Long, pageIndex: Int, content: String)
    suspend fun deleteExtraPage(epochDay: Long, pageIndex: Int)
    suspend fun deleteEntry(epochDay: Long)
}
