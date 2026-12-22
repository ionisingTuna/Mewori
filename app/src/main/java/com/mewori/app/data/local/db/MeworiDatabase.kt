package com.mewori.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.mewori.app.data.local.db.dao.AlarmHistoryDao
import com.mewori.app.data.local.db.dao.CycleLogDao
import com.mewori.app.data.local.db.dao.DailyPageDao
import com.mewori.app.data.local.db.dao.DiaryEntryDao
import com.mewori.app.data.local.db.dao.DiaryExtraPageDao
import com.mewori.app.data.local.db.dao.DiaryReferenceDao
import com.mewori.app.data.local.db.dao.ExtraPageDao
import com.mewori.app.data.local.db.dao.MediaAttachmentDao
import com.mewori.app.data.local.db.dao.PageDrawingDao
import com.mewori.app.data.local.db.dao.SpecialDayDao
import com.mewori.app.data.local.db.dao.StickerPlacementDao
import com.mewori.app.data.local.db.dao.TaskCompletionDao
import com.mewori.app.data.local.db.dao.TaskDao
import com.mewori.app.data.local.db.dao.TaskExclusionDao
import com.mewori.app.data.local.db.dao.VoiceNoteDao
import com.mewori.app.data.local.db.entity.AlarmHistoryEntity
import com.mewori.app.data.local.db.entity.CycleLogEntity
import com.mewori.app.data.local.db.entity.DailyPageEntity
import com.mewori.app.data.local.db.entity.DiaryEntryEntity
import com.mewori.app.data.local.db.entity.DiaryExtraPageEntity
import com.mewori.app.data.local.db.entity.DiaryReferenceEntity
import com.mewori.app.data.local.db.entity.ExtraPageEntity
import com.mewori.app.data.local.db.entity.MediaAttachmentEntity
import com.mewori.app.data.local.db.entity.PageDrawingEntity
import com.mewori.app.data.local.db.entity.SpecialDayEntity
import com.mewori.app.data.local.db.entity.StickerPlacementEntity
import com.mewori.app.data.local.db.entity.TaskCompletionEntity
import com.mewori.app.data.local.db.entity.TaskEntity
import com.mewori.app.data.local.db.entity.TaskExclusionEntity
import com.mewori.app.data.local.db.entity.VoiceNoteEntity

@Database(
    entities = [
        DailyPageEntity::class,
        TaskEntity::class,
        TaskCompletionEntity::class,
        TaskExclusionEntity::class,
        AlarmHistoryEntity::class,
        SpecialDayEntity::class,
        PageDrawingEntity::class,
        StickerPlacementEntity::class,
        VoiceNoteEntity::class,
        ExtraPageEntity::class,
        MediaAttachmentEntity::class,
        DiaryEntryEntity::class,
        DiaryExtraPageEntity::class,
        DiaryReferenceEntity::class,
        CycleLogEntity::class,
    ],
    version = MeworiDatabase.SCHEMA_VERSION,
    exportSchema = true,
)
abstract class MeworiDatabase : RoomDatabase() {
    abstract fun dailyPageDao(): DailyPageDao
    abstract fun taskDao(): TaskDao
    abstract fun taskCompletionDao(): TaskCompletionDao
    abstract fun taskExclusionDao(): TaskExclusionDao
    abstract fun alarmHistoryDao(): AlarmHistoryDao
    abstract fun specialDayDao(): SpecialDayDao
    abstract fun pageDrawingDao(): PageDrawingDao
    abstract fun stickerPlacementDao(): StickerPlacementDao
    abstract fun voiceNoteDao(): VoiceNoteDao
    abstract fun extraPageDao(): ExtraPageDao
    abstract fun mediaAttachmentDao(): MediaAttachmentDao
    abstract fun diaryEntryDao(): DiaryEntryDao
    abstract fun diaryExtraPageDao(): DiaryExtraPageDao
    abstract fun diaryReferenceDao(): DiaryReferenceDao
    abstract fun cycleLogDao(): CycleLogDao

    companion object {
        const val DATABASE_NAME = "mewori.db"
        const val SCHEMA_VERSION = 18
    }
}
