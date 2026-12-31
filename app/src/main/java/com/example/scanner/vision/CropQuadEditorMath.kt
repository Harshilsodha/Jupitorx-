package com.example.scanner.vision

import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PagePoint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure-Kotlin geometry math for the Phase 2 crop editor:
 * - Dragging any of the 4 corners or 4 edge midpoints while preserving convexity and frame bounds.
 * - Computing perspective-warped output pixel dimensions matching real paper aspect ratio.
 */
object CropQuadEditorMath {

    enum class CropHandle {
        TOP_LEFT,
        TOP_RIGHT,
        BOTTOM_RIGHT,
        BOTTOM_LEFT,
        TOP_EDGE,
        RIGHT_EDGE,
        BOTTOM_EDGE,
        LEFT_EDGE
    }

    fun handlePosition(quad: NormalizedQuad, handle: CropHandle): PagePoint = when (handle) {
        CropHandle.TOP_LEFT -> quad.topLeft
        CropHandle.TOP_RIGHT -> quad.topRight
        CropHandle.BOTTOM_RIGHT -> quad.bottomRight
        CropHandle.BOTTOM_LEFT -> quad.bottomLeft
        CropHandle.TOP_EDGE -> midpoint(quad.topLeft, quad.topRight)
        CropHandle.RIGHT_EDGE -> midpoint(quad.topRight, quad.bottomRight)
        CropHandle.BOTTOM_EDGE -> midpoint(quad.bottomRight, quad.bottomLeft)
        CropHandle.LEFT_EDGE -> midpoint(quad.bottomLeft, quad.topLeft)
    }

    fun midpoint(a: PagePoint, b: PagePoint): PagePoint = PagePoint(
        x = (a.x + b.x) * 0.5f,
        y = (a.y + b.y) * 0.5f
    )

    /**
     * Moves a corner or edge handle by a normalized delta `(dx, dy)`.
     * Returns the previous quad unchanged if the move would collapse or invert the polygon.
     */
    fun dragHandle(
        quad: NormalizedQuad,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        minArea: Float = 0.018f,
        minEdge: Float = 0.05f
    ): NormalizedQuad {
        val candidate = when (handle) {
            CropHandle.TOP_LEFT -> quad.copy(topLeft = clamp(quad.topLeft.x + dx, quad.topLeft.y + dy))
            CropHandle.TOP_RIGHT -> quad.copy(topRight = clamp(quad.topRight.x + dx, quad.topRight.y + dy))
            CropHandle.BOTTOM_RIGHT -> quad.copy(bottomRight = clamp(quad.bottomRight.x + dx, quad.bottomRight.y + dy))
            CropHandle.BOTTOM_LEFT -> quad.copy(bottomLeft = clamp(quad.bottomLeft.x + dx, quad.bottomLeft.y + dy))
            CropHandle.TOP_EDGE -> quad.copy(
                topLeft = clamp(quad.topLeft.x + dx, quad.topLeft.y + dy),
                topRight = clamp(quad.topRight.x + dx, quad.topRight.y + dy)
            )
            CropHandle.RIGHT_EDGE -> quad.copy(
                topRight = clamp(quad.topRight.x + dx, quad.topRight.y + dy),
                bottomRight = clamp(quad.bottomRight.x + dx, quad.bottomRight.y + dy)
            )
            CropHandle.BOTTOM_EDGE -> quad.copy(
                bottomRight = clamp(quad.bottomRight.x + dx, quad.bottomRight.y + dy),
                bottomLeft = clamp(quad.bottomLeft.x + dx, quad.bottomLeft.y + dy)
            )
            CropHandle.LEFT_EDGE -> quad.copy(
                bottomLeft = clamp(quad.bottomLeft.x + dx, quad.bottomLeft.y + dy),
                topLeft = clamp(quad.topLeft.x + dx, quad.topLeft.y + dy)
            )
        }

        return if (QuadMath.isValidDocumentQuad(candidate, minArea = minArea, maxArea = 1.0f, minEdgeLength = minEdge)) {
            candidate
        } else {
            quad
        }
    }

    /**
     * Computes warped destination pixel dimensions from the pixel-space lengths of opposing edges,
     * scaled proportionally so the longest side does not exceed [maxOutputSide].
     */
    fun computeWarpOutputSize(
        quad: NormalizedQuad,
        sourceWidth: Int,
        sourceHeight: Int,
        maxOutputSide: Int = 2200
    ): Pair<Int, Int> {
        val sw = sourceWidth.coerceAtLeast(1).toFloat()
        val sh = sourceHeight.coerceAtLeast(1).toFloat()

        val tlX = quad.topLeft.x * sw
        val tlY = quad.topLeft.y * sh
        val trX = quad.topRight.x * sw
        val trY = quad.topRight.y * sh
        val brX = quad.bottomRight.x * sw
        val brY = quad.bottomRight.y * sh
        val blX = quad.bottomLeft.x * sw
        val blY = quad.bottomLeft.y * sh

        val topW = hypot(trX - tlX, trY - tlY)
        val bottomW = hypot(brX - blX, brY - blY)
        val leftH = hypot(blX - tlX, blY - tlY)
        val rightH = hypot(brX - trX, brY - trY)

        val rawW = max(topW, bottomW).coerceAtLeast(32f)
        val rawH = max(leftH, rightH).coerceAtLeast(32f)
        val longest = max(rawW, rawH)
        val scale = if (longest > maxOutputSide) maxOutputSide / longest else 1f

        val outW = (rawW * scale).roundToInt().coerceAtLeast(32)
        val outH = (rawH * scale).roundToInt().coerceAtLeast(32)
        return outW to outH
    }

    fun normalizeRotation(degrees: Int): Int {
        val r = ((degrees % 360) + 360) % 360
        return when {
            r < 45 || r >= 315 -> 0
            r < 135 -> 90
            r < 225 -> 180
            else -> 270
        }
    }

    private fun clamp(x: Float, y: Float): PagePoint = PagePoint(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f)
    )
}
