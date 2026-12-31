package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Upright visual dimensions of a PDF page in exact PDF points (1/72 inch),
 * already accounting for page rotation and CropBox.
 */
@Immutable
data class PdfPageSizePt(
    val widthPt: Float,
    val heightPt: Float
) {
    companion object {
        val A4 = PdfPageSizePt(widthPt = 595.28f, heightPt = 841.89f)
    }
}

/**
 * Signature geometry stored strictly in PDF points relative to the visual top-left corner
 * of the upright CropBox. Never stores screen pixels, so placement stays exact at any zoom.
 */
@Immutable
data class SignatureTransform(
    val xPt: Float,
    val yPt: Float,
    val widthPt: Float,
    val heightPt: Float,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f
)

/**
 * A single signature object placed on a specific 0-indexed page.
 */
@Immutable
data class PlacedSignature(
    val id: String = UUID.randomUUID().toString(),
    val pageIndex: Int,
    val pngFilePath: String,
    val aspectRatio: Float,
    val transform: SignatureTransform
)

/**
 * Visual guide lines emitted when snap-to-margin or snap-to-center activates.
 */
@Immutable
data class SnapGuides(
    val verticalXPt: Float? = null,
    val horizontalYPt: Float? = null
)

/**
 * Loaded signature asset stored as a reusable transparent PNG on disk plus cached Bitmap in RAM.
 */
@Immutable
data class SignatureAsset(
    val id: String = UUID.randomUUID().toString(),
    val pngFile: File,
    val widthPx: Int,
    val heightPx: Int
) {
    val aspectRatio: Float
        get() = (widthPx.toFloat() / heightPx.coerceAtLeast(1).toFloat()).coerceIn(0.4f, 6.0f)
}

/**
 * Pure PDF-point geometry helpers (unit-testable on the JVM without Android rendering).
 */
object PdfSignGeometry {

    const val DEFAULT_MARGIN_PT: Float = 36f // 0.5 inch
    const val MIN_WIDTH_PT: Float = 24f
    const val MAX_SCALE_FACTOR: Float = 0.92f
    const val SNAP_THRESHOLD_PT: Float = 7f

    fun centerTransform(
        pageSize: PdfPageSizePt,
        aspectRatio: Float,
        initialWidthFraction: Float = 0.34f
    ): SignatureTransform {
        val safeRatio = aspectRatio.coerceIn(0.4f, 6.0f)
        val widthPt = (pageSize.widthPt * initialWidthFraction)
            .coerceIn(MIN_WIDTH_PT, pageSize.widthPt * 0.72f)
        val heightPt = (widthPt / safeRatio)
            .coerceIn(14f, pageSize.heightPt * 0.45f)
        val finalWidthPt = if (heightPt < widthPt / safeRatio) heightPt * safeRatio else widthPt
        return SignatureTransform(
            xPt = ((pageSize.widthPt - finalWidthPt) * 0.5f).coerceAtLeast(0f),
            yPt = ((pageSize.heightPt - heightPt) * 0.5f).coerceAtLeast(0f),
            widthPt = finalWidthPt,
            heightPt = heightPt,
            rotationDeg = 0f
        )
    }

    fun clampToPage(
        transform: SignatureTransform,
        pageSize: PdfPageSizePt
    ): SignatureTransform {
        val maxW = (pageSize.widthPt * MAX_SCALE_FACTOR).coerceAtLeast(MIN_WIDTH_PT)
        val safeW = transform.widthPt.coerceIn(MIN_WIDTH_PT, maxW)
        val ratio = (transform.widthPt / transform.heightPt.coerceAtLeast(1f)).coerceIn(0.4f, 6.0f)
        val safeH = (safeW / ratio).coerceIn(12f, pageSize.heightPt * MAX_SCALE_FACTOR)
        val maxX = (pageSize.widthPt - safeW).coerceAtLeast(0f)
        val maxY = (pageSize.heightPt - safeH).coerceAtLeast(0f)
        return transform.copy(
            xPt = transform.xPt.coerceIn(0f, maxX),
            yPt = transform.yPt.coerceIn(0f, maxY),
            widthPt = safeW,
            heightPt = safeH,
            rotationDeg = normalizeAngle180(transform.rotationDeg)
        )
    }

