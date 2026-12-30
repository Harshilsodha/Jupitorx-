package com.example.data.reader

import com.example.data.reader.ZipXmlUtils.attrCompat
import com.example.data.reader.ZipXmlUtils.localNameCompat
import com.example.data.reader.ZipXmlUtils.newParser
import com.example.data.reader.ZipXmlUtils.parseRelationships
import com.example.data.reader.ZipXmlUtils.readDownscaledImageDataUri
import com.example.data.reader.ZipXmlUtils.readEntryBytes
import com.example.data.reader.ZipXmlUtils.sanitizeHexColor
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Pure-Kotlin DOCX parser backed by java.util.zip.ZipFile and android.util.Xml.newPullParser.
 * Keeps original document order (paragraphs, headings, lists, images, and tables interleaved).
 * Supports:
 * - Headings via pStyle
 * - Bold, italic, underline, strike, color, size, tabs, line breaks
 * - Tables with merged cells (gridSpan + vMerge rowspan)
 * - Bullet & numbered lists (numbering.xml)
 * - Embedded images (a:blip r:embed -> document.xml.rels -> word/media) downscaled as base64
 * - Gujarati, Hindi, and Unicode scripts with strict HTML escaping
 */
object OfficeDocxParser {

    private const val MAX_INLINE_IMAGES = 24
    private const val MAX_TOTAL_IMAGE_B64_CHARS = 6_000_000

    private data class RunStyle(
        var bold: Boolean = false,
        var italic: Boolean = false,
        var underline: Boolean = false,
        var strike: Boolean = false,
        var colorHex: String? = null,
        var fontSizePt: Float? = null
    ) {
        fun reset() {
            bold = false
            italic = false
            underline = false
            strike = false
            colorHex = null
            fontSizePt = null
        }

        fun copy(): RunStyle = RunStyle(bold, italic, underline, strike, colorHex, fontSizePt)
    }

    private data class CellData(
        val html: String,
        val gridSpan: Int,
        val vMerge: String?, // "restart", "continue", or null
        val fillHex: String? = null,
        val plainTextLength: Int = 0,
        val lineBreaks: Int = 0,
        val imageCount: Int = 0
    )

