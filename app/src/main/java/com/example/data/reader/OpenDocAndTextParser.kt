package com.example.data.reader

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure-Kotlin parsers for OpenDocument (ODT, ODS, ODP), RTF, CSV/TSV, and plain text.
 * Zero native C/C++ dependencies; handles Gujarati, Hindi, and Unicode cleanly.
 */
object OpenDocAndTextParser {

    // =========================================================================================
    // ODT (OpenDocument Text)
    // =========================================================================================

    fun parseOdt(
        bytes: ByteArray,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        val entries = ZipXmlUtils.readZipEntries(bytes)
        val contentXml = entries["content.xml"]
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml(
                    A4Paginator.wrapA4Page("<p>Unable to read OpenDocument text content.</p>", 1, 1),
                    isDark = isDark,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = 1
            )

        val blocks = mutableListOf<A4Paginator.Block>()
        runCatching {
            val p = newParser(contentXml)
            var event = p.eventType
            var inBodyText = false
            var inTable = false
            var inRow = false
            var inCell = false
            var inList = false
            var inListItem = false
            var headingLevel = 0
            val pBuf = StringBuilder()
            val pPlain = StringBuilder()
            var pImages = 0
            var pBreaks = 0

            val tableRows = mutableListOf<A4Paginator.TableRow>()
            var currentRowCells = StringBuilder()
            var currentRowPlainLen = 0
            var currentRowCols = 0
            var currentRowImages = 0
            var currentRowBreaks = 0
            var maxTableCols = 1
            val cellBuf = StringBuilder()
            var cellPlainLen = 0
            var cellImages = 0
            var cellBreaks = 0
            var cellSpan = 1

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "text" -> inBodyText = true
                        "table" -> if (inBodyText) {
                            inTable = true
                            tableRows.clear()
                            maxTableCols = 1
                        }
                        "table-row" -> if (inTable) {
                            inRow = true
                            currentRowCells = StringBuilder()
                            currentRowPlainLen = 0
                            currentRowCols = 0
                            currentRowImages = 0
                            currentRowBreaks = 0
                        }
                        "table-cell" -> if (inRow) {
                            inCell = true
                            cellSpan = p.attr("number-columns-spanned")?.toIntOrNull()?.coerceIn(1, 20) ?: 1
                            cellBuf.setLength(0)
                            cellPlainLen = 0
                            cellImages = 0
                            cellBreaks = 0
                        }
                        "list" -> if (inBodyText && !inTable) {
                            inList = true
                        }
                        "list-item" -> if (inList) inListItem = true
                        "h" -> if (inBodyText) {
                            headingLevel = p.attr("outline-level")?.toIntOrNull()?.coerceIn(1, 6) ?: 2
                            pBuf.setLength(0)
                            pPlain.setLength(0)
                            pImages = 0
                            pBreaks = 0
                        }
                        "p" -> if (inBodyText) {
                            headingLevel = 0
                            pBuf.setLength(0)
                            pPlain.setLength(0)
                            pImages = 0
                            pBreaks = 0
                        }
                        "tab" -> {
                            pBuf.append("    ")
                            pPlain.append("    ")
                        }
                        "line-break" -> {
                            pBuf.append("<br/>")
                            pBreaks++
                        }
                        "s" -> {
                            pBuf.append(" ")
                            pPlain.append(" ")
                        }
                        "image" -> if (inBodyText) {
                            val href = p.attr("href")?.replace('\\', '/')
                            val imgBytes = href?.let { entries[it] }
                            if (href != null && imgBytes != null) {
                                pBuf.append("<img src=\"${ZipXmlUtils.imageDataUri(href, imgBytes)}\" alt=\"Image\" />")
                                pImages++
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inBodyText) {
                        val txt = p.text.orEmpty()
                        if (txt.isNotEmpty()) {
                            pBuf.append(txt.escapeHtml())
                            pPlain.append(txt)
                        }
                    }
                    XmlPullParser.END_TAG -> when (tag) {
                        "h" -> if (inBodyText) {
                            val content = pBuf.toString().trim()
                            if (content.isNotEmpty()) {
                                val lvl = headingLevel.coerceIn(1, 6)
                                val defaultPt = when (lvl) {
                                    1 -> 18f
                                    2 -> 14.5f
                                    3 -> 12.5f
                                    else -> 11.5f
                                }
                                blocks.add(
                                    A4Paginator.Block.Heading(
                                        html = "<h$lvl>$content</h$lvl>",
                                        level = lvl,
                                        plainText = pPlain.toString().trim(),
                                        fontSizePt = defaultPt
                                    )
                                )
                            }
                            pBuf.setLength(0)
                            pPlain.setLength(0)
                            pImages = 0
                            pBreaks = 0
                            headingLevel = 0
                        }
                        "p" -> if (inBodyText) {
                            val content = pBuf.toString().trim()
                            val plain = pPlain.toString().trim()
                            if (content.isNotEmpty()) {
                                when {
                                    inCell -> {
                                        if (cellBuf.isNotEmpty()) {
                                            cellBuf.append("<br/>")
                                            cellBreaks++
                                        }
                                        cellBuf.append(content)
                                        cellPlainLen += plain.length
                                        cellImages += pImages
                                        cellBreaks += pBreaks
                                    }
                                    inListItem -> blocks.add(
                                        A4Paginator.Block.ListItem(
                                            listTag = "ul",
                                            html = "<li>$content</li>",
                                            plainText = plain,
                                            lineBreaks = pBreaks,
                                            imageCount = pImages
                                        )
                                    )
                                    else -> blocks.add(
                                        A4Paginator.Block.Paragraph(
                                            html = "<p>$content</p>",
                                            plainText = plain,
                                            lineBreaks = pBreaks,
                                            imageCount = pImages
                                        )
                                    )
                                }
                            }
                            pBuf.setLength(0)
                            pPlain.setLength(0)
                            pImages = 0
                            pBreaks = 0
                        }
                        "list-item" -> inListItem = false
                        "list" -> inList = false
                        "table-cell" -> if (inCell) {
                            val isHeader = tableRows.isEmpty()
                            val cellTag = if (isHeader) "th" else "td"
                            val attr = if (cellSpan > 1) " colspan=\"$cellSpan\"" else ""
                            currentRowCells.append("<$cellTag$attr>")
                                .append(cellBuf.toString().ifBlank { "&nbsp;" })
                                .append("</$cellTag>")
                            currentRowPlainLen += cellPlainLen
                            currentRowCols += cellSpan
                            currentRowImages += cellImages
                            if (cellBreaks > currentRowBreaks) currentRowBreaks = cellBreaks
                            inCell = false
                        }
                        "table-row" -> if (inRow) {
                            if (currentRowCells.isNotEmpty()) {
                                val isHeader = tableRows.isEmpty()
                                val trClass = if (isHeader) " class=\"header-row\"" else ""
                                tableRows.add(
                                    A4Paginator.TableRow(
                                        html = "<tr$trClass>$currentRowCells</tr>",
                                        plainTextLength = currentRowPlainLen,
                                        isHeader = isHeader,
                                        imageCount = currentRowImages,
                                        lineBreaks = currentRowBreaks
                                    )
                                )
                                if (currentRowCols > maxTableCols) maxTableCols = currentRowCols
                            }
                            inRow = false
                        }
                        "table" -> if (inTable) {
                            if (tableRows.isNotEmpty()) {
                                blocks.add(A4Paginator.Block.Table(tableRows.toList(), maxTableCols))
                                tableRows.clear()
                            }
                            inTable = false
                        }
                        "text" -> inBodyText = false
                    }
                }
                event = p.next()
            }
        }

