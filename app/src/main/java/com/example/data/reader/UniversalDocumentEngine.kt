package com.example.data.reader

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.coroutineContext

/**
 * Unified 100% offline document loader optimized for speed and 2 GB low-RAM phones.
 *
 * - Opens `file://` and seekable PDF `content://` descriptors directly with zero file copy.
 * - Falls back to progress-tracked, cancellable cache copy only for non-seekable streams or
 *   container formats requiring local random access, with NO 80 MB limit on PDF and TXT/CSV.
 * - Inspects ZIP uncompressed sizes before passing DOCX/XLSX/PPTX to JS WebView; oversized
 *   archives automatically use light pure-Kotlin previews (e.g., first 1,000 XLSX rows).
 */
object UniversalDocumentEngine {

    private const val MAX_OTHER_CACHE_BYTES = 80L * 1024L * 1024L
    private const val MAX_ODF_RTF_BYTES = 20 * 1024 * 1024

    suspend fun loadDocument(
        context: Context,
        uriString: String,
        displayName: String,
        mimeType: String,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark,
        onCopyProgress: (bytesCopied: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): Result<ParsedDocument> = withContext(Dispatchers.IO) {
        var ownedTempFile: File? = null
        try {
            val uri = Uri.parse(uriString)
            val ext = displayName.substringAfterLast('.', "")
                .lowercase(Locale.ROOT)
                .filter { it.isLetterOrDigit() }
                .take(8)
                .ifBlank { "bin" }
            val hintedFormat = DocumentFormat.detectByNameOrMime(mimeType, displayName)

            // 1. Direct zero-copy path for local file:// URIs (original file is NEVER deleted on dispose)
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val localFile = uri.path?.let { File(it) }
                    ?: throw IllegalStateException("This file path is invalid or unavailable.")
                if (!localFile.exists() || !localFile.canRead()) {
                    throw IllegalStateException("Unable to open this file. It may have been moved or deleted.")
                }
                if (localFile.length() == 0L) {
                    throw IllegalStateException("This file is empty (0 bytes) and has no content to display.")
                }
                val parsed = parseLocalFile(
                    context = context,
                    file = localFile,
                    uriString = uriString,
                    displayName = displayName,
                    mimeType = mimeType,
                    isDark = isDark,
                    useDarkPaper = useDarkPaper,
                    ownsTempFile = false
                )
                return@withContext Result.success(parsed)
            }

            // 2. Fast zero-copy check for content:// PDFs via ParcelFileDescriptor seekability
            if (hintedFormat == DocumentFormat.PDF) {
                val seekableCheck = probeSeekablePdfUri(context, uri)
                if (seekableCheck.isEmpty) {
                    throw IllegalStateException("This PDF file is empty (0 bytes) and has no pages.")
                }
                if (seekableCheck.isSeekablePdf) {
                    return@withContext Result.success(
                        ParsedDocument.PdfFile(
                            localFilePath = null,
                            uriString = uriString,
                            isTempFile = false
                        )
                    )
                }
            }

            // 3. Stream-copy content:// URI into private cacheDir/doc_cache with progress, cancel & storage check
            val expectedBytes = queryDisplaySize(context, uri)
            if (expectedBytes == 0L) {
                throw IllegalStateException("This file is empty (0 bytes) and has no content to display.")
            }
            val unboundedCopy = hintedFormat == DocumentFormat.PDF ||
                hintedFormat == DocumentFormat.TXT ||
                hintedFormat == DocumentFormat.CSV

            val localCopy = copyUriToCache(
                context = context,
                uri = uri,
                ext = ext,
                expectedBytes = expectedBytes,
                maxBytes = if (unboundedCopy) Long.MAX_VALUE else MAX_OTHER_CACHE_BYTES,
                onProgress = onCopyProgress
            )
            ownedTempFile = localCopy

            if (localCopy.length() == 0L) {
                ownedTempFile.delete()
                throw IllegalStateException("This file is empty (0 bytes) and has no content to display.")
            }

            val parsed = parseLocalFile(
                context = context,
                file = localCopy,
                uriString = uriString,
                displayName = displayName,
                mimeType = mimeType,
                isDark = isDark,
                useDarkPaper = useDarkPaper,
                ownsTempFile = true
            )

            // Formats that produce in-memory results no longer need the cache copy
            val retainsFile = parsed is ParsedDocument.PdfFile && parsed.isTempFile ||
                parsed is ParsedDocument.ImageDocument && parsed.ownsTempFile ||
                parsed is ParsedDocument.BundledOfficeDocument && parsed.ownsTempFile ||
                parsed is ParsedDocument.SpreadsheetDocument && parsed.ownsTempFile ||
                parsed is ParsedDocument.CsvDocument && parsed.ownsTempFile ||
                parsed is ParsedDocument.StreamingTextDocument && parsed.ownsTempFile
            if (!retainsFile) {
                runCatching { localCopy.delete() }
            }

            Result.success(parsed)
        } catch (ce: CancellationException) {
            ownedTempFile?.let { runCatching { it.delete() } }
            throw ce
        } catch (oom: OutOfMemoryError) {
            ownedTempFile?.let { runCatching { it.delete() } }
            Result.failure(
                IllegalStateException("This file is too large for available memory. Try closing other apps or opening it with another app.", oom)
            )
        } catch (err: Error) {
            ownedTempFile?.let { runCatching { it.delete() } }
            Result.failure(
                IllegalStateException("Unable to open this file safely: ${err.message ?: err.javaClass.simpleName}", err)
            )
        } catch (ex: Exception) {
            ownedTempFile?.let { runCatching { it.delete() } }
            Result.failure(ex)
        }
    }

