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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mewori.app.R
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.ui.theme.MeworiThemeTokens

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
            val isPlaying = playingVoiceNoteId == item.id
            val holdModifier = if (onPeekStart != null && onPeekEnd != null) {
                Modifier.detectTapOrHoldPeek(
                    key = "voice_${item.id}",
                    onTap = { onTogglePlay(item) },
                    onPeekStart = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPeekStart(item)
                    },
                    onPeekEnd = onPeekEnd,
                )
            } else {
                Modifier
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = colors.paperSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, colors.paperLine),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(holdModifier),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onTogglePlay(item) }) {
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
                            text = item.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary,
                        )
                        if (item.durationMillis > 0L) {
                            Text(
                                text = item.formattedDuration,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                            )
                        }
                    }
                    IconButton(onClick = { onDeleteVoiceNote(item) }) {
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
    }
}
