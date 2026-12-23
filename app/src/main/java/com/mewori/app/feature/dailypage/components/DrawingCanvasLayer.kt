package com.mewori.app.feature.dailypage.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
    if (strokes.isEmpty() && !isInteractive) return

    val activePoints = remember(canvasKey) { ArrayList<StrokePoint>(64) }
    val livePath = remember(canvasKey) { Path() }
    var livePathVersion by remember(canvasKey) { mutableIntStateOf(0) }
    var liveCanvasW by remember(canvasKey) { mutableFloatStateOf(0f) }
    var liveCanvasH by remember(canvasKey) { mutableFloatStateOf(0f) }
    var livePressureSum by remember(canvasKey) { mutableFloatStateOf(0f) }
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
            livePath.reset()
            livePressureSum = 0f
            livePathVersion++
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
                val aspectRatio = canvasH / canvasW
                val hitRadiusNorm = ((currentWidth.dp.toPx() * 0.65f) / canvasW)
                    .coerceIn(0.015f, 0.08f)

                val downPressure = if (down.type == PointerType.Stylus) {
                    down.pressure.coerceIn(0.4f, 1.5f)
                } else {
                    1f
                }

                try {
                    activePoints.clear()
                    livePath.reset()
                    liveCanvasW = canvasW
                    liveCanvasH = canvasH
                    livePressureSum = 0f
                    pendingErasedIds = emptySet()

                    val firstPoint = StrokePoint(
                        x = (down.position.x / canvasW).coerceIn(0f, 1f),
                        y = (down.position.y / canvasW).coerceIn(0f, aspectRatio),
                        pressure = downPressure,
                    )
                    activePoints.add(firstPoint)
                    val firstX = firstPoint.x * canvasW
                    val firstY = firstPoint.y * canvasW
                    livePath.moveTo(firstX, firstY)
                    livePath.lineTo(firstX + 0.5f, firstY + 0.5f)
                    livePressureSum = firstPoint.pressure
                    livePathVersion++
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
                            aspectRatio = aspectRatio,
                            eraserYRelativeToWidth = true,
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
                            y = (change.position.y / canvasW).coerceIn(0f, aspectRatio),
                            pressure = pressure,
                        )
                        activePoints.add(nextPoint)
                        livePressureSum += pressure
                        val prevX = prevPoint.x * canvasW
                        val prevY = prevPoint.y * canvasW
                        val currX = nextPoint.x * canvasW
                        val currY = nextPoint.y * canvasW
                        if (activePoints.size == 2) {
                            livePath.reset()
                            livePath.moveTo(prevX, prevY)
                        }
                        livePath.quadraticTo(prevX, prevY, (prevX + currX) * 0.5f, (prevY + currY) * 0.5f)
                        livePathVersion++

                        val dx = change.position.x - lastSoundX
                        val dy = change.position.y - lastSoundY
                        val movedEnough = (dx * dx + dy * dy) > 196f

                        if (currentTool == PenToolType.ERASER && currentEraseWhole) {
                            val remaining = if (pendingErasedIds.isEmpty()) {
                                currentStrokes
                            } else {
                                currentStrokes.filterNot { it.id in pendingErasedIds }
                            }
                            if (remaining.isNotEmpty()) {
                                val newlyTouched = StrokeHitTest.findTouchedStrokeIds(
                                    eraserPoints = listOf(prevPoint, nextPoint),
                                    strokes = remaining,
                                    hitRadiusNorm = hitRadiusNorm,
                                    aspectRatio = aspectRatio,
                                    eraserYRelativeToWidth = true,
                                )
                                if (newlyTouched.isNotEmpty()) {
                                    pendingErasedIds = pendingErasedIds + newlyTouched
                                    lastSoundX = change.position.x
                                    lastSoundY = change.position.y
                                    currentOnStrokeSound?.invoke(PenToolType.ERASER, false)
                                }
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
                                aspectRatio = aspectRatio,
                                eraserYRelativeToWidth = true,
                            )
                            if (touchedAny) {
                                val eraserStroke = DrawingStroke(
                                    id = System.nanoTime(),
                                    tool = tool,
                                    colorArgb = currentColor,
                                    strokeWidthDp = currentWidth,
                                    alpha = tool.defaultAlpha,
                                    points = collectedPoints,
                                    yRelativeToWidth = true,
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
                                yRelativeToWidth = true,
                            )
                            currentOnComplete(newStroke)
                        }
                    }
                } finally {
                    activePoints.clear()
                    livePath.reset()
                    livePressureSum = 0f
                    livePathVersion++
                    pendingErasedIds = emptySet()
                }
            }
        }
    } else {
        Modifier
    }

    val needsOffscreenLayer = remember(strokes, isInteractive, activeTool, eraseWholeStroke) {
        strokes.any { it.tool == PenToolType.ERASER } ||
            (isInteractive && activeTool == PenToolType.ERASER && !eraseWholeStroke)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = if (needsOffscreenLayer) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
            }
            .then(gestureModifier),
    ) {
        val hiddenIds = pendingErasedIds
        strokes.forEach { stroke ->
            if (stroke.id !in hiddenIds) {
                drawCachedStroke(stroke, pathCache)
            }
        }

        // Reading livePathVersion inside draw scope invalidates draw without triggering recomposition.
        @Suppress("UNUSED_VARIABLE")
        val drawTick = livePathVersion
        if (isInteractive && activePoints.isNotEmpty() && !(activeTool == PenToolType.ERASER && eraseWholeStroke)) {
            if (liveCanvasW == size.width && liveCanvasH == size.height) {
                val avgPressure = (livePressureSum / activePoints.size.toFloat()).coerceIn(0.6f, 1.4f)
                renderStrokePath(
                    tool = activeTool,
                    colorArgb = activeColorArgb,
                    strokeWidthDp = activeStrokeWidthDp,
                    alpha = activeTool.defaultAlpha,
                    path = livePath,
                    avgPressure = avgPressure,
                )
            } else {
                val built = buildStrokePath(
                    points = activePoints,
                    width = size.width,
                    height = size.height,
                    yRelativeToWidth = true,
                )
                renderStrokePath(
                    tool = activeTool,
                    colorArgb = activeColorArgb,
                    strokeWidthDp = activeStrokeWidthDp,
                    alpha = activeTool.defaultAlpha,
                    path = built.path,
                    avgPressure = built.avgPressure,
                )
            }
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
        val built = buildStrokePath(stroke.points, w, h, stroke.yRelativeToWidth)
        cache[stroke.id] = built
        built
    }
    renderStrokePath(
        tool = stroke.tool,
        colorArgb = stroke.colorArgb,
        strokeWidthDp = stroke.strokeWidthDp,
        alpha = stroke.alpha,
        path = entry.path,
        avgPressure = entry.avgPressure,
    )
}

