package com.example.data.reader

import kotlin.math.ceil
import kotlin.math.max

/**
 * Shared A4 automatic pagination engine for reflowable offline documents (DOCX, ODT, RTF).
 *
 * Splits blocks across uniform fixed-height ISO 216 A4 pages (595.28 x 841.89 pt):
 * - Printable width ≈ 514 pt (with ~40.5 pt left/right margins)
 * - Body height budget = 660 pt (leaves ~100 pt safety margin inside the fixed CSS A4 body box
 *   for Android font metrics, Gujarati/Devanagari matras, and margins)
 * - Keeps headings attached to following content (prevents orphan headings)
 * - Reopens <ol start="N"> / <ul> seamlessly across page breaks
 * - Splits tall tables row-by-row and repeats the header row on continuation pages
 */
internal object A4Paginator {

    const val PRINTABLE_WIDTH_PT = 514f
    const val PAGE_HEIGHT_BUDGET_PT = 660f
    private const val MIN_HEADING_SPACE_PT = 88f
    private const val INDIC_LINE_HEIGHT_MULT = 1.32f
    private const val IMAGE_EST_HEIGHT_PT = 210f

    sealed interface Block {
        data class Heading(
            val html: String,
            val level: Int,
            val plainText: String,
            val fontSizePt: Float
        ) : Block

        data class Paragraph(
            val html: String,
            val plainText: String,
            val fontSizePt: Float = 11f,
            val lineBreaks: Int = 0,
            val imageCount: Int = 0
        ) : Block

        data class ListItem(
            val listTag: String, // "ul" or "ol"
            val html: String,
            val plainText: String,
            val fontSizePt: Float = 11f,
            val lineBreaks: Int = 0,
            val imageCount: Int = 0
        ) : Block

        data class Table(
            val rows: List<TableRow>,
            val maxCols: Int
        ) : Block

        data object PageBreak : Block
    }

    data class TableRow(
        val html: String,
        val plainTextLength: Int,
        val isHeader: Boolean,
        val imageCount: Int = 0,
        val lineBreaks: Int = 0,
        val hasRowSpanLock: Boolean = false
    )

