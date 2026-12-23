package com.mewori.app.core.util

import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.PenToolType
import com.mewori.app.domain.model.StrokePoint
import kotlin.math.hypot

object StrokeHitTest {

    fun findTouchedStrokeIds(
        eraserPoints: List<StrokePoint>,
        strokes: List<DrawingStroke>,
        hitRadiusNorm: Float = 0.035f,
        aspectRatio: Float = 1f,
        eraserYRelativeToWidth: Boolean = false,
    ): Set<Long> {
        if (eraserPoints.isEmpty() || strokes.isEmpty()) return emptySet()
        val safeAspect = aspectRatio.coerceAtLeast(0.01f)
        val eraserYScale = if (eraserYRelativeToWidth) 1f else safeAspect
        val touched = mutableSetOf<Long>()
        for (stroke in strokes) {
            if (stroke.tool == PenToolType.ERASER) continue
            val strokeYScale = if (stroke.yRelativeToWidth) 1f else safeAspect
            if (strokeIntersectsEraser(stroke, eraserPoints, hitRadiusNorm, strokeYScale, eraserYScale)) {
                touched += stroke.id
            }
        }
        return touched
    }

    fun touchesAnyStroke(
        eraserPoints: List<StrokePoint>,
        strokes: List<DrawingStroke>,
        hitRadiusNorm: Float = 0.035f,
        aspectRatio: Float = 1f,
        eraserYRelativeToWidth: Boolean = false,
    ): Boolean {
        if (eraserPoints.isEmpty() || strokes.isEmpty()) return false
        val safeAspect = aspectRatio.coerceAtLeast(0.01f)
        val eraserYScale = if (eraserYRelativeToWidth) 1f else safeAspect
        return strokes.any { stroke ->
            if (stroke.tool == PenToolType.ERASER) return@any false
            val strokeYScale = if (stroke.yRelativeToWidth) 1f else safeAspect
            strokeIntersectsEraser(stroke, eraserPoints, hitRadiusNorm, strokeYScale, eraserYScale)
        }
    }

    private fun strokeIntersectsEraser(
        stroke: DrawingStroke,
        eraserPoints: List<StrokePoint>,
        hitRadiusNorm: Float,
        strokeYScale: Float,
        eraserYScale: Float,
    ): Boolean {
        val pts = stroke.points
        if (pts.isEmpty() || eraserPoints.isEmpty()) return false

        val strokePadding = (stroke.strokeWidthDp * 0.0012f).coerceIn(0.004f, 0.035f)
        val threshold = hitRadiusNorm + strokePadding

        if (pts.size == 1) {
            val p = pts.first()
            val py = p.y * strokeYScale
            if (eraserPoints.size == 1) {
                val e = eraserPoints.first()
                return hypot(e.x - p.x, e.y * eraserYScale - py) <= threshold
            }
            for (j in 0 until eraserPoints.lastIndex) {
                val e1 = eraserPoints[j]
                val e2 = eraserPoints[j + 1]
                if (pointToSegmentDistance(p.x, py, e1.x, e1.y * eraserYScale, e2.x, e2.y * eraserYScale) <= threshold) {
                    return true
                }
            }
            return false
        }

        if (eraserPoints.size == 1) {
            val e = eraserPoints.first()
            val ey = e.y * eraserYScale
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                if (pointToSegmentDistance(e.x, ey, a.x, a.y * strokeYScale, b.x, b.y * strokeYScale) <= threshold) {
                    return true
                }
            }
            return false
        }

        for (j in 0 until eraserPoints.lastIndex) {
            val e1 = eraserPoints[j]
            val e2 = eraserPoints[j + 1]
            val e1y = e1.y * eraserYScale
            val e2y = e2.y * eraserYScale
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                if (segmentToSegmentDistance(e1.x, e1y, e2.x, e2y, a.x, a.y * strokeYScale, b.x, b.y * strokeYScale) <= threshold) {
                    return true
                }
            }
        }
        return false
    }

    private fun segmentToSegmentDistance(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
    ): Float {
        if (segmentsIntersect(ax, ay, bx, by, cx, cy, dx, dy)) return 0f
        return minOf(
            pointToSegmentDistance(ax, ay, cx, cy, dx, dy),
            pointToSegmentDistance(bx, by, cx, cy, dx, dy),
            pointToSegmentDistance(cx, cy, ax, ay, bx, by),
            pointToSegmentDistance(dx, dy, ax, ay, bx, by),
        )
    }

    private fun segmentsIntersect(
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
        cx: Float,
        cy: Float,
        dx: Float,
        dy: Float,
    ): Boolean {
        val d1 = cross(cx, cy, dx, dy, ax, ay)
        val d2 = cross(cx, cy, dx, dy, bx, by)
        val d3 = cross(ax, ay, bx, by, cx, cy)
        val d4 = cross(ax, ay, bx, by, dx, dy)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun cross(
        px: Float,
        py: Float,
        qx: Float,
        qy: Float,
        rx: Float,
        ry: Float,
    ): Float = (qx - px) * (ry - py) - (qy - py) * (rx - px)

    private fun pointToSegmentDistance(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 1e-9f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
        val projX = ax + t * abx
        val projY = ay + t * aby
        return hypot(px - projX, py - projY)
    }
}
