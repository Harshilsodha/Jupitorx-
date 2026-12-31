package com.example.scanner.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.scanner.api.DetectionInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * Manages non-destructive raw page files inside the app's private `filesDir/scanner_session/`
 * folder so Phase 1 captures survive rotation and are ready for Phase 2/3 editing and PDF export.
 */
object ScannerSessionStorage {

    private const val SESSION_DIR_NAME = "scanner_session"

    fun sessionDir(context: Context): File {
        val dir = File(context.filesDir, SESSION_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun newCaptureFile(context: Context): File {
        return File(sessionDir(context), "scan_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg")
    }

    suspend fun copyUriToSessionFile(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        val target = newCaptureFile(context)
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            input.use { stream ->
                FileOutputStream(target).use { out ->
                    stream.copyTo(out)
                }
            }
            if (target.length() <= 0L) {
                target.delete()
                null
            } else {
                target
            }
        } catch (_: Throwable) {
            target.delete()
            null
        }
    }

    /**
     * Reads image dimensions and upright size after applying EXIF orientation, plus a compact
     * [DetectionInput] (<= [maxSampleSide] px) without keeping a full-resolution bitmap in RAM.
     */
    fun decodeDetectionInput(file: File, maxSampleSide: Int = 320): Triple<Int, Int, DetectionInput>? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            val rotation = readExifRotationDegrees(file)
            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > maxSampleSide * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val rotated = try {
                applyRotationAndScale(rawBitmap, rotation, maxSampleSide)
            } finally {
                // Handled below if a new instance was created.
            }
            if (rotated !== rawBitmap) {
                rawBitmap.recycle()
            }

            val w = rotated.width
            val h = rotated.height
            val pixels = IntArray(w * h)
            rotated.getPixels(pixels, 0, w, 0, 0, w, h)
            rotated.recycle()

            val uprightW = if (rotation == 90 || rotation == 270) rawH else rawW
            val uprightH = if (rotation == 90 || rotation == 270) rawW else rawH
            Triple(uprightW, uprightH, DetectionInput(w, h, pixels))
        } catch (_: Throwable) {
            null
        }
    }

    fun decodeThumbnail(file: File, maxSide: Int = 240): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxSide * 2) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val rot = readExifRotationDegrees(file)
            val result = applyRotationAndScale(raw, rot, maxSide)
            if (result !== raw) {
                raw.recycle()
            }
            result
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Decodes an upright ARGB_8888 working copy bounded by [maxSide] (default 1800px for crisp
     * editing and low memory pressure across 30+ page sessions) without altering the original file.
     */
    fun decodeWorkingBitmap(file: File, maxSide: Int = 1800): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            while (max(rawW / sampleSize, rawH / sampleSize) > maxSide * 1.6f) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val rot = readExifRotationDegrees(file)
            val result = applyRotationAndScale(raw, rot, maxSide)
            if (result !== raw) {
                raw.recycle()
            }
            result
        } catch (_: Throwable) {
            null
        }
    }

    private fun readExifRotationDegrees(file: File): Int {
        return try {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Throwable) {
            0
        }
    }

    private fun applyRotationAndScale(bitmap: Bitmap, rotationDegrees: Int, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height).toFloat()
        val scale = if (longest > maxSide) maxSide / longest else 1f
        if (rotationDegrees == 0 && scale >= 0.999f) return bitmap

        val matrix = Matrix().apply {
            if (rotationDegrees != 0) {
                postRotate(rotationDegrees.toFloat())
            }
            if (scale < 0.999f) {
                postScale(scale, scale)
            }
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
