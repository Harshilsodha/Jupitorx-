package com.example.data.reader

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Unified offline document loader supporting:
 * - PDF: native PdfRenderer viewer (untouched)
 * - DOCX: docx-preview + JSZip via WebViewAssetLoader
 * - XLSX, XLS, CSV/TSV: SheetJS 0.20.3 via WebViewAssetLoader (sheet tabs + chunked loading)
 * - PPTX: pptx-preview via WebViewAssetLoader (slides fitted to screen width)
 * - TXT, MD: native scrolling viewer (UTF-8 & UTF-16 including BOM-less UTF-16)
 * - JPG, PNG, WebP, GIF (+ other images): native pinch-zoom image viewer
 * - Legacy DOC / PPT: explicit UnsupportedLegacyDocument with "Open with another app"
 * - ODT, ODS, ODP, RTF: existing offline fallback parsers
 *
 * Always sniffs BOTH extension AND file header magic bytes before routing.
 */
object UniversalDocumentEngine {

    private const val MAX_FILE_READ_BYTES = 28 * 1024 * 1024 // 28 MB safety cap for in-memory parsers
    private const val MAX_WEBVIEW_COPY_BYTES = 45L * 1024L * 1024L // 45 MB safety cap for offline JS viewers

    suspend fun loadDocument(
        context: Context,
        uriString: String,
        displayName: String,
        mimeType: String,
        isDark: Boolean
    ): Result<ParsedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            val extFormat = DocumentFormat.detect(mimeType, displayName)

            // Read first 64 header bytes first so renamed/mislabeled files (WhatsApp, Gmail, Drive)
            // are routed by their real file signature, not MIME type or extension alone.
            val header = readHeaderBytes(context, uri, 64)
            if (header.isEmpty()) {
                return@runCatching ParsedDocument.TextPagesDocument(listOf("(This file is empty.)"))
            }

            val effectiveFormat = sniffFormatByHeader(context, uri, header, extFormat)

            when (effectiveFormat) {
                DocumentFormat.PDF -> {
                    preparePdfDocument(context, uri, uriString)
                }

                DocumentFormat.IMAGE -> {
                    val isSvg = displayName.endsWith(".svg", true) || mimeType.contains("svg", true)
                    if (isSvg) {
                        val bytes = readAllBytesBounded(context, uri, 4 * 1024 * 1024)
                        val svgHtml = buildBaseDocumentHtml(
                            "<div class=\"doc-page\" style=\"text-align:center;padding:12px;\">" +
                                "<img src=\"${OfficeXmlParser.imageDataUri("image.svg", bytes)}\" style=\"width:100%;height:auto;\" alt=\"SVG image\" />" +
                                "</div>",
                            isDark
                        )
                        ParsedDocument.RichHtmlDocument(svgHtml, totalPages = 1)
                    } else {
                        ParsedDocument.ImageDocument(uriString = uriString)
                    }
                }

                DocumentFormat.DOCX -> {
                    val staged = copyToViewerCache(context, uri, "docx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "docx.html",
                        docFilePath = staged.absolutePath,
                        docFileName = staged.name,
                        format = DocumentFormat.DOCX
                    )
                }

                DocumentFormat.XLSX -> {
                    val staged = copyToViewerCache(context, uri, "xlsx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = staged.absolutePath,
                        docFileName = staged.name,
                        format = DocumentFormat.XLSX
                    )
                }

                DocumentFormat.XLS -> {
                    val staged = copyToViewerCache(context, uri, "xls")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = staged.absolutePath,
                        docFileName = staged.name,
                        format = DocumentFormat.XLS
                    )
                }

