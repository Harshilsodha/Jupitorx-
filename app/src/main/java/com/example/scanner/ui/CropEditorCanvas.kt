package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PagePoint
import com.example.scanner.vision.CropQuadEditorMath
import com.example.scanner.vision.CropQuadEditorMath.CropHandle
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private val CropAccent = Color(0xFF38F2C6)
private val OutsideScrim = Color(0xFF040814).copy(alpha = 0.60f)

/**
 * Interactive Phase 2 perspective crop editor:
 * - Displays the full upright photo fitted inside the viewport.
 * - Provides 4 corner handles + 4 edge midpoint drag handles with generous touch targets.
 * - Shows a circular 2.5× magnifying loupe offset above the active drag handle so users can
 *   place corners precisely on paper edges without finger occlusion.
 */
@Composable
fun CropEditorCanvas(
    bitmap: Bitmap,
    quad: NormalizedQuad,
    onQuadChange: (NormalizedQuad) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestQuad by rememberUpdatedState(quad)
    val latestOnChange by rememberUpdatedState(onQuadChange)
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    var activeLoupeNorm by remember { mutableStateOf<PagePoint?>(null) }

    val hitRadiusPx = with(density) { 30.dp.toPx() }
    val loupeRadiusPx = with(density) { 52.dp.toPx() }
    val loupeOffsetPx = with(density) { 96.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("scanner_crop_editor")
    ) {
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val padPx = with(density) { 18.dp.toPx() }
        val availW = (boxW - padPx * 2f).coerceAtLeast(1f)
        val availH = (boxH - padPx * 2f).coerceAtLeast(1f)

        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val offsetX = (boxW - drawW) * 0.5f
        val offsetY = (boxH - drawH) * 0.5f

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap, drawW, drawH, offsetX, offsetY) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val q = latestQuad
                            val candidates = CropHandle.entries.map { handle ->
                                val norm = CropQuadEditorMath.handlePosition(q, handle)
                                val sx = offsetX + norm.x * drawW
                                val sy = offsetY + norm.y * drawH
                                handle to hypot(startOffset.x - sx, startOffset.y - sy)
                            }
                            val nearest = candidates.minByOrNull { it.second }
                            if (nearest != null && nearest.second <= hitRadiusPx * 1.6f) {
                                activeHandle = nearest.first
                                activeLoupeNorm = CropQuadEditorMath.handlePosition(q, nearest.first)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else {
                                activeHandle = null
                                activeLoupeNorm = null
                            }
                        },
                        onDrag = { change, dragAmount ->
                            val handle = activeHandle ?: return@detectDragGestures
                            change.consume()
                            val dx = dragAmount.x / drawW
                            val dy = dragAmount.y / drawH
                            val updated = CropQuadEditorMath.dragHandle(latestQuad, handle, dx, dy)
                            latestOnChange(updated)
                            activeLoupeNorm = CropQuadEditorMath.handlePosition(updated, handle)
                        },
                        onDragEnd = {
                            activeHandle = null
                            activeLoupeNorm = null
                        },
                        onDragCancel = {
                            activeHandle = null
                            activeLoupeNorm = null
                        }
                    )
                }
        ) {
            // 1. Source document photo
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(offsetX.roundToInt(), offsetY.roundToInt()),
                dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt())
            )

            val pts = quad.asList().map { p ->
                Offset(offsetX + p.x * drawW, offsetY + p.y * drawH)
            }

            // 2. Darken exterior outside the crop polygon using even-odd fill.
            val maskPath = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(offsetX, offsetY, offsetX + drawW, offsetY + drawH))
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            drawPath(maskPath, OutsideScrim)

            // 3. Crop border + subtle rule-of-thirds inner alignment lines while dragging
            val borderPath = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            if (activeHandle != null) {
                for (t in listOf(1f / 3f, 2f / 3f)) {
                    val leftP = Offset(pts[0].x + (pts[3].x - pts[0].x) * t, pts[0].y + (pts[3].y - pts[0].y) * t)
                    val rightP = Offset(pts[1].x + (pts[2].x - pts[1].x) * t, pts[1].y + (pts[2].y - pts[1].y) * t)
                    val topP = Offset(pts[0].x + (pts[1].x - pts[0].x) * t, pts[0].y + (pts[1].y - pts[0].y) * t)
                    val botP = Offset(pts[3].x + (pts[2].x - pts[3].x) * t, pts[3].y + (pts[2].y - pts[3].y) * t)
                    drawLine(Color.White.copy(alpha = 0.25f), leftP, rightP, strokeWidth = 1.5f)
                    drawLine(Color.White.copy(alpha = 0.25f), topP, botP, strokeWidth = 1.5f)
                }
            }
            drawPath(
                path = borderPath,
                color = CropAccent.copy(alpha = 0.30f),
                style = Stroke(width = 10f, join = StrokeJoin.Round)
            )
            drawPath(
                path = borderPath,
                color = CropAccent,
                style = Stroke(width = 3.5f, join = StrokeJoin.Round)
            )

            // 4. Four corner handles (large circles)
            val cornerHandles = listOf(
                CropHandle.TOP_LEFT,
                CropHandle.TOP_RIGHT,
                CropHandle.BOTTOM_RIGHT,
                CropHandle.BOTTOM_LEFT
            )
            cornerHandles.forEach { h ->
                val norm = CropQuadEditorMath.handlePosition(quad, h)
                val center = Offset(offsetX + norm.x * drawW, offsetY + norm.y * drawH)
                val isSelected = activeHandle == h
                val outerR = if (isSelected) 24f else 18f
                drawCircle(Color.Black.copy(alpha = 0.45f), radius = outerR + 3f, center = center)
                drawCircle(CropAccent, radius = outerR, center = center)
                drawCircle(Color.White, radius = outerR * 0.48f, center = center)
            }

            // 5. Four edge midpoint handles (pill bars oriented along each edge)
            val edges = listOf(
                Triple(CropHandle.TOP_EDGE, pts[0], pts[1]),
                Triple(CropHandle.RIGHT_EDGE, pts[1], pts[2]),
                Triple(CropHandle.BOTTOM_EDGE, pts[2], pts[3]),
                Triple(CropHandle.LEFT_EDGE, pts[3], pts[0])
            )
            edges.forEach { (h, a, b) ->
                val mid = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val ux = dx / len
                val uy = dy / len
                val halfBar = min(28f, len * 0.22f)
                val p1 = Offset(mid.x - ux * halfBar, mid.y - uy * halfBar)
                val p2 = Offset(mid.x + ux * halfBar, mid.y + uy * halfBar)
                val isSelected = activeHandle == h
                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = p1,
                    end = p2,
                    strokeWidth = if (isSelected) 18f else 14f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = if (isSelected) CropAccent else Color.White,
                    start = p1,
                    end = p2,
                    strokeWidth = if (isSelected) 11f else 8f,
                    cap = StrokeCap.Round
                )
            }

            // 6. Live circular 2.5× magnifying loupe while dragging a corner or edge
            val loupeTarget = activeLoupeNorm
            if (activeHandle != null && loupeTarget != null) {
                val targetScreenX = offsetX + loupeTarget.x * drawW
                val targetScreenY = offsetY + loupeTarget.y * drawH

                // Place loupe above finger; flip below if near the top edge of the viewport.
                val loupeCenterX = targetScreenX.coerceIn(loupeRadiusPx + 14f, size.width - loupeRadiusPx - 14f)
                val preferredY = targetScreenY - loupeOffsetPx
                val loupeCenterY = if (preferredY - loupeRadiusPx > 12f) {
                    preferredY
                } else {
                    (targetScreenY + loupeOffsetPx).coerceAtMost(size.height - loupeRadiusPx - 12f)
                }
                val loupeCenter = Offset(loupeCenterX, loupeCenterY)

                val sampleHalfW = (bitmap.width * 0.08f).roundToInt().coerceAtLeast(24)
                val sampleHalfH = sampleHalfW
                val srcCx = (loupeTarget.x * bitmap.width).roundToInt()
                val srcCy = (loupeTarget.y * bitmap.height).roundToInt()
                val srcLeft = (srcCx - sampleHalfW).coerceIn(0, (bitmap.width - sampleHalfW * 2).coerceAtLeast(0))
                val srcTop = (srcCy - sampleHalfH).coerceIn(0, (bitmap.height - sampleHalfH * 2).coerceAtLeast(0))
                val srcW = min(sampleHalfW * 2, bitmap.width - srcLeft).coerceAtLeast(1)
                val srcH = min(sampleHalfH * 2, bitmap.height - srcTop).coerceAtLeast(1)

                val loupeCircle = Path().apply {
                    addOval(
                        Rect(
                            loupeCenter.x - loupeRadiusPx,
                            loupeCenter.y - loupeRadiusPx,
                            loupeCenter.x + loupeRadiusPx,
                            loupeCenter.y + loupeRadiusPx
                        )
                    )
                }

                // Shadow ring
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = loupeRadiusPx + 5f,
                    center = loupeCenter
                )
                clipPath(loupeCircle) {
                    drawRect(
                        color = Color(0xFF0A0F1F),
                        topLeft = Offset(loupeCenter.x - loupeRadiusPx, loupeCenter.y - loupeRadiusPx),
                        size = Size(loupeRadiusPx * 2f, loupeRadiusPx * 2f)
                    )
                    drawImage(
                        image = imageBitmap,
                        srcOffset = IntOffset(srcLeft, srcTop),
                        srcSize = IntSize(srcW, srcH),
                        dstOffset = IntOffset(
                            (loupeCenter.x - loupeRadiusPx).roundToInt(),
                            (loupeCenter.y - loupeRadiusPx).roundToInt()
                        ),
                        dstSize = IntSize((loupeRadiusPx * 2f).roundToInt(), (loupeRadiusPx * 2f).roundToInt())
                    )
                    // Crosshair centered at actual handle position inside cropped region
                    val fracX = ((srcCx - srcLeft).toFloat() / srcW.toFloat()).coerceIn(0f, 1f)
                    val fracY = ((srcCy - srcTop).toFloat() / srcH.toFloat()).coerceIn(0f, 1f)
                    val chX = (loupeCenter.x - loupeRadiusPx) + fracX * loupeRadiusPx * 2f
                    val chY = (loupeCenter.y - loupeRadiusPx) + fracY * loupeRadiusPx * 2f
                    drawLine(CropAccent, Offset(chX - 18f, chY), Offset(chX + 18f, chY), strokeWidth = 2.5f)
                    drawLine(CropAccent, Offset(chX, chY - 18f), Offset(chX, chY + 18f), strokeWidth = 2.5f)
                    drawCircle(Color.White, radius = 3.5f, center = Offset(chX, chY))
                }
                drawCircle(
                    color = CropAccent,
                    radius = loupeRadiusPx,
                    center = loupeCenter,
                    style = Stroke(width = 4f)
                )
            }
        }
    }
}
