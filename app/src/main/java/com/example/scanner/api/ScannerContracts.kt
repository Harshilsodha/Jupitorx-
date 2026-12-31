package com.example.scanner.api

import android.graphics.Bitmap
import java.io.Closeable
import java.io.File

/**
 * A 2D point in normalized coordinates relative to the upright (post-rotation) image frame.
 * Values are normally in `[0f, 1f]`.
 */
data class PagePoint(
    val x: Float,
    val y: Float
)

/**
 * Four document corners ordered clockwise starting at top-left:
 * [topLeft], [topRight], [bottomRight], [bottomLeft].
 */
data class NormalizedQuad(
    val topLeft: PagePoint,
    val topRight: PagePoint,
    val bottomRight: PagePoint,
    val bottomLeft: PagePoint
) {
    fun asList(): List<PagePoint> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    fun mapPoints(transform: (PagePoint) -> PagePoint): NormalizedQuad = NormalizedQuad(
        topLeft = transform(topLeft),
        topRight = transform(topRight),
        bottomRight = transform(bottomRight),
        bottomLeft = transform(bottomLeft)
    )

    companion object {
        fun fullFrame(margin: Float = 0.04f): NormalizedQuad = NormalizedQuad(
            topLeft = PagePoint(margin, margin),
            topRight = PagePoint(1f - margin, margin),
            bottomRight = PagePoint(1f - margin, 1f - margin),
            bottomLeft = PagePoint(margin, 1f - margin)
        )

        fun fromList(points: List<PagePoint>): NormalizedQuad {
            require(points.size == 4) { "Expected exactly 4 points, got ${points.size}" }
            return NormalizedQuad(points[0], points[1], points[2], points[3])
        }
    }
}

enum class DetectionSource {
    DOC_ALIGNER_ONNX,
    OPENCV_CONTOUR,
    NONE
}

enum class FrameHint {
    ALIGN_DOCUMENT,
    HOLD_STEADY,
    MOVE_CLOSER,
    TOO_DARK,
    GLARE,
    READY_TO_CAPTURE
}

data class FrameQualityMetrics(
    val meanLuminance: Float,
    val glareFraction: Float,
    val laplacianVariance: Float,
    val areaFraction: Float,
    val isSharp: Boolean,
    val isTooDark: Boolean,
    val hasGlare: Boolean,
    val isTooFar: Boolean
)

/**
 * Upright (already rotated according to EXIF / sensor `rotationDegrees`) RGB/BGR frame input
 * provided to [PageDetector].
 */
data class DetectionInput(
    val width: Int,
    val height: Int,
    val argbPixels: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DetectionInput) return false
        return width == other.width && height == other.height && argbPixels.contentEquals(other.argbPixels)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + argbPixels.contentHashCode()
        return result
    }
}

data class DetectionResult(
    val quad: NormalizedQuad?,
    val confidence: Float,
    val source: DetectionSource,
    val inferenceMs: Long
)

enum class ScanFilterMode {
    ORIGINAL,
    CLEAN
}

data class PageAdjustment(
    val filter: ScanFilterMode = ScanFilterMode.CLEAN,
    val rotationDegrees: Int = 0,
    val brightness: Float = 0f,
    val contrast: Float = 1f
)

data class CapturedScanPage(
    val id: String,
    val originalFilePath: String,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val detectedQuad: NormalizedQuad?,
    val capturedAtEpochMs: Long,
    val fromGallery: Boolean = false,
    val detectionSource: DetectionSource = DetectionSource.NONE,
    val detectionMs: Long = 0L,
    val cropQuad: NormalizedQuad? = detectedQuad,
    val adjustment: PageAdjustment = PageAdjustment(),
    val cornersRefined: Boolean = false
) {
    val activeCropQuad: NormalizedQuad
        get() = cropQuad ?: detectedQuad ?: NormalizedQuad.fullFrame(0.03f)
}

data class ExportOptions(
    val outputFile: File,
    val maxFileSizeBytes: Long? = null,
    val jpegQuality: Int = 85
)

interface PageDetector : Closeable {
    val activeBackendName: String
    fun detect(input: DetectionInput): DetectionResult
}

interface PageProcessor {
    fun process(
        source: Bitmap,
        cropQuad: NormalizedQuad,
        adjustment: PageAdjustment
    ): Bitmap
}

interface Exporter {
    suspend fun exportPdf(
        pages: List<File>,
        options: ExportOptions
    ): File

    suspend fun exportJpeg(page: File, options: ExportOptions): File
}
