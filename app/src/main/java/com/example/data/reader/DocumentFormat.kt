package com.example.data.reader

import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.zip.ZipFile

enum class DocumentFormat {
    PDF,
    DOC,
    DOCX,
    XLS,
    XLSX,
    PPT,
    PPTX,
    TXT,
    RTF,
    CSV,
    ODT,
    ODS,
    ODP,
    IMAGE,
    UNKNOWN;

    companion object {
        /**
         * Fallback detection by extension and MIME type alone (used only when file signature
         * bytes do not definitively identify PDF, ZIP Office/ODF, OLE2, RTF, or image).
         */
        fun detectByNameOrMime(mimeType: String?, fileName: String): DocumentFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()

            when (ext) {
                "pdf" -> return PDF
                "docx", "docm" -> return DOCX
                "doc", "dot" -> return DOC
                "xlsx", "xlsm" -> return XLSX
                "xls", "xlt" -> return XLS
                "pptx", "pptm", "ppsx" -> return PPTX
                "ppt", "pps" -> return PPT
                "rtf" -> return RTF
                "csv", "tsv" -> return CSV
                "odt", "ott" -> return ODT
                "ods", "ots" -> return ODS
                "odp", "otp" -> return ODP
                "txt", "md", "markdown", "log", "json", "xml", "yaml", "yml", "ini", "cfg", "properties" -> return TXT
                "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "svg", "tiff", "tif" -> return IMAGE
            }

            return when {
                mime == "application/pdf" -> PDF
                mime.contains("wordprocessingml") -> DOCX
                mime == "application/msword" -> DOC
                mime.contains("spreadsheetml") -> XLSX
                mime == "application/vnd.ms-excel" -> XLS
                mime.contains("presentationml") -> PPTX
                mime == "application/vnd.ms-powerpoint" -> PPT
                mime == "application/rtf" || mime == "text/rtf" -> RTF
                mime == "text/csv" || mime == "text/tab-separated-values" -> CSV
                mime.contains("opendocument.text") -> ODT
                mime.contains("opendocument.spreadsheet") -> ODS
                mime.contains("opendocument.presentation") -> ODP
                mime.startsWith("image/") -> IMAGE
                mime.startsWith("text/") -> TXT
                else -> UNKNOWN
            }
        }

        // Alias kept for compatibility with existing callers
        fun detect(mimeType: String?, fileName: String): DocumentFormat = detectByNameOrMime(mimeType, fileName)
    }
}

/**
 * Single authoritative file router.
 * Decides the real document type from first magic bytes, ZIP entry layout, extension, and MIME type:
 * - "%PDF" -> PDF (ONLY real PDFs go to PdfRenderer)
 * - "PK" (zip): word/ -> DOCX, xl/ -> XLSX, ppt/ -> PPTX, mimetype/content.xml -> ODT/ODS/ODP
 * - D0 CF 11 E0 -> old binary .doc/.xls/.ppt or password-protected Office file
 */
