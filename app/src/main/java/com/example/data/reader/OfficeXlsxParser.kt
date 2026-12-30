package com.example.data.reader

import com.example.data.reader.ZipXmlUtils.attrCompat
import com.example.data.reader.ZipXmlUtils.localNameCompat
import com.example.data.reader.ZipXmlUtils.newParser
import com.example.data.reader.ZipXmlUtils.parseRelationships
import com.example.data.reader.ZipXmlUtils.readEntryBytes
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipFile
import kotlin.math.abs
import kotlin.math.floor

/**
 * Pure-Kotlin XLSX parser backed by java.util.zip.ZipFile and android.util.Xml.newPullParser.
 * - Sheet names and order from xl/workbook.xml and its rels
 * - Shared strings from xl/sharedStrings.xml and inline strings
 * - Places each cell by its exact column reference (e.g. C5 -> col 2)
 * - Shows saved formula results, booleans, and Excel dates (checked via xl/styles.xml)
 * - Loads 500 rows at a time for smooth Compose scrolling and low memory usage
 */
object OfficeXlsxParser {

    const val ROWS_PER_PAGE = 500
    private const val MAX_COLUMNS = 100

    data class WorkbookIndex(
        val sheets: List<XlsxSheetInfo>,
        val isDate1904: Boolean
    )

    private data class StylesInfo(
        val cellXfDateFlags: List<Boolean>
    )

    fun parseInitial(
        file: File,
        maxTotalRows: Int = Int.MAX_VALUE,
        ownsTempFile: Boolean = true,
        previewNotice: String? = null
    ): ParsedDocument.SpreadsheetDocument {
        ZipFile(file).use { zip ->
            val index = readWorkbookIndex(zip)
            val sheets = index.sheets.ifEmpty {
                listOf(XlsxSheetInfo(0, "Sheet1", "xl/worksheets/sheet1.xml"))
            }
            val sharedStrings = readSharedStrings(zip)
            val styles = readStyles(zip)
            val limit = minOf(ROWS_PER_PAGE, maxTotalRows.coerceAtLeast(1))
            val rawFirst = readSheetChunk(
                zip = zip,
                sheet = sheets.first(),
                sharedStrings = sharedStrings,
                styles = styles,
                isDate1904 = index.isDate1904,
                startRowOffset = 0,
                rowLimit = limit
            )
            val firstSheet = if (rawFirst.nextRowOffset >= maxTotalRows) {
                rawFirst.copy(hasMore = false)
            } else {
                rawFirst
            }
            return ParsedDocument.SpreadsheetDocument(
                localFilePath = file.absolutePath,
                sheets = sheets,
                initialSheetData = firstSheet,
                isDate1904 = index.isDate1904,
                ownsTempFile = ownsTempFile,
                previewNotice = previewNotice,
                maxTotalRows = maxTotalRows
            )
        }
    }

    fun parseLightPreview(
        file: File,
        maxTotalRows: Int = 1_000,
        ownsTempFile: Boolean = true,
        previewNotice: String = "Large workbook — showing light native preview (first $maxTotalRows rows per sheet)."
    ): ParsedDocument.SpreadsheetDocument = parseInitial(
        file = file,
        maxTotalRows = maxTotalRows,
        ownsTempFile = ownsTempFile,
        previewNotice = previewNotice
    )

    fun loadSheetChunk(
        file: File,
        sheet: XlsxSheetInfo,
        isDate1904: Boolean,
        startRowOffset: Int,
        rowLimit: Int = ROWS_PER_PAGE,
        maxTotalRows: Int = Int.MAX_VALUE
    ): SheetPageData {
        if (startRowOffset >= maxTotalRows) {
            return SheetPageData(
                sheetIndex = sheet.index,
                sheetName = sheet.name,
                headerRow = emptyList(),
                rows = emptyList(),
                maxColumns = 0,
                nextRowOffset = startRowOffset,
                hasMore = false
            )
        }
        val remainingAllowed = (maxTotalRows - startRowOffset).coerceAtLeast(1)
        val effectiveLimit = minOf(rowLimit, remainingAllowed)
        ZipFile(file).use { zip ->
            val sharedStrings = readSharedStrings(zip)
            val styles = readStyles(zip)
            val chunk = readSheetChunk(
                zip = zip,
                sheet = sheet,
                sharedStrings = sharedStrings,
                styles = styles,
                isDate1904 = isDate1904,
                startRowOffset = startRowOffset,
                rowLimit = effectiveLimit
            )
            return if (chunk.nextRowOffset >= maxTotalRows) {
                chunk.copy(hasMore = false)
            } else {
                chunk
            }
        }
    }

