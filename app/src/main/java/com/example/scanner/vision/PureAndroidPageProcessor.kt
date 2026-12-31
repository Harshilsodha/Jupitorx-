package com.example.scanner.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.PageProcessor
import com.example.scanner.api.ScanFilterMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Android zero-dependency [PageProcessor] (0 KB extra native binaries — no OpenCV, no ONNX).
 *
 * - **4-corner perspective crop**: uses Android's built-in `Matrix.setPolyToPoly` projective warp
 *   with bilinear filtered drawing onto an upright ARGB_8888 bitmap.
 * - **`Original` filter**: preserves photo colors unchanged.
 * - **`Clean` filter**: removes uneven shadows and yellow lamp tint via per-channel background
 *   illumination estimation (downscale -> local max dilation -> smooth box blur -> bilinear upscale
 *   -> channel-wise division) with a photo-preserving saturation guard so pictures stay vibrant.
 */
class PureAndroidPageProcessor(
    private val maxOutputSide: Int = 2200
) : PageProcessor {

    override fun process(
        source: Bitmap,
        cropQuad: NormalizedQuad,
        adjustment: PageAdjustment
    ): Bitmap {
        val warped = warp(source, cropQuad, maxOutputSide)
        var result: Bitmap? = null
        return try {
            val processed = applyAdjustment(warped, adjustment)
            result = processed
            processed
        } finally {
            if (result !== warped && !warped.isRecycled) {
                warped.recycle()
            }
        }
    }

    /**
     * Performs a 4-point perspective crop using Android's native `Matrix.setPolyToPoly`.
     * Returns a **new** bitmap and never mutates [source].
     */
    fun warp(
        source: Bitmap,
        cropQuad: NormalizedQuad,
        outputMaxSide: Int = maxOutputSide
    ): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val (outW, outH) = CropQuadEditorMath.computeWarpOutputSize(
            quad = cropQuad,
            sourceWidth = srcW,
            sourceHeight = srcH,
            maxOutputSide = outputMaxSide
        )

        val srcPts = floatArrayOf(
            cropQuad.topLeft.x * srcW, cropQuad.topLeft.y * srcH,
            cropQuad.topRight.x * srcW, cropQuad.topRight.y * srcH,
            cropQuad.bottomRight.x * srcW, cropQuad.bottomRight.y * srcH,
            cropQuad.bottomLeft.x * srcW, cropQuad.bottomLeft.y * srcH
        )
        val dstPts = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat()
        )

        val matrix = Matrix()
        val ok = matrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)
        if (!ok) {
            return Bitmap.createScaledBitmap(source, outW, outH, true)
        }

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return out
    }

    /**
     * Applies filter (`Original` or `Clean`), brightness/contrast, and 90° rotation steps.
     * Always returns a **new** bitmap and never mutates [warped].
     */
    fun applyAdjustment(
        warped: Bitmap,
        adjustment: PageAdjustment
    ): Bitmap {
        val w = warped.width
        val h = warped.height
        val pixels = IntArray(w * h)
        warped.getPixels(pixels, 0, w, 0, 0, w, h)

        if (adjustment.filter == ScanFilterMode.CLEAN) {
            applyCleanFilterInPlace(pixels, w, h)
        }

        val contrast = adjustment.contrast.coerceIn(0.4f, 2.0f)
        val brightnessOffset = adjustment.brightness.coerceIn(-1f, 1f) * 65f
        if (abs(contrast - 1f) > 0.01f || abs(brightnessOffset) > 0.5f) {
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = BookFilterMath.applyBrightnessContrast((p ushr 16) and 0xFF, contrast, brightnessOffset)
                val g = BookFilterMath.applyBrightnessContrast((p ushr 8) and 0xFF, contrast, brightnessOffset)
                val b = BookFilterMath.applyBrightnessContrast(p and 0xFF, contrast, brightnessOffset)
                pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val filtered = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        filtered.setPixels(pixels, 0, w, 0, 0, w, h)

        val rot = CropQuadEditorMath.normalizeRotation(adjustment.rotationDegrees)
        if (rot == 0) return filtered

        val rotMatrix = Matrix().apply { postRotate(rot.toFloat()) }
        val rotated = Bitmap.createBitmap(filtered, 0, 0, w, h, rotMatrix, true)
        if (rotated !== filtered && !filtered.isRecycled) {
            filtered.recycle()
        }
        return rotated
    }

    /**
     * Pure-Kotlin shadow & yellow-tint cleanup:
     * 1. Downscale to ~96–128 px on the long side.
     * 2. Local maximum dilation (erases dark ink strokes, leaving paper illumination).
     * 3. Two-pass separable box blur (smooths local paper tone across shadows).
     * 4. Bilinear sample back at full resolution and divide each RGB channel by its background.
     * 5. Blend back toward original using [BookFilterMath.photoPreservingBlendWeight] so embedded
     *    color photos, logos, and blue/red signatures remain rich and never wash out.
     */
    private fun applyCleanFilterInPlace(pixels: IntArray, width: Int, height: Int) {
        if (width < 8 || height < 8) return
        val maxSide = max(width, height)
        val scale = if (maxSide > 112) 112f / maxSide.toFloat() else 1f
        val sw = max(8, (width * scale).toInt())
        val sh = max(8, (height * scale).toInt())
        val sCount = sw * sh

        val bgR = FloatArray(sCount)
        val bgG = FloatArray(sCount)
        val bgB = FloatArray(sCount)

        // Downscale by taking the bright-weighted block representative (75th-percentile-like max bias)
        // so thin dark ink strokes already vanish during downsampling.
        val blockW = width.toFloat() / sw.toFloat()
        val blockH = height.toFloat() / sh.toFloat()
        for (sy in 0 until sh) {
            val y0 = (sy * blockH).toInt().coerceIn(0, height - 1)
            val y1 = min(height, max(y0 + 1, ((sy + 1) * blockH).toInt()))
            val stepY = max(1, (y1 - y0) / 3)
            for (sx in 0 until sw) {
                val x0 = (sx * blockW).toInt().coerceIn(0, width - 1)
                val x1 = min(width, max(x0 + 1, ((sx + 1) * blockW).toInt()))
                val stepX = max(1, (x1 - x0) / 3)

                var maxLuma = -1
                var bestR = 255
                var bestG = 255
                var bestB = 255
                var y = y0
                while (y < y1) {
                    val row = y * width
                    var x = x0
                    while (x < x1) {
                        val p = pixels[row + x]
                        val r = (p ushr 16) and 0xFF
                        val g = (p ushr 8) and 0xFF
                        val b = p and 0xFF
                        val luma = (r * 77 + g * 150 + b * 29) ushr 8
                        if (luma > maxLuma) {
                            maxLuma = luma
                            bestR = r
                            bestG = g
                            bestB = b
                        }
                        x += stepX
                    }
                    y += stepY
                }
                val idx = sy * sw + sx
                bgR[idx] = bestR.toFloat()
                bgG[idx] = bestG.toFloat()
                bgB[idx] = bestB.toFloat()
            }
        }

        // Local max dilation (radius 2) removes thick ink blocks / bold headings.
        val dilR = maxDilate2D(bgR, sw, sh, radius = 2)
        val dilG = maxDilate2D(bgG, sw, sh, radius = 2)
        val dilB = maxDilate2D(bgB, sw, sh, radius = 2)

        // Smooth illumination surface with two fast separable box blurs.
        val smoothR = boxBlur2D(boxBlur2D(dilR, sw, sh, radius = 4), sw, sh, radius = 4)
        val smoothG = boxBlur2D(boxBlur2D(dilG, sw, sh, radius = 4), sw, sh, radius = 4)
        val smoothB = boxBlur2D(boxBlur2D(dilB, sw, sh, radius = 4), sw, sh, radius = 4)

        val xScale = (sw - 1).toFloat() / max(1, width - 1).toFloat()
        val yScale = (sh - 1).toFloat() / max(1, height - 1).toFloat()

        // Precompute gentle S-curve / paper-white snap lookup for crisp readable text.
        val lut = IntArray(256) { v ->
            val boosted = ((v - 18f) * 1.13f).coerceIn(0f, 255f)
            boosted.toInt()
        }

        for (y in 0 until height) {
            val fy = y * yScale
            val y0 = fy.toInt().coerceIn(0, sh - 1)
            val y1 = min(sh - 1, y0 + 1)
            val ty = fy - y0
            val itY = 1f - ty
            val row = y * width
            val sRow0 = y0 * sw
            val sRow1 = y1 * sw

            for (x in 0 until width) {
                val fx = x * xScale
                val x0 = fx.toInt().coerceIn(0, sw - 1)
                val x1 = min(sw - 1, x0 + 1)
                val tx = fx - x0
                val itX = 1f - tx

                val w00 = itX * itY
                val w10 = tx * itY
                val w01 = itX * ty
                val w11 = tx * ty

                val i00 = sRow0 + x0
                val i10 = sRow0 + x1
                val i01 = sRow1 + x0
                val i11 = sRow1 + x1

                val bR = max(32f, smoothR[i00] * w00 + smoothR[i10] * w10 + smoothR[i01] * w01 + smoothR[i11] * w11)
                val bG = max(32f, smoothG[i00] * w00 + smoothG[i10] * w10 + smoothG[i01] * w01 + smoothG[i11] * w11)
                val bB = max(32f, smoothB[i00] * w00 + smoothB[i10] * w10 + smoothB[i01] * w01 + smoothB[i11] * w11)

                val p = pixels[row + x]
                val oR = (p ushr 16) and 0xFF
                val oG = (p ushr 8) and 0xFF
                val oB = p and 0xFF

                val nR = lut[(oR * 250f / bR).toInt().coerceIn(0, 255)]
                val nG = lut[(oG * 250f / bG).toInt().coerceIn(0, 255)]
                val nB = lut[(oB * 250f / bB).toInt().coerceIn(0, 255)]

                val blend = BookFilterMath.photoPreservingBlendWeight(oR, oG, oB, baseStrength = 0.88f)
                val invBlend = 1f - blend

                val fR = (nR * blend + oR * invBlend).toInt().coerceIn(0, 255)
                val fG = (nG * blend + oG * invBlend).toInt().coerceIn(0, 255)
                val fB = (nB * blend + oB * invBlend).toInt().coerceIn(0, 255)
                pixels[row + x] = (0xFF shl 24) or (fR shl 16) or (fG shl 8) or fB
            }
        }
    }

    private fun maxDilate2D(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(src.size)
        val out = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var m = 0f
                val lo = max(0, x - radius)
                val hi = min(w - 1, x + radius)
                for (kx in lo..hi) {
                    val v = src[row + kx]
                    if (v > m) m = v
                }
                temp[row + x] = m
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var m = 0f
                val lo = max(0, y - radius)
                val hi = min(h - 1, y + radius)
                for (ky in lo..hi) {
                    val v = temp[ky * w + x]
                    if (v > m) m = v
                }
                out[y * w + x] = m
            }
        }
        return out
    }

    private fun boxBlur2D(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val temp = FloatArray(src.size)
        val out = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f
                var cnt = 0
                val lo = max(0, x - radius)
                val hi = min(w - 1, x + radius)
                for (kx in lo..hi) {
                    sum += src[row + kx]
                    cnt++
                }
                temp[row + x] = sum / cnt
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var sum = 0f
                var cnt = 0
                val lo = max(0, y - radius)
                val hi = min(h - 1, y + radius)
                for (ky in lo..hi) {
                    sum += temp[ky * w + x]
                    cnt++
                }
                out[y * w + x] = sum / cnt
            }
        }
        return out
    }
}
