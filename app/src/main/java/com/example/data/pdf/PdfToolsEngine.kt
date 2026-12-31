package com.example.data.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.reader.DeviceMemoryBudget
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class PdfPageSizePreset(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 595, 842),
    LETTER("Letter", 612, 792),
    ORIGINAL("Original", 0, 0)
}

enum class PdfCompressionLevel(
    val title: String,
    val subtitle: String,
    val maxImageEdgePx: Int,
    val jpegQuality: Float
) {
    SMALL("Smallest file", "Strong image compression, smaller size", 960, 0.52f),
    BALANCED("Balanced", "Great for sharing, keeps text crisp", 1280, 0.70f),
    HIGH("High quality", "Gentle compression, sharpest images", 1680, 0.84f)
}

enum class PdfImageFormat(val extension: String, val mimeType: String, val label: String) {
    JPG("jpg", "image/jpeg", "JPG"),
    PNG("png", "image/png", "PNG")
}

data class OrganisePageSpec(
    val sourcePageIndex0: Int,
    val rotationDeltaDeg: Int = 0
)

class PdfToolException(
    val userMessage: String,
    val isLocked: Boolean = false,
    cause: Throwable? = null
) : Exception(userMessage, cause)

data class PdfToolOutput(
    val file: File,
    val pageCount: Int,
    val sizeBytes: Long,
    val originalSizeBytes: Long = 0L
)

data class PdfImagesOutput(
    val files: List<File>,
    val format: PdfImageFormat,
    val totalSizeBytes: Long
)

data class DecryptedPdfSession(
    val tempFile: File,
    val pageCount: Int
)

enum class WatermarkPosition(val label: String) {
    CENTER("Center"),
    TILED("Tiled grid"),
    TOP("Top"),
    BOTTOM("Bottom")
}

data class WatermarkSpec(
    val text: String,
    val colorArgb: Int = 0xFF64748B.toInt(),
    val opacity: Float = 0.24f,
    val fontSizePt: Float = 44f,
    val rotationDeg: Float = -35f,
    val position: WatermarkPosition = WatermarkPosition.CENTER,
    val pages1Indexed: List<Int> = emptyList()
)

data class SignatureSpec(
    val strokes: List<List<Pair<Float, Float>>> = emptyList(),
    val typedText: String = "",
    val colorArgb: Int = 0xFF111827.toInt(),
    val strokeWidthNorm: Float = 0.014f,
    val pages1Indexed: List<Int> = emptyList(),
    val normX: Float = 0.52f,
    val normY: Float = 0.78f,
    val normWidth: Float = 0.36f,
    val aspectRatio: Float = 2.6f
)

object PdfToolsEngine {

