package com.example.data.reader

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Unified offline document loader supporting:
 * - PDF: native PdfRenderer viewer
 * - DOCX / DOCM: docx-preview + JSZip via WebViewAssetLoader (+ automatic pure-Kotlin OfficeXmlParser fallback)
 * - XLSX / XLSM / XLS / CSV / TSV: SheetJS 0.20.3 via WebViewAssetLoader (+ automatic pure-Kotlin fallback)
 * - PPTX / PPTM / PPSX: pptx-preview via WebViewAssetLoader (+ automatic pure-Kotlin OfficeXmlParser fallback)
 * - Legacy DOC / PPT: pure-Kotlin LegacyOfficeParser (OLE2 FIB/BIFF8/PowerPoint record streams)
 * - ODT, ODS, ODP, RTF: pure-Kotlin OpenDocAndTextParser
 * - TXT, MD, CSV, LOG, JSON, XML, YAML, etc.: native scrolling viewer (UTF-8 & UTF-16 including BOM-less)
 * - JPG, PNG, WebP, GIF, BMP, HEIC, SVG: native pinch-zoom image viewer
 *
 * Always sniffs BOTH extension AND file header magic bytes, and stages streams in a single pass
 * for fast opening from Downloads, WhatsApp, Gmail, and Google Drive.
 */
object UniversalDocumentEngine {

    private const val MAX_FILE_READ_BYTES = 28 * 1024 * 1024 // 28 MB safety cap for in-memory parsers
    private const val MAX_WEBVIEW_COPY_BYTES = 45L * 1024L * 1024L // 45 MB safety cap for offline JS viewers
    private const val IO_BUFFER_SIZE = 64 * 1024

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

            // Fast path: if it's clearly a direct seekable PDF, skip full staging
            if (extFormat == DocumentFormat.PDF) {
                val header = readHeaderBytes(context, uri, 16)
                if (header.isEmpty()) {
                    return@runCatching ParsedDocument.TextPagesDocument(listOf("(This file is empty.)"))
                }
                if (isPdfHeader(header)) {
                    return@runCatching preparePdfDocument(context, uri, uriString)
                }
            }

            // Fast path: raster images (non-SVG) go straight to Coil without extra copy
            val isSvgHint = displayName.endsWith(".svg", true) || mimeType.contains("svg", true)
            if (extFormat == DocumentFormat.IMAGE && !isSvgHint) {
                val header = readHeaderBytes(context, uri, 32)
                if (header.isEmpty()) {
                    return@runCatching ParsedDocument.TextPagesDocument(listOf("(This file is empty.)"))
                }
                if (isImageHeader(header)) {
                    return@runCatching ParsedDocument.ImageDocument(uriString = uriString)
                }
            }

            // Single-pass stage to a temporary file inside cacheDir/viewer_docs/ so we never
            // re-open slow ContentResolver pipes (Gmail/WhatsApp/Drive) 2–3 times just to sniff.
            val hintExt = resolveExtensionHint(displayName, extFormat)
            val staged = stageToViewerCache(context, uri, hintExt)
            val header = readHeaderFromFile(staged, 64)
            if (header.isEmpty()) {
                staged.delete()
                return@runCatching ParsedDocument.TextPagesDocument(listOf("(This file is empty.)"))
            }

            val effectiveFormat = sniffFormatByHeaderFromFile(staged, header, extFormat)