    fun paginate(blocks: List<Block>, pageClass: String = "doc-page word-page"): List<String> {
        val pages = mutableListOf<String>()
        val pageBuf = StringBuilder()
        var usedPt = 0f
        var openListTag: String? = null
        var olCounter = 1

        fun closeListIfOpen() {
            if (openListTag != null) {
                pageBuf.append("</").append(openListTag).append('>')
                openListTag = null
            }
        }

        fun flushPage(force: Boolean = false) {
            closeListIfOpen()
            if (pageBuf.isNotEmpty() || force) {
                pages.add(pageBuf.toString())
                pageBuf.setLength(0)
                usedPt = 0f
            }
        }

        fun ensureListOpen(tag: String, resetCounter: Boolean) {
            if (openListTag == tag) return
            closeListIfOpen()
            if (tag == "ol") {
                if (resetCounter) olCounter = 1
                if (olCounter > 1) {
                    pageBuf.append("<ol start=\"").append(olCounter).append("\">")
                } else {
                    pageBuf.append("<ol>")
                }
            } else {
                pageBuf.append("<ul>")
            }
            openListTag = tag
        }

        var prevWasListTag: String? = null

        for (block in blocks) {
            when (block) {
                Block.PageBreak -> {
                    if (pageBuf.isNotEmpty()) {
                        flushPage()
                    }
                    prevWasListTag = null
                }

                is Block.Heading -> {
                    val estPt = estimateTextBlockPt(
                        plainText = block.plainText,
                        fontSizePt = block.fontSizePt,
                        lineBreaks = 0,
                        imageCount = 0,
                        marginTopBottomPt = 14f,
                        lineHeightFactor = 1.28f
                    )
                    // Prevent orphan heading at bottom of page
                    val needed = max(estPt, MIN_HEADING_SPACE_PT)
                    if (usedPt > 0f && usedPt + needed > PAGE_HEIGHT_BUDGET_PT) {
                        flushPage()
                    }
                    closeListIfOpen()
                    pageBuf.append(block.html)
                    usedPt += estPt
                    prevWasListTag = null
                }

                is Block.Paragraph -> {
                    val estPt = estimateTextBlockPt(
                        plainText = block.plainText,
                        fontSizePt = block.fontSizePt,
                        lineBreaks = block.lineBreaks,
                        imageCount = block.imageCount,
                        marginTopBottomPt = 7f,
                        lineHeightFactor = 1.42f
                    )
                    if (usedPt > 0f && usedPt + estPt > PAGE_HEIGHT_BUDGET_PT) {
                        flushPage()
                    }
                    closeListIfOpen()
                    pageBuf.append(block.html)
                    usedPt += estPt
                    prevWasListTag = null
                }

                is Block.ListItem -> {
                    val estPt = estimateTextBlockPt(
                        plainText = block.plainText,
                        fontSizePt = block.fontSizePt,
                        lineBreaks = block.lineBreaks,
                        imageCount = block.imageCount,
                        marginTopBottomPt = 4f,
                        lineHeightFactor = 1.40f,
                        availableWidthPt = PRINTABLE_WIDTH_PT - 24f
                    )
                    val isNewList = prevWasListTag != block.listTag
                    if (usedPt > 0f && usedPt + estPt > PAGE_HEIGHT_BUDGET_PT) {
                        flushPage()
                        ensureListOpen(block.listTag, resetCounter = isNewList)
                    } else {
                        ensureListOpen(block.listTag, resetCounter = isNewList)
                    }
                    pageBuf.append(block.html)
                    if (block.listTag == "ol") olCounter++
                    usedPt += estPt
                    prevWasListTag = block.listTag
                }

                is Block.Table -> {
                    if (block.rows.isEmpty()) continue
                    closeListIfOpen()
                    prevWasListTag = null

                    val headerRow = block.rows.firstOrNull()?.takeIf { it.isHeader }
                    val headerEstPt = headerRow?.let { estimateTableRowPt(it, block.maxCols) } ?: 0f

                    // If table has any rowspan lock (e.g., vMerge spanning rows), keep it together
                    // on the next page if it fits cleanly inside a single page.
                    val hasAnyRowSpan = block.rows.any { it.hasRowSpanLock }
                    val totalEstPt = block.rows.sumOf { estimateTableRowPt(it, block.maxCols).toDouble() }.toFloat() + 12f
                    if (hasAnyRowSpan && totalEstPt <= PAGE_HEIGHT_BUDGET_PT) {
                        if (usedPt > 0f && usedPt + totalEstPt > PAGE_HEIGHT_BUDGET_PT) {
                            flushPage()
                        }
                        pageBuf.append("<div class=\"table-wrap\"><table>")
                        block.rows.forEach { pageBuf.append(it.html) }
                        pageBuf.append("</table></div>")
                        usedPt += totalEstPt
                        continue
                    }

                    var tableOpen = false
                    var rowsOnCurrentSlice = 0

                    fun openTableSlice(repeatHeader: Boolean) {
                        if (!tableOpen) {
                            pageBuf.append("<div class=\"table-wrap\"><table>")
                            tableOpen = true
                            usedPt += 8f
                            rowsOnCurrentSlice = 0
                            if (repeatHeader && headerRow != null) {
                                pageBuf.append(headerRow.html)
                                usedPt += headerEstPt
                            }
                        }
                    }

                    fun closeTableSlice() {
                        if (tableOpen) {
                            pageBuf.append("</table></div>")
                            tableOpen = false
                            usedPt += 6f
                        }
                    }

                    for (idx in block.rows.indices) {
                        val row = block.rows[idx]
                        val rowEstPt = estimateTableRowPt(row, block.maxCols)

                        // Do not start a table on a page where header + first data row won't fit
                        if (!tableOpen && usedPt > 0f) {
                            val minStartPt = if (idx == 0 && block.rows.size > 1) {
                                rowEstPt + estimateTableRowPt(block.rows[1], block.maxCols) + 14f
                            } else {
                                rowEstPt + 14f
                            }
                            if (usedPt + minStartPt > PAGE_HEIGHT_BUDGET_PT) {
                                flushPage()
                            }
                        }

                        // If row won't fit in the current page, split the table cleanly and repeat header
                        if (tableOpen && rowsOnCurrentSlice > 0 && usedPt + rowEstPt > PAGE_HEIGHT_BUDGET_PT) {
                            closeTableSlice()
                            flushPage()
                            openTableSlice(repeatHeader = !row.isHeader)
                        } else if (!tableOpen) {
                            openTableSlice(repeatHeader = idx > 0 && !row.isHeader)
                        }

                        pageBuf.append(row.html)
                        usedPt += rowEstPt
                        rowsOnCurrentSlice++
                    }
                    closeTableSlice()
                }
            }
        }

        flushPage()

        if (pages.isEmpty()) {
            pages.add("<p>(Empty document)</p>")
        }
        return pages.mapIndexed { idx, inner ->
            wrapA4Page(inner, pageNumber = idx + 1, totalPages = pages.size, pageClass = pageClass)
        }
    }

