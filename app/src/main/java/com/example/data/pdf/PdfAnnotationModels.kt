package com.example.data.pdf

import androidx.compose.runtime.Immutable
import java.util.UUID

/**
 * Interactive tools available inside the in-viewer PDF editor.
 */
enum class PdfEditToolMode(val label: String) {
    PAN_SELECT("Scroll"),
    ADD_TEXT("Text"),
    HIGHLIGHT("Highlight"),
    UNDERLINE("Underline"),
    STRIKETHROUGH("Strike"),
    DRAW_PEN("Draw"),
    ERASE("Erase")
}

/**
 * Normalized stroke thickness presets used by Highlighter, Line markup, and Draw tools.
 */
enum class PdfStrokePreset(val label: String, val widthNorm: Float, val highlightHeightNorm: Float) {
    THIN("Thin", 0.0028f, 0.018f),
    MEDIUM("Medium", 0.0052f, 0.028f),
    THICK("Thick", 0.0092f, 0.042f)
}

/**
 * Normalized coordinates `[0f..1f]` relative to the visually displayed page (origin top-left).
 * Keeping annotations normalized preserves exact alignment across device rotations, screen widths,
 * pinch zoom levels, and PDF page aspect ratios / page rotations.
 */
@Immutable
sealed interface PdfAnnotation {
    val id: String
    val pageIndex: Int

    @Immutable
    data class TextNote(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val normX: Float,
        val normY: Float,
        val normWidth: Float = 0.46f,
        val text: String,
        val fontSizePt: Float = 16f,
        val colorArgb: Int = 0xFF121834.toInt(),
        val backgroundColorArgb: Int? = null,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val isUnderline: Boolean = false,
        val isStrikethrough: Boolean = false
    ) : PdfAnnotation

    @Immutable
    data class HighlightRect(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val normLeft: Float,
        val normTop: Float,
        val normRight: Float,
        val normBottom: Float,
        val colorArgb: Int = 0xFFFACC15.toInt(),
        val alpha: Float = 0.36f
    ) : PdfAnnotation

    @Immutable
    data class LineMarkup(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val colorArgb: Int = 0xFF2563EB.toInt(),
        val strokeWidthNorm: Float = 0.0036f,
        val isStrikethrough: Boolean = false
    ) : PdfAnnotation

    @Immutable
    data class InkStroke(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        val points: List<Pair<Float, Float>>,
        val colorArgb: Int = 0xFF2563EB.toInt(),
        val strokeWidthNorm: Float = 0.0048f
    ) : PdfAnnotation
}

/**
 * Pure coordinate mapper from visual top-left normalized page space `[0..1]` to raw PDF points
 * inside the page's CropBox (origin bottom-left), accounting for `pageRotation` (0/90/180/270).
 */
internal object PdfCoordinateMapper {

    fun normalizeRotation(rotationDeg: Int): Int = ((rotationDeg % 360) + 360) % 360

    /**
     * Converts visual normalized `(sx, sy)` (`(0,0)` = top-left on screen, `(1,1)` = bottom-right)
     * into unrotated normalized `(ux, uy)` (`(0,0)` = bottom-left of CropBox, `(1,1)` = top-right).
     */
    fun visualNormToRawNorm(sx: Float, sy: Float, rotationDeg: Int): Pair<Float, Float> {
        val clampedX = sx.coerceIn(0f, 1f)
        val clampedY = sy.coerceIn(0f, 1f)
        return when (normalizeRotation(rotationDeg)) {
            90 -> clampedY to clampedX
            180 -> (1f - clampedX) to clampedY
            270 -> (1f - clampedY) to (1f - clampedX)
            else -> clampedX to (1f - clampedY)
        }
    }

    /**
     * Converts visual normalized `(sx, sy)` directly into raw PDF page points inside `[cropBox]`.
     */
    fun visualNormToPdfPoint(
        sx: Float,
        sy: Float,
        lowerLeftX: Float,
        lowerLeftY: Float,
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Int
    ): Pair<Float, Float> {
        val (ux, uy) = visualNormToRawNorm(sx, sy, rotationDeg)
        return (lowerLeftX + ux * cropWidth) to (lowerLeftY + uy * cropHeight)
    }

    /**
     * Computes the 6-value PDF affine matrix `(a, b, c, d, e, f)` that maps a unit square
     * `[0..1] x [0..1]` (upright image where `(0,0)` is bottom-left and `(1,1)` is top-right)
     * to the exact visual rectangle `(sxLeft, syTop, sxRight, syBottom)` in raw rotated PDF space.
     */
    fun computeUprightBoxMatrix(
        sxLeft: Float,
        syTop: Float,
        sxRight: Float,
        syBottom: Float,
        lowerLeftX: Float,
        lowerLeftY: Float,
        cropWidth: Float,
        cropHeight: Float,
        rotationDeg: Int
    ): FloatArray {
        val (blX, blY) = visualNormToPdfPoint(sxLeft, syBottom, lowerLeftX, lowerLeftY, cropWidth, cropHeight, rotationDeg)
        val (brX, brY) = visualNormToPdfPoint(sxRight, syBottom, lowerLeftX, lowerLeftY, cropWidth, cropHeight, rotationDeg)
        val (tlX, tlY) = visualNormToPdfPoint(sxLeft, syTop, lowerLeftX, lowerLeftY, cropWidth, cropHeight, rotationDeg)
        return floatArrayOf(
            brX - blX,
            brY - blY,
            tlX - blX,
            tlY - blY,
            blX,
            blY
        )
    }
}
