package com.example.data.reader

import java.util.Locale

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
        fun detect(mimeType: String?, fileName: String): DocumentFormat {
            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()

            // Prefer explicit extension when known (Android ContentResolvers often return generic octet-stream)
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
                "txt", "md", "log", "json", "xml", "yaml", "yml", "ini", "cfg", "properties" -> return TXT
                "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "svg", "tiff", "tif" -> return IMAGE
            }

            // Fallback to MIME type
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
    }
}

sealed interface ParsedDocument {
    data class PdfFile(
        val localFilePath: String? = null,
        val uriString: String,
        val isTempFile: Boolean = false
    ) : ParsedDocument

    data class ImageDocument(
        val uriString: String,
        val isSvg: Boolean = false,
        val svgContent: String? = null
    ) : ParsedDocument

    data class AssetWebViewDocument(
        val viewerPage: String,
        val docFilePath: String,
        val docFileName: String,
        val format: DocumentFormat
    ) : ParsedDocument

    data class UnsupportedLegacyDocument(
        val format: DocumentFormat,
        val reason: String
    ) : ParsedDocument

    data class RichHtmlDocument(
        val html: String,
        val totalPages: Int,
        val isFixedSlideLayout: Boolean = false,
        val isWideTable: Boolean = false,
        val isFallbackPreview: Boolean = false,
        val format: DocumentFormat = DocumentFormat.UNKNOWN
    ) : ParsedDocument

    data class TextPagesDocument(
        val pages: List<String>
    ) : ParsedDocument
}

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
    extraCss: String = ""
): String {
    val outerBg = if (isDark) "#0A0F22" else "#E9EEF7"
    val pageBg = if (isDark) "#121830" else "#FFFFFF"
    val textColor = if (isDark) "#EEF2FF" else "#0C1636"
    val mutedColor = if (isDark) "#9AA6C8" else "#56617F"
    val borderColor = if (isDark) "rgba(238,242,255,0.14)" else "rgba(12,22,54,0.12)"
    val headerBg = if (isDark) "#1B2447" else "#EEF3FC"
    val accent = if (isDark) "#6E9BFF" else "#2563EB"
    val stripeBg = if (isDark) "rgba(255,255,255,0.03)" else "rgba(12,22,54,0.025)"

    val pagePadding = if (isSlideLayout) "0" else if (isWideTable) "10px" else "18px 16px"

    return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
<style>
  * { box-sizing: border-box; }
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    background: $outerBg;
    color: $textColor;
    font-family: 'Source Serif 4', 'Noto Serif Gujarati', 'Noto Serif Devanagari', Georgia, serif;
    font-size: 15px;
    line-height: 1.55;
    -webkit-text-size-adjust: 100%;
    word-wrap: break-word;
    overflow-wrap: anywhere;
  }
  body {
    padding: 96px 10px 88px 10px;
  }
  .doc-page {
    width: 100%;
    background: $pageBg;
    border: 1px solid $borderColor;
    border-radius: 12px;
    padding: $pagePadding;
    margin: 0 auto 14px auto;
    scroll-margin-top: 90px;
    box-shadow: ${if (isDark) "none" else "0 2px 10px rgba(12,22,54,0.06)"};
    overflow: hidden;
  }
  .page-meta {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 11px;
    font-weight: 600;
    color: $mutedColor;
    text-align: right;
    margin-bottom: 10px;
    letter-spacing: 0.2px;
  }
  .slide-page {
    aspect-ratio: 16 / 9;
    min-height: 180px;
    display: flex;
    flex-direction: column;
    justify-content: flex-start;
    padding: 16px 18px;
    position: relative;
  }
  .slide-page.aspect-4-3 {
    aspect-ratio: 4 / 3;
  }
  .slide-badge {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 10px;
    font-weight: 600;
    color: $accent;
    text-transform: uppercase;
    letter-spacing: 0.5px;
    margin-bottom: 8px;
    display: flex;
    justify-content: space-between;
  }
  .slide-title {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 18px;
    font-weight: 700;
    line-height: 1.25;
    margin: 0 0 10px 0;
    color: $textColor;
  }
  .slide-notes {
    margin-top: 8px;
    padding-top: 8px;
    border-top: 1px dashed $borderColor;
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 12px;
    color: $mutedColor;
  }
  .sheet-title {
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 13px;
    font-weight: 700;
    color: $accent;
    margin: 0 0 10px 0;
    padding-bottom: 6px;
    border-bottom: 1px solid $borderColor;
    display: flex;
    justify-content: space-between;
    align-items: center;
  }
  .table-wrap {
    width: 100%;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    margin: 10px 0;
    border-radius: 8px;
    border: 1px solid $borderColor;
  }
  table {
    width: 100%;
    border-collapse: collapse;
    font-family: system-ui, -apple-system, 'Inter', sans-serif;
    font-size: 12px;
    line-height: 1.38;
  }
  th, td {
    border: 1px solid $borderColor;
    padding: 6px 8px;
    vertical-align: top;
    text-align: left;
    min-width: 52px;
    max-width: 280px;
    word-break: break-word;
  }
  thead th, tr.header-row td, tr.header-row th {
    background: $headerBg;
    font-weight: 600;
    color: $textColor;
  }
  tbody tr:nth-child(even) td {
    background: $stripeBg;
  }
  td.num {
    text-align: right;
    font-variant-numeric: tabular-nums;
  }
  td.col-idx, th.col-idx {
    background: $headerBg;
    color: $mutedColor;
    font-size: 10px;
    font-weight: 600;
    text-align: center;
    min-width: 28px;
    width: 28px;
    padding: 4px;
  }
  h1 { font-size: 21px; line-height: 1.3; margin: 14px 0 8px 0; font-weight: 700; }
  h2 { font-size: 18px; line-height: 1.32; margin: 12px 0 6px 0; font-weight: 600; }
  h3 { font-size: 16px; line-height: 1.35; margin: 10px 0 5px 0; font-weight: 600; }
  h4, h5, h6 { font-size: 15px; line-height: 1.35; margin: 8px 0 4px 0; font-weight: 600; }
  p { margin: 0 0 9px 0; }
  ul, ol { margin: 4px 0 10px 0; padding-left: 22px; }
  li { margin: 2px 0; }
  img {
    max-width: 100%;
    height: auto;
    display: block;
    margin: 10px auto;
    border-radius: 6px;
  }
  pre {
    font-family: ui-monospace, 'SFMono-Regular', Menlo, monospace;
    font-size: 12.5px;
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
  .page-break {
    height: 0;
    margin: 0;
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
