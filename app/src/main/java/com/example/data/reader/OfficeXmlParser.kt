package com.example.data.reader

import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.min

/**
 * Pure-Kotlin OOXML parsers for DOCX, XLSX, and PPTX preserving headings,
 * formatting (bold/italic/underline/strike/color/alignment), lists, real tables,
 * embedded images (base64 inlined), multiple sheets, and slide layouts.
 */
object OfficeXmlParser {

    private const val MAX_ENTRY_BYTES = 10 * 1024 * 1024
    private const val MAX_MEDIA_BYTES = 4 * 1024 * 1024
    private const val MAX_TOTAL_MEDIA_BYTES = 14 * 1024 * 1024
    private const val MAX_SHEET_ROWS = 400
    private const val MAX_SHEET_COLS = 40

    fun readZipEntries(bytes: ByteArray, keepMedia: Boolean = true): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var totalMedia = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !name.contains("..")) {
                    val isXml = name.endsWith(".xml", ignoreCase = true) || name.endsWith(".rels", ignoreCase = true)
                    val isMedia = keepMedia && isSupportedImageEntry(name)
                    if (isXml) {
                        val content = readBounded(zis, MAX_ENTRY_BYTES)
                        if (content != null) map[name] = content
                    } else if (isMedia && totalMedia < MAX_TOTAL_MEDIA_BYTES) {
                        val content = readBounded(zis, min(MAX_MEDIA_BYTES, MAX_TOTAL_MEDIA_BYTES - totalMedia))
                        if (content != null) {
                            map[name] = content
                            totalMedia += content.size
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val n = zis.read(buffer)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun isSupportedImageEntry(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")
    }

    fun imageDataUri(name: String, bytes: ByteArray): String {
        val mime = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "svg" -> "image/svg+xml"
            else -> "application/octet-stream"
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:$mime;base64,$b64"
    }

    fun parseRelationships(relsBytes: ByteArray?, baseDir: String): Map<String, String> {
        if (relsBytes == null) return emptyMap()
        val result = HashMap<String, String>()
        runCatching {
            val p = newParser(relsBytes)
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && p.localNameCompat() == "Relationship") {
                    val id = p.getAttributeValue(null, "Id")
                    val target = p.getAttributeValue(null, "Target")
                    val mode = p.getAttributeValue(null, "TargetMode")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank() && !mode.equals("External", true)) {
                        result[id] = resolvePath(baseDir, target)
                    }
                }
                event = p.next()
            }
        }
        return result
    }

    private fun resolvePath(baseDir: String, target: String): String {
        val clean = target.replace('\\', '/')
        val combined = if (clean.startsWith("/")) clean.removePrefix("/") else "$baseDir$clean"
        val parts = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(part)
            }
        }
        return parts.joinToString("/")
    }

    // =========================================================================================
    // DOCX PARSER
    // =========================================================================================

    fun parseDocx(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val entries = readZipEntries(bytes)
        val docXml = entries["word/document.xml"]
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml(
                    "<div class=\"doc-page\"><p>This Word document does not contain a readable document body.</p></div>",
                    isDark
                ),
                totalPages = 1
            )

        val rels = parseRelationships(entries["word/_rels/document.xml.rels"], "word/")
        val pages = mutableListOf<String>()
        val currentPageHtml = StringBuilder()

        fun flushPage() {
            if (currentPageHtml.isNotBlank()) {
                pages.add(currentPageHtml.toString())
                currentPageHtml.setLength(0)
            }
        }

        val p = newParser(docXml)
        var event = p.eventType

        var inBody = false
        var inTable = false
        var inRow = false
        var inCell = false
        var inParagraph = false
        var inRun = false
        var inListItem = false
        var inList = false

        var paragraphStyle = ""
        var paragraphAlign = ""
        var paragraphText = StringBuilder()
        var runText = StringBuilder()
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runStrike = false
        var runColor: String? = null
        var runSizeHalfPts: Int? = null
        var cellGridSpan = 1
        var tableFirstRow = true
        var rowIndex = 0
        var pageBreakPending = false
        val tableBuf = StringBuilder()

        fun targetBuf(): StringBuilder = if (inTable) tableBuf else currentPageHtml

        fun flushRun() {
            if (runText.isEmpty()) return
            var html = runText.toString().escapeHtml()
            val styles = mutableListOf<String>()
            if (!runColor.isNullOrBlank() && runColor != "auto" && runColor!!.matches(Regex("[0-9A-Fa-f]{6}"))) {
                if (!isDark || !isVeryDarkHex(runColor!!)) {
                    styles.add("color:#$runColor")
                }
            }
            if (runSizeHalfPts != null && runSizeHalfPts!! in 14..96) {
                val pt = (runSizeHalfPts!! / 2f).coerceIn(10f, 30f)
                styles.add("font-size:${pt}px")
            }
            if (runBold) html = "<strong>$html</strong>"
            if (runItalic) html = "<em>$html</em>"
            if (runUnderline) html = "<u>$html</u>"
            if (runStrike) html = "<s>$html</s>"
            if (styles.isNotEmpty()) {
                html = "<span style=\"${styles.joinToString(";")}\">$html</span>"
            }
            paragraphText.append(html)
            runText.setLength(0)
        }

        fun closeListIfNeeded() {
            if (inList) {
                targetBuf().append("</ul>")
                inList = false
            }
        }

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = p.localNameCompat()
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "body" -> inBody = true
                        "tbl" -> if (inBody && !inTable) {
                            closeListIfNeeded()
                            inTable = true
                            tableFirstRow = true
                            rowIndex = 0
                            tableBuf.setLength(0)
                            tableBuf.append("<div class=\"table-wrap\"><table>")
                        }
                        "tr" -> if (inTable) {
                            inRow = true
                            tableBuf.append(if (rowIndex == 0 && tableFirstRow) "<tr class=\"header-row\">" else "<tr>")
                        }
                        "tc" -> if (inRow) {
                            inCell = true
                            cellGridSpan = 1
                        }
                        "gridSpan" -> if (inCell) {
                            val spanVal = p.attr("val")?.toIntOrNull() ?: 1
                            cellGridSpan = spanVal.coerceIn(1, 20)
                        }
                        "p" -> if (inBody) {
                            if (inCell && paragraphText.isEmpty()) {
                                val spanAttr = if (cellGridSpan > 1) " colspan=\"$cellGridSpan\"" else ""
                                tableBuf.append("<td$spanAttr>")
                            }
                            inParagraph = true
                            paragraphStyle = ""
                            paragraphAlign = ""
                            paragraphText.setLength(0)
                            inListItem = false
                        }
                        "pStyle" -> if (inParagraph) {
                            paragraphStyle = p.attr("val").orEmpty()
                        }
                        "jc" -> if (inParagraph && !inRun) {
                            paragraphAlign = p.attr("val").orEmpty()
                        }
                        "numPr" -> if (inParagraph) {
                            inListItem = true
                        }
                        "r" -> if (inParagraph) {
                            inRun = true
                            runBold = false
                            runItalic = false
                            runUnderline = false
                            runStrike = false
                            runColor = null
                            runSizeHalfPts = null
                            runText.setLength(0)
                        }
                        "b" -> if (inRun) {
                            val v = p.attr("val")
                            runBold = v == null || (v != "0" && !v.equals("false", true))
                        }
                        "i" -> if (inRun) {
                            val v = p.attr("val")
                            runItalic = v == null || (v != "0" && !v.equals("false", true))
                        }
                        "u" -> if (inRun) {
                            val v = p.attr("val")
                            runUnderline = v == null || !v.equals("none", true)
                        }
                        "strike" -> if (inRun) {
                            val v = p.attr("val")
                            runStrike = v == null || (v != "0" && !v.equals("false", true))
                        }
                        "color" -> if (inRun) {
                            runColor = p.attr("val")
                        }
                        "sz" -> if (inRun) {
                            runSizeHalfPts = p.attr("val")?.toIntOrNull()
                        }
                        "tab" -> if (inRun) runText.append("    ")
                        "br" -> if (inRun) {
                            if (p.attr("type").equals("page", true)) {
                                flushRun()
                                pageBreakPending = true
                            } else {
                                flushRun()
                                paragraphText.append("<br/>")
                            }
                        }
                        "lastRenderedPageBreak" -> if (inBody && !inTable) {
                            flushRun()
                            pageBreakPending = true
                        }
                        "blip" -> if (inBody) {
                            val embedId = p.attr("embed") ?: p.attr("link")
                            val target = embedId?.let { rels[it] }
                            val imgBytes = target?.let { entries[it] }
                            if (target != null && imgBytes != null) {
                                flushRun()
                                val uri = imageDataUri(target, imgBytes)
                                paragraphText.append("<img src=\"$uri\" alt=\"Embedded image\" />")
                            }
                        }
                        "t" -> if (inRun) {
                            // Read text content safely
                            val next = p.next()
                            if (next == XmlPullParser.TEXT) {
                                runText.append(p.text.orEmpty())
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "r" -> if (inRun) {
                            flushRun()
                            inRun = false
                        }
                        "p" -> if (inParagraph) {
                            flushRun()
                            val content = paragraphText.toString()
                            if (inCell) {
                                if (content.isNotBlank()) tableBuf.append(content).append("<br/>")
                            } else if (content.isNotBlank()) {
                                val styleAttr = when (paragraphAlign.lowercase(Locale.ROOT)) {
                                    "center" -> " style=\"text-align:center\""
                                    "right", "end" -> " style=\"text-align:right\""
                                    "both", "justify" -> " style=\"text-align:justify\""
                                    else -> ""
                                }
                                val headingLevel = when {
                                    paragraphStyle.equals("Title", true) -> 1
                                    paragraphStyle.equals("Subtitle", true) -> 2
                                    paragraphStyle.startsWith("Heading", true) ->
                                        paragraphStyle.removePrefix("Heading").toIntOrNull()?.coerceIn(1, 6) ?: 2
                                    else -> 0
                                }
                                if (headingLevel > 0) {
                                    closeListIfNeeded()
                                    currentPageHtml.append("<h$headingLevel$styleAttr>$content</h$headingLevel>")
                                } else if (inListItem) {
                                    if (!inList) {
                                        currentPageHtml.append("<ul>")
                                        inList = true
                                    }
                                    currentPageHtml.append("<li$styleAttr>$content</li>")
                                } else {
                                    closeListIfNeeded()
                                    currentPageHtml.append("<p$styleAttr>$content</p>")
                                }
                            }
                            inParagraph = false
                            if (pageBreakPending && !inTable) {
                                closeListIfNeeded()
                                flushPage()
                                pageBreakPending = false
                            }
                        }
                        "tc" -> if (inCell) {
                            if (tableBuf.endsWith("<br/>")) {
                                tableBuf.setLength(tableBuf.length - 5)
                            }
                            tableBuf.append("</td>")
                            inCell = false
                        }
                        "tr" -> if (inRow) {
                            tableBuf.append("</tr>")
                            inRow = false
                            rowIndex++
                            tableFirstRow = false
                        }
                        "tbl" -> if (inTable) {
                            tableBuf.append("</table></div>")
                            currentPageHtml.append(tableBuf)
                            tableBuf.setLength(0)
                            inTable = false
                        }
                        "body" -> {
                            closeListIfNeeded()
                            flushPage()
                            inBody = false
                        }
                    }
                }
            }
            event = p.next()
        }
        closeListIfNeeded()
        flushPage()

        if (pages.isEmpty()) {
            pages.add("<p>(This Word document has no readable text content.)</p>")
        }

        val total = pages.size
        val wrapped = pages.mapIndexed { idx, html ->
            val meta = if (total > 1) "<div class=\"page-meta\">Page ${idx + 1} of $total</div>" else ""
            "<div class=\"doc-page\">$meta$html</div>"
        }.joinToString("\n")

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(wrapped, isDark),
            totalPages = total
        )
    }

    // =========================================================================================
    // XLSX PARSER
    // =========================================================================================

    private data class SheetRef(val name: String, val targetPath: String)

    fun parseXlsx(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val entries = readZipEntries(bytes, keepMedia = false)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val workbookRels = parseRelationships(entries["xl/_rels/workbook.xml.rels"], "xl/")
        val sheetRefs = parseWorkbookSheets(entries["xl/workbook.xml"], workbookRels, entries)

        if (sheetRefs.isEmpty()) {
            return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>No worksheets found in this workbook.</p></div>", isDark, isWideTable = true),
                totalPages = 1,
                isWideTable = true
            )
        }

        val body = StringBuilder()
        sheetRefs.forEachIndexed { idx, sheet ->
            val sheetBytes = entries[sheet.targetPath]
            if (sheetBytes != null) {
                val (rows, truncated) = parseWorksheetRows(sheetBytes, sharedStrings)
                body.append("<div class=\"doc-page\">")
                body.append("<div class=\"sheet-title\"><span>${sheet.name.escapeHtml()}</span><span>Sheet ${idx + 1} of ${sheetRefs.size}</span></div>")
                if (rows.isEmpty()) {
                    body.append("<p>(Empty worksheet)</p>")
                } else {
                    body.append(renderGridTableHtml(rows, truncated))
                }
                body.append("</div>")
            }
        }

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(body.toString(), isDark, isWideTable = true),
            totalPages = sheetRefs.size,
            isWideTable = true
        )
    }

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val list = mutableListOf<String>()
        runCatching {
            val p = newParser(bytes)
            var event = p.eventType
            var inSi = false
            var inT = false
            var inRPh = false
            val sb = StringBuilder()
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "si" -> { inSi = true; sb.setLength(0) }
                        "rPh" -> inRPh = true
                        "t" -> if (inSi && !inRPh) inT = true
                    }
                    XmlPullParser.TEXT -> if (inT) sb.append(p.text.orEmpty())
                    XmlPullParser.END_TAG -> when (tag) {
                        "t" -> inT = false
                        "rPh" -> inRPh = false
                        "si" -> {
                            list.add(sb.toString())
                            inSi = false
                        }
                    }
                }
                event = p.next()
            }
        }
        return list
    }

    private fun parseWorkbookSheets(
        workbookBytes: ByteArray?,
        rels: Map<String, String>,
        entries: Map<String, ByteArray>
    ): List<SheetRef> {
        val sheets = mutableListOf<SheetRef>()
        if (workbookBytes != null) {
            runCatching {
                val p = newParser(workbookBytes)
                var event = p.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && p.localNameCompat() == "sheet") {
                        val name = p.attr("name") ?: "Sheet ${sheets.size + 1}"
                        val rId = p.attr("id")
                        val path = rId?.let { rels[it] }
                        if (path != null && entries.containsKey(path)) {
                            sheets.add(SheetRef(name, path))
                        }
                    }
                    event = p.next()
                }
            }
        }
        if (sheets.isEmpty()) {
            // Fallback scan for any worksheet XML
            entries.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path ->
                    sheets.add(SheetRef("Sheet ${idx + 1}", path))
                }
        }
        return sheets
    }

    private fun parseWorksheetRows(
        sheetBytes: ByteArray,
        sharedStrings: List<String>
    ): Pair<List<List<String>>, Boolean> {
        val rowsMap = LinkedHashMap<Int, MutableMap<Int, String>>()
        var maxCol = 0
        var truncated = false

        runCatching {
            val p = newParser(sheetBytes)
            var event = p.eventType
            var currentRowIdx = 0
            var currentColIdx = 0
            var cellType = ""
            var inV = false
            var inIs = false
            var inT = false
            val valBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "row" -> {
                            val rAttr = p.attr("r")?.toIntOrNull()
                            currentRowIdx = if (rAttr != null) rAttr - 1 else rowsMap.size
                            if (rowsMap.size >= MAX_SHEET_ROWS) {
                                truncated = true
                            }
                            currentColIdx = 0
                        }
                        "c" -> {
                            val ref = p.attr("r")
                            currentColIdx = if (!ref.isNullOrBlank()) colRefToIndex(ref) else currentColIdx
                            cellType = p.attr("t").orEmpty()
                            valBuf.setLength(0)
                        }
                        "v" -> inV = true
                        "is" -> inIs = true
                        "t" -> if (inIs) inT = true
                    }
                    XmlPullParser.TEXT -> if (inV || inT) {
                        valBuf.append(p.text.orEmpty())
                    }
                    XmlPullParser.END_TAG -> when (tag) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "is" -> inIs = false
                        "c" -> {
                            if (rowsMap.size < MAX_SHEET_ROWS && currentColIdx < MAX_SHEET_COLS) {
                                val raw = valBuf.toString()
                                val display = when (cellType) {
                                    "s" -> sharedStrings.getOrNull(raw.toIntOrNull() ?: -1) ?: raw
                                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                                    else -> formatSpreadsheetNumber(raw)
                                }
                                if (display.isNotEmpty()) {
                                    val rowMap = rowsMap.getOrPut(currentRowIdx) { HashMap() }
                                    rowMap[currentColIdx] = display
                                    if (currentColIdx > maxCol) maxCol = currentColIdx
                                }
                            } else if (currentColIdx >= MAX_SHEET_COLS) {
                                truncated = true
                            }
                            currentColIdx++
                        }
                    }
                }
                event = p.next()
            }
        }

        if (rowsMap.isEmpty()) return emptyList<List<String>>() to truncated
        val colCount = (maxCol + 1).coerceIn(1, MAX_SHEET_COLS)
        val sortedRows = rowsMap.toSortedMap().values.map { rowMap ->
            (0 until colCount).map { col -> rowMap[col].orEmpty() }
        }
        return sortedRows to truncated
    }

    fun renderGridTableHtml(rows: List<List<String>>, truncated: Boolean = false): String {
        val colCount = rows.maxOfOrNull { it.size } ?: 0
        if (colCount == 0) return "<p>(Empty)</p>"
        val sb = StringBuilder()
        if (truncated) {
            sb.append("<div class=\"notice\">Showing first $MAX_SHEET_ROWS rows × $MAX_SHEET_COLS columns for smooth viewing.</div>")
        }
        sb.append("<div class=\"table-wrap\"><table><thead><tr><th class=\"col-idx\">#</th>")
        for (c in 0 until colCount) {
            sb.append("<th class=\"col-idx\">${indexToColLabel(c)}</th>")
        }
        sb.append("</tr></thead><tbody>")
        rows.forEachIndexed { rIdx, row ->
            val isHeader = rIdx == 0 && row.count { it.isNotBlank() } >= 2 && row.none { isNumericText(it) }
            sb.append(if (isHeader) "<tr class=\"header-row\">" else "<tr>")
            sb.append("<td class=\"col-idx\">${rIdx + 1}</td>")
            for (c in 0 until colCount) {
                val cell = row.getOrNull(c).orEmpty()
                val cls = if (!isHeader && isNumericText(cell)) " class=\"num\"" else ""
                sb.append("<td$cls>${cell.escapeHtml()}</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table></div>")
        return sb.toString()
    }

    private fun colRefToIndex(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') idx = idx * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') idx = idx * 26 + (ch - 'a' + 1)
            else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun indexToColLabel(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun formatSpreadsheetNumber(raw: String): String {
        val d = raw.toDoubleOrNull() ?: return raw
        return if (d == d.toLong().toDouble() && kotlin.math.abs(d) < 1e12) {
            d.toLong().toString()
        } else {
            raw
        }
    }

    private fun isNumericText(s: String): Boolean {
        val cleaned = s.trim().replace(",", "").replace("₹", "").replace("$", "").replace("%", "")
        return cleaned.isNotEmpty() && cleaned.toDoubleOrNull() != null
    }

    // =========================================================================================
    // PPTX PARSER
    // =========================================================================================

    fun parsePptx(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val entries = readZipEntries(bytes)
        val presRels = parseRelationships(entries["ppt/_rels/presentation.xml.rels"], "ppt/")
        val slideOrder = mutableListOf<String>()
        var isFourByThree = false

        entries["ppt/presentation.xml"]?.let { presBytes ->
            runCatching {
                val p = newParser(presBytes)
                var event = p.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG) {
                        when (p.localNameCompat()) {
                            "sldId" -> {
                                val rId = p.attr("id")
                                val path = rId?.let { presRels[it] }
                                if (path != null && entries.containsKey(path)) {
                                    slideOrder.add(path)
                                }
                            }
                            "sldSz" -> {
                                val cx = p.attr("cx")?.toLongOrNull() ?: 0L
                                val cy = p.attr("cy")?.toLongOrNull() ?: 0L
                                if (cx > 0 && cy > 0 && cx.toDouble() / cy.toDouble() < 1.5) {
                                    isFourByThree = true
                                }
                            }
                        }
                    }
                    event = p.next()
                }
            }
        }

        if (slideOrder.isEmpty()) {
            slideOrder.addAll(
                entries.keys
                    .filter { Regex("^ppt/slides/slide\\d+\\.xml$").matches(it) }
                    .sortedBy { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            )
        }

        if (slideOrder.isEmpty()) {
            return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>No slides found in this presentation.</p></div>", isDark, isSlideLayout = true),
                totalPages = 1,
                isFixedSlideLayout = true
            )
        }

        val body = StringBuilder()
        val aspectClass = if (isFourByThree) " aspect-4-3" else ""

        slideOrder.forEachIndexed { idx, slidePath ->
            val slideBytes = entries[slidePath] ?: return@forEachIndexed
            val slideFileName = slidePath.substringAfterLast('/')
            val relsPath = "ppt/slides/_rels/$slideFileName.rels"
            val slideRels = parseRelationships(entries[relsPath], "ppt/slides/")

            val slideHtml = parseSinglePptxSlide(slideBytes, slideRels, entries)
            val notesPath = slideRels.values.firstOrNull { it.contains("notesSlides/") }
            val notesText = notesPath?.let { entries[it] }?.let { extractPlainDrawingText(it) }

            body.append("<div class=\"doc-page slide-page$aspectClass\">")
            body.append("<div class=\"slide-badge\"><span>Slide ${idx + 1}</span><span>${idx + 1} / ${slideOrder.size}</span></div>")
            body.append(slideHtml)
            if (!notesText.isNullOrBlank()) {
                body.append("<div class=\"slide-notes\"><strong>Notes:</strong> ${notesText.escapeHtml()}</div>")
            }
            body.append("</div>")
        }

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(body.toString(), isDark, isSlideLayout = true),
            totalPages = slideOrder.size,
            isFixedSlideLayout = true
        )
    }

    private fun parseSinglePptxSlide(
        slideBytes: ByteArray,
        rels: Map<String, String>,
        entries: Map<String, ByteArray>
    ): String {
        val sb = StringBuilder()
        var firstBlock = true

        runCatching {
            val p = newParser(slideBytes)
            var event = p.eventType
            var inParagraph = false
            var inTable = false
            var inRow = false
            var inCell = false
            var inText = false
            val pBuf = StringBuilder()

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "tbl" -> {
                            inTable = true
                            sb.append("<div class=\"table-wrap\"><table>")
                        }
                        "tr" -> if (inTable) {
                            inRow = true
                            sb.append("<tr>")
                        }
                        "tc" -> if (inRow) {
                            inCell = true
                            sb.append("<td>")
                        }
                        "p" -> {
                            inParagraph = true
                            pBuf.setLength(0)
                        }
                        "t" -> if (inParagraph) inText = true
                        "br" -> if (inParagraph) pBuf.append("<br/>")
                        "blip" -> {
                            val embedId = p.attr("embed") ?: p.attr("link")
                            val target = embedId?.let { rels[it] }
                            val imgBytes = target?.let { entries[it] }
                            if (target != null && imgBytes != null) {
                                sb.append("<img src=\"${imageDataUri(target, imgBytes)}\" alt=\"Slide image\" />")
                            }
                        }
                    }
                    XmlPullParser.TEXT -> if (inText) pBuf.append(p.text.orEmpty().escapeHtml())
                    XmlPullParser.END_TAG -> when (tag) {
                        "t" -> inText = false
                        "p" -> if (inParagraph) {
                            val line = pBuf.toString().trim()
                            if (line.isNotEmpty()) {
                                if (inCell) {
                                    sb.append(line).append(" ")
                                } else if (firstBlock) {
                                    sb.append("<div class=\"slide-title\">$line</div>")
                                    firstBlock = false
                                } else {
                                    sb.append("<p>$line</p>")
                                }
                            }
                            inParagraph = false
                        }
                        "tc" -> if (inCell) {
                            sb.append("</td>")
                            inCell = false
                        }
                        "tr" -> if (inRow) {
                            sb.append("</tr>")
                            inRow = false
                        }
                        "tbl" -> if (inTable) {
                            sb.append("</table></div>")
                            inTable = false
                        }
                    }
                }
                event = p.next()
            }
        }

        return if (sb.isBlank()) "<p>(Visual slide)</p>" else sb.toString()
    }

    private fun extractPlainDrawingText(xmlBytes: ByteArray): String {
        val sb = StringBuilder()
        runCatching {
            val p = newParser(xmlBytes)
            var event = p.eventType
            var inT = false
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> if (p.localNameCompat() == "t") inT = true
                    XmlPullParser.TEXT -> if (inT) sb.append(p.text.orEmpty()).append(" ")
                    XmlPullParser.END_TAG -> if (p.localNameCompat() == "t") inT = false
                }
                event = p.next()
            }
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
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
            if (n == localName || n.endsWith(":$localName")) {
                return getAttributeValue(i)
            }
        }
        return null
    }

    private fun isVeryDarkHex(hex: String): Boolean {
        val r = hex.substring(0, 2).toIntOrNull(16) ?: return false
        val g = hex.substring(2, 4).toIntOrNull(16) ?: return false
        val b = hex.substring(4, 6).toIntOrNull(16) ?: return false
        val lum = (0.299 * r + 0.587 * g + 0.114 * b)
        return lum < 55.0
    }
}