    private fun readWorkbookIndex(zip: ZipFile): WorkbookIndex {
        val bytes = readEntryBytes(zip, "xl/workbook.xml")
            ?: return WorkbookIndex(emptyList(), false)
        val rels = parseRelationships(zip, "xl/_rels/workbook.xml.rels", "xl/")
        val sheets = mutableListOf<XlsxSheetInfo>()
        var isDate1904 = false

        try {
            val p = newParser(bytes)
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (p.localNameCompat()) {
                        "workbookPr" -> {
                            val d = p.attrCompat("date1904")
                            isDate1904 = d == "1" || d.equals("true", true)
                        }
                        "sheet" -> {
                            val name = p.attrCompat("name") ?: "Sheet ${sheets.size + 1}"
                            val rId = p.getAttributeValue(null, "r:id") ?: p.attrCompat("id")
                            val target = rId?.let { rels[it] }
                                ?: "xl/worksheets/sheet${sheets.size + 1}.xml"
                            sheets.add(XlsxSheetInfo(sheets.size, name, target))
                        }
                    }
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Fallback empty -> caller tries sheet1.xml
        }
        return WorkbookIndex(sheets, isDate1904)
    }

    private fun readSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val list = ArrayList<String>(256)
        val maxStrings = 120_000
        try {
            zip.getInputStream(entry).use { input ->
                val p = android.util.Xml.newPullParser()
                p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                p.setInput(input, "UTF-8")
                var event = p.eventType
                var inSi = false
                var inT = false
                var inRPh = false
                val buf = StringBuilder()
                while (event != XmlPullParser.END_DOCUMENT && list.size < maxStrings) {
                    val tag = p.localNameCompat()
                    when (event) {
                        XmlPullParser.START_TAG -> when (tag) {
                            "si" -> {
                                inSi = true
                                buf.setLength(0)
                            }
                            "rPh" -> inRPh = true
                            "t" -> if (inSi && !inRPh) inT = true
                        }
                        XmlPullParser.TEXT -> if (inT) {
                            buf.append(p.text.orEmpty())
                        }
                        XmlPullParser.END_TAG -> when (tag) {
                            "t" -> inT = false
                            "rPh" -> inRPh = false
                            "si" -> {
                                list.add(buf.toString())
                                inSi = false
                            }
                        }
                    }
                    event = p.next()
                }
            }
        } catch (_: Throwable) {
            // Return what we parsed so far safely
        }
        return list
    }

    private fun readStyles(zip: ZipFile): StylesInfo {
        val bytes = readEntryBytes(zip, "xl/styles.xml") ?: return StylesInfo(emptyList())
        val customFormats = HashMap<Int, String>()
        val cellXfDateFlags = mutableListOf<Boolean>()
        try {
            val p = newParser(bytes)
            var event = p.eventType
            var inCellXfs = false
            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "numFmt" -> {
                            val id = p.attrCompat("numFmtId")?.toIntOrNull()
                            val code = p.attrCompat("formatCode")
                            if (id != null && code != null) {
                                customFormats[id] = code
                            }
                        }
                        "cellXfs" -> inCellXfs = true
                        "xf" -> if (inCellXfs) {
                            val fmtId = p.attrCompat("numFmtId")?.toIntOrNull() ?: 0
                            cellXfDateFlags.add(isDateFormat(fmtId, customFormats[fmtId]))
                        }
                    }
                    XmlPullParser.END_TAG -> if (tag == "cellXfs") inCellXfs = false
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Safe fallback: treat cells as plain numbers
        }
        return StylesInfo(cellXfDateFlags)
    }

    private fun isDateFormat(numFmtId: Int, formatCode: String?): Boolean {
        if (numFmtId in 14..22 || numFmtId in 27..36 || numFmtId in 45..47 || numFmtId in 50..58) {
            return true
        }
        if (formatCode.isNullOrBlank()) return false
        // Strip quoted literals and bracketed conditions/colors like [Red] or [$USD]
        val stripped = formatCode
            .replace(Regex("\"[^\"]*\""), "")
            .replace(Regex("\\[[^\\]]*\\]"), "")
            .replace(Regex("\\\\."), "")
            .lowercase(Locale.ROOT)
        return stripped.any { it == 'y' || it == 'd' || it == 'h' || it == 's' } ||
            (stripped.contains('m') && !stripped.contains('0') && !stripped.contains('#'))
    }

    private fun readSheetChunk(
        zip: ZipFile,
        sheet: XlsxSheetInfo,
        sharedStrings: List<String>,
        styles: StylesInfo,
        isDate1904: Boolean,
        startRowOffset: Int,
        rowLimit: Int
    ): SheetPageData {
        val normalized = sheet.targetPath.replace('\\', '/').trimStart('/')
        val entry = zip.getEntry(normalized) ?: zip.getEntry(sheet.targetPath)
            ?: return SheetPageData(
                sheetIndex = sheet.index,
                sheetName = sheet.name,
                headerRow = emptyList(),
                rows = emptyList(),
                maxColumns = 0,
                nextRowOffset = startRowOffset,
                hasMore = false
            )

        val rowsOut = mutableListOf<List<String>>()
        var maxCols = 0
        var nonEmptyRowIndex = 0
        var hasMore = false
        var endRowOffset = startRowOffset

        zip.getInputStream(entry).use { input ->
            val p = android.util.Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(input, "UTF-8")
            var event = p.eventType
            var inRow = false
            var inCell = false
            var inV = false
            var inIs = false
            var inT = false
            var cellType: String? = null
            var cellStyleIdx = -1
            var cellColIdx = -1
            var nextAutoCol = 0
            val valueBuf = StringBuilder()
            val currentCells = HashMap<Int, String>()
            var currentRowMaxCol = -1

            while (event != XmlPullParser.END_DOCUMENT) {
                val tag = p.localNameCompat()
                when (event) {
                    XmlPullParser.START_TAG -> when (tag) {
                        "row" -> {
                            inRow = true
                            currentCells.clear()
                            currentRowMaxCol = -1
                            nextAutoCol = 0
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            cellType = p.attrCompat("t")
                            cellStyleIdx = p.attrCompat("s")?.toIntOrNull() ?: -1
                            val ref = p.attrCompat("r")
                            cellColIdx = if (!ref.isNullOrBlank()) {
                                parseColumnIndex(ref).coerceIn(0, MAX_COLUMNS - 1)
                            } else {
                                nextAutoCol.coerceIn(0, MAX_COLUMNS - 1)
                            }
                            nextAutoCol = cellColIdx + 1
                            valueBuf.setLength(0)
                        }
                        "v" -> if (inCell) inV = true
                        "is" -> if (inCell) inIs = true
                        "t" -> if (inCell && inIs) inT = true
                    }

                    XmlPullParser.TEXT -> {
                        if (inV || inT) {
                            valueBuf.append(p.text.orEmpty())
                        }
                    }

                    XmlPullParser.END_TAG -> when (tag) {
                        "v" -> inV = false
                        "t" -> inT = false
                        "is" -> inIs = false
                        "c" -> if (inCell) {
                            val raw = valueBuf.toString()
                            val formatted = formatCellValue(
                                raw = raw,
                                cellType = cellType,
                                styleIdx = cellStyleIdx,
                                sharedStrings = sharedStrings,
                                styles = styles,
                                isDate1904 = isDate1904
                            )
                            if (formatted.isNotEmpty()) {
                                currentCells[cellColIdx] = formatted
                                if (cellColIdx > currentRowMaxCol) currentRowMaxCol = cellColIdx
                            }
                            inCell = false
                        }
                        "row" -> if (inRow) {
                            inRow = false
                            if (currentCells.isNotEmpty()) {
                                val rowIdx = nonEmptyRowIndex++
                                if (rowIdx >= startRowOffset) {
                                    if (rowsOut.size >= rowLimit) {
                                        hasMore = true
                                        break
                                    }
                                    val colCount = (currentRowMaxCol + 1).coerceAtLeast(1)
                                    if (colCount > maxCols) maxCols = colCount
                                    val list = MutableList(colCount) { "" }
                                    currentCells.forEach { (col, text) ->
                                        if (col in 0 until colCount) list[col] = text
                                    }
                                    rowsOut.add(list)
                                    endRowOffset = rowIdx + 1
                                }
                            }
                        }
                    }
                }
                if (hasMore) break
                event = p.next()
            }
        }

        val normalizedRows = rowsOut.map { row ->
            if (row.size >= maxCols) row else row + List(maxCols - row.size) { "" }
        }
        val isFirstPage = startRowOffset == 0
        val header = if (isFirstPage && normalizedRows.isNotEmpty()) {
            normalizedRows.first()
        } else {
            emptyList()
        }
        val bodyRows = if (isFirstPage && normalizedRows.isNotEmpty()) {
            normalizedRows.drop(1)
        } else {
            normalizedRows
        }

        return SheetPageData(
            sheetIndex = sheet.index,
            sheetName = sheet.name,
            headerRow = header,
            rows = bodyRows,
            maxColumns = maxCols,
            nextRowOffset = endRowOffset,
            hasMore = hasMore
        )
    }

    internal fun parseColumnIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun formatCellValue(
        raw: String,
        cellType: String?,
        styleIdx: Int,
        sharedStrings: List<String>,
        styles: StylesInfo,
        isDate1904: Boolean
    ): String {
        if (raw.isEmpty()) return ""
        return when (cellType) {
            "s" -> {
                val idx = raw.trim().toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
            }
            "inlineStr", "str" -> raw
            "b" -> if (raw.trim() == "1" || raw.equals("true", true)) "TRUE" else "FALSE"
            "e" -> raw
            else -> {
                val num = raw.trim().toDoubleOrNull() ?: return raw
                val isDate = styleIdx in styles.cellXfDateFlags.indices && styles.cellXfDateFlags[styleIdx]
                if (isDate && num >= 0.0 && num < 2_958_466.0) {
                    formatExcelSerialDate(num, isDate1904)
                } else {
                    formatNumber(num)
                }
            }
        }
    }

    private fun formatNumber(num: Double): String {
        return if (abs(num - floor(num)) < 1e-10 && abs(num) < 1e15) {
            num.toLong().toString()
        } else {
            DecimalFormat("0.######").format(num)
        }
    }

    private fun formatExcelSerialDate(serial: Double, isDate1904: Boolean): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        if (isDate1904) {
            cal.set(1904, Calendar.JANUARY, 1, 0, 0, 0)
            cal.add(Calendar.DAY_OF_YEAR, floor(serial).toInt())
        } else {
            val wholeDays = floor(serial).toInt()
            // Excel 1900 date system includes the historical Lotus 1-2-3 Feb 29, 1900 bug
            cal.set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
            cal.add(Calendar.DAY_OF_YEAR, wholeDays)
        }
        val fraction = serial - floor(serial)
        val hasTime = fraction > 1e-5
        if (hasTime) {
            val totalSeconds = Math.round(fraction * 86_400.0).toInt()
            cal.add(Calendar.SECOND, totalSeconds)
        }
        val pattern = if (hasTime) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd"
        return SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(cal.time)
    }

    fun columnLabel(colIndex: Int): String {
        var n = colIndex + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }
}