private fun buildStrokePath(
    points: List<StrokePoint>,
    width: Float,
    height: Float,
    yRelativeToWidth: Boolean,
): CachedStrokePath {
    val yScale = if (yRelativeToWidth) width else height
    var pressureSum = 0f
    val path = Path().apply {
        val first = points[0]
        pressureSum += first.pressure
        moveTo(first.x * width, first.y * yScale)
        if (points.size == 1) {
            lineTo(first.x * width + 0.5f, first.y * yScale + 0.5f)
        } else {
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                pressureSum += curr.pressure
                val prevX = prev.x * width
                val prevY = prev.y * yScale
                val currX = curr.x * width
                val currY = curr.y * yScale
                quadraticTo(prevX, prevY, (prevX + currX) * 0.5f, (prevY + currY) * 0.5f)
            }
            val last = points[points.size - 1]
            lineTo(last.x * width, last.y * yScale)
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
    tool: PenToolType,
    colorArgb: Long,
    strokeWidthDp: Float,
    alpha: Float,
    path: Path,
    avgPressure: Float,
) {
    val strokePx = strokeWidthDp.dp.toPx() * avgPressure
    val drawColor = when (tool) {
        PenToolType.PEN -> Color(colorArgb).copy(alpha = alpha)
        PenToolType.PENCIL -> Color(colorArgb).copy(alpha = (alpha * 0.72f).coerceIn(0.2f, 0.85f))
        PenToolType.HIGHLIGHTER -> Color(colorArgb).copy(alpha = alpha.coerceAtMost(0.42f))
        PenToolType.ERASER -> Color.Transparent
    }
    val blendMode = if (tool == PenToolType.ERASER) BlendMode.Clear else BlendMode.SrcOver
    val cap = if (tool == PenToolType.HIGHLIGHTER) StrokeCap.Butt else StrokeCap.Round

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
