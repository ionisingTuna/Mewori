package com.mewori.app.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.data.local.db.MeworiDatabase
import com.mewori.app.data.local.db.dao.TaskCompletionDao
import com.mewori.app.data.local.db.dao.TaskDao
import com.mewori.app.data.local.db.dao.TaskExclusionDao
import com.mewori.app.data.local.db.entity.TaskCompletionEntity
import com.mewori.app.data.local.db.entity.TaskEntity
import com.mewori.app.data.local.db.entity.TaskExclusionEntity
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.domain.repository.TaskRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val database: MeworiDatabase,
    private val taskDao: TaskDao,
    private val taskCompletionDao: TaskCompletionDao,
    private val taskExclusionDao: TaskExclusionDao,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : TaskRepository {

    override fun observeTasksForDay(epochDay: Long): Flow<List<TaskItem>> {
        val targetDate = LocalDate.ofEpochDay(epochDay)
        return combine(
            taskDao.observeForDay(epochDay),
            taskCompletionDao.observeCompletedTaskIdsForDay(epochDay),
            taskExclusionDao.observeExcludedTaskIdsForDay(epochDay),
        ) { entities, completedIds, excludedIds ->
            val completedSet = completedIds.toHashSet()
            val excludedSet = excludedIds.toHashSet()
            entities
                .map { entity ->
                    val excluded = if (excludedSet.contains(entity.id)) setOf(epochDay) else emptySet()
                    entity.toDomain(excluded)
                }
                .filter { it.occursOn(targetDate) }
                .map { item ->
                    if (item.isRepeating) {
                        item.copy(isCompleted = item.effectiveCheckable && completedSet.contains(item.id))
                    } else {
                        item.copy(isCompleted = item.effectiveCheckable && item.isCompleted)
                    }
                }
                .sortedWith(
                    compareBy<TaskItem>(
                        { if (it.effectiveCheckable && it.isCompleted) 1 else 0 },
                        { it.sortOrder },
                        { if (it.alarmHour == null) 1 else 0 },
                        { it.alarmHour ?: Int.MAX_VALUE },
                        { it.alarmMinute ?: Int.MAX_VALUE },
                        { it.createdAtMillis },
                    ),
                )
        }
    }

    override fun observeUpcoming(
        fromEpochDay: Long,
        limit: Int,
        includeCompleted: Boolean,
    ): Flow<List<Pair<TaskItem, Long>>> {
        val fromDate = LocalDate.ofEpochDay(fromEpochDay)
        return combine(
            taskDao.observeFromDayOrRepeating(fromEpochDay),
            taskCompletionDao.observeFromDay(fromEpochDay),
            taskExclusionDao.observeFromDay(fromEpochDay),
        ) { entities, completions, exclusions ->
            val completionKeys = completions.mapTo(HashSet()) { it.taskId to it.epochDay }
            val exclusionsByTask = exclusions.groupBy({ it.taskId }, { it.epochDay })
                .mapValues { (_, days) -> days.toSet() }
            resolveUpcomingTasks(
                tasks = entities.map { it.toDomain(exclusionsByTask[it.id].orEmpty()) },
                completionKeys = completionKeys,
                fromDate = fromDate,
                limit = limit,
                includeCompleted = includeCompleted,
            )
        }
    }

    override fun observeActiveTaskEpochDays(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<Set<Long>> {
        val startDate = LocalDate.ofEpochDay(startEpochDay)
        val endDate = LocalDate.ofEpochDay(endEpochDay)
        return combine(
            taskDao.observeForRange(startEpochDay, endEpochDay),
            taskExclusionDao.observeForRange(startEpochDay, endEpochDay),
        ) { entities, exclusions ->
            val exclusionsByTask = exclusions.groupBy({ it.taskId }, { it.epochDay })
                .mapValues { (_, days) -> days.toSet() }
            val days = HashSet<Long>()
            entities.forEach { entity ->
                val domain = entity.toDomain(exclusionsByTask[entity.id].orEmpty())
                domain.occurrencesInRange(startDate, endDate).forEach { date ->
                    days += date.toEpochDay()
                }
            }
            days.toSet()
        }.distinctUntilChanged()
    }

    override suspend fun getTaskById(taskId: Long): TaskItem? {
        val entity = taskDao.getById(taskId) ?: return null
        val excluded = taskExclusionDao.getExcludedEpochDaysForTask(taskId).toSet()
        return entity.toDomain(excluded)
    }

    override suspend fun getAllActiveAlarmTasks(): List<TaskItem> {
        val exclusionsByTask = taskExclusionDao.getAll()
            .groupBy({ it.taskId }, { it.epochDay })
            .mapValues { (_, days) -> days.toSet() }
        return taskDao.getAllActiveAlarmTasks().map { it.toDomain(exclusionsByTask[it.id].orEmpty()) }
    }

    override suspend fun getCompletedEpochDaysFrom(taskId: Long, fromEpochDay: Long): Set<Long> {
        return taskCompletionDao.getCompletedEpochDaysForTaskFrom(taskId, fromEpochDay).toSet()
    }

    override suspend fun getCompletedEpochDaysMapFrom(fromEpochDay: Long): Map<Long, Set<Long>> {
        return taskCompletionDao.getFromDay(fromEpochDay)
            .groupBy({ it.taskId }, { it.epochDay })
            .mapValues { (_, days) -> days.toSet() }
    }

    private suspend fun nextSortOrderForDay(targetEpochDay: Long): Int {
        val targetDate = LocalDate.ofEpochDay(targetEpochDay)
        val occurring = taskDao.getCandidatesForDay(targetEpochDay)
            .map { it.toDomain() }
            .filter { it.occursOn(targetDate) }
        return (occurring.maxOfOrNull { it.sortOrder } ?: -1) + 1
    }

    override suspend fun saveTask(task: TaskItem): Long {
        var oldSoundUri: String? = null
        var normalizedSoundUri: String? = null
        val savedId = database.withTransaction {
            oldSoundUri = if (task.id != 0L) taskDao.getById(task.id)?.soundUri else null
            val normalizedTask = if (task.id == 0L && task.sortOrder == 0) {
                task.copy(sortOrder = nextSortOrderForDay(task.epochDay))
            } else {
                task
            }
            normalizedSoundUri = normalizedTask.soundUri
            val upsertedId = taskDao.upsert(normalizedTask.toEntity())
            val resolvedId = if (upsertedId > 0L) upsertedId else normalizedTask.id
            if (task.id != 0L && normalizedTask.repeatRule == SpecialDayRepeat.NONE) {
                taskExclusionDao.deleteForTask(resolvedId)
                taskCompletionDao.deleteForTask(resolvedId)
            }
            resolvedId
        }
        if (oldSoundUri != null && oldSoundUri != normalizedSoundUri) {
            cleanupUnusedSoundFile(oldSoundUri, savedId)
        }
        return savedId
    }

    override suspend fun setTaskCompleted(taskId: Long, completed: Boolean) {
        val existing = taskDao.getById(taskId)?.toDomain() ?: return
        if (!existing.effectiveCheckable) return
        if (existing.isRepeating) {
            setTaskCompletedForDay(taskId, LocalDate.now().toEpochDay(), completed)
        } else {
            taskDao.setCompleted(taskId = taskId, completed = completed)
        }
    }

    override suspend fun setTaskCompletedForDay(taskId: Long, epochDay: Long, completed: Boolean) {
        val existing = taskDao.getById(taskId)?.toDomain() ?: return
        if (!existing.effectiveCheckable) return
        if (existing.isRepeating) {
            if (completed) {
                taskCompletionDao.upsert(
                    TaskCompletionEntity(taskId = taskId, epochDay = epochDay),
                )
            } else {
                taskCompletionDao.deleteForDay(taskId = taskId, epochDay = epochDay)
            }
        } else {
            taskDao.setCompleted(taskId = taskId, completed = completed)
        }
    }

    override suspend fun updateTaskSortOrders(orderedTaskIds: List<Long>) {
        if (orderedTaskIds.isEmpty()) return
        database.withTransaction {
            orderedTaskIds.forEachIndexed { index, taskId ->
                taskDao.updateSortOrder(taskId = taskId, sortOrder = index)
            }
        }
    }

    override suspend fun moveTaskToDay(taskId: Long, targetEpochDay: Long): TaskItem? {
        return database.withTransaction {
            val existing = taskDao.getById(taskId)?.toDomain() ?: return@withTransaction null
            if (existing.isRepeating) return@withTransaction null
            val nextSortOrder = nextSortOrderForDay(targetEpochDay)
            val moved = existing.copy(
                epochDay = targetEpochDay,
                isCompleted = false,
                sortOrder = nextSortOrder,
            )
            taskDao.upsert(moved.toEntity())
            moved
        }
    }

    override suspend fun deleteUnusedSoundFileIfOrphaned(soundUri: String?) {
        cleanupUnusedSoundFile(soundUri, excludeTaskId = -1L)
    }

    override suspend fun deleteTask(taskId: Long) {
        val oldSoundUri = taskDao.getById(taskId)?.soundUri
        database.withTransaction {
            taskCompletionDao.deleteForTask(taskId)
            taskExclusionDao.deleteForTask(taskId)
            taskDao.deleteById(taskId)
        }
        cleanupUnusedSoundFile(oldSoundUri, taskId)
    }

    override suspend fun deleteRepeatingTaskOccurrence(taskId: Long, epochDay: Long) {
        database.withTransaction {
            taskExclusionDao.upsert(TaskExclusionEntity(taskId = taskId, epochDay = epochDay))
            taskCompletionDao.deleteForDay(taskId = taskId, epochDay = epochDay)
        }
    }

    override suspend fun deleteRepeatingTaskFromDay(taskId: Long, fromEpochDay: Long) {
        val existing = taskDao.getById(taskId) ?: return
        val newEnd = fromEpochDay - 1L
        if (newEnd < existing.epochDay) {
            deleteTask(taskId)
        } else {
            val effectiveEnd = existing.repeatEndEpochDay?.let { minOf(it, newEnd) } ?: newEnd
            taskDao.updateRepeatEndEpochDay(taskId = taskId, endEpochDay = effectiveEnd)
        }
    }

    private suspend fun cleanupUnusedSoundFile(soundUri: String?, excludeTaskId: Long) {
        if (!LocalPhotoStorage.isOwnedAlarmSoundPath(appContext, soundUri)) return
        val sound = soundUri ?: return
        val currentDefaultSound = runCatching {
            userPreferencesDataStore.preferencesFlow.first().defaultAlarmSoundUri
        }.getOrNull()
        if (sound == currentDefaultSound) return
        if (taskDao.countTasksUsingSound(sound, excludeTaskId) == 0) {
            LocalPhotoStorage.deleteLocalFiles(appContext, sound)
        }
    }

    companion object {
        private const val MAX_REPEATING_SKIP_OCCURRENCES = 366

        internal fun resolveUpcomingTasks(
            tasks: List<TaskItem>,
            completionKeys: Set<Pair<Long, Long>>,
            fromDate: LocalDate,
            limit: Int,
            includeCompleted: Boolean = true,
        ): List<Pair<TaskItem, Long>> {
            return tasks
                .mapNotNull { item ->
                    var nextDate = item.nextOccurrenceOnOrAfter(fromDate) ?: return@mapNotNull null
                    var nextEpoch = nextDate.toEpochDay()
                    if (!includeCompleted && item.effectiveCheckable) {
                        if (item.isRepeating) {
                            var attempts = 0
                            while (completionKeys.contains(item.id to nextEpoch) &&
                                attempts < MAX_REPEATING_SKIP_OCCURRENCES
                            ) {
                                nextDate = item.nextOccurrenceOnOrAfter(nextDate.plusDays(1))
                                    ?: return@mapNotNull null
                                nextEpoch = nextDate.toEpochDay()
                                attempts++
                            }
                            if (completionKeys.contains(item.id to nextEpoch)) {
                                return@mapNotNull null
                            }
                            item.copy(isCompleted = false) to nextEpoch
                        } else if (item.isCompleted) {
                            null
                        } else {
                            item.copy(isCompleted = false) to nextEpoch
                        }
                    } else {
                        val resolvedCompleted = if (!item.effectiveCheckable) {
                            false
                        } else if (item.isRepeating) {
                            completionKeys.contains(item.id to nextEpoch)
                        } else {
                            item.isCompleted
                        }
                        item.copy(isCompleted = resolvedCompleted) to nextEpoch
                    }
                }
                .sortedWith(
                    compareBy<Pair<TaskItem, Long>>(
                        { it.second },
                        { if (it.first.effectiveCheckable && it.first.isCompleted) 1 else 0 },
                        { it.first.alarmHour ?: Int.MAX_VALUE },
                        { it.first.alarmMinute ?: Int.MAX_VALUE },
                        { it.first.createdAtMillis },
                    ),
                )
                .take(limit)
        }

        fun TaskEntity.toDomain(excludedEpochDays: Set<Long> = emptySet()): TaskItem = TaskItem(
            id = id,
            epochDay = epochDay,
            title = title,
            notes = notes,
            isCompleted = isCompleted,
            alarmEnabled = alarmEnabled,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            soundUri = soundUri,
            soundTitle = soundTitle,
            sortOrder = sortOrder,
            colorArgb = colorArgb,
            repeatRule = runCatching { SpecialDayRepeat.valueOf(repeatRule) }
                .getOrDefault(SpecialDayRepeat.NONE),
            repeatDaysMask = repeatDaysMask,
            repeatEndEpochDay = repeatEndEpochDay,
            excludedEpochDays = excludedEpochDays,
            itemType = PlanItemType.fromName(itemType),
            isCheckable = isCheckable,
            createdAtMillis = createdAtMillis,
        )

        fun TaskItem.toEntity(): TaskEntity = TaskEntity(
            id = id,
            epochDay = epochDay,
            title = title,
            notes = notes,
            isCompleted = isCompleted,
            alarmEnabled = alarmEnabled,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            soundUri = soundUri,
            soundTitle = soundTitle,
            sortOrder = sortOrder,
            colorArgb = colorArgb,
            repeatRule = repeatRule.name,
            repeatDaysMask = repeatDaysMask,
            repeatEndEpochDay = repeatEndEpochDay,
            itemType = itemType.name,
            isCheckable = effectiveCheckable,
            createdAtMillis = createdAtMillis,
        )
    }
}