                DocumentFormat.CSV -> {
                    val ext = if (displayName.lowercase(Locale.ROOT).endsWith(".tsv")) "tsv" else "csv"
                    val staged = copyToViewerCache(context, uri, ext)
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = staged.absolutePath,
                        docFileName = staged.name,
                        format = DocumentFormat.CSV
                    )
                }

                DocumentFormat.PPTX -> {
                    val staged = copyToViewerCache(context, uri, "pptx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "pptx.html",
                        docFilePath = staged.absolutePath,
                        docFileName = staged.name,
                        format = DocumentFormat.PPTX
                    )
                }

                DocumentFormat.DOC -> {
                    ParsedDocument.UnsupportedLegacyDocument(
                        format = DocumentFormat.DOC,
                        reason = "Old binary .DOC format isn't supported for offline preview. Please convert it to .DOCX or open it with another app."
                    )
                }

                DocumentFormat.PPT -> {
                    ParsedDocument.UnsupportedLegacyDocument(
                        format = DocumentFormat.PPT,
                        reason = "Old binary .PPT format isn't supported for offline preview. Please convert it to .PPTX or open it with another app."
                    )
                }

                DocumentFormat.ODT -> {
                    val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
                    OpenDocAndTextParser.parseOdt(bytes, isDark)
                }

                DocumentFormat.ODS -> {
                    val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
                    OpenDocAndTextParser.parseOds(bytes, isDark)
                }

                DocumentFormat.ODP -> {
                    val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
                    OpenDocAndTextParser.parseOdp(bytes, isDark)
                }

                DocumentFormat.RTF -> {
                    val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
                    OpenDocAndTextParser.parseRtf(bytes, isDark)
                }

                DocumentFormat.TXT, DocumentFormat.UNKNOWN -> {
                    val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
                    OpenDocAndTextParser.parseTextDocument(bytes, displayName, isDark)
                }
            }
        }
    }

    /**
     * Checks whether the SAF ParcelFileDescriptor is directly seekable for PdfRenderer.
     * If it's a non-seekable pipe (common with Gmail, WhatsApp, Drive, and cloud providers),
     * copies it cleanly to a temporary cache file so PdfRenderer renders every page reliably.
     */
    private fun preparePdfDocument(
        context: Context,
        uri: Uri,
        uriString: String
    ): ParsedDocument.PdfFile {
        val directSeekable = runCatching {
            val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
                ?: return@runCatching false
            pfd.use {
                it.statSize > 0L && android.system.Os.lseek(it.fileDescriptor, 0L, android.system.OsConstants.SEEK_CUR) >= 0L
            }
        }.getOrDefault(false)

        if (directSeekable) {
            return ParsedDocument.PdfFile(
                localFilePath = null,
                uriString = uriString,
                isTempFile = false
            )
        }

        val tmpDir = File(context.cacheDir, "pdf_cache").apply { mkdirs() }
        pruneOldFiles(tmpDir, maxAgeMs = 2 * 60 * 60 * 1000L)
        val tmpFile = File.createTempFile("jupitorx_", ".pdf", tmpDir)
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmpFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        } ?: error("Unable to open PDF stream. The file may have been moved or permission expired.")

        return ParsedDocument.PdfFile(
            localFilePath = tmpFile.absolutePath,
            uriString = uriString,
            isTempFile = true
        )
    }

    /**
     * Copies a single document to cacheDir/viewer_docs/ so WebViewAssetLoader can stream it
     * directly as an ArrayBuffer via HTTPS origin (no huge Base64 strings, no file:// access).
     */
    private fun copyToViewerCache(context: Context, uri: Uri, extension: String): File {
        val dir = File(context.cacheDir, "viewer_docs").apply { mkdirs() }
        pruneOldFiles(dir, maxAgeMs = 60 * 60 * 1000L)
        val target = File.createTempFile("doc_", ".$extension", dir)
        var total = 0L
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_WEBVIEW_COPY_BYTES) {
                        target.delete()
                        error("This file is larger than the ${MAX_WEBVIEW_COPY_BYTES / (1024 * 1024)} MB offline viewer limit. Try opening it with another app.")
                    }
                    output.write(buf, 0, n)
                }
            }
        } ?: run {
            target.delete()
            error("Unable to read this file. It may have been moved, deleted, or permission expired.")
        }
        if (total == 0L) {
            target.delete()
            error("This file is empty.")
        }
        return target
    }

    private fun pruneOldFiles(dir: File, maxAgeMs: Long) {
        runCatching {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            dir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
        }
    }

    private fun readHeaderBytes(context: Context, uri: Uri, maxHeaderBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(maxHeaderBytes)
        val buf = ByteArray(maxHeaderBytes)
        context.contentResolver.openInputStream(uri)?.use { input ->
            var remaining = maxHeaderBytes
            while (remaining > 0) {
                val n = input.read(buf, 0, remaining)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
        } ?: error("Unable to read this file. It may have been moved, deleted, or permission expired.")
        return out.toByteArray()
    }

    private fun readAllBytesBounded(context: Context, uri: Uri, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    error("File is too large to open inline (${maxBytes / (1024 * 1024)} MB limit). Try opening it with another app.")
                }
                out.write(buf, 0, n)
            }
        } ?: error("Unable to read this file. It may have been moved, deleted, or permission expired.")
        return out.toByteArray()
    }

    private fun sniffFormatByHeader(
        context: Context,
        uri: Uri,
        header: ByteArray,
        fallback: DocumentFormat
    ): DocumentFormat {
        // %PDF
        if (header.size >= 4 &&
            header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
        ) {
            return DocumentFormat.PDF
        }

        // JPEG: FF D8 FF
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) {
            return DocumentFormat.IMAGE
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return DocumentFormat.IMAGE
        }

        // WebP: RIFF....WEBP
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) {
            return DocumentFormat.IMAGE
        }

        // GIF: GIF87a or GIF89a
        if (header.size >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) {
            return DocumentFormat.IMAGE
        }

        // RTF: {\rtf
        if (header.size >= 5 &&
            header[0] == '{'.code.toByte() && header[1] == '\\'.code.toByte() &&
            header[2] == 'r'.code.toByte() && header[3] == 't'.code.toByte() &&
            header[4] == 'f'.code.toByte()
        ) {
            return DocumentFormat.RTF
        }

        // ZIP container (OOXML: DOCX/XLSX/PPTX or OpenDocument: ODT/ODS/ODP)
        if (header.size >= 4 &&
            header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte())
        ) {
            return inspectZipFormat(context, uri, fallback)
        }

        // OLE2 Compound Binary (legacy .doc / .xls / .ppt)
        if (header.size >= 8 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
        ) {
            return inspectOle2Format(context, uri, fallback)
        }

        return fallback
    }

    private fun inspectZipFormat(
        context: Context,
        uri: Uri,
        fallback: DocumentFormat
    ): DocumentFormat {
        var foundOdfMime: String? = null
        var hasContentXml = false
        var detected: DocumentFormat? = null
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    var count = 0
                    while (entry != null && count < 80) {
                        val name = entry.name.replace('\\', '/')
                        when {
                            name.startsWith("word/") -> {
                                detected = DocumentFormat.DOCX
                                return@use
                            }
                            name.startsWith("xl/") -> {
                                detected = DocumentFormat.XLSX
                                return@use
                            }
                            name.startsWith("ppt/") -> {
                                detected = DocumentFormat.PPTX
                                return@use
                            }
                            name == "content.xml" -> hasContentXml = true
                            name == "mimetype" -> {
                                foundOdfMime = runCatching {
                                    zis.bufferedReader().readText().lowercase(Locale.ROOT)
                                }.getOrNull()
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                        count++
                    }
                }
            }
        }
        if (detected != null) return detected!!
        if (foundOdfMime != null) {
            return when {
                foundOdfMime!!.contains("spreadsheet") -> DocumentFormat.ODS
                foundOdfMime!!.contains("presentation") -> DocumentFormat.ODP
                foundOdfMime!!.contains("text") -> DocumentFormat.ODT
                else -> fallback
            }
        }
        if (hasContentXml) {
            return when (fallback) {
                DocumentFormat.ODS, DocumentFormat.ODP, DocumentFormat.ODT -> fallback
                else -> DocumentFormat.ODT
            }
        }
        return fallback
    }

    private fun inspectOle2Format(
        context: Context,
        uri: Uri,
        fallback: DocumentFormat
    ): DocumentFormat {
        return runCatching {
            val bytes = readAllBytesBounded(context, uri, MAX_FILE_READ_BYTES)
            val ole = Ole2Reader(bytes)
            if (!ole.isValid) return@runCatching fallback
            val names = ole.streamNames().map { it.lowercase(Locale.ROOT) }
            when {
                names.contains("worddocument") -> DocumentFormat.DOC
                names.contains("workbook") || names.contains("book") -> DocumentFormat.XLS
                names.contains("powerpoint document") -> DocumentFormat.PPT
                else -> fallback
            }
        }.getOrDefault(fallback)
    }
}
