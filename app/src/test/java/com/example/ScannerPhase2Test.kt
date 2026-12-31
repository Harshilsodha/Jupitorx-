package com.example

import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.PagePoint
import com.example.scanner.api.ScanFilterMode
import com.example.scanner.vision.BookFilterMath
import com.example.scanner.vision.CropQuadEditorMath
import com.example.scanner.vision.CropQuadEditorMath.CropHandle
import com.example.scanner.vision.QuadMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScannerPhase2Test {

    @Test
    fun cropEditor_dragCornerAndEdgeHandlesPreserveBoundsAndConvexity() {
        val base = NormalizedQuad.fullFrame(0.15f)

        val draggedCorner = CropQuadEditorMath.dragHandle(base, CropHandle.TOP_LEFT, -0.05f, -0.04f)
        assertEquals(0.10f, draggedCorner.topLeft.x, 1e-4f)
        assertEquals(0.11f, draggedCorner.topLeft.y, 1e-4f)
        assertTrue(QuadMath.isValidDocumentQuad(draggedCorner))

        // Dragging top edge moves BOTH top-left and top-right corners together.
        val draggedEdge = CropQuadEditorMath.dragHandle(base, CropHandle.TOP_EDGE, 0f, 0.08f)
        assertEquals(0.23f, draggedEdge.topLeft.y, 1e-4f)
        assertEquals(0.23f, draggedEdge.topRight.y, 1e-4f)
        assertEquals(base.bottomLeft.y, draggedEdge.bottomLeft.y, 1e-4f)
        assertEquals(base.bottomRight.y, draggedEdge.bottomRight.y, 1e-4f)

        // Attempting to drag top-left past bottom-right (inverting the quad) is rejected safely.
        val inverted = CropQuadEditorMath.dragHandle(base, CropHandle.TOP_LEFT, 0.90f, 0.90f)
        assertEquals(base, inverted)
    }

    @Test
    fun cropEditor_warpOutputSizeMatchesAspectAndCapsLongestSide() {
        val full = NormalizedQuad(
            topLeft = PagePoint(0.0f, 0.0f),
            topRight = PagePoint(1.0f, 0.0f),
            bottomRight = PagePoint(1.0f, 1.0f),
            bottomLeft = PagePoint(0.0f, 1.0f)
        )
        val (w, h) = CropQuadEditorMath.computeWarpOutputSize(
            quad = full,
            sourceWidth = 3000,
            sourceHeight = 4000,
            maxOutputSide = 2000
        )
        assertEquals(1500, w)
        assertEquals(2000, h)
    }

    @Test
    fun cropEditor_normalizesRotationAngles() {
        assertEquals(0, CropQuadEditorMath.normalizeRotation(0))
        assertEquals(90, CropQuadEditorMath.normalizeRotation(90))
        assertEquals(180, CropQuadEditorMath.normalizeRotation(180))
        assertEquals(270, CropQuadEditorMath.normalizeRotation(-90))
        assertEquals(0, CropQuadEditorMath.normalizeRotation(360))
    }

    @Test
    fun bookFilterMath_cleansShadowedPaperWhilePreservingSaturatedPhotos() {
        // Darkened off-white paper pixel (120) on shadowed background (130) lifts cleanly near white (~232).
        val lifted = BookFilterMath.divideByBackground(pixel = 120, background = 130)
        assertTrue("Expected paper near white, got $lifted", lifted in 220..255)

        // Very dark background is floored safely so deep shadow noise doesn't explode.
        val safeShadow = BookFilterMath.divideByBackground(pixel = 5, background = 2)
        assertTrue(safeShadow in 0..80)

        // Saturated red photo pixel gets lower normalization weight than neutral gray/yellowed paper.
        val neutralPaperWeight = BookFilterMath.photoPreservingBlendWeight(185, 182, 175)
        val photoColorWeight = BookFilterMath.photoPreservingBlendWeight(220, 40, 35)
        assertTrue(
            "Photo pixels should retain more original tone ($photoColorWeight < $neutralPaperWeight)",
            photoColorWeight < neutralPaperWeight
        )
    }

    @Test
    fun bookFilterMath_brightnessContrastClampsCleanly() {
        assertEquals(255, BookFilterMath.applyBrightnessContrast(240, contrast = 1.4f, brightnessOffset = 40f))
        assertEquals(0, BookFilterMath.applyBrightnessContrast(10, contrast = 1.4f, brightnessOffset = -40f))
        assertEquals(128, BookFilterMath.applyBrightnessContrast(128, contrast = 1.0f, brightnessOffset = 0f))
    }

    @Test
    fun pageAdjustment_nonDestructiveDefaultsAndCopy() {
        val initial = PageAdjustment()
        assertEquals(ScanFilterMode.CLEAN, initial.filter)
        assertEquals(0, initial.rotationDegrees)
        assertEquals(0f, initial.brightness, 1e-4f)
        assertEquals(1f, initial.contrast, 1e-4f)

        val edited = initial.copy(
            filter = ScanFilterMode.ORIGINAL,
            rotationDegrees = 90,
            brightness = 0.15f,
            contrast = 1.2f
        )
        assertEquals(ScanFilterMode.CLEAN, initial.filter)
        assertEquals(ScanFilterMode.ORIGINAL, edited.filter)
    }
}
