package com.mewori.app.feature.diary

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.mewori.app.feature.widget.MeworiWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.mewori.app.core.alarm.AlarmSoundPickerHelper
import com.mewori.app.core.navigation.DiaryEntryRoute
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.DiaryPaperStyle
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.DiaryEntry
import com.mewori.app.domain.model.DiaryExtraPage
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.domain.model.PlacedSticker
import com.mewori.app.domain.model.StickerAsset
import com.mewori.app.domain.model.StickerSurfaceType
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.DiaryRepository
import com.mewori.app.domain.repository.MediaAttachmentRepository
import com.mewori.app.domain.repository.StickerRepository
import com.mewori.app.domain.repository.VoiceNoteRepository
import com.mewori.app.ui.components.CameraCaptureMode
import com.mewori.app.ui.components.runCameraImportWithCleanup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

data class ResolvedDiaryReference(
    val id: Long,
    val linkedEpochDay: Long,
    val linkedTitle: String,
    val linkedSnippet: String,
    val linkedMood: DailyMood?,
    val note: String,
)

data class LinkableDayItem(
    val epochDay: Long,
    val title: String,
    val snippet: String,
    val mood: DailyMood?,
    val hasDiaryEntry: Boolean,
    val hasPlannerNote: Boolean,
)

data class DiaryEntryUiState(
    val epochDay: Long = LocalDate.now().toEpochDay(),
    val date: LocalDate = LocalDate.now(),
    val entry: DiaryEntry = DiaryEntry(epochDay = LocalDate.now().toEpochDay()),
    val extraPages: List<DiaryExtraPage> = emptyList(),
    val activePageSlot: Int = 0,
    val mediaAttachments: List<MediaAttachment> = emptyList(),
    val voiceNotes: List<VoiceNoteItem> = emptyList(),
    val stickers: List<PlacedSticker> = emptyList(),
    val outgoingReferences: List<ResolvedDiaryReference> = emptyList(),
    val incomingReferences: List<ResolvedDiaryReference> = emptyList(),
    val linkableDays: List<LinkableDayItem> = emptyList(),
    val hasPersistedEntry: Boolean = false,
    val defaultFontAssetName: String? = null,
    val diaryPaperStyle: DiaryPaperStyle = DiaryPaperStyle.LINED,
    val showCornerCat: Boolean = false,
    val cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
    val pageTurnSoundEnabled: Boolean = true,
    val linkPreviewsEnabled: Boolean = true,
    val recentStickerIds: List<String> = emptyList(),
    val isLoading: Boolean = true,
) {
    val totalPages: Int get() = 1 + extraPages.size

    fun activeExtraPage(): DiaryExtraPage? =
        if (activePageSlot <= 0) null else extraPages.getOrNull(activePageSlot - 1)

    fun stickerPageIndexForSlot(slot: Int): Int {
        if (slot <= 0) return DiaryEntryViewModel.DIARY_MEDIA_PAGE_INDEX
        val extra = extraPages.getOrNull(slot - 1) ?: return DiaryEntryViewModel.DIARY_MEDIA_PAGE_INDEX
        return -(1 + extra.pageIndex)
    }

    val activePageStickers: List<PlacedSticker>
        get() {
            val targetIdx = stickerPageIndexForSlot(activePageSlot)
            return stickers.filter { it.pageIndex == targetIdx }
        }
}

private data class DiaryCoreBundle(
    val persisted: DiaryEntry?,
    val extraPages: List<DiaryExtraPage>,
    val activePageSlot: Int,
    val allMedia: List<MediaAttachment>,
    val allVoices: List<VoiceNoteItem>,
    val stickers: List<PlacedSticker>,
    val defaultFontAssetName: String?,
    val diaryPaperStyle: DiaryPaperStyle,
    val showCornerCat: Boolean,
    val cornerCatStickerId: String,
    val pageTurnSoundEnabled: Boolean,
    val linkPreviewsEnabled: Boolean,
    val recentStickerIds: List<String>,
)

