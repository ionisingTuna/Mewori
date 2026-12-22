package com.mewori.app.data.repository

import android.content.Context
import com.mewori.app.R
import com.mewori.app.core.util.AppLocaleManager
import com.mewori.app.data.local.db.dao.SpecialDayDao
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mewori.app.data.local.db.entity.SpecialDayEntity
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.repository.SpecialDayRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpecialDayRepositoryImpl @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val specialDayDao: SpecialDayDao,
) : SpecialDayRepository {

    override fun observeForDay(epochDay: Long): Flow<List<SpecialDay>> {
        val targetDate = LocalDate.ofEpochDay(epochDay)
        return specialDayDao.observeForDay(epochDay).map { entities ->
            entities
                .map { it.toDomain() }
                .filter { it.occursOn(targetDate) }
        }
    }

    override fun observeUpcoming(fromEpochDay: Long, limit: Int): Flow<List<SpecialDay>> {
        val fromDate = LocalDate.ofEpochDay(fromEpochDay)
        return specialDayDao.observeFromDayOrRepeating(fromEpochDay).map { entities ->
            entities
                .map { it.toDomain() }
                .mapNotNull { special ->
                    val nextDate = special.nextOccurrenceOnOrAfter(fromDate) ?: return@mapNotNull null
                    special to nextDate
                }
                .sortedBy { (_, nextDate) -> nextDate.toEpochDay() }
                .take(limit)
                .map { (special, nextDate) ->
                    if (special.repeatRule == SpecialDayRepeat.NONE) {
                        special
                    } else if (special.isMultiDay) {
                        val activeStart = special.activeOccurrenceStartOn(fromDate)
                            ?: special.nextStartOccurrenceOnOrAfter(fromDate)
                            ?: nextDate
                        val nextStart = activeStart.toEpochDay()
                        special.copy(
                            epochDay = nextStart,
                            endEpochDay = nextStart + special.spanDays,
                        )
                    } else {
                        special.copy(epochDay = nextDate.toEpochDay())
                    }
                }
        }
    }

    override fun observeSpecialEpochDays(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<Set<Long>> {
        val startDate = LocalDate.ofEpochDay(startEpochDay)
        val endDate = LocalDate.ofEpochDay(endEpochDay)
        return specialDayDao.observeForRange(startEpochDay, endEpochDay).map { entities ->
            val days = mutableSetOf<Long>()
            entities.forEach { entity ->
                val domain = entity.toDomain()
                domain.occurrencesInRange(startDate, endDate).forEach { date ->
                    days += date.toEpochDay()
                }
            }
            days.toSet()
        }.distinctUntilChanged()
    }

    override suspend fun getAllActiveReminders(): List<SpecialDay> {
        return specialDayDao.getAllActiveReminders().map { it.toDomain() }
    }

    override suspend fun getById(id: Long): SpecialDay? {
        return specialDayDao.getById(id)?.toDomain()
    }

    override suspend fun save(specialDay: SpecialDay): Long {
        val upsertedId = specialDayDao.upsert(specialDay.toEntity())
        return if (upsertedId > 0L) upsertedId else specialDay.id
    }

    override suspend fun delete(id: Long) {
        specialDayDao.deleteById(id)
    }

    private fun SpecialDayEntity.toDomain(): SpecialDay = SpecialDay(
        id = id,
        epochDay = epochDay,
        endEpochDay = endEpochDay,
        title = title,
        categoryLabel = mapLegacyCategory(category),
        repeatRule = runCatching { SpecialDayRepeat.valueOf(repeatRule) }
            .getOrDefault(SpecialDayRepeat.NONE),
        repeatDaysMask = repeatDaysMask,
        remindMe = remindMe,
        remindDaysBefore = remindDaysBefore,
        remindHour = remindHour,
        remindMinute = remindMinute,
        colorArgb = colorArgb,
        createdAtMillis = createdAtMillis,
    )

    private fun SpecialDay.toEntity(): SpecialDayEntity {
        val localizedContext = AppLocaleManager.wrapForWidgets(appContext)
        return SpecialDayEntity(
            id = id,
            epochDay = epochDay,
            endEpochDay = endEpochDay?.takeIf { it > epochDay },
            title = title,
            category = categoryLabel.trim().ifEmpty { localizedContext.getString(R.string.special_day_default_category) },
            repeatRule = repeatRule.name,
            repeatDaysMask = repeatDaysMask,
            remindMe = remindMe,
            remindDaysBefore = remindDaysBefore,
            remindHour = remindHour,
            remindMinute = remindMinute,
            colorArgb = colorArgb,
            createdAtMillis = createdAtMillis,
        )
    }

    private fun mapLegacyCategory(raw: String): String {
        return mapLegacyCategory(AppLocaleManager.wrapForWidgets(appContext), raw)
    }

    companion object {
        fun mapLegacyCategory(context: Context, raw: String): String {
            return when (raw) {
                SpecialDayEntity.CATEGORY_BIRTHDAY -> context.getString(R.string.special_day_cat_birthday)
                SpecialDayEntity.CATEGORY_VALENTINES -> context.getString(R.string.special_day_cat_valentines)
                SpecialDayEntity.CATEGORY_ANNIVERSARY -> context.getString(R.string.special_day_cat_anniversary)
                SpecialDayEntity.CATEGORY_MEETING -> context.getString(R.string.special_day_cat_meeting)
                SpecialDayEntity.CATEGORY_EXAM -> context.getString(R.string.special_day_cat_exam)
                SpecialDayEntity.CATEGORY_OTHER -> context.getString(R.string.special_day_default_category)
                else -> raw.ifBlank { context.getString(R.string.special_day_default_category) }
            }
        }
    }
}