            when (effectiveFormat) {
                DocumentFormat.PDF -> {
                    // Rename staged file to .pdf only if needed; keep it for PdfRenderer directly!
                    val pdfFile = renameStagedExtensionIfNeeded(staged, "pdf")
                    ParsedDocument.PdfFile(
                        localFilePath = pdfFile.absolutePath,
                        uriString = uriString,
                        isTempFile = true
                    )
                }

                DocumentFormat.IMAGE -> {
                    val isSvg = isSvgHint || looksLikeSvg(header)
                    if (isSvg) {
                        val bytes = readFileBounded(staged, 4 * 1024 * 1024)
                        staged.delete()
                        val svgHtml = buildBaseDocumentHtml(
                            "<div class=\"doc-page\" style=\"text-align:center;padding:12px;\">" +
                                "<img src=\"${OfficeXmlParser.imageDataUri("image.svg", bytes)}\" style=\"width:100%;height:auto;\" alt=\"SVG image\" />" +
                                "</div>",
                            isDark
                        )
                        ParsedDocument.RichHtmlDocument(svgHtml, totalPages = 1, format = DocumentFormat.IMAGE)
                    } else {
                        staged.delete()
                        ParsedDocument.ImageDocument(uriString = uriString)
                    }
                }

                DocumentFormat.DOCX -> {
                    val file = renameStagedExtensionIfNeeded(staged, "docx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "docx.html",
                        docFilePath = file.absolutePath,
                        docFileName = file.name,
                        format = DocumentFormat.DOCX
                    )
                }

                DocumentFormat.XLSX -> {
                    val file = renameStagedExtensionIfNeeded(staged, "xlsx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = file.absolutePath,
                        docFileName = file.name,
                        format = DocumentFormat.XLSX
                    )
                }

                DocumentFormat.XLS -> {
                    val file = renameStagedExtensionIfNeeded(staged, "xls")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = file.absolutePath,
                        docFileName = file.name,
                        format = DocumentFormat.XLS
                    )
                }

