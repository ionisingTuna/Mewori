package com.mewori.app.feature.dailypage

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmScheduler
import com.mewori.app.core.alarm.AlarmSoundPickerHelper
import com.mewori.app.core.navigation.DailyPageRoute
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.ThemePrefsCache
import com.mewori.app.data.local.datastore.PageTurnStyle
import com.mewori.app.data.local.datastore.UserPreferences
import com.mewori.app.data.local.datastore.UserPreferencesDataStore
import kotlinx.coroutines.flow.first
import com.mewori.app.domain.model.DailyPage
import com.mewori.app.domain.model.DailyPageInputMode
import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.ExtraPage
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.domain.model.MeworiPenPalette
import com.mewori.app.domain.model.PageTemplate
import com.mewori.app.domain.model.PenToolType
import com.mewori.app.domain.model.PlanItemType
import com.mewori.app.domain.model.PlacedSticker
import com.mewori.app.domain.model.SpecialDay
import com.mewori.app.domain.model.SpecialDayRepeat
import com.mewori.app.domain.model.StickerAsset
import com.mewori.app.domain.model.TaskItem
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.domain.repository.DailyPageRepository
import com.mewori.app.domain.repository.ExtraPageRepository
import com.mewori.app.domain.repository.MediaAttachmentRepository
import com.mewori.app.domain.repository.PageDrawingRepository
import com.mewori.app.domain.repository.SpecialDayRepository
import com.mewori.app.domain.repository.StickerRepository
import com.mewori.app.domain.repository.TaskRepository
import com.mewori.app.domain.repository.VoiceNoteRepository
import com.mewori.app.feature.widget.MeworiWidgetProvider
import com.mewori.app.ui.components.runCameraImportWithCleanup
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.Collections
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

enum class DailyPageCameraTarget {
    PAGE_BACKGROUND,
    NOTE_PHOTO,
    NOTE_VIDEO,
}

data class TaskEditorState(
    val isVisible: Boolean = false,
    val editingTaskId: Long? = null,
    val title: String = "",
    val notes: String = "",
    val itemType: PlanItemType = PlanItemType.TASK,
    val isCheckable: Boolean = true,
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val alarmEnabled: Boolean = false,
    val alarmHour: Int = 9,
    val alarmMinute: Int = 0,
    val soundUri: String? = null,
    val soundTitle: String? = null,
    val colorArgb: Long? = null,
    val titleError: Boolean = false,
)

data class SpecialDayEditorState(
    val isVisible: Boolean = false,
    val editingId: Long? = null,
    val anchorEpochDay: Long? = null,
    val title: String = "",
    val categoryLabel: String = "",
    val endEpochDay: Long? = null,
    val repeatRule: SpecialDayRepeat = SpecialDayRepeat.NONE,
    val repeatDaysMask: Int = 0,
    val remindMe: Boolean = true,
    val remindDaysBefore: Int = 3,
    val remindHour: Int = 9,
    val remindMinute: Int = 0,
    val colorArgb: Long? = null,
    val titleError: Boolean = false,
)

data class DrawingUiState(
    val inputMode: DailyPageInputMode = DailyPageInputMode.TEXT,
    val activeTool: PenToolType = PenToolType.PEN,
    val activeColorArgb: Long = MeworiPenPalette.DEFAULT_PEN_COLOR,
    val activeWidthDp: Float = PenToolType.PEN.defaultWidthDp,
    val eraseWholeStroke: Boolean = false,
    val strokes: List<DrawingStroke> = emptyList(),
    val undoStack: List<List<DrawingStroke>> = emptyList(),
    val redoStack: List<List<DrawingStroke>> = emptyList(),
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
}

data class DailyPageUiState(
    val epochDay: Long = LocalDate.now().toEpochDay(),
    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val page: DailyPage = DailyPage(epochDay = LocalDate.now().toEpochDay()),
    val mainPageStrokes: List<DrawingStroke> = emptyList(),
    val extraPages: List<ExtraPage> = emptyList(),
    val activePageSlot: Int = 0,
    val pendingPageScrollSlot: Int? = null,
    val pageTurnStyle: PageTurnStyle = PageTurnStyle.HORIZONTAL_FLIP,
    val pageTurnSoundEnabled: Boolean = true,
    val showCornerCat: Boolean = false,
    val cornerCatStickerId: String = UserPreferences.DEFAULT_CORNER_CAT_STICKER_ID,
    val linkPreviewsEnabled: Boolean = true,
    val tasks: List<TaskItem> = emptyList(),
    val specialDays: List<SpecialDay> = emptyList(),
    val stickers: List<PlacedSticker> = emptyList(),
    val recentStickerIds: List<String> = emptyList(),
    val voiceNotes: List<VoiceNoteItem> = emptyList(),
    val mediaAttachments: List<MediaAttachment> = emptyList(),
    val editorState: TaskEditorState = TaskEditorState(),
    val specialDayEditorState: SpecialDayEditorState = SpecialDayEditorState(),
    val drawingState: DrawingUiState = DrawingUiState(),
    val isLoading: Boolean = true,
) {
    val completedTaskCount: Int
        get() = tasks.count { it.effectiveCheckable && it.isCompleted }

    val checkableTaskCount: Int
        get() = tasks.count { it.effectiveCheckable }

    val pageTemplate: PageTemplate
        get() = PageTemplate.fromId(page.templateId)

    val totalPages: Int
        get() = 1 + extraPages.size

    fun pageIndexForSlot(slot: Int): Int {
        return if (slot <= 0) 0 else extraPages.getOrNull(slot - 1)?.pageIndex ?: 0
    }
}

private data class CreativeBundle(
    val mainStrokes: List<DrawingStroke>,
    val extraPages: List<ExtraPage>,
    val stickers: List<PlacedSticker>,
    val voiceNotes: List<VoiceNoteItem>,
    val mediaAttachments: List<MediaAttachment>,
)

