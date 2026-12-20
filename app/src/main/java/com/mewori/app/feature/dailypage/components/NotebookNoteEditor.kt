package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mewori.app.domain.model.PageTemplate
import com.mewori.app.ui.theme.MeworiThemeTokens
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class PageNoteDraftHolder(
    var text: String,
    var savedText: String,
    var onPersist: (String) -> Unit,
) {
    fun flushIfDirty() {
        if (text != savedText) {
            val toSave = text
            savedText = toSave
            onPersist(toSave)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotebookNoteEditor(
    pageKey: Any,
    persistedText: String,
    isLoaded: Boolean,
    hintText: String,
    activeFontFamily: FontFamily,
    enabled: Boolean,
    linkPreviewsEnabled: Boolean,
    onPersistText: (String) -> Unit,
    modifier: Modifier = Modifier,
    template: PageTemplate = PageTemplate.CREAM_LINED,
    minPaperHeight: Dp = 360.dp,
    readOnly: Boolean = false,
) {
    val colors = MeworiThemeTokens.colors
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val metrics = template.paperMetrics()
    val topPadding = 8.dp

    val draftHolder = remember(pageKey) {
        PageNoteDraftHolder(
            text = persistedText,
            savedText = persistedText,
            onPersist = onPersistText,
        )
    }
    draftHolder.onPersist = onPersistText

    var fieldValue by remember(pageKey) {
        mutableStateOf(TextFieldValue(text = persistedText, selection = TextRange(persistedText.length)))
    }
    var hasLocalEdits by remember(pageKey) { mutableStateOf(false) }
    var hasHydratedPage by remember(pageKey) { mutableStateOf(isLoaded) }
    var awaitingPersistedText by remember(pageKey) { mutableStateOf<String?>(null) }
    var pendingTextEditScroll by remember(pageKey) { mutableStateOf(false) }
    var bringIntoViewJob by remember(pageKey) { mutableStateOf<Job?>(null) }
    var debouncedPreviewText by remember(pageKey) { mutableStateOf(persistedText) }
    var lastLayoutResult by remember(pageKey) { mutableStateOf<TextLayoutResult?>(null) }
    var hintLayoutResult by remember(pageKey) { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(pageKey, persistedText, isLoaded) {
        if (!isLoaded) return@LaunchedEffect
        val expected = awaitingPersistedText
        if (expected != null) {
            if (persistedText == expected) {
                awaitingPersistedText = null
            }
            return@LaunchedEffect
        }
        val isDirty = draftHolder.text != draftHolder.savedText
        if (!hasLocalEdits && !isDirty) {
            if (fieldValue.text != persistedText) {
                val nextSelection = if (!hasHydratedPage) {
                    TextRange(persistedText.length)
                } else {
                    TextRange(
                        fieldValue.selection.start.coerceIn(0, persistedText.length),
                        fieldValue.selection.end.coerceIn(0, persistedText.length),
                    )
                }
                fieldValue = TextFieldValue(text = persistedText, selection = nextSelection)
            }
            hasHydratedPage = true
            draftHolder.text = persistedText
            draftHolder.savedText = persistedText
            debouncedPreviewText = persistedText
        }
    }

    val latestDraftHolder by rememberUpdatedState(draftHolder)

    LaunchedEffect(pageKey, fieldValue.text) {
        if (!hasLocalEdits) return@LaunchedEffect
        delay(350L)
        if (draftHolder.text != draftHolder.savedText) {
            awaitingPersistedText = draftHolder.text
            draftHolder.flushIfDirty()
        }
        hasLocalEdits = false
    }

    LaunchedEffect(pageKey, fieldValue.text) {
        if (fieldValue.text == debouncedPreviewText) return@LaunchedEffect
        delay(600L)
        debouncedPreviewText = fieldValue.text
    }

    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        if (latestDraftHolder.text != latestDraftHolder.savedText) {
            awaitingPersistedText = latestDraftHolder.text
            latestDraftHolder.flushIfDirty()
            hasLocalEdits = false
        }
    }

    DisposableEffect(pageKey) {
        onDispose {
            draftHolder.flushIfDirty()
        }
    }

    val ruledLineHeightSp = with(density) { metrics.lineSpacing.toSp() }
    val extraBottomPx = with(density) { 72.dp.toPx() }
    val selectionEdgeMarginPx = with(density) { 56.dp.toPx() }
    val alignedTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontFamily = activeFontFamily,
        lineHeight = ruledLineHeightSp,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Bottom,
            trim = LineHeightStyle.Trim.None,
        ),
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val textMeasurer = rememberTextMeasurer()
    val measuredLineStepPx = remember(alignedTextStyle, density) {
        val sample = textMeasurer.measure(
            text = "A\nA",
            style = alignedTextStyle,
        )
        if (sample.lineCount >= 2) {
            (sample.getLineBaseline(1) - sample.getLineBaseline(0)).takeIf { it > 0f }
        } else {
            null
        }
    }

    fun bringOffsetIntoView(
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
        bringIntoViewJob?.cancel()
        bringIntoViewJob = scope.launch {
            bringIntoViewRequester.bringIntoView(padded)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = minPaperHeight)
                .drawBehind {
                    val stepPx = metrics.lineSpacing.toPx()
                    val effectiveStepPx = measuredLineStepPx ?: stepPx
                    val topPx = topPadding.toPx()
                    val baselineGapPx = 3.dp.toPx()
                    val strokePx = 1.dp.toPx()
                    val layout = if (fieldValue.text.isEmpty()) {
                        hintLayoutResult ?: lastLayoutResult
                    } else {
                        lastLayoutResult
                    }

                    val lineYs = mutableListOf<Float>()
                    if (layout != null && layout.lineCount > 0) {
                        val firstY = topPx + layout.getLineBaseline(0) + baselineGapPx
                        if (template == PageTemplate.PASTEL_GRID || template == PageTemplate.CREAM_DOTTED) {
                            val aboveFirst = firstY - effectiveStepPx
                            if (aboveFirst >= 2f) {
                                lineYs += aboveFirst
                            }
                        }
                        for (i in 0 until layout.lineCount) {
                            lineYs += topPx + layout.getLineBaseline(i) + baselineGapPx
                        }
                        var nextY = lineYs.last() + effectiveStepPx
                        while (nextY < size.height) {
                            lineYs += nextY
                            nextY += effectiveStepPx
                        }
                    } else {
                        var y = topPx + effectiveStepPx
                        while (y < size.height) {
                            lineYs += y
                            y += effectiveStepPx
                        }
                    }

                    when (template) {
                        PageTemplate.CREAM_LINED -> {
                            lineYs.forEach { y ->
                                drawLine(
                                    color = colors.notebookRule,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokePx,
                                )
                            }
                        }

                        PageTemplate.SAKURA_BLOSSOM -> {
                            val petalLineColor = colors.sakuraPink.copy(alpha = 0.28f)
                            lineYs.forEach { y ->
                                drawLine(
                                    color = petalLineColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokePx,
                                )
                            }
                        }

                        PageTemplate.LAVENDER_LINED -> {
                            val lavenderLine = colors.softLavender
                            lineYs.forEach { y ->
                                drawLine(
                                    color = lavenderLine,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokePx,
                                )
                            }
                        }

                        PageTemplate.CREAM_DOTTED -> {
                            val dotRadius = 1.5.dp.toPx()
                            lineYs.forEach { y ->
                                var x = stepPx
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

                        PageTemplate.PASTEL_GRID -> {
                            val gridColor = colors.sakuraPink.copy(alpha = 0.24f)
                            var x = stepPx
                            while (x < size.width) {
                                drawLine(
                                    color = gridColor,
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = strokePx,
                                )
                                x += stepPx
                            }
                            lineYs.forEach { y ->
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokePx,
                                )
                            }
                        }
                    }
                }
                .padding(
                    start = metrics.textStartPadding,
                    end = 20.dp,
                    top = topPadding,
                    bottom = 24.dp,
                ),
        ) {
            if (fieldValue.text.isEmpty()) {
                Text(
                    text = hintText,
                    style = alignedTextStyle,
                    color = colors.inkMuted,
                    onTextLayout = { hintLayoutResult = it },
                )
            }
            BasicTextField(
                value = fieldValue,
                onValueChange = { updated ->
                    if (!isLoaded || readOnly) return@BasicTextField
                    val previousText = fieldValue.text
                    val previousSelection = fieldValue.selection
                    val textChanged = updated.text != previousText
                    if (textChanged) {
                        hasLocalEdits = true
                        draftHolder.text = updated.text
                    }
                    fieldValue = updated

                    if (textChanged && updated.selection.collapsed) {
                        pendingTextEditScroll = true
                        lastLayoutResult?.let { layout ->
                            if (updated.text.length <= layout.layoutInput.text.length) {
                                bringOffsetIntoView(
                                    layout = layout,
                                    offset = updated.selection.end,
                                    topMarginPx = 0f,
                                    bottomMarginPx = extraBottomPx,
                                )
                                pendingTextEditScroll = false
                            }
                        }
                    } else if (!textChanged && updated.selection != previousSelection && !updated.selection.collapsed) {
                        lastLayoutResult?.let { layout ->
                            val activeOffset = if (updated.selection.start != previousSelection.start) {
                                updated.selection.start
                            } else {
                                updated.selection.end
                            }
                            bringOffsetIntoView(
                                layout = layout,
                                offset = activeOffset,
                                topMarginPx = selectionEdgeMarginPx,
                                bottomMarginPx = selectionEdgeMarginPx,
                            )
                        }
                    }
                },
                onTextLayout = { layout ->
                    lastLayoutResult = layout
                    if (pendingTextEditScroll && fieldValue.selection.collapsed) {
                        pendingTextEditScroll = false
                        bringOffsetIntoView(
                            layout = layout,
                            offset = fieldValue.selection.end,
                            topMarginPx = 0f,
                            bottomMarginPx = extraBottomPx,
                        )
                    }
                },
                enabled = enabled && isLoaded,
                readOnly = readOnly,
                textStyle = alignedTextStyle.copy(color = colors.inkPrimary),
                cursorBrush = SolidColor(colors.sakuraDeep),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = minPaperHeight - 32.dp)
                    .bringIntoViewRequester(bringIntoViewRequester),
            )
        }

        LinkPreviewCards(
            noteText = debouncedPreviewText,
            allowNetworkFetch = linkPreviewsEnabled,
            startPadding = metrics.textStartPadding,
        )
    }
}
