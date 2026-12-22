package com.mewori.app.feature.diary

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmSoundPickerHelper
import com.mewori.app.core.media.VoicePlaybackService
import com.mewori.app.core.media.VoicePlaybackSession
import com.mewori.app.core.media.PageTurnSoundPlayer
import com.mewori.app.core.media.VoiceRecordingService
import com.mewori.app.core.media.VoiceRecordingSession
import com.mewori.app.core.util.AssetFontLoader
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.core.util.NoteDraftSync
import com.mewori.app.core.util.PendingSaveQueue
import com.mewori.app.data.local.datastore.DiaryPaperStyle
import com.mewori.app.domain.model.DailyMood
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.feature.dailypage.components.BlackCatCornerSticker
import com.mewori.app.feature.dailypage.components.LinkPreviewCards
import com.mewori.app.feature.dailypage.components.MediaAttachmentsSection
import com.mewori.app.feature.dailypage.components.MediaPeekOverlay
import com.mewori.app.feature.dailypage.components.MediaViewerDialog
import com.mewori.app.feature.dailypage.components.MoodSelectorBar
import com.mewori.app.feature.dailypage.components.PeekPreviewItem
import com.mewori.app.feature.dailypage.components.StickerCanvasLayer
import com.mewori.app.feature.dailypage.components.StickerControlBar
import com.mewori.app.feature.dailypage.components.StickerPickerSheet
import com.mewori.app.feature.dailypage.components.VoiceNotesSection
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class DiaryCameraMode {
    PHOTO,
    VIDEO,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DiaryEntryScreen(
    onBackClick: () -> Unit,
    onOpenPlannerDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DiaryEntryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val soundPlayer = remember(context) { PageTurnSoundPlayer.get(context) }
    val recording by VoiceRecordingSession.active.collectAsStateWithLifecycle()
    val isRecording = recording != null
    val playback by VoicePlaybackSession.active.collectAsStateWithLifecycle()
    val voicePlayer = playback?.player
    val playingVoiceNoteId = playback?.voiceNoteId
    var viewingMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    var peekingItem by remember { mutableStateOf<PeekPreviewItem?>(null) }
    var showReferencePicker by remember { mutableStateOf(false) }
    var showStickerSheet by remember { mutableStateOf(false) }
    var isEditingLocked by rememberSaveable { mutableStateOf(false) }
    var selectedDiaryStickerId by remember(uiState.epochDay) { mutableStateOf<Long?>(null) }
    var pendingDeleteMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    var pendingDeleteVoice by remember { mutableStateOf<VoiceNoteItem?>(null) }
    var pendingDeleteReferenceId by remember { mutableStateOf<Long?>(null) }
    var showDeleteExtraPageDialog by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val activePageStickers = uiState.activePageStickers
    val hasSelectedDiarySticker = !isEditingLocked && selectedDiaryStickerId != null &&
        activePageStickers.any { it.id == selectedDiaryStickerId }
    LaunchedEffect(isEditingLocked) {
        if (isEditingLocked) {
            selectedDiaryStickerId = null
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(selectedDiaryStickerId) {
        if (selectedDiaryStickerId != null) {
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            selectedDiaryStickerId = null
        }
    }
    LaunchedEffect(uiState.activePageSlot) {
        selectedDiaryStickerId = null
    }
    LaunchedEffect(activePageStickers.isEmpty()) {
        if (activePageStickers.isEmpty()) {
            selectedDiaryStickerId = null
        }
    }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingCameraModeName by rememberSaveable { mutableStateOf(DiaryCameraMode.PHOTO.name) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        peekingItem = null
    }

    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current
    val dayNumberText = remember(uiState.date, calendarSystem) {
        MeworiDateFormatter.formatDayNumber(uiState.date, calendarSystem)
    }
    val monthYearText = remember(uiState.date, currentLocale, calendarSystem) {
        MeworiDateFormatter.formatMonthYear(uiState.date, calendarSystem, currentLocale)
    }
    val weekdayText = remember(uiState.date, currentLocale) {
        MeworiDateFormatter.formatWeekdayFull(uiState.date, currentLocale)
    }
    val activeFontFamily = remember(uiState.defaultFontAssetName) {
        AssetFontLoader.resolveFontFamily(context, uiState.defaultFontAssetName)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetEpochDay = uiState.epochDay
            scope.launch {
                uris.forEach { uri ->
                    val savedPath = LocalPhotoStorage.importNotePhoto(context, uri, targetEpochDay)
                    if (savedPath != null) {
                        viewModel.onAddMedia(
                            targetEpochDay = targetEpochDay,
                            type = MediaType.PHOTO,
                            filePath = savedPath,
                        )
                    }
                }
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetEpochDay = uiState.epochDay
            scope.launch {
                uris.forEach { uri ->
                    val imported = LocalPhotoStorage.importNoteVideo(context, uri, targetEpochDay)
                    if (imported != null) {
                        viewModel.onAddMedia(
                            targetEpochDay = targetEpochDay,
                            type = MediaType.VIDEO,
                            filePath = imported.first,
                            thumbnailPath = imported.second,
                        )
                    }
                }
            }
        }
    }

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUriString?.let { Uri.parse(it) }
        val tempFile = pendingCameraFilePath?.let { File(it) }
        val targetEpochDay = pendingCameraEpochDay ?: uiState.epochDay
        pendingCameraUriString = null
        pendingCameraFilePath = null
        pendingCameraEpochDay = null
        if (success && uri != null) {
            scope.launch {
                var attached = false
                var importedPath: String? = null
                try {
                    val savedPath = LocalPhotoStorage.importNotePhoto(context, uri, targetEpochDay)
                    if (savedPath != null) {
                        importedPath = savedPath
                        viewModel.onAddMedia(
                            targetEpochDay = targetEpochDay,
                            type = MediaType.PHOTO,
                            filePath = savedPath,
                        )
                        attached = true
                    }
                } finally {
                    withContext(NonCancellable) {
                        LocalPhotoStorage.deleteLocalImage(context, tempFile?.absolutePath)
                        if (!attached && importedPath != null) {
                            LocalPhotoStorage.deleteLocalFiles(context, importedPath)
                        }
                    }
                }
            }
        } else {
            tempFile?.let { file ->
                scope.launch {
                    withContext(NonCancellable) {
                        LocalPhotoStorage.deleteLocalImage(context, file.absolutePath)
                    }
                }
            }
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
    ) { success ->
        val uri = pendingCameraUriString?.let { Uri.parse(it) }
        val tempFile = pendingCameraFilePath?.let { File(it) }
        val targetEpochDay = pendingCameraEpochDay ?: uiState.epochDay
        pendingCameraUriString = null
        pendingCameraFilePath = null
        pendingCameraEpochDay = null
        if (success && uri != null) {
            scope.launch {
                var attached = false
                var importedPaths: List<String?> = emptyList()
                try {
                    val imported = LocalPhotoStorage.importNoteVideo(context, uri, targetEpochDay)
                    if (imported != null) {
                        importedPaths = listOf(imported.first, imported.second)
                        viewModel.onAddMedia(
                            targetEpochDay = targetEpochDay,
                            type = MediaType.VIDEO,
                            filePath = imported.first,
                            thumbnailPath = imported.second,
                        )
                        attached = true
                    }
                } finally {
                    withContext(NonCancellable) {
                        LocalPhotoStorage.deleteLocalImage(context, tempFile?.absolutePath)
                        if (!attached && importedPaths.isNotEmpty()) {
                            LocalPhotoStorage.deleteLocalFiles(context, *importedPaths.toTypedArray())
                        }
                    }
                }
            }
        } else {
            tempFile?.let { file ->
                scope.launch {
                    withContext(NonCancellable) {
                        LocalPhotoStorage.deleteLocalImage(context, file.absolutePath)
                    }
                }
            }
        }
    }

    fun launchCamera(mode: DiaryCameraMode) {
        pendingCameraModeName = mode.name
        pendingCameraEpochDay = uiState.epochDay
        pendingCameraFilePath?.let { stalePath ->
            scope.launch { LocalPhotoStorage.deleteLocalImage(context, stalePath) }
        }
        if (mode == DiaryCameraMode.VIDEO) {
            val (uri, file) = LocalPhotoStorage.createCameraVideoUri(context)
            pendingCameraUriString = uri.toString()
            pendingCameraFilePath = file.absolutePath
            captureVideoLauncher.launch(uri)
        } else {
            val (uri, file) = LocalPhotoStorage.createCameraCaptureUri(context)
            pendingCameraUriString = uri.toString()
            pendingCameraFilePath = file.absolutePath
            takePhotoLauncher.launch(uri)
        }
    }

    val cameraDeniedMessage = stringResource(id = R.string.permission_camera_denied)
    val micDeniedMessage = stringResource(id = R.string.permission_microphone_denied)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val mode = runCatching { DiaryCameraMode.valueOf(pendingCameraModeName) }
                .getOrDefault(DiaryCameraMode.PHOTO)
            launchCamera(mode)
        } else {
            android.widget.Toast.makeText(
                context,
                cameraDeniedMessage,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun requestCamera(mode: DiaryCameraMode) {
        pendingCameraModeName = mode.name
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCamera(mode)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            VoiceRecordingService.start(context, uiState.epochDay, DiaryEntryViewModel.DIARY_MEDIA_PAGE_INDEX)
        } else {
            android.widget.Toast.makeText(
                context,
                micDeniedMessage,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val voiceAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = AlarmSoundPickerHelper.extractPickedUris(result.data)
            if (uris.isNotEmpty()) {
                val targetEpochDay = uiState.epochDay
                scope.launch {
                    uris.forEach { uri ->
                        val title = withContext(Dispatchers.IO) {
                            AlarmSoundPickerHelper.resolveSoundTitle(context, uri)
                        }
                        val copiedPath = LocalPhotoStorage.importAudioFile(context, uri, targetEpochDay)
                        if (copiedPath != null) {
                            val duration = withContext(Dispatchers.IO) {
                                LocalPhotoStorage.extractAudioDurationMillis(copiedPath)
                            }
                            viewModel.onAddVoiceNote(
                                targetEpochDay = targetEpochDay,
                                title = title,
                                filePath = copiedPath,
                                durationMillis = duration,
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(showReferencePicker) {
        viewModel.onReferencePickerVisibilityChange(showReferencePicker)
    }

    val pageKey = uiState.epochDay
    val draftHolder = remember(pageKey) {
        DiaryDraftHolder(
            epochDay = pageKey,
            title = uiState.entry.title,
            content = uiState.entry.content,
            mood = uiState.entry.mood,
            dirty = false,
            onSave = viewModel::onSaveEntry,
        )
    }
    draftHolder.onSave = viewModel::onSaveEntry

    var localTitle by remember(pageKey) { mutableStateOf(uiState.entry.title) }
    var localContentValue by remember(pageKey) {
        mutableStateOf(
            TextFieldValue(
                text = uiState.entry.content,
                selection = TextRange(uiState.entry.content.length),
            ),
        )
    }
    val localContent = localContentValue.text
    var localMood by remember(pageKey) { mutableStateOf(uiState.entry.mood) }
    var hasLocalEdits by remember(pageKey) { mutableStateOf(false) }
    var hasHydratedPage by remember(pageKey) { mutableStateOf(!uiState.isLoading) }
    val pendingMainSaves = remember(pageKey) {
        PendingSaveQueue<DiaryPersistedSnapshot>(normalize = { it.normalizedForPersistence() })
    }
    var debouncedPreviewText by remember(pageKey) { mutableStateOf(uiState.entry.content) }
    val diaryBringIntoViewRequester = remember { BringIntoViewRequester() }
    var diaryBringIntoViewJob by remember(pageKey) { mutableStateOf<Job?>(null) }
    var diaryPendingEditScroll by remember(pageKey) { mutableStateOf(false) }

    LaunchedEffect(pageKey, uiState.entry.title, uiState.entry.content, uiState.entry.mood, uiState.isLoading) {
        if (uiState.isLoading) return@LaunchedEffect
        val incoming = DiaryPersistedSnapshot(
            title = uiState.entry.title,
            content = uiState.entry.content,
            mood = uiState.entry.mood,
        )
        val shouldApply = pendingMainSaves.shouldApplyIncoming(
            incoming = incoming,
            hasLocalEdits = hasLocalEdits,
            isDraftDirty = draftHolder.dirty,
        )
        if (shouldApply) {
            if (localTitle != uiState.entry.title) {
                localTitle = uiState.entry.title
            }
            localContentValue = NoteDraftSync.applyIncomingText(
                current = localContentValue,
                incomingText = uiState.entry.content,
                isInitialHydration = !hasHydratedPage,
            )
            hasHydratedPage = true
            localMood = uiState.entry.mood
            debouncedPreviewText = uiState.entry.content
            draftHolder.title = uiState.entry.title
            draftHolder.content = uiState.entry.content
            draftHolder.mood = uiState.entry.mood
            draftHolder.dirty = false
        }
    }

    val latestDraftHolder by rememberUpdatedState(draftHolder)
    val latestPendingMainSaves by rememberUpdatedState(pendingMainSaves)
    val latestPersistedMainSnapshot by rememberUpdatedState(
        DiaryPersistedSnapshot(
            title = uiState.entry.title,
            content = uiState.entry.content,
            mood = uiState.entry.mood,
        ),
    )

    var showDeleteEntryDialog by remember { mutableStateOf(false) }

    LaunchedEffect(pageKey, localTitle, localContent, localMood) {
        if (!hasLocalEdits) return@LaunchedEffect
        delay(350L)
        if (draftHolder.dirty) {
            pendingMainSaves.enqueueIfChanged(
                snapshot = DiaryPersistedSnapshot(
                    title = draftHolder.title,
                    content = draftHolder.content,
                    mood = draftHolder.mood,
                ),
                currentPersisted = latestPersistedMainSnapshot,
            )
            draftHolder.flushIfDirty()
        }
        hasLocalEdits = false
    }

    LaunchedEffect(pageKey, localContent) {
        if (localContent == debouncedPreviewText) return@LaunchedEffect
        delay(600L)
        debouncedPreviewText = localContent
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (latestDraftHolder.dirty) {
            latestPendingMainSaves.enqueueIfChanged(
                snapshot = DiaryPersistedSnapshot(
                    title = latestDraftHolder.title,
                    content = latestDraftHolder.content,
                    mood = latestDraftHolder.mood,
                ),
                currentPersisted = latestPersistedMainSnapshot,
            )
            latestDraftHolder.flushIfDirty()
            hasLocalEdits = false
        }
    }

    DisposableEffect(pageKey) {
        onDispose {
            draftHolder.flushIfDirty()
        }
    }

    val activeExtraPage = uiState.activeExtraPage()
    val extraPageKey = activeExtraPage?.let { "${it.epochDay}_${it.pageIndex}" }
    val extraDraftHolder = remember(extraPageKey) {
        activeExtraPage?.let { extra ->
            DiaryExtraPageDraftHolder(
                epochDay = extra.epochDay,
                pageIndex = extra.pageIndex,
                content = extra.content,
                dirty = false,
                onSave = viewModel::onSaveExtraPageContent,
            )
        }
    }
    extraDraftHolder?.onSave = viewModel::onSaveExtraPageContent
    var extraContentValue by remember(extraPageKey) {
        val initial = activeExtraPage?.content.orEmpty()
        mutableStateOf(TextFieldValue(text = initial, selection = TextRange(initial.length)))
    }
    var extraHasLocalEdits by remember(extraPageKey) { mutableStateOf(false) }
    var extraHasHydrated by remember(extraPageKey) { mutableStateOf(true) }
    val extraPendingSaves = remember(extraPageKey) { PendingSaveQueue<String>() }
    val persistedExtraText = activeExtraPage?.content.orEmpty()

    val latestExtraDraftHolder by rememberUpdatedState(extraDraftHolder)
    val latestExtraPendingSaves by rememberUpdatedState(extraPendingSaves)
    val latestPersistedExtraText by rememberUpdatedState(persistedExtraText)

    LaunchedEffect(extraPageKey, persistedExtraText) {
        if (activeExtraPage == null || extraDraftHolder == null) return@LaunchedEffect
        val shouldApply = extraPendingSaves.shouldApplyIncoming(
            incoming = persistedExtraText,
            hasLocalEdits = extraHasLocalEdits,
            isDraftDirty = extraDraftHolder.dirty,
        )
        if (shouldApply) {
            extraContentValue = NoteDraftSync.applyIncomingText(
                current = extraContentValue,
                incomingText = persistedExtraText,
                isInitialHydration = !extraHasHydrated,
            )
            extraHasHydrated = true
            extraDraftHolder.content = persistedExtraText
            extraDraftHolder.dirty = false
        }
    }

    LaunchedEffect(extraPageKey, extraContentValue.text) {
        if (activeExtraPage == null || extraDraftHolder == null || !extraHasLocalEdits) return@LaunchedEffect
        delay(350L)
        if (extraDraftHolder.dirty) {
            extraPendingSaves.enqueueIfChanged(extraDraftHolder.content, latestPersistedExtraText)
            extraDraftHolder.flushIfDirty()
        }
        extraHasLocalEdits = false
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        val holder = latestExtraDraftHolder
        if (holder != null && holder.dirty) {
            latestExtraPendingSaves.enqueueIfChanged(holder.content, latestPersistedExtraText)
            holder.flushIfDirty()
            extraHasLocalEdits = false
        }
    }

    DisposableEffect(extraPageKey) {
        onDispose {
            extraDraftHolder?.flushIfDirty()
        }
    }

    val wordCount = remember(localContent) {
        localContent.trim().split(DIARY_WHITESPACE_REGEX).count { it.isNotBlank() }
    }

    val scrollState = androidx.compose.runtime.key(uiState.epochDay) { rememberScrollState() }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.diary_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back),
                            tint = colors.inkPrimary,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { isEditingLocked = !isEditingLocked }) {
                        Icon(
                            imageVector = if (isEditingLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            contentDescription = stringResource(
                                id = if (isEditingLocked) R.string.cd_unlock_editing else R.string.cd_lock_editing,
                            ),
                            tint = if (isEditingLocked) colors.sakuraDeep else colors.inkPrimary,
                        )
                    }
                    if (!isEditingLocked) {
                        IconButton(onClick = { showStickerSheet = true }) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEmotions,
                                contentDescription = stringResource(id = R.string.diary_add_sticker),
                                tint = if (hasSelectedDiarySticker) colors.sakuraDeep else colors.inkPrimary,
                            )
                        }
                    }
                    IconButton(onClick = viewModel::onPreviousDay) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = stringResource(id = R.string.cd_previous_day),
                            tint = colors.inkPrimary,
                        )
                    }
                    IconButton(onClick = viewModel::onNextDay) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(id = R.string.cd_next_day),
                            tint = colors.inkPrimary,
                        )
                    }
                    if (uiState.hasPersistedEntry) {
                        IconButton(
                            onClick = { showDeleteEntryDialog = true },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(id = R.string.action_delete),
                                tint = colors.inkMuted,
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
        bottomBar = {
            val activeSticker = if (!isEditingLocked && !isImeVisible) {
                activePageStickers.firstOrNull { it.id == selectedDiaryStickerId }
            } else {
                null
            }
            if (activeSticker != null) {
                StickerControlBar(
                    sticker = activeSticker,
                    onUpdate = viewModel::onUpdateStickerTransform,
                    onPreview = viewModel::onPreviewStickerTransform,
                    onDelete = {
                        selectedDiaryStickerId = null
                        viewModel.onDeleteSticker(activeSticker.id)
                    },
                    onDone = { selectedDiaryStickerId = null },
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(
                    state = scrollState,
                    enabled = !hasSelectedDiarySticker,
                )
                .padding(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.paperSurface,
                border = BorderStroke(
                    width = 1.2.dp,
                    color = localMood?.let { Color(it.colorArgb).copy(alpha = 0.7f) } ?: colors.paperLine,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = dayNumberText,
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.sakuraDeep,
                        )
                        Column {
                            Text(
                                text = monthYearText,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = weekdayText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkSecondary,
                            )
                        }
                    }

                    localMood?.let { mood ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(mood.colorArgb).copy(alpha = 0.3f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(text = mood.emoji, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = stringResource(id = mood.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(id = R.string.diary_mood_prompt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                MoodSelectorBar(
                    selectedMoodId = localMood?.id,
                    onSelectMood = { mood ->
                        if (uiState.isLoading || isEditingLocked) return@MoodSelectorBar
                        if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                        localMood = mood
                        draftHolder.mood = mood
                        draftHolder.dirty = false
                        hasLocalEdits = false
                        pendingMainSaves.enqueue(
                            DiaryPersistedSnapshot(
                                title = localTitle,
                                content = localContent,
                                mood = mood,
                            ),
                        )
                        viewModel.onSaveEntry(localTitle, localContent, mood, targetEpochDay = pageKey)
                    },
                )
            }

            val diaryDensity = LocalDensity.current
            val diaryPaperStyle = uiState.diaryPaperStyle
            val diaryStepDp = when (diaryPaperStyle) {
                DiaryPaperStyle.LINED -> 34.dp
                DiaryPaperStyle.DOTTED -> 28.dp
                DiaryPaperStyle.PLAIN -> 24.dp
            }
            val diaryFontScale = diaryDensity.fontScale.coerceAtLeast(1f)
            val diaryScaledStepDp = diaryStepDp * diaryFontScale
            val diaryLineHeightSp = with(diaryDensity) { diaryScaledStepDp.toSp() }
            val diaryAlignedStyle = MaterialTheme.typography.bodyLarge.copy(
                fontFamily = activeFontFamily,
                color = colors.inkPrimary,
                lineHeight = diaryLineHeightSp,
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Bottom,
                    trim = LineHeightStyle.Trim.None,
                ),
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            )
            var diaryTextLayout by remember(uiState.epochDay, diaryPaperStyle) {
                mutableStateOf<TextLayoutResult?>(null)
            }
            var diaryHintLayout by remember(uiState.epochDay, diaryPaperStyle) {
                mutableStateOf<TextLayoutResult?>(null)
            }
            val diaryTextMeasurer = rememberTextMeasurer()
            val diaryMeasuredStepPx = remember(diaryAlignedStyle, diaryDensity) {
                val sample = diaryTextMeasurer.measure(
                    text = "A\nA",
                    style = diaryAlignedStyle,
                )
                if (sample.lineCount >= 2) {
                    (sample.getLineBaseline(1) - sample.getLineBaseline(0)).takeIf { it > 0f }
                } else {
                    null
                }
            }
            val nextDiaryPaperStyle = when (diaryPaperStyle) {
                DiaryPaperStyle.LINED -> DiaryPaperStyle.DOTTED
                DiaryPaperStyle.DOTTED -> DiaryPaperStyle.PLAIN
                DiaryPaperStyle.PLAIN -> DiaryPaperStyle.LINED
            }
            val diaryPaperStyleLabel = when (diaryPaperStyle) {
                DiaryPaperStyle.LINED -> stringResource(id = R.string.diary_paper_lined)
                DiaryPaperStyle.DOTTED -> stringResource(id = R.string.diary_paper_dotted)
                DiaryPaperStyle.PLAIN -> stringResource(id = R.string.diary_paper_plain)
            }

            if (uiState.extraPages.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (slot in 0 until uiState.totalPages) {
                            val selected = uiState.activePageSlot == slot
                            androidx.compose.material3.FilterChip(
                                selected = selected,
                                onClick = {
                                    if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                                    viewModel.onSelectPageSlot(slot)
                                },
                                label = {
                                    Text(
                                        text = stringResource(id = R.string.diary_page_tab, slot + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.sakuraSoft,
                                    selectedLabelColor = colors.sakuraDeep,
                                ),
                            )
                        }
                    }
                    if (!isEditingLocked) {
                        if (uiState.activePageSlot > 0) {
                            IconButton(onClick = { showDeleteExtraPageDialog = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(id = R.string.cd_delete_diary_page),
                                    tint = colors.alarmCoral,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        androidx.compose.material3.TextButton(
                            onClick = {
                                if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                                viewModel.onAddExtraPage()
                            },
                        ) {
                            Text(
                                text = stringResource(id = R.string.diary_add_page),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.sakuraDeep,
                            )
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = colors.notebookPaper,
                border = BorderStroke(1.1.dp, colors.notebookBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    // Subtle top-right bookmark ribbon echoing Mewori's notebook identity
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 18.dp)
                            .size(width = 20.dp, height = 28.dp)
                            .drawBehind {
                                val ribbon = Path().apply {
                                    moveTo(0f, 0f)
                                    lineTo(size.width, 0f)
                                    lineTo(size.width, size.height)
                                    lineTo(size.width / 2f, size.height * 0.76f)
                                    lineTo(0f, size.height)
                                    close()
                                }
                                drawPath(
                                    path = ribbon,
                                    color = colors.sakuraDeep.copy(alpha = 0.82f),
                                )
                            },
                    )

                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (localTitle.isEmpty()) {
                                    Text(
                                        text = stringResource(id = R.string.diary_title_hint),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = activeFontFamily,
                                        ),
                                        color = colors.inkMuted,
                                    )
                                }
                                BasicTextField(
                                    value = localTitle,
                                    onValueChange = {
                                        if (uiState.isLoading || isEditingLocked) return@BasicTextField
                                        hasLocalEdits = true
                                        localTitle = it
                                        draftHolder.title = it
                                        draftHolder.dirty = true
                                    },
                                    enabled = !uiState.isLoading,
                                    readOnly = isEditingLocked,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = activeFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.inkPrimary,
                                    ),
                                    cursorBrush = SolidColor(colors.sakuraDeep),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                                        viewModel.onDiaryPaperStyleChange(nextDiaryPaperStyle)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.sakuraSoft.copy(alpha = 0.72f),
                                ) {
                                    Text(
                                        text = diaryPaperStyleLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = colors.sakuraDeep,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.notebookRule)

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 238.dp)
                                .drawBehind {
                                    if (diaryPaperStyle == DiaryPaperStyle.PLAIN) return@drawBehind
                                    val stepPx = diaryScaledStepDp.toPx()
                                    val effectiveStepPx = diaryMeasuredStepPx ?: stepPx
                                    val baselineGapPx = 3.dp.toPx()
                                    val strokePx = 1.dp.toPx()
                                    val activeTextForLines = if (activeExtraPage != null) {
                                        extraContentValue.text
                                    } else {
                                        localContent
                                    }
                                    val layout = if (activeTextForLines.isEmpty()) {
                                        diaryHintLayout ?: diaryTextLayout
                                    } else {
                                        diaryTextLayout
                                    }

                                    val lineYs = mutableListOf<Float>()
                                    if (layout != null && layout.lineCount > 0) {
                                        for (i in 0 until layout.lineCount) {
                                            lineYs += layout.getLineBaseline(i) + baselineGapPx
                                        }
                                        var nextY = lineYs.last() + effectiveStepPx
                                        while (nextY < size.height) {
                                            lineYs += nextY
                                            nextY += effectiveStepPx
                                        }
                                    } else {
                                        var y = effectiveStepPx
                                        while (y < size.height) {
                                            lineYs += y
                                            y += effectiveStepPx
                                        }
                                    }

                                    when (diaryPaperStyle) {
                                        DiaryPaperStyle.LINED -> {
                                            lineYs.forEach { y ->
                                                drawLine(
                                                    color = colors.notebookRule,
                                                    start = Offset(0f, y),
                                                    end = Offset(size.width, y),
                                                    strokeWidth = strokePx,
                                                )
                                            }
                                        }
                                        DiaryPaperStyle.DOTTED -> {
                                            val dotRadius = 1.4.dp.toPx()
                                            lineYs.forEach { y ->
                                                var x = stepPx * 0.5f
                                                while (x < size.width) {
                                                    drawCircle(
                                                        color = colors.notebookRule,
                                                        radius = dotRadius,
                                                        center = Offset(x, y),
                                                    )
                                                    x += stepPx
                                                }
                                            }
                                        }
                                        DiaryPaperStyle.PLAIN -> Unit
                                    }
                                },
                        ) {
                            val extraBottomPx = with(diaryDensity) { 72.dp.toPx() }
                            val selectionEdgeMarginPx = with(diaryDensity) { 56.dp.toPx() }
                            fun bringDiaryOffsetIntoView(
                                layout: TextLayoutResult,
                                offset: Int,
                                topMarginPx: Float,
                                bottomMarginPx: Float,
                            ) {
                                val safeOffset = offset.coerceIn(0, layout.layoutInput.text.length)
                                val cursorRect = runCatching { layout.getCursorRect(safeOffset) }.getOrNull() ?: return
                                val padded = Rect(
                                    left = cursorRect.left,
                                    top = (cursorRect.top - topMarginPx).coerceAtLeast(0f),
                                    right = cursorRect.right,
                                    bottom = cursorRect.bottom + bottomMarginPx,
                                )
                                diaryBringIntoViewJob?.cancel()
                                diaryBringIntoViewJob = scope.launch {
                                    diaryBringIntoViewRequester.bringIntoView(padded)
                                }
                            }

                            val currentFieldValue = if (activeExtraPage != null) extraContentValue else localContentValue
                            val currentHintText = if (activeExtraPage != null) {
                                stringResource(id = R.string.diary_extra_page_hint)
                            } else {
                                stringResource(id = R.string.diary_content_hint)
                            }
                            if (currentFieldValue.text.isEmpty()) {
                                Text(
                                    text = currentHintText,
                                    style = diaryAlignedStyle.copy(color = colors.inkMuted),
                                    onTextLayout = { diaryHintLayout = it },
                                )
                            }
                            BasicTextField(
                                value = currentFieldValue,
                                onValueChange = { updated ->
                                    if (uiState.isLoading || isEditingLocked) return@BasicTextField
                                    val previousText = currentFieldValue.text
                                    val previousSelection = currentFieldValue.selection
                                    val textChanged = updated.text != previousText
                                    if (activeExtraPage != null) {
                                        if (textChanged) {
                                            extraHasLocalEdits = true
                                            extraDraftHolder?.content = updated.text
                                            extraDraftHolder?.dirty = true
                                        }
                                        extraContentValue = updated
                                    } else {
                                        if (textChanged) {
                                            hasLocalEdits = true
                                            draftHolder.content = updated.text
                                            draftHolder.dirty = true
                                        }
                                        localContentValue = updated
                                    }

                                    if (textChanged && updated.selection.collapsed) {
                                        diaryPendingEditScroll = true
                                        diaryTextLayout?.let { layout ->
                                            if (updated.text.length <= layout.layoutInput.text.length) {
                                                bringDiaryOffsetIntoView(
                                                    layout = layout,
                                                    offset = updated.selection.end,
                                                    topMarginPx = 0f,
                                                    bottomMarginPx = extraBottomPx,
                                                )
                                                diaryPendingEditScroll = false
                                            }
                                        }
                                    } else if (!textChanged && updated.selection != previousSelection && !updated.selection.collapsed) {
                                        diaryTextLayout?.let { layout ->
                                            val activeOffset = if (updated.selection.start != previousSelection.start) {
                                                updated.selection.start
                                            } else {
                                                updated.selection.end
                                            }
                                            bringDiaryOffsetIntoView(
                                                layout = layout,
                                                offset = activeOffset,
                                                topMarginPx = selectionEdgeMarginPx,
                                                bottomMarginPx = selectionEdgeMarginPx,
                                            )
                                        }
                                    }
                                },
                                textStyle = diaryAlignedStyle,
                                enabled = !uiState.isLoading,
                                readOnly = isEditingLocked,
                                cursorBrush = SolidColor(colors.sakuraDeep),
                                onTextLayout = { layout ->
                                    diaryTextLayout = layout
                                    if (diaryPendingEditScroll && currentFieldValue.selection.collapsed) {
                                        diaryPendingEditScroll = false
                                        bringDiaryOffsetIntoView(
                                            layout = layout,
                                            offset = currentFieldValue.selection.end,
                                            topMarginPx = 0f,
                                            bottomMarginPx = extraBottomPx,
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 238.dp)
                                    .bringIntoViewRequester(diaryBringIntoViewRequester),
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = if (uiState.showCornerCat) 72.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val displayedWordCount = if (activeExtraPage != null) {
                                extraContentValue.text.trim().split(DIARY_WHITESPACE_REGEX).count { it.isNotBlank() }
                            } else {
                                wordCount
                            }
                            Text(
                                text = pluralStringResource(R.plurals.diary_word_count, displayedWordCount, displayedWordCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                            )

                            if (!isEditingLocked && uiState.extraPages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                                            viewModel.onAddExtraPage()
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.diary_add_page),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = colors.sakuraDeep,
                                    )
                                }
                            }

                            if (isEditingLocked) {
                                Text(
                                    text = stringResource(id = R.string.editing_locked_banner),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.sakuraDeep,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Render corner cat ABOVE the lined/dotted diary paper rules so lines never slice through it,
                    // and fade it out while the keyboard is open so it never overlaps the typing cursor.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = uiState.showCornerCat && !isImeVisible,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 2.dp),
                    ) {
                        BlackCatCornerSticker(
                            stickerId = uiState.cornerCatStickerId,
                            modifier = Modifier.size(width = 66.dp, height = 74.dp),
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = activePageStickers.isNotEmpty() && !isImeVisible,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.matchParentSize(),
                    ) {
                        StickerCanvasLayer(
                            stickers = activePageStickers,
                            isEditable = !isEditingLocked,
                            onStickerTransformed = viewModel::onUpdateStickerTransform,
                            onDeleteSticker = viewModel::onDeleteSticker,
                            externalSelectedStickerId = selectedDiaryStickerId,
                            onSelectedStickerIdChange = { selectedDiaryStickerId = it },
                            showControlBarInline = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            LinkPreviewCards(
                noteText = debouncedPreviewText,
                allowNetworkFetch = uiState.linkPreviewsEnabled,
                startPadding = 16.dp,
            )

            Surface(
                shape = MaterialTheme.shapes.large,
                color = colors.paperSurface,
                border = BorderStroke(1.dp, colors.paperLine),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.diary_memories_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    MediaAttachmentsSection(
                        attachments = uiState.mediaAttachments,
                        onPickPhoto = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onPickVideo = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                            )
                        },
                        onCapturePhoto = { requestCamera(DiaryCameraMode.PHOTO) },
                        onCaptureVideo = { requestCamera(DiaryCameraMode.VIDEO) },
                        onOpenAttachment = { viewingMedia = it },
                        onUpdateCaption = viewModel::onUpdateMediaCaption,
                        onDeleteAttachment = { item -> pendingDeleteMedia = item },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        onPeekStart = { peekingItem = PeekPreviewItem.Media(it) },
                        onPeekEnd = { peekingItem = null },
                    )

                    VoiceNotesSection(
                        voiceNotes = uiState.voiceNotes,
                        isRecording = isRecording,
                        playingVoiceNoteId = playingVoiceNoteId,
                        voicePlayer = voicePlayer,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        onPeekStart = { item ->
                            if (!isRecording) {
                                if (playingVoiceNoteId != null) {
                                    VoicePlaybackService.stop(context)
                                }
                                peekingItem = PeekPreviewItem.Voice(item)
                            }
                        },
                        onPeekEnd = { peekingItem = null },
                        onToggleRecord = {
                            if (isRecording) {
                                VoiceRecordingService.stop(context)
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    VoiceRecordingService.start(context, uiState.epochDay, DiaryEntryViewModel.DIARY_MEDIA_PAGE_INDEX)
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onAttachAudioFile = {
                            voiceAudioPickerLauncher.launch(
                                AlarmSoundPickerHelper.buildSafAudioPickerIntent(allowMultiple = true),
                            )
                        },
                        onTogglePlay = { item ->
                            if (playingVoiceNoteId == item.id) {
                                VoicePlaybackService.stop(context)
                            } else {
                                VoicePlaybackService.play(context, item.id, item.filePath)
                            }
                        },
                        onDeleteVoiceNote = { item -> pendingDeleteVoice = item },
                    )
                }
            }

            DiaryReferencesSection(
                outgoingReferences = uiState.outgoingReferences,
                incomingReferences = uiState.incomingReferences,
                onAddReferenceClick = { showReferencePicker = true },
                onOpenLinkedDay = { targetEpochDay ->
                    if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                    viewModel.onNavigateToDay(targetEpochDay)
                },
                onDeleteReference = { id -> pendingDeleteReferenceId = id },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onOpenPlannerDay(uiState.epochDay) },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.sakuraPink),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditNote,
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(id = R.string.diary_open_planner_day),
                        color = colors.sakuraDeep,
                    )
                }
            }
        }
    }

    MediaPeekOverlay(item = peekingItem)
    }

    viewingMedia?.let { media ->
        val latest = uiState.mediaAttachments.firstOrNull { it.id == media.id } ?: media
        MediaViewerDialog(
            attachment = latest,
            onUpdateCaption = { caption -> viewModel.onUpdateMediaCaption(latest.id, caption) },
            onDismiss = { viewingMedia = null },
        )
    }

    if (showStickerSheet) {
        StickerPickerSheet(
            recentStickerIds = uiState.recentStickerIds,
            onSelectSticker = { sticker ->
                if (uiState.pageTurnSoundEnabled) soundPlayer.playSoftPop()
                viewModel.onAddSticker(sticker)
                isEditingLocked = false
            },
            onDismiss = { showStickerSheet = false },
        )
    }

    pendingDeleteMedia?.let { media ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_media_message),
            onConfirm = {
                if (viewingMedia?.id == media.id) viewingMedia = null
                viewModel.onDeleteMedia(media)
                pendingDeleteMedia = null
            },
            onDismiss = { pendingDeleteMedia = null },
        )
    }

    pendingDeleteVoice?.let { voice ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_voice_note_message),
            onConfirm = {
                if (playingVoiceNoteId == voice.id) {
                    VoicePlaybackService.stop(context)
                }
                viewModel.onDeleteVoiceNote(voice)
                pendingDeleteVoice = null
            },
            onDismiss = { pendingDeleteVoice = null },
        )
    }

    pendingDeleteReferenceId?.let { refId ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_reference_message),
            onConfirm = {
                viewModel.onDeleteReference(refId)
                pendingDeleteReferenceId = null
            },
            onDismiss = { pendingDeleteReferenceId = null },
        )
    }

    if (showDeleteExtraPageDialog) {
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_extra_page_message),
            onConfirm = {
                showDeleteExtraPageDialog = false
                extraPendingSaves.clear()
                extraHasLocalEdits = false
                extraDraftHolder?.dirty = false
                viewModel.onDeleteActiveExtraPage()
            },
            onDismiss = { showDeleteExtraPageDialog = false },
        )
    }

    if (showDeleteEntryDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDeleteEntryDialog = false },
            containerColor = colors.paperSurface,
            title = {
                Text(
                    text = stringResource(id = R.string.diary_delete_confirm_title),
                    color = colors.inkPrimary,
                )
            },
            text = {
                Text(
                    text = stringResource(id = R.string.diary_delete_confirm_message),
                    color = colors.inkSecondary,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showDeleteEntryDialog = false
                        pendingMainSaves.clear()
                        extraPendingSaves.clear()
                        hasLocalEdits = false
                        extraHasLocalEdits = false
                        localTitle = ""
                        localContentValue = TextFieldValue("")
                        localMood = null
                        draftHolder.title = ""
                        draftHolder.content = ""
                        draftHolder.mood = null
                        draftHolder.dirty = false
                        extraDraftHolder?.dirty = false
                        viewModel.onDeleteEntry()
                    },
                ) {
                    Text(
                        text = stringResource(id = R.string.action_delete),
                        color = colors.alarmCoral,
                    )
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showDeleteEntryDialog = false }) {
                    Text(
                        text = stringResource(id = R.string.action_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
        )
    }

    if (showReferencePicker) {
        val alreadyLinked = remember(uiState.outgoingReferences) {
            uiState.outgoingReferences.map { it.linkedEpochDay }.toSet()
        }
        DiaryReferencePickerDialog(
            currentEpochDay = uiState.epochDay,
            linkableDays = uiState.linkableDays,
            alreadyLinkedEpochDays = alreadyLinked,
            onConfirm = { targetEpochDay, note ->
                viewModel.onAddReference(targetEpochDay, note)
                showReferencePicker = false
            },
            onDismiss = { showReferencePicker = false },
        )
    }
}

private val DIARY_WHITESPACE_REGEX = Regex("\\s+")

private class DiaryDraftHolder(
    val epochDay: Long,
    var title: String,
    var content: String,
    var mood: DailyMood?,
    var dirty: Boolean,
    var onSave: (String, String, DailyMood?, Long) -> Unit,
) {
    fun flushIfDirty() {
        if (dirty) {
            dirty = false
            onSave(title, content, mood, epochDay)
        }
    }
}

private class DiaryExtraPageDraftHolder(
    val epochDay: Long,
    val pageIndex: Int,
    var content: String,
    var dirty: Boolean,
    var onSave: (Long, Int, String) -> Unit,
) {
    fun flushIfDirty() {
        if (dirty) {
            dirty = false
            onSave(epochDay, pageIndex, content)
        }
    }
}