    private fun parseLocalFile(
        context: Context,
        file: File,
        uriString: String,
        displayName: String,
        mimeType: String,
        isDark: Boolean,
        useDarkPaper: Boolean,
        ownsTempFile: Boolean
    ): ParsedDocument {
        val format = FileRouter.route(file, mimeType, displayName)
        return when (format) {
            DocumentFormat.PDF -> {
                ParsedDocument.PdfFile(
                    localFilePath = file.absolutePath,
                    uriString = uriString,
                    isTempFile = ownsTempFile
                )
            }

            DocumentFormat.IMAGE -> {
                val isSvg = displayName.endsWith(".svg", true) || mimeType.contains("svg", true)
                if (isSvg) {
                    val raw = file.readBytesBounded(4 * 1024 * 1024)
                    val b64 = android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP)
                    val html = buildBaseDocumentHtml(
                        A4Paginator.wrapA4Page(
                            innerHtml = "<div style=\"width:100%;height:100%;display:flex;align-items:center;justify-content:center;\">" +
                                "<img src=\"data:image/svg+xml;base64,$b64\" style=\"max-width:100%;max-height:100%;width:auto;height:auto;object-fit:contain;margin:0;\" alt=\"SVG image\" />" +
                                "</div>",
                            pageNumber = 1,
                            totalPages = 1,
                            pageClass = "doc-page"
                        ),
                        isDark = isDark,
                        useDarkPaper = useDarkPaper
                    )
                    ParsedDocument.RichHtmlDocument(html = html, totalPages = 1)
                } else {
                    ParsedDocument.ImageDocument(
                        localFilePath = file.absolutePath,
                        uriString = uriString,
                        ownsTempFile = ownsTempFile
                    )
                }
            }

            DocumentFormat.DOCX, DocumentFormat.XLSX, DocumentFormat.PPTX -> {
                val zipInfo = FileRouter.inspectOfficeZip(file, format)
                if (zipInfo.isCorrupt) {
                    throw IllegalStateException("This ${format.name} file looks damaged or incomplete and cannot be opened.")
                }
                if (zipInfo.isEncrypted) {
                    return ParsedDocument.UnsupportedLegacyDocument(
                        format = format,
                        reason = "This ${format.name} file is password-protected and cannot be previewed offline."
                    )
                }
                val limits = DeviceMemoryBudget.officeLimits(context)
                val exceedsBudget = file.length() > limits.maxZipBytes ||
                    zipInfo.totalUncompressedBytes > limits.maxUncompressedBytes ||
                    zipInfo.entryCount > limits.maxEntryCount

                if (exceedsBudget) {
                    val sizeText = DeviceMemoryBudget.formatMb(zipInfo.totalUncompressedBytes)
                    when (format) {
                        DocumentFormat.XLSX -> OfficeXlsxParser.parseLightPreview(
                            file = file,
                            maxTotalRows = 1_000,
                            ownsTempFile = ownsTempFile,
                            previewNotice = "Large workbook ($sizeText uncompressed) — showing fast light preview (first 1,000 rows per sheet)."
                        )
                        DocumentFormat.DOCX -> OfficeDocxParser.parseLightPreview(
                            file = file,
                            previewNotice = "Large Word document ($sizeText uncompressed) — showing fast light preview."
                        )
                        DocumentFormat.PPTX -> OfficePptxParser.parseLightPreview(
                            file = file,
                            maxSlides = 80,
                            previewNotice = "Large presentation ($sizeText uncompressed) — showing fast light preview."
                        )
                        else -> ParsedDocument.UnsupportedLegacyDocument(format, "This file is too large for preview.")
                    }
                } else {
                    val safeName = when (format) {
                        DocumentFormat.DOCX -> "current.docx"
                        DocumentFormat.XLSX -> "current.xlsx"
                        DocumentFormat.PPTX -> "current.pptx"
                        else -> "current.bin"
                    }
                    val viewerHtml = when (format) {
                        DocumentFormat.DOCX -> "docx.html"
                        DocumentFormat.XLSX -> "sheet.html"
                        DocumentFormat.PPTX -> "pptx.html"
                        else -> "docx.html"
                    }
                    ParsedDocument.BundledOfficeDocument(
                        localFilePath = file.absolutePath,
                        format = format,
                        viewerHtmlName = viewerHtml,
                        docFileName = safeName,
                        ownsTempFile = ownsTempFile
                    )
                }
            }

            DocumentFormat.CSV -> {
                val delimiter = if (displayName.lowercase(Locale.ROOT).endsWith(".tsv") ||
                    mimeType.equals("text/tab-separated-values", true)
                ) {
                    '\t'
                } else {
                    ','
                }
                val initial = TextAndCsvLoader.readCsvChunk(
                    file = file,
                    delimiter = delimiter,
                    startByteOffset = 0L,
                    maxRows = TextAndCsvLoader.CHUNK_SIZE
                )
                ParsedDocument.CsvDocument(
                    localFilePath = file.absolutePath,
                    delimiter = delimiter,
                    initialChunk = initial,
                    ownsTempFile = ownsTempFile
                )
            }

            DocumentFormat.TXT -> {
                val initial = TextAndCsvLoader.readTextChunk(
                    file = file,
                    startByteOffset = 0L,
                    maxLines = TextAndCsvLoader.CHUNK_SIZE
                )
                ParsedDocument.StreamingTextDocument(
                    localFilePath = file.absolutePath,
                    initialChunk = initial,
                    ownsTempFile = ownsTempFile
                )
            }

            DocumentFormat.DOC, DocumentFormat.XLS, DocumentFormat.PPT -> {
                ParsedDocument.UnsupportedLegacyDocument(
                    format = format,
                    reason = "Old binary .${format.name.lowercase(Locale.ROOT)} or password-protected Office files aren't supported for offline preview. Open it with another app or save as .${format.name.lowercase(Locale.ROOT)}x."
                )
            }

            DocumentFormat.ODT -> {
                val bytes = file.readBytesBounded(MAX_ODF_RTF_BYTES)
                OpenDocAndTextParser.parseOdt(bytes, isDark = isDark, useDarkPaper = useDarkPaper)
            }

            DocumentFormat.ODS -> {
                val bytes = file.readBytesBounded(MAX_ODF_RTF_BYTES)
                OpenDocAndTextParser.parseOds(bytes, isDark = isDark, useDarkPaper = useDarkPaper)
            }

            DocumentFormat.ODP -> {
                val bytes = file.readBytesBounded(MAX_ODF_RTF_BYTES)
                OpenDocAndTextParser.parseOdp(bytes, isDark = isDark, useDarkPaper = useDarkPaper)
            }

            DocumentFormat.RTF -> {
                val bytes = file.readBytesBounded(MAX_ODF_RTF_BYTES)
                OpenDocAndTextParser.parseRtf(bytes, isDark = isDark, useDarkPaper = useDarkPaper)
            }

            DocumentFormat.UNKNOWN -> {
                ParsedDocument.UnsupportedLegacyDocument(
                    format = DocumentFormat.UNKNOWN,
                    reason = "This file format isn't supported for offline preview yet. You can open it with another app installed on your device."
                )
            }
        }
    }

    private data class SeekablePdfProbe(
        val isSeekablePdf: Boolean = false,
        val isEmpty: Boolean = false
    )

    private fun probeSeekablePdfUri(context: Context, uri: Uri): SeekablePdfProbe {
        var pfd: ParcelFileDescriptor? = null
        return try {
            pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return SeekablePdfProbe()
            val statSize = pfd.statSize
            if (statSize == 0L) {
                return SeekablePdfProbe(isEmpty = true)
            }
            val seekable = statSize > 0L &&
                Os.lseek(pfd.fileDescriptor, 0L, OsConstants.SEEK_CUR) >= 0L
            if (!seekable) {
                return SeekablePdfProbe()
            }
            val header = ByteArray(8)
            val read = Os.pread(pfd.fileDescriptor, header, 0, header.size, 0L)
            if (read == 0) {
                return SeekablePdfProbe(isEmpty = true)
            }
            val isPdfMagic = read >= 4 &&
                header[0] == '%'.code.toByte() &&
                header[1] == 'P'.code.toByte() &&
                header[2] == 'D'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            SeekablePdfProbe(isSeekablePdf = isPdfMagic, isEmpty = false)
        } catch (se: SecurityException) {
            throw se
        } catch (_: Throwable) {
            SeekablePdfProbe()
        } finally {
            runCatching { pfd?.close() }
        }
    }

    private fun queryDisplaySize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (col >= 0 && !cursor.isNull(col)) cursor.getLong(col) else -1L
                } else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private suspend fun copyUriToCache(
        context: Context,
        uri: Uri,
        ext: String,
        expectedBytes: Long,
        maxBytes: Long,
        onProgress: (Long, Long) -> Unit
    ): File {
        val dir = File(context.cacheDir, "doc_cache").apply { mkdirs() }
        pruneOldFiles(dir, maxAgeMs = 2 * 60 * 60 * 1000L)

        if (expectedBytes > 0L && !DeviceMemoryBudget.hasEnoughStorage(dir, expectedBytes)) {
            val needMb = DeviceMemoryBudget.formatMb(expectedBytes)
            val availMb = DeviceMemoryBudget.formatMb(DeviceMemoryBudget.availableStorageBytes(dir))
            throw IllegalStateException("Not enough free storage to open this file (need $needMb, only $availMb available).")
        }
        if (expectedBytes > maxBytes) {
            throw IllegalStateException("This file exceeds the ${maxBytes / (1024 * 1024)} MB offline preview limit.")
        }

        val target = File.createTempFile("jpx_", ".$ext", dir)
        var total = 0L
        var lastReportedAt = 0L
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open this file. It may have been moved, deleted, or permission expired.")
            input.use { stream ->
                FileOutputStream(target).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = stream.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > maxBytes) {
                            throw IllegalStateException("This file exceeds the ${maxBytes / (1024 * 1024)} MB offline preview limit.")
                        }
                        out.write(buf, 0, n)
                        if (total - lastReportedAt >= 512 * 1024L || (expectedBytes > 0 && total == expectedBytes)) {
                            lastReportedAt = total
                            onProgress(total, expectedBytes)
                        }
                    }
                }
            }
            onProgress(total, if (expectedBytes > 0) expectedBytes else total)
            return target
        } catch (t: Throwable) {
            runCatching { target.delete() }
            throw t
        }
    }

    private fun File.readBytesBounded(maxBytes: Int): ByteArray {
        val len = length()
        if (len > maxBytes) {
            throw IllegalStateException("File is too large for inline preview (${maxBytes / (1024 * 1024)} MB limit).")
        }
        return readBytes()
    }

    private fun pruneOldFiles(dir: File, maxAgeMs: Long) {
        runCatching {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
        }
    }
}
