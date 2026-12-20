package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.core.media.VoiceNotePlayer
import com.mewori.app.core.util.LocalPhotoStorage
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun VoiceNotesSection(
    voiceNotes: List<VoiceNoteItem>,
    isRecording: Boolean,
    playingVoiceNoteId: Long?,
    onToggleRecord: () -> Unit,
    onAttachAudioFile: () -> Unit,
    onTogglePlay: (VoiceNoteItem) -> Unit,
    onDeleteVoiceNote: (VoiceNoteItem) -> Unit,
    modifier: Modifier = Modifier,
    voicePlayer: VoiceNotePlayer? = null,
    contentPadding: PaddingValues = PaddingValues(start = 48.dp, end = 16.dp, top = 8.dp),
    onPeekStart: ((VoiceNoteItem) -> Unit)? = null,
    onPeekEnd: (() -> Unit)? = null,
) {
    val colors = MeworiThemeTokens.colors
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onToggleRecord,
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecording) colors.alarmCoral else colors.sakuraSoft,
                    contentColor = if (isRecording) colors.paperElevated else colors.sakuraDeep,
                ),
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        id = if (isRecording) R.string.voice_note_stop else R.string.voice_note_record,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            OutlinedButton(
                onClick = onAttachAudioFile,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, colors.paperLine),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AudioFile,
                    contentDescription = null,
                    tint = colors.sakuraDeep,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(id = R.string.voice_note_attach_audio),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        voiceNotes.forEach { item ->
            val isActive = playingVoiceNoteId == item.id
            VoiceNotePlayerCard(
                item = item,
                isActive = isActive,
                voicePlayer = voicePlayer,
                onTogglePlay = { onTogglePlay(item) },
                onDelete = { onDeleteVoiceNote(item) },
                onPeekStart = onPeekStart?.let { cb ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        cb(item)
                    }
                },
                onPeekEnd = onPeekEnd,
            )
        }
    }
}

@Composable
fun VoiceNotePlayerCard(
    item: VoiceNoteItem,
    isActive: Boolean,
    voicePlayer: VoiceNotePlayer?,
    onTogglePlay: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    subtitlePrefix: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    onPeekStart: (() -> Unit)? = null,
    onPeekEnd: (() -> Unit)? = null,
) {
    val colors = MeworiThemeTokens.colors
    var resolvedDurationMs by remember(item.id, item.durationMillis) {
        mutableLongStateOf(item.durationMillis)
    }
    LaunchedEffect(item.id, item.filePath, item.durationMillis) {
        if (item.durationMillis <= 0L) {
            val measured = withContext(Dispatchers.IO) {
                LocalPhotoStorage.extractAudioDurationMillis(item.filePath)
            }
            if (measured > 0L) {
                resolvedDurationMs = measured
            }
        }
    }

    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var isPaused by remember(item.id) { mutableStateOf(false) }
    var isDraggingSlider by remember(item.id) { mutableStateOf(false) }
    var sliderDragFraction by remember(item.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(isActive, voicePlayer) {
        if (!isActive || voicePlayer == null) {
            positionMs = 0L
            isPaused = false
            isDraggingSlider = false
            return@LaunchedEffect
        }
        while (true) {
            val playerDur = voicePlayer.durationMillis()
            if (playerDur > 0L && playerDur != resolvedDurationMs) {
                resolvedDurationMs = playerDur
            }
            isPaused = voicePlayer.isPaused()
            if (!isDraggingSlider) {
                positionMs = voicePlayer.currentPositionMillis()
            }
            delay(200L)
        }
    }

    val effectiveDurationMs = resolvedDurationMs.coerceAtLeast(0L)
    val durationLabel = if (effectiveDurationMs > 0L) {
        VoiceNotePlayer.formatDurationMillis(effectiveDurationMs)
    } else {
        null
    }

    val holdModifier = if (onPeekStart != null && onPeekEnd != null) {
        Modifier.detectTapOrHoldPeek(
            key = "voice_${item.id}",
            onTap = {
                if (isActive && voicePlayer != null) {
                    if (voicePlayer.isPaused()) {
                        voicePlayer.resume()
                        isPaused = false
                    } else if (voicePlayer.isPlaying()) {
                        voicePlayer.pause()
                        isPaused = true
                    } else {
                        onTogglePlay()
                    }
                } else {
                    onTogglePlay()
                }
            },
            onPeekStart = onPeekStart,
            onPeekEnd = onPeekEnd,
        )
    } else {
        Modifier
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.paperSurface.copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (isActive) 1.4.dp else 1.dp,
            color = if (isActive) colors.sakuraDeep else colors.paperLine,
        ),
        modifier = modifier
            .fillMaxWidth()
            .then(holdModifier),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (isActive && voicePlayer != null) {
                            if (voicePlayer.isPaused()) {
                                voicePlayer.resume()
                                isPaused = false
                            } else if (voicePlayer.isPlaying()) {
                                voicePlayer.pause()
                                isPaused = true
                            } else {
                                onTogglePlay()
                            }
                        } else {
                            onTogglePlay()
                        }
                    },
                ) {
                    Icon(
                        imageVector = when {
                            isActive && !isPaused && voicePlayer != null -> Icons.Rounded.Pause
                            isActive && voicePlayer == null -> Icons.Rounded.Stop
                            else -> Icons.Rounded.PlayArrow
                        },
                        contentDescription = stringResource(
                            id = when {
                                isActive && !isPaused && voicePlayer != null -> R.string.cd_pause_voice_note
                                isActive && isPaused && voicePlayer != null -> R.string.cd_resume_voice_note
                                isActive -> R.string.cd_stop_voice_note
                                else -> R.string.cd_play_voice_note
                            },
                        ),
                        tint = colors.sakuraDeep,
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val timeText = when {
                        isActive && effectiveDurationMs > 0L -> {
                            val displayPos = if (isDraggingSlider) {
                                (sliderDragFraction * effectiveDurationMs).toLong()
                            } else {
                                positionMs.coerceIn(0L, effectiveDurationMs)
                            }
                            "${VoiceNotePlayer.formatDurationMillis(displayPos)} / ${VoiceNotePlayer.formatDurationMillis(effectiveDurationMs)}"
                        }
                        durationLabel != null -> durationLabel
                        else -> null
                    }
                    val meta = listOfNotNull(subtitlePrefix, timeText).joinToString(" • ")
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) colors.sakuraDeep else colors.inkMuted,
                        )
                    }
                }

                if (isActive && voicePlayer != null) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(id = R.string.cd_stop_voice_note),
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                trailingAction?.invoke()

                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(id = R.string.action_delete),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (isActive && voicePlayer != null && effectiveDurationMs > 0L) {
                val seekDescription = stringResource(id = R.string.cd_seek_voice_note)
                val progress = if (isDraggingSlider) {
                    sliderDragFraction
                } else {
                    (positionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
                }
                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        isDraggingSlider = true
                        sliderDragFraction = fraction.coerceIn(0f, 1f)
                    },
                    onValueChangeFinished = {
                        val targetMs = (sliderDragFraction * effectiveDurationMs).toLong()
                        voicePlayer.seekTo(targetMs)
                        positionMs = targetMs
                        isDraggingSlider = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = colors.sakuraDeep,
                        activeTrackColor = colors.sakuraDeep,
                        inactiveTrackColor = colors.paperLine,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .semantics { contentDescription = seekDescription },
                )
            }
        }
    }
}