private data class DiaryPrefsSlice(
    val defaultFontAssetName: String?,
    val diaryPaperStyle: DiaryPaperStyle,
    val showCornerCat: Boolean,
    val cornerCatStickerId: String,
    val pageTurnSoundEnabled: Boolean,
    val linkPreviewsEnabled: Boolean,
    val recentStickerIds: List<String>,
)

private data class DiaryRefsBundle(
    val outgoing: List<com.mewori.app.domain.model.DiaryReference>,
    val incoming: List<com.mewori.app.domain.model.DiaryReference>,
    val allEntries: List<DiaryEntry>,
    val allPages: List<com.mewori.app.domain.model.DailyPage>,
    val includeLinkableDays: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DiaryEntryViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val diaryRepository: DiaryRepository,
    private val dailyPageRepository: DailyPageRepository,
    private val mediaAttachmentRepository: MediaAttachmentRepository,
    private val voiceNoteRepository: VoiceNoteRepository,
    private val stickerRepository: StickerRepository,
    private val userPreferencesDataStore: UserPreferencesDataStore,
) : ViewModel() {

    private val epochDayFlow = restoreEpochDayFlow(
        savedStateHandle = savedStateHandle,
        fallbackEpochDay = savedStateHandle.toRoute<DiaryEntryRoute>().epochDay,
    )
    private val initialEpochDay = epochDayFlow.value
    private val activePageSlotFlow = restorePageSlotFlow(savedStateHandle)
    private val isReferencePickerOpenFlow = MutableStateFlow(false)
    private val pendingStickerPreviewFlow = MutableStateFlow<Map<Long, Pair<Long, PlacedSticker>>>(emptyMap())
    private val stickerWriteSeq = AtomicLong(0L)

    private val diaryPrefsFlow = userPreferencesDataStore.preferencesFlow
        .map { prefs ->
            DiaryPrefsSlice(
                defaultFontAssetName = prefs.defaultFontAssetName,
                diaryPaperStyle = prefs.diaryPaperStyle,
                showCornerCat = prefs.showCornerCat,
                cornerCatStickerId = prefs.cornerCatStickerId,
                pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
                linkPreviewsEnabled = prefs.linkPreviewsEnabled,
                recentStickerIds = prefs.recentStickerIds,
            )
        }
        .distinctUntilChanged()

    private val allEntriesAndPagesFlow = combine(
        diaryRepository.observeAllEntries(),
        dailyPageRepository.observeAllPages(),
        ::Pair,
    )

    val uiState: StateFlow<DiaryEntryUiState> = epochDayFlow
        .flatMapLatest { epochDay ->
            val diaryAndPagesFlow = combine(
                diaryRepository.observeEntry(epochDay),
                diaryRepository.observeExtraPages(epochDay),
                activePageSlotFlow,
                ::Triple,
            )
            val coreFlow = combine(
                diaryAndPagesFlow,
                mediaAttachmentRepository.observeAttachments(epochDay),
                voiceNoteRepository.observeVoiceNotes(epochDay),
                combine(
                    stickerRepository.observeStickers(epochDay, StickerSurfaceType.DIARY),
                    pendingStickerPreviewFlow,
                ) { dbStickers, previews ->
                    if (previews.isEmpty()) dbStickers else dbStickers.map { previews[it.id]?.second ?: it }
                },
                diaryPrefsFlow,
            ) { (persisted, extraPages, activeSlot), allMedia, allVoices, diaryStickers, prefs ->
                DiaryCoreBundle(
                    persisted = persisted,
                    extraPages = extraPages,
                    activePageSlot = activeSlot.coerceIn(0, extraPages.size),
                    allMedia = allMedia,
                    allVoices = allVoices,
                    stickers = diaryStickers,
                    defaultFontAssetName = prefs.defaultFontAssetName,
                    diaryPaperStyle = prefs.diaryPaperStyle,
                    showCornerCat = prefs.showCornerCat,
                    cornerCatStickerId = prefs.cornerCatStickerId,
                    pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
                    linkPreviewsEnabled = prefs.linkPreviewsEnabled,
                    recentStickerIds = prefs.recentStickerIds,
                )
            }

            val refsFlow = combine(
                diaryRepository.observeOutgoingReferences(epochDay),
                diaryRepository.observeIncomingReferences(epochDay),
                isReferencePickerOpenFlow,
                ::Triple,
            ).flatMapLatest { (outgoing, incoming, isPickerOpen) ->
                if (outgoing.isEmpty() && incoming.isEmpty() && !isPickerOpen) {
                    flowOf(
                        DiaryRefsBundle(
                            outgoing = emptyList(),
                            incoming = emptyList(),
                            allEntries = emptyList(),
                            allPages = emptyList(),
                            includeLinkableDays = false,
                        ),
                    )
                } else {
                    allEntriesAndPagesFlow.map { (allEntries, allPages) ->
                        DiaryRefsBundle(
                            outgoing = outgoing,
                            incoming = incoming,
                            allEntries = allEntries,
                            allPages = allPages,
                            includeLinkableDays = isPickerOpen,
                        )
                    }
                }
            }

            combine(coreFlow, refsFlow) { core, refs ->
                val entriesByDay = if (refs.allEntries.isEmpty()) {
                    emptyMap()
                } else {
                    refs.allEntries.associateBy { it.epochDay }
                }
                val pagesByDay = if (refs.allPages.isEmpty()) {
                    emptyMap()
                } else {
                    refs.allPages.associateBy { it.epochDay }
                }

                val resolvedOutgoing = refs.outgoing.map { ref ->
                    val target = entriesByDay[ref.targetEpochDay]
                    val targetPage = pagesByDay[ref.targetEpochDay]
                    ResolvedDiaryReference(
                        id = ref.id,
                        linkedEpochDay = ref.targetEpochDay,
                        linkedTitle = target?.title.orEmpty(),
                        linkedSnippet = target?.content.orEmpty().trim().ifBlank {
                            targetPage?.noteText.orEmpty().trim()
                        }.take(100),
                        linkedMood = target?.mood ?: DailyMood.fromId(targetPage?.mood),
                        note = ref.note,
                    )
                }
                val resolvedIncoming = refs.incoming.map { ref ->
                    val source = entriesByDay[ref.sourceEpochDay]
                    val sourcePage = pagesByDay[ref.sourceEpochDay]
                    ResolvedDiaryReference(
                        id = ref.id,
                        linkedEpochDay = ref.sourceEpochDay,
                        linkedTitle = source?.title.orEmpty(),
                        linkedSnippet = source?.content.orEmpty().trim().ifBlank {
                            sourcePage?.noteText.orEmpty().trim()
                        }.take(100),
                        linkedMood = source?.mood ?: DailyMood.fromId(sourcePage?.mood),
                        note = ref.note,
                    )
                }

                val linkable = if (refs.includeLinkableDays) {
                    val candidateDays = buildSet {
                        refs.allEntries.forEach { add(it.epochDay) }
                        refs.allPages.forEach { page ->
                            if (page.noteText.isNotBlank() || page.mood != null) {
                                add(page.epochDay)
                            }
                        }
                    }
                    candidateDays
                        .filter { it != epochDay }
                        .sortedDescending()
                        .map { day ->
                            val diary = entriesByDay[day]
                            val page = pagesByDay[day]
                            LinkableDayItem(
                                epochDay = day,
                                title = diary?.title.orEmpty(),
                                snippet = diary?.content.orEmpty().trim().ifBlank {
                                    page?.noteText.orEmpty().trim()
                                },
                                mood = diary?.mood ?: DailyMood.fromId(page?.mood),
                                hasDiaryEntry = diary != null,
                                hasPlannerNote = page != null && (page.noteText.isNotBlank() || page.mood != null),
                            )
                        }
                } else {
                    emptyList()
                }

                val diaryMedia = core.allMedia.filter { it.pageIndex == DIARY_MEDIA_PAGE_INDEX }
                val diaryVoices = core.allVoices.filter { it.pageIndex == DIARY_MEDIA_PAGE_INDEX }

                DiaryEntryUiState(
                    epochDay = epochDay,
                    date = LocalDate.ofEpochDay(epochDay),
                    entry = core.persisted ?: DiaryEntry(
                        epochDay = epochDay,
                        createdAtMillis = 0L,
                        updatedAtMillis = 0L,
                    ),
                    extraPages = core.extraPages,
                    activePageSlot = core.activePageSlot,
                    mediaAttachments = diaryMedia,
                    voiceNotes = diaryVoices,
                    stickers = core.stickers,
                    outgoingReferences = resolvedOutgoing,
                    incomingReferences = resolvedIncoming,
                    linkableDays = linkable,
                    hasPersistedEntry = core.persisted != null ||
                        core.extraPages.isNotEmpty() ||
                        diaryMedia.isNotEmpty() ||
                        diaryVoices.isNotEmpty() ||
                        core.stickers.isNotEmpty(),
                    defaultFontAssetName = core.defaultFontAssetName,
                    diaryPaperStyle = core.diaryPaperStyle,
                    showCornerCat = core.showCornerCat,
                    cornerCatStickerId = core.cornerCatStickerId,
                    pageTurnSoundEnabled = core.pageTurnSoundEnabled,
                    linkPreviewsEnabled = core.linkPreviewsEnabled,
                    recentStickerIds = core.recentStickerIds,
                    isLoading = false,
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DiaryEntryUiState(
                epochDay = initialEpochDay,
                date = LocalDate.ofEpochDay(initialEpochDay),
                entry = DiaryEntry(
                    epochDay = initialEpochDay,
                    createdAtMillis = 0L,
                    updatedAtMillis = 0L,
                ),
                showCornerCat = ThemePrefsCache.read(appContext).showCornerCat,
                cornerCatStickerId = ThemePrefsCache.read(appContext).cornerCatStickerId,
                isLoading = true,
            ),
        )

    fun onPreviousDay() {
        activePageSlotFlow.value = 0
        epochDayFlow.value = epochDayFlow.value - 1L
    }

    fun onNextDay() {
        activePageSlotFlow.value = 0
        epochDayFlow.value = epochDayFlow.value + 1L
    }

    fun onNavigateToDay(targetEpochDay: Long) {
        activePageSlotFlow.value = 0
        epochDayFlow.value = targetEpochDay
    }

    fun onSelectPageSlot(slot: Int) {
        activePageSlotFlow.value = slot.coerceAtLeast(0)
    }

    fun onAddExtraPage() {
        val epochDay = epochDayFlow.value
        diaryPersistScope.launch {
            diaryPersistMutex.withLock {
                diaryRepository.addExtraPage(epochDay)
                val updatedCount = diaryRepository.observeExtraPages(epochDay).first().size
                if (epochDayFlow.value == epochDay) {
                    activePageSlotFlow.value = updatedCount.coerceAtLeast(1)
                }
            }
        }
    }

    fun onSaveExtraPageContent(
        targetEpochDay: Long,
        pageIndex: Int,
        content: String,
    ) {
        diaryPersistScope.launch {
            diaryPersistMutex.withLock {
                diaryRepository.saveExtraPageContent(targetEpochDay, pageIndex, content)
            }
        }
    }

    fun onReferencePickerVisibilityChange(isOpen: Boolean) {
        isReferencePickerOpenFlow.value = isOpen
    }

    fun onDeleteActiveExtraPage() {
        val state = uiState.value
        val extra = state.activeExtraPage() ?: return
        val epochDay = state.epochDay
        val stickerPageIndex = state.stickerPageIndexForSlot(state.activePageSlot)
        val targetSlot = (state.activePageSlot - 1).coerceAtLeast(0)
        if (epochDayFlow.value == epochDay) {
            activePageSlotFlow.value = targetSlot
        }
        diaryPersistScope.launch {
            diaryPersistMutex.withLock {
                diaryRepository.deleteExtraPage(epochDay, extra.pageIndex)
                stickerRepository.deleteStickersForPage(
                    epochDay = epochDay,
                    pageIndex = stickerPageIndex,
                    surfaceType = StickerSurfaceType.DIARY,
                )
            }
        }
    }

    fun onAddReference(targetEpochDay: Long, note: String) {
        val sourceEpochDay = epochDayFlow.value
        if (targetEpochDay == sourceEpochDay) return
        viewModelScope.launch {
            diaryRepository.addReference(
                sourceEpochDay = sourceEpochDay,
                targetEpochDay = targetEpochDay,
                note = note.trim(),
            )
        }
    }

    fun onDeleteReference(id: Long) {
        viewModelScope.launch {
            diaryRepository.deleteReference(id)
        }
    }

    fun onSaveEntry(
        title: String,
        content: String,
        mood: DailyMood?,
        targetEpochDay: Long = epochDayFlow.value,
    ) {
        diaryPersistScope.launch {
            diaryPersistMutex.withLock {
                diaryRepository.saveEntry(
                    DiaryEntry(
                        epochDay = targetEpochDay,
                        title = title,
                        content = content,
                        mood = mood,
                    ),
                )
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteEntry() {
        val epochDay = epochDayFlow.value
        val extraPages = uiState.value.extraPages
        if (epochDayFlow.value == epochDay) {
            activePageSlotFlow.value = 0
        }
        diaryPersistScope.launch {
            diaryPersistMutex.withLock {
                diaryRepository.deleteEntry(epochDay)
                mediaAttachmentRepository.deleteAttachmentsForPage(epochDay, DIARY_MEDIA_PAGE_INDEX)
                stickerRepository.deleteStickersForPage(
                    epochDay = epochDay,
                    pageIndex = DIARY_MEDIA_PAGE_INDEX,
                    surfaceType = StickerSurfaceType.DIARY,
                )
                extraPages.forEach { extra ->
                    stickerRepository.deleteStickersForPage(
                        epochDay = epochDay,
                        pageIndex = -(1 + extra.pageIndex),
                        surfaceType = StickerSurfaceType.DIARY,
                    )
                }
                voiceNoteRepository.deleteVoiceNotesForPage(epochDay, DIARY_MEDIA_PAGE_INDEX)
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onAddMedia(
        targetEpochDay: Long,
        type: MediaType,
        filePath: String,
        thumbnailPath: String? = null,
    ) {
        viewModelScope.launch {
            mediaAttachmentRepository.addAttachment(
                MediaAttachment(
                    epochDay = targetEpochDay,
                    pageIndex = DIARY_MEDIA_PAGE_INDEX,
                    type = type,
                    filePath = filePath,
                    thumbnailPath = thumbnailPath,
                ),
            )
        }
    }

    fun onImportCapturedMedia(
        mode: CameraCaptureMode,
        uri: Uri,
        tempFilePath: String?,
        targetEpochDay: Long,
    ) {
        mediaImportScope.launch {
            when (mode) {
                CameraCaptureMode.PHOTO -> {
                    runCameraImportWithCleanup(
                        tempFilePath = tempFilePath,
                        importMedia = {
                            LocalPhotoStorage.importNotePhoto(appContext, uri, targetEpochDay)
                                ?.let { savedPath -> savedPath to listOf(savedPath) }
                        },
                        persistMedia = { savedPath ->
                            mediaAttachmentRepository.addAttachment(
                                MediaAttachment(
                                    epochDay = targetEpochDay,
                                    pageIndex = DIARY_MEDIA_PAGE_INDEX,
                                    type = MediaType.PHOTO,
                                    filePath = savedPath,
                                ),
                            )
                        },
                        deleteTempFile = { path -> LocalPhotoStorage.deleteLocalImage(appContext, path) },
                        deleteOrphanFiles = { paths ->
                            LocalPhotoStorage.deleteLocalFiles(appContext, *paths.toTypedArray())
                        },
                    )
                }

                CameraCaptureMode.VIDEO -> {
                    runCameraImportWithCleanup(
                        tempFilePath = tempFilePath,
                        importMedia = {
                            LocalPhotoStorage.importNoteVideo(appContext, uri, targetEpochDay)
                                ?.let { imported -> imported to listOf(imported.first, imported.second) }
                        },
                        persistMedia = { imported ->
                            mediaAttachmentRepository.addAttachment(
                                MediaAttachment(
                                    epochDay = targetEpochDay,
                                    pageIndex = DIARY_MEDIA_PAGE_INDEX,
                                    type = MediaType.VIDEO,
                                    filePath = imported.first,
                                    thumbnailPath = imported.second,
                                ),
                            )
                        },
                        deleteTempFile = { path -> LocalPhotoStorage.deleteLocalImage(appContext, path) },
                        deleteOrphanFiles = { paths ->
                            LocalPhotoStorage.deleteLocalFiles(appContext, *paths.toTypedArray())
                        },
                    )
                }
            }
        }
    }

    fun onImportPhotos(uris: List<Uri>, targetEpochDay: Long) {
        if (uris.isEmpty()) return
        mediaImportScope.launch {
            uris.forEach { uri ->
                val savedPath = LocalPhotoStorage.importNotePhoto(appContext, uri, targetEpochDay) ?: return@forEach
                try {
                    mediaAttachmentRepository.addAttachment(
                        MediaAttachment(
                            epochDay = targetEpochDay,
                            pageIndex = DIARY_MEDIA_PAGE_INDEX,
                            type = MediaType.PHOTO,
                            filePath = savedPath,
                        ),
                    )
                } catch (t: Throwable) {
                    LocalPhotoStorage.deleteLocalFiles(appContext, savedPath)
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
            }
        }
    }

    fun onImportVideos(uris: List<Uri>, targetEpochDay: Long) {
        if (uris.isEmpty()) return
        mediaImportScope.launch {
            uris.forEach { uri ->
                val imported = LocalPhotoStorage.importNoteVideo(appContext, uri, targetEpochDay) ?: return@forEach
                try {
                    mediaAttachmentRepository.addAttachment(
                        MediaAttachment(
                            epochDay = targetEpochDay,
                            pageIndex = DIARY_MEDIA_PAGE_INDEX,
                            type = MediaType.VIDEO,
                            filePath = imported.first,
                            thumbnailPath = imported.second,
                        ),
                    )
                } catch (t: Throwable) {
                    LocalPhotoStorage.deleteLocalFiles(appContext, imported.first, imported.second)
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
            }
        }
    }

    fun onImportVoiceAudios(uris: List<Uri>, targetEpochDay: Long) {
        if (uris.isEmpty()) return
        mediaImportScope.launch {
            uris.forEach { uri ->
                val title = AlarmSoundPickerHelper.resolveSoundTitle(appContext, uri)
                val copiedPath = LocalPhotoStorage.importAudioFile(appContext, uri, targetEpochDay) ?: return@forEach
                try {
                    val duration = LocalPhotoStorage.extractAudioDurationMillis(copiedPath)
                    voiceNoteRepository.addVoiceNote(
                        VoiceNoteItem(
                            epochDay = targetEpochDay,
                            pageIndex = DIARY_MEDIA_PAGE_INDEX,
                            title = title,
                            filePath = copiedPath,
                            durationMillis = duration,
                        ),
                    )
                } catch (t: Throwable) {
                    LocalPhotoStorage.deleteLocalFiles(appContext, copiedPath)
                    if (t is kotlinx.coroutines.CancellationException) throw t
                }
            }
        }
    }

    fun onUpdateMediaCaption(id: Long, caption: String) {
        viewModelScope.launch {
            mediaAttachmentRepository.updateCaption(id, caption)
        }
    }

    fun onDeleteMedia(item: MediaAttachment) {
        viewModelScope.launch {
            mediaAttachmentRepository.deleteAttachment(item)
        }
    }

    fun onAddVoiceNote(
        targetEpochDay: Long,
        title: String,
        filePath: String,
        durationMillis: Long,
    ) {
        viewModelScope.launch {
            voiceNoteRepository.addVoiceNote(
                VoiceNoteItem(
                    epochDay = targetEpochDay,
                    pageIndex = DIARY_MEDIA_PAGE_INDEX,
                    title = title,
                    filePath = filePath,
                    durationMillis = durationMillis,
                ),
            )
        }
    }

    fun onDiaryPaperStyleChange(style: DiaryPaperStyle) {
        viewModelScope.launch {
            userPreferencesDataStore.setDiaryPaperStyle(style)
        }
    }

    fun onAddSticker(asset: StickerAsset) {
        val state = uiState.value
        val epochDay = state.epochDay
        val targetStickerPageIndex = state.stickerPageIndexForSlot(state.activePageSlot)
        viewModelScope.launch {
            stickerRepository.saveSticker(
                PlacedSticker(
                    epochDay = epochDay,
                    pageIndex = targetStickerPageIndex,
                    surfaceType = StickerSurfaceType.DIARY,
                    stickerId = asset.id,
                    normalizedX = 0.78f,
                    normalizedY = 0.34f,
                    scale = 1.0f,
                    rotationDegrees = 0f,
                    flipX = false,
                ),
            )
            userPreferencesDataStore.recordRecentSticker(asset.id)
        }
    }

    fun onPreviewStickerTransform(sticker: PlacedSticker) {
        val diarySticker = sticker.copy(surfaceType = StickerSurfaceType.DIARY)
        val seq = stickerWriteSeq.incrementAndGet()
        pendingStickerPreviewFlow.update { it + (diarySticker.id to (seq to diarySticker)) }
    }

    fun onUpdateStickerTransform(sticker: PlacedSticker) {
        if (deletedStickerIds.contains(sticker.id)) return
        val diarySticker = sticker.copy(surfaceType = StickerSurfaceType.DIARY)
        val seq = stickerWriteSeq.incrementAndGet()
        pendingStickerPreviewFlow.update { it + (diarySticker.id to (seq to diarySticker)) }
        stickerPersistScope.launch {
            var succeeded = false
            try {
                stickerPersistMutex.withLock {
                    if (deletedStickerIds.contains(diarySticker.id)) return@withLock
                    stickerRepository.saveSticker(diarySticker)
                    succeeded = true
                }
            } catch (_: Throwable) {
                pendingStickerPreviewFlow.update { current ->
                    if (current[diarySticker.id]?.first == seq) current - diarySticker.id else current
                }
            }
            if (succeeded) {
                viewModelScope.launch {
                    withTimeoutOrNull(2_000L) {
                        stickerRepository.observeStickers(
                            epochDay = diarySticker.epochDay,
                            surfaceType = StickerSurfaceType.DIARY,
                        ).first { list -> list.any { it == diarySticker } }
                    }
                    pendingStickerPreviewFlow.update { current ->
                        if (current[diarySticker.id]?.first == seq) current - diarySticker.id else current
                    }
                }
            }
        }
    }

    fun onDeleteSticker(id: Long) {
        deletedStickerIds.add(id)
        pendingStickerPreviewFlow.update { it - id }
        stickerPersistScope.launch {
            stickerPersistMutex.withLock {
                stickerRepository.deleteSticker(id)
            }
        }
    }

    fun onDeleteVoiceNote(item: VoiceNoteItem) {
        viewModelScope.launch {
            voiceNoteRepository.deleteVoiceNote(item)
        }
    }

    companion object {
        const val DIARY_MEDIA_PAGE_INDEX = -1
        internal const val KEY_SELECTED_DAY = "diarySelectedDay"
        internal const val KEY_PAGE_SLOT = "diaryPageSlot"

        internal fun restoreEpochDayFlow(
            savedStateHandle: SavedStateHandle,
            fallbackEpochDay: Long,
        ) = savedStateHandle.getMutableStateFlow(KEY_SELECTED_DAY, fallbackEpochDay)

        internal fun restorePageSlotFlow(
            savedStateHandle: SavedStateHandle,
        ) = savedStateHandle.getMutableStateFlow(KEY_PAGE_SLOT, 0)

        @OptIn(ExperimentalCoroutinesApi::class)
        private val diaryPersistScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(1),
        )
        private val diaryPersistMutex = Mutex()

        @OptIn(ExperimentalCoroutinesApi::class)
        private val stickerPersistScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(1),
        )
        private val stickerPersistMutex = Mutex()
        private val deletedStickerIds = Collections.synchronizedSet(HashSet<Long>())

        private val mediaImportScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO,
        )
    }
}
