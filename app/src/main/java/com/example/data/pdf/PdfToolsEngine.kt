package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min

enum class PdfPageSizePreset(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    ORIGINAL("Original", 0, 0)
}

object PdfToolsEngine {

    /**
     * Parses a 1-indexed page-range expression like "1-3, 5, 8-10" into sorted, unique 1-indexed page numbers.
     */
    fun parsePageRanges(input: String, totalPages: Int): Result<List<Int>> {
        if (totalPages <= 0) {
            return Result.failure(IllegalArgumentException("This PDF has no pages."))
        }
        val cleaned = input.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter at least one page (e.g., 1-3, 5)."))
        }
        val selected = linkedSetOf<Int>()
        val parts = cleaned.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a valid page range (e.g., 1-3, 5)."))
        }
        for (part in parts) {
            if (part.contains('-')) {
                val bounds = part.split('-').map { it.trim() }
                if (bounds.size != 2) {
                    return Result.failure(IllegalArgumentException("Invalid range \"$part\"."))
                }
                val start = bounds[0].toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number in \"$part\"."))
                val end = bounds[1].toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number in \"$part\"."))
                if (start < 1 || end < 1 || start > totalPages || end > totalPages) {
                    return Result.failure(IllegalArgumentException("Pages must be between 1 and $totalPages."))
                }
                if (start <= end) {
                    for (p in start..end) selected.add(p)
                } else {
                    for (p in start downTo end) selected.add(p)
                }
            } else {
                val page = part.toIntOrNull()
                    ?: return Result.failure(IllegalArgumentException("Invalid page number \"$part\"."))
                if (page < 1 || page > totalPages) {
                    return Result.failure(IllegalArgumentException("Page $page is out of range (1–$totalPages)."))
                }
                selected.add(page)
            }
        }
        return if (selected.isEmpty()) {
            Result.failure(IllegalArgumentException("No pages selected."))
        } else {
            Result.success(selected.toList())
        }
    }

    private fun outputFile(context: Context, requestedName: String): File {
        val dir = File(context.filesDir, "imported_docs").apply { mkdirs() }
        val base = requestedName
            .trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace(Regex("[^a-zA-Z0-9._\\-\\s]"), "_")
            .trim('_', ' ', '.')
            .ifBlank { "Jupitorx_Document" }
            .take(64)
        var candidate = File(dir, "$base.pdf")
        var suffix = 2
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$suffix.pdf")
            suffix++
        }
        return candidate
    }

    private fun copyToTempPdf(context: Context, uri: Uri): File {
        val tmpDir = File(context.cacheDir, "pdf_cache").apply { mkdirs() }
        val tmp = File.createTempFile("tool_src_", ".pdf", tmpDir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out -> input.copyTo(out, 32 * 1024) }
        } ?: error("Could not read PDF file.")
        return tmp
    }

    private fun openSeekablePfd(context: Context, uri: Uri): Pair<ParcelFileDescriptor, File?> {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = File(uri.path ?: error("Invalid file path."))
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY) to null
        }
        val direct = runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            if (pfd.statSize > 0L &&
                android.system.Os.lseek(pfd.fileDescriptor, 0L, android.system.OsConstants.SEEK_CUR) >= 0L
            ) {
                pfd
            } else {
                pfd.close()
                null
            }
        }.getOrNull()
        if (direct != null) return direct to null
        val tmp = copyToTempPdf(context, uri)
        return ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY) to tmp
    }

    suspend fun getPageCount(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val (pfd, tmp) = openSeekablePfd(context, uri)
            tempFile = tmp
            pfd.use { fd ->
                PdfRenderer(fd).use { it.pageCount }
            }
        } catch (_: Throwable) {
            0
        } finally {
            runCatching { tempFile?.delete() }
        }
    }

    /**
     * Merges multiple PDFs into a single offline PDF saved inside Jupitorx's durable library directory.
     */
    suspend fun mergePdfs(
        context: Context,
        sourceUris: List<Uri>,
        outputName: String,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceUris.size >= 2) { "Select at least 2 PDF files to merge." }
            val pdfDoc = PdfDocument()
            val outFile = outputFile(context, outputName)
            var outPageIndex = 1
            try {
                sourceUris.forEachIndexed { fileIdx, uri ->
                    coroutineContext.ensureActive()
                    var tmpFile: File? = null
                    try {
                        val (pfd, tmp) = openSeekablePfd(context, uri)
                        tmpFile = tmp
                        pfd.use { fd ->
                            PdfRenderer(fd).use { renderer ->
                                val count = renderer.pageCount
                                for (i in 0 until count) {
                                    coroutineContext.ensureActive()
                                    renderPageIntoPdfDocument(renderer, i, pdfDoc, outPageIndex++)
                                    val fileFrac = (i + 1).toFloat() / count.coerceAtLeast(1)
                                    onProgress(((fileIdx + fileFrac) / sourceUris.size).coerceIn(0f, 0.96f))
                                }
                            }
                        }
                    } finally {
                        runCatching { tmpFile?.delete() }
                    }
                }
                FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }
                onProgress(1f)
                outFile
            } catch (t: Throwable) {
                runCatching { outFile.delete() }
                throw t
            } finally {
                runCatching { pdfDoc.close() }
            }
        }
    }

    /**
     * Extracts selected 1-indexed pages from a PDF into a new offline PDF.
     */
    suspend fun splitPdf(
        context: Context,
        sourceUri: Uri,
        pages1Indexed: List<Int>,
        outputName: String,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(pages1Indexed.isNotEmpty()) { "Select at least one page to extract." }
            val pdfDoc = PdfDocument()
            val outFile = outputFile(context, outputName)
            var tmpFile: File? = null
            try {
                val (pfd, tmp) = openSeekablePfd(context, sourceUri)
                tmpFile = tmp
                pfd.use { fd ->
                    PdfRenderer(fd).use { renderer ->
                        val total = renderer.pageCount
                        pages1Indexed.forEachIndexed { idx, pageOneBased ->
                            coroutineContext.ensureActive()
                            val zeroBased = pageOneBased - 1
                            require(zeroBased in 0 until total) { "Page $pageOneBased out of range." }
                            renderPageIntoPdfDocument(renderer, zeroBased, pdfDoc, idx + 1)
                            onProgress(((idx + 1).toFloat() / pages1Indexed.size).coerceIn(0f, 0.96f))
                        }
                    }
                }
                FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }
                onProgress(1f)
                outFile
            } catch (t: Throwable) {
                runCatching { outFile.delete() }
                throw t
            } finally {
                runCatching { pdfDoc.close() }
                runCatching { tmpFile?.delete() }
            }
        }
    }

    /**
     * Converts ordered images (via zero-permission Photo Picker URIs) into a crisp offline PDF.
     */
    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputName: String,
        pageSizePreset: PdfPageSizePreset = PdfPageSizePreset.A4,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(imageUris.isNotEmpty()) { "Pick at least one image." }
            val pdfDoc = PdfDocument()
            val outFile = outputFile(context, outputName)
            try {
                imageUris.forEachIndexed { idx, uri ->
                    coroutineContext.ensureActive()
                    val bitmap = decodeBoundedBitmap(context, uri, maxEdgePx = 1800)
                        ?: error("Could not decode image #${idx + 1}.")
                    try {
                        val pageW: Int
                        val pageH: Int
                        val margin: Float
                        if (pageSizePreset == PdfPageSizePreset.ORIGINAL) {
                            pageW = bitmap.width.coerceIn(200, 2400)
                            pageH = bitmap.height.coerceIn(200, 2400)
                            margin = 0f
                        } else {
                            // Auto-orient A4/Letter page to match image orientation
                            val landscape = bitmap.width > bitmap.height
                            pageW = if (landscape) pageSizePreset.heightPt else pageSizePreset.widthPt
                            pageH = if (landscape) pageSizePreset.widthPt else pageSizePreset.heightPt
                            margin = 20f
                        }
                        val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                        val page = pdfDoc.startPage(info)
                        val canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        val availW = (pageW - margin * 2).coerceAtLeast(10f)
                        val availH = (pageH - margin * 2).coerceAtLeast(10f)
                        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
                        val drawW = bitmap.width * scale
                        val drawH = bitmap.height * scale
                        val left = (pageW - drawW) * 0.5f
                        val top = (pageH - drawH) * 0.5f
                        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), null)
                        pdfDoc.finishPage(page)
                    } finally {
                        bitmap.recycle()
                    }
                    onProgress(((idx + 1).toFloat() / imageUris.size).coerceIn(0f, 0.96f))
                }
                FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }
                onProgress(1f)
                outFile
            } catch (t: Throwable) {
                runCatching { outFile.delete() }
                throw t
            } finally {
                runCatching { pdfDoc.close() }
            }
        }
    }

    private fun renderPageIntoPdfDocument(
        renderer: PdfRenderer,
        pageIndex: Int,
        targetDoc: PdfDocument,
        targetPageNumber: Int
    ) {
        renderer.openPage(pageIndex).use { srcPage ->
            val pageW = srcPage.width.coerceAtLeast(1)
            val pageH = srcPage.height.coerceAtLeast(1)
            // Render at ~2x resolution capped for crisp text without excessive memory
            val scale = min(2.0f, 1800f / maxOf(pageW, pageH).toFloat()).coerceAtLeast(1.0f)
            val bmpW = (pageW * scale).toInt().coerceIn(100, 2200)
            val bmpH = (pageH * scale).toInt().coerceIn(100, 2200)
            val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
            try {
                bmp.eraseColor(Color.WHITE)
                val matrix = Matrix().apply { postScale(bmpW.toFloat() / pageW, bmpH.toFloat() / pageH) }
                srcPage.render(bmp, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, targetPageNumber).create()
                val outPage = targetDoc.startPage(info)
                outPage.canvas.drawBitmap(bmp, null, RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()), null)
                targetDoc.finishPage(outPage)
            } finally {
                bmp.recycle()
            }
        }
    }

    private fun decodeBoundedBitmap(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null
        var sample = 1
        while (maxOf(boundsOpts.outWidth / sample, boundsOpts.outHeight / sample) > maxEdgePx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }
}