    /**
     * Scales around the signature's center while locking aspect ratio.
     */
    fun scaleKeepingAspect(
        transform: SignatureTransform,
        scaleFactor: Float,
        pageSize: PdfPageSizePt
    ): SignatureTransform {
        val ratio = (transform.widthPt / transform.heightPt.coerceAtLeast(1f)).coerceIn(0.4f, 6.0f)
        val maxW = (pageSize.widthPt * MAX_SCALE_FACTOR).coerceAtLeast(MIN_WIDTH_PT)
        val newW = (transform.widthPt * scaleFactor).coerceIn(MIN_WIDTH_PT, maxW)
        val maxH = (pageSize.heightPt * MAX_SCALE_FACTOR).coerceAtLeast(12f)
        val rawH = newW / ratio
        val finalH = rawH.coerceIn(12f, maxH)
        val finalW = if (rawH > maxH) maxH * ratio else newW
        val cx = transform.xPt + transform.widthPt * 0.5f
        val cy = transform.yPt + transform.heightPt * 0.5f
        return clampToPage(
            transform.copy(
                xPt = cx - finalW * 0.5f,
                yPt = cy - finalH * 0.5f,
                widthPt = finalW,
                heightPt = finalH
            ),
            pageSize
        )
    }

    /**
     * Snaps a signature transform to page center lines or standard 36pt margins when within threshold.
     */
    fun snapToGuides(
        transform: SignatureTransform,
        pageSize: PdfPageSizePt,
        marginPt: Float = DEFAULT_MARGIN_PT,
        thresholdPt: Float = SNAP_THRESHOLD_PT
    ): Pair<SignatureTransform, SnapGuides> {
        var nextX = transform.xPt
        var nextY = transform.yPt
        var vGuide: Float? = null
        var hGuide: Float? = null

        val centerX = pageSize.widthPt * 0.5f
        val centerY = pageSize.heightPt * 0.5f
        val sigCenterX = transform.xPt + transform.widthPt * 0.5f
        val sigCenterY = transform.yPt + transform.heightPt * 0.5f

        val xCandidates = listOf(
            Triple(abs(sigCenterX - centerX), centerX - transform.widthPt * 0.5f, centerX),
            Triple(abs(transform.xPt - marginPt), marginPt, marginPt),
            Triple(
                abs((transform.xPt + transform.widthPt) - (pageSize.widthPt - marginPt)),
                pageSize.widthPt - marginPt - transform.widthPt,
                pageSize.widthPt - marginPt
            )
        )
        val bestX = xCandidates.minByOrNull { it.first }
        if (bestX != null && bestX.first <= thresholdPt) {
            nextX = bestX.second
            vGuide = bestX.third
        }

        val yCandidates = listOf(
            Triple(abs(sigCenterY - centerY), centerY - transform.heightPt * 0.5f, centerY),
            Triple(abs(transform.yPt - marginPt), marginPt, marginPt),
            Triple(
                abs((transform.yPt + transform.heightPt) - (pageSize.heightPt - marginPt)),
                pageSize.heightPt - marginPt - transform.heightPt,
                pageSize.heightPt - marginPt
            )
        )
        val bestY = yCandidates.minByOrNull { it.first }
        if (bestY != null && bestY.first <= thresholdPt) {
            nextY = bestY.second
            hGuide = bestY.third
        }

        return clampToPage(transform.copy(xPt = nextX, yPt = nextY), pageSize) to
            SnapGuides(verticalXPt = vGuide, horizontalYPt = hGuide)
    }

