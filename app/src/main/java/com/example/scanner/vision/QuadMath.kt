package com.example.scanner.vision

import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PagePoint
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin geometry helpers for validating, ordering, and comparing normalized 4-corner quads.
 */
object QuadMath {

    /**
     * Orders 4 arbitrary points into clockwise order starting at top-left:
     * `[TL, TR, BR, BL]`.
     */
    fun orderCorners(points: List<PagePoint>): NormalizedQuad {
        require(points.size == 4) { "Expected 4 corner points, got ${points.size}" }
        val sortedBySum = points.sortedBy { it.x + it.y }
        val topLeft = sortedBySum.first()
        val bottomRight = sortedBySum.last()
        val remaining = points.filter { it !== topLeft && it !== bottomRight }
            .let { if (it.size == 2) it else sortedBySum.subList(1, 3) }
        val (a, b) = remaining
        // For top-right, (x - y) is larger than bottom-left.
        val topRight = if ((a.x - a.y) >= (b.x - b.y)) a else b
        val bottomLeft = if (topRight === a) b else a
        return NormalizedQuad(
            topLeft = clampPoint(topLeft),
            topRight = clampPoint(topRight),
            bottomRight = clampPoint(bottomRight),
            bottomLeft = clampPoint(bottomLeft)
        )
    }

    fun clampPoint(point: PagePoint): PagePoint = PagePoint(
        x = point.x.coerceIn(0f, 1f),
        y = point.y.coerceIn(0f, 1f)
    )

    /** Signed area via shoelace formula; positive for clockwise in screen-down Y coordinates. */
    fun signedArea(quad: NormalizedQuad): Float {
        val pts = quad.asList()
        var sum = 0f
        for (i in 0 until 4) {
            val p1 = pts[i]
            val p2 = pts[(i + 1) % 4]
            sum += p1.x * p2.y - p2.x * p1.y
        }
        return sum * 0.5f
    }

    fun area(quad: NormalizedQuad): Float = abs(signedArea(quad))

    fun isConvex(quad: NormalizedQuad): Boolean {
        val pts = quad.asList()
        var positive = 0
        var negative = 0
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (cross > 1e-6f) positive++
            else if (cross < -1e-6f) negative++
        }
        return positive == 0 || negative == 0
    }

    /** Rejects degenerate, self-intersecting, tiny, or wildly collapsed quads. */
    fun isValidDocumentQuad(
        quad: NormalizedQuad,
        minArea: Float = 0.04f,
        maxArea: Float = 0.995f,
        minEdgeLength: Float = 0.08f
    ): Boolean {
        if (quad.asList().any { !it.x.isFinite() || !it.y.isFinite() }) return false
        if (!isConvex(quad)) return false
        val a = area(quad)
        if (a < minArea || a > maxArea) return false
        val pts = quad.asList()
        for (i in 0 until 4) {
            val p1 = pts[i]
            val p2 = pts[(i + 1) % 4]
            if (hypot(p2.x - p1.x, p2.y - p1.y) < minEdgeLength) return false
        }
        // Reject extreme acute/obtuse corners (allow strong perspective down to 25°..155°).
        for (i in 0 until 4) {
            val deg = cornerAngleDegrees(pts[(i + 3) % 4], pts[i], pts[(i + 1) % 4])
            if (deg < 25f || deg > 155f) return false
        }
        return true
    }

    fun cornerAngleDegrees(prev: PagePoint, vertex: PagePoint, next: PagePoint): Float {
        val v1x = prev.x - vertex.x
        val v1y = prev.y - vertex.y
        val v2x = next.x - vertex.x
        val v2y = next.y - vertex.y
        val denom = sqrt((v1x * v1x + v1y * v1y) * (v2x * v2x + v2y * v2y))
        if (denom <= 1e-6f) return 0f
        val cos = ((v1x * v2x + v1y * v2y) / denom).coerceIn(-1f, 1f)
        return Math.toDegrees(acos(cos.toDouble())).toFloat()
    }

    /** Returns the largest Euclidean distance between matching corners of two quads. */
    fun maxCornerDisplacement(a: NormalizedQuad, b: NormalizedQuad): Float {
        val d0 = hypot(a.topLeft.x - b.topLeft.x, a.topLeft.y - b.topLeft.y)
        val d1 = hypot(a.topRight.x - b.topRight.x, a.topRight.y - b.topRight.y)
        val d2 = hypot(a.bottomRight.x - b.bottomRight.x, a.bottomRight.y - b.bottomRight.y)
        val d3 = hypot(a.bottomLeft.x - b.bottomLeft.x, a.bottomLeft.y - b.bottomLeft.y)
        return max(max(d0, d1), max(d2, d3))
    }

    /** Scores how strongly a quad looks like a rectangular document sheet in `[0f, 1f]`. */
    fun scoreRectangularity(quad: NormalizedQuad): Float {
        val pts = quad.asList()
        var anglePenalty = 0f
        for (i in 0 until 4) {
            val deg = cornerAngleDegrees(pts[(i + 3) % 4], pts[i], pts[(i + 1) % 4])
            anglePenalty += abs(90f - deg) / 90f
        }
        val angleScore = (1f - anglePenalty / 4f).coerceIn(0f, 1f)
        val areaScore = (area(quad) / 0.72f).coerceIn(0f, 1f)
        val aspectTop = hypot(quad.topRight.x - quad.topLeft.x, quad.topRight.y - quad.topLeft.y)
        val aspectBottom = hypot(quad.bottomRight.x - quad.bottomLeft.x, quad.bottomRight.y - quad.bottomLeft.y)
        val aspectLeft = hypot(quad.bottomLeft.x - quad.topLeft.x, quad.bottomLeft.y - quad.topLeft.y)
        val aspectRight = hypot(quad.bottomRight.x - quad.topRight.x, quad.bottomRight.y - quad.topRight.y)
        val wRatio = min(aspectTop, aspectBottom) / max(1e-4f, max(aspectTop, aspectBottom))
        val hRatio = min(aspectLeft, aspectRight) / max(1e-4f, max(aspectLeft, aspectRight))
        val symmetryScore = ((wRatio + hRatio) * 0.5f).coerceIn(0f, 1f)
        return (areaScore * 0.45f + angleScore * 0.35f + symmetryScore * 0.20f).coerceIn(0f, 1f)
    }

    fun lerp(a: NormalizedQuad, b: NormalizedQuad, alpha: Float): NormalizedQuad {
        val t = alpha.coerceIn(0f, 1f)
        return NormalizedQuad(
            topLeft = lerpPoint(a.topLeft, b.topLeft, t),
            topRight = lerpPoint(a.topRight, b.topRight, t),
            bottomRight = lerpPoint(a.bottomRight, b.bottomRight, t),
            bottomLeft = lerpPoint(a.bottomLeft, b.bottomLeft, t)
        )
    }

    private fun lerpPoint(a: PagePoint, b: PagePoint, t: Float): PagePoint = PagePoint(
        x = a.x + (b.x - a.x) * t,
        y = a.y + (b.y - a.y) * t
    )

    /** Rotates a normalized point from raw sensor buffer coordinates to upright frame coordinates. */
    fun rotateNormalizedPoint(point: PagePoint, rotationDegrees: Int): PagePoint {
        val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
        return when (normalizedRotation) {
            90 -> PagePoint(1f - point.y, point.x)
            180 -> PagePoint(1f - point.x, 1f - point.y)
            270 -> PagePoint(point.y, 1f - point.x)
            else -> point
        }
    }
}
