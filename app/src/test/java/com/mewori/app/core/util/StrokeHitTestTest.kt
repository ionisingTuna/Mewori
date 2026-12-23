package com.mewori.app.core.util

import com.mewori.app.domain.model.DrawingStroke
import com.mewori.app.domain.model.PenToolType
import com.mewori.app.domain.model.StrokePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeHitTestTest {

    @Test
    fun findTouchedStrokeIds_respectsCanvasAspectRatioForLegacyAndWidthNormalizedStrokes() {
        // Tall scrollable page: height = 4x width (aspectRatio = 4.0)
        // Legacy stroke at y = 0.25 of height => yIso = 1.00 of width
        val legacyStroke = DrawingStroke(
            id = 1L,
            tool = PenToolType.PEN,
            colorArgb = 0xFF000000L,
            strokeWidthDp = 3f,
            alpha = 1f,
            points = listOf(StrokePoint(0.2f, 0.25f), StrokePoint(0.8f, 0.25f)),
            yRelativeToWidth = false,
        )
        // New width-normalized stroke at yIso = 1.50 of width
        val newStroke = DrawingStroke(
            id = 2L,
            tool = PenToolType.PEN,
            colorArgb = 0xFF000000L,
            strokeWidthDp = 3f,
            alpha = 1f,
            points = listOf(StrokePoint(0.2f, 1.50f), StrokePoint(0.8f, 1.50f)),
            yRelativeToWidth = true,
        )

        // Eraser passes at y = 0.28 of height (yIso = 1.12 -> 0.12*W away from legacyStroke at 1.00)
        // Previously without aspectRatio, |0.28 - 0.25| = 0.03 <= 0.035 would falsely delete legacyStroke!
        val farEraser = listOf(StrokePoint(0.5f, 1.12f))
        assertEquals(
            emptySet<Long>(),
            StrokeHitTest.findTouchedStrokeIds(
                eraserPoints = farEraser,
                strokes = listOf(legacyStroke, newStroke),
                hitRadiusNorm = 0.035f,
                aspectRatio = 4f,
                eraserYRelativeToWidth = true,
            ),
        )

        // Eraser passes directly over legacyStroke (yIso = 1.01)
        assertEquals(
            setOf(1L),
            StrokeHitTest.findTouchedStrokeIds(
                eraserPoints = listOf(StrokePoint(0.5f, 1.01f)),
                strokes = listOf(legacyStroke, newStroke),
                hitRadiusNorm = 0.035f,
                aspectRatio = 4f,
                eraserYRelativeToWidth = true,
            ),
        )

        // Eraser passes directly over newStroke (yIso = 1.51)
        assertTrue(
            StrokeHitTest.touchesAnyStroke(
                eraserPoints = listOf(StrokePoint(0.5f, 1.51f)),
                strokes = listOf(legacyStroke, newStroke),
                hitRadiusNorm = 0.035f,
                aspectRatio = 4f,
                eraserYRelativeToWidth = true,
            ),
        )
        assertFalse(
            StrokeHitTest.touchesAnyStroke(
                eraserPoints = listOf(StrokePoint(0.5f, 2.20f)),
                strokes = listOf(legacyStroke, newStroke),
                hitRadiusNorm = 0.035f,
                aspectRatio = 4f,
                eraserYRelativeToWidth = true,
            ),
        )
    }
}
