package com.mewori.app.feature.dailypage

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.alarm.AlarmSoundPickerHelper
import com.mewori.app.core.media.PageTurnSoundPlayer
import com.mewori.app.core.media.VoiceNotePlayer
import com.mewori.app.core.media.VoiceRecordingService
import com.mewori.app.core.media.VoiceRecordingSession
import com.mewori.app.core.media.VoicePlaybackService
import com.mewori.app.core.media.VoicePlaybackSession
import com.mewori.app.core.permission.AlarmPermissionDialog
import com.mewori.app.core.permission.AlarmPermissionHelper
import com.mewori.app.core.util.AssetFontLoader
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.data.local.datastore.PageTurnStyle
import com.mewori.app.domain.model.DailyPageInputMode
import com.mewori.app.domain.model.ExtraPage
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.feature.dailypage.components.BlackCatCornerSticker
import com.mewori.app.feature.dailypage.components.DrawingCanvasLayer
import com.mewori.app.feature.dailypage.components.DrawingToolbar
import com.mewori.app.feature.dailypage.components.MediaAttachmentsSection
import com.mewori.app.feature.dailypage.components.MediaPeekOverlay
import com.mewori.app.feature.dailypage.components.MediaViewerDialog
import com.mewori.app.feature.dailypage.components.NotebookNoteEditor
import com.mewori.app.feature.dailypage.components.NotebookPaperSurface
import com.mewori.app.feature.dailypage.components.PageStyleSheet
import com.mewori.app.feature.dailypage.components.PeekPreviewItem
import com.mewori.app.feature.dailypage.components.paperMetrics
import com.mewori.app.feature.dailypage.components.SpecialDayCountdownCard
import com.mewori.app.feature.dailypage.components.SpecialDayEditorDialog
import com.mewori.app.feature.dailypage.components.StickerCanvasLayer
import com.mewori.app.feature.dailypage.components.StickerControlBar
import com.mewori.app.feature.dailypage.components.StickerPickerSheet
import com.mewori.app.feature.dailypage.components.TaskEditorBottomSheet
import com.mewori.app.feature.dailypage.components.TaskRowItem
import com.mewori.app.feature.dailypage.components.TodoNotebookHeader
import com.mewori.app.feature.dailypage.components.VoiceNotesSection
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.components.RepeatingTaskDeleteDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

private enum class PendingCameraTarget {
    PAGE_BACKGROUND,
    NOTE_PHOTO,
    NOTE_VIDEO,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyPageScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DailyPageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showPermissionDialog by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showStickerSheet by remember { mutableStateOf(false) }
    var viewingMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    var peekingItem by remember { mutableStateOf<PeekPreviewItem?>(null) }
    var permissionStatus by remember { mutableStateOf(AlarmPermissionHelper.checkStatus(context)) }

    val pageTurnSoundPlayer = remember(context) { PageTurnSoundPlayer.get(context) }
    val recording by VoiceRecordingSession.active.collectAsStateWithLifecycle()
    val isRecording = recording != null
    val playback by VoicePlaybackSession.active.collectAsStateWithLifecycle()
    val voicePlayer = playback?.player
    val playingVoiceNoteId = playback?.voiceNoteId

    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingCameraPageIndex by rememberSaveable { mutableIntStateOf(0) }
    var pendingCameraTargetName by rememberSaveable { mutableStateOf(PendingCameraTarget.PAGE_BACKGROUND.name) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.onRefreshToday()
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        peekingItem = null
        viewModel.flushPendingNotes()
    }

    androidx.compose.runtime.DisposableEffect(viewModel) {
        onDispose {
            viewModel.flushPendingNotes()
        }
    }

    val initialPageSlot = uiState.activePageSlot.coerceIn(0, (uiState.totalPages - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(
        initialPage = initialPageSlot,
        pageCount = { uiState.totalPages },
    )
    var lastSettledPage by remember { mutableIntStateOf(initialPageSlot) }
    var lastEpochDay by remember { mutableLongStateOf(uiState.epochDay) }
    var selectedStickerId by remember { mutableStateOf<Long?>(null) }
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val hasSelectedSticker = selectedStickerId != null && !isImeVisible

    LaunchedEffect(uiState.activePageSlot, uiState.drawingState.inputMode, uiState.epochDay) {
        selectedStickerId = null
    }
    LaunchedEffect(isImeVisible) {
        if (isImeVisible) {
            selectedStickerId = null
        }
    }

    LaunchedEffect(uiState.epochDay) {
        if (lastEpochDay != uiState.epochDay) {
            lastEpochDay = uiState.epochDay
            lastSettledPage = 0
            pagerState.scrollToPage(0)
            if (playingVoiceNoteId != null) {
                VoicePlaybackService.stop(context)
            }
        }
    }

    LaunchedEffect(uiState.activePageSlot, uiState.totalPages, uiState.isLoading) {
        if (uiState.isLoading) return@LaunchedEffect
        val target = uiState.activePageSlot.coerceIn(0, (uiState.totalPages - 1).coerceAtLeast(0))
        if (pagerState.currentPage != target && uiState.pendingPageScrollSlot == null) {
            lastSettledPage = target
            pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (settled != lastSettledPage) {
            if (lastEpochDay == uiState.epochDay && uiState.pageTurnSoundEnabled) {
                pageTurnSoundPlayer.play()
            }
            lastSettledPage = settled
            viewModel.onActivePageSlotChange(settled)
        }
    }

    LaunchedEffect(uiState.pendingPageScrollSlot, uiState.totalPages) {
        val pending = uiState.pendingPageScrollSlot ?: return@LaunchedEffect
        if (pending >= uiState.totalPages) return@LaunchedEffect
        if (pagerState.currentPage != pending) {
            pagerState.animateScrollToPage(pending)
        }
        viewModel.onConsumePendingPageScroll()
    }

    val availableFonts = remember(context) { AssetFontLoader.availableFonts(context) }
    val activeFontFamily = remember(uiState.page.fontAssetName) {
        AssetFontLoader.resolveFontFamily(context, uiState.page.fontAssetName)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        permissionStatus = AlarmPermissionHelper.checkStatus(context)
        if (permissionStatus.allGranted) {
            showPermissionDialog = false
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = AlarmSoundPickerHelper.extractRingtoneUri(result.data)
            if (uri != null) {
                scope.launch {
                    val title = withContext(Dispatchers.IO) {
                        AlarmSoundPickerHelper.resolveSoundTitle(context, uri)
                    }
                    viewModel.onEditorSoundSelected(uri.toString(), title)
                }
            }
        }
    }

    val safAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                scope.launch {
                    val title = withContext(Dispatchers.IO) {
                        AlarmSoundPickerHelper.resolveSoundTitle(context, uri)
                    }
                    val localPath = LocalPhotoStorage.importAlarmSound(context, uri)
                    if (localPath != null) {
                        viewModel.onEditorSoundImported(localPath, title)
                    } else {
                        AlarmSoundPickerHelper.takePersistableReadPermission(context, uri)
                        viewModel.onEditorSoundSelected(uri.toString(), title)
                    }
                }
            }
        }
    }

