package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mewori.app.core.util.StrokeHitTest
import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.PenToolType
import com.mewori.app.domain.model.StrokePoint

private data class CachedStrokePath(
    val width: Float,
    val height: Float,
    val pointCount: Int,
    val path: Path,
    val avgPressure: Float,
)

@Composable
fun DrawingCanvasLayer(
    strokes: List<DrawingStroke>,
    isInteractive: Boolean,
    activeTool: PenToolType,
    activeColorArgb: Long,
    activeStrokeWidthDp: Float,
    eraseWholeStroke: Boolean,
    onStrokeCompleted: (DrawingStroke) -> Unit,
    onEraseWholeStrokes: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
    canvasKey: Any = Unit,
    onStrokeSound: ((PenToolType, Boolean) -> Unit)? = null,
) {
    val activePoints = remember(canvasKey) { mutableStateListOf<StrokePoint>() }
    var pendingErasedIds by remember(canvasKey) { mutableStateOf<Set<Long>>(emptySet()) }
    val pathCache = remember(canvasKey) { HashMap<Long, CachedStrokePath>() }

    LaunchedEffect(canvasKey, strokes) {
        if (pathCache.size > 120) {
            val persistedIds = strokes.map { it.id }.toSet()
            pathCache.keys.retainAll(persistedIds)
        }
    }

    LaunchedEffect(isInteractive) {
        if (!isInteractive) {
            activePoints.clear()
            pendingErasedIds = emptySet()
        }
    }

    val currentStrokes by rememberUpdatedState(strokes)
    val currentTool by rememberUpdatedState(activeTool)
    val currentColor by rememberUpdatedState(activeColorArgb)
    val currentWidth by rememberUpdatedState(activeStrokeWidthDp)
    val currentEraseWhole by rememberUpdatedState(eraseWholeStroke)
    val currentOnComplete by rememberUpdatedState(onStrokeCompleted)
    val currentOnEraseWhole by rememberUpdatedState(onEraseWholeStrokes)
    val currentOnStrokeSound by rememberUpdatedState(onStrokeSound)

    val gestureModifier = if (isInteractive) {
        Modifier.pointerInput(canvasKey) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val canvasW = size.width.toFloat().coerceAtLeast(1f)
                val canvasH = size.height.toFloat().coerceAtLeast(1f)
                val hitRadiusNorm = ((currentWidth.dp.toPx() * 0.65f) / minOf(canvasW, canvasH))
                    .coerceIn(0.02f, 0.08f)

                val downPressure = if (down.type == PointerType.Stylus) {
                    down.pressure.coerceIn(0.4f, 1.5f)
                } else {
                    1f
                }

                try {
                    activePoints.clear()
                    pendingErasedIds = emptySet()

                    val firstPoint = StrokePoint(
                        x = (down.position.x / canvasW).coerceIn(0f, 1f),
                        y = (down.position.y / canvasH).coerceIn(0f, 1f),
                        pressure = downPressure,
                    )
                    activePoints.add(firstPoint)
                    var lastSoundX = down.position.x
                    var lastSoundY = down.position.y
                    if (currentTool != PenToolType.ERASER) {
                        currentOnStrokeSound?.invoke(currentTool, true)
                    }

                    if (currentTool == PenToolType.ERASER && currentEraseWhole) {
                        pendingErasedIds = StrokeHitTest.findTouchedStrokeIds(
                            eraserPoints = listOf(firstPoint),
                            strokes = currentStrokes,
                            hitRadiusNorm = hitRadiusNorm,
                        )
                        if (pendingErasedIds.isNotEmpty()) {
                            currentOnStrokeSound?.invoke(PenToolType.ERASER, true)
                        }
                    }
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val pressure = if (change.type == PointerType.Stylus) {
                            change.pressure.coerceIn(0.4f, 1.5f)
                        } else {
                            1f
                        }
                        val prevPoint = activePoints.last()
                        val nextPoint = StrokePoint(
                            x = (change.position.x / canvasW).coerceIn(0f, 1f),
                            y = (change.position.y / canvasH).coerceIn(0f, 1f),
                            pressure = pressure,
                        )
                        activePoints.add(nextPoint)

                        val dx = change.position.x - lastSoundX
                        val dy = change.position.y - lastSoundY
                        val movedEnough = (dx * dx + dy * dy) > 196f

                        if (currentTool == PenToolType.ERASER && currentEraseWhole) {
                            val newlyTouched = StrokeHitTest.findTouchedStrokeIds(
                                eraserPoints = listOf(prevPoint, nextPoint),
                                strokes = currentStrokes,
                                hitRadiusNorm = hitRadiusNorm,
                            )
                            if (newlyTouched.isNotEmpty()) {
                                pendingErasedIds = pendingErasedIds + newlyTouched
                                lastSoundX = change.position.x
                                lastSoundY = change.position.y
                                currentOnStrokeSound?.invoke(PenToolType.ERASER, false)
                            }
                        } else if (movedEnough) {
                            lastSoundX = change.position.x
                            lastSoundY = change.position.y
                            currentOnStrokeSound?.invoke(currentTool, false)
                        }
                        change.consume()
                    }

                    val collectedPoints = activePoints.toList()
                    val tool = currentTool
                    val erasedIds = pendingErasedIds

                    if (collectedPoints.isEmpty()) return@awaitEachGesture

                    when {
                        tool == PenToolType.ERASER && currentEraseWhole -> {
                            if (erasedIds.isNotEmpty()) {
                                currentOnEraseWhole(erasedIds)
                            }
                        }
                        tool == PenToolType.ERASER -> {
                            val touchedAny = StrokeHitTest.touchesAnyStroke(
                                eraserPoints = collectedPoints,
                                strokes = currentStrokes,
                                hitRadiusNorm = hitRadiusNorm,
                            )
                            if (touchedAny) {
                                val eraserStroke = DrawingStroke(
                                    id = System.nanoTime(),
                                    tool = tool,
                                    colorArgb = currentColor,
                                    strokeWidthDp = currentWidth,
                                    alpha = tool.defaultAlpha,
                                    points = collectedPoints,
                                )
                                currentOnComplete(eraserStroke)
                            }
                        }
                        else -> {
                            val newStroke = DrawingStroke(
                                id = System.nanoTime(),
                                tool = tool,
                                colorArgb = currentColor,
                                strokeWidthDp = currentWidth,
                                alpha = tool.defaultAlpha,
                                points = collectedPoints,
                            )
                            currentOnComplete(newStroke)
                        }
                    }
                } finally {
                    activePoints.clear()
                    pendingErasedIds = emptySet()
                }
            }
        }
    } else {
        Modifier
    }

    val hiddenIds = pendingErasedIds

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .then(gestureModifier),
    ) {
        strokes.forEach { stroke ->
            if (stroke.id !in hiddenIds) {
                drawCachedStroke(stroke, pathCache)
            }
        }

        if (isInteractive && activePoints.isNotEmpty() && !(activeTool == PenToolType.ERASER && eraseWholeStroke)) {
            drawLiveStroke(
                DrawingStroke(
                    id = 0L,
                    tool = activeTool,
                    colorArgb = activeColorArgb,
                    strokeWidthDp = activeStrokeWidthDp,
                    alpha = activeTool.defaultAlpha,
                    points = activePoints,
                ),
            )
        }
    }
}