    fun normalizeAngle180(angleDeg: Float): Float {
        var a = angleDeg % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    /**
     * Converts visual top-left PDF point geometry (with clockwise screen rotation) into a
     * 6-element PdfBox affine matrix `(a, b, c, d, e, f)` for raw CropBox space (origin bottom-left),
     * correctly handling 0/90/180/270 page rotations and non-zero CropBox origins.
     */
    fun computeExactRotatedPlacementMatrix(
        transform: SignatureTransform,
        lowerLeftX: Float,
        lowerLeftY: Float,
        cropWidth: Float,
        cropHeight: Float,
        pageRotationDeg: Int
    ): FloatArray {
        val rot = PdfCoordinateMapper.normalizeRotation(pageRotationDeg)
        val visW = (if (rot == 90 || rot == 270) cropHeight else cropWidth).coerceAtLeast(1f)
        val visH = (if (rot == 90 || rot == 270) cropWidth else cropHeight).coerceAtLeast(1f)

        val cx = transform.xPt + transform.widthPt * 0.5f
        val cy = transform.yPt + transform.heightPt * 0.5f

        val rad = Math.toRadians(transform.rotationDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        // Image unit-square axes in visual upright PDF points (+x right, +y down)
        val xAxisX = transform.widthPt * cosA
        val xAxisY = transform.widthPt * sinA
        // Image +y points UP on screen (0, -heightPt) when rotation = 0°
        val yAxisX = transform.heightPt * sinA
        val yAxisY = -transform.heightPt * cosA

        // Corners of unit square [0..1]x[0..1] mapped to visual upright points
        val blVx = cx - 0.5f * xAxisX - 0.5f * yAxisX
        val blVy = cy - 0.5f * xAxisY - 0.5f * yAxisY
        val brVx = blVx + xAxisX
        val brVy = blVy + xAxisY
        val tlVx = blVx + yAxisX
        val tlVy = blVy + yAxisY

        fun visualToRaw(vx: Float, vy: Float): Pair<Float, Float> {
            // Unclamped linear transform preserves exact rectangle shape even near page edges
            val sx = vx / visW
            val sy = vy / visH
            val (ux, uy) = when (rot) {
                90 -> sy to sx
                180 -> (1f - sx) to sy
                270 -> (1f - sy) to (1f - sx)
                else -> sx to (1f - sy)
            }
            return (lowerLeftX + ux * cropWidth) to (lowerLeftY + uy * cropHeight)
        }

        val (blX, blY) = visualToRaw(blVx, blVy)
        val (brX, brY) = visualToRaw(brVx, brVy)
        val (tlX, tlY) = visualToRaw(tlVx, tlVy)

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

/**
 * Offline signature bitmap creation, downscaling, white-background removal, cropping,
 * PNG persistence, and lightweight memory cache shared across pages.
 */
object PdfSignBitmapHelper {

    private const val MAX_SIGNATURE_EDGE_PX = 1000
    private val bitmapCache = object : LruCache<String, Bitmap>(6 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun getCachedBitmap(path: String): Bitmap? {
        bitmapCache.get(path)?.takeIf { !it.isRecycled }?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        val decoded = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
        bitmapCache.put(path, decoded)
        return decoded
    }

    fun putCachedBitmap(path: String, bitmap: Bitmap) {
        bitmapCache.put(path, bitmap)
    }

    fun removeCachedBitmap(path: String) {
        bitmapCache.remove(path)
    }

    fun clearCache() {
        bitmapCache.evictAll()
    }

    private fun signaturesDir(context: Context): File =
        File(context.cacheDir, "signatures").apply { mkdirs() }

    /**
     * Renders freehand strokes with smooth anti-aliased quadratic Bezier curves into a
     * tight-cropped transparent PNG (max edge <= 1000px).
     */
    suspend fun saveDrawnStrokesToPng(
        context: Context,
        strokes: List<List<Pair<Float, Float>>>,
        canvasAspectRatio: Float,
        colorArgb: Int,
        strokeThicknessPx: Float
    ): Result<SignatureAsset> = withContext(Dispatchers.IO) {
        runCatching {
            if (strokes.isEmpty()) error("Draw your signature before saving.")
            val renderW = 1000
            val renderH = (renderW / canvasAspectRatio.coerceIn(0.8f, 4.0f)).roundToInt().coerceIn(280, 1200)
            val full = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(full)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorArgb
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = strokeThicknessPx.coerceIn(3f, 36f)
            }

            var minX = renderW.toFloat()
            var minY = renderH.toFloat()
            var maxX = 0f
            var maxY = 0f
            val pad = paint.strokeWidth * 1.4f + 14f

            for (stroke in strokes) {
                if (stroke.isEmpty()) continue
                if (stroke.size == 1) {
                    val p = stroke.first()
                    val cx = p.first * renderW
                    val cy = p.second * renderH
                    canvas.drawCircle(
                        cx,
                        cy,
                        paint.strokeWidth * 0.5f,
                        Paint(paint).apply { style = Paint.Style.FILL }
                    )
                    minX = min(minX, cx - pad)
                    maxX = max(maxX, cx + pad)
                    minY = min(minY, cy - pad)
                    maxY = max(maxY, cy + pad)
                    continue
                }
                val path = Path()
                val firstX = stroke.first().first * renderW
                val firstY = stroke.first().second * renderH
                path.moveTo(firstX, firstY)
                minX = min(minX, firstX - pad)
                maxX = max(maxX, firstX + pad)
                minY = min(minY, firstY - pad)
                maxY = max(maxY, firstY + pad)

                for (i in 1 until stroke.size) {
                    val prev = stroke[i - 1]
                    val curr = stroke[i]
                    val px = prev.first * renderW
                    val py = prev.second * renderH
                    val cx = curr.first * renderW
                    val cy = curr.second * renderH
                    val midX = (px + cx) * 0.5f
                    val midY = (py + cy) * 0.5f
                    path.quadTo(px, py, midX, midY)
                    minX = min(minX, cx - pad)
                    maxX = max(maxX, cx + pad)
                    minY = min(minY, cy - pad)
                    maxY = max(maxY, cy + pad)
                }
                val lastX = stroke.last().first * renderW
                val lastY = stroke.last().second * renderH
                path.lineTo(lastX, lastY)
                canvas.drawPath(path, paint)
            }

            val left = minX.toInt().coerceIn(0, renderW - 2)
            val top = minY.toInt().coerceIn(0, renderH - 2)
            val right = maxX.roundToInt().coerceIn(left + 2, renderW)
            val bottom = maxY.roundToInt().coerceIn(top + 2, renderH)
            val cropW = (right - left).coerceAtLeast(2)
            val cropH = (bottom - top).coerceAtLeast(2)
            val cropped = Bitmap.createBitmap(full, left, top, cropW, cropH)
            if (cropped !== full) full.recycle()

            val outFile = File(signaturesDir(context), "sig_draw_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmapCache.put(outFile.absolutePath, cropped)
            SignatureAsset(
                pngFile = outFile,
                widthPx = cropped.width,
                heightPx = cropped.height
            )
        }
    }

    /**
     * Decodes an image picked via Android Photo Picker safely downscaled to <= 1000px max edge,
     * copying the stream once to a temp file so OEM content providers that reject double-reads
     * or serve HEIC/HEIF/WebP images always decode reliably in software ARGB_8888 format.
     */
    suspend fun decodeGalleryBitmapDownscaled(
        context: Context,
        uri: Uri,
        maxEdgePx: Int = MAX_SIGNATURE_EDGE_PX
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        val dir = signaturesDir(context)
        val tempFile = File(dir, "pick_tmp_${System.currentTimeMillis()}.img")
        try {
            val copiedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            } ?: error("Could not read selected image. Please try another photo.")
            if (copiedBytes <= 0L || !tempFile.exists() || tempFile.length() == 0L) {
                error("Selected image file is empty.")
            }

            // Prefer ImageDecoder on API 28+ (supports HEIF/HEIC/WebP + EXIF rotation automatically)
            val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    val src = ImageDecoder.createSource(tempFile)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                        val w = info.size.width.coerceAtLeast(1)
                        val h = info.size.height.coerceAtLeast(1)
                        val longest = max(w, h)
                        if (longest > maxEdgePx) {
                            val scale = maxEdgePx.toFloat() / longest.toFloat()
                            decoder.setTargetSize(
                                (w * scale).roundToInt().coerceAtLeast(1),
                                (h * scale).roundToInt().coerceAtLeast(1)
                            )
                        }
                    }
                }.getOrNull()
            } else {
                null
            } ?: decodeWithBitmapFactory(tempFile, maxEdgePx)

            val softwareArgb = if (decoded.config != Bitmap.Config.ARGB_8888) {
                decoded.copy(Bitmap.Config.ARGB_8888, true).also {
                    decoded.recycle()
                }
            } else {
                decoded
            }

            Result.success(downscaleIfNeeded(softwareArgb, maxEdgePx))
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException(
                    t.message?.takeIf { it.isNotBlank() }
                        ?: "Could not load selected image. Try choosing a PNG or JPG photo.",
                    t
                )
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun decodeWithBitmapFactory(file: File, maxEdgePx: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) {
            error("Selected file is not a valid image.")
        }
        var sample = 1
        while (max(srcW, srcH) / sample > maxEdgePx * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: error("Could not decode selected image.")
        val rotation = readExifRotationDegreesFromFile(file)
        return if (rotation != 0f) {
            val m = Matrix().apply { postRotate(rotation) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                if (it !== raw) raw.recycle()
            }
        } else {
            raw
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val edge = max(bitmap.width, bitmap.height)
        if (edge <= maxEdgePx) return bitmap
        val scale = maxEdgePx.toFloat() / edge.toFloat()
        val dstW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val dstH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, dstW, dstH, true).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    fun rotateBitmap90(source: Bitmap): Bitmap {
        val m = Matrix().apply { postRotate(90f) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    /**
     * Crops [source] cleanly using normalized `[0..1]` rectangle coordinates.
     */
    fun cropBitmap(
        source: Bitmap,
        cropLeftNorm: Float,
        cropTopNorm: Float,
        cropRightNorm: Float,
        cropBottomNorm: Float
    ): Bitmap {
        val safeW = source.width.coerceAtLeast(2)
        val safeH = source.height.coerceAtLeast(2)
        val l = (cropLeftNorm.coerceIn(0f, 0.96f) * safeW).roundToInt().coerceIn(0, safeW - 2)
        val t = (cropTopNorm.coerceIn(0f, 0.96f) * safeH).roundToInt().coerceIn(0, safeH - 2)
        val r = (cropRightNorm.coerceIn(0.04f, 1f) * safeW).roundToInt().coerceIn(l + 2, safeW)
        val b = (cropBottomNorm.coerceIn(0.04f, 1f) * safeH).roundToInt().coerceIn(t + 2, safeH)
        return Bitmap.createBitmap(source, l, t, r - l, b - t)
    }

    /**
     * Converts near-white / paper pixels into smooth transparency so scanned or photographed
     * signatures blend cleanly over PDF pages. Safely copies non-ARGB_8888 inputs.
     */
    fun removeWhiteBackground(source: Bitmap, whiteThreshold: Int = 210): Bitmap {
        val readable = if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }
        val w = readable.width
        val h = readable.height
        val pixels = IntArray(w * h)
        readable.getPixels(pixels, 0, w, 0, 0, w, h)

        // Estimate paper brightness gently from perimeter pixels so shadowed phone photos clean up better
        val sampleLumas = ArrayList<Int>(128)
        val stepX = max(1, w / 24)
        val stepY = max(1, h / 16)
        for (x in 0 until w step stepX) {
            sampleLumas.add(pixelLuma(pixels[x]))
            sampleLumas.add(pixelLuma(pixels[(h - 1) * w + x]))
        }
        for (y in 0 until h step stepY) {
            sampleLumas.add(pixelLuma(pixels[y * w]))
            sampleLumas.add(pixelLuma(pixels[y * w + (w - 1)]))
        }
        val paperLuma = if (sampleLumas.isNotEmpty()) {
            sampleLumas.sort()
            sampleLumas[(sampleLumas.size * 0.72f).toInt().coerceIn(0, sampleLumas.lastIndex)]
        } else {
            245
        }
        val effectiveThreshold = min(whiteThreshold, (paperLuma - 18).coerceIn(135, 240))
        val featherStart = (effectiveThreshold - 42).coerceAtLeast(90)
        val featherSpan = (effectiveThreshold - featherStart).coerceAtLeast(1).toFloat()

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val chroma = max(r, max(g, b)) - min(r, min(g, b))
            if (chroma < 44 && luma >= effectiveThreshold) {
                pixels[i] = Color.argb(0, r, g, b)
            } else if (chroma < 52 && luma > featherStart) {
                val t = 1f - ((luma - featherStart) / featherSpan).coerceIn(0f, 1f)
                pixels[i] = Color.argb((a * t).roundToInt().coerceIn(0, 255), r, g, b)
            }
        }
        if (readable !== source) readable.recycle()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    private fun pixelLuma(c: Int): Int {
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        return (0.299f * r + 0.587f * g + 0.114f * b).roundToInt()
    }

    /**
     * Writes an already cropped & background-removed signature bitmap as a transparent PNG
     * (downscaled to <= 1000px max edge) and caches it in memory for reuse across pages.
     */
    suspend fun savePreparedSignaturePng(
        context: Context,
        bitmap: Bitmap
    ): Result<SignatureAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val argb = if (bitmap.config != Bitmap.Config.ARGB_8888) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            }
            val finalBmp = downscaleIfNeeded(argb, MAX_SIGNATURE_EDGE_PX)
            val outFile = File(signaturesDir(context), "sig_img_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmapCache.put(outFile.absolutePath, finalBmp)
            SignatureAsset(
                pngFile = outFile,
                widthPx = finalBmp.width,
                heightPx = finalBmp.height
            )
        }
    }

    /**
     * Crops [source] to normalized `[0..1]` bounds, optionally removes white background,
     * downscales to <= 1000px max edge, and writes a reusable transparent PNG.
     */
    suspend fun processAndSaveGallerySignature(
        context: Context,
        source: Bitmap,
        cropLeftNorm: Float,
        cropTopNorm: Float,
        cropRightNorm: Float,
        cropBottomNorm: Float,
        removeWhiteBg: Boolean
    ): Result<SignatureAsset> = withContext(Dispatchers.IO) {
        runCatching {
            val cropped = cropBitmap(source, cropLeftNorm, cropTopNorm, cropRightNorm, cropBottomNorm)
            val processed = if (removeWhiteBg) {
                removeWhiteBackground(cropped).also {
                    if (it !== cropped && cropped !== source) cropped.recycle()
                }
            } else {
                cropped
            }
            val finalBmp = downscaleIfNeeded(processed, MAX_SIGNATURE_EDGE_PX)
            val outFile = File(signaturesDir(context), "sig_img_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
            bitmapCache.put(outFile.absolutePath, finalBmp)
            SignatureAsset(
                pngFile = outFile,
                widthPx = finalBmp.width,
                heightPx = finalBmp.height
            )
        }
    }

    private fun readExifRotationDegreesFromFile(file: File): Float {
        return runCatching {
            when (ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    }
}