    val voiceNoteAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uris = AlarmSoundPickerHelper.extractPickedUris(result.data)
            if (uris.isNotEmpty()) {
                val targetEpochDay = uiState.epochDay
                val targetPageIndex = uiState.pageIndexForSlot(uiState.activePageSlot)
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
                                targetPageIndex = targetPageIndex,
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val targetEpochDay = uiState.epochDay
            scope.launch {
                val savedPath = LocalPhotoStorage.importPickedImage(context, uri, targetEpochDay)
                if (savedPath != null) {
                    viewModel.onBackgroundImageChanged(targetEpochDay, savedPath)
                }
            }
        }
    }

    val notePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetEpochDay = uiState.epochDay
            val targetPageIndex = uiState.pageIndexForSlot(uiState.activePageSlot)
            scope.launch {
                uris.forEach { uri ->
                    val savedPath = LocalPhotoStorage.importNotePhoto(context, uri, targetEpochDay)
                    if (savedPath != null) {
                        viewModel.onAddMediaAttachment(
                            targetEpochDay = targetEpochDay,
                            targetPageIndex = targetPageIndex,
                            type = MediaType.PHOTO,
                            filePath = savedPath,
                        )
                    }
                }
            }
        }
    }

    val noteVideoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val targetEpochDay = uiState.epochDay
            val targetPageIndex = uiState.pageIndexForSlot(uiState.activePageSlot)
            scope.launch {
                uris.forEach { uri ->
                    val imported = LocalPhotoStorage.importNoteVideo(context, uri, targetEpochDay)
                    if (imported != null) {
                        viewModel.onAddMediaAttachment(
                            targetEpochDay = targetEpochDay,
                            targetPageIndex = targetPageIndex,
                            type = MediaType.VIDEO,
                            filePath = imported.first,
                            thumbnailPath = imported.second,
                        )
                    }
                }
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUriString?.let { Uri.parse(it) }
        val tempFile = pendingCameraFilePath?.let { File(it) }
        val target = runCatching { PendingCameraTarget.valueOf(pendingCameraTargetName) }
            .getOrDefault(PendingCameraTarget.PAGE_BACKGROUND)
        val targetEpochDay = pendingCameraEpochDay ?: uiState.epochDay
        val targetPageIndex = pendingCameraPageIndex
        pendingCameraUriString = null
        pendingCameraFilePath = null
        pendingCameraEpochDay = null
        if (success && uri != null) {
            scope.launch {
                var attached = false
                var importedPaths: List<String?> = emptyList()
                try {
                    when (target) {
                        PendingCameraTarget.PAGE_BACKGROUND -> {
                            val savedPath = LocalPhotoStorage.importPickedImage(context, uri, targetEpochDay)
                            if (savedPath != null) {
                                importedPaths = listOf(savedPath)
                                viewModel.onBackgroundImageChanged(targetEpochDay, savedPath)
                                attached = true
                            }
                        }

                        PendingCameraTarget.NOTE_PHOTO -> {
                            val savedPath = LocalPhotoStorage.importNotePhoto(context, uri, targetEpochDay)
                            if (savedPath != null) {
                                importedPaths = listOf(savedPath)
                                viewModel.onAddMediaAttachment(
                                    targetEpochDay = targetEpochDay,
                                    targetPageIndex = targetPageIndex,
                                    type = MediaType.PHOTO,
                                    filePath = savedPath,
                                )
                                attached = true
                            }
                        }

                        PendingCameraTarget.NOTE_VIDEO -> Unit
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

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
    ) { success ->
        val uri = pendingCameraUriString?.let { Uri.parse(it) }
        val tempFile = pendingCameraFilePath?.let { File(it) }
        val targetEpochDay = pendingCameraEpochDay ?: uiState.epochDay
        val targetPageIndex = pendingCameraPageIndex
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
                        viewModel.onAddMediaAttachment(
                            targetEpochDay = targetEpochDay,
                            targetPageIndex = targetPageIndex,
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

    fun launchCameraForTarget(target: PendingCameraTarget) {
        pendingCameraTargetName = target.name
        pendingCameraEpochDay = uiState.epochDay
        pendingCameraPageIndex = uiState.pageIndexForSlot(uiState.activePageSlot)
        pendingCameraFilePath?.let { stalePath ->
            scope.launch { LocalPhotoStorage.deleteLocalImage(context, stalePath) }
        }
        if (target == PendingCameraTarget.NOTE_VIDEO) {
            val (uri, file) = LocalPhotoStorage.createCameraVideoUri(context)
            pendingCameraUriString = uri.toString()
            pendingCameraFilePath = file.absolutePath
            captureVideoLauncher.launch(uri)
        } else {
            val (uri, file) = LocalPhotoStorage.createCameraCaptureUri(context)
            pendingCameraUriString = uri.toString()
            pendingCameraFilePath = file.absolutePath
            takePictureLauncher.launch(uri)
        }
    }

    val cameraDeniedMessage = stringResource(id = R.string.permission_camera_denied)
    val micDeniedMessage = stringResource(id = R.string.permission_microphone_denied)

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val target = runCatching { PendingCameraTarget.valueOf(pendingCameraTargetName) }
                .getOrDefault(PendingCameraTarget.PAGE_BACKGROUND)
            launchCameraForTarget(target)
        } else {
            android.widget.Toast.makeText(
                context,
                cameraDeniedMessage,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun requestCameraAndLaunch(target: PendingCameraTarget) {
        pendingCameraTargetName = target.name
        val hasCam = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCam) {
            launchCameraForTarget(target)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            VoiceRecordingService.start(context, uiState.epochDay, uiState.pageIndexForSlot(uiState.activePageSlot))
        } else {
            android.widget.Toast.makeText(
                context,
                micDeniedMessage,
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current
    val formattedDate = remember(uiState.date, currentLocale, calendarSystem) {
        MeworiDateFormatter.formatFullDateWithWeekday(uiState.date, calendarSystem, currentLocale)
    }

    val isDrawMode = uiState.drawingState.inputMode == DailyPageInputMode.DRAW
    var isEditingLocked by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteTask by remember { mutableStateOf<com.mewori.app.domain.model.TaskItem?>(null) }
    var pendingDeleteSpecialDayId by remember { mutableStateOf<Long?>(null) }
    var pendingDeleteVoice by remember { mutableStateOf<VoiceNoteItem?>(null) }
    var pendingDeleteMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(isEditingLocked) {
        if (isEditingLocked) {
            selectedStickerId = null
            focusManager.clearFocus()
            if (isDrawMode) {
                viewModel.onInputModeChange(DailyPageInputMode.TEXT)
            }
        }
    }
    LaunchedEffect(selectedStickerId) {
        if (selectedStickerId != null) {
            focusManager.clearFocus()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.paperCream,
        topBar = {
            val fontScale = LocalDensity.current.fontScale
            TopAppBar(
                title = {
                    Text(
                        text = formattedDate,
                        style = if (fontScale > 1.3f) {
                            MaterialTheme.typography.titleSmall
                        } else {
                            MaterialTheme.typography.titleMedium
                        },
                        color = colors.inkPrimary,
                        maxLines = 2,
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
                        IconButton(onClick = viewModel::onOpenNewSpecialDayEditor) {
                            Icon(
                                imageVector = Icons.Outlined.StarOutline,
                                contentDescription = stringResource(id = R.string.cd_add_special_day),
                                tint = colors.sakuraDeep,
                            )
                        }
                        IconButton(onClick = { showStickerSheet = true }) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEmotions,
                                contentDescription = stringResource(id = R.string.cd_stickers),
                                tint = colors.inkPrimary,
                            )
                        }
                    }
                    IconButton(onClick = { showStyleSheet = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = stringResource(id = R.string.cd_page_style),
                            tint = colors.inkPrimary,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.paperCream,
                ),
            )
        },
        floatingActionButton = {
            if (!isDrawMode && !isEditingLocked && uiState.activePageSlot == 0 && !hasSelectedSticker) {
                FloatingActionButton(
                    onClick = viewModel::onOpenNewTaskEditor,
                    containerColor = colors.sakuraDeep,
                    contentColor = colors.paperElevated,
                    shape = MaterialTheme.shapes.large,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(id = R.string.cd_add_task),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !isDrawMode,
                    onClick = { viewModel.onInputModeChange(DailyPageInputMode.TEXT) },
                    label = { Text(text = stringResource(id = R.string.mode_text)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.TextFields,
                            contentDescription = null,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.sakuraSoft,
                        selectedLabelColor = colors.sakuraDeep,
                        selectedLeadingIconColor = colors.sakuraDeep,
                    ),
                )
                FilterChip(
                    selected = isDrawMode,
                    enabled = !isEditingLocked,
                    onClick = { viewModel.onInputModeChange(DailyPageInputMode.DRAW) },
                    label = { Text(text = stringResource(id = R.string.mode_draw)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Brush,
                            contentDescription = null,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.sakuraSoft,
                        selectedLabelColor = colors.sakuraDeep,
                        selectedLeadingIconColor = colors.sakuraDeep,
                    ),
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = viewModel::onPreviousDay,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(id = R.string.cd_previous_day),
                        tint = colors.inkPrimary,
                    )
                }
                IconButton(
                    onClick = viewModel::onNextDay,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(id = R.string.cd_next_day),
                        tint = colors.inkPrimary,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.paperElevated,
                ) {
                    Text(
                        text = stringResource(
                            id = R.string.daily_page_indicator,
                            uiState.activePageSlot + 1,
                            uiState.totalPages,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                var showDeleteExtraPageDialog by remember { mutableStateOf(false) }
                if (uiState.activePageSlot > 0) {
                    IconButton(
                        onClick = { showDeleteExtraPageDialog = true },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(id = R.string.cd_delete_page),
                            tint = colors.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (showDeleteExtraPageDialog) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showDeleteExtraPageDialog = false },
                        containerColor = colors.paperSurface,
                        title = {
                            Text(
                                text = stringResource(id = R.string.page_delete_confirm_title),
                                color = colors.inkPrimary,
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(id = R.string.page_delete_confirm_message),
                                color = colors.inkSecondary,
                            )
                        },
                        confirmButton = {
                            androidx.compose.material3.TextButton(
                                onClick = {
                                    showDeleteExtraPageDialog = false
                                    viewModel.onDeleteActiveExtraPage()
                                },
                            ) {
                                Text(
                                    text = stringResource(id = R.string.action_delete),
                                    color = colors.alarmCoral,
                                )
                            }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(
                                onClick = { showDeleteExtraPageDialog = false },
                            ) {
                                Text(
                                    text = stringResource(id = R.string.action_cancel),
                                    color = colors.inkSecondary,
                                )
                            }
                        },
                    )
                }

                IconButton(
                    onClick = viewModel::onAddExtraPage,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
                        contentDescription = stringResource(id = R.string.cd_add_page),
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (isRecording && pagerState.currentPage != 0) {
                Surface(
                    onClick = { VoiceRecordingService.stop(context) },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.alarmCoral.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.voice_note_stop),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.alarmCoral,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val pageContent: @Composable (Int, Modifier) -> Unit = { pageSlot, pageModifier ->
                    val pageIndex = uiState.pageIndexForSlot(pageSlot)
                    val pageStickers = remember(uiState.stickers, pageIndex) {
                        uiState.stickers.filter { it.pageIndex == pageIndex }
                    }
                    val pageMedia = remember(uiState.mediaAttachments, pageIndex) {
                        uiState.mediaAttachments.filter { it.pageIndex == pageIndex }
                    }
                    val pageStrokes = if (pageSlot == 0) {
                        uiState.mainPageStrokes
                    } else {
                        uiState.extraPages.getOrNull(pageSlot - 1)?.strokes ?: emptyList()
                    }
                    val isCurrentSlot = pageSlot == uiState.activePageSlot

                    NotebookPaperSurface(
                        template = uiState.pageTemplate,
                        backgroundImagePath = uiState.page.backgroundImageUri,
                        drawPaperPattern = false,
                        modifier = pageModifier.fillMaxSize(),
                    ) {
                        if (pageSlot == 0) {
                            val pageEpochDay = uiState.epochDay
                            MainDailyPageContent(
                                uiState = uiState,
                                pageMedia = pageMedia,
                                pageStickers = pageStickers,
                                activeFontFamily = activeFontFamily,
                                isDrawMode = isDrawMode,
                                isEditingLocked = isEditingLocked,
                                isCurrentSlot = isCurrentSlot,
                                isImeVisible = isImeVisible,
                                hasSelectedSticker = hasSelectedSticker,
                                selectedStickerId = if (isCurrentSlot) selectedStickerId else null,
                                onSelectedStickerIdChange = { id ->
                                    if (isCurrentSlot) selectedStickerId = id
                                },
                                onStickerTransformed = viewModel::onUpdateStickerTransform,
                                onDeleteSticker = viewModel::onDeleteSticker,
                                isRecording = isRecording,
                                playingVoiceNoteId = playingVoiceNoteId,
                                voicePlayer = voicePlayer,
                                onEditSpecialDay = viewModel::onOpenEditSpecialDayEditor,
                                onDeleteSpecialDay = { id -> pendingDeleteSpecialDayId = id },
                                onToggleTaskCompleted = { task ->
                                        if (uiState.pageTurnSoundEnabled && !task.isCompleted) {
                                            pageTurnSoundPlayer.playCheckComplete()
                                        }
                                        viewModel.onToggleTaskCompleted(task)
                                    },
                                onEditTask = viewModel::onOpenEditTaskEditor,
                                onDeleteTask = { id ->
                                    pendingDeleteTask = uiState.tasks.firstOrNull { it.id == id }
                                },
                                onMoveTaskUp = { taskId -> viewModel.onMoveTaskOrder(taskId, moveUp = true) },
                                onMoveTaskDown = { taskId -> viewModel.onMoveTaskOrder(taskId, moveUp = false) },
                                onMoveTaskToTomorrow = viewModel::onMoveTaskToTomorrow,
                                onToggleRecord = {
                                    if (isRecording) {
                                        VoiceRecordingService.stop(context)
                                    } else {
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO,
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) {
                                            VoiceRecordingService.start(context, uiState.epochDay, uiState.pageIndexForSlot(uiState.activePageSlot))
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                onAttachAudioFile = {
                                    voiceNoteAudioPickerLauncher.launch(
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
                                onPickNotePhoto = {
                                    notePhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                onPickNoteVideo = {
                                    noteVideoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                    )
                                },
                                onCaptureNotePhoto = { requestCameraAndLaunch(PendingCameraTarget.NOTE_PHOTO) },
                                onCaptureNoteVideo = { requestCameraAndLaunch(PendingCameraTarget.NOTE_VIDEO) },
                                onOpenMedia = { viewingMedia = it },
                                onUpdateMediaCaption = viewModel::onUpdateMediaCaption,
                                onDeleteMedia = { item -> pendingDeleteMedia = item },
                                onPeekMediaStart = { peekingItem = PeekPreviewItem.Media(it) },
                                onPeekVoiceStart = { item ->
                                    if (!isRecording) {
                                        if (playingVoiceNoteId != null) {
                                            VoicePlaybackService.stop(context)
                                        }
                                        peekingItem = PeekPreviewItem.Voice(item)
                                    }
                                },
                                onPeekEnd = { peekingItem = null },
                                onNoteTextChange = { text ->
                                    viewModel.onPageNoteTextChange(pageEpochDay, text)
                                },
                                pageStrokes = pageStrokes,
                                pageIndex = pageIndex,
                                onStrokeCompleted = viewModel::onStrokeCompleted,
                                onEraseWholeStrokes = viewModel::onEraseWholeStrokes,
                                onStrokeSound = { tool, isStart ->
                                    if (uiState.pageTurnSoundEnabled) {
                                        if (tool == com.mewori.app.domain.model.PenToolType.ERASER) {
                                            pageTurnSoundPlayer.playEraser(force = isStart)
                                        } else {
                                            pageTurnSoundPlayer.playPencil(force = isStart)
                                        }
                                    }
                                },
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = uiState.showCornerCat && !hasSelectedSticker && !isImeVisible,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 84.dp, bottom = 4.dp),
                            ) {
                                BlackCatCornerSticker(stickerId = uiState.cornerCatStickerId)
                            }
                        } else {
                            val extraPage = uiState.extraPages.getOrNull(pageSlot - 1)
                            if (extraPage != null) {
                                ExtraDailyPageContent(
                                    extraPage = extraPage,
                                    pageTemplate = uiState.pageTemplate,
                                    pageMedia = pageMedia,
                                    pageStickers = pageStickers,
                                    linkPreviewsEnabled = uiState.linkPreviewsEnabled,
                                    activeFontFamily = activeFontFamily,
                                    isDrawMode = isDrawMode,
                                    isEditingLocked = isEditingLocked,
                                    isCurrentSlot = isCurrentSlot,
                                    isImeVisible = isImeVisible,
                                    hasSelectedSticker = hasSelectedSticker,
                                    selectedStickerId = if (isCurrentSlot) selectedStickerId else null,
                                    onSelectedStickerIdChange = { id ->
                                        if (isCurrentSlot) selectedStickerId = id
                                    },
                                    onStickerTransformed = viewModel::onUpdateStickerTransform,
                                    onDeleteSticker = viewModel::onDeleteSticker,
                                    onPickNotePhoto = {
                                        notePhotoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                    onPickNoteVideo = {
                                        noteVideoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                                        )
                                    },
                                    onCaptureNotePhoto = { requestCameraAndLaunch(PendingCameraTarget.NOTE_PHOTO) },
                                    onCaptureNoteVideo = { requestCameraAndLaunch(PendingCameraTarget.NOTE_VIDEO) },
                                    onOpenMedia = { viewingMedia = it },
                                    onUpdateMediaCaption = viewModel::onUpdateMediaCaption,
                                    onDeleteMedia = { item -> pendingDeleteMedia = item },
                                    onPeekMediaStart = { peekingItem = PeekPreviewItem.Media(it) },
                                    onPeekEnd = { peekingItem = null },
                                    onNoteTextChange = { text ->
                                        viewModel.onExtraPageNoteTextChange(extraPage.epochDay, extraPage.pageIndex, text)
                                    },
                                    pageStrokes = pageStrokes,
                                    drawingState = uiState.drawingState,
                                    onStrokeCompleted = viewModel::onStrokeCompleted,
                                    onEraseWholeStrokes = viewModel::onEraseWholeStrokes,
                                    onStrokeSound = { tool, isStart ->
                                        if (uiState.pageTurnSoundEnabled) {
                                            if (tool == com.mewori.app.domain.model.PenToolType.ERASER) {
                                                pageTurnSoundPlayer.playEraser(force = isStart)
                                            } else {
                                                pageTurnSoundPlayer.playPencil(force = isStart)
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        val activePageSticker = if (!isDrawMode && !isEditingLocked && isCurrentSlot && !isImeVisible) {
                            pageStickers.firstOrNull { it.id == selectedStickerId }
                        } else {
                            null
                        }
                        if (activePageSticker != null) {
                            StickerControlBar(
                                sticker = activePageSticker,
                                onUpdate = viewModel::onUpdateStickerTransform,
                                onPreview = viewModel::onPreviewStickerTransform,
                                onDelete = {
                                    selectedStickerId = null
                                    viewModel.onDeleteSticker(activePageSticker.id)
                                },
                                onDone = { selectedStickerId = null },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                }

                when (uiState.pageTurnStyle) {
                    PageTurnStyle.HORIZONTAL_FLIP -> {
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !isDrawMode && !hasSelectedSticker,
                            modifier = Modifier.fillMaxSize(),
                        ) { pageSlot ->
                            val flipModifier = Modifier.graphicsLayer {
                                val pageOffset = pagerState.getOffsetDistanceInPages(pageSlot)
                                val clamped = pageOffset.coerceIn(-1f, 1f)
                                cameraDistance = 14f * density
                                rotationY = clamped * -22f
                                val scale = 1f - (abs(clamped) * 0.04f)
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - (abs(clamped) * 0.22f)
                                transformOrigin = TransformOrigin(
                                    pivotFractionX = if (clamped >= 0f) 0f else 1f,
                                    pivotFractionY = 0.5f,
                                )
                            }
                            pageContent(pageSlot, flipModifier)
                        }
                    }

                    PageTurnStyle.VERTICAL_SCROLL -> {
                        VerticalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            userScrollEnabled = !isDrawMode && !hasSelectedSticker,
                            modifier = Modifier.fillMaxSize(),
                        ) { pageSlot ->
                            val slideModifier = Modifier.graphicsLayer {
                                val pageOffset = pagerState.getOffsetDistanceInPages(pageSlot)
                                val clamped = pageOffset.coerceIn(-1f, 1f)
                                alpha = 1f - (abs(clamped) * 0.15f)
                            }
                            pageContent(pageSlot, slideModifier)
                        }
                    }
                }

                if (isDrawMode) {
                    DrawingToolbar(
                        activeTool = uiState.drawingState.activeTool,
                        activeColorArgb = uiState.drawingState.activeColorArgb,
                        activeWidthDp = uiState.drawingState.activeWidthDp,
                        eraseWholeStroke = uiState.drawingState.eraseWholeStroke,
                        canUndo = uiState.drawingState.canUndo,
                        canRedo = uiState.drawingState.canRedo,
                        onSelectTool = viewModel::onSelectPenTool,
                        onSelectColor = viewModel::onSelectPenColor,
                        onWidthChange = viewModel::onPenWidthChange,
                        onToggleEraseWholeStroke = viewModel::onToggleEraseWholeStroke,
                        onUndo = viewModel::onUndoStroke,
                        onRedo = viewModel::onRedoStroke,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    MediaPeekOverlay(item = peekingItem)
    }

    viewingMedia?.let { media ->
        val latestMedia = uiState.mediaAttachments.firstOrNull { it.id == media.id } ?: media
        MediaViewerDialog(
            attachment = latestMedia,
            onUpdateCaption = { caption -> viewModel.onUpdateMediaCaption(latestMedia.id, caption) },
            onDismiss = { viewingMedia = null },
        )
    }

    if (showStickerSheet) {
        StickerPickerSheet(
            recentStickerIds = uiState.recentStickerIds,
            onSelectSticker = { sticker ->
                if (uiState.pageTurnSoundEnabled) pageTurnSoundPlayer.playSoftPop()
                viewModel.onAddSticker(sticker)
            },
            onDismiss = { showStickerSheet = false },
        )
    }

    if (showStyleSheet) {
        PageStyleSheet(
            selectedTemplate = uiState.pageTemplate,
            hasBackgroundImage = !uiState.page.backgroundImageUri.isNullOrBlank(),
            selectedFontId = uiState.page.fontAssetName,
            availableFonts = availableFonts,
            onSelectTemplate = viewModel::onSelectTemplate,
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onTakeCameraPhoto = {
                requestCameraAndLaunch(PendingCameraTarget.PAGE_BACKGROUND)
            },
            onRemovePhoto = {
                viewModel.onBackgroundImageChanged(uiState.epochDay, null)
            },
            onSelectFont = viewModel::onSelectFont,
            onDismiss = { showStyleSheet = false },
        )
    }

    TaskEditorBottomSheet(
        state = uiState.editorState,
        onTitleChange = viewModel::onEditorTitleChange,
        onNotesChange = viewModel::onEditorNotesChange,
        onItemTypeChange = { type ->
            viewModel.onEditorItemTypeChange(type)
            if (type == com.mewori.app.domain.model.PlanItemType.REMINDER) {
                val status = AlarmPermissionHelper.checkStatus(context)
                permissionStatus = status
                if (!status.allGranted) {
                    showPermissionDialog = true
                }
            }
        },
        onCheckableChange = viewModel::onEditorCheckableChange,
        onRepeatChange = viewModel::onEditorRepeatChange,
        onToggleRepeatDay = viewModel::onEditorToggleRepeatDay,
        onAlarmEnabledChange = { enabled ->
            viewModel.onEditorAlarmEnabledChange(enabled)
            if (enabled) {
                val status = AlarmPermissionHelper.checkStatus(context)
                permissionStatus = status
                if (!status.allGranted) {
                    showPermissionDialog = true
                }
            }
        },
        onAlarmTimeChange = viewModel::onEditorAlarmTimeChange,
        onPickSystemRingtone = {
            ringtonePickerLauncher.launch(
                AlarmSoundPickerHelper.buildRingtonePickerIntent(context, uiState.editorState.soundUri),
            )
        },
        onPickDeviceAudio = {
            safAudioPickerLauncher.launch(
                AlarmSoundPickerHelper.buildSafAudioPickerIntent(),
            )
        },
        onResetSound = {
            viewModel.onEditorSoundSelected(null, null)
        },
        onColorChange = viewModel::onEditorColorChange,
        onSaveClick = {
            if (uiState.pageTurnSoundEnabled && uiState.editorState.title.isNotBlank()) {
                pageTurnSoundPlayer.playCheckComplete()
            }
            viewModel.onSaveEditorTask()
        },
        onDeleteClick = uiState.editorState.editingTaskId?.let { id ->
            {
                val target = uiState.tasks.firstOrNull { it.id == id }
                if (target != null && target.isRepeating) {
                    viewModel.onDismissTaskEditor()
                    pendingDeleteTask = target
                } else {
                    viewModel.onDeleteTask(id)
                }
            }
        },
        onDismiss = viewModel::onDismissTaskEditor,
        skipDeleteConfirm = uiState.editorState.editingTaskId?.let { id ->
            uiState.tasks.firstOrNull { it.id == id }?.isRepeating == true
        } ?: false,
    )

    pendingDeleteTask?.let { task ->
        if (task.isRepeating) {
            RepeatingTaskDeleteDialog(
                onDeleteOnlyThis = {
                    viewModel.onDeleteRepeatingTaskOccurrence(task.id, uiState.epochDay)
                    pendingDeleteTask = null
                },
                onDeleteThisAndFuture = {
                    viewModel.onDeleteRepeatingTaskFromDay(task.id, uiState.epochDay)
                    pendingDeleteTask = null
                },
                onDeleteEntireSeries = {
                    viewModel.onDeleteTask(task.id)
                    pendingDeleteTask = null
                },
                onDismiss = { pendingDeleteTask = null },
            )
        } else {
            ConfirmDeleteDialog(
                message = stringResource(id = R.string.confirm_delete_task_message),
                onConfirm = {
                    viewModel.onDeleteTask(task.id)
                    pendingDeleteTask = null
                },
                onDismiss = { pendingDeleteTask = null },
            )
        }
    }

    pendingDeleteSpecialDayId?.let { id ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_special_day_message),
            onConfirm = {
                viewModel.onDeleteSpecialDay(id)
                pendingDeleteSpecialDayId = null
            },
            onDismiss = { pendingDeleteSpecialDayId = null },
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

    pendingDeleteMedia?.let { media ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_media_message),
            onConfirm = {
                if (viewingMedia?.id == media.id) viewingMedia = null
                viewModel.onDeleteMediaAttachment(media)
                pendingDeleteMedia = null
            },
            onDismiss = { pendingDeleteMedia = null },
        )
    }

    SpecialDayEditorDialog(
        state = uiState.specialDayEditorState,
        startEpochDay = uiState.specialDayEditorState.anchorEpochDay ?: uiState.epochDay,
        onTitleChange = viewModel::onSpecialDayTitleChange,
        onCategoryLabelChange = viewModel::onSpecialDayCategoryLabelChange,
        onEndEpochDayChange = viewModel::onSpecialDayEndEpochDayChange,
        onRepeatChange = viewModel::onSpecialDayRepeatChange,
        onToggleRepeatDay = viewModel::onSpecialDayToggleRepeatDay,
        onRemindMeChange = { enabled ->
            viewModel.onSpecialDayRemindMeChange(enabled)
            if (enabled) {
                val status = AlarmPermissionHelper.checkStatus(context)
                permissionStatus = status
                if (!status.allGranted) {
                    showPermissionDialog = true
                }
            }
        },
        onDaysBeforeChange = viewModel::onSpecialDayDaysBeforeChange,
        onRemindTimeChange = viewModel::onSpecialDayRemindTimeChange,
        onColorChange = viewModel::onSpecialDayColorChange,
        onSave = {
            if (uiState.pageTurnSoundEnabled && uiState.specialDayEditorState.title.isNotBlank()) {
                pageTurnSoundPlayer.playCheckComplete()
            }
            viewModel.onSaveSpecialDay()
        },
        onDismiss = viewModel::onDismissSpecialDayEditor,
    )

    if (showPermissionDialog) {
        AlarmPermissionDialog(
            status = permissionStatus,
            onRequestNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenExactAlarmSettings = {
                AlarmPermissionHelper.openExactAlarmSettings(context)
            },
            onOpenFullScreenSettings = {
                AlarmPermissionHelper.openFullScreenIntentSettings(context)
            },
            onDismiss = {
                permissionStatus = AlarmPermissionHelper.checkStatus(context)
                showPermissionDialog = false
            },
        )
    }
}

@Composable
private fun MainDailyPageContent(
    uiState: DailyPageUiState,
    pageMedia: List<MediaAttachment>,
    pageStickers: List<com.mewori.app.domain.model.PlacedSticker>,
    activeFontFamily: FontFamily,
    isDrawMode: Boolean,
    isEditingLocked: Boolean,
    isCurrentSlot: Boolean,
    isImeVisible: Boolean,
    hasSelectedSticker: Boolean,
    selectedStickerId: Long?,
    onSelectedStickerIdChange: (Long?) -> Unit,
    onStickerTransformed: (com.mewori.app.domain.model.PlacedSticker) -> Unit,
    onDeleteSticker: (Long) -> Unit,
    isRecording: Boolean,
    playingVoiceNoteId: Long?,
    voicePlayer: VoiceNotePlayer?,
    onEditSpecialDay: (com.mewori.app.domain.model.SpecialDay) -> Unit,
    onDeleteSpecialDay: (Long) -> Unit,
    onToggleTaskCompleted: (com.mewori.app.domain.model.TaskItem) -> Unit,
    onEditTask: (com.mewori.app.domain.model.TaskItem) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onMoveTaskUp: (Long) -> Unit,
    onMoveTaskDown: (Long) -> Unit,
    onMoveTaskToTomorrow: (com.mewori.app.domain.model.TaskItem) -> Unit,
    onToggleRecord: () -> Unit,
    onAttachAudioFile: () -> Unit,
    onTogglePlay: (com.mewori.app.domain.model.VoiceNoteItem) -> Unit,
    onDeleteVoiceNote: (com.mewori.app.domain.model.VoiceNoteItem) -> Unit,
    onPickNotePhoto: () -> Unit,
    onPickNoteVideo: () -> Unit,
    onCaptureNotePhoto: () -> Unit,
    onCaptureNoteVideo: () -> Unit,
    onOpenMedia: (MediaAttachment) -> Unit,
    onUpdateMediaCaption: (Long, String) -> Unit,
    onDeleteMedia: (MediaAttachment) -> Unit,
    onPeekMediaStart: (MediaAttachment) -> Unit,
    onPeekVoiceStart: (com.mewori.app.domain.model.VoiceNoteItem) -> Unit,
    onPeekEnd: () -> Unit,
    onNoteTextChange: (String) -> Unit,
    pageStrokes: List<com.mewori.app.domain.model.DrawingStroke>,
    pageIndex: Int,
    onStrokeCompleted: (com.mewori.app.domain.model.DrawingStroke) -> Unit,
    onEraseWholeStrokes: (Set<Long>) -> Unit,
    onStrokeSound: (com.mewori.app.domain.model.PenToolType, Boolean) -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    val metrics = uiState.pageTemplate.paperMetrics()
    val scrollState = rememberScrollState()
    val configuration = LocalConfiguration.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportMinHeight = maxHeight
        var stablePaperMinHeight by remember(configuration.orientation) {
            mutableStateOf(viewportMinHeight)
        }
        LaunchedEffect(viewportMinHeight, isImeVisible) {
            if (!isImeVisible && viewportMinHeight > 0.dp) {
                stablePaperMinHeight = viewportMinHeight
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, enabled = !isDrawMode && !hasSelectedSticker),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = stablePaperMinHeight)
                    .padding(bottom = 180.dp),
            ) {
                uiState.specialDays.forEach { specialDay ->
                    SpecialDayCountdownCard(
                        specialDay = specialDay,
                        today = uiState.today,
                        onEditClick = { onEditSpecialDay(specialDay) },
                        onDeleteClick = { onDeleteSpecialDay(specialDay.id) },
                        modifier = Modifier.padding(start = metrics.contentStartPadding, end = 16.dp, top = 10.dp),
                    )
                }

                TodoNotebookHeader(
                    completedCount = uiState.completedTaskCount,
                    totalCount = uiState.checkableTaskCount,
                    startPadding = metrics.contentStartPadding,
                )

                if (uiState.tasks.isEmpty() && !uiState.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = metrics.textStartPadding, end = 24.dp, top = 12.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.daily_page_tasks_empty),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = activeFontFamily,
                            ),
                            color = colors.inkMuted,
                        )
                    }
                } else {
                    val activeTasks = remember(uiState.tasks) {
                        uiState.tasks.filter { !(it.effectiveCheckable && it.isCompleted) }
                    }
                    val moveToNextDayLabel = uiState.epochDay > uiState.today.toEpochDay()
                    uiState.tasks.forEach { task ->
                        val activeIndex = activeTasks.indexOfFirst { it.id == task.id }
                        TaskRowItem(
                            task = task,
                            onToggleCompleted = { onToggleTaskCompleted(task) },
                            onEditClick = { onEditTask(task) },
                            onDeleteClick = { onDeleteTask(task.id) },
                            canMoveUp = activeIndex > 0,
                            canMoveDown = activeIndex >= 0 && activeIndex < activeTasks.lastIndex,
                            onMoveUp = { onMoveTaskUp(task.id) },
                            onMoveDown = { onMoveTaskDown(task.id) },
                            onMoveToTomorrow = { onMoveTaskToTomorrow(task) },
                            moveToNextDayLabel = moveToNextDayLabel,
                            startPadding = metrics.contentStartPadding,
                        )
                    }
                }

                VoiceNotesSection(
                    voiceNotes = uiState.voiceNotes,
                    isRecording = isRecording,
                    playingVoiceNoteId = playingVoiceNoteId,
                    voicePlayer = voicePlayer,
                    onToggleRecord = onToggleRecord,
                    onAttachAudioFile = onAttachAudioFile,
                    onTogglePlay = onTogglePlay,
                    onDeleteVoiceNote = onDeleteVoiceNote,
                    contentPadding = PaddingValues(start = metrics.contentStartPadding, end = 16.dp, top = 8.dp),
                    onPeekStart = onPeekVoiceStart,
                    onPeekEnd = onPeekEnd,
                )

                MediaAttachmentsSection(
                    attachments = pageMedia,
                    onPickPhoto = onPickNotePhoto,
                    onPickVideo = onPickNoteVideo,
                    onCapturePhoto = onCaptureNotePhoto,
                    onCaptureVideo = onCaptureNoteVideo,
                    onOpenAttachment = onOpenMedia,
                    onUpdateCaption = onUpdateMediaCaption,
                    onDeleteAttachment = onDeleteMedia,
                    contentPadding = PaddingValues(start = metrics.contentStartPadding, end = 16.dp, top = 12.dp),
                    onPeekStart = onPeekMediaStart,
                    onPeekEnd = onPeekEnd,
                )

                NotebookNoteEditor(
                    pageKey = "main_${uiState.epochDay}",
                    persistedText = uiState.page.noteText,
                    isLoaded = !uiState.isLoading,
                    hintText = stringResource(id = R.string.daily_page_freeform_hint),
                    activeFontFamily = activeFontFamily,
                    enabled = !isDrawMode,
                    readOnly = isEditingLocked,
                    linkPreviewsEnabled = uiState.linkPreviewsEnabled,
                    template = uiState.pageTemplate,
                    minPaperHeight = 360.dp,
                    onPersistText = onNoteTextChange,
                )
            }

            AnimatedVisibility(
                visible = pageStickers.isNotEmpty() && !isImeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize(),
            ) {
                StickerCanvasLayer(
                    stickers = pageStickers,
                    isEditable = !isDrawMode && !isEditingLocked && isCurrentSlot,
                    onStickerTransformed = onStickerTransformed,
                    onDeleteSticker = onDeleteSticker,
                    externalSelectedStickerId = selectedStickerId,
                    onSelectedStickerIdChange = onSelectedStickerIdChange,
                    showControlBarInline = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            DrawingCanvasLayer(
                strokes = pageStrokes,
                isInteractive = isDrawMode && isCurrentSlot,
                activeTool = uiState.drawingState.activeTool,
                activeColorArgb = uiState.drawingState.activeColorArgb,
                activeStrokeWidthDp = uiState.drawingState.activeWidthDp,
                eraseWholeStroke = uiState.drawingState.eraseWholeStroke,
                onStrokeCompleted = onStrokeCompleted,
                onEraseWholeStrokes = onEraseWholeStrokes,
                canvasKey = "${uiState.epochDay}_$pageIndex",
                onStrokeSound = onStrokeSound,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
private fun ExtraDailyPageContent(
    extraPage: ExtraPage,
    pageTemplate: com.mewori.app.domain.model.PageTemplate,
    pageMedia: List<MediaAttachment>,
    pageStickers: List<com.mewori.app.domain.model.PlacedSticker>,
    linkPreviewsEnabled: Boolean,
    activeFontFamily: FontFamily,
    isDrawMode: Boolean,
    isEditingLocked: Boolean,
    isCurrentSlot: Boolean,
    isImeVisible: Boolean,
    hasSelectedSticker: Boolean,
    selectedStickerId: Long?,
    onSelectedStickerIdChange: (Long?) -> Unit,
    onStickerTransformed: (com.mewori.app.domain.model.PlacedSticker) -> Unit,
    onDeleteSticker: (Long) -> Unit,
    onPickNotePhoto: () -> Unit,
    onPickNoteVideo: () -> Unit,
    onCaptureNotePhoto: () -> Unit,
    onCaptureNoteVideo: () -> Unit,
    onOpenMedia: (MediaAttachment) -> Unit,
    onUpdateMediaCaption: (Long, String) -> Unit,
    onDeleteMedia: (MediaAttachment) -> Unit,
    onPeekMediaStart: (MediaAttachment) -> Unit,
    onPeekEnd: () -> Unit,
    onNoteTextChange: (String) -> Unit,
    pageStrokes: List<com.mewori.app.domain.model.DrawingStroke>,
    drawingState: DrawingUiState,
    onStrokeCompleted: (com.mewori.app.domain.model.DrawingStroke) -> Unit,
    onEraseWholeStrokes: (Set<Long>) -> Unit,
    onStrokeSound: (com.mewori.app.domain.model.PenToolType, Boolean) -> Unit,
) {
    val metrics = pageTemplate.paperMetrics()
    val scrollState = rememberScrollState()
    val configuration = LocalConfiguration.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportMinHeight = maxHeight
        var stablePaperMinHeight by remember(configuration.orientation) {
            mutableStateOf(viewportMinHeight)
        }
        LaunchedEffect(viewportMinHeight, isImeVisible) {
            if (!isImeVisible && viewportMinHeight > 0.dp) {
                stablePaperMinHeight = viewportMinHeight
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState, enabled = !isDrawMode && !hasSelectedSticker),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = stablePaperMinHeight)
                    .padding(bottom = 180.dp),
            ) {
                MediaAttachmentsSection(
                    attachments = pageMedia,
                    onPickPhoto = onPickNotePhoto,
                    onPickVideo = onPickNoteVideo,
                    onCapturePhoto = onCaptureNotePhoto,
                    onCaptureVideo = onCaptureNoteVideo,
                    onOpenAttachment = onOpenMedia,
                    onUpdateCaption = onUpdateMediaCaption,
                    onDeleteAttachment = onDeleteMedia,
                    contentPadding = PaddingValues(start = metrics.contentStartPadding, end = 16.dp, top = 12.dp),
                    onPeekStart = onPeekMediaStart,
                    onPeekEnd = onPeekEnd,
                )

                NotebookNoteEditor(
                    pageKey = "extra_${extraPage.epochDay}_${extraPage.pageIndex}",
                    persistedText = extraPage.noteText,
                    isLoaded = true,
                    hintText = stringResource(id = R.string.daily_page_extra_hint),
                    activeFontFamily = activeFontFamily,
                    enabled = !isDrawMode,
                    readOnly = isEditingLocked,
                    linkPreviewsEnabled = linkPreviewsEnabled,
                    template = pageTemplate,
                    minPaperHeight = 520.dp,
                    onPersistText = onNoteTextChange,
                )
            }

            AnimatedVisibility(
                visible = pageStickers.isNotEmpty() && !isImeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize(),
            ) {
                StickerCanvasLayer(
                    stickers = pageStickers,
                    isEditable = !isDrawMode && !isEditingLocked && isCurrentSlot,
                    onStickerTransformed = onStickerTransformed,
                    onDeleteSticker = onDeleteSticker,
                    externalSelectedStickerId = selectedStickerId,
                    onSelectedStickerIdChange = onSelectedStickerIdChange,
                    showControlBarInline = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            DrawingCanvasLayer(
                strokes = pageStrokes,
                isInteractive = isDrawMode && isCurrentSlot,
                activeTool = drawingState.activeTool,
                activeColorArgb = drawingState.activeColorArgb,
                activeStrokeWidthDp = drawingState.activeWidthDp,
                eraseWholeStroke = drawingState.eraseWholeStroke,
                onStrokeCompleted = onStrokeCompleted,
                onEraseWholeStrokes = onEraseWholeStrokes,
                canvasKey = "${extraPage.epochDay}_${extraPage.pageIndex}",
                onStrokeSound = onStrokeSound,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}