                DocumentFormat.CSV -> {
                    val ext = if (displayName.lowercase(Locale.ROOT).endsWith(".tsv")) "tsv" else "csv"
                    val file = renameStagedExtensionIfNeeded(staged, ext)
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "sheet.html",
                        docFilePath = file.absolutePath,
                        docFileName = file.name,
                        format = DocumentFormat.CSV
                    )
                }

                DocumentFormat.PPTX -> {
                    val file = renameStagedExtensionIfNeeded(staged, "pptx")
                    ParsedDocument.AssetWebViewDocument(
                        viewerPage = "pptx.html",
                        docFilePath = file.absolutePath,
                        docFileName = file.name,
                        format = DocumentFormat.PPTX
                    )
                }

                DocumentFormat.DOC -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    LegacyOfficeParser.parseDoc(bytes, isDark).copy(format = DocumentFormat.DOC)
                }

                DocumentFormat.PPT -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    LegacyOfficeParser.parsePpt(bytes, isDark).copy(format = DocumentFormat.PPT)
                }

                DocumentFormat.ODT -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    OpenDocAndTextParser.parseOdt(bytes, isDark).copy(format = DocumentFormat.ODT)
                }

                DocumentFormat.ODS -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    OpenDocAndTextParser.parseOds(bytes, isDark).copy(format = DocumentFormat.ODS)
                }

                DocumentFormat.ODP -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    OpenDocAndTextParser.parseOdp(bytes, isDark).copy(format = DocumentFormat.ODP)
                }

                DocumentFormat.RTF -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    OpenDocAndTextParser.parseRtf(bytes, isDark).copy(format = DocumentFormat.RTF)
                }

                DocumentFormat.TXT, DocumentFormat.UNKNOWN -> {
                    val bytes = readFileBounded(staged, MAX_FILE_READ_BYTES)
                    staged.delete()
                    OpenDocAndTextParser.parseTextDocument(bytes, displayName, isDark)
                }
            }
        }
    }

    /**
     * Pure-Kotlin offline fallback used automatically when a WebView JS renderer
     * (docx-preview, pptx-preview, SheetJS) fails, times out, or encounters a non-standard file.
     * Reads from the staged cache file first, falling back to the original URI if needed.
     */
    suspend fun loadNativeFallback(
        context: Context,
        uriString: String,
        stagedFilePath: String?,
        displayName: String,
        format: DocumentFormat,
        isDark: Boolean
    ): Result<ParsedDocument.RichHtmlDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = when {
                !stagedFilePath.isNullOrBlank() && File(stagedFilePath).let { it.exists() && it.length() > 0L } -> {
                    readFileBounded(File(stagedFilePath), MAX_FILE_READ_BYTES)
                }
                else -> {
                    readAllBytesBounded(context, Uri.parse(uriString), MAX_FILE_READ_BYTES)
                }
            }

            if (bytes.isEmpty()) {
                error("This file is empty.")
            }

            // Re-sniff in case the file extension didn't match its actual bytes
            val header = bytes.copyOfRange(0, minOf(64, bytes.size))
            val actualFormat = when {
                header.size >= 5 && String(header, 0, 5, Charsets.ISO_8859_1).startsWith("{\\rtf") -> DocumentFormat.RTF
                header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() ->
                    inspectZipFormatFromBytes(bytes, format)
                header.size >= 8 && header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
                    header[2] == 0x11.toByte() && header[3] == 0xE0.toByte() ->
                    inspectOle2FormatFromBytes(bytes, format)
                else -> format
            }

            val parsed = when (actualFormat) {
                DocumentFormat.DOCX -> OfficeXmlParser.parseDocx(bytes, isDark)
                DocumentFormat.XLSX -> OfficeXmlParser.parseXlsx(bytes, isDark)
                DocumentFormat.PPTX -> OfficeXmlParser.parsePptx(bytes, isDark)
                DocumentFormat.DOC -> LegacyOfficeParser.parseDoc(bytes, isDark)
                DocumentFormat.XLS -> LegacyOfficeParser.parseXls(bytes, isDark)
                DocumentFormat.PPT -> LegacyOfficeParser.parsePpt(bytes, isDark)
                DocumentFormat.ODT -> OpenDocAndTextParser.parseOdt(bytes, isDark)
                DocumentFormat.ODS -> OpenDocAndTextParser.parseOds(bytes, isDark)
                DocumentFormat.ODP -> OpenDocAndTextParser.parseOdp(bytes, isDark)
                DocumentFormat.RTF -> OpenDocAndTextParser.parseRtf(bytes, isDark)
                DocumentFormat.CSV -> OpenDocAndTextParser.parseCsv(bytes, displayName, isDark)
                else -> {
                    val text = OpenDocAndTextParser.decodeTextSmart(bytes)
                    val safeBody = "<div class=\"doc-page\"><pre>${text.escapeHtml()}</pre></div>"
                    ParsedDocument.RichHtmlDocument(
                        html = buildBaseDocumentHtml(safeBody, isDark),
                        totalPages = 1
                    )
                }
            }
            parsed.copy(isFallbackPreview = true, format = actualFormat)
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
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val f = uri.path?.let { File(it) }
                return@runCatching f != null && f.exists() && f.length() > 0L
            }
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
        openStream(context, uri)?.use { input ->
            tmpFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = IO_BUFFER_SIZE)
            }
        } ?: error("Unable to open PDF stream. The file may have been moved or permission expired.")

        return ParsedDocument.PdfFile(
            localFilePath = tmpFile.absolutePath,
            uriString = uriString,
            isTempFile = true
        )
    }

    private fun openStream(context: Context, uri: Uri): InputStream? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return null
            val f = File(path)
            if (f.exists() && f.canRead()) {
                return FileInputStream(f)
            }
        }
        return runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
            ?: runCatching {
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
                ParcelFileDescriptor.AutoCloseInputStream(pfd)
            }.getOrNull()
    }

    private fun stageToViewerCache(context: Context, uri: Uri, extension: String): File {
        val dir = File(context.cacheDir, "viewer_docs").apply { mkdirs() }
        pruneOldFiles(dir, maxAgeMs = 60 * 60 * 1000L)
        val safeExt = extension.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "bin" }
        val target = File.createTempFile("doc_", ".$safeExt", dir)
        var total = 0L
        openStream(context, uri)?.use { input ->
            target.outputStream().use { output ->
                val buf = ByteArray(IO_BUFFER_SIZE)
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

    private fun renameStagedExtensionIfNeeded(staged: File, desiredExt: String): File {
        val safeExt = desiredExt.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        if (safeExt.isEmpty() || staged.extension.equals(safeExt, ignoreCase = true)) {
            return staged
        }
        val base = staged.nameWithoutExtension
        val renamed = File(staged.parentFile, "$base.$safeExt")
        return if (staged.renameTo(renamed)) renamed else staged
    }

    private fun resolveExtensionHint(displayName: String, extFormat: DocumentFormat): String {
        val raw = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
        if (raw.length in 2..6) return raw
        return when (extFormat) {
            DocumentFormat.PDF -> "pdf"
            DocumentFormat.DOCX -> "docx"
            DocumentFormat.DOC -> "doc"
            DocumentFormat.XLSX -> "xlsx"
            DocumentFormat.XLS -> "xls"
            DocumentFormat.PPTX -> "pptx"
            DocumentFormat.PPT -> "ppt"
            DocumentFormat.CSV -> "csv"
            DocumentFormat.RTF -> "rtf"
            DocumentFormat.ODT -> "odt"
            DocumentFormat.ODS -> "ods"
            DocumentFormat.ODP -> "odp"
            DocumentFormat.TXT -> "txt"
            else -> "bin"
        }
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
        openStream(context, uri)?.use { input ->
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

    private fun readHeaderFromFile(file: File, maxHeaderBytes: Int): ByteArray {
        val out = ByteArrayOutputStream(maxHeaderBytes)
        val buf = ByteArray(maxHeaderBytes)
        FileInputStream(file).use { input ->
            var remaining = maxHeaderBytes
            while (remaining > 0) {
                val n = input.read(buf, 0, remaining)
                if (n <= 0) break
                out.write(buf, 0, n)
                remaining -= n
            }
        }
        return out.toByteArray()
    }

    private fun readFileBounded(file: File, maxBytes: Int): ByteArray {
        if (file.length() > maxBytes) {
            error("File is too large to open inline (${maxBytes / (1024 * 1024)} MB limit). Try opening it with another app.")
        }
        return file.readBytes()
    }

    private fun readAllBytesBounded(context: Context, uri: Uri, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(IO_BUFFER_SIZE)
        var total = 0
        openStream(context, uri)?.use { input ->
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

    private fun isPdfHeader(header: ByteArray): Boolean =
        header.size >= 4 &&
            header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()

    private fun isImageHeader(header: ByteArray): Boolean {
        // JPEG: FF D8 FF
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) return true

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) return true

        // WebP: RIFF....WEBP
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) return true

        // GIF: GIF87a or GIF89a
        if (header.size >= 6 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) return true

        // BMP: BM
        if (header.size >= 2 && header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) return true

        return false
    }

    private fun looksLikeSvg(header: ByteArray): Boolean {
        val text = String(header, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
        return text.startsWith("<svg") || (text.startsWith("<?xml") && text.contains("svg"))
    }

    private fun sniffFormatByHeaderFromFile(
        file: File,
        header: ByteArray,
        fallback: DocumentFormat
    ): DocumentFormat {
        if (isPdfHeader(header)) return DocumentFormat.PDF
        if (isImageHeader(header)) return DocumentFormat.IMAGE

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
            return inspectZipFormatFromFile(file, fallback)
        }

        // OLE2 Compound Binary (legacy .doc / .xls / .ppt)
        if (header.size >= 8 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
        ) {
            return inspectOle2FormatFromFile(file, fallback)
        }

        return fallback
    }

    private fun inspectZipFormatFromFile(file: File, fallback: DocumentFormat): DocumentFormat {
        return runCatching {
            FileInputStream(file).use { input ->
                inspectZipStream(input, fallback)
            }
        }.getOrDefault(fallback)
    }

    private fun inspectZipFormatFromBytes(bytes: ByteArray, fallback: DocumentFormat): DocumentFormat {
        return runCatching {
            bytes.inputStream().use { input ->
                inspectZipStream(input, fallback)
            }
        }.getOrDefault(fallback)
    }

    private fun inspectZipStream(input: InputStream, fallback: DocumentFormat): DocumentFormat {
        var foundOdfMime: String? = null
        var hasContentXml = false
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            var count = 0
            while (entry != null && count < 120) {
                val name = entry.name.replace('\\', '/')
                when {
                    name.startsWith("word/") -> return DocumentFormat.DOCX
                    name.startsWith("xl/") -> return DocumentFormat.XLSX
                    name.startsWith("ppt/") -> return DocumentFormat.PPTX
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

    private fun inspectOle2FormatFromFile(file: File, fallback: DocumentFormat): DocumentFormat {
        return runCatching {
            val bytes = readFileBounded(file, MAX_FILE_READ_BYTES)
            inspectOle2FormatFromBytes(bytes, fallback)
        }.getOrDefault(fallback)
    }

    private fun inspectOle2FormatFromBytes(bytes: ByteArray, fallback: DocumentFormat): DocumentFormat {
        return runCatching {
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