        if (blocks.isEmpty()) {
            blocks.add(A4Paginator.Block.Paragraph("<p>(Empty OpenDocument file)</p>", "(Empty OpenDocument file)"))
        }
        val pages = A4Paginator.paginate(blocks)
        val html = buildBaseDocumentHtml(
            pages.joinToString("\n"),
            isDark = isDark,
            useDarkPaper = useDarkPaper
        )
        return ParsedDocument.RichHtmlDocument(html = html, totalPages = pages.size)
    }

    // =========================================================================================
    // ODS (OpenDocument Spreadsheet)
    // =========================================================================================

    fun parseOds(
        bytes: ByteArray,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        val entries = ZipXmlUtils.readZipEntries(bytes, keepMedia = false)
        val contentXml = entries["content.xml"]
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml(
                    "<div class=\"doc-page\"><p>Unable to read spreadsheet content.</p></div>",
                    isDark = isDark,
                    isWideTable = true,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = 1,
                isWideTable = true
            )

        val sheets = mutableListOf<Pair<String, List<List<String>>>>()
        runCatching {
            val p = newParser(contentXml)
            var event = p.eventType
            var currentSheetName = ""
            var currentRows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            var repeatCols = 1
            var inCellP = false
            val cellBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "table" -> {
                            currentSheetName = p.attr("name") ?: "Sheet ${sheets.size + 1}"
                            currentRows = mutableListOf()
                        }
                        "table-row" -> currentRow = mutableListOf()
                        "table-cell" -> {
                            repeatCols = (p.attr("number-columns-repeated")?.toIntOrNull() ?: 1).coerceIn(1, 20)
                            cellBuf.setLength(0)
                        }
                        "p" -> inCellP = true
                    }
                    XmlPullParser.TEXT -> if (inCellP) cellBuf.append(p.text.orEmpty())
                    XmlPullParser.END_TAG -> when (tag) {
                        "p" -> {
                            if (inCellP) cellBuf.append(" ")
                            inCellP = false
                        }
                        "table-cell" -> {
                            val text = cellBuf.toString().trim()
                            // Skip trailing empty repeated columns
                            val count = if (text.isEmpty() && repeatCols > 3) 0 else repeatCols
                            repeat(count) {
                                if (currentRow.size < 40) currentRow.add(text)
                            }
                            cellBuf.setLength(0)
                        }
                        "table-row" -> {
                            if (currentRow.any { it.isNotBlank() } && currentRows.size < 350) {
                                currentRows.add(currentRow.toList())
                            }
                        }
                        "table" -> {
                            sheets.add(currentSheetName to currentRows)
                        }
                    }
                }
                event = p.next()
            }
        }

        if (sheets.isEmpty()) {
            return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml(
                    "<div class=\"doc-page\"><p>(Empty spreadsheet)</p></div>",
                    isDark = isDark,
                    isWideTable = true,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = 1,
                isWideTable = true
            )
        }

        val body = StringBuilder()
        sheets.forEachIndexed { idx, (name, rows) ->
            body.append("<div class=\"doc-page\">")
            body.append("<div class=\"sheet-title\"><span>${name.escapeHtml()}</span><span>Sheet ${idx + 1} of ${sheets.size}</span></div>")
            if (rows.isEmpty()) body.append("<p>(Empty sheet)</p>")
            else body.append(ZipXmlUtils.renderGridTableHtml(rows))
            body.append("</div>")
        }

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(
                body.toString(),
                isDark = isDark,
                isWideTable = true,
                useDarkPaper = useDarkPaper
            ),
            totalPages = sheets.size,
            isWideTable = true
        )
    }

    // =========================================================================================
    // ODP (OpenDocument Presentation)
    // =========================================================================================

    fun parseOdp(
        bytes: ByteArray,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        val entries = ZipXmlUtils.readZipEntries(bytes)
        val contentXml = entries["content.xml"]
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml(
                    "<div class=\"doc-page\"><p>Unable to read presentation content.</p></div>",
                    isDark = isDark,
                    isSlideLayout = true,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = 1,
                isFixedSlideLayout = true
            )

        val slides = mutableListOf<String>()
        runCatching {
            val p = newParser(contentXml)
            var event = p.eventType
            var inPage = false
            var inP = false
            var firstLine = true
            val slideBuf = StringBuilder()
            val pBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "page" -> {
                            inPage = true
                            firstLine = true
                            slideBuf.setLength(0)
                        }
                        "p" -> if (inPage) {
                            inP = true
                            pBuf.setLength(0)
                        }
                        "image" -> if (inPage) {
                            val href = p.attr("href")?.replace('\\', '/')
                            val imgBytes = href?.let { entries[it] }
                            if (href != null && imgBytes != null) {
                                slideBuf.append("<img src=\"${ZipXmlUtils.imageDataUri(href, imgBytes)}\" alt=\"Slide image\" />")
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inP) pBuf.append(p.text.orEmpty())
                    XmlPullParser.END_TAG -> when (tag) {
                        "p" -> if (inP) {
                            val line = pBuf.toString().trim()
                            if (line.isNotEmpty()) {
                                if (firstLine) {
                                    slideBuf.append("<div class=\"slide-title\">${line.escapeHtml()}</div>")
                                    firstLine = false
                                } else {
                                    slideBuf.append("<p>${line.escapeHtml()}</p>")
                                }
                            }
                            inP = false
                        }
                        "page" -> if (inPage) {
                            slides.add(if (slideBuf.isBlank()) "<p>(Visual slide)</p>" else slideBuf.toString())
                            inPage = false
                        }
                    }
                }
                event = p.next()
            }
        }

        if (slides.isEmpty()) {
            slides.add("<p>(No slides found in presentation.)</p>")
        }

        val body = slides.mapIndexed { idx, content ->
            "<div class=\"doc-page slide-page\"><div class=\"slide-badge\"><span>Slide ${idx + 1}</span><span>${idx + 1} / ${slides.size}</span></div>$content</div>"
        }.joinToString("\n")

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(
                body,
                isDark = isDark,
                isSlideLayout = true,
                useDarkPaper = useDarkPaper
            ),
            totalPages = slides.size,
            isFixedSlideLayout = true
        )
    }

    // =========================================================================================
    // CSV / TSV PARSER (RFC 4180 aware)
    // =========================================================================================

    fun parseCsv(
        bytes: ByteArray,
        fileName: String,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        val text = decodeTextSmart(bytes)
        val delimiter = when {
            fileName.endsWith(".tsv", true) -> '\t'
            else -> detectCsvDelimiter(text)
        }
        val rows = parseDelimitedRows(text, delimiter, maxRows = 450, maxCols = 40)
        val truncated = text.count { it == '\n' } > 450
        val tableHtml = ZipXmlUtils.renderGridTableHtml(rows, truncated)
        val title = fileName.escapeHtml()
        val body = "<div class=\"doc-page\"><div class=\"sheet-title\"><span>$title</span><span>${rows.size} rows</span></div>$tableHtml</div>"
        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(
                body,
                isDark = isDark,
                isWideTable = true,
                useDarkPaper = useDarkPaper
            ),
            totalPages = 1,
            isWideTable = true
        )
    }

    private fun detectCsvDelimiter(sample: String): Char {
        val firstLine = sample.lineSequence().firstOrNull().orEmpty()
        val counts = mapOf(
            ',' to firstLine.count { it == ',' },
            ';' to firstLine.count { it == ';' },
            '\t' to firstLine.count { it == '\t' }
        )
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    private fun parseDelimitedRows(
        text: String,
        delimiter: Char,
        maxRows: Int,
        maxCols: Int
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len && rows.size < maxRows) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < len && text[i + 1] == '"') {
                            cell.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    if (row.size < maxCols) row.add(cell.toString().trim())
                    cell.setLength(0)
                }
                ch == '\r' -> {
                    if (row.size < maxCols) row.add(cell.toString().trim())
                    cell.setLength(0)
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                    if (i + 1 < len && text[i + 1] == '\n') i++
                }
                ch == '\n' -> {
                    if (row.size < maxCols) row.add(cell.toString().trim())
                    cell.setLength(0)
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (rows.size < maxRows && (cell.isNotEmpty() || row.isNotEmpty())) {
            if (row.size < maxCols) row.add(cell.toString().trim())
            if (row.any { it.isNotEmpty() }) rows.add(row)
        }
        return rows
    }

    // =========================================================================================
    // RTF PARSER (supports bold/italic/underline, Unicode \uN, \'xx hex, skips metadata groups)
    // =========================================================================================

    private data class RtfState(
        var bold: Boolean = false,
        var italic: Boolean = false,
        var underline: Boolean = false,
        var skipGroup: Boolean = false,
        var ucSkip: Int = 1
    )

    fun parseRtf(
        bytes: ByteArray,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        val raw = String(bytes, Charsets.ISO_8859_1)
        val stack = ArrayDeque<RtfState>()
        var state = RtfState()
        val blocks = mutableListOf<A4Paginator.Block>()
        var pendingPara = StringBuilder()
        var pendingPlain = StringBuilder()
        var spanOpen = false

        val ignorableDestinations = setOf(
            "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
            "header", "footer", "headerl", "headerr", "footerl", "footerr",
            "themedata", "colorschememapping", "latentstyles", "datastore", "generator"
        )

        fun closeSpan() {
            if (spanOpen) {
                pendingPara.append("</span>")
                spanOpen = false
            }
        }

        fun appendStyled(text: String) {
            if (state.skipGroup || text.isEmpty()) return
            pendingPlain.append(text)
            val escaped = text.escapeHtml()
            val styles = mutableListOf<String>()
            if (state.bold) styles.add("font-weight:700")
            if (state.italic) styles.add("font-style:italic")
            if (state.underline) styles.add("text-decoration:underline")
            if (styles.isEmpty()) {
                pendingPara.append(escaped)
            } else {
                pendingPara.append("<span style=\"${styles.joinToString(";")}\">$escaped</span>")
            }
        }

        fun flushPara() {
            closeSpan()
            val s = pendingPara.toString().trim()
            if (s.isNotEmpty()) {
                blocks.add(
                    A4Paginator.Block.Paragraph(
                        html = "<p>$s</p>",
                        plainText = pendingPlain.toString().trim()
                    )
                )
            }
            pendingPara = StringBuilder()
            pendingPlain = StringBuilder()
        }

        var i = 0
        val n = raw.length
        while (i < n) {
            val c = raw[i]
            when (c) {
                '{' -> {
                    stack.addLast(state.copy())
                    i++
                }
                '}' -> {
                    if (stack.isNotEmpty()) state = stack.removeLast()
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= n) break
                    val next = raw[i]
                    when (next) {
                        '\\', '{', '}' -> {
                            appendStyled(next.toString())
                            i++
                        }
                        '*' -> {
                            state.skipGroup = true
                            i++
                        }
                        '\'' -> {
                            if (i + 2 < n) {
                                val hex = raw.substring(i + 1, i + 3).toIntOrNull(16)
                                if (hex != null) {
                                    appendStyled(hex.toChar().toString())
                                }
                                i += 3
                            } else i++
                        }
                        '~' -> { appendStyled(" "); i++ }
                        '\r', '\n' -> { flushPara(); i++ }
                        else -> {
                            val wordStart = i
                            while (i < n && raw[i].isLetter()) i++
                            val word = raw.substring(wordStart, i)
                            val paramStart = i
                            if (i < n && (raw[i] == '-' || raw[i].isDigit())) {
                                i++
                                while (i < n && raw[i].isDigit()) i++
                            }
                            val param = raw.substring(paramStart, i).toIntOrNull()
                            if (i < n && raw[i] == ' ') i++

                            if (word in ignorableDestinations) {
                                state.skipGroup = true
                            } else if (!state.skipGroup) {
                                when (word) {
                                    "par", "line" -> flushPara()
                                    "tab" -> appendStyled("    ")
                                    "b" -> state.bold = param != 0
                                    "i" -> state.italic = param != 0
                                    "ul" -> state.underline = param != 0
                                    "ulnone" -> state.underline = false
                                    "plain" -> {
                                        state.bold = false
                                        state.italic = false
                                        state.underline = false
                                    }
                                    "uc" -> state.ucSkip = (param ?: 1).coerceIn(0, 4)
                                    "u" -> if (param != null) {
                                        val code = if (param < 0) param + 65536 else param
                                        appendStyled(code.toChar().toString())
                                        // Skip fallback ANSI characters declared by \ucN
                                        var skipped = 0
                                        while (skipped < state.ucSkip && i < n) {
                                            if (raw[i] == '\\' && i + 3 < n && raw[i + 1] == '\'') i += 4
                                            else i++
                                            skipped++
                                        }
                                    }
                                    "page" -> {
                                        flushPara()
                                        blocks.add(A4Paginator.Block.PageBreak)
                                    }
                                }
                            }
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    appendStyled(c.toString())
                    i++
                }
            }
        }
        flushPara()

        if (blocks.isEmpty()) {
            blocks.add(A4Paginator.Block.Paragraph("<p>(No readable text in RTF file.)</p>", "(No readable text in RTF file.)"))
        }
        val pages = A4Paginator.paginate(blocks)
        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(
                pages.joinToString("\n"),
                isDark = isDark,
                useDarkPaper = useDarkPaper
            ),
            totalPages = pages.size
        )
    }

    // =========================================================================================
    // TEXT / MARKDOWN / CODE DECODER
    // =========================================================================================

    fun decodeTextSmart(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        return when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            else -> {
                // Heuristic for BOM-less UTF-16LE / UTF-16BE (common in Windows Notepad exports)
                val sampleLen = minOf(bytes.size, 256)
                if (sampleLen >= 8) {
                    var evenNulls = 0
                    var oddNulls = 0
                    for (idx in 0 until sampleLen) {
                        if (bytes[idx] == 0.toByte()) {
                            if (idx % 2 == 0) evenNulls++ else oddNulls++
                        }
                    }
                    val pairs = sampleLen / 2
                    if (oddNulls > pairs * 0.35 && evenNulls < pairs * 0.1) {
                        return String(bytes, StandardCharsets.UTF_16LE)
                    }
                    if (evenNulls > pairs * 0.35 && oddNulls < pairs * 0.1) {
                        return String(bytes, StandardCharsets.UTF_16BE)
                    }
                }
                val utf8 = String(bytes, StandardCharsets.UTF_8)
                val replacementCount = utf8.count { it == '\uFFFD' }
                if (replacementCount > utf8.length * 0.05 && utf8.length > 20) {
                    String(bytes, Charset.forName("windows-1252"))
                } else {
                    utf8
                }
            }
        }
    }

    fun parseTextDocument(
        bytes: ByteArray,
        fileName: String,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument {
        val text = decodeTextSmart(bytes)
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in setOf("json", "xml", "yaml", "yml", "ini", "cfg", "log")) {
            val chunks = text.chunked(3200).ifEmpty { listOf("(Empty file)") }
            val body = chunks.mapIndexed { idx, chunk ->
                A4Paginator.wrapA4Page(
                    innerHtml = "<pre>${chunk.escapeHtml()}</pre>",
                    pageNumber = idx + 1,
                    totalPages = chunks.size,
                    pageClass = "doc-page"
                )
            }.joinToString("\n")
            return ParsedDocument.RichHtmlDocument(
                html = buildBaseDocumentHtml(
                    body,
                    isDark = isDark,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = chunks.size
            )
        }
        return ParsedDocument.TextPagesDocument(
            pages = splitTextIntoReadablePages(text)
        )
    }

    private fun splitTextIntoReadablePages(text: String, maxCharsPerPage: Int = 2000): List<String> {
        if (text.isBlank()) return listOf("(Empty text file)")
        if (text.length <= maxCharsPerPage) return listOf(text)
        val pages = mutableListOf<String>()
        val paragraphs = text.split("\n")
        val current = StringBuilder()
        for (line in paragraphs) {
            if (current.length + line.length + 1 > maxCharsPerPage && current.isNotEmpty()) {
                pages.add(current.toString().trimEnd())
                current.setLength(0)
            }
            if (line.length > maxCharsPerPage) {
                line.chunked(maxCharsPerPage).forEach { part ->
                    if (current.isNotEmpty()) {
                        pages.add(current.toString().trimEnd())
                        current.setLength(0)
                    }
                    pages.add(part)
                }
            } else {
                current.append(line).append('\n')
            }
        }
        if (current.isNotEmpty()) pages.add(current.toString().trimEnd())
        return pages
    }

    private fun newParser(bytes: ByteArray): XmlPullParser {
        return Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(bytes), null)
        }
    }

    private fun XmlPullParser.localNameCompat(): String = name?.substringAfter(':') ?: ""

    private fun XmlPullParser.attr(localName: String): String? {
        for (i in 0 until attributeCount) {
            val n = getAttributeName(i)
            if (n == localName || n.endsWith(":$localName")) return getAttributeValue(i)
        }
        return null
    }
}
