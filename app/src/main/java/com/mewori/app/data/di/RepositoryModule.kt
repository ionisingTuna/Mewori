package com.mewori.app.data.di

import com.mewori.app.data.repository.AlarmHistoryRepositoryImpl
import com.mewori.app.data.repository.CalendarRepositoryImpl
import com.mewori.app.data.repository.CycleLogRepositoryImpl
import com.mewori.app.data.repository.DailyPageRepositoryImpl
import com.mewori.app.data.repository.DiaryRepositoryImpl
import com.mewori.app.data.repository.ExtraPageRepositoryImpl
import com.mewori.app.data.repository.MediaAttachmentRepositoryImpl
import com.mewori.app.data.repository.PageDrawingRepositoryImpl
import com.mewori.app.data.repository.SpecialDayRepositoryImpl
import com.mewori.app.data.repository.StickerRepositoryImpl
import com.mewori.app.data.repository.TaskRepositoryImpl
import com.mewori.app.data.repository.VoiceNoteRepositoryImpl
import com.mewori.app.domain.repository.AlarmHistoryRepository
import com.mewori.app.domain.repository.CalendarRepository
import com.mewori.app.domain.repository.CycleLogRepository
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.DiaryRepository
import com.mewori.app.domain.repository.ExtraPageRepository
import com.mewori.app.domain.repository.MediaAttachmentRepository
import com.mewori.app.domain.repository.PageDrawingRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.StickerRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.domain.repository.VoiceNoteRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindCalendarRepository(impl: CalendarRepositoryImpl): CalendarRepository

    @Binds
    @Singleton
    abstract fun bindDailyPageRepository(impl: DailyPageRepositoryImpl): DailyPageRepository

    @Binds
    @Singleton
    abstract fun bindTaskRepository(impl: TaskRepositoryImpl): TaskRepository

    @Binds
    @Singleton
    abstract fun bindAlarmHistoryRepository(impl: AlarmHistoryRepositoryImpl): AlarmHistoryRepository

    @Binds
    @Singleton
    abstract fun bindSpecialDayRepository(impl: SpecialDayRepositoryImpl): SpecialDayRepository

    @Binds
    @Singleton
    abstract fun bindPageDrawingRepository(impl: PageDrawingRepositoryImpl): PageDrawingRepository

    @Binds
    @Singleton
    abstract fun bindStickerRepository(impl: StickerRepositoryImpl): StickerRepository

    @Binds
    @Singleton
    abstract fun bindVoiceNoteRepository(impl: VoiceNoteRepositoryImpl): VoiceNoteRepository

    @Binds
    @Singleton
    abstract fun bindExtraPageRepository(impl: ExtraPageRepositoryImpl): ExtraPageRepository

    @Binds
    @Singleton
    abstract fun bindMediaAttachmentRepository(
        impl: MediaAttachmentRepositoryImpl,
    ): MediaAttachmentRepository

    @Binds
    @Singleton
    abstract fun bindDiaryRepository(impl: DiaryRepositoryImpl): DiaryRepository

    @Binds
    @Singleton
    abstract fun bindCycleLogRepository(impl: CycleLogRepositoryImpl): CycleLogRepository
}