    fun wrapA4Page(
        innerHtml: String,
        pageNumber: Int,
        totalPages: Int,
        pageClass: String = "doc-page word-page"
    ): String = buildString {
        append("<div class=\"").append(pageClass).append("\">")
        append("<div class=\"doc-page-body\">")
        append(innerHtml)
        append("</div>")
        append("<div class=\"page-meta\">Page ").append(pageNumber).append(" of ").append(totalPages).append("</div>")
        append("</div>")
    }

    private fun estimateTextBlockPt(
        plainText: String,
        fontSizePt: Float,
        lineBreaks: Int,
        imageCount: Int,
        marginTopBottomPt: Float,
        lineHeightFactor: Float,
        availableWidthPt: Float = PRINTABLE_WIDTH_PT
    ): Float {
        val clampedSize = fontSizePt.coerceIn(7.5f, 36f)
        val hasIndic = plainText.any { it in '\u0900'..'\u0D7F' }
        val avgCharWidthPt = clampedSize * (if (hasIndic) 0.62f else 0.50f)
        val charsPerLine = max(12f, availableWidthPt / avgCharWidthPt)

        val textLines = if (plainText.isBlank()) {
            0
        } else {
            val segments = plainText.split('\n')
            segments.sumOf { seg ->
                if (seg.isEmpty()) 1 else ceil(seg.length / charsPerLine).toInt().coerceAtLeast(1)
            }
        }
        val totalLines = textLines + lineBreaks
        val linePt = clampedSize * lineHeightFactor * (if (hasIndic) INDIC_LINE_HEIGHT_MULT else 1.0f)
        val imagePt = if (imageCount > 0) (imageCount * IMAGE_EST_HEIGHT_PT).coerceAtMost(420f) else 0f
        return (totalLines * linePt) + imagePt + marginTopBottomPt
    }

    private fun estimateTableRowPt(row: TableRow, maxCols: Int): Float {
        val cols = maxCols.coerceIn(1, 12)
        val totalCharsPerLine = max(18f, PRINTABLE_WIDTH_PT / 5.4f)
        val effectiveCharsPerLine = max(12f, totalCharsPerLine * (1f / cols.coerceAtMost(6).toFloat()) * 1.9f)
        val approxLines = if (row.plainTextLength == 0) {
            1
        } else {
            ceil(row.plainTextLength / effectiveCharsPerLine).toInt().coerceIn(1, 18)
        }
        val totalLines = (approxLines + row.lineBreaks).coerceAtLeast(1)
        val imagePt = if (row.imageCount > 0) (row.imageCount * 110f).coerceAtMost(240f) else 0f
        return (totalLines * 13.5f) + 10f + imagePt
    }
}
