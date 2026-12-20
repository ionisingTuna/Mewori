package com.mewori.app.feature.gallery

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mewori.app.R
import com.mewori.app.core.media.VoiceNotePlayer
import com.mewori.app.core.util.LocalBitmapCache
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.feature.dailypage.components.MediaPeekOverlay
import com.mewori.app.feature.dailypage.components.MediaViewerDialog
import com.mewori.app.feature.dailypage.components.PeekPreviewItem
import com.mewori.app.feature.dailypage.components.detectTapOrHoldPeek
import com.mewori.app.ui.components.ConfirmDeleteDialog
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGalleryScreen(
    onBackClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenDayClick: (Long) -> Unit,
    onOpenDiaryClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MediaGalleryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = MeworiThemeTokens.colors
    val haptic = LocalHapticFeedback.current
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val dateFormatter = remember(currentLocale) {
        DateTimeFormatter.ofPattern("d MMM yyyy", currentLocale)
    }

    val voicePlayer = remember { VoiceNotePlayer() }
    var playingVoiceNoteId by remember { mutableStateOf<Long?>(null) }
    var viewingMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    var pendingDeleteMedia by remember { mutableStateOf<MediaAttachment?>(null) }
    var pendingDeleteVoice by remember { mutableStateOf<VoiceNoteItem?>(null) }
    var peekingItem by remember { mutableStateOf<PeekPreviewItem?>(null) }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (playingVoiceNoteId != null) {
            voicePlayer.stop()
            playingVoiceNoteId = null
        }
        peekingItem = null
    }

    DisposableEffect(Unit) {
        onDispose { voicePlayer.stop() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.paperCream,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(id = R.string.gallery_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.inkPrimary,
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
                        IconButton(onClick = onSearchClick) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(id = R.string.cd_search),
                                tint = colors.inkPrimary,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = colors.paperCream,
                    ),
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = MediaGalleryFilter.entries,
                        key = { it.name },
                    ) { filter ->
                        val count = when (filter) {
                            MediaGalleryFilter.ALL -> uiState.photoCount + uiState.videoCount + uiState.audioCount
                            MediaGalleryFilter.PHOTOS -> uiState.photoCount
                            MediaGalleryFilter.VIDEOS -> uiState.videoCount
                            MediaGalleryFilter.AUDIO -> uiState.audioCount
                        }
                        val label = if (count > 0) {
                            "${stringResource(id = filter.labelRes)} ($count)"
                        } else {
                            stringResource(id = filter.labelRes)
                        }
                        FilterChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { viewModel.onSelectFilter(filter) },
                            label = { Text(text = label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.sakuraSoft,
                                selectedLabelColor = colors.sakuraDeep,
                            ),
                        )
                    }
                }

                if (uiState.isEmpty) {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = colors.paperSurface,
                        border = BorderStroke(1.dp, colors.paperLine),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(id = R.string.gallery_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary,
                            )
                            Text(
                                text = stringResource(id = R.string.gallery_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                } else {
                    val mediaRows = remember(uiState.mediaItems) {
                        uiState.mediaItems.chunked(2)
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "peek_hint") {
                            Text(
                                text = stringResource(id = R.string.peek_hold_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                            )
                        }

                        if (uiState.mediaItems.isNotEmpty()) {
                            if (uiState.selectedFilter == MediaGalleryFilter.ALL) {
                                item(key = "section_media") {
                                    Text(
                                        text = stringResource(id = R.string.gallery_section_photos_videos),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.inkPrimary,
                                    )
                                }
                            }
                            items(
                                items = mediaRows,
                                key = { row -> "row_${row.first().id}" },
                            ) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    rowItems.forEach { media ->
                                        GalleryMediaCard(
                                            attachment = media,
                                            dateLabel = LocalDate.ofEpochDay(media.epochDay).format(dateFormatter),
                                            onTap = { viewingMedia = media },
                                            onDelete = { pendingDeleteMedia = media },
                                            onPeekStart = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                peekingItem = PeekPreviewItem.Media(media)
                                            },
                                            onPeekEnd = { peekingItem = null },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (uiState.voiceNotes.isNotEmpty()) {
                            item(key = "section_audio") {
                                Text(
                                    text = stringResource(id = R.string.gallery_section_voice_notes),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.inkPrimary,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            items(
                                items = uiState.voiceNotes,
                                key = { "voice_${it.id}" },
                            ) { voice ->
                                GalleryVoiceCard(
                                    voice = voice,
                                    dateLabel = LocalDate.ofEpochDay(voice.epochDay).format(dateFormatter),
                                    isPlaying = playingVoiceNoteId == voice.id,
                                    onTogglePlay = {
                                        if (playingVoiceNoteId == voice.id) {
                                            voicePlayer.stop()
                                            playingVoiceNoteId = null
                                        } else {
                                            val started = voicePlayer.play(voice.filePath) {
                                                playingVoiceNoteId = null
                                            }
                                            playingVoiceNoteId = if (started) voice.id else null
                                        }
                                    },
                                    onPeekStart = {
                                        if (playingVoiceNoteId != null) {
                                            voicePlayer.stop()
                                            playingVoiceNoteId = null
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        peekingItem = PeekPreviewItem.Voice(voice)
                                    },
                                    onPeekEnd = { peekingItem = null },
                                    onOpenDay = {
                                        if (voice.pageIndex < 0) {
                                            onOpenDiaryClick(voice.epochDay)
                                        } else {
                                            onOpenDayClick(voice.epochDay)
                                        }
                                    },
                                    onDelete = { pendingDeleteVoice = voice },
                                )
                            }
                        }
                    }
                }
            }
        }

        MediaPeekOverlay(item = peekingItem)
    }

    viewingMedia?.let { media ->
        val latest = uiState.mediaItems.firstOrNull { it.id == media.id } ?: media
        MediaViewerDialog(
            attachment = latest,
            onUpdateCaption = { caption -> viewModel.onUpdateMediaCaption(latest.id, caption) },
            onDismiss = { viewingMedia = null },
            onOpenDay = {
                if (latest.pageIndex < 0) {
                    onOpenDiaryClick(latest.epochDay)
                } else {
                    onOpenDayClick(latest.epochDay)
                }
            },
            onDelete = { viewModel.onDeleteMedia(latest) },
        )
    }

    pendingDeleteVoice?.let { voice ->
        ConfirmDeleteDialog(
            message = stringResource(id = R.string.confirm_delete_voice_note_message),
            onConfirm = {
                if (playingVoiceNoteId == voice.id) {
                    voicePlayer.stop()
                    playingVoiceNoteId = null
                }
                viewModel.onDeleteVoiceNote(voice)
                pendingDeleteVoice = null
            },
            onDismiss = { pendingDeleteVoice = null },
        )
    }

    pendingDeleteMedia?.let { media ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteMedia = null },
            containerColor = colors.paperSurface,
            title = {
                Text(
                    text = stringResource(id = R.string.cd_delete_media),
                    color = colors.inkPrimary,
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (viewingMedia?.id == media.id) {
                            viewingMedia = null
                        }
                        viewModel.onDeleteMedia(media)
                        pendingDeleteMedia = null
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
                    onClick = { pendingDeleteMedia = null },
                ) {
                    Text(
                        text = stringResource(id = R.string.action_cancel),
                        color = colors.inkSecondary,
                    )
                }
            },
        )
    }
}

@Composable
private fun GalleryMediaCard(
    attachment: MediaAttachment,
    dateLabel: String,
    onTap: () -> Unit,
    onDelete: () -> Unit,
    onPeekStart: () -> Unit,
    onPeekEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val previewPath = if (attachment.type == MediaType.VIDEO) {
        attachment.thumbnailPath
    } else {
        attachment.filePath
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, previewPath) {
        value = if (previewPath.isNullOrBlank()) {
            null
        } else {
            LocalBitmapCache.loadSampled(previewPath, 420)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
        shadowElevation = 2.dp,
        modifier = modifier.detectTapOrHoldPeek(
            key = "gallery_${attachment.id}",
            onTap = onTap,
            onPeekStart = onPeekStart,
            onPeekEnd = onPeekEnd,
        ),
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.sakuraSoft.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center,
            ) {
                val loaded = bitmap
                if (loaded != null) {
                    Image(
                        bitmap = loaded.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = if (attachment.type == MediaType.VIDEO) {
                            Icons.Outlined.Videocam
                        } else {
                            Icons.Outlined.PhotoLibrary
                        },
                        contentDescription = null,
                        tint = colors.sakuraDeep,
                        modifier = Modifier.size(32.dp),
                    )
                }

                if (attachment.type == MediaType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleFilled,
                            contentDescription = stringResource(id = R.string.cd_play_video),
                            tint = Color.White,
                            modifier = Modifier.size(38.dp),
                        )
                    }
                }

                Text(
                    text = stringResource(
                        id = if (attachment.pageIndex < 0) {
                            R.string.gallery_source_diary
                        } else {
                            R.string.gallery_source_notebook
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.sakuraDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(id = R.string.cd_delete_media),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            if (attachment.caption.isNotBlank()) {
                Text(
                    text = attachment.caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun GalleryVoiceCard(
    voice: VoiceNoteItem,
    dateLabel: String,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onPeekStart: () -> Unit,
    onPeekEnd: () -> Unit,
    onOpenDay: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MeworiThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = colors.paperSurface,
        border = BorderStroke(1.dp, colors.paperLine),
        modifier = Modifier
            .fillMaxWidth()
            .detectTapOrHoldPeek(
                key = "gallery_voice_${voice.id}",
                onTap = onTogglePlay,
                onPeekStart = onPeekStart,
                onPeekEnd = onPeekEnd,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(onClick = onTogglePlay) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        id = if (isPlaying) R.string.cd_stop_voice_note else R.string.cd_play_voice_note,
                    ),
                    tint = colors.sakuraDeep,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = voice.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sourceLabel = stringResource(
                    id = if (voice.pageIndex < 0) {
                        R.string.gallery_source_diary
                    } else {
                        R.string.gallery_source_notebook
                    },
                )
                val meta = if (voice.durationMillis > 0L) {
                    "$dateLabel • $sourceLabel • ${voice.formattedDuration}"
                } else {
                    "$dateLabel • $sourceLabel"
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.inkSecondary,
                )
            }
            IconButton(onClick = onOpenDay) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = stringResource(id = R.string.gallery_open_day),
                    tint = colors.sakuraDeep,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(id = R.string.action_delete),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
