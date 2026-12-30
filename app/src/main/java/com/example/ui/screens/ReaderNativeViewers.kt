package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.reader.OfficeXlsxParser
import com.example.data.reader.ParsedDocument
import com.example.data.reader.TextAndCsvLoader
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Native Compose XLSX viewer:
 * - Sheet tabs as Compose FilterChips (order from xl/workbook.xml)
 * - Sticky header row aligned with scrollable body rows
 * - Bidirectional scrolling (horizontal + vertical)
 * - Loads 500 rows at a time with "Load more"
 */
@Composable
fun SpreadsheetReaderView(
    doc: ParsedDocument.SpreadsheetDocument,
    pageBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    isDark: Boolean,
    onError: (String) -> Unit
) {
    val colors = JupitorxTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hScroll = rememberScrollState()

    var activeSheetIndex by remember(doc.localFilePath) { mutableIntStateOf(0) }
    var headerRow by remember(doc.localFilePath) { mutableStateOf(doc.initialSheetData.headerRow) }
    val bodyRows = remember(doc.localFilePath) {
        mutableStateListOf<List<String>>().apply { addAll(doc.initialSheetData.rows) }
    }
    var maxColumns by remember(doc.localFilePath) { mutableIntStateOf(doc.initialSheetData.maxColumns) }
    var nextRowOffset by remember(doc.localFilePath) { mutableIntStateOf(doc.initialSheetData.nextRowOffset) }
    var hasMore by remember(doc.localFilePath) { mutableStateOf(doc.initialSheetData.hasMore) }
    var isBusy by remember(doc.localFilePath) { mutableStateOf(false) }

    DisposableEffect(doc.localFilePath, doc.ownsTempFile) {
        onDispose {
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (doc.ownsTempFile && !isRotating) {
                runCatching {
                    val f = File(doc.localFilePath)
                    if (f.exists()) f.delete()
                }
            }
        }
    }

    val loadSheet: (Int, Boolean) -> Unit = { sheetIdx, append ->
        val sheet = doc.sheets.getOrNull(sheetIdx)
        if (sheet != null && !isBusy) {
            isBusy = true
            scope.launch {
                try {
                    val startOffset = if (append) nextRowOffset else 0
                    val chunk = withContext(Dispatchers.IO) {
                        OfficeXlsxParser.loadSheetChunk(
                            file = File(doc.localFilePath),
                            sheet = sheet,
                            isDate1904 = doc.isDate1904,
                            startRowOffset = startOffset,
                            rowLimit = OfficeXlsxParser.ROWS_PER_PAGE,
                            maxTotalRows = doc.maxTotalRows
                        )
                    }
                    if (!append) {
                        activeSheetIndex = sheetIdx
                        headerRow = chunk.headerRow
                        bodyRows.clear()
                        maxColumns = chunk.maxColumns
                    } else {
                        if (chunk.maxColumns > maxColumns) maxColumns = chunk.maxColumns
                    }
                    bodyRows.addAll(chunk.rows)
                    nextRowOffset = chunk.nextRowOffset
                    hasMore = chunk.hasMore
                } catch (ce: CancellationException) {
                    throw ce
                } catch (oom: OutOfMemoryError) {
                    onError("Out of memory while loading more rows from ${sheet.name}.")
                } catch (t: Throwable) {
                    onError(t.message ?: "Failed to read sheet ${sheet.name}.")
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0C1636).copy(alpha = 0.12f)
    val headerBg = if (isDark) Color(0xFF1B2447) else Color(0xFFEEF3FC)
    val stripeBg = if (isDark) Color.White.copy(alpha = 0.03f) else Color(0xFF0C1636).copy(alpha = 0.025f)
    val colCount = maxColumns.coerceAtLeast(1)
    val rowNumWidth = 46.dp
    val cellWidth = 132.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 68.dp)
            .navigationBarsPadding()
            .testTag("reader_spreadsheet_view")
    ) {
        doc.previewNotice?.let { notice ->
            Surface(
                color = colors.accent.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("spreadsheet_light_preview_notice")
            ) {
                Text(
                    text = notice,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = colors.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
        if (doc.sheets.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(doc.sheets, key = { idx, s -> "sheet_${idx}_${s.name}" }) { idx, sheet ->
                    FilterChip(
                        selected = idx == activeSheetIndex,
                        onClick = { if (idx != activeSheetIndex) loadSheet(idx, false) },
                        label = {
                            Text(
                                text = sheet.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = InterFontFamily,
                                fontWeight = if (idx == activeSheetIndex) FontWeight.SemiBold else FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accent.copy(alpha = 0.18f),
                            selectedLabelColor = colors.accent
                        ),
                        modifier = Modifier.testTag("sheet_tab_$idx")
                    )
                }
            }
        }

        if (headerRow.isEmpty() && bodyRows.isEmpty() && !isBusy) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "This sheet is empty.",
                    style = JupitorxTextStyles.FileDetail,
                    color = textSecondary
                )
            }
        } else {
            // Sticky Header Row (horizontally synchronized with body rows)
            Surface(
                color = headerBg,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                ) {
                    TableCell(
                        text = "#",
                        width = rowNumWidth,
                        isHeader = true,
                        textColor = textSecondary,
                        borderColor = borderColor
                    )
                    for (c in 0 until colCount) {
                        val headerLabel = headerRow.getOrNull(c).orEmpty()
                            .ifBlank { OfficeXlsxParser.columnLabel(c) }
                        TableCell(
                            text = headerLabel,
                            width = cellWidth,
                            isHeader = true,
                            textColor = textPrimary,
                            borderColor = borderColor
                        )
                    }
                }
            }
            HorizontalDivider(color = borderColor)

            // Vertically & horizontally scrollable data rows
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(pageBg),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                itemsIndexed(
                    items = bodyRows,
                    key = { idx, _ -> "xlsx_r_${activeSheetIndex}_$idx" }
                ) { idx, row ->
                    val rowBg = if (idx % 2 == 1) stripeBg else Color.Transparent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .horizontalScroll(hScroll)
                    ) {
                        TableCell(
                            text = "${idx + 2}",
                            width = rowNumWidth,
                            isHeader = true,
                            textColor = textSecondary,
                            borderColor = borderColor
                        )
                        for (c in 0 until colCount) {
                            TableCell(
                                text = row.getOrNull(c).orEmpty(),
                                width = cellWidth,
                                isHeader = false,
                                textColor = textPrimary,
                                borderColor = borderColor
                            )
                        }
                    }
                }

                if (hasMore || isBusy) {
                    item(key = "xlsx_load_more") {
                        LoadMoreFooter(
                            label = "Load more rows (${OfficeXlsxParser.ROWS_PER_PAGE})",
                            isBusy = isBusy,
                            onClick = { loadSheet(activeSheetIndex, true) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Native Compose CSV/TSV viewer:
 * - Sticky header row aligned with scrolling body rows
 * - Bidirectional scrolling (horizontal + vertical)
 * - Loads 2,000 rows at a time with "Load more"
 */
@Composable
fun CsvReaderView(
    doc: ParsedDocument.CsvDocument,
    pageBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    isDark: Boolean,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hScroll = rememberScrollState()

    val headerRow = remember(doc.localFilePath) { doc.initialChunk.headerRow }
    val bodyRows = remember(doc.localFilePath) {
        mutableStateListOf<List<String>>().apply { addAll(doc.initialChunk.rows) }
    }
    var maxColumns by remember(doc.localFilePath) { mutableIntStateOf(doc.initialChunk.maxColumns) }
    var nextOffset by remember(doc.localFilePath) { mutableLongStateOf(doc.initialChunk.nextByteOffset) }
    var hasMore by remember(doc.localFilePath) { mutableStateOf(doc.initialChunk.hasMore) }
    var isBusy by remember(doc.localFilePath) { mutableStateOf(false) }

    DisposableEffect(doc.localFilePath, doc.ownsTempFile) {
        onDispose {
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (doc.ownsTempFile && !isRotating) {
                runCatching {
                    val f = File(doc.localFilePath)
                    if (f.exists()) f.delete()
                }
            }
        }
    }

    val loadMore: () -> Unit = {
        if (!isBusy && hasMore) {
            isBusy = true
            scope.launch {
                try {
                    val chunk = withContext(Dispatchers.IO) {
                        TextAndCsvLoader.readCsvChunk(
                            file = File(doc.localFilePath),
                            delimiter = doc.delimiter,
                            startByteOffset = nextOffset,
                            maxRows = TextAndCsvLoader.CHUNK_SIZE
                        )
                    }
                    if (chunk.maxColumns > maxColumns) maxColumns = chunk.maxColumns
                    bodyRows.addAll(chunk.rows)
                    nextOffset = chunk.nextByteOffset
                    hasMore = chunk.hasMore
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    onError(t.message ?: "Failed to load more CSV rows.")
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFF0C1636).copy(alpha = 0.12f)
    val headerBg = if (isDark) Color(0xFF1B2447) else Color(0xFFEEF3FC)
    val stripeBg = if (isDark) Color.White.copy(alpha = 0.03f) else Color(0xFF0C1636).copy(alpha = 0.025f)
    val colCount = maxColumns.coerceAtLeast(1)
    val rowNumWidth = 46.dp
    val cellWidth = 140.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 68.dp)
            .navigationBarsPadding()
            .testTag("reader_csv_view")
    ) {
        if (headerRow.isEmpty() && bodyRows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This CSV file is empty.", style = JupitorxTextStyles.FileDetail, color = textSecondary)
            }
        } else {
            Surface(color = headerBg, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(hScroll)) {
                    TableCell("#", rowNumWidth, isHeader = true, textColor = textSecondary, borderColor = borderColor)
                    for (c in 0 until colCount) {
                        TableCell(
                            text = headerRow.getOrNull(c).orEmpty().ifBlank { "Col ${c + 1}" },
                            width = cellWidth,
                            isHeader = true,
                            textColor = textPrimary,
                            borderColor = borderColor
                        )
                    }
                }
            }
            HorizontalDivider(color = borderColor)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(pageBg),
                contentPadding = PaddingValues(bottom = 80.dp)
            ) {
                itemsIndexed(bodyRows, key = { idx, _ -> "csv_r_$idx" }) { idx, row ->
                    val rowBg = if (idx % 2 == 1) stripeBg else Color.Transparent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .horizontalScroll(hScroll)
                    ) {
                        TableCell("${idx + 2}", rowNumWidth, isHeader = true, textColor = textSecondary, borderColor = borderColor)
                        for (c in 0 until colCount) {
                            TableCell(
                                text = row.getOrNull(c).orEmpty(),
                                width = cellWidth,
                                isHeader = false,
                                textColor = textPrimary,
                                borderColor = borderColor
                            )
                        }
                    }
                }
                if (hasMore || isBusy) {
                    item(key = "csv_load_more") {
                        LoadMoreFooter(
                            label = "Load more rows (${TextAndCsvLoader.CHUNK_SIZE})",
                            isBusy = isBusy,
                            onClick = loadMore
                        )
                    }
                }
            }
        }
    }
}

/**
 * Native Compose LazyColumn streaming text viewer:
 * - Handles UTF-8 with BOM and UTF-16 BOM
 * - Loads 2,000 lines at a time with "Load more"
 * - Supports live paper colors, font scale, line spacing, and find highlight
 */
@Composable
fun StreamingTextReaderView(
    doc: ParsedDocument.StreamingTextDocument,
    listState: LazyListState,
    pageBg: Color,
    textPrimary: Color,
    textSecondary: Color,
    fontScale: Float,
    lineSpacing: Float,
    findQuery: String,
    accentColor: Color,
    onError: (String) -> Unit,
    a4PageWidth: Dp = 360.dp,
    a4PageHeight: Dp = 509.dp,
    topPadding: Dp = 96.dp,
    bottomPadding: Dp = 92.dp
) {
    val colors = JupitorxTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember(doc.localFilePath) {
        mutableStateListOf<String>().apply { addAll(doc.initialChunk.lines) }
    }
    var nextOffset by remember(doc.localFilePath) { mutableLongStateOf(doc.initialChunk.nextByteOffset) }
    var hasMore by remember(doc.localFilePath) { mutableStateOf(doc.initialChunk.hasMore) }
    var isBusy by remember(doc.localFilePath) { mutableStateOf(false) }

    DisposableEffect(doc.localFilePath, doc.ownsTempFile) {
        onDispose {
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (doc.ownsTempFile && !isRotating) {
                runCatching {
                    val f = File(doc.localFilePath)
                    if (f.exists()) f.delete()
                }
            }
        }
    }

    val loadMore: () -> Unit = {
        if (!isBusy && hasMore) {
            isBusy = true
            scope.launch {
                try {
                    val chunk = withContext(Dispatchers.IO) {
                        TextAndCsvLoader.readTextChunk(
                            file = File(doc.localFilePath),
                            startByteOffset = nextOffset,
                            maxLines = TextAndCsvLoader.CHUNK_SIZE
                        )
                    }
                    lines.addAll(chunk.lines)
                    nextOffset = chunk.nextByteOffset
                    hasMore = chunk.hasMore
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    onError(t.message ?: "Failed to load more lines.")
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val qTrim = findQuery.trim()
    val lineStyle = JupitorxTextStyles.ReadingBody.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = (15f * fontScale).sp,
        lineHeight = (15f * fontScale * lineSpacing).sp
    )
    val sheetBorder = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.cardBorder

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(pageBg)
            .testTag("reader_text_lazy_view"),
        horizontalAlignment = Alignment.Start,
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = bottomPadding,
            start = 0.dp,
            end = 0.dp
        )
    ) {
        if (lines.isEmpty()) {
            item(key = "txt_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = "(This text file is empty.)",
                        style = lineStyle,
                        color = textSecondary
                    )
                }
            }
        } else {
            item(key = "txt_sheet_top_cap") {
                Spacer(modifier = Modifier.height(12.dp))
            }

            itemsIndexed(
                items = lines,
                key = { idx, _ -> "txt_line_$idx" }
            ) { _, line ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 1.dp)
                ) {
                    if (line.isEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    } else if (qTrim.isNotEmpty()) {
                        val lower = line.lowercase()
                        val qLow = qTrim.lowercase()
                        if (lower.contains(qLow)) {
                            val annotated = remember(line, qTrim, accentColor) {
                                buildAnnotatedString {
                                    append(line)
                                    var start = 0
                                    while (start < lower.length) {
                                        val hit = lower.indexOf(qLow, start)
                                        if (hit < 0) break
                                        addStyle(
                                            SpanStyle(
                                                background = accentColor.copy(alpha = 0.28f),
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            start = hit,
                                            end = (hit + qLow.length).coerceAtMost(line.length)
                                        )
                                        start = hit + qLow.length.coerceAtLeast(1)
                                    }
                                }
                            }
                            Text(text = annotated, style = lineStyle, color = textPrimary)
                        } else {
                            Text(text = line, style = lineStyle, color = textPrimary)
                        }
                    } else {
                        Text(text = line, style = lineStyle, color = textPrimary)
                    }
                }
            }

            item(key = "txt_sheet_bottom_cap") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (hasMore || isBusy) {
            item(key = "txt_load_more") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    LoadMoreFooter(
                        label = "Load more lines (${TextAndCsvLoader.CHUNK_SIZE})",
                        isBusy = isBusy,
                        onClick = loadMore
                    )
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    isHeader: Boolean,
    textColor: Color,
    borderColor: Color
) {
    Surface(
        color = Color.Transparent,
        border = BorderStroke(0.5.dp, borderColor),
        modifier = Modifier.width(width)
    ) {
        Text(
            text = text,
            fontFamily = InterFontFamily,
            fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = if (isHeader) 11.5.sp else 12.sp,
            lineHeight = 16.sp,
            color = textColor,
            maxLines = if (isHeader) 2 else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun LoadMoreFooter(
    label: String,
    isBusy: Boolean,
    onClick: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
        } else {
            Button(
                onClick = onClick,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent.copy(alpha = 0.14f),
                    contentColor = colors.accent
                ),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}