    /**
     * Parses a 1-indexed page-range expression like "1-3, 5, 8-10" into unique 1-indexed page numbers.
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

    /**
     * Formats sorted 1-indexed page numbers into a compact expression (e.g., "1-3, 5, 8").
     */
    fun formatPageRanges(pages1Indexed: Collection<Int>): String {
        val sorted = pages1Indexed.distinct().sorted()
        if (sorted.isEmpty()) return ""
        val ranges = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == prev + 1) {
                prev = current
            } else {
                ranges.add(if (start == prev) "$start" else "$start-$prev")
                start = current
                prev = current
            }
        }
        ranges.add(if (start == prev) "$start" else "$start-$prev")
        return ranges.joinToString(", ")
    }

    @Volatile
    private var pdfBoxInitialized = false

    fun ensurePdfBoxInitialized(context: Context) {
        if (pdfBoxInitialized) return
        synchronized(this) {
            if (!pdfBoxInitialized) {
                com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            }
        }
    }

    private fun tempWorkDir(context: Context): File =
        File(context.cacheDir, "pdf_tools_tmp").apply { mkdirs() }

    private fun memorySetting(context: Context): MemoryUsageSetting {
        ensurePdfBoxInitialized(context)
        return MemoryUsageSetting.setupTempFileOnly().setTempDir(tempWorkDir(context))
    }

    private fun outputFile(context: Context, requestedName: String): File {
        val dir = File(context.filesDir, "imported_docs").apply { mkdirs() }
        val base = requestedName
            .trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .replace(Regex("[^a-zA-Z0-9._\\-\\s\\u0A80-\\u0AFF]"), "_")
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

    private fun ensureFreeStorage(directory: File, estimatedNeededBytes: Long) {
        if (!DeviceMemoryBudget.hasEnoughStorage(directory, estimatedNeededBytes.coerceAtLeast(0L))) {
            val availMb = DeviceMemoryBudget.formatMb(DeviceMemoryBudget.availableStorageBytes(directory))
            throw PdfToolException(
                userMessage = "Not enough free storage space ($availMb available). Free up space and try again."
            )
        }
    }

    private fun queryUriSizeBytes(context: Context, uri: Uri): Long {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = uri.path?.let { File(it) }
            if (f != null && f.exists()) return f.length()
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && c.moveToFirst() && !c.isNull(idx)) c.getLong(idx) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    /**
     * Resolves a readable seekable PDF [File] for PDFBox without duplicating existing local `file://` files.
     * Returns `Pair(file, ownsTempFile)` so callers only delete temporary cache copies.
     */
    private suspend fun resolveReadablePdfSource(
        context: Context,
        uri: Uri,
        prefix: String
    ): Pair<File, Boolean> {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = File(uri.path ?: throw PdfToolException("Invalid PDF file path."))
            if (!f.exists() || !f.canRead()) {
                throw PdfToolException("This PDF file is no longer accessible.")
            }
            if (f.length() == 0L) {
                throw PdfToolException("This PDF file is empty and has no pages.")
            }
            return f to false
        }

        val workDir = tempWorkDir(context)
        val expectedBytes = queryUriSizeBytes(context, uri)
        if (expectedBytes == 0L) {
            throw PdfToolException("One of the selected PDF files is empty.")
        }
        ensureFreeStorage(workDir, expectedBytes.coerceAtLeast(0L))

        val tmp = File.createTempFile(prefix, ".pdf", workDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw PdfToolException("Could not read one of the selected files.")
            input.use { src ->
                tmp.outputStream().use { dst ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = src.read(buf)
                        if (read < 0) break
                        dst.write(buf, 0, read)
                    }
                    dst.flush()
                }
            }
            if (tmp.length() == 0L) {
                throw PdfToolException("One of the selected PDF files is empty or unavailable.")
            }
            return tmp to true
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    /**
     * Writes generated PDF bytes into a sibling `.tmp` file first and promotes it to [outFile]
     * ONLY after writing succeeds cleanly, preventing half-written or corrupt output files.
     */
    private fun writeWithTempStaging(outFile: File, writer: (File) -> Unit) {
        outFile.parentFile?.mkdirs()
        val tmpOut = File(outFile.parentFile, ".${outFile.name}.${System.nanoTime()}.tmp")
        try {
            writer(tmpOut)
            if (!tmpOut.exists() || tmpOut.length() == 0L) {
                throw PdfToolException("Could not write PDF output cleanly.")
            }
            if (outFile.exists()) {
                outFile.delete()
            }
            if (!tmpOut.renameTo(outFile)) {
                tmpOut.inputStream().use { inp ->
                    FileOutputStream(outFile).use { fos -> inp.copyTo(fos, 32 * 1024) }
                }
                tmpOut.delete()
            }
        } catch (t: Throwable) {
            runCatching { tmpOut.delete() }
            runCatching { outFile.delete() }
            throw t
        }
    }

    private suspend fun copyUriToTempFile(context: Context, uri: Uri, prefix: String): File {
        val workDir = tempWorkDir(context)
        val expectedBytes = queryUriSizeBytes(context, uri)
        ensureFreeStorage(workDir, expectedBytes.coerceAtLeast(0L))
        val tmp = File.createTempFile(prefix, ".pdf", workDir)
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw PdfToolException("Could not read one of the selected files.")
            input.use { src ->
                tmp.outputStream().use { dst ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = src.read(buf)
                        if (read < 0) break
                        dst.write(buf, 0, read)
                    }
                    dst.flush()
                }
            }
            if (tmp.length() == 0L) {
                throw PdfToolException("One of the selected PDF files is empty or unavailable.")
            }
            return tmp
        } catch (t: Throwable) {
            runCatching { tmp.delete() }
            throw t
        }
    }

    private fun mapPdfError(t: Throwable, fallback: String): Throwable {
        if (t is kotlinx.coroutines.CancellationException) return t
        if (t is PdfToolException) return t
        return when (t) {
            is InvalidPasswordException -> PdfToolException(
                userMessage = "This PDF is password-protected. Unlock it first to use this tool.",
                isLocked = true,
                cause = t
            )
            is SecurityException -> PdfToolException(
                userMessage = "Permission expired for this file. Please choose it again.",
                cause = t
            )
            is IOException -> {
                val lower = t.message.orEmpty().lowercase()
                if (lower.contains("password") || lower.contains("encrypt") || lower.contains("decrypt")) {
                    PdfToolException(
                        userMessage = "This PDF is password-protected. Unlock it first to use this tool.",
                        isLocked = true,
                        cause = t
                    )
                } else {
                    PdfToolException(
                        userMessage = "This PDF looks damaged or incomplete and could not be processed.",
                        cause = t
                    )
                }
            }
            is OutOfMemoryError -> PdfToolException(
                userMessage = "Not enough memory available right now. Close background apps and try again.",
                cause = t
            )
            else -> PdfToolException(userMessage = fallback, cause = t)
        }
    }

    private suspend fun openSeekablePfd(context: Context, uri: Uri): Pair<ParcelFileDescriptor, File?> {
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
        val tmp = copyUriToTempFile(context, uri, "tool_src_")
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
     * Merges multiple PDFs using PdfBox-Android's [PDFMergerUtility] with temp-file-only memory
     * and staged `.tmp` output so text remains selectable and originals are never harmed.
     */
    suspend fun mergePdfs(
        context: Context,
        sourceUris: List<Uri>,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val tempFiles = mutableListOf<File>()
        val outFile = outputFile(context, outputName)
        try {
            if (sourceUris.size < 2) {
                throw PdfToolException("Select at least 2 PDF files to merge.")
            }
            val totalInputEstimate = sourceUris.sumOf { queryUriSizeBytes(context, it).coerceAtLeast(0L) }
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, totalInputEstimate)

            val merger = PDFMergerUtility()
            var totalPages = 0
            val memSetting = memorySetting(context)

            sourceUris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                onProgress(
                    (idx.toFloat() / sourceUris.size) * 0.45f,
                    "Checking file ${idx + 1} of ${sourceUris.size}…"
                )
                val (localFile, ownsTemp) = resolveReadablePdfSource(context, uri, "merge_${idx}_")
                if (ownsTemp) tempFiles.add(localFile)

                PDDocument.load(localFile, memSetting).use { doc ->
                    if (doc.isEncrypted) {
                        throw PdfToolException(
                            userMessage = "File #${idx + 1} is password-protected. Unlock it before merging.",
                            isLocked = true
                        )
                    }
                    totalPages += doc.numberOfPages
                }
                merger.addSource(localFile)
            }

            coroutineContext.ensureActive()
            onProgress(0.55f, "Merging $totalPages pages…")
            writeWithTempStaging(outFile) { tmpOut ->
                merger.destinationFileName = tmpOut.absolutePath
                merger.mergeDocuments(memSetting)
            }

            coroutineContext.ensureActive()
            onProgress(0.92f, "Finishing copy…")

            val finalPages = totalPages.coerceAtLeast(
                getPageCount(context, Uri.fromFile(outFile))
            )
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = finalPages,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not merge these PDFs."))
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
    }

    /**
     * Backward-compatible overload for callers expecting (Float) -> Unit and Result<File>.
     */
    suspend fun mergePdfs(
        context: Context,
        sourceUris: List<Uri>,
        outputName: String,
        onProgress: (Float) -> Unit
    ): Result<File> = mergePdfs(
        context = context,
        sourceUris = sourceUris,
        outputName = outputName,
        onProgress = { p, _ -> onProgress(p) }
    ).map { it.file }

    /**
     * Extracts selected 1-indexed pages using PdfBox-Android [PDDocument.importPage]
     * with temp-file-only memory so vector text stays crisp and selectable.
     */
    suspend fun splitPdf(
        context: Context,
        sourceUri: Uri,
        pages1Indexed: List<Int>,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var srcDoc: PDDocument? = null
        var targetDoc: PDDocument? = null
        try {
            if (pages1Indexed.isEmpty()) {
                throw PdfToolException("Select at least one page to extract.")
            }
            onProgress(0.08f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "split_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            srcDoc = PDDocument.load(resolvedFile, memSetting)
            if (srcDoc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to split pages.",
                    isLocked = true
                )
            }
            val total = srcDoc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            targetDoc = PDDocument(memSetting)
            pages1Indexed.forEachIndexed { idx, oneBased ->
                coroutineContext.ensureActive()
                val zeroBased = oneBased - 1
                if (zeroBased !in 0 until total) {
                    throw PdfToolException("Page $oneBased is out of range (1–$total).")
                }
                val page = srcDoc.getPage(zeroBased)
                targetDoc.importPage(page)
                val frac = 0.12f + 0.72f * ((idx + 1).toFloat() / pages1Indexed.size)
                onProgress(frac, "Extracting page ${idx + 1} of ${pages1Indexed.size}…")
            }

            coroutineContext.ensureActive()
            onProgress(0.90f, "Saving new PDF copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                targetDoc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = pages1Indexed.size,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not split this PDF."))
        } finally {
            runCatching { targetDoc?.close() }
            runCatching { srcDoc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Backward-compatible overload for callers expecting (Float) -> Unit and Result<File>.
     */
    suspend fun splitPdf(
        context: Context,
        sourceUri: Uri,
        pages1Indexed: List<Int>,
        outputName: String,
        onProgress: (Float) -> Unit
    ): Result<File> = splitPdf(
        context = context,
        sourceUri = sourceUri,
        pages1Indexed = pages1Indexed,
        outputName = outputName,
        onProgress = { p, _ -> onProgress(p) }
    ).map { it.file }

    /**
     * Copies a generated PDF into a user-chosen Storage Access Framework destination URI.
     * Never overwrites the original input file.
     */
    suspend fun copyFileToSafUri(
        context: Context,
        sourceFile: File,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: throw PdfToolException("Could not save to that location.")
            out.use { dst ->
                sourceFile.inputStream().use { src -> src.copyTo(dst, 32 * 1024) }
            }
            Unit
        }
    }

    /**
     * Compresses a PDF offline by downscaling large embedded raster images while leaving
     * vector text, fonts, and layout crisp and selectable. Never modifies the original file.
     */
    suspend fun compressPdf(
        context: Context,
        sourceUri: Uri,
        level: PdfCompressionLevel,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            onProgress(0.06f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "compress_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            val originalSize = resolvedFile.length()
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, originalSize)
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to compress it.",
                    isLocked = true
                )
            }
            val total = doc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            val processedImages = java.util.IdentityHashMap<COSBase, PDImageXObject>()
            val visitedForms = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<COSBase, Boolean>())

            for (pageIndex in 0 until total) {
                coroutineContext.ensureActive()
                val page = doc.getPage(pageIndex)
                page.resources?.let { res ->
                    compressResourcesImages(
                        doc = doc,
                        resources = res,
                        level = level,
                        processedImages = processedImages,
                        visitedForms = visitedForms,
                        depth = 0
                    )
                }
                val frac = 0.12f + 0.72f * ((pageIndex + 1).toFloat() / total)
                onProgress(frac, "Optimising page ${pageIndex + 1} of $total…")
            }

            coroutineContext.ensureActive()
            onProgress(0.90f, "Saving smaller copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total,
                    sizeBytes = outFile.length(),
                    originalSizeBytes = originalSize
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not compress this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    private fun compressResourcesImages(
        doc: PDDocument,
        resources: PDResources,
        level: PdfCompressionLevel,
        processedImages: MutableMap<COSBase, PDImageXObject>,
        visitedForms: MutableSet<COSBase>,
        depth: Int
    ) {
        if (depth > 4) return
        val names = runCatching { resources.xObjectNames?.toList().orEmpty() }.getOrElse { emptyList() }
        for (name in names) {
            val xobj = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xobj) {
                is PDFormXObject -> {
                    val key = xobj.cosObject
                    if (visitedForms.add(key)) {
                        xobj.resources?.let { nested ->
                            compressResourcesImages(
                                doc = doc,
                                resources = nested,
                                level = level,
                                processedImages = processedImages,
                                visitedForms = visitedForms,
                                depth = depth + 1
                            )
                        }
                    }
                }
                is PDImageXObject -> {
                    if (xobj.isStencil) continue
                    val cosKey = xobj.cosObject
                    val cached = processedImages[cosKey]
                    if (cached != null) {
                        resources.put(name, cached)
                        continue
                    }

                    val w = xobj.width
                    val h = xobj.height
                    if (w < 96 || h < 96) continue
                    val maxEdge = max(w, h)
                    val shouldResize = maxEdge > level.maxImageEdgePx
                    val alreadyJpeg = xobj.suffix.equals("jpg", ignoreCase = true) ||
                        xobj.suffix.equals("jpeg", ignoreCase = true)
                    if (!shouldResize && alreadyJpeg && level == PdfCompressionLevel.HIGH) continue

                    var decoded: Bitmap? = null
                    var scaled: Bitmap? = null
                    try {
                        decoded = runCatching { xobj.image }.getOrNull() ?: continue
                        val targetBitmap: Bitmap = if (shouldResize) {
                            val scale = level.maxImageEdgePx.toFloat() / max(decoded.width, decoded.height).coerceAtLeast(1)
                            val newW = (decoded.width * scale).roundToInt().coerceAtLeast(32)
                            val newH = (decoded.height * scale).roundToInt().coerceAtLeast(32)
                            scaled = Bitmap.createScaledBitmap(decoded, newW, newH, true)
                            scaled
                        } else {
                            decoded
                        }

                        val hasAlpha = targetBitmap.hasAlpha() || xobj.softMask != null
                        val replacement = if (hasAlpha) {
                            LosslessFactory.createFromImage(doc, targetBitmap)
                        } else {
                            JPEGFactory.createFromImage(doc, targetBitmap, level.jpegQuality)
                        }
                        processedImages[cosKey] = replacement
                        resources.put(name, replacement)
                    } catch (_: OutOfMemoryError) {
                        // Skip oversized bitmap safely rather than crashing low-memory devices
                    } catch (_: Throwable) {
                        // Skip unusual embedded image formats so the rest of the PDF compresses cleanly
                    } finally {
                        if (scaled != null && scaled !== decoded) {
                            runCatching { scaled.recycle() }
                        }
                        runCatching { decoded?.recycle() }
                    }
                }
            }
        }
    }

    /**
     * Reorders, rotates, and/or deletes pages according to [pageSpecs], saving a brand-new copy.
     */
    suspend fun organisePagesPdf(
        context: Context,
        sourceUri: Uri,
        pageSpecs: List<OrganisePageSpec>,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var srcDoc: PDDocument? = null
        var targetDoc: PDDocument? = null
        try {
            if (pageSpecs.isEmpty()) {
                throw PdfToolException("Keep at least one page before saving.")
            }
            onProgress(0.08f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "organise_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            srcDoc = PDDocument.load(resolvedFile, memSetting)
            if (srcDoc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to organise pages.",
                    isLocked = true
                )
            }
            val total = srcDoc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            targetDoc = PDDocument(memSetting)
            pageSpecs.forEachIndexed { idx, spec ->
                coroutineContext.ensureActive()
                if (spec.sourcePageIndex0 !in 0 until total) {
                    throw PdfToolException("Page ${spec.sourcePageIndex0 + 1} is out of range (1–$total).")
                }
                val srcPage = srcDoc.getPage(spec.sourcePageIndex0)
                val imported = targetDoc.importPage(srcPage)
                val nextRotation = (((imported.rotation + spec.rotationDeltaDeg) % 360) + 360) % 360
                imported.rotation = nextRotation
                val frac = 0.14f + 0.72f * ((idx + 1).toFloat() / pageSpecs.size)
                onProgress(frac, "Preparing page ${idx + 1} of ${pageSpecs.size}…")
            }

            coroutineContext.ensureActive()
            onProgress(0.92f, "Saving organised PDF…")
            writeWithTempStaging(outFile) { tmpOut ->
                targetDoc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = pageSpecs.size,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not save the organised PDF."))
        } finally {
            runCatching { targetDoc?.close() }
            runCatching { srcDoc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Converts ordered images (via zero-permission Photo Picker URIs) into a crisp offline PDF
     * with EXIF orientation support and bounded memory decoding.
     */
    suspend fun imagesToPdfOutput(
        context: Context,
        imageUris: List<Uri>,
        outputName: String,
        pageSizePreset: PdfPageSizePreset = PdfPageSizePreset.A4,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        val pdfDoc = PdfDocument()
        try {
            if (imageUris.isEmpty()) {
                throw PdfToolException("Pick at least one photo to convert.")
            }
            val estImageBytes = imageUris.sumOf { queryUriSizeBytes(context, it).coerceAtLeast(0L) }
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, estImageBytes)

            imageUris.forEachIndexed { idx, uri ->
                coroutineContext.ensureActive()
                onProgress(
                    0.06f + 0.84f * (idx.toFloat() / imageUris.size),
                    "Adding photo ${idx + 1} of ${imageUris.size}…"
                )
                val bitmap = decodeBoundedBitmapWithExif(context, uri, maxEdgePx = 1800)
                    ?: throw PdfToolException("Could not read image #${idx + 1}. Try selecting it again.")
                try {
                    val pageW: Int
                    val pageH: Int
                    val margin: Float
                    if (pageSizePreset == PdfPageSizePreset.ORIGINAL) {
                        pageW = bitmap.width.coerceIn(200, 2400)
                        pageH = bitmap.height.coerceIn(200, 2400)
                        margin = 0f
                    } else {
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
            }
            coroutineContext.ensureActive()
            onProgress(0.94f, "Writing PDF file…")
            writeWithTempStaging(outFile) { tmpOut ->
                FileOutputStream(tmpOut).use { fos -> pdfDoc.writeTo(fos) }
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = imageUris.size,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not convert these images into a PDF."))
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    /**
     * Backward-compatible overload for callers expecting (Float) -> Unit and Result<File>.
     */
    suspend fun imagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputName: String,
        pageSizePreset: PdfPageSizePreset = PdfPageSizePreset.A4,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = imagesToPdfOutput(
        context = context,
        imageUris = imageUris,
        outputName = outputName,
        pageSizePreset = pageSizePreset,
        onProgress = { p, _ -> onProgress(p) }
    ).map { it.file }

    /**
     * Renders selected 1-indexed pages into crisp JPG or PNG files inside app cache/pdf_cache,
     * one page at a time behind the shared PdfThumbnailRenderer mutex.
     */
    suspend fun pdfToImages(
        context: Context,
        sourceUri: Uri,
        sourceDisplayName: String,
        pages1Indexed: List<Int>,
        format: PdfImageFormat,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfImagesOutput> = withContext(Dispatchers.IO) {
        var tempSrc: File? = null
        var ownsTemp = false
        val createdFiles = mutableListOf<File>()
        try {
            if (pages1Indexed.isEmpty()) {
                throw PdfToolException("Select at least one page to convert.")
            }
            onProgress(0.06f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "pdf2img_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            val exportRoot = File(context.cacheDir, "pdf_cache").apply { mkdirs() }
            ensureFreeStorage(exportRoot, pages1Indexed.size.toLong() * 2L * 1024L * 1024L)
            val localUri = Uri.fromFile(resolvedFile)

            val info = PdfThumbnailRenderer.inspectPdf(context, localUri)
            val total = when (info) {
                is PdfInspectResult.Ready -> info.pageCount
                PdfInspectResult.Locked -> throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to export images.",
                    isLocked = true
                )
                is PdfInspectResult.Damaged -> throw PdfToolException(info.message)
            }

            val base = sourceDisplayName
                .trim()
                .removeSuffix(".pdf")
                .removeSuffix(".PDF")
                .replace(Regex("[^a-zA-Z0-9._\\-\\s\\u0A80-\\u0AFF]"), "_")
                .trim('_', ' ', '.')
                .ifBlank { "Jupitorx_Page" }
                .take(40)

            val exportDir = File(exportRoot, "img_export_${System.currentTimeMillis()}").apply {
                mkdirs()
            }

            pages1Indexed.forEachIndexed { idx, oneBased ->
                coroutineContext.ensureActive()
                val zeroBased = oneBased - 1
                if (zeroBased !in 0 until total) {
                    throw PdfToolException("Page $oneBased is out of range (1–$total).")
                }
                val frac = 0.12f + 0.84f * (idx.toFloat() / pages1Indexed.size)
                onProgress(frac, "Rendering page $oneBased (${idx + 1} of ${pages1Indexed.size})…")

                val bitmap = PdfThumbnailRenderer.renderPageForExport(
                    context = context,
                    uri = localUri,
                    pageIndex = zeroBased,
                    maxEdgePx = 1800
                ) ?: throw PdfToolException("Could not render page $oneBased.")

                val imgFile = File(exportDir, "${base}_page_$oneBased.${format.extension}")
                try {
                    writeWithTempStaging(imgFile) { tmpImg ->
                        FileOutputStream(tmpImg).use { fos ->
                            val compressFormat = if (format == PdfImageFormat.PNG) {
                                Bitmap.CompressFormat.PNG
                            } else {
                                Bitmap.CompressFormat.JPEG
                            }
                            val quality = if (format == PdfImageFormat.PNG) 100 else 92
                            if (!bitmap.compress(compressFormat, quality, fos)) {
                                throw PdfToolException("Could not write image for page $oneBased.")
                            }
                        }
                    }
                    createdFiles.add(imgFile)
                } finally {
                    bitmap.recycle()
                }
            }

            onProgress(1f, "Done")
            val totalBytes = createdFiles.sumOf { it.length() }
            Result.success(
                PdfImagesOutput(
                    files = createdFiles,
                    format = format,
                    totalSizeBytes = totalBytes
                )
            )
        } catch (t: Throwable) {
            createdFiles.forEach { runCatching { it.delete() } }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not convert this PDF into images."))
        } finally {
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Saves exported page images to Pictures/Jupitorx via MediaStore (API 29+, zero permissions).
     */
    suspend fun saveImagesToDeviceGallery(
        context: Context,
        output: PdfImagesOutput
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw PdfToolException("Choose a folder on Android 8/9 to save images.")
            }
            var saved = 0
            val resolver = context.contentResolver
            for (file in output.files) {
                coroutineContext.ensureActive()
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
                    put(MediaStore.Images.Media.MIME_TYPE, output.format.mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Jupitorx")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw PdfToolException("Could not create entry in Pictures/Jupitorx.")
                try {
                    resolver.openOutputStream(itemUri)?.use { dst ->
                        file.inputStream().use { src -> src.copyTo(dst, 32 * 1024) }
                    } ?: throw PdfToolException("Could not write ${file.name} to gallery.")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    saved++
                } catch (e: Throwable) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
            }
            saved
        }
    }

    /**
     * Saves exported page images into a user-chosen SAF folder URI (works on all Android versions).
     */
    suspend fun saveImagesToTreeUri(
        context: Context,
        treeUri: Uri,
        output: PdfImagesOutput
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val resolver = context.contentResolver
            var saved = 0
            for (file in output.files) {
                coroutineContext.ensureActive()
                val created = DocumentsContract.createDocument(
                    resolver,
                    parentDocUri,
                    output.format.mimeType,
                    file.name
                ) ?: throw PdfToolException("Could not create ${file.name} in the chosen folder.")
                resolver.openOutputStream(created)?.use { dst ->
                    file.inputStream().use { src -> src.copyTo(dst, 32 * 1024) }
                } ?: throw PdfToolException("Could not write ${file.name}.")
                saved++
            }
            saved
        }
    }

    /**
     * Launches Android Sharesheet with all generated images via FileProvider.
     */
    fun shareImageFiles(context: Context, output: PdfImagesOutput) {
        val uris = ArrayList<Uri>(output.files.size)
        for (file in output.files) {
            if (!file.exists()) continue
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            uris.add(uri)
        }
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = output.format.mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = output.format.mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val chooser = Intent.createChooser(intent, "Share ${uris.size} page image${if (uris.size == 1) "" else "s"}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }

    /**
     * Protects a PDF with AES-256 encryption using PdfBox-Android [StandardProtectionPolicy].
     */
    suspend fun lockPdf(
        context: Context,
        sourceUri: Uri,
        password: String,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (password.length < 4) {
                throw PdfToolException("Use a password with at least 4 characters.")
            }
            onProgress(0.12f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "lock_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is already password-protected. Unlock it first before setting a new password.",
                    isLocked = true
                )
            }
            val total = doc.numberOfPages
            onProgress(0.45f, "Applying AES-256 encryption…")
            val accessPermission = AccessPermission()
            val policy = StandardProtectionPolicy(password, password, accessPermission).apply {
                encryptionKeyLength = 256
                isPreferAES = true
            }
            doc.protect(policy)

            coroutineContext.ensureActive()
            onProgress(0.85f, "Saving locked PDF…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total.coerceAtLeast(1),
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not password-protect this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Unlocks a password-protected PDF only when the correct password is provided.
     */
    suspend fun unlockPdf(
        context: Context,
        sourceUri: Uri,
        password: String,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (password.isEmpty()) {
                throw PdfToolException("Enter the PDF password to unlock it.", isLocked = true)
            }
            onProgress(0.15f, "Checking password…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "unlock_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = try {
                PDDocument.load(resolvedFile, password, memSetting)
            } catch (e: InvalidPasswordException) {
                throw PdfToolException(
                    userMessage = "Wrong password. Please check and try again.",
                    isLocked = true,
                    cause = e
                )
            }

            if (!doc.isEncrypted) {
                throw PdfToolException("This PDF is not password-protected.")
            }

            val total = doc.numberOfPages
            onProgress(0.58f, "Removing password protection…")
            doc.isAllSecurityToBeRemoved = true

            coroutineContext.ensureActive()
            onProgress(0.86f, "Saving unlocked copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total.coerceAtLeast(1),
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not unlock this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    private fun decodeBoundedBitmapWithExif(context: Context, uri: Uri, maxEdgePx: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: return null
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        var sample = 1
        while (maxOf(boundsOpts.outWidth / sample, boundsOpts.outHeight / sample) > maxEdgePx) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null

        val matrix = Matrix()
        var needsTransform = true
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> needsTransform = false
        }
        if (!needsTransform) return raw
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) {
            raw.recycle()
        }
        return rotated
    }

    /**
     * Verifies whether a PDF can be edited offline with PdfBox-Android (not encrypted or damaged).
     */
    suspend fun checkPdfEditable(
        context: Context,
        sourceUri: Uri
    ): Result<Int> = withContext(Dispatchers.IO) {
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "edit_chk_")
            tempSrc = resolvedFile
            ownsTemp = owns
            doc = PDDocument.load(resolvedFile, memorySetting(context))
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it from the Tools tab before editing.",
                    isLocked = true
                )
            }
            val count = doc.numberOfPages
            if (count <= 0) {
                throw PdfToolException("This PDF has no editable pages.")
            }
            Result.success(count)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "This PDF could not be opened for editing."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Creates a configured [TextPaint] matching both the in-viewer overlay and saved PDF output.
     */
    internal fun buildAnnotationTextPaint(
        context: Context,
        note: PdfAnnotation.TextNote,
        textSizePx: Float
    ): TextPaint {
        val hasGujarati = note.text.any { it in '\u0A80'..'\u0AFF' }
        val fontRes = if (hasGujarati) R.font.noto_sans_gujarati else R.font.manrope
        val baseTypeface = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
            ?: Typeface.SANS_SERIF
        val styleFlags = when {
            note.isBold && note.isItalic -> Typeface.BOLD_ITALIC
            note.isBold -> Typeface.BOLD
            note.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val styledTypeface = Typeface.create(baseTypeface, styleFlags)
        return TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = note.colorArgb
            textSize = textSizePx.coerceAtLeast(8f)
            typeface = styledTypeface
            isUnderlineText = note.isUnderline
            isStrikeThruText = note.isStrikethrough
            if (note.isBold && !styledTypeface.isBold) {
                isFakeBoldText = true
            }
            if (note.isItalic && !styledTypeface.isItalic) {
                textSkewX = -0.22f
            }
        }
    }

    internal fun buildAnnotationStaticLayout(
        text: String,
        paint: TextPaint,
        contentWidthPx: Int
    ): StaticLayout {
        val safeWidth = contentWidthPx.coerceAtLeast(16)
        val display = if (text.isEmpty()) " " else text
        return StaticLayout.Builder
            .obtain(display, 0, display.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    /**
     * Stamps [annotations] (styled text boxes, highlights, underlines/strikethroughs, and ink strokes)
     * onto a brand-new offline PDF copy without touching the original file.
     */
    suspend fun saveAnnotatedPdf(
        context: Context,
        sourceUri: Uri,
        annotations: List<PdfAnnotation>,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (annotations.isEmpty()) {
                throw PdfToolException("Add text, highlights, or ink before saving.")
            }
            onProgress(0.08f, "Preparing PDF document…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "annotate_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first before saving edits.",
                    isLocked = true
                )
            }
            val totalPages = doc.numberOfPages
            if (totalPages <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            val byPage = annotations
                .filter { it.pageIndex in 0 until totalPages }
                .groupBy { it.pageIndex }
            val pageEntries = byPage.entries.toList()

            pageEntries.forEachIndexed { idx, (pageIdx, pageAnnotations) ->
                coroutineContext.ensureActive()
                val frac = 0.14f + 0.72f * ((idx + 1).toFloat() / pageEntries.size.coerceAtLeast(1))
                onProgress(frac, "Applying edits to page ${pageIdx + 1}…")

                val page = doc.getPage(pageIdx)
                val cropBox = page.cropBox ?: page.mediaBox
                val rot = PdfCoordinateMapper.normalizeRotation(page.rotation)
                val cbX = cropBox.lowerLeftX
                val cbY = cropBox.lowerLeftY
                val cbW = cropBox.width.coerceAtLeast(1f)
                val cbH = cropBox.height.coerceAtLeast(1f)
                val visPageW = if (rot == 90 || rot == 270) cbH else cbW
                val visPageH = if (rot == 90 || rot == 270) cbW else cbH

                // Render order: highlights underneath -> line markups -> ink strokes -> text boxes on top
                val highlights = pageAnnotations.filterIsInstance<PdfAnnotation.HighlightRect>()
                val lines = pageAnnotations.filterIsInstance<PdfAnnotation.LineMarkup>()
                val inks = pageAnnotations.filterIsInstance<PdfAnnotation.InkStroke>()
                val texts = pageAnnotations.filterIsInstance<PdfAnnotation.TextNote>()

                val stream = PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                )
                try {
                    // 1. Translucent vector highlights (keeps underlying PDF text crisp & selectable)
                    for (hl in highlights) {
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = hl.alpha.coerceIn(0.12f, 0.75f)
                        }
                        stream.setGraphicsStateParameters(gs)
                        stream.setNonStrokingColor(
                            Color.red(hl.colorArgb),
                            Color.green(hl.colorArgb),
                            Color.blue(hl.colorArgb)
                        )
                        val left = min(hl.normLeft, hl.normRight).coerceIn(0f, 1f)
                        val right = max(hl.normLeft, hl.normRight).coerceIn(0f, 1f)
                        val top = min(hl.normTop, hl.normBottom).coerceIn(0f, 1f)
                        val bottom = max(hl.normTop, hl.normBottom).coerceIn(0f, 1f)
                        val (p1x, p1y) = PdfCoordinateMapper.visualNormToPdfPoint(left, top, cbX, cbY, cbW, cbH, rot)
                        val (p2x, p2y) = PdfCoordinateMapper.visualNormToPdfPoint(right, top, cbX, cbY, cbW, cbH, rot)
                        val (p3x, p3y) = PdfCoordinateMapper.visualNormToPdfPoint(right, bottom, cbX, cbY, cbW, cbH, rot)
                        val (p4x, p4y) = PdfCoordinateMapper.visualNormToPdfPoint(left, bottom, cbX, cbY, cbW, cbH, rot)
                        stream.moveTo(p1x, p1y)
                        stream.lineTo(p2x, p2y)
                        stream.lineTo(p3x, p3y)
                        stream.lineTo(p4x, p4y)
                        stream.closePath()
                        stream.fill()
                    }

                    // Restore opaque graphics state for lines, ink strokes, and text stamps
                    val opaqueGs = PDExtendedGraphicsState().apply {
                        nonStrokingAlphaConstant = 1f
                        strokingAlphaConstant = 1f
                    }
                    stream.setGraphicsStateParameters(opaqueGs)

                    // 2. Crisp vector underlines & strikethroughs
                    for (line in lines) {
                        stream.setStrokingColor(
                            Color.red(line.colorArgb),
                            Color.green(line.colorArgb),
                            Color.blue(line.colorArgb)
                        )
                        stream.setLineCapStyle(1)
                        stream.setLineWidth((line.strokeWidthNorm * visPageW).coerceIn(0.8f, 14f))
                        val (sx, sy) = PdfCoordinateMapper.visualNormToPdfPoint(
                            line.startX,
                            line.startY,
                            cbX,
                            cbY,
                            cbW,
                            cbH,
                            rot
                        )
                        val (ex, ey) = PdfCoordinateMapper.visualNormToPdfPoint(
                            line.endX,
                            line.endY,
                            cbX,
                            cbY,
                            cbW,
                            cbH,
                            rot
                        )
                        stream.moveTo(sx, sy)
                        stream.lineTo(ex, ey)
                        stream.stroke()
                    }

                    // 3. Freehand vector ink strokes
                    for (ink in inks) {
                        if (ink.points.size < 2) continue
                        stream.setStrokingColor(
                            Color.red(ink.colorArgb),
                            Color.green(ink.colorArgb),
                            Color.blue(ink.colorArgb)
                        )
                        stream.setLineCapStyle(1)
                        stream.setLineJoinStyle(1)
                        stream.setLineWidth((ink.strokeWidthNorm * visPageW).coerceIn(0.9f, 22f))
                        val (firstX, firstY) = PdfCoordinateMapper.visualNormToPdfPoint(
                            ink.points.first().first,
                            ink.points.first().second,
                            cbX,
                            cbY,
                            cbW,
                            cbH,
                            rot
                        )
                        stream.moveTo(firstX, firstY)
                        for (i in 1 until ink.points.size) {
                            val pt = ink.points[i]
                            val (px, py) = PdfCoordinateMapper.visualNormToPdfPoint(
                                pt.first,
                                pt.second,
                                cbX,
                                cbY,
                                cbW,
                                cbH,
                                rot
                            )
                            stream.lineTo(px, py)
                        }
                        stream.stroke()
                    }

                    // 4. Styled text annotations (Bold, Italic, Underline, Strikethrough, Color, BG, Gujarati)
                    for (note in texts) {
                        if (note.text.isBlank()) continue
                        val boxWidthPt = (note.normWidth.coerceIn(0.14f, 0.94f) * visPageW)
                        val renderScale = (1600f / max(boxWidthPt, 120f)).coerceIn(2.5f, 4.5f)
                        val boxWidthPx = (boxWidthPt * renderScale).roundToInt().coerceIn(64, 1800)
                        val padXPx = visPageW * 0.012f * renderScale
                        val padYPx = visPageW * 0.008f * renderScale
                        val fontSizePx = visPageW * (note.fontSizePt / 595f) * renderScale
                        val textPaint = buildAnnotationTextPaint(context, note, fontSizePx)
                        val contentWidthPx = (boxWidthPx - padXPx * 2f).roundToInt().coerceAtLeast(24)
                        val layout = buildAnnotationStaticLayout(note.text, textPaint, contentWidthPx)
                        val boxHeightPx = (layout.height + padYPx * 2f).roundToInt().coerceIn(24, 2200)

                        val bmp = Bitmap.createBitmap(boxWidthPx, boxHeightPx, Bitmap.Config.ARGB_8888)
                        try {
                            val bmpCanvas = Canvas(bmp)
                            note.backgroundColorArgb?.let { bgColor ->
                                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = bgColor
                                    style = Paint.Style.FILL
                                }
                                val corner = padXPx * 0.7f
                                bmpCanvas.drawRoundRect(
                                    RectF(0f, 0f, boxWidthPx.toFloat(), boxHeightPx.toFloat()),
                                    corner,
                                    corner,
                                    bgPaint
                                )
                            }
                            bmpCanvas.save()
                            bmpCanvas.translate(padXPx, padYPx)
                            layout.draw(bmpCanvas)
                            bmpCanvas.restore()

                            val pdImage = LosslessFactory.createFromImage(doc, bmp)
                            val visWidthNorm = (boxWidthPx / renderScale) / visPageW
                            val visHeightNorm = (boxHeightPx / renderScale) / visPageH
                            val sxLeft = note.normX.coerceIn(0f, (1f - visWidthNorm).coerceAtLeast(0f))
                            val syTop = note.normY.coerceIn(0f, (1f - visHeightNorm).coerceAtLeast(0f))
                            val sxRight = (sxLeft + visWidthNorm).coerceAtMost(1f)
                            val syBottom = (syTop + visHeightNorm).coerceAtMost(1f)
                            val m = PdfCoordinateMapper.computeUprightBoxMatrix(
                                sxLeft = sxLeft,
                                syTop = syTop,
                                sxRight = sxRight,
                                syBottom = syBottom,
                                lowerLeftX = cbX,
                                lowerLeftY = cbY,
                                cropWidth = cbW,
                                cropHeight = cbH,
                                rotationDeg = rot
                            )
                            stream.drawImage(
                                pdImage,
                                com.tom_roush.pdfbox.util.Matrix(m[0], m[1], m[2], m[3], m[4], m[5])
                            )
                        } finally {
                            runCatching { bmp.recycle() }
                        }
                    }
                } finally {
                    runCatching { stream.close() }
                }
            }

            coroutineContext.ensureActive()
            onProgress(0.92f, "Saving edited PDF copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = totalPages,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not save edits to this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Decrypts a password-protected PDF into a private session temp file inside
     * `cacheDir/pdf_unlocked_session/` so Android's PdfRenderer can display it smoothly
     * without ever modifying the original encrypted document.
     */
    suspend fun decryptPdfToTempFile(
        context: Context,
        sourceUri: Uri,
        password: String
    ): Result<DecryptedPdfSession> = withContext(Dispatchers.IO) {
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        val sessionDir = File(context.cacheDir, "pdf_unlocked_session").apply { mkdirs() }
        val outFile = File.createTempFile("unlocked_session_", ".pdf", sessionDir)
        try {
            if (password.isEmpty()) {
                throw PdfToolException("Enter the password to open this PDF.", isLocked = true)
            }
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "decrypt_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(sessionDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = try {
                PDDocument.load(resolvedFile, password, memSetting)
            } catch (e: InvalidPasswordException) {
                throw PdfToolException(
                    userMessage = "Incorrect password. Please try again.",
                    isLocked = true,
                    cause = e
                )
            }

            if (doc.numberOfPages <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            val pageCount = doc.numberOfPages
            if (doc.isEncrypted) {
                doc.isAllSecurityToBeRemoved = true
            }
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            Result.success(DecryptedPdfSession(tempFile = outFile, pageCount = pageCount))
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            val mapped = if (t is PdfToolException) {
                t
            } else {
                val msg = t.message.orEmpty().lowercase()
                if (msg.contains("password") || msg.contains("decrypt") || msg.contains("bad key")) {
                    PdfToolException("Incorrect password. Please try again.", isLocked = true, cause = t)
                } else {
                    mapPdfError(t, "Could not unlock this PDF with that password.")
                }
            }
            Result.failure(mapped)
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Checks whether a PDF is encrypted according to PdfBox (catches both user- and owner-password PDFs).
     */
    suspend fun isPdfEncrypted(
        context: Context,
        sourceUri: Uri
    ): Boolean = withContext(Dispatchers.IO) {
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "enc_chk_")
            tempSrc = resolvedFile
            ownsTemp = owns
            doc = PDDocument.load(resolvedFile, memorySetting(context))
            doc.isEncrypted
        } catch (_: InvalidPasswordException) {
            true
        } catch (t: Throwable) {
            val lower = t.message.orEmpty().lowercase()
            lower.contains("password") || lower.contains("encrypt") || lower.contains("security")
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Renders a crisp transparent watermark overlay bitmap for [spec], supporting Unicode/Gujarati text.
     */
    internal fun renderWatermarkBitmap(
        context: Context,
        spec: WatermarkSpec,
        pageWidthPx: Int,
        pageHeightPx: Int
    ): Bitmap {
        val w = pageWidthPx.coerceIn(240, 1400)
        val h = pageHeightPx.coerceIn(240, 1800)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val text = spec.text.trim()
        if (text.isEmpty()) return bmp

        val hasGujarati = text.any { it in '\u0A80'..'\u0AFF' }
        val fontRes = if (hasGujarati) R.font.noto_sans_gujarati else R.font.manrope
        val baseTypeface = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
            ?: Typeface.SANS_SERIF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = spec.colorArgb
            alpha = (spec.opacity.coerceIn(0.06f, 0.90f) * 255f).roundToInt().coerceIn(15, 230)
            textSize = (w * (spec.fontSizePt / 595f)).coerceIn(14f, w * 0.24f)
            typeface = Typeface.create(baseTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) * 0.5f

        when (spec.position) {
            WatermarkPosition.CENTER -> {
                canvas.save()
                canvas.translate(w * 0.5f, h * 0.5f)
                canvas.rotate(spec.rotationDeg)
                drawMultilineCentered(canvas, text, paint, baselineOffset)
                canvas.restore()
            }
            WatermarkPosition.TOP -> {
                canvas.save()
                canvas.translate(w * 0.5f, h * 0.13f)
                canvas.rotate(spec.rotationDeg.coerceIn(-25f, 25f))
                drawMultilineCentered(canvas, text, paint, baselineOffset)
                canvas.restore()
            }
            WatermarkPosition.BOTTOM -> {
                canvas.save()
                canvas.translate(w * 0.5f, h * 0.87f)
                canvas.rotate(spec.rotationDeg.coerceIn(-25f, 25f))
                drawMultilineCentered(canvas, text, paint, baselineOffset)
                canvas.restore()
            }
            WatermarkPosition.TILED -> {
                val tiledSize = (paint.textSize * 0.68f).coerceIn(12f, w * 0.14f)
                paint.textSize = tiledSize
                val tfm = paint.fontMetrics
                val tileBase = -(tfm.ascent + tfm.descent) * 0.5f
                val stepX = max(paint.measureText(text) * 1.45f, w * 0.34f)
                val stepY = max(tiledSize * 4.2f, h * 0.18f)
                val angle = if (kotlin.math.abs(spec.rotationDeg) < 1f) -32f else spec.rotationDeg
                canvas.save()
                canvas.translate(w * 0.5f, h * 0.5f)
                canvas.rotate(angle)
                val span = max(w, h) * 1.45f
                var row = 0
                var y = -span
                while (y <= span) {
                    val xShift = if (row % 2 == 0) 0f else stepX * 0.5f
                    var x = -span + xShift
                    while (x <= span) {
                        canvas.drawText(text, x, y + tileBase, paint)
                        x += stepX
                    }
                    y += stepY
                    row++
                }
                canvas.restore()
            }
        }
        return bmp
    }

    private fun drawMultilineCentered(
        canvas: Canvas,
        text: String,
        paint: Paint,
        baselineOffset: Float
    ) {
        val lines = text.split('\n').map { it.trimEnd() }
        if (lines.size <= 1) {
            canvas.drawText(text, 0f, baselineOffset, paint)
            return
        }
        val lineHeight = paint.textSize * 1.2f
        val totalHeight = (lines.size - 1) * lineHeight
        val startY = -totalHeight * 0.5f + baselineOffset
        lines.forEachIndexed { i, line ->
            canvas.drawText(line, 0f, startY + i * lineHeight, paint)
        }
    }

    /**
     * Stamps a crisp transparent text watermark across selected pages of a PDF copy.
     * Reuses a single overlay [PDImageXObject] across matching pages so output size stays small.
     */
    suspend fun watermarkPdf(
        context: Context,
        sourceUri: Uri,
        spec: WatermarkSpec,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (spec.text.isBlank()) {
                throw PdfToolException("Enter watermark text first.")
            }
            onProgress(0.08f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "watermark_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to add a watermark.",
                    isLocked = true
                )
            }
            val total = doc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            val targets = if (spec.pages1Indexed.isEmpty()) {
                (0 until total).toList()
            } else {
                spec.pages1Indexed.map { it - 1 }.filter { it in 0 until total }.distinct().sorted()
            }
            if (targets.isEmpty()) {
                throw PdfToolException("Select at least one valid page to watermark.")
            }

            // Cache rendered watermark images keyed by rounded aspect ratio so identical pages reuse 1 image
            val imageCache = HashMap<Int, PDImageXObject>()

            targets.forEachIndexed { idx, pageIdx ->
                coroutineContext.ensureActive()
                val frac = 0.14f + 0.74f * ((idx + 1).toFloat() / targets.size)
                onProgress(frac, "Watermarking page ${pageIdx + 1} (${idx + 1} of ${targets.size})…")

                val page = doc.getPage(pageIdx)
                val cropBox = page.cropBox ?: page.mediaBox
                val rot = PdfCoordinateMapper.normalizeRotation(page.rotation)
                val cbX = cropBox.lowerLeftX
                val cbY = cropBox.lowerLeftY
                val cbW = cropBox.width.coerceAtLeast(1f)
                val cbH = cropBox.height.coerceAtLeast(1f)
                val visW = if (rot == 90 || rot == 270) cbH else cbW
                val visH = if (rot == 90 || rot == 270) cbW else cbH
                val ratioKey = ((visW / visH) * 20f).roundToInt()

                val pdImage = imageCache[ratioKey] ?: run {
                    val bmpW = if (visW >= visH) 1200 else (1200f * (visW / visH)).roundToInt().coerceIn(480, 1200)
                    val bmpH = if (visH > visW) 1200 else (1200f * (visH / visW)).roundToInt().coerceIn(480, 1200)
                    val bmp = renderWatermarkBitmap(context, spec, bmpW, bmpH)
                    try {
                        LosslessFactory.createFromImage(doc, bmp).also { imageCache[ratioKey] = it }
                    } finally {
                        runCatching { bmp.recycle() }
                    }
                }

                val m = PdfCoordinateMapper.computeUprightBoxMatrix(
                    sxLeft = 0f,
                    syTop = 0f,
                    sxRight = 1f,
                    syBottom = 1f,
                    lowerLeftX = cbX,
                    lowerLeftY = cbY,
                    cropWidth = cbW,
                    cropHeight = cbH,
                    rotationDeg = rot
                )
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { stream ->
                    stream.drawImage(
                        pdImage,
                        com.tom_roush.pdfbox.util.Matrix(m[0], m[1], m[2], m[3], m[4], m[5])
                    )
                }
            }

            coroutineContext.ensureActive()
            onProgress(0.92f, "Saving watermarked copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not add watermark to this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Renders a crisp transparent signature bitmap from drawn strokes or typed calligraphic text.
     */
    internal fun renderSignatureBitmap(
        context: Context,
        strokes: List<List<Pair<Float, Float>>>,
        typedText: String,
        colorArgb: Int,
        strokeWidthNorm: Float,
        widthPx: Int = 960,
        heightPx: Int = 370
    ): Bitmap {
        val w = widthPx.coerceIn(180, 1200)
        val h = heightPx.coerceIn(80, 600)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        if (typedText.isNotBlank() && strokes.isEmpty()) {
            val hasGujarati = typedText.any { it in '\u0A80'..'\u0AFF' }
            val fontRes = if (hasGujarati) R.font.noto_sans_gujarati else R.font.newsreader
            val baseTypeface = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
                ?: Typeface.SERIF
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = colorArgb
                typeface = Typeface.create(baseTypeface, Typeface.ITALIC)
                textAlign = Paint.Align.CENTER
                var size = h * 0.56f
                textSize = size
                val maxTextW = w * 0.88f
                while (size > 20f && measureText(typedText.trim()) > maxTextW) {
                    size *= 0.90f
                    textSize = size
                }
            }
            val fm = paint.fontMetrics
            val baseline = h * 0.54f - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(typedText.trim(), w * 0.5f, baseline, paint)
            return bmp
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (strokeWidthNorm * w).coerceIn(3f, 26f)
        }
        for (stroke in strokes) {
            if (stroke.size < 2) {
                stroke.firstOrNull()?.let { pt ->
                    canvas.drawCircle(pt.first * w, pt.second * h, paint.strokeWidth * 0.5f, Paint(paint).apply { style = Paint.Style.FILL })
                }
                continue
            }
            val path = android.graphics.Path().apply {
                moveTo(stroke.first().first * w, stroke.first().second * h)
                for (i in 1 until stroke.size) {
                    val prev = stroke[i - 1]
                    val curr = stroke[i]
                    val midX = ((prev.first + curr.first) * 0.5f) * w
                    val midY = ((prev.second + curr.second) * 0.5f) * h
                    quadTo(prev.first * w, prev.second * h, midX, midY)
                }
                lineTo(stroke.last().first * w, stroke.last().second * h)
            }
            canvas.drawPath(path, paint)
        }
        return bmp
    }

    /**
     * Stamps the user's signature (drawn or typed) onto chosen pages of a brand-new PDF copy.
     */
    suspend fun signPdf(
        context: Context,
        sourceUri: Uri,
        spec: SignatureSpec,
        outputName: String,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (spec.strokes.isEmpty() && spec.typedText.isBlank()) {
                throw PdfToolException("Draw or type your signature first.")
            }
            onProgress(0.08f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "sign_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first to add a signature.",
                    isLocked = true
                )
            }
            val total = doc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            val targets = if (spec.pages1Indexed.isEmpty()) {
                listOf(total - 1)
            } else {
                spec.pages1Indexed.map { it - 1 }.filter { it in 0 until total }.distinct().sorted()
            }
            if (targets.isEmpty()) {
                throw PdfToolException("Select at least one valid page to sign.")
            }

            val safeRatio = spec.aspectRatio.coerceIn(1.2f, 4.5f)
            val sigW = 960
            val sigH = (sigW / safeRatio).roundToInt().coerceIn(180, 720)
            val sigBmp = renderSignatureBitmap(
                context = context,
                strokes = spec.strokes,
                typedText = spec.typedText,
                colorArgb = spec.colorArgb,
                strokeWidthNorm = spec.strokeWidthNorm,
                widthPx = sigW,
                heightPx = sigH
            )
            val pdSignature = try {
                LosslessFactory.createFromImage(doc, sigBmp)
            } finally {
                runCatching { sigBmp.recycle() }
            }

            targets.forEachIndexed { idx, pageIdx ->
                coroutineContext.ensureActive()
                val frac = 0.18f + 0.70f * ((idx + 1).toFloat() / targets.size)
                onProgress(frac, "Signing page ${pageIdx + 1} (${idx + 1} of ${targets.size})…")

                val page = doc.getPage(pageIdx)
                val cropBox = page.cropBox ?: page.mediaBox
                val rot = PdfCoordinateMapper.normalizeRotation(page.rotation)
                val cbX = cropBox.lowerLeftX
                val cbY = cropBox.lowerLeftY
                val cbW = cropBox.width.coerceAtLeast(1f)
                val cbH = cropBox.height.coerceAtLeast(1f)
                val visW = if (rot == 90 || rot == 270) cbH else cbW
                val visH = if (rot == 90 || rot == 270) cbW else cbH

                val widthNorm = spec.normWidth.coerceIn(0.14f, 0.80f)
                val heightNorm = ((widthNorm * visW) / (safeRatio * visH)).coerceIn(0.04f, 0.55f)
                val sxLeft = spec.normX.coerceIn(0f, (1f - widthNorm).coerceAtLeast(0f))
                val syTop = spec.normY.coerceIn(0f, (1f - heightNorm).coerceAtLeast(0f))
                val sxRight = (sxLeft + widthNorm).coerceAtMost(1f)
                val syBottom = (syTop + heightNorm).coerceAtMost(1f)

                val m = PdfCoordinateMapper.computeUprightBoxMatrix(
                    sxLeft = sxLeft,
                    syTop = syTop,
                    sxRight = sxRight,
                    syBottom = syBottom,
                    lowerLeftX = cbX,
                    lowerLeftY = cbY,
                    cropWidth = cbW,
                    cropHeight = cbH,
                    rotationDeg = rot
                )
                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { stream ->
                    stream.drawImage(
                        pdSignature,
                        com.tom_roush.pdfbox.util.Matrix(m[0], m[1], m[2], m[3], m[4], m[5])
                    )
                }
            }

            coroutineContext.ensureActive()
            onProgress(0.92f, "Saving signed PDF copy…")
            writeWithTempStaging(outFile) { tmpOut ->
                doc.save(tmpOut)
            }
            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total,
                    sizeBytes = outFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not sign this PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Writes one or more placed signatures into a brand-new PDF copy at exact PDF-point coordinates,
     * dimensions, and rotations, accounting for CropBox and page rotation.
     * Reuses a single PDImageXObject per unique PNG file across all pages and verifies the output
     * opens cleanly in Android's PdfRenderer when [verifyWithRenderer] is true.
     */
    suspend fun saveSignedPdfExact(
        context: Context,
        sourceUri: Uri,
        placements: List<PlacedSignature>,
        outputName: String,
        verifyWithRenderer: Boolean = true,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<PdfToolOutput> = withContext(Dispatchers.IO) {
        val outFile = outputFile(context, outputName)
        var tempSrc: File? = null
        var ownsTemp = false
        var doc: PDDocument? = null
        try {
            if (placements.isEmpty()) {
                throw PdfToolException("Place at least one signature before saving.")
            }
            onProgress(0.06f, "Reading PDF…")
            val (resolvedFile, owns) = resolveReadablePdfSource(context, sourceUri, "sign_exact_src_")
            tempSrc = resolvedFile
            ownsTemp = owns
            ensureFreeStorage(outFile.parentFile ?: context.filesDir, resolvedFile.length())
            val memSetting = memorySetting(context)

            doc = PDDocument.load(resolvedFile, memSetting)
            if (doc.isEncrypted) {
                throw PdfToolException(
                    userMessage = "This PDF is password-protected. Unlock it first before saving signatures.",
                    isLocked = true
                )
            }
            val total = doc.numberOfPages
            if (total <= 0) {
                throw PdfToolException("This PDF has no readable pages.")
            }

            // Cache one PDImageXObject per unique signature PNG so multi-page signing stays tiny
            val xObjectCache = HashMap<String, PDImageXObject>()
            val validPlacements = placements.filter { it.pageIndex in 0 until total }
            if (validPlacements.isEmpty()) {
                throw PdfToolException("No valid pages found for the placed signatures.")
            }

            validPlacements.forEachIndexed { idx, placed ->
                coroutineContext.ensureActive()
                val frac = 0.14f + 0.72f * ((idx + 1).toFloat() / validPlacements.size)
                onProgress(frac, "Applying signature ${idx + 1} of ${validPlacements.size}…")

                val pdImage = xObjectCache.getOrPut(placed.pngFilePath) {
                    val bmp = PdfSignBitmapHelper.getCachedBitmap(placed.pngFilePath)
                        ?: throw PdfToolException("Signature image could not be loaded.")
                    LosslessFactory.createFromImage(doc, bmp)
                }

                val page = doc.getPage(placed.pageIndex)
                val cropBox = page.cropBox ?: page.mediaBox
                val m = PdfSignGeometry.computeExactRotatedPlacementMatrix(
                    transform = placed.transform,
                    lowerLeftX = cropBox.lowerLeftX,
                    lowerLeftY = cropBox.lowerLeftY,
                    cropWidth = cropBox.width.coerceAtLeast(1f),
                    cropHeight = cropBox.height.coerceAtLeast(1f),
                    pageRotationDeg = page.rotation
                )

                PDPageContentStream(
                    doc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { stream ->
                    val alpha = placed.transform.opacity.coerceIn(0.1f, 1f)
                    if (alpha < 0.995f) {
                        val gs = com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = alpha
                            strokingAlphaConstant = alpha
                        }
                        stream.saveGraphicsState()
                        stream.setGraphicsStateParameters(gs)
                        stream.drawImage(
                            pdImage,
                            com.tom_roush.pdfbox.util.Matrix(m[0], m[1], m[2], m[3], m[4], m[5])
                        )
                        stream.restoreGraphicsState()
                    } else {
                        stream.drawImage(
                            pdImage,
                            com.tom_roush.pdfbox.util.Matrix(m[0], m[1], m[2], m[3], m[4], m[5])
                        )
                    }
                }
            }

            coroutineContext.ensureActive()
            onProgress(0.90f, "Saving signed PDF…")
            val loadedDoc = doc ?: throw PdfToolException("Could not open the PDF document for saving.")
            writeWithTempStaging(outFile) { tmpOut ->
                loadedDoc.save(tmpOut)
            }
            loadedDoc.close()
            doc = null

            if (verifyWithRenderer) {
                onProgress(0.96f, "Verifying signed PDF…")
                verifyPdfOpensInRenderer(outFile).onFailure { err ->
                    runCatching { outFile.delete() }
                    throw PdfToolException(
                        userMessage = "Signed PDF failed verification: ${err.message ?: "unreadable output"}",
                        cause = err
                    )
                }
            }

            onProgress(1f, "Done")
            Result.success(
                PdfToolOutput(
                    file = outFile,
                    pageCount = total,
                    sizeBytes = outFile.length(),
                    originalSizeBytes = resolvedFile.length()
                )
            )
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(mapPdfError(t, "Could not save the signed PDF."))
        } finally {
            runCatching { doc?.close() }
            if (ownsTemp) runCatching { tempSrc?.delete() }
        }
    }

    /**
     * Verifies a written PDF file opens cleanly in Android's native [PdfRenderer].
     */
    private fun verifyPdfOpensInRenderer(file: File): Result<Int> = runCatching {
        if (!file.exists() || file.length() == 0L) {
            error("Output file is missing or empty.")
        }
        android.os.ParcelFileDescriptor.open(
            file,
            android.os.ParcelFileDescriptor.MODE_READ_ONLY
        ).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                val pages = renderer.pageCount
                if (pages <= 0) error("Output PDF has 0 pages.")
                pages
            }
        }
    }
}