    fun parse(
        file: File,
        isDark: Boolean,
        useDarkPaper: Boolean = isDark
    ): ParsedDocument.RichHtmlDocument {
        ZipFile(file).use { zip ->
            val docBytes = readEntryBytes(zip, "word/document.xml")
                ?: return ParsedDocument.RichHtmlDocument(
                    html = buildBaseDocumentHtml(
                        A4Paginator.wrapA4Page(
                            "<p>This Word document does not contain a readable word/document.xml body.</p>",
                            pageNumber = 1,
                            totalPages = 1
                        ),
                        isDark = isDark,
                        useDarkPaper = useDarkPaper
                    ),
                    totalPages = 1
                )

            val rels = parseRelationships(zip, "word/_rels/document.xml.rels", "word/")
            val orderedNumIds = parseOrderedNumberingIds(zip)
            val headingStyleLevels = parseHeadingStyles(zip)
            val imageCache = HashMap<String, String?>()
            var imageCount = 0
            var totalB64Chars = 0

            fun resolveImage(embedId: String?): String? {
                if (embedId.isNullOrBlank()) return null
                val path = rels[embedId] ?: return null
                if (imageCache.containsKey(path)) return imageCache[path]
                if (imageCount >= MAX_INLINE_IMAGES || totalB64Chars >= MAX_TOTAL_IMAGE_B64_CHARS) {
                    return null
                }
                val dataUri = readDownscaledImageDataUri(zip, path, maxEdgePx = 960)
                if (dataUri != null) {
                    imageCount++
                    totalB64Chars += dataUri.length
                }
                imageCache[path] = dataUri
                return dataUri
            }

            val blocks = mutableListOf<A4Paginator.Block>()

            val parser = newParser(docBytes)
            var event = parser.eventType

            var inBody = false
            var inP = false
            var inPPr = false
            var inR = false
            var inRPr = false
            var inT = false
            var inTbl = false
            var inTr = false
            var inTc = false
            var inTcPr = false
            var inNumPr = false
            var pendingPageBreak = false

            var pStyle: String? = null
            var pAlign: String? = null
            var pIsList = false
            var pListNumId: String? = null
            var pListLevel = 0
            val pHtml = StringBuilder()
            val pPlainText = StringBuilder()
            var pMaxFontPt = 11f
            var pLineBreaks = 0
            var pImageCount = 0

            val runStyle = RunStyle()
            val runText = StringBuilder()

            // Table accumulation so we can calculate real vMerge rowspans cleanly
            val tableRows = mutableListOf<MutableList<CellData>>()
            var currentRow: MutableList<CellData>? = null
            val cellHtml = StringBuilder()
            var cellPlainLen = 0
            var cellLineBreaks = 0
            var cellImageCount = 0
            var cellGridSpan = 1
            var cellVMerge: String? = null
            var cellFillHex: String? = null

            fun adjustColorForTheme(hex: String): String? {
                if (!useDarkPaper) return hex
                val c = hex.removePrefix("#")
                if (c.length != 6) return hex
                val r = c.substring(0, 2).toIntOrNull(16) ?: return hex
                val g = c.substring(2, 4).toIntOrNull(16) ?: return hex
                val b = c.substring(4, 6).toIntOrNull(16) ?: return hex
                val luminance = (0.299 * r + 0.587 * g + 0.114 * b)
                // Omit near-black text colors on dark paper so light ink remains legible
                return if (luminance < 55.0) null else hex
            }

            fun flushRun() {
                if (runText.isEmpty()) return
                val styleParts = mutableListOf<String>()
                runStyle.colorHex?.let { adjustColorForTheme(it) }?.let { styleParts.add("color:$it") }
                runStyle.fontSizePt?.let { pt ->
                    val clamped = pt.coerceIn(7f, 48f)
                    if (clamped > pMaxFontPt) pMaxFontPt = clamped
                    styleParts.add(String.format(Locale.US, "font-size:calc(var(--dpt) * %.1f)", clamped))
                }
                if (runStyle.underline && runStyle.strike) {
                    styleParts.add("text-decoration:underline line-through")
                } else if (runStyle.underline) {
                    styleParts.add("text-decoration:underline")
                } else if (runStyle.strike) {
                    styleParts.add("text-decoration:line-through")
                }

                val target = pHtml
                val openSpan = if (styleParts.isNotEmpty()) "<span style=\"${styleParts.joinToString(";")}\">" else ""
                val closeSpan = if (styleParts.isNotEmpty()) "</span>" else ""

                val openTags = buildString {
                    if (runStyle.bold) append("<strong>")
                    if (runStyle.italic) append("<em>")
                    append(openSpan)
                }
                val closeTags = buildString {
                    append(closeSpan)
                    if (runStyle.italic) append("</em>")
                    if (runStyle.bold) append("</strong>")
                }

                target.append(openTags).append(runText).append(closeTags)
                runText.setLength(0)
            }

            fun flushParagraph() {
                flushRun()
                val content = pHtml.toString()
                val plain = pPlainText.toString()
                val lineBreaks = pLineBreaks
                val imageCount = pImageCount
                val maxFontPt = pMaxFontPt
                pHtml.setLength(0)
                pPlainText.setLength(0)
                pLineBreaks = 0
                pImageCount = 0
                pMaxFontPt = 11f

                if (inTc) {
                    if (content.isNotBlank()) {
                        val alignAttr = pAlign?.let { " style=\"text-align:$it\"" }.orEmpty()
                        if (cellHtml.isNotEmpty()) cellLineBreaks++
                        cellHtml.append("<p$alignAttr>").append(content).append("</p>")
                        cellPlainLen += plain.length
                        cellLineBreaks += lineBreaks
                        cellImageCount += imageCount
                    }
                    pStyle = null
                    pAlign = null
                    pIsList = false
                    pListNumId = null
                    pListLevel = 0
                    return
                }

                if (content.isBlank()) {
                    if (pendingPageBreak) {
                        blocks.add(A4Paginator.Block.PageBreak)
                        pendingPageBreak = false
                    }
                    pStyle = null
                    pAlign = null
                    pIsList = false
                    pListNumId = null
                    pListLevel = 0
                    return
                }

                val alignStyle = pAlign?.let { "text-align:$it;" }.orEmpty()
                val headingLevel = resolveHeadingLevel(pStyle, headingStyleLevels)

                if (pIsList && headingLevel == 0) {
                    val listTag = if (pListNumId != null && pListNumId in orderedNumIds) "ol" else "ul"
                    val indentPx = (pListLevel.coerceIn(0, 6)) * 18
                    val liStyle = buildString {
                        if (indentPx > 0) append("margin-left:${indentPx}px;")
                        append(alignStyle)
                    }
                    val liAttr = if (liStyle.isNotEmpty()) " style=\"$liStyle\"" else ""
                    blocks.add(
                        A4Paginator.Block.ListItem(
                            listTag = listTag,
                            html = "<li$liAttr>$content</li>",
                            plainText = plain,
                            fontSizePt = maxFontPt,
                            lineBreaks = lineBreaks,
                            imageCount = imageCount
                        )
                    )
                } else {
                    if (headingLevel in 1..6) {
                        val attr = if (alignStyle.isNotEmpty()) " style=\"$alignStyle\"" else ""
                        val headingDefaultPt = when (headingLevel) {
                            1 -> 18f
                            2 -> 14.5f
                            3 -> 12.5f
                            else -> 11.5f
                        }
                        blocks.add(
                            A4Paginator.Block.Heading(
                                html = "<h$headingLevel$attr>$content</h$headingLevel>",
                                level = headingLevel,
                                plainText = plain,
                                fontSizePt = maxOf(headingDefaultPt, maxFontPt)
                            )
                        )
                    } else {
                        val attr = if (alignStyle.isNotEmpty()) " style=\"$alignStyle\"" else ""
                        blocks.add(
                            A4Paginator.Block.Paragraph(
                                html = "<p$attr>$content</p>",
                                plainText = plain,
                                fontSizePt = maxFontPt,
                                lineBreaks = lineBreaks,
                                imageCount = imageCount
                            )
                        )
                    }
                }

                if (pendingPageBreak) {
                    blocks.add(A4Paginator.Block.PageBreak)
                    pendingPageBreak = false
                }

                pStyle = null
                pAlign = null
                pIsList = false
                pListNumId = null
                pListLevel = 0
            }

            fun flushTable() {
                if (tableRows.isEmpty()) return

                // Compute rowspan matrix for vMerge cells
                val rowCount = tableRows.size
                val rowSpans = Array(rowCount) { IntArray(tableRows[it].size) { 1 } }
                val skipCell = Array(rowCount) { BooleanArray(tableRows[it].size) { false } }
                val rowHasSpanLock = BooleanArray(rowCount) { false }
                var maxCols = 1

                for (r in 0 until rowCount) {
                    var colIdx = 0
                    val row = tableRows[r]
                    for (c in row.indices) {
                        val cell = row[c]
                        if (cell.vMerge == "restart") {
                            var span = 1
                            var rr = r + 1
                            while (rr < rowCount) {
                                val nextCellIdx = findCellAtColumn(tableRows[rr], colIdx)
                                if (nextCellIdx != null && tableRows[rr][nextCellIdx].vMerge == "continue") {
                                    skipCell[rr][nextCellIdx] = true
                                    rowHasSpanLock[rr] = true
                                    span++
                                    rr++
                                } else {
                                    break
                                }
                            }
                            rowSpans[r][c] = span
                            if (span > 1) rowHasSpanLock[r] = true
                        } else if (cell.vMerge == "continue") {
                            skipCell[r][c] = true
                            rowHasSpanLock[r] = true
                        }
                        colIdx += cell.gridSpan
                    }
                    if (colIdx > maxCols) maxCols = colIdx
                }

                val paginatedRows = mutableListOf<A4Paginator.TableRow>()
                for (r in 0 until rowCount) {
                    val row = tableRows[r]
                    val trClass = if (r == 0) " class=\"header-row\"" else ""
                    val cellTag = if (r == 0) "th" else "td"
                    var rowPlainLen = 0
                    var rowImageCount = 0
                    var rowLineBreaks = 0
                    val rowHtml = buildString {
                        append("<tr$trClass>")
                        for (c in row.indices) {
                            if (skipCell[r][c]) continue
                            val cell = row[c]
                            val attrs = buildString {
                                if (cell.gridSpan > 1) append(" colspan=\"${cell.gridSpan}\"")
                                if (rowSpans[r][c] > 1) append(" rowspan=\"${rowSpans[r][c]}\"")
                                val safeFill = cell.fillHex?.takeIf { !it.equals("#FFFFFF", true) && !useDarkPaper }
                                if (safeFill != null) append(" style=\"background:$safeFill\"")
                            }
                            val inner = cell.html.ifBlank { "&nbsp;" }
                            append("<$cellTag$attrs>$inner</$cellTag>")
                            rowPlainLen += cell.plainTextLength
                            rowImageCount += cell.imageCount
                            if (cell.lineBreaks > rowLineBreaks) rowLineBreaks = cell.lineBreaks
                        }
                        append("</tr>")
                    }
                    paginatedRows.add(
                        A4Paginator.TableRow(
                            html = rowHtml,
                            plainTextLength = rowPlainLen,
                            isHeader = r == 0,
                            imageCount = rowImageCount,
                            lineBreaks = rowLineBreaks,
                            hasRowSpanLock = rowHasSpanLock[r]
                        )
                    )
                }
                blocks.add(A4Paginator.Block.Table(rows = paginatedRows, maxCols = maxCols))
                tableRows.clear()
            }

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = parser.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (tag) {
                            "body" -> inBody = true
                            "tbl" -> if (inBody && !inTbl) {
                                inTbl = true
                                tableRows.clear()
                            }
                            "tr" -> if (inTbl) {
                                inTr = true
                                currentRow = mutableListOf()
                            }
                            "tc" -> if (inTr) {
                                inTc = true
                                cellHtml.setLength(0)
                                cellPlainLen = 0
                                cellLineBreaks = 0
                                cellImageCount = 0
                                cellGridSpan = 1
                                cellVMerge = null
                                cellFillHex = null
                            }
                            "tcPr" -> if (inTc) inTcPr = true
                            "shd" -> if (inTcPr) {
                                cellFillHex = sanitizeHexColor(parser.attrCompat("fill"))
                            }
                            "gridSpan" -> if (inTcPr) {
                                cellGridSpan = parser.attrCompat("val")?.toIntOrNull()?.coerceIn(1, 50) ?: 1
                            }
                            "vMerge" -> if (inTcPr) {
                                val v = parser.attrCompat("val")
                                cellVMerge = if (v.equals("restart", true)) "restart" else "continue"
                            }
                            "p" -> if (inBody) {
                                inP = true
                                pHtml.setLength(0)
                                pPlainText.setLength(0)
                                pLineBreaks = 0
                                pImageCount = 0
                                pMaxFontPt = 11f
                                pStyle = null
                                pAlign = null
                                pIsList = false
                                pListNumId = null
                                pListLevel = 0
                            }
                            "pPr" -> if (inP) inPPr = true
                            "pStyle" -> if (inPPr) {
                                pStyle = parser.attrCompat("val")
                            }
                            "jc" -> if (inPPr) {
                                pAlign = when (parser.attrCompat("val")?.lowercase(Locale.ROOT)) {
                                    "center" -> "center"
                                    "right", "end" -> "right"
                                    "both", "distribute" -> "justify"
                                    else -> null
                                }
                            }
                            "numPr" -> if (inPPr) {
                                inNumPr = true
                                pIsList = true
                            }
                            "numId" -> if (inNumPr) {
                                val id = parser.attrCompat("val")
                                if (!id.isNullOrBlank() && id != "0") {
                                    pListNumId = id
                                } else {
                                    pIsList = false
                                }
                            }
                            "ilvl" -> if (inNumPr) {
                                pListLevel = parser.attrCompat("val")?.toIntOrNull() ?: 0
                            }
                            "r" -> if (inP) {
                                inR = true
                                runStyle.reset()
                            }
                            "rPr" -> if (inR) inRPr = true
                            "b" -> if (inRPr) {
                                val v = parser.attrCompat("val")
                                runStyle.bold = v == null || (!v.equals("false", true) && v != "0")
                            }
                            "i" -> if (inRPr) {
                                val v = parser.attrCompat("val")
                                runStyle.italic = v == null || (!v.equals("false", true) && v != "0")
                            }
                            "u" -> if (inRPr) {
                                val v = parser.attrCompat("val")
                                runStyle.underline = v == null || !v.equals("none", true)
                            }
                            "strike" -> if (inRPr) {
                                val v = parser.attrCompat("val")
                                runStyle.strike = v == null || (!v.equals("false", true) && v != "0")
                            }
                            "color" -> if (inRPr) {
                                runStyle.colorHex = sanitizeHexColor(parser.attrCompat("val"))
                            }
                            "sz" -> if (inRPr) {
                                val halfPts = parser.attrCompat("val")?.toFloatOrNull()
                                if (halfPts != null && halfPts > 0f) {
                                    runStyle.fontSizePt = halfPts / 2f
                                }
                            }
                            "t" -> if (inR) inT = true
                            "tab" -> if (inR) {
                                runText.append("&emsp;")
                                pPlainText.append("    ")
                            }
                            "br" -> if (inR) {
                                val type = parser.attrCompat("type")
                                if (type.equals("page", true) && !inTc) {
                                    pendingPageBreak = true
                                } else {
                                    runText.append("<br/>")
                                    pLineBreaks++
                                }
                            }
                            "lastRenderedPageBreak" -> if (inP && !inTc) {
                                pendingPageBreak = true
                            }
                            "blip" -> if (inP) {
                                flushRun()
                                val embedId = parser.getAttributeValue(null, "r:embed")
                                    ?: parser.attrCompat("embed")
                                    ?: parser.getAttributeValue(null, "r:link")
                                    ?: parser.attrCompat("link")
                                val dataUri = resolveImage(embedId)
                                if (dataUri != null) {
                                    pHtml.append("<img src=\"").append(dataUri).append("\" alt=\"Image\" />")
                                    pImageCount++
                                }
                            }
                        }
                    }

                    XmlPullParser.TEXT -> {
                        if (inT) {
                            val txt = parser.text.orEmpty()
                            if (txt.isNotEmpty()) {
                                runText.append(txt.escapeHtml())
                                pPlainText.append(txt)
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> {
                        when (tag) {
                            "t" -> inT = false
                            "rPr" -> inRPr = false
                            "r" -> if (inR) {
                                flushRun()
                                inR = false
                            }
                            "numPr" -> inNumPr = false
                            "pPr" -> inPPr = false
                            "p" -> if (inP) {
                                flushParagraph()
                                inP = false
                            }
                            "tcPr" -> inTcPr = false
                            "tc" -> if (inTc) {
                                currentRow?.add(
                                    CellData(
                                        html = cellHtml.toString(),
                                        gridSpan = cellGridSpan,
                                        vMerge = cellVMerge,
                                        fillHex = cellFillHex,
                                        plainTextLength = cellPlainLen,
                                        lineBreaks = cellLineBreaks,
                                        imageCount = cellImageCount
                                    )
                                )
                                cellHtml.setLength(0)
                                cellPlainLen = 0
                                cellLineBreaks = 0
                                cellImageCount = 0
                                inTc = false
                            }
                            "tr" -> if (inTr) {
                                currentRow?.let { if (it.isNotEmpty()) tableRows.add(it) }
                                currentRow = null
                                inTr = false
                            }
                            "tbl" -> if (inTbl) {
                                flushTable()
                                inTbl = false
                            }
                            "body" -> inBody = false
                        }
                    }
                }
                event = parser.next()
            }

            if (inTbl) flushTable()

            if (blocks.isEmpty()) {
                blocks.add(A4Paginator.Block.Paragraph("<p>(This Word document is empty.)</p>", "(This Word document is empty.)"))
            }

            val wrappedPages = A4Paginator.paginate(blocks)
            val total = wrappedPages.size
            val bodyHtml = wrappedPages.joinToString("\n")

            return ParsedDocument.RichHtmlDocument(
                html = buildBaseDocumentHtml(
                    bodyHtml = bodyHtml,
                    isDark = isDark,
                    useDarkPaper = useDarkPaper
                ),
                totalPages = total
            )
        }
    }

