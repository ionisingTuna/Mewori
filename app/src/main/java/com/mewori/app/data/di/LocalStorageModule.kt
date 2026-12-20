package com.mewori.app.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.mewori.app.data.local.db.DatabaseMigrations
import com.mewori.app.data.local.db.MeworiDatabase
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.meworiPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mewori_preferences",
)

@Module
@InstallIn(SingletonComponent::class)
object LocalStorageModule {

    @Provides
    @Singleton
    fun provideMeworiDatabase(
        @ApplicationContext context: Context,
    ): MeworiDatabase {
        return Room.databaseBuilder(
            context = context,
            klass = MeworiDatabase::class.java,
            name = MeworiDatabase.DATABASE_NAME,
        )
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .build()
    }

    @Provides
    fun provideDailyPageDao(database: MeworiDatabase): DailyPageDao = database.dailyPageDao()

    @Provides
    fun provideTaskDao(database: MeworiDatabase): TaskDao = database.taskDao()

    @Provides
    fun provideTaskCompletionDao(database: MeworiDatabase): TaskCompletionDao =
        database.taskCompletionDao()

    @Provides
    fun provideTaskExclusionDao(database: MeworiDatabase): TaskExclusionDao =
        database.taskExclusionDao()

    @Provides
    fun provideAlarmHistoryDao(database: MeworiDatabase): AlarmHistoryDao = database.alarmHistoryDao()

    @Provides
    fun provideSpecialDayDao(database: MeworiDatabase): SpecialDayDao = database.specialDayDao()

    @Provides
    fun providePageDrawingDao(database: MeworiDatabase): PageDrawingDao = database.pageDrawingDao()

    @Provides
    fun provideStickerPlacementDao(database: MeworiDatabase): StickerPlacementDao =
        database.stickerPlacementDao()

    @Provides
    fun provideVoiceNoteDao(database: MeworiDatabase): VoiceNoteDao = database.voiceNoteDao()

    @Provides
    fun provideExtraPageDao(database: MeworiDatabase): ExtraPageDao = database.extraPageDao()

    @Provides
    fun provideMediaAttachmentDao(database: MeworiDatabase): MediaAttachmentDao =
        database.mediaAttachmentDao()

    @Provides
    fun provideDiaryEntryDao(database: MeworiDatabase): DiaryEntryDao = database.diaryEntryDao()

    @Provides
    fun provideDiaryExtraPageDao(database: MeworiDatabase): DiaryExtraPageDao =
        database.diaryExtraPageDao()

    @Provides
    fun provideDiaryReferenceDao(database: MeworiDatabase): DiaryReferenceDao =
        database.diaryReferenceDao()

    @Provides
    fun provideCycleLogDao(database: MeworiDatabase): CycleLogDao = database.cycleLogDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.meworiPreferencesDataStore
}
