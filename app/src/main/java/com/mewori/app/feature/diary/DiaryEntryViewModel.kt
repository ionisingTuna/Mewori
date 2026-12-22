package com.mewori.app.feature.diary

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.mewori.app.feature.widget.MeworiWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.mewori.app.core.navigation.DiaryEntryRoute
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
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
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

private data class DiaryRefsBundle(
    val outgoing: List<com.mewori.app.domain.model.DiaryReference>,
    val incoming: List<com.mewori.app.domain.model.DiaryReference>,
    val allEntries: List<DiaryEntry>,
    val allPages: List<com.mewori.app.domain.model.DailyPage>,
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
                stickerRepository.observeStickers(epochDay, StickerSurfaceType.DIARY),
                userPreferencesDataStore.preferencesFlow,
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
                diaryRepository.observeAllEntries(),
                dailyPageRepository.observeAllPages(),
            ) { outgoing, incoming, allEntries, allPages ->
                DiaryRefsBundle(
                    outgoing = outgoing,
                    incoming = incoming,
                    allEntries = allEntries,
                    allPages = allPages,
                )
            }

            combine(coreFlow, refsFlow) { core, refs ->
                val entriesByDay = refs.allEntries.associateBy { it.epochDay }
                val pagesByDay = refs.allPages.associateBy { it.epochDay }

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

                val candidateDays = buildSet {
                    refs.allEntries.forEach { add(it.epochDay) }
                    refs.allPages.forEach { page ->
                        if (page.noteText.isNotBlank() || page.mood != null) {
                            add(page.epochDay)
                        }
                    }
                }
                val linkable = candidateDays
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
                    mediaAttachments = core.allMedia.filter { it.pageIndex == DIARY_MEDIA_PAGE_INDEX },
                    voiceNotes = core.allVoices.filter { it.pageIndex == DIARY_MEDIA_PAGE_INDEX },
                    stickers = core.stickers,
                    outgoingReferences = resolvedOutgoing,
                    incomingReferences = resolvedIncoming,
                    linkableDays = linkable,
                    hasPersistedEntry = core.persisted != null,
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
        val nextSlot = uiState.value.extraPages.size + 1
        viewModelScope.launch {
            diaryRepository.addExtraPage(epochDay)
            activePageSlotFlow.value = nextSlot
        }
    }

    fun onSaveExtraPageContent(
        targetEpochDay: Long,
        pageIndex: Int,
        content: String,
    ) {
        diaryPersistScope.launch {
            diaryRepository.saveExtraPageContent(targetEpochDay, pageIndex, content)
        }
    }

    fun onDeleteActiveExtraPage() {
        val state = uiState.value
        val extra = state.activeExtraPage() ?: return
        val epochDay = state.epochDay
        val stickerPageIndex = state.stickerPageIndexForSlot(state.activePageSlot)
        viewModelScope.launch {
            diaryRepository.deleteExtraPage(epochDay, extra.pageIndex)
            stickerRepository.deleteStickersForPage(
                epochDay = epochDay,
                pageIndex = stickerPageIndex,
                surfaceType = StickerSurfaceType.DIARY,
            )
            activePageSlotFlow.value = (state.activePageSlot - 1).coerceAtLeast(0)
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
            diaryRepository.saveEntry(
                DiaryEntry(
                    epochDay = targetEpochDay,
                    title = title,
                    content = content,
                    mood = mood,
                ),
            )
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteEntry() {
        val epochDay = epochDayFlow.value
        val extraPages = uiState.value.extraPages
        viewModelScope.launch {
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
            activePageSlotFlow.value = 0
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

    fun onUpdateStickerTransform(sticker: PlacedSticker) {
        viewModelScope.launch {
            stickerRepository.saveSticker(sticker.copy(surfaceType = StickerSurfaceType.DIARY))
        }
    }

    fun onDeleteSticker(id: Long) {
        viewModelScope.launch {
            stickerRepository.deleteSticker(id)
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
    }
}