object FileRouter {
    fun route(file: File, mimeType: String?, displayName: String): DocumentFormat {
        val fallback = DocumentFormat.detectByNameOrMime(mimeType, displayName)
        val header = readHeader(file, 64)
        if (header.isEmpty()) return DocumentFormat.UNKNOWN

        // %PDF
        if (header.size >= 4 &&
            header[0] == '%'.code.toByte() &&
            header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() &&
            header[3] == 'F'.code.toByte()
        ) {
            return DocumentFormat.PDF
        }

        // Image signatures
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) {
            return DocumentFormat.IMAGE
        }
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return DocumentFormat.IMAGE
        }
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) {
            return DocumentFormat.IMAGE
        }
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

        // PK ZIP container: inspect with ZipFile (not ZipInputStream)
        if (header.size >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()) {
            val zipDetected = inspectZip(file, fallback)
            // Never accidentally route a zip container to PDF
            return if (zipDetected == DocumentFormat.PDF) DocumentFormat.UNKNOWN else zipDetected
        }

        // OLE2 Compound Binary (D0 CF 11 E0): legacy .doc/.xls/.ppt or password-protected Office file
        if (header.size >= 4 &&
            header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
            header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
        ) {
            return when (fallback) {
                DocumentFormat.DOC, DocumentFormat.DOCX -> DocumentFormat.DOC
                DocumentFormat.XLS, DocumentFormat.XLSX -> DocumentFormat.XLS
                DocumentFormat.PPT, DocumentFormat.PPTX -> DocumentFormat.PPT
                else -> DocumentFormat.DOC
            }
        }

        // Guard: if extension says .pdf but bytes are NOT %PDF, do NOT send to PdfRenderer!
        if (fallback == DocumentFormat.PDF) {
            return DocumentFormat.UNKNOWN
        }

        return fallback
    }

    private fun readHeader(file: File, maxBytes: Int): ByteArray {
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(maxBytes)
                var total = 0
                while (total < maxBytes) {
                    val n = input.read(buf, total, maxBytes - total)
                    if (n <= 0) break
                    total += n
                }
                if (total == buf.size) buf else buf.copyOf(total)
            }
        } catch (_: Throwable) {
            ByteArray(0)
        }
    }

    data class ZipInspectResult(
        val format: DocumentFormat,
        val totalUncompressedBytes: Long,
        val entryCount: Int,
        val isEncrypted: Boolean,
        val isCorrupt: Boolean
    )

    fun inspectOfficeZip(file: File, fallback: DocumentFormat): ZipInspectResult {
        var detected: DocumentFormat? = null
        var odfMime: String? = null
        var hasContentXml = false
        var totalUncompressed = 0L
        var entryCount = 0
        var isEncrypted = false
        try {
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    entryCount++
                    val rawSize = entry.size
                    val estSize = when {
                        rawSize >= 0L -> rawSize
                        entry.compressedSize >= 0L -> entry.compressedSize * 6L
                        else -> 4096L
                    }
                    totalUncompressed += estSize.coerceAtLeast(0L)
                    val name = entry.name.replace('\\', '/')
                    if (name == "EncryptedPackage" || name == "EncryptionInfo") {
                        isEncrypted = true
                    }
                    when {
                        detected == null && name.startsWith("word/") -> detected = DocumentFormat.DOCX
                        detected == null && name.startsWith("xl/") -> detected = DocumentFormat.XLSX
                        detected == null && name.startsWith("ppt/") -> detected = DocumentFormat.PPTX
                        name == "content.xml" -> hasContentXml = true
                        name == "mimetype" -> {
                            odfMime = try {
                                zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use {
                                    it.readText().lowercase(Locale.ROOT)
                                }
                            } catch (_: Throwable) {
                                null
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            return ZipInspectResult(
                format = if (fallback == DocumentFormat.PDF) DocumentFormat.UNKNOWN else fallback,
                totalUncompressedBytes = file.length(),
                entryCount = entryCount,
                isEncrypted = isEncrypted,
                isCorrupt = true
            )
        }

        val resolved = when {
            detected != null -> detected!!
            odfMime != null -> when {
                odfMime!!.contains("spreadsheet") -> DocumentFormat.ODS
                odfMime!!.contains("presentation") -> DocumentFormat.ODP
                odfMime!!.contains("text") -> DocumentFormat.ODT
                else -> fallback
            }
            hasContentXml -> when (fallback) {
                DocumentFormat.ODS, DocumentFormat.ODP, DocumentFormat.ODT -> fallback
                else -> DocumentFormat.ODT
            }
            else -> if (fallback == DocumentFormat.PDF) DocumentFormat.UNKNOWN else fallback
        }
        return ZipInspectResult(
            format = resolved,
            totalUncompressedBytes = totalUncompressed,
            entryCount = entryCount,
            isEncrypted = isEncrypted,
            isCorrupt = false
        )
    }

    private fun inspectZip(file: File, fallback: DocumentFormat): DocumentFormat {
        return inspectOfficeZip(file, fallback).format
    }
}

sealed interface ParsedDocument {
    data class PdfFile(
        val localFilePath: String? = null,
        val uriString: String,
        val isTempFile: Boolean = false
    ) : ParsedDocument

    data class ImageDocument(
        val localFilePath: String,
        val uriString: String,
        val ownsTempFile: Boolean = true
    ) : ParsedDocument

    data class RichHtmlDocument(
        val html: String,
        val totalPages: Int,
        val isFixedSlideLayout: Boolean = false,
        val isWideTable: Boolean = false,
        val isSimplifiedSlides: Boolean = false,
        val previewNotice: String? = null
    ) : ParsedDocument

    data class BundledOfficeDocument(
        val localFilePath: String,
        val format: DocumentFormat,
        val viewerHtmlName: String,
        val docFileName: String,
        val ownsTempFile: Boolean = true
    ) : ParsedDocument

    data class SpreadsheetDocument(
        val localFilePath: String,
        val sheets: List<XlsxSheetInfo>,
        val initialSheetData: SheetPageData,
        val isDate1904: Boolean = false,
        val ownsTempFile: Boolean = true,
        val previewNotice: String? = null,
        val maxTotalRows: Int = Int.MAX_VALUE
    ) : ParsedDocument

    data class CsvDocument(
        val localFilePath: String,
        val delimiter: Char,
        val initialChunk: CsvChunk,
        val ownsTempFile: Boolean = true
    ) : ParsedDocument

    data class StreamingTextDocument(
        val localFilePath: String,
        val initialChunk: TextChunk,
        val ownsTempFile: Boolean = true
    ) : ParsedDocument

    data class UnsupportedLegacyDocument(
        val format: DocumentFormat,
        val reason: String
    ) : ParsedDocument

    data class TextPagesDocument(
        val pages: List<String>,
        val previewNotice: String? = null
    ) : ParsedDocument
}

data class XlsxSheetInfo(
    val index: Int,
    val name: String,
    val targetPath: String
)

data class SheetPageData(
    val sheetIndex: Int,
    val sheetName: String,
    val headerRow: List<String>,
    val rows: List<List<String>>,
    val maxColumns: Int,
    val nextRowOffset: Int,
    val hasMore: Boolean
)

data class CsvChunk(
    val headerRow: List<String>,
    val rows: List<List<String>>,
    val maxColumns: Int,
    val nextByteOffset: Long,
    val hasMore: Boolean,
    val detectedCharsetName: String
)

data class TextChunk(
    val lines: List<String>,
    val nextByteOffset: Long,
    val hasMore: Boolean,
    val detectedCharsetName: String
)

/**
 * Strict HTML escaping helper so untrusted document text can never inject markup or scripts.
 */
fun String.escapeHtml(): String {
    if (isEmpty()) return this
    val sb = StringBuilder(length + 16)
    for (ch in this) {
        when (ch) {
            '&' -> sb.append("&amp;")
            '<' -> sb.append("&lt;")
            '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            '\'' -> sb.append("&#39;")
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

fun buildBaseDocumentHtml(
    bodyHtml: String,
    isDark: Boolean,
    isSlideLayout: Boolean = false,
    isWideTable: Boolean = false,
    extraCss: String = "",
    useDarkPaper: Boolean = isDark
): String {
    val outerBg = if (isDark) "#0A0F22" else "#E9EEF7"
    val pageBg = if (useDarkPaper) "#121830" else "#FFFFFF"
    val textColor = if (useDarkPaper) "#EEF2FF" else "#111827"
    val mutedColor = if (useDarkPaper) "#9AA6C8" else "#56617F"
    val borderColor = if (useDarkPaper) "rgba(238,242,255,0.14)" else "rgba(12,22,54,0.12)"
    val headerBg = if (useDarkPaper) "#1B2447" else "#EEF3FC"
    val accent = if (isDark) "#6E9BFF" else "#2563EB"
    val stripeBg = if (useDarkPaper) "rgba(255,255,255,0.03)" else "rgba(12,22,54,0.025)"

    return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
<style>
  :root {
    --sw: 100vw;
    --dw: 100vw;
    --dpt: calc(var(--dw) / 595.28);
  }
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    overflow-x: hidden;
    background: $outerBg;
    color: $textColor;
    font-family: 'Noto Sans Gujarati', 'Noto Sans Devanagari', 'Inter', system-ui, -apple-system, sans-serif;
    font-size: 14px;
    line-height: 1.48;
    -webkit-text-size-adjust: 100%;
    word-wrap: break-word;
    overflow-wrap: break-word;
  }
  body {
    padding: 68px 0 16px 0;
    display: flex;
    flex-direction: column;
    align-items: stretch;
  }
  .doc-page {
    width: var(--dw);
    ${if (!isSlideLayout && !isWideTable) "height: calc(var(--dw) * 1.4142);" else ""}
    max-width: 100%;
    background: $pageBg;
    color: $textColor;
    border: none;
    border-radius: 0;
    padding: ${if (isSlideLayout) "0" else if (isWideTable) "8px" else "calc(var(--dw) * 0.058) calc(var(--dw) * 0.068) calc(var(--dw) * 0.04) calc(var(--dw) * 0.068)"};
    margin: 0 auto 8px auto;
    box-shadow: none;
    display: flex;
    flex-direction: column;
    overflow: hidden;
    font-family: 'Noto Serif Gujarati', 'Noto Sans Gujarati', 'Noto Serif Devanagari', 'Noto Sans Devanagari', 'Source Serif 4', Georgia, serif;
    font-size: 11px;
    font-size: calc(var(--dpt) * 11.0);
    line-height: 1.42;
  }
  .doc-page-body {
    flex: 1 1 auto;
    min-height: 0;
    overflow-y: auto;
    overflow-x: hidden;
  }
  .doc-page.word-page {
    background: $pageBg;
  }
  .page-meta {
    flex: 0 0 auto;
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 9px;
    font-size: max(8px, calc(var(--dpt) * 8.5));
    font-weight: 500;
    color: $mutedColor;
    text-align: center;
    padding-top: 6px;
    margin-top: 4px;
    border-top: 1px solid ${if (useDarkPaper) "rgba(238,242,255,0.06)" else "rgba(12,22,54,0.06)"};
    letter-spacing: 0.2px;
  }
  .simplified-banner {
    width: var(--sw);
    max-width: 100%;
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 12px;
    font-weight: 600;
    color: $accent;
    background: ${if (isDark) "#1B2447" else "#EEF3FC"};
    border: 1px solid ${if (isDark) "rgba(238,242,255,0.14)" else "rgba(12,22,54,0.12)"};
    border-radius: 10px;
    padding: 8px 12px;
    margin: 0 auto 12px auto;
    text-align: center;
  }
  .slide-card, .slide-page {
    width: var(--sw);
    max-width: 100%;
    background: #FFFFFF;
    color: #111827;
    border: none;
    border-radius: 0;
    margin: 0 auto 8px auto;
    overflow: hidden;
    box-shadow: none;
  }
  .slide-page {
    padding: 14px 16px;
    background: $pageBg;
    color: $textColor;
  }
  .slide-header, .slide-badge {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 11px;
    font-weight: 600;
    color: #56617F;
    background: #EEF3FC;
    padding: 6px 12px;
    border-bottom: 1px solid rgba(12,22,54,0.10);
    display: flex;
    justify-content: space-between;
  }
  .slide-canvas {
    position: relative;
    width: 100%;
    overflow: hidden;
    background: #FFFFFF;
    color: #111827;
    font-family: 'Noto Sans Gujarati', 'Noto Sans Devanagari', 'Inter', system-ui, -apple-system, sans-serif;
  }
  .slide-shape {
    position: absolute;
    display: flex;
    flex-direction: column;
    overflow: visible;
    word-wrap: break-word;
    overflow-wrap: break-word;
    line-height: 1.15;
    font-family: 'Noto Sans Gujarati', 'Noto Sans Devanagari', 'Inter', system-ui, -apple-system, sans-serif;
  }
  .slide-shape p {
    margin: 0;
    padding: 0;
    line-height: 1.16;
  }
  .slide-shape table {
    width: 100%;
    height: 100%;
    border-collapse: collapse;
    font-size: inherit;
    line-height: 1.18;
    table-layout: fixed;
  }
  .slide-shape th, .slide-shape td {
    border: 1px solid rgba(17,24,39,0.18);
    padding: 2px 3px;
    vertical-align: middle;
    word-break: break-word;
    color: #111827;
  }
  .slide-shape img {
    margin: 0;
    border-radius: 0;
    max-width: 100%;
    max-height: 100%;
  }
  .slide-stack {
    padding: 12px 16px;
    color: #111827;
    background: #FFFFFF;
    font-family: 'Noto Sans Gujarati', 'Noto Sans Devanagari', 'Inter', system-ui, -apple-system, sans-serif;
  }
  .slide-stack p {
    margin: 0 0 6px 0;
    line-height: 1.3;
  }
  .table-wrap {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    margin: 8px 0;
    border-radius: 6px;
    border: 1px solid $borderColor;
  }
  table {
    width: 100%;
    border-collapse: collapse;
    font-family: 'Noto Sans Gujarati', 'Noto Sans Devanagari', 'Inter', system-ui, -apple-system, sans-serif;
    font-size: 10.5px;
    font-size: calc(var(--dpt) * 9.5);
    line-height: 1.32;
  }
  th, td {
    border: 1px solid $borderColor;
    padding: 4px 6px;
    vertical-align: top;
    text-align: left;
    word-wrap: break-word;
    overflow-wrap: break-word;
  }
  thead th, tr.header-row td, tr.header-row th {
    background: $headerBg;
    font-weight: 600;
    color: $textColor;
  }
  tbody tr:nth-child(even) td {
    background: $stripeBg;
  }
  .doc-page h1 { font-size: 18px; font-size: calc(var(--dpt) * 18.0); line-height: 1.25; margin: 0.7em 0 0.4em 0; font-weight: 700; }
  .doc-page h2 { font-size: 15px; font-size: calc(var(--dpt) * 14.5); line-height: 1.28; margin: 0.65em 0 0.35em 0; font-weight: 600; }
  .doc-page h3 { font-size: 13px; font-size: calc(var(--dpt) * 12.5); line-height: 1.3; margin: 0.55em 0 0.3em 0; font-weight: 600; }
  .doc-page h4, .doc-page h5, .doc-page h6 { font-size: 12px; font-size: calc(var(--dpt) * 11.5); line-height: 1.32; margin: 0.5em 0 0.25em 0; font-weight: 600; }
  .doc-page p { margin: 0 0 0.55em 0; }
  .doc-page td p, .doc-page th p { margin: 0 0 0.25em 0; }
  .doc-page td p:last-child, .doc-page th p:last-child { margin-bottom: 0; }
  ul, ol { margin: 0.25em 0 0.6em 0; padding-left: 1.5em; }
  li { margin: 0.2em 0; }
  img {
    max-width: 100%;
    height: auto;
    display: block;
    margin: 8px auto;
    border-radius: 6px;
  }
  .doc-page img {
    max-height: 360px;
    max-height: calc(var(--dpt) * 420);
    object-fit: contain;
  }
  pre {
    font-family: ui-monospace, 'SFMono-Regular', Menlo, monospace;
    font-size: 12px;
    line-height: 1.48;
    white-space: pre-wrap;
    word-break: break-word;
    margin: 0;
  }
  .notice {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 12px;
    color: $mutedColor;
    background: $headerBg;
    border-radius: 8px;
    padding: 8px 10px;
    margin-bottom: 10px;
  }
  $extraCss
</style>
</head>
<body>
$bodyHtml
</body>
</html>
""".trimIndent()
}