    private fun findCellAtColumn(row: List<CellData>, targetCol: Int): Int? {
        var col = 0
        for (i in row.indices) {
            val span = row[i].gridSpan
            if (targetCol in col until (col + span)) return i
            col += span
        }
        return null
    }

    private fun parseOrderedNumberingIds(zip: ZipFile): Set<String> {
        val bytes = readEntryBytes(zip, "word/numbering.xml") ?: return emptySet()
        val abstractOrdered = HashSet<String>()
        val orderedNumIds = HashSet<String>()
        try {
            val p = newParser(bytes)
            var event = p.eventType
            var currentAbstractId: String? = null
            var currentNumId: String? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "abstractNum" -> currentAbstractId = p.attrCompat("abstractNumId")
                        "numFmt" -> {
                            val fmt = p.attrCompat("val")?.lowercase(Locale.ROOT)
                            if (currentAbstractId != null && fmt != null && fmt != "bullet" && fmt != "none") {
                                abstractOrdered.add(currentAbstractId)
                            }
                        }
                        "num" -> currentNumId = p.attrCompat("numId")
                        "abstractNumId" -> {
                            val ref = p.attrCompat("val")
                            if (currentNumId != null && ref != null && ref in abstractOrdered) {
                                orderedNumIds.add(currentNumId)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (tag) {
                        "abstractNum" -> currentAbstractId = null
                        "num" -> currentNumId = null
                    }
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Optional numbering hints
        }
        return orderedNumIds
    }

    private fun parseHeadingStyles(zip: ZipFile): Map<String, Int> {
        val bytes = readEntryBytes(zip, "word/styles.xml") ?: return emptyMap()
        val map = HashMap<String, Int>()
        try {
            val p = newParser(bytes)
            var event = p.eventType
            var currentStyleId: String? = null
            var currentOutline: Int? = null
            var currentName: String? = null
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "style" -> {
                            currentStyleId = p.attrCompat("styleId")
                            currentOutline = null
                            currentName = null
                        }
                        "name" -> if (currentStyleId != null) {
                            currentName = p.attrCompat("val")
                        }
                        "outlineLvl" -> if (currentStyleId != null) {
                            currentOutline = p.attrCompat("val")?.toIntOrNull()?.let { (it + 1).coerceIn(1, 6) }
                        }
                    }
                    XmlPullParser.END_TAG -> if (tag == "style" && currentStyleId != null) {
                        val level = currentOutline ?: headingFromName(currentName)
                        if (level in 1..6) map[currentStyleId] = level
                        currentStyleId = null
                    }
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Optional style hints
        }
        return map
    }

    private fun resolveHeadingLevel(pStyle: String?, styleLevels: Map<String, Int>): Int {
        if (pStyle.isNullOrBlank()) return 0
        styleLevels[pStyle]?.let { return it }
        return headingFromName(pStyle)
    }

    private fun headingFromName(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val s = raw.trim().lowercase(Locale.ROOT)
        return when {
            s == "title" -> 1
            s == "subtitle" -> 2
            s.startsWith("heading") -> s.removePrefix("heading").trim().toIntOrNull()?.coerceIn(1, 6) ?: 2
            s.length == 2 && s[0] == 'h' && s[1] in '1'..'6' -> s[1] - '0'
            else -> 0
        }
    }

    /**
     * Streaming text-only preview for oversized DOCX files that would exceed WebView RAM limits.
     * Parses `word/document.xml` directly from the ZipInputStream and caps at ~150 KB of text.
     */
    fun parseLightPreview(
        file: File,
        previewNotice: String = "Large Word document — showing fast text preview for smooth performance."
    ): ParsedDocument.TextPagesDocument {
        val pages = mutableListOf<String>()
        val pageBuf = StringBuilder()
        val maxTotalChars = 150_000
        var totalChars = 0

        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml")
                ?: return ParsedDocument.TextPagesDocument(
                    pages = listOf("This Word document does not contain readable text."),
                    previewNotice = previewNotice
                )
            zip.getInputStream(entry).use { input ->
                val parser = android.util.Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(input, "UTF-8")
                var event = parser.eventType
                var inP = false
                var inT = false
                val pBuf = StringBuilder()

                while (event != XmlPullParser.END_DOCUMENT && totalChars < maxTotalChars) {
                    val tag = parser.localNameCompat()
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "p" -> {
                                inP = true
                                pBuf.setLength(0)
                            }
                            "t" -> if (inP) inT = true
                            "tab" -> if (inP) pBuf.append("    ")
                            "br" -> if (inP) pBuf.append('\n')
                        }
                        XmlPullParser.TEXT -> if (inT) {
                            pBuf.append(parser.text.orEmpty())
                        }
                        XmlPullParser.END_TAG -> when (tag) {
                            "t" -> inT = false
                            "p" -> if (inP) {
                                inP = false
                                val line = pBuf.toString().trim()
                                if (line.isNotEmpty()) {
                                    if (pageBuf.length + line.length + 2 > 1800 && pageBuf.isNotEmpty()) {
                                        pages.add(pageBuf.toString().trimEnd())
                                        pageBuf.setLength(0)
                                    }
                                    pageBuf.append(line).append("\n\n")
                                    totalChars += line.length
                                }
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
        if (pageBuf.isNotEmpty()) {
            pages.add(pageBuf.toString().trimEnd())
        }
        if (totalChars >= maxTotalChars) {
            pages.add("… Preview trimmed after 150,000 characters to keep memory low.")
        }
        return ParsedDocument.TextPagesDocument(
            pages = pages.ifEmpty { listOf("(No readable text in this Word file.)") },
            previewNotice = previewNotice
        )
    }
}