private fun DrawScope.drawCachedStroke(
    stroke: DrawingStroke,
    cache: HashMap<Long, CachedStrokePath>,
) {
    if (stroke.points.isEmpty()) return
    val w = size.width
    val h = size.height
    val existing = cache[stroke.id]
    val entry = if (
        existing != null &&
        existing.width == w &&
        existing.height == h &&
        existing.pointCount == stroke.points.size
    ) {
        existing
    } else {
        val built = buildStrokePath(stroke.points, w, h)
        cache[stroke.id] = built
        built
    }
    renderStrokePath(stroke, entry.path, entry.avgPressure)
}

private fun DrawScope.drawLiveStroke(stroke: DrawingStroke) {
    if (stroke.points.isEmpty()) return
    val built = buildStrokePath(stroke.points, size.width, size.height)
    renderStrokePath(stroke, built.path, built.avgPressure)
}

private fun buildStrokePath(
    points: List<StrokePoint>,
    width: Float,
    height: Float,
): CachedStrokePath {
    var pressureSum = 0f
    val path = Path().apply {
        val first = points[0]
        pressureSum += first.pressure
        moveTo(first.x * width, first.y * height)
        if (points.size == 1) {
            lineTo(first.x * width + 0.5f, first.y * height + 0.5f)
        } else {
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                pressureSum += curr.pressure
                val prevX = prev.x * width
                val prevY = prev.y * height
                val currX = curr.x * width
                val currY = curr.y * height
                quadraticTo(prevX, prevY, (prevX + currX) * 0.5f, (prevY + currY) * 0.5f)
            }
            val last = points[points.size - 1]
            lineTo(last.x * width, last.y * height)
        }
    }
    val avgPressure = (pressureSum / points.size.toFloat()).coerceIn(0.6f, 1.4f)
    return CachedStrokePath(
        width = width,
        height = height,
        pointCount = points.size,
        path = path,
        avgPressure = avgPressure,
    )
}

private fun DrawScope.renderStrokePath(
    stroke: DrawingStroke,
    path: Path,
    avgPressure: Float,
) {
    val strokePx = stroke.strokeWidthDp.dp.toPx() * avgPressure
    val (drawColor, blendMode, cap) = when (stroke.tool) {
        PenToolType.PEN -> Triple(
            Color(stroke.colorArgb).copy(alpha = stroke.alpha),
            BlendMode.SrcOver,
            StrokeCap.Round,
        )
        PenToolType.PENCIL -> Triple(
            Color(stroke.colorArgb).copy(alpha = (stroke.alpha * 0.72f).coerceIn(0.2f, 0.85f)),
            BlendMode.SrcOver,
            StrokeCap.Round,
        )
        PenToolType.HIGHLIGHTER -> Triple(
            Color(stroke.colorArgb).copy(alpha = stroke.alpha.coerceAtMost(0.42f)),
            BlendMode.SrcOver,
            StrokeCap.Butt,
        )
        PenToolType.ERASER -> Triple(
            Color.Transparent,
            BlendMode.Clear,
            StrokeCap.Round,
        )
    }

    drawPath(
        path = path,
        color = drawColor,
        style = Stroke(
            width = strokePx,
            cap = cap,
            join = StrokeJoin.Round,
        ),
        blendMode = blendMode,
    )
}