private data class PageSettingsBundle(
    val activeSlot: Int,
    val pendingScroll: Int?,
    val pageTurnStyle: PageTurnStyle,
    val pageTurnSoundEnabled: Boolean,
    val showCornerCat: Boolean,
    val cornerCatStickerId: String,
    val linkPreviewsEnabled: Boolean,
    val recentStickerIds: List<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DailyPageViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val dailyPageRepository: DailyPageRepository,
    private val extraPageRepository: ExtraPageRepository,
    private val taskRepository: TaskRepository,
    private val specialDayRepository: SpecialDayRepository,
    private val pageDrawingRepository: PageDrawingRepository,
    private val stickerRepository: StickerRepository,
    private val voiceNoteRepository: VoiceNoteRepository,
    private val mediaAttachmentRepository: MediaAttachmentRepository,
    private val userPreferencesDataStore: UserPreferencesDataStore,
    private val alarmScheduler: AlarmScheduler,
) : ViewModel() {

    private val selectedEpochDayFlow = restoreEpochDayFlow(
        savedStateHandle = savedStateHandle,
        fallbackEpochDay = savedStateHandle.toRoute<DailyPageRoute>().epochDay,
    )
    private val initialEpochDay = selectedEpochDayFlow.value
    private val activePageSlotFlow = restorePageSlotFlow(savedStateHandle)
    private val pendingPageScrollSlotFlow = MutableStateFlow<Int?>(null)
    private val editorStateFlow = MutableStateFlow(TaskEditorState())
    private val specialDayEditorFlow = MutableStateFlow(SpecialDayEditorState())
    private val drawingControlsFlow = MutableStateFlow(DrawingUiState())
    private val pendingStrokesFlow = MutableStateFlow<Map<Pair<Long, Int>, Pair<Long, List<DrawingStroke>>>>(emptyMap())
    private val pendingStickerPreviewFlow = MutableStateFlow<Map<Long, Pair<Long, PlacedSticker>>>(emptyMap())
    private val todayFlow = MutableStateFlow(LocalDate.now())
    private val strokeWriteSeq = AtomicLong(0L)
    private val stickerWriteSeq = AtomicLong(0L)
    private val pendingImportedSoundPaths = mutableSetOf<String>()

    val uiState: StateFlow<DailyPageUiState> = selectedEpochDayFlow
        .flatMapLatest { epochDay ->
            val coreFlow = combine(
                dailyPageRepository.observePage(epochDay),
                taskRepository.observeTasksForDay(epochDay),
                specialDayRepository.observeForDay(epochDay),
            ) { page, tasks, specialDays ->
                Triple(page, tasks, specialDays)
            }

            val creativeFlow = combine(
                pageDrawingRepository.observeStrokes(epochDay),
                extraPageRepository.observeExtraPages(epochDay),
                combine(stickerRepository.observeStickers(epochDay), pendingStickerPreviewFlow) { dbStickers, previews ->
                    if (previews.isEmpty()) dbStickers else dbStickers.map { previews[it.id]?.second ?: it }
                },
                voiceNoteRepository.observeVoiceNotes(epochDay),
                mediaAttachmentRepository.observeAttachments(epochDay),
            ) { mainStrokes, extraPages, stickers, voiceNotes, media ->
                CreativeBundle(mainStrokes, extraPages, stickers, voiceNotes, media)
            }

            val pageSettingsFlow = combine(
                activePageSlotFlow,
                pendingPageScrollSlotFlow,
                userPreferencesDataStore.preferencesFlow,
            ) { activeSlot, pendingScroll, prefs ->
                PageSettingsBundle(
                    activeSlot = activeSlot,
                    pendingScroll = pendingScroll,
                    pageTurnStyle = prefs.pageTurnStyle,
                    pageTurnSoundEnabled = prefs.pageTurnSoundEnabled,
                    showCornerCat = prefs.showCornerCat,
                    cornerCatStickerId = prefs.cornerCatStickerId,
                    linkPreviewsEnabled = prefs.linkPreviewsEnabled,
                    recentStickerIds = prefs.recentStickerIds,
                )
            }

            combine(
                coreFlow,
                creativeFlow,
                pageSettingsFlow,
                combine(editorStateFlow, specialDayEditorFlow, ::Pair),
                combine(drawingControlsFlow, pendingStrokesFlow, todayFlow, ::Triple),
            ) { (page, tasks, specialDays), creative, pageSettings, (editor, specialEditor), (controls, pendingStrokes, today) ->
                val clampedSlot = pageSettings.activeSlot.coerceIn(0, creative.extraPages.size)
                val resolvedMainStrokes = pendingStrokes[epochDay to 0]?.second ?: creative.mainStrokes
                val resolvedExtraPages = creative.extraPages.map { ep ->
                    pendingStrokes[epochDay to ep.pageIndex]?.second?.let { ep.copy(strokes = it) } ?: ep
                }
                val activeStrokes = if (clampedSlot == 0) {
                    resolvedMainStrokes
                } else {
                    resolvedExtraPages.getOrNull(clampedSlot - 1)?.strokes ?: emptyList()
                }
                DailyPageUiState(
                    epochDay = epochDay,
                    date = LocalDate.ofEpochDay(epochDay),
                    today = today,
                    page = page,
                    mainPageStrokes = resolvedMainStrokes,
                    extraPages = resolvedExtraPages,
                    activePageSlot = clampedSlot,
                    pendingPageScrollSlot = pageSettings.pendingScroll,
                    pageTurnStyle = pageSettings.pageTurnStyle,
                    pageTurnSoundEnabled = pageSettings.pageTurnSoundEnabled,
                    showCornerCat = pageSettings.showCornerCat,
                    cornerCatStickerId = pageSettings.cornerCatStickerId,
                    linkPreviewsEnabled = pageSettings.linkPreviewsEnabled,
                    tasks = tasks,
                    specialDays = specialDays,
                    stickers = creative.stickers,
                    recentStickerIds = pageSettings.recentStickerIds,
                    voiceNotes = creative.voiceNotes.filter { it.pageIndex >= 0 },
                    mediaAttachments = creative.mediaAttachments,
                    editorState = editor,
                    specialDayEditorState = specialEditor,
                    drawingState = controls.copy(strokes = activeStrokes),
                    isLoading = false,
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DailyPageUiState(
                epochDay = initialEpochDay,
                date = LocalDate.ofEpochDay(initialEpochDay),
                page = DailyPage(epochDay = initialEpochDay),
                showCornerCat = ThemePrefsCache.read(appContext).showCornerCat,
                cornerCatStickerId = ThemePrefsCache.read(appContext).cornerCatStickerId,
                isLoading = true,
            ),
        )

    private var authoritativeStrokePageKey: Pair<Long, Int>? = null
    private var authoritativePageStrokes: List<DrawingStroke>? = null
    private val noteWriter = DebouncedNoteWriter(
        scope = notePersistScope,
        debounceMillis = NOTE_DEBOUNCE_MS,
        persist = { epochDay, pageIndex, text ->
            if (pageIndex == 0) {
                dailyPageRepository.updateNoteText(epochDay, text)
            } else {
                extraPageRepository.updateNoteText(epochDay, pageIndex, text)
            }
        },
    )
    private var authoritativeStrokeSeq: Long = 0L
    private var isSavingTask = false
    private var isSavingSpecialDay = false

    private fun resetAuthoritativeStrokes() {
        authoritativeStrokePageKey = null
        authoritativePageStrokes = null
        authoritativeStrokeSeq = 0L
    }

    private fun currentStrokesForActivePage(): Triple<Long, Int, List<DrawingStroke>> {
        val state = uiState.value
        val epochDay = state.epochDay
        val pageIndex = state.pageIndexForSlot(state.activePageSlot)
        val key = epochDay to pageIndex
        val strokes = if (authoritativeStrokePageKey == key) {
            authoritativePageStrokes ?: state.drawingState.strokes
        } else {
            state.drawingState.strokes
        }
        return Triple(epochDay, pageIndex, strokes)
    }

    fun onRefreshToday() {
        todayFlow.value = LocalDate.now()
    }

    fun onPreviousDay() {
        flushPendingNotes()
        resetAuthoritativeStrokes()
        pendingPageScrollSlotFlow.value = null
        selectedEpochDayFlow.value = selectedEpochDayFlow.value - 1L
        activePageSlotFlow.value = 0
        drawingControlsFlow.update { it.copy(undoStack = emptyList(), redoStack = emptyList()) }
    }

    fun onNextDay() {
        flushPendingNotes()
        resetAuthoritativeStrokes()
        pendingPageScrollSlotFlow.value = null
        selectedEpochDayFlow.value = selectedEpochDayFlow.value + 1L
        activePageSlotFlow.value = 0
        drawingControlsFlow.update { it.copy(undoStack = emptyList(), redoStack = emptyList()) }
    }

    fun onConsumePendingPageScroll() {
        pendingPageScrollSlotFlow.value = null
    }

    fun onActivePageSlotChange(slot: Int) {
        if (activePageSlotFlow.value == slot) return
        flushPendingNotes()
        resetAuthoritativeStrokes()
        activePageSlotFlow.value = slot.coerceAtLeast(0)
        drawingControlsFlow.update { it.copy(undoStack = emptyList(), redoStack = emptyList()) }
    }

    fun onAddExtraPage() {
        flushPendingNotes()
        val epochDay = selectedEpochDayFlow.value
        val nextSlot = uiState.value.extraPages.size + 1
        viewModelScope.launch {
            val createdPageIndex = extraPageRepository.addNewPage(epochDay)
            deletedExtraPages.remove(epochDay to createdPageIndex)
            if (selectedEpochDayFlow.value == epochDay) {
                resetAuthoritativeStrokes()
                activePageSlotFlow.value = nextSlot
                pendingPageScrollSlotFlow.value = nextSlot
                drawingControlsFlow.update { it.copy(undoStack = emptyList(), redoStack = emptyList()) }
            }
        }
    }

    fun onDeleteActiveExtraPage() {
        val state = uiState.value
        val slot = state.activePageSlot
        if (slot <= 0) return
        val extraPage = state.extraPages.getOrNull(slot - 1) ?: return
        val epochDay = state.epochDay
        val key = epochDay to extraPage.pageIndex
        deletedExtraPages.add(key)
        noteWriter.cancel(epochDay, extraPage.pageIndex)
        pendingStrokesFlow.update { it - key }
        val targetSlot = (slot - 1).coerceAtLeast(0)
        notePersistScope.launch {
            try {
                extraPageRepository.deletePage(epochDay, extraPage.pageIndex)
                stickerRepository.deleteStickersForPage(epochDay, extraPage.pageIndex)
                mediaAttachmentRepository.deleteAttachmentsForPage(epochDay, extraPage.pageIndex)
                voiceNoteRepository.deleteVoiceNotesForPage(epochDay, extraPage.pageIndex)
                withContext(Dispatchers.Main.immediate) {
                    if (selectedEpochDayFlow.value == epochDay) {
                        resetAuthoritativeStrokes()
                        activePageSlotFlow.value = targetSlot
                        pendingPageScrollSlotFlow.value = targetSlot
                        drawingControlsFlow.update { it.copy(undoStack = emptyList(), redoStack = emptyList()) }
                    }
                }
            } finally {
                deletedExtraPages.remove(key)
            }
        }
    }

    fun onAddMediaAttachment(
        targetEpochDay: Long,
        targetPageIndex: Int,
        type: MediaType,
        filePath: String,
        thumbnailPath: String? = null,
    ) {
        viewModelScope.launch {
            mediaAttachmentRepository.addAttachment(
                MediaAttachment(
                    epochDay = targetEpochDay,
                    pageIndex = targetPageIndex,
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

    fun onDeleteMediaAttachment(item: MediaAttachment) {
        viewModelScope.launch {
            mediaAttachmentRepository.deleteAttachment(item)
        }
    }

    fun onSelectTemplate(template: PageTemplate) {
        val epochDay = selectedEpochDayFlow.value
        viewModelScope.launch {
            dailyPageRepository.updateTemplate(epochDay, template.id)
        }
    }

    fun onBackgroundImageChanged(targetEpochDay: Long, imagePath: String?) {
        viewModelScope.launch {
            dailyPageRepository.updateBackgroundImage(targetEpochDay, imagePath)
        }
    }

    fun onImportCapturedMedia(
        target: DailyPageCameraTarget,
        uri: Uri,
        tempFilePath: String?,
        targetEpochDay: Long,
        targetPageIndex: Int,
    ) {
        mediaImportScope.launch {
            when (target) {
                DailyPageCameraTarget.PAGE_BACKGROUND -> {
                    runCameraImportWithCleanup(
                        tempFilePath = tempFilePath,
                        importMedia = {
                            LocalPhotoStorage.importPickedImage(appContext, uri, targetEpochDay)
                                ?.let { savedPath -> savedPath to listOf(savedPath) }
                        },
                        persistMedia = { savedPath ->
                            dailyPageRepository.updateBackgroundImage(targetEpochDay, savedPath)
                        },
                        deleteTempFile = { path -> LocalPhotoStorage.deleteLocalImage(appContext, path) },
                        deleteOrphanFiles = { paths ->
                            LocalPhotoStorage.deleteLocalFiles(appContext, *paths.toTypedArray())
                        },
                    )
                }

                DailyPageCameraTarget.NOTE_PHOTO -> {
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
                                    pageIndex = targetPageIndex,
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

                DailyPageCameraTarget.NOTE_VIDEO -> {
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
                                    pageIndex = targetPageIndex,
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

    private val editorSessionCounter = AtomicLong(0L)

    fun onImportSafAlarmSound(uri: Uri) {
        val sessionToken = editorSessionCounter.get()
        if (sessionToken <= 0L || !editorStateFlow.value.isVisible) return
        mediaImportScope.launch {
            val title = AlarmSoundPickerHelper.resolveSoundTitle(appContext, uri)
            val localPath = LocalPhotoStorage.importAlarmSound(appContext, uri)
            if (localPath != null) {
                val accepted = withContext(Dispatchers.Main.immediate) {
                    if (editorSessionCounter.get() == sessionToken && editorStateFlow.value.isVisible) {
                        onEditorSoundImported(localPath, title)
                        true
                    } else {
                        false
                    }
                }
                if (!accepted) {
                    LocalPhotoStorage.deleteLocalFiles(appContext, localPath)
                }
            } else {
                AlarmSoundPickerHelper.takePersistableReadPermission(appContext, uri)
                withContext(Dispatchers.Main.immediate) {
                    if (editorSessionCounter.get() == sessionToken && editorStateFlow.value.isVisible) {
                        onEditorSoundSelected(uri.toString(), title)
                    }
                }
            }
        }
    }

    fun onImportVoiceNoteAudios(
        uris: List<Uri>,
        targetEpochDay: Long,
        targetPageIndex: Int,
    ) {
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
                            pageIndex = targetPageIndex,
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

    fun onImportBackgroundPhoto(
        uri: Uri,
        targetEpochDay: Long,
    ) {
        mediaImportScope.launch {
            val savedPath = LocalPhotoStorage.importPickedImage(appContext, uri, targetEpochDay) ?: return@launch
            try {
                dailyPageRepository.updateBackgroundImage(targetEpochDay, savedPath)
            } catch (t: Throwable) {
                LocalPhotoStorage.deleteLocalFiles(appContext, savedPath)
                if (t is kotlinx.coroutines.CancellationException) throw t
            }
        }
    }

    fun onImportNotePhotos(
        uris: List<Uri>,
        targetEpochDay: Long,
        targetPageIndex: Int,
    ) {
        if (uris.isEmpty()) return
        mediaImportScope.launch {
            uris.forEach { uri ->
                val savedPath = LocalPhotoStorage.importNotePhoto(appContext, uri, targetEpochDay) ?: return@forEach
                try {
                    mediaAttachmentRepository.addAttachment(
                        MediaAttachment(
                            epochDay = targetEpochDay,
                            pageIndex = targetPageIndex,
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

    fun onImportNoteVideos(
        uris: List<Uri>,
        targetEpochDay: Long,
        targetPageIndex: Int,
    ) {
        if (uris.isEmpty()) return
        mediaImportScope.launch {
            uris.forEach { uri ->
                val imported = LocalPhotoStorage.importNoteVideo(appContext, uri, targetEpochDay) ?: return@forEach
                try {
                    mediaAttachmentRepository.addAttachment(
                        MediaAttachment(
                            epochDay = targetEpochDay,
                            pageIndex = targetPageIndex,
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

    fun onSelectFont(fontId: String?) {
        val epochDay = selectedEpochDayFlow.value
        viewModelScope.launch {
            dailyPageRepository.updateFontAsset(epochDay, fontId)
        }
    }

    fun onPageNoteTextChange(epochDay: Long, newText: String) {
        noteWriter.persistImmediately(epochDay = epochDay, pageIndex = 0, text = newText)
    }

    fun onExtraPageNoteTextChange(epochDay: Long, pageIndex: Int, newText: String) {
        if ((epochDay to pageIndex) in deletedExtraPages) return
        noteWriter.persistImmediately(epochDay = epochDay, pageIndex = pageIndex, text = newText)
    }

    fun flushPendingNotes() {
        noteWriter.flushAll()
    }

    override fun onCleared() {
        editorSessionCounter.set(-1L)
        val staleSounds = pendingImportedSoundPaths.toList()
        pendingImportedSoundPaths.clear()
        if (staleSounds.isNotEmpty()) {
            mediaImportScope.launch {
                staleSounds.forEach { taskRepository.deleteUnusedSoundFileIfOrphaned(it) }
            }
        }
        noteWriter.flushAll()
        super.onCleared()
    }

    companion object {
        internal const val NOTE_DEBOUNCE_MS = 450L
        internal const val KEY_SELECTED_DAY = "dailySelectedDay"
        internal const val KEY_PAGE_SLOT = "dailyPageSlot"

        internal fun restoreEpochDayFlow(
            savedStateHandle: SavedStateHandle,
            fallbackEpochDay: Long,
        ) = savedStateHandle.getMutableStateFlow(KEY_SELECTED_DAY, fallbackEpochDay)

        internal fun restorePageSlotFlow(
            savedStateHandle: SavedStateHandle,
        ) = savedStateHandle.getMutableStateFlow(KEY_PAGE_SLOT, 0)

        @OptIn(ExperimentalCoroutinesApi::class)
        private val notePersistScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(1),
        )

        @OptIn(ExperimentalCoroutinesApi::class)
        private val strokePersistScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(1),
        )
        private val strokePersistMutex = Mutex()

        @OptIn(ExperimentalCoroutinesApi::class)
        private val stickerPersistScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO.limitedParallelism(1),
        )
        private val stickerPersistMutex = Mutex()
        private val deletedStickerIds = Collections.synchronizedSet(HashSet<Long>())
        private val deletedExtraPages = Collections.synchronizedSet(HashSet<Pair<Long, Int>>())

        private val mediaImportScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO,
        )

        internal fun reorderTaskIds(
            ids: List<Long>,
            taskId: Long,
            moveUp: Boolean,
        ): List<Long>? {
            val index = ids.indexOf(taskId)
            if (index < 0) return null
            val targetIndex = if (moveUp) index - 1 else index + 1
            if (targetIndex !in ids.indices) return null
            return ids.toMutableList().apply {
                val moved = removeAt(index)
                add(targetIndex, moved)
            }
        }
    }

    fun onInputModeChange(mode: DailyPageInputMode) {
        drawingControlsFlow.update { it.copy(inputMode = mode) }
    }

    fun onSelectPenTool(tool: PenToolType) {
        drawingControlsFlow.update { current ->
            val nextColor = if (tool == PenToolType.HIGHLIGHTER &&
                current.activeColorArgb == MeworiPenPalette.DEFAULT_PEN_COLOR
            ) {
                MeworiPenPalette.DEFAULT_HIGHLIGHTER_COLOR
            } else {
                current.activeColorArgb
            }
            current.copy(
                activeTool = tool,
                activeWidthDp = tool.defaultWidthDp,
                activeColorArgb = nextColor,
            )
        }
    }

    fun onSelectPenColor(colorArgb: Long) {
        drawingControlsFlow.update { it.copy(activeColorArgb = colorArgb) }
    }

    fun onPenWidthChange(widthDp: Float) {
        drawingControlsFlow.update { it.copy(activeWidthDp = widthDp) }
    }

    fun onToggleEraseWholeStroke(enabled: Boolean) {
        drawingControlsFlow.update { it.copy(eraseWholeStroke = enabled) }
    }

    private fun persistStrokesForPage(
        epochDay: Long,
        pageIndex: Int,
        strokes: List<DrawingStroke>,
    ) {
        val key = epochDay to pageIndex
        val seq = strokeWriteSeq.incrementAndGet()
        authoritativeStrokePageKey = key
        authoritativePageStrokes = strokes
        authoritativeStrokeSeq = seq
        pendingStrokesFlow.update { it + (key to (seq to strokes)) }
        strokePersistScope.launch {
            var succeeded = false
            try {
                strokePersistMutex.withLock {
                    if (pageIndex == 0) {
                        pageDrawingRepository.saveStrokes(epochDay, strokes)
                    } else {
                        extraPageRepository.saveStrokes(epochDay, pageIndex, strokes)
                    }
                }
                succeeded = true
            } catch (_: Throwable) {
                pendingStrokesFlow.update { current ->
                    if (current[key]?.first == seq) current - key else current
                }
                withContext(Dispatchers.Main.immediate) {
                    if (authoritativeStrokeSeq == seq) {
                        resetAuthoritativeStrokes()
                    }
                }
            }
            if (succeeded) {
                viewModelScope.launch {
                    withTimeoutOrNull(2_000L) {
                        if (pageIndex == 0) {
                            pageDrawingRepository.observeStrokes(epochDay).first { it == strokes }
                        } else {
                            extraPageRepository.observeExtraPages(epochDay).first { pages ->
                                pages.firstOrNull { it.pageIndex == pageIndex }?.strokes == strokes
                            }
                        }
                    }
                    pendingStrokesFlow.update { current ->
                        if (current[key]?.first == seq) current - key else current
                    }
                }
            }
        }
    }

    fun onStrokeCompleted(stroke: DrawingStroke) {
        val (epochDay, pageIndex, previous) = currentStrokesForActivePage()
        val updated = previous + stroke
        drawingControlsFlow.update {
            it.copy(
                undoStack = (it.undoStack + listOf(previous)).takeLast(50),
                redoStack = emptyList(),
            )
        }
        persistStrokesForPage(epochDay, pageIndex, updated)
    }

    fun onEraseWholeStrokes(strokeIds: Set<Long>) {
        if (strokeIds.isEmpty()) return
        val (epochDay, pageIndex, previous) = currentStrokesForActivePage()
        val remaining = previous.filterNot { it.id in strokeIds }
        if (remaining.size == previous.size) return
        drawingControlsFlow.update {
            it.copy(
                undoStack = (it.undoStack + listOf(previous)).takeLast(50),
                redoStack = emptyList(),
            )
        }
        persistStrokesForPage(epochDay, pageIndex, remaining)
    }

    fun onUndoStroke() {
        val undoStack = drawingControlsFlow.value.undoStack
        if (undoStack.isEmpty()) return
        val (epochDay, pageIndex, currentStrokes) = currentStrokesForActivePage()
        val restored = undoStack.last()
        drawingControlsFlow.update {
            it.copy(
                undoStack = undoStack.dropLast(1),
                redoStack = (it.redoStack + listOf(currentStrokes)).takeLast(50),
            )
        }
        persistStrokesForPage(epochDay, pageIndex, restored)
    }

    fun onRedoStroke() {
        val redoStack = drawingControlsFlow.value.redoStack
        if (redoStack.isEmpty()) return
        val (epochDay, pageIndex, currentStrokes) = currentStrokesForActivePage()
        val restored = redoStack.last()
        drawingControlsFlow.update {
            it.copy(
                undoStack = (it.undoStack + listOf(currentStrokes)).takeLast(50),
                redoStack = redoStack.dropLast(1),
            )
        }
        persistStrokesForPage(epochDay, pageIndex, restored)
    }

    fun onAddSticker(asset: StickerAsset) {
        val state = uiState.value
        val activePageIndex = state.pageIndexForSlot(state.activePageSlot)
        viewModelScope.launch {
            stickerRepository.saveSticker(
                PlacedSticker(
                    epochDay = state.epochDay,
                    pageIndex = activePageIndex,
                    stickerId = asset.id,
                    normalizedX = 0.5f,
                    normalizedY = 0.45f,
                    scale = 1.0f,
                    rotationDegrees = 0f,
                    flipX = false,
                ),
            )
            userPreferencesDataStore.recordRecentSticker(asset.id)
        }
    }

    fun onPreviewStickerTransform(sticker: PlacedSticker) {
        val seq = stickerWriteSeq.incrementAndGet()
        pendingStickerPreviewFlow.update { it + (sticker.id to (seq to sticker)) }
    }

    fun onUpdateStickerTransform(sticker: PlacedSticker) {
        if (deletedStickerIds.contains(sticker.id)) return
        val seq = stickerWriteSeq.incrementAndGet()
        pendingStickerPreviewFlow.update { it + (sticker.id to (seq to sticker)) }
        stickerPersistScope.launch {
            var succeeded = false
            try {
                stickerPersistMutex.withLock {
                    if (deletedStickerIds.contains(sticker.id)) return@withLock
                    stickerRepository.saveSticker(sticker)
                    succeeded = true
                }
            } catch (_: Throwable) {
                pendingStickerPreviewFlow.update { current ->
                    if (current[sticker.id]?.first == seq) current - sticker.id else current
                }
            }
            if (succeeded) {
                viewModelScope.launch {
                    withTimeoutOrNull(2_000L) {
                        stickerRepository.observeStickers(sticker.epochDay).first { list ->
                            list.any { it == sticker }
                        }
                    }
                    pendingStickerPreviewFlow.update { current ->
                        if (current[sticker.id]?.first == seq) current - sticker.id else current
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

    fun onAddVoiceNote(
        targetEpochDay: Long,
        targetPageIndex: Int,
        title: String,
        filePath: String,
        durationMillis: Long,
    ) {
        viewModelScope.launch {
            voiceNoteRepository.addVoiceNote(
                VoiceNoteItem(
                    epochDay = targetEpochDay,
                    pageIndex = targetPageIndex,
                    title = title,
                    filePath = filePath,
                    durationMillis = durationMillis,
                ),
            )
        }
    }

    fun onDeleteVoiceNote(item: VoiceNoteItem) {
        viewModelScope.launch {
            voiceNoteRepository.deleteVoiceNote(item)
        }
    }

    fun onToggleTaskCompleted(task: TaskItem) {
        if (!task.effectiveCheckable) return
        val newCompleted = !task.isCompleted
        val currentEpochDay = selectedEpochDayFlow.value
        viewModelScope.launch {
            taskRepository.setTaskCompletedForDay(
                taskId = task.id,
                epochDay = currentEpochDay,
                completed = newCompleted,
            )
            if (!task.isRepeating) {
                if (newCompleted) {
                    alarmScheduler.cancelTaskAlarm(task.id)
                } else if (task.alarmEnabled) {
                    alarmScheduler.scheduleTaskAlarm(task.copy(isCompleted = false))
                }
            } else if (task.alarmEnabled && currentEpochDay >= LocalDate.now().toEpochDay()) {
                val fullTask = taskRepository.getTaskById(task.id) ?: task
                val todayEpoch = LocalDate.now().toEpochDay()
                val completedDays = taskRepository.getCompletedEpochDaysFrom(fullTask.id, todayEpoch)
                alarmScheduler.scheduleTaskAlarm(
                    task = fullTask,
                    completedEpochDays = completedDays,
                    cancelExistingSnooze = newCompleted && currentEpochDay == todayEpoch,
                )
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteTask(taskId: Long) {
        viewModelScope.launch {
            alarmScheduler.cancelTaskAlarm(taskId)
            taskRepository.deleteTask(taskId)
            editorStateFlow.update { current ->
                if (current.editingTaskId == taskId) TaskEditorState() else current
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteRepeatingTaskOccurrence(taskId: Long, epochDay: Long) {
        viewModelScope.launch {
            taskRepository.deleteRepeatingTaskOccurrence(taskId, epochDay)
            rescheduleRepeatingTaskAlarm(taskId)
            editorStateFlow.update { current ->
                if (current.editingTaskId == taskId) TaskEditorState() else current
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onDeleteRepeatingTaskFromDay(taskId: Long, fromEpochDay: Long) {
        viewModelScope.launch {
            taskRepository.deleteRepeatingTaskFromDay(taskId, fromEpochDay)
            rescheduleRepeatingTaskAlarm(taskId)
            editorStateFlow.update { current ->
                if (current.editingTaskId == taskId) TaskEditorState() else current
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    private suspend fun rescheduleRepeatingTaskAlarm(taskId: Long) {
        val updated = taskRepository.getTaskById(taskId)
        if (updated == null || !updated.alarmEnabled) {
            alarmScheduler.cancelTaskAlarm(taskId)
            return
        }
        val completedDays = taskRepository.getCompletedEpochDaysFrom(taskId, LocalDate.now().toEpochDay())
        alarmScheduler.scheduleTaskAlarm(
            task = updated,
            completedEpochDays = completedDays,
            cancelExistingSnooze = true,
        )
    }

    fun onOpenNewTaskEditor() {
        editorSessionCounter.incrementAndGet()
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorStateFlow.value = TaskEditorState(isVisible = true)
        viewModelScope.launch {
            val prefs = userPreferencesDataStore.preferencesFlow.first()
            val defaultUri = prefs.defaultAlarmSoundUri
            val defaultTitle = prefs.defaultAlarmSoundTitle
            if (defaultUri != null) {
                editorStateFlow.update { current ->
                    if (current.isVisible && current.editingTaskId == null && current.soundUri == null) {
                        current.copy(soundUri = defaultUri, soundTitle = defaultTitle)
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun onOpenEditTaskEditor(task: TaskItem) {
        editorSessionCounter.incrementAndGet()
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorStateFlow.value = TaskEditorState(
            isVisible = true,
            editingTaskId = task.id,
            title = task.title,
            notes = task.notes,
            itemType = task.itemType,
            isCheckable = task.effectiveCheckable,
            repeatRule = task.repeatRule,
            repeatDaysMask = SpecialDay.effectiveRepeatDaysMask(task.repeatRule, task.repeatDaysMask, task.epochDay),
            alarmEnabled = task.alarmEnabled,
            alarmHour = task.alarmHour ?: 9,
            alarmMinute = task.alarmMinute ?: 0,
            soundUri = task.soundUri,
            soundTitle = task.soundTitle,
            colorArgb = task.colorArgb,
            titleError = false,
        )
    }

    fun onDismissTaskEditor() {
        editorSessionCounter.incrementAndGet()
        cleanupPendingImportedSounds(keepSoundUri = null)
        editorStateFlow.value = TaskEditorState()
    }

    fun onEditorTitleChange(newTitle: String) {
        editorStateFlow.update { it.copy(title = newTitle, titleError = false) }
    }

    fun onEditorNotesChange(newNotes: String) {
        editorStateFlow.update { it.copy(notes = newNotes) }
    }

    fun onEditorItemTypeChange(itemType: PlanItemType) {
        editorStateFlow.update { current ->
            val nextCheckable = when (itemType) {
                PlanItemType.TASK -> true
                PlanItemType.REMINDER -> if (current.itemType == PlanItemType.TASK) false else current.isCheckable
            }
            val nextAlarm = if (itemType == PlanItemType.REMINDER && current.editingTaskId == null) {
                true
            } else {
                current.alarmEnabled
            }
            current.copy(
                itemType = itemType,
                isCheckable = nextCheckable,
                alarmEnabled = nextAlarm,
            )
        }
    }

    fun onEditorCheckableChange(checkable: Boolean) {
        editorStateFlow.update { current ->
            if (current.itemType == PlanItemType.TASK) current else current.copy(isCheckable = checkable)
        }
    }

    fun onEditorRepeatChange(repeat: SpecialDayRepeat) {
        val defaultBit = SpecialDay.bitFor(LocalDate.ofEpochDay(selectedEpochDayFlow.value).dayOfWeek)
        editorStateFlow.update { current ->
            val nextMask = when (repeat) {
                SpecialDayRepeat.WEEKLY -> if (current.repeatDaysMask != 0) current.repeatDaysMask else defaultBit
                SpecialDayRepeat.WEEKDAYS -> SpecialDay.MASK_WEEKDAYS
                SpecialDayRepeat.WEEKENDS -> SpecialDay.MASK_WEEKENDS
                else -> 0
            }
            current.copy(repeatRule = repeat, repeatDaysMask = nextMask)
        }
    }

    fun onEditorToggleRepeatDay(dayBit: Int) {
        val anchorEpochDay = selectedEpochDayFlow.value
        editorStateFlow.update { current ->
            val baseMask = SpecialDay.effectiveRepeatDaysMask(
                current.repeatRule,
                current.repeatDaysMask,
                anchorEpochDay,
            )
            val toggled = baseMask xor dayBit
            if (toggled == 0) current else current.copy(repeatDaysMask = toggled)
        }
    }

    fun onEditorAlarmEnabledChange(enabled: Boolean) {
        editorStateFlow.update { it.copy(alarmEnabled = enabled) }
    }

    fun onEditorAlarmTimeChange(hour: Int, minute: Int) {
        editorStateFlow.update {
            it.copy(alarmHour = hour, alarmMinute = minute, alarmEnabled = true)
        }
    }

    fun onEditorSoundImported(localPath: String, soundTitle: String) {
        pendingImportedSoundPaths += localPath
        onEditorSoundSelected(localPath, soundTitle)
    }

    fun onEditorSoundSelected(soundUri: String?, soundTitle: String?) {
        cleanupPendingImportedSounds(keepSoundUri = soundUri)
        editorStateFlow.update {
            it.copy(soundUri = soundUri, soundTitle = soundTitle)
        }
    }

    private fun cleanupPendingImportedSounds(keepSoundUri: String?) {
        val stale = pendingImportedSoundPaths.filter { it != keepSoundUri }
        if (stale.isEmpty()) return
        pendingImportedSoundPaths.removeAll(stale.toSet())
        viewModelScope.launch {
            stale.forEach { taskRepository.deleteUnusedSoundFileIfOrphaned(it) }
        }
    }

    fun onEditorColorChange(colorArgb: Long?) {
        editorStateFlow.update { it.copy(colorArgb = colorArgb) }
    }

    fun onSaveEditorTask() {
        if (isSavingTask) return
        val current = editorStateFlow.value
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorStateFlow.update { it.copy(titleError = true) }
            return
        }

        val epochDay = selectedEpochDayFlow.value
        val effectiveCheckable = current.itemType == PlanItemType.TASK || current.isCheckable
        editorSessionCounter.incrementAndGet()
        isSavingTask = true
        viewModelScope.launch {
            try {
                val existing = current.editingTaskId?.let { taskRepository.getTaskById(it) }
                val effectiveMask = if (current.repeatRule == SpecialDayRepeat.WEEKLY) {
                    SpecialDay.effectiveRepeatDaysMask(
                        SpecialDayRepeat.WEEKLY,
                        current.repeatDaysMask,
                        existing?.epochDay ?: epochDay,
                    )
                } else {
                    0
                }
                val taskToSave = if (existing != null) {
                    val effectiveRepeatEnd = if (current.repeatRule == SpecialDayRepeat.NONE) {
                        null
                    } else {
                        existing.repeatEndEpochDay?.takeIf { it >= existing.epochDay }
                    }
                    existing.copy(
                        title = trimmedTitle,
                        notes = current.notes.trim(),
                        itemType = current.itemType,
                        isCheckable = effectiveCheckable,
                        repeatRule = current.repeatRule,
                        repeatDaysMask = effectiveMask,
                        repeatEndEpochDay = effectiveRepeatEnd,
                        alarmEnabled = current.alarmEnabled,
                        alarmHour = if (current.alarmEnabled) current.alarmHour else null,
                        alarmMinute = if (current.alarmEnabled) current.alarmMinute else null,
                        soundUri = if (current.alarmEnabled) current.soundUri else null,
                        soundTitle = if (current.alarmEnabled) current.soundTitle else null,
                        colorArgb = current.colorArgb,
                    )
                } else {
                    TaskItem(
                        epochDay = epochDay,
                        title = trimmedTitle,
                        notes = current.notes.trim(),
                        itemType = current.itemType,
                        isCheckable = effectiveCheckable,
                        repeatRule = current.repeatRule,
                        repeatDaysMask = effectiveMask,
                        alarmEnabled = current.alarmEnabled,
                        alarmHour = if (current.alarmEnabled) current.alarmHour else null,
                        alarmMinute = if (current.alarmEnabled) current.alarmMinute else null,
                        soundUri = if (current.alarmEnabled) current.soundUri else null,
                        soundTitle = if (current.alarmEnabled) current.soundTitle else null,
                        colorArgb = current.colorArgb,
                    )
                }
                val savedId = taskRepository.saveTask(taskToSave)
                val effectiveId = if (taskToSave.id != 0L) toSaveIdOr(taskToSave.id, savedId) else savedId
                val finalTask = taskToSave.copy(id = effectiveId)
                if (finalTask.alarmEnabled && (finalTask.isRepeating || !finalTask.effectiveCheckable || !finalTask.isCompleted)) {
                    val completedDays = if (finalTask.isRepeating) {
                        taskRepository.getCompletedEpochDaysFrom(finalTask.id, LocalDate.now().toEpochDay())
                    } else {
                        emptySet()
                    }
                    alarmScheduler.scheduleTaskAlarm(
                        task = finalTask,
                        completedEpochDays = completedDays,
                        cancelExistingSnooze = true,
                    )
                } else {
                    alarmScheduler.cancelTaskAlarm(effectiveId)
                }
                pendingImportedSoundPaths.remove(finalTask.soundUri)
                cleanupPendingImportedSounds(keepSoundUri = finalTask.soundUri)
                editorStateFlow.value = TaskEditorState()
                MeworiWidgetProvider.requestUpdate(appContext)
            } finally {
                isSavingTask = false
            }
        }
    }

    private fun toSaveIdOr(existingId: Long, savedId: Long): Long = if (existingId != 0L) existingId else savedId

    fun onOpenNewSpecialDayEditor() {
        specialDayEditorFlow.value = SpecialDayEditorState(isVisible = true)
    }

    fun onOpenEditSpecialDayEditor(specialDay: SpecialDay) {
        specialDayEditorFlow.value = SpecialDayEditorState(
            isVisible = true,
            editingId = specialDay.id,
            anchorEpochDay = specialDay.epochDay,
            title = specialDay.title,
            categoryLabel = specialDay.categoryLabel,
            endEpochDay = specialDay.endEpochDay,
            repeatRule = specialDay.repeatRule,
            repeatDaysMask = SpecialDay.effectiveRepeatDaysMask(specialDay.repeatRule, specialDay.repeatDaysMask, specialDay.epochDay),
            remindMe = specialDay.remindMe,
            remindDaysBefore = specialDay.remindDaysBefore,
            remindHour = specialDay.remindHour,
            remindMinute = specialDay.remindMinute,
            colorArgb = specialDay.colorArgb,
            titleError = false,
        )
    }

    fun onDismissSpecialDayEditor() {
        specialDayEditorFlow.value = SpecialDayEditorState()
    }

    fun onSpecialDayTitleChange(newTitle: String) {
        specialDayEditorFlow.update { it.copy(title = newTitle, titleError = false) }
    }

    fun onSpecialDayCategoryLabelChange(label: String) {
        specialDayEditorFlow.update { it.copy(categoryLabel = label) }
    }

    fun onSpecialDayEndEpochDayChange(endEpochDay: Long?) {
        val startEpoch = specialDayEditorFlow.value.anchorEpochDay ?: selectedEpochDayFlow.value
        val sanitized = endEpochDay?.takeIf { it > startEpoch }
        specialDayEditorFlow.update { it.copy(endEpochDay = sanitized) }
    }

    fun onSpecialDayRepeatChange(repeat: SpecialDayRepeat) {
        specialDayEditorFlow.update { current ->
            val anchorEpochDay = current.anchorEpochDay ?: selectedEpochDayFlow.value
            val defaultBit = SpecialDay.bitFor(LocalDate.ofEpochDay(anchorEpochDay).dayOfWeek)
            val nextMask = when (repeat) {
                SpecialDayRepeat.WEEKLY -> if (current.repeatDaysMask != 0) current.repeatDaysMask else defaultBit
                SpecialDayRepeat.WEEKDAYS -> SpecialDay.MASK_WEEKDAYS
                SpecialDayRepeat.WEEKENDS -> SpecialDay.MASK_WEEKENDS
                else -> 0
            }
            current.copy(repeatRule = repeat, repeatDaysMask = nextMask)
        }
    }

    fun onSpecialDayToggleRepeatDay(dayBit: Int) {
        specialDayEditorFlow.update { current ->
            val anchorEpochDay = current.anchorEpochDay ?: selectedEpochDayFlow.value
            val baseMask = SpecialDay.effectiveRepeatDaysMask(
                current.repeatRule,
                current.repeatDaysMask,
                anchorEpochDay,
            )
            val toggled = baseMask xor dayBit
            if (toggled == 0) current else current.copy(repeatDaysMask = toggled)
        }
    }

    fun onSpecialDayRemindMeChange(remindMe: Boolean) {
        specialDayEditorFlow.update { it.copy(remindMe = remindMe) }
    }

    fun onSpecialDayDaysBeforeChange(days: Int) {
        specialDayEditorFlow.update { it.copy(remindDaysBefore = days) }
    }

    fun onSpecialDayRemindTimeChange(hour: Int, minute: Int) {
        specialDayEditorFlow.update { it.copy(remindHour = hour, remindMinute = minute) }
    }

    fun onSpecialDayColorChange(colorArgb: Long?) {
        specialDayEditorFlow.update { it.copy(colorArgb = colorArgb) }
    }

    fun onSaveSpecialDay() {
        if (isSavingSpecialDay) return
        val current = specialDayEditorFlow.value
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            specialDayEditorFlow.update { it.copy(titleError = true) }
            return
        }
        val cleanCategory = current.categoryLabel.trim().ifEmpty { appContext.getString(R.string.special_day_default_category) }

        val epochDay = selectedEpochDayFlow.value
        isSavingSpecialDay = true
        viewModelScope.launch {
            try {
                val existing = current.editingId?.let { specialDayRepository.getById(it) }
                val effectiveMask = if (current.repeatRule == SpecialDayRepeat.WEEKLY) {
                    SpecialDay.effectiveRepeatDaysMask(
                        SpecialDayRepeat.WEEKLY,
                        current.repeatDaysMask,
                        existing?.epochDay ?: epochDay,
                    )
                } else {
                    0
                }
                val toSave = if (existing != null) {
                    existing.copy(
                        title = trimmedTitle,
                        categoryLabel = cleanCategory,
                        endEpochDay = current.endEpochDay?.takeIf { it > existing.epochDay },
                        repeatRule = current.repeatRule,
                        repeatDaysMask = effectiveMask,
                        remindMe = current.remindMe,
                        remindDaysBefore = current.remindDaysBefore,
                        remindHour = current.remindHour,
                        remindMinute = current.remindMinute,
                        colorArgb = current.colorArgb,
                    )
                } else {
                    SpecialDay(
                        epochDay = epochDay,
                        endEpochDay = current.endEpochDay?.takeIf { it > epochDay },
                        title = trimmedTitle,
                        categoryLabel = cleanCategory,
                        repeatRule = current.repeatRule,
                        repeatDaysMask = effectiveMask,
                        remindMe = current.remindMe,
                        remindDaysBefore = current.remindDaysBefore,
                        remindHour = current.remindHour,
                        remindMinute = current.remindMinute,
                        colorArgb = current.colorArgb,
                    )
                }
                val savedId = specialDayRepository.save(toSave)
                val effectiveId = if (toSave.id != 0L) toSave.id else savedId
                alarmScheduler.scheduleSpecialDayReminders(toSave.copy(id = effectiveId))
                specialDayEditorFlow.value = SpecialDayEditorState()
                MeworiWidgetProvider.requestUpdate(appContext)
            } finally {
                isSavingSpecialDay = false
            }
        }
    }

    fun onDeleteSpecialDay(id: Long) {
        viewModelScope.launch {
            alarmScheduler.cancelSpecialDayReminders(id)
            specialDayRepository.delete(id)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onMoveTaskToTomorrow(task: TaskItem) {
        if (task.id <= 0L || task.isRepeating) return
        val todayEpoch = LocalDate.now().toEpochDay()
        val targetEpochDay = if (task.epochDay <= todayEpoch) todayEpoch + 1L else task.epochDay + 1L
        viewModelScope.launch {
            val updated = taskRepository.moveTaskToDay(task.id, targetEpochDay) ?: return@launch
            alarmScheduler.cancelTaskAlarm(updated.id)
            if (updated.alarmEnabled && (!updated.effectiveCheckable || !updated.isCompleted)) {
                alarmScheduler.scheduleTaskAlarm(updated)
            }
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }

    fun onMoveTaskOrder(taskId: Long, moveUp: Boolean) {
        val activeIds = uiState.value.tasks
            .filter { !(it.effectiveCheckable && it.isCompleted) }
            .map { it.id }
        val completedIds = uiState.value.tasks
            .filter { it.effectiveCheckable && it.isCompleted }
            .map { it.id }
        val reordered = reorderTaskIds(activeIds, taskId, moveUp) ?: return
        viewModelScope.launch {
            taskRepository.updateTaskSortOrders(reordered + completedIds)
            MeworiWidgetProvider.requestUpdate(appContext)
        }
    }
}
