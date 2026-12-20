package com.mewori.app.domain.repository

import com.mewori.app.domain.model.TaskItem
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeTasksForDay(epochDay: Long): Flow<List<TaskItem>>
    fun observeUpcoming(
        fromEpochDay: Long,
        limit: Int = 200,
        includeCompleted: Boolean = true,
    ): Flow<List<Pair<TaskItem, Long>>>
    fun observeActiveTaskEpochDays(startEpochDay: Long, endEpochDay: Long): Flow<Set<Long>>
    suspend fun getTaskById(taskId: Long): TaskItem?
    suspend fun getAllActiveAlarmTasks(): List<TaskItem>
    suspend fun getCompletedEpochDaysFrom(taskId: Long, fromEpochDay: Long): Set<Long>
    suspend fun getCompletedEpochDaysMapFrom(fromEpochDay: Long): Map<Long, Set<Long>>
    suspend fun saveTask(task: TaskItem): Long
    suspend fun setTaskCompleted(taskId: Long, completed: Boolean)
    suspend fun setTaskCompletedForDay(taskId: Long, epochDay: Long, completed: Boolean)
    suspend fun updateTaskSortOrders(orderedTaskIds: List<Long>)
    suspend fun moveTaskToDay(taskId: Long, targetEpochDay: Long): TaskItem?
    suspend fun deleteUnusedSoundFileIfOrphaned(soundUri: String?)
    suspend fun deleteTask(taskId: Long)
    suspend fun deleteRepeatingTaskOccurrence(taskId: Long, epochDay: Long)
    suspend fun deleteRepeatingTaskFromDay(taskId: Long, fromEpochDay: Long)
}
