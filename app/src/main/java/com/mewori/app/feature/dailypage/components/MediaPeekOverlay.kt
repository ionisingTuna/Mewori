package com.mewori.app.feature.dailypage.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mewori.app.R
import com.mewori.app.core.media.VoiceNotePlayer
import com.mewori.app.core.util.LocalBitmapCache
import com.mewori.app.core.util.LocalCalendarSystem
import com.mewori.app.core.util.MeworiDateFormatter
import com.mewori.app.domain.model.MediaAttachment
import com.mewori.app.domain.model.MediaType
import com.mewori.app.domain.model.VoiceNoteItem
import com.mewori.app.ui.theme.MeworiThemeTokens
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface PeekPreviewItem {
    data class Media(val attachment: MediaAttachment) : PeekPreviewItem
    data class Voice(val voiceNote: VoiceNoteItem) : PeekPreviewItem
}

@Composable
fun Modifier.detectTapOrHoldPeek(
    key: Any?,
    onTap: () -> Unit,
    onPeekStart: () -> Unit,
    onPeekEnd: () -> Unit,
    holdDelayMs: Long = 320L,
): Modifier {
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnPeekStart by rememberUpdatedState(onPeekStart)
    val latestOnPeekEnd by rememberUpdatedState(onPeekEnd)

    return this
        .semantics {
            onClick {
                latestOnTap()
                true
            }
        }
        .pointerInput(key) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val startPos = down.position
            var movedBeyondSlop = false
            var releasedEarly = false
            var consumedByChild = false

            val waitResult = withTimeoutOrNull(holdDelayMs) {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) {
                        consumedByChild = true
                        break
                    }
                    if (!change.pressed) {
                        releasedEarly = true
                        break
                    }
                    if ((change.position - startPos).getDistance() > touchSlop) {
                        movedBeyondSlop = true
                        break
                    }
                }
            }

            if (consumedByChild) {
                return@awaitEachGesture
            }
            if (releasedEarly && !movedBeyondSlop) {
                latestOnTap()
                return@awaitEachGesture
            }
            if (movedBeyondSlop || waitResult != null) {
                return@awaitEachGesture
            }

            latestOnPeekStart()
            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        break
                    }
                }
            } finally {
                latestOnPeekEnd()
            }
        }
    }
}

@Composable
fun MediaPeekOverlay(
    item: PeekPreviewItem?,
    modifier: Modifier = Modifier,
) {
    val colors = MeworiThemeTokens.colors
    val currentLocale = androidx.compose.ui.text.intl.Locale.current.platformLocale
    val calendarSystem = LocalCalendarSystem.current

    AnimatedVisibility(
        visible = item != null,
        enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.92f, animationSpec = tween(150)),
        exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.94f, animationSpec = tween(110)),
        modifier = modifier.fillMaxSize(),
    ) {
        val active = item ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 24.dp, vertical = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (active) {
                is PeekPreviewItem.Media -> {
                    val media = active.attachment
                    val dateText = remember(media.epochDay, currentLocale, calendarSystem) {
                        MeworiDateFormatter.formatFullDateWithWeekday(
                            LocalDate.ofEpochDay(media.epochDay),
                            calendarSystem,
                            currentLocale,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.paperSurface,
                        border = BorderStroke(1.5.dp, colors.sakuraPink.copy(alpha = 0.7f)),
                        shadowElevation = 12.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = colors.sakuraDeep,
                                )
                                Text(
                                    text = stringResource(
                                        id = if (media.pageIndex < 0) {
                                            R.string.gallery_source_diary
                                        } else {
                                            R.string.gallery_source_notebook
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.sakuraSoft)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }

                            when (media.type) {
                                MediaType.PHOTO -> {
                                    val bitmap by produceState<Bitmap?>(initialValue = null, media.filePath) {
                                        value = LocalBitmapCache.loadSampled(media.filePath, 1200)
                                    }
                                    val loaded = bitmap
                                    if (loaded != null) {
                                        Image(
                                            bitmap = loaded.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 200.dp, max = 420.dp)
                                                .clip(RoundedCornerShape(14.dp)),
                                        )
                                    }
                                }

                                MediaType.VIDEO -> {
                                    val videoFile = remember(media.filePath) { File(media.filePath) }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 220.dp, max = 380.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.Black),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (videoFile.exists()) {
                                            AndroidView(
                                                factory = { ctx ->
                                                    VideoView(ctx).apply {
                                                        setOnErrorListener { _, _, _ -> true }
                                                        setVideoURI(Uri.fromFile(videoFile))
                                                        setOnPreparedListener { mp ->
                                                            mp.isLooping = true
                                                            start()
                                                        }
                                                    }
                                                },
                                                onRelease = { videoView ->
                                                    runCatching { videoView.stopPlayback() }
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                            }

                            if (media.caption.isNotBlank()) {
                                Text(
                                    text = media.caption,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkPrimary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                is PeekPreviewItem.Voice -> {
                    val voice = active.voiceNote
                    val previewPlayer = remember(voice.id) { VoiceNotePlayer() }
                    DisposableEffect(voice.id) {
                        previewPlayer.play(voice.filePath) {}
                        onDispose {
                            previewPlayer.stop()
                        }
                    }

                    val pulse = rememberInfiniteTransition(label = "voice_peek_pulse")
                    val scale by pulse.animateFloat(
                        initialValue = 0.92f,
                        targetValue = 1.12f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(550),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "voice_peek_scale",
                    )

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.paperSurface,
                        border = BorderStroke(1.5.dp, colors.sakuraPink),
                        shadowElevation = 12.dp,
                        modifier = Modifier.fillMaxWidth(0.86f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(CircleShape)
                                    .background(colors.sakuraSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = colors.sakuraDeep,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Text(
                                text = voice.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(id = R.string.peek_audio_playing),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.sakuraDeep,
                            )
                            if (voice.durationMillis > 0L) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = voice.formattedDuration,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
