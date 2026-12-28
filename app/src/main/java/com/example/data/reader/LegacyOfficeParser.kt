package com.example.data.reader

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import kotlin.math.pow

/**
 * Pure-Kotlin parsers for legacy Microsoft binary Office formats (`.doc`, `.xls`, `.ppt`)
 * backed by [Ole2Reader]. Zero native C/C++ libraries.
 */
object LegacyOfficeParser {

    // =========================================================================================
    // LEGACY .DOC PARSER (Word 97-2003 FIB + Piece Table with safe text fallback)
    // =========================================================================================

    fun parseDoc(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val ole = Ole2Reader(bytes)
        if (!ole.isValid) {
            // Some files named .doc are actually RTF or plain text or DOCX
            if (bytes.size >= 5 && String(bytes, 0, 5, Charsets.ISO_8859_1).startsWith("{\\rtf")) {
                return OpenDocAndTextParser.parseRtf(bytes, isDark)
            }
            val text = OpenDocAndTextParser.decodeTextSmart(bytes)
            val body = "<div class=\"doc-page\"><p>${text.escapeHtml().replace("\n", "<br/>")}</p></div>"
            return ParsedDocument.RichHtmlDocument(buildBaseDocumentHtml(body, isDark), totalPages = 1)
        }

        val wordStream = ole.getStream("WordDocument")
        val text = if (wordStream != null) {
            val tableName = resolveWordTableStreamName(wordStream)
            val tableStream = ole.getStream(tableName)
            val pieceText = if (tableStream != null) {
                extractDocPieceTableText(wordStream, tableStream)
            } else null

            if (!pieceText.isNullOrBlank() && pieceText.length >= 10) {
                pieceText
            } else {
                extractReadableRunsFallback(wordStream)
            }
        } else {
            extractReadableRunsFallback(bytes)
        }

        val paragraphs = cleanLegacyText(text)
            .split(Regex("\\r\\n|\\r|\\n|\\u0007|\\u000C"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val pages = if (paragraphs.isEmpty()) {
            listOf("<p>This legacy .doc file opened, but no readable text stream was found.</p>")
        } else {
            val chunks = mutableListOf<String>()
            val cur = StringBuilder()
            var count = 0
            for (para in paragraphs) {
                cur.append("<p>${para.escapeHtml()}</p>")
                count += para.length
                if (count > 2000) {
                    chunks.add(cur.toString())
                    cur.setLength(0)
                    count = 0
                }
            }
            if (cur.isNotEmpty()) chunks.add(cur.toString())
            chunks
        }

        val body = pages.mapIndexed { idx, html ->
            val meta = if (pages.size > 1) "<div class=\"page-meta\">Page ${idx + 1} of ${pages.size}</div>" else ""
            "<div class=\"doc-page\">$meta$html</div>"
        }.joinToString("\n")

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(body, isDark),
            totalPages = pages.size
        )
    }

    private fun resolveWordTableStreamName(wordStream: ByteArray): String {
        if (wordStream.size < 12) return "1Table"
        val flags = ByteBuffer.wrap(wordStream).order(ByteOrder.LITTLE_ENDIAN).getShort(10).toInt() and 0xFFFF
        return if ((flags and 0x0200) != 0) "1Table" else "0Table"
    }

    private fun extractDocPieceTableText(wordStream: ByteArray, tableStream: ByteArray): String? {
        return runCatching {
            if (wordStream.size < 0x1AA) return null
            val wBuf = ByteBuffer.wrap(wordStream).order(ByteOrder.LITTLE_ENDIAN)
            val fcClx = wBuf.getInt(0x01A2)
            val lcbClx = wBuf.getInt(0x01A6)
            if (fcClx < 0 || lcbClx <= 0 || fcClx + lcbClx > tableStream.size) return null

            var pos = fcClx
            val end = fcClx + lcbClx
            while (pos < end) {
                val clxt = tableStream[pos].toInt() and 0xFF
                if (clxt == 1) {
                    // Prc skip
                    if (pos + 3 > end) return null
                    val cbGrpprl = ((tableStream[pos + 1].toInt() and 0xFF) or
                        ((tableStream[pos + 2].toInt() and 0xFF) shl 8))
                    pos += 3 + cbGrpprl
                } else if (clxt == 2) {
                    if (pos + 5 > end) return null
                    val tBuf = ByteBuffer.wrap(tableStream).order(ByteOrder.LITTLE_ENDIAN)
                    val lcb = tBuf.getInt(pos + 1)
                    val pcdStart = pos + 5
                    if (lcb <= 0 || pcdStart + lcb > tableStream.size) return null
                    val n = (lcb - 4) / 12
                    if (n <= 0 || n > 100_000) return null

                    val cps = IntArray(n + 1) { i -> tBuf.getInt(pcdStart + i * 4) }
                    val out = StringBuilder()
                    val cp1252 = Charset.forName("windows-1252")

                    for (i in 0 until n) {
                        val pcdOff = pcdStart + (n + 1) * 4 + i * 8
                        val fcRaw = tBuf.getInt(pcdOff + 2)
                        val isCompressed = (fcRaw and 0x40000000) != 0
                        val charCount = (cps[i + 1] - cps[i]).coerceAtLeast(0)
                        if (charCount == 0) continue

                        if (isCompressed) {
                            val byteStart = (fcRaw and 0x3FFFFFFF) / 2
                            val byteEnd = (byteStart + charCount).coerceAtMost(wordStream.size)
                            if (byteStart in 0 until byteEnd) {
                                out.append(String(wordStream, byteStart, byteEnd - byteStart, cp1252))
                            }
                        } else {
                            val byteStart = fcRaw
                            val byteLen = charCount * 2
                            val byteEnd = (byteStart + byteLen).coerceAtMost(wordStream.size)
                            if (byteStart in 0 until byteEnd) {
                                val alignedLen = (byteEnd - byteStart) - ((byteEnd - byteStart) % 2)
                                out.append(String(wordStream, byteStart, alignedLen, Charsets.UTF_16LE))
                            }
                        }
                    }
                    return out.toString()
                } else {
                    break
                }
            }
            null
        }.getOrNull()
    }

    // =========================================================================================
    // LEGACY .XLS PARSER (BIFF8 Workbook stream: BOUNDSHEET, SST, LABELSST, LABEL, NUMBER, RK)
    // =========================================================================================

    fun parseXls(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val ole = Ole2Reader(bytes)
        if (!ole.isValid) {
            return OpenDocAndTextParser.parseCsv(bytes, "Sheet.csv", isDark)
        }
        val wb = ole.getStream("Workbook") ?: ole.getStream("Book")
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>No readable Excel workbook stream found.</p></div>", isDark, isWideTable = true),
                totalPages = 1,
                isWideTable = true
            )

        val buf = ByteBuffer.wrap(wb).order(ByteOrder.LITTLE_ENDIAN)
        val sheetNames = mutableListOf<String>()
        val sst = mutableListOf<String>()
        val sheets = mutableListOf<MutableMap<Int, MutableMap<Int, String>>>()
        var currentSheetRows: MutableMap<Int, MutableMap<Int, String>>? = null
        var inWorkbookGlobals = true

        // Pass 1: gather SST (handle CONTINUE records) & BOUNDSHEET names
        val sstChunks = mutableListOf<ByteArray>()
        var collectingSst = false

        var pos = 0
        while (pos + 4 <= wb.size) {
            val recId = buf.getShort(pos).toInt() and 0xFFFF
            val recLen = buf.getShort(pos + 2).toInt() and 0xFFFF
            val dataStart = pos + 4
            if (dataStart + recLen > wb.size) break

            when (recId) {
                0x0085 -> { // BOUNDSHEET
                    if (recLen >= 8) {
                        val nameLen = wb[dataStart + 6].toInt() and 0xFF
                        val isUnicode = (wb[dataStart + 7].toInt() and 0x01) != 0
                        val strStart = dataStart + 8
                        val byteLen = if (isUnicode) nameLen * 2 else nameLen
                        if (strStart + byteLen <= wb.size) {
                            val name = if (isUnicode) {
                                String(wb, strStart, byteLen, Charsets.UTF_16LE)
                            } else {
                                String(wb, strStart, byteLen, Charsets.ISO_8859_1)
                            }
                            sheetNames.add(name)
                        }
                    }
                    collectingSst = false
                }
                0x00FC -> { // SST
                    sstChunks.add(wb.copyOfRange(dataStart, dataStart + recLen))
                    collectingSst = true
                }
                0x003C -> { // CONTINUE
                    if (collectingSst) {
                        sstChunks.add(wb.copyOfRange(dataStart, dataStart + recLen))
                    }
                }
                else -> collectingSst = false
            }
            pos = dataStart + recLen
        }

        if (sstChunks.isNotEmpty()) {
            sst.addAll(parseBiffSst(sstChunks))
        }

        // Pass 2: gather cell values per worksheet
        pos = 0
        while (pos + 4 <= wb.size) {
            val recId = buf.getShort(pos).toInt() and 0xFFFF
            val recLen = buf.getShort(pos + 2).toInt() and 0xFFFF
            val d = pos + 4
            if (d + recLen > wb.size) break

            when (recId) {
                0x0809 -> { // BOF
                    if (recLen >= 4) {
                        val bofType = buf.getShort(d + 2).toInt() and 0xFFFF
                        if (bofType == 0x0005) {
                            inWorkbookGlobals = true
                        } else if (bofType == 0x0010) {
                            inWorkbookGlobals = false
                            currentSheetRows = LinkedHashMap()
                            sheets.add(currentSheetRows)
                        }
                    }
                }
                0x00FD -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 10) { // LABELSST
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val c = buf.getShort(d + 2).toInt() and 0xFFFF
                    val idx = buf.getInt(d + 6)
                    val value = sst.getOrNull(idx).orEmpty()
                    putCell(currentSheetRows, r, c, value)
                }
                0x0204 -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 9) { // LABEL
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val c = buf.getShort(d + 2).toInt() and 0xFFFF
                    val slen = buf.getShort(d + 6).toInt() and 0xFFFF
                    val isUni = (wb[d + 8].toInt() and 0x01) != 0
                    val bytesLen = if (isUni) slen * 2 else slen
                    if (d + 9 + bytesLen <= wb.size) {
                        val v = if (isUni) String(wb, d + 9, bytesLen, Charsets.UTF_16LE)
                        else String(wb, d + 9, bytesLen, Charsets.ISO_8859_1)
                        putCell(currentSheetRows, r, c, v)
                    }
                }
                0x0203 -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 14) { // NUMBER
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val c = buf.getShort(d + 2).toInt() and 0xFFFF
                    val num = buf.getDouble(d + 6)
                    putCell(currentSheetRows, r, c, formatNumber(num))
                }
                0x027E -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 10) { // RK
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val c = buf.getShort(d + 2).toInt() and 0xFFFF
                    val num = decodeRk(buf.getInt(d + 6))
                    putCell(currentSheetRows, r, c, formatNumber(num))
                }
                0x00BD -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 6) { // MULRK
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val firstCol = buf.getShort(d + 2).toInt() and 0xFFFF
                    val lastCol = buf.getShort(d + recLen - 2).toInt() and 0xFFFF
                    val count = (lastCol - firstCol + 1).coerceIn(0, 64)
                    for (i in 0 until count) {
                        val off = d + 4 + i * 6
                        if (off + 6 <= d + recLen - 2) {
                            putCell(currentSheetRows, r, firstCol + i, formatNumber(decodeRk(buf.getInt(off + 2))))
                        }
                    }
                }
                0x0006 -> if (!inWorkbookGlobals && currentSheetRows != null && recLen >= 14) { // FORMULA cached value
                    val r = buf.getShort(d).toInt() and 0xFFFF
                    val c = buf.getShort(d + 2).toInt() and 0xFFFF
                    val marker = wb[d + 12].toInt() and 0xFF
                    if (marker != 0xFF || wb[d + 13].toInt() != 0xFF) {
                        val num = buf.getDouble(d + 6)
                        if (num.isFinite()) putCell(currentSheetRows, r, c, formatNumber(num))
                    }
                }
            }
            pos = d + recLen
        }

        if (sheets.isEmpty()) {
            return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>(No readable worksheets found in .xls file.)</p></div>", isDark, isWideTable = true),
                totalPages = 1,
                isWideTable = true
            )
        }

        val body = StringBuilder()
        sheets.forEachIndexed { idx, rowMap ->
            val name = sheetNames.getOrNull(idx) ?: "Sheet ${idx + 1}"
            val maxCol = (rowMap.values.flatMap { it.keys }.maxOrNull() ?: 0).coerceAtMost(39)
            val rows = rowMap.toSortedMap().values.take(350).map { cols ->
                (0..maxCol).map { c -> cols[c].orEmpty() }
            }
            body.append("<div class=\"doc-page\">")
            body.append("<div class=\"sheet-title\"><span>${name.escapeHtml()}</span><span>Sheet ${idx + 1} of ${sheets.size}</span></div>")
            if (rows.isEmpty()) body.append("<p>(Empty sheet)</p>")
            else body.append(OfficeXmlParser.renderGridTableHtml(rows))
            body.append("</div>")
        }

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(body.toString(), isDark, isWideTable = true),
            totalPages = sheets.size,
            isWideTable = true
        )
    }

    private fun parseBiffSst(chunks: List<ByteArray>): List<String> {
        val result = mutableListOf<String>()
        var chunkIdx = 0
        var off = 0

        fun ensureByte(): Boolean {
            while (chunkIdx < chunks.size && off >= chunks[chunkIdx].size) {
                chunkIdx++
                off = 0
            }
            return chunkIdx < chunks.size
        }

        fun readByte(): Int {
            if (!ensureByte()) return -1
            return chunks[chunkIdx][off++].toInt() and 0xFF
        }

        fun readU16(): Int {
            val b0 = readByte()
            val b1 = readByte()
            if (b0 < 0 || b1 < 0) return -1
            return b0 or (b1 shl 8)
        }

        fun readI32(): Int {
            val lo = readU16()
            val hi = readU16()
            if (lo < 0 || hi < 0) return 0
            return lo or (hi shl 16)
        }

        if (chunks.isEmpty() || chunks[0].size < 8) return emptyList()
        readI32() // total strings
        val uniqueCount = readI32().coerceIn(0, 50_000)

        for (i in 0 until uniqueCount) {
            val cch = readU16()
            val flags = readByte()
            if (cch < 0 || flags < 0) break
            var isUnicode = (flags and 0x01) != 0
            val hasExt = (flags and 0x04) != 0
            val hasRich = (flags and 0x08) != 0
            val rtRuns = if (hasRich) readU16().coerceAtLeast(0) else 0
            val extLen = if (hasExt) readI32().coerceAtLeast(0) else 0

            val sb = StringBuilder(cch.coerceAtMost(256))
            var rem = cch
            while (rem > 0) {
                if (!ensureByte()) break
                if (off == 0 && chunkIdx > 0 && rem < cch) {
                    // CONTINUE record restarts string with an option byte
                    val contFlags = readByte()
                    if (contFlags < 0) break
                    isUnicode = (contFlags and 0x01) != 0
                }
                if (isUnicode) {
                    val b0 = readByte()
                    val b1 = readByte()
                    if (b0 < 0 || b1 < 0) break
                    sb.append(((b1 shl 8) or b0).toChar())
                } else {
                    val b0 = readByte()
                    if (b0 < 0) break
                    sb.append(b0.toChar())
                }
                rem--
            }
            // Skip rich formatting runs & phonetic extension bytes
            var skip = rtRuns * 4 + extLen
            while (skip > 0 && ensureByte()) {
                val avail = chunks[chunkIdx].size - off
                val take = avail.coerceAtMost(skip)
                off += take
                skip -= take
            }
            result.add(sb.toString())
        }
        return result
    }

    private fun putCell(map: MutableMap<Int, MutableMap<Int, String>>, r: Int, c: Int, value: String) {
        if (r >= 350 || c >= 40 || value.isEmpty()) return
        map.getOrPut(r) { HashMap() }[c] = value
    }

    private fun decodeRk(rk: Int): Double {
        val div100 = (rk and 0x01) != 0
        val isInt = (rk and 0x02) != 0
        val v = if (isInt) {
            (rk shr 2).toDouble()
        } else {
            val bits = (rk and -4).toLong() shl 32
            java.lang.Double.longBitsToDouble(bits)
        }
        return if (div100) v / 100.0 else v
    }

    private fun formatNumber(d: Double): String {
        if (!d.isFinite()) return ""
        return if (d == d.toLong().toDouble() && kotlin.math.abs(d) < 1e12) {
            d.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.4f", d).trimEnd('0').trimEnd('.')
        }
    }

    // =========================================================================================
    // LEGACY .PPT PARSER (PowerPoint Document record stream)
    // =========================================================================================

    fun parsePpt(bytes: ByteArray, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        val ole = Ole2Reader(bytes)
        if (!ole.isValid) {
            return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>Unable to read legacy PowerPoint file.</p></div>", isDark, isSlideLayout = true),
                totalPages = 1,
                isFixedSlideLayout = true
            )
        }
        val pptStream = ole.getStream("PowerPoint Document")
            ?: return ParsedDocument.RichHtmlDocument(
                buildBaseDocumentHtml("<div class=\"doc-page\"><p>No PowerPoint Document stream found.</p></div>", isDark, isSlideLayout = true),
                totalPages = 1,
                isFixedSlideLayout = true
            )

        val slides = mutableListOf<MutableList<String>>()
        var currentSlide = mutableListOf<String>()
        val buf = ByteBuffer.wrap(pptStream).order(ByteOrder.LITTLE_ENDIAN)

        fun scanRecords(start: Int, end: Int, depth: Int) {
            if (depth > 8) return
            var pos = start
            while (pos + 8 <= end) {
                val verInst = buf.getShort(pos).toInt() and 0xFFFF
                val recType = buf.getShort(pos + 2).toInt() and 0xFFFF
                val recLen = buf.getInt(pos + 4).toLong() and 0xFFFFFFFFL
                val dStart = pos + 8
                val dEnd = (dStart + recLen).coerceAtMost(end.toLong()).toInt()
                val isContainer = (verInst and 0x000F) == 0x000F

                when (recType) {
                    0x03EE -> { // Slide container
                        if (currentSlide.isNotEmpty()) {
                            slides.add(currentSlide)
                            currentSlide = mutableListOf()
                        }
                        if (isContainer) scanRecords(dStart, dEnd, depth + 1)
                    }
                    0x0FA0 -> { // TextCharsAtom (UTF-16LE)
                        val len = (dEnd - dStart) - ((dEnd - dStart) % 2)
                        if (len > 0) {
                            val txt = String(pptStream, dStart, len, Charsets.UTF_16LE)
                            txt.split(Regex("[\\r\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
                                .forEach { currentSlide.add(it) }
                        }
                    }
                    0x0FA8 -> { // TextBytesAtom (Windows-1252)
                        val len = dEnd - dStart
                        if (len > 0) {
                            val txt = String(pptStream, dStart, len, Charset.forName("windows-1252"))
                            txt.split(Regex("[\\r\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
                                .forEach { currentSlide.add(it) }
                        }
                    }
                    else -> if (isContainer) {
                        scanRecords(dStart, dEnd, depth + 1)
                    }
                }
                if (dEnd <= pos) break
                pos = dEnd
            }
        }

        scanRecords(0, pptStream.size, 0)
        if (currentSlide.isNotEmpty()) slides.add(currentSlide)

        if (slides.isEmpty()) {
            slides.add(mutableListOf("This legacy .ppt file opened, though no text slides could be extracted."))
        }

        val body = slides.mapIndexed { idx, lines ->
            val title = lines.firstOrNull().orEmpty()
            val rest = if (lines.size > 1) lines.drop(1) else emptyList()
            val restHtml = rest.joinToString("") { "<p>${it.escapeHtml()}</p>" }
            "<div class=\"doc-page slide-page aspect-4-3\">" +
                "<div class=\"slide-badge\"><span>Slide ${idx + 1}</span><span>${idx + 1} / ${slides.size}</span></div>" +
                "<div class=\"slide-title\">${title.escapeHtml()}</div>$restHtml</div>"
        }.joinToString("\n")

        return ParsedDocument.RichHtmlDocument(
            html = buildBaseDocumentHtml(body, isDark, isSlideLayout = true),
            totalPages = slides.size,
            isFixedSlideLayout = true
        )
    }

    // =========================================================================================
    // SHARED TEXT CLEANUP HELPERS
    // =========================================================================================

    private fun extractReadableRunsFallback(bytes: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size && sb.length < 40_000) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() and 0xFF
            val ch = ((hi shl 8) or lo).toChar()
            if (isPrintableDocChar(ch)) {
                sb.append(ch)
                i += 2
            } else {
                if (lo in 32..126 || lo == 10 || lo == 13) {
                    sb.append(lo.toChar())
                }
                i++
            }
        }
        return sb.toString()
    }

    private fun cleanLegacyText(raw: String): String {
        return buildString(raw.length) {
            for (ch in raw) {
                when {
                    ch == '\r' || ch == '\n' || ch == '\t' || ch == '\u0007' || ch == '\u000C' -> append(ch)
                    ch.code in 0x00..0x1F -> Unit
                    ch == '\uFFFD' || ch == '\uFEFF' -> Unit
                    else -> append(ch)
                }
            }
        }
    }

    private fun isPrintableDocChar(ch: Char): Boolean {
        return ch in ' '..'~' ||
            ch == '\n' || ch == '\r' || ch == '\t' ||
            ch.code in 0x00A0..0x024F || // Latin extended
            ch.code in 0x0900..0x097F || // Devanagari (Hindi)
            ch.code in 0x0A80..0x0AFF    // Gujarati
    }
}
