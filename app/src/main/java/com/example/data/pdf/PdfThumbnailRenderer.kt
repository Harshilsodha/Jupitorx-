package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import com.example.data.reader.DeviceMemoryBudget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

sealed interface PdfInspectResult {
    data class Ready(val pageCount: Int, val sizeBytes: Long) : PdfInspectResult
    data object Locked : PdfInspectResult
    data class Damaged(val message: String) : PdfInspectResult
}

/**
 * Thread-safe Android PdfRenderer helper for PDF tool thumbnails and previews.
 * Strictly renders ONE page at a time behind a [Mutex] with a bounded memory LRU cache
 * and OOM-safe half-resolution retry.
 */
object PdfThumbnailRenderer {
    private val renderMutex = Mutex()

    private val thumbCache: LruCache<String, Bitmap> = run {
        val maxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val budgetKb = (maxKb / 14).coerceIn(4 * 1024, 14 * 1024)
        object : LruCache<String, Bitmap>(budgetKb) {
            override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun getCached(uriString: String, pageIndex: Int, maxEdgePx: Int): Bitmap? {
        val bmp = thumbCache.get(cacheKey(uriString, pageIndex, maxEdgePx))
        return bmp?.takeIf { !it.isRecycled }
    }

    fun clearCache() {
        runCatching { thumbCache.evictAll() }
    }

    suspend fun inspectPdf(context: Context, uri: Uri): PdfInspectResult = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            var tempFile: File? = null
            try {
                val (pfd, tmp, sizeBytes) = openSeekablePfdWithSize(context, uri)
                tempFile = tmp
                if (sizeBytes == 0L) {
                    return@withLock PdfInspectResult.Damaged("This PDF file is empty (0 bytes).")
                }
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val count = renderer.pageCount
                        if (count <= 0) {
                            PdfInspectResult.Damaged("This PDF has no readable pages.")
                        } else {
                            PdfInspectResult.Ready(pageCount = count, sizeBytes = sizeBytes)
                        }
                    }
                }
            } catch (_: SecurityException) {
                PdfInspectResult.Locked
            } catch (e: PdfToolException) {
                if (e.isLocked) PdfInspectResult.Locked else PdfInspectResult.Damaged(e.userMessage)
            } catch (e: Throwable) {
                val msg = e.message.orEmpty().lowercase()
                if (msg.contains("password") || msg.contains("encrypt") || msg.contains("security")) {
                    PdfInspectResult.Locked
                } else {
                    PdfInspectResult.Damaged("This PDF looks damaged or could not be opened.")
                }
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    suspend fun renderPage(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        maxEdgePx: Int = 360,
        maxLowRamEdgePx: Int = 320
    ): Bitmap? = withContext(Dispatchers.IO) {
        val effectiveEdge = if (DeviceMemoryBudget.isLowRamDevice(context)) {
            maxEdgePx.coerceAtMost(maxLowRamEdgePx)
        } else {
            maxEdgePx
        }
        val key = cacheKey(uri.toString(), pageIndex, effectiveEdge)
        thumbCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        renderMutex.withLock {
            thumbCache.get(key)?.takeIf { !it.isRecycled }?.let { return@withLock it }
            var tempFile: File? = null
            try {
                val (pfd, tmp, _) = openSeekablePfdWithSize(context, uri)
                tempFile = tmp
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withLock null
                        renderer.openPage(pageIndex).use { page ->
                            renderPageOomSafe(page, effectiveEdge, retryHalfOnOom = true)?.also { bmp ->
                                thumbCache.put(key, bmp)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    /**
     * Renders a single high-resolution page bitmap for export behind the shared [renderMutex]
     * without evicting thumbnail cache entries unless OOM recovery requires it.
     * Caller is responsible for recycling the bitmap.
     */
    suspend fun renderPageForExport(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        maxEdgePx: Int = 1800
    ): Bitmap? = withContext(Dispatchers.IO) {
        val effectiveEdge = if (DeviceMemoryBudget.isLowRamDevice(context)) {
            maxEdgePx.coerceAtMost(1400)
        } else {
            maxEdgePx
        }
        renderMutex.withLock {
            var tempFile: File? = null
            try {
                val (pfd, tmp, _) = openSeekablePfdWithSize(context, uri)
                tempFile = tmp
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withLock null
                        renderer.openPage(pageIndex).use { page ->
                            renderPageOomSafe(page, effectiveEdge, retryHalfOnOom = true)
                        }
                    }
                }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    /**
     * Reads the exact upright visual width & height of [pageIndex] in PDF points (1/72 inch),
     * already accounting for CropBox and page rotation, without loading the whole PDF in PdfBox.
     */
    suspend fun readPageVisualSizePt(
        context: Context,
        uri: Uri,
        pageIndex: Int
    ): PdfPageSizePt? = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            var tempFile: File? = null
            try {
                val (pfd, tmp, _) = openSeekablePfdWithSize(context, uri)
                tempFile = tmp
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@withLock null
                        renderer.openPage(pageIndex).use { page ->
                            PdfPageSizePt(
                                widthPt = page.width.toFloat().coerceAtLeast(1f),
                                heightPt = page.height.toFloat().coerceAtLeast(1f)
                            )
                        }
                    }
                }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    private fun renderPageOomSafe(
        page: PdfRenderer.Page,
        targetEdgePx: Int,
        retryHalfOnOom: Boolean
    ): Bitmap? {
        val edges = if (retryHalfOnOom) {
            intArrayOf(targetEdgePx, (targetEdgePx / 2).coerceAtLeast(160))
        } else {
            intArrayOf(targetEdgePx)
        }
        val srcW = page.width.coerceAtLeast(1)
        val srcH = page.height.coerceAtLeast(1)
        for (edge in edges) {
            val scale = edge.toFloat() / max(srcW, srcH).toFloat()
            val outW = (srcW * scale).roundToInt().coerceIn(48, edge)
            val outH = (srcH * scale).roundToInt().coerceIn(48, edge)
            try {
                val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            } catch (_: OutOfMemoryError) {
                clearCache()
            }
        }
        return null
    }

    private fun cacheKey(uriString: String, pageIndex: Int, maxEdgePx: Int): String =
        "$uriString|$pageIndex|$maxEdgePx"

    private data class SeekableHandle(
        val pfd: ParcelFileDescriptor,
        val tempFile: File?,
        val sizeBytes: Long
    )

    private fun openSeekablePfdWithSize(context: Context, uri: Uri): SeekableHandle {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = File(uri.path ?: error("Invalid file path."))
            val pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
            return SeekableHandle(pfd = pfd, tempFile = null, sizeBytes = f.length())
        }
        val direct = runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            val size = pfd.statSize
            if (size >= 0L &&
                android.system.Os.lseek(pfd.fileDescriptor, 0L, android.system.OsConstants.SEEK_CUR) >= 0L
            ) {
                SeekableHandle(pfd = pfd, tempFile = null, sizeBytes = size)
            } else {
                pfd.close()
                null
            }
        }.getOrNull()
        if (direct != null) return direct

        val tmpDir = File(context.cacheDir, "pdf_thumb_tmp").apply { mkdirs() }
        val expectedBytes = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
        if (!DeviceMemoryBudget.hasEnoughStorage(tmpDir, expectedBytes.coerceAtLeast(0L))) {
            throw PdfToolException("Not enough free storage space to prepare this PDF.")
        }

        val tmp = File.createTempFile("thumb_src_", ".pdf", tmpDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out -> input.copyTo(out, 32 * 1024) }
            } ?: throw PdfToolException("Could not read PDF file.")
            val pfd = ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY)
            return SeekableHandle(pfd = pfd, tempFile = tmp, sizeBytes = tmp.length())
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }
}
