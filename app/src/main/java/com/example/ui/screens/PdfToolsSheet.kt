package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.pdf.PdfPageSizePreset
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

enum class PdfToolMode(val label: String) {
    MERGE("Merge"),
    SPLIT("Split"),
    IMAGES_TO_PDF("Images→PDF")
}

private data class ToolSourceItem(
    val uri: Uri,
    val label: String
)

/**
 * 100% offline PDF tools bottom sheet backed by Android's built-in PdfRenderer & PdfDocument.
 * Supports Merge PDFs, Split/Extract page ranges, and Images -> PDF (zero-permission Photo Picker).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfToolsSheet(
    availablePdfs: List<DocumentEntity>,
    initialMode: PdfToolMode = PdfToolMode.MERGE,
    preselectedPdfIds: List<Long> = emptyList(),
    onPdfGenerated: (File, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = JupitorxTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var mode by remember { mutableStateOf(initialMode) }
    var isWorking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    // Merge state
    val mergeItems = remember {
        mutableStateListOf<ToolSourceItem>().apply {
            val pre = availablePdfs.filter { it.id in preselectedPdfIds && !it.isSample }
            pre.forEach { add(ToolSourceItem(Uri.parse(it.uriString), it.displayName)) }
        }
    }
    var mergeOutputName by remember { mutableStateOf("Merged_Document") }

    // Split state
    var selectedSplitDoc by remember {
        mutableStateOf(
            availablePdfs.firstOrNull { it.id in preselectedPdfIds && !it.isSample }
                ?: availablePdfs.firstOrNull { !it.isSample }
        )
    }
    var splitPageCount by remember { mutableIntStateOf(0) }
    var splitRangeInput by remember { mutableStateOf("1") }
    var splitOutputName by remember { mutableStateOf("Extracted_Pages") }

    LaunchedEffect(selectedSplitDoc?.uriString) {
        val doc = selectedSplitDoc
        splitPageCount = if (doc != null) {
            PdfToolsEngine.getPageCount(context, Uri.parse(doc.uriString))
        } else {
            0
        }
        if (splitPageCount > 1 && splitRangeInput == "1") {
            splitRangeInput = "1-${splitPageCount.coerceAtMost(2)}"
        }
    }

    // Images -> PDF state
    val imageItems = remember { mutableStateListOf<ToolSourceItem>() }
    var imagesOutputName by remember { mutableStateOf("Scanned_Photos") }
    var pageSizePreset by remember { mutableStateOf(PdfPageSizePreset.A4) }

    val pickPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val label = uri.lastPathSegment?.substringAfterLast('/') ?: "PDF Document"
            if (mergeItems.none { it.uri == uri }) {
                mergeItems.add(ToolSourceItem(uri, label))
            }
        }
        errorMsg = null
    }

    val pickImagesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        uris.forEachIndexed { idx, uri ->
            if (imageItems.none { it.uri == uri }) {
                imageItems.add(ToolSourceItem(uri, "Image ${imageItems.size + 1}"))
            }
        }
        errorMsg = null
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isWorking) onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = if (colors.isDark) Color(0xFF141B35) else Color.White,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Offline PDF tools",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 20.sp),
                    color = colors.textPrimary
                )
                IconButton(
                    onClick = {
                        activeJob?.cancel()
                        onDismiss()
                    },
                    modifier = Modifier.semantics { contentDescription = "Close PDF tools" }
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = colors.textSecondary)
                }
            }

            // Mode selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.subtleChipSurface, CircleShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PdfToolMode.entries.forEach { tab ->
                    val selected = tab == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.card else Color.Transparent)
                            .clickable(enabled = !isWorking) {
                                mode = tab
                                errorMsg = null
                            }
                            .testTag("pdf_tool_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            fontFamily = InterFontFamily,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 13.sp,
                            color = if (selected) colors.textPrimary else colors.textSecondary
                        )
                    }
                }
            }

            when (mode) {
                PdfToolMode.MERGE -> {
                    OutlinedTextField(
                        value = mergeOutputName,
                        onValueChange = { mergeOutputName = it.take(64) },
                        label = { Text("Output file name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { pickPdfsLauncher.launch(arrayOf("application/pdf")) },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pdf_merge_add_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add PDF files (${mergeItems.size})", fontFamily = InterFontFamily)
                    }
                    if (mergeItems.isNotEmpty()) {
                        ReorderableToolList(
                            items = mergeItems,
                            onMoveUp = { idx ->
                                if (idx > 0) {
                                    val moved = mergeItems.removeAt(idx)
                                    mergeItems.add(idx - 1, moved)
                                }
                            },
                            onMoveDown = { idx ->
                                if (idx < mergeItems.lastIndex) {
                                    val moved = mergeItems.removeAt(idx)
                                    mergeItems.add(idx + 1, moved)
                                }
                            },
                            onRemove = { idx -> mergeItems.removeAt(idx) }
                        )
                    }
                }

                PdfToolMode.SPLIT -> {
                    val realPdfs = remember(availablePdfs) { availablePdfs.filter { !it.isSample } }
                    if (realPdfs.isEmpty()) {
                        Text(
                            text = "Open or import a PDF first to extract specific pages offline.",
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 150.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(realPdfs, key = { _, d -> d.id }) { _, doc ->
                                val selected = doc.id == selectedSplitDoc?.id
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) colors.accent.copy(alpha = 0.14f) else colors.subtleChipSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colors.accent else colors.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isWorking) {
                                            selectedSplitDoc = doc
                                            splitOutputName = "${doc.displayName.removeSuffix(".pdf")}_part"
                                            errorMsg = null
                                        }
                                ) {
                                    Text(
                                        text = doc.displayName,
                                        style = JupitorxTextStyles.FileDetail.copy(fontWeight = FontWeight.Medium),
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.MiddleEllipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = splitRangeInput,
                            onValueChange = {
                                splitRangeInput = it
                                errorMsg = null
                            },
                            label = {
                                Text(
                                    if (splitPageCount > 0) "Pages to extract (1–$splitPageCount)" else "Pages (e.g., 1-3, 5)"
                                )
                            },
                            placeholder = { Text("1-3, 5") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pdf_split_range_input")
                        )
                        OutlinedTextField(
                            value = splitOutputName,
                            onValueChange = { splitOutputName = it.take(64) },
                            label = { Text("Output file name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                PdfToolMode.IMAGES_TO_PDF -> {
                    OutlinedTextField(
                        value = imagesOutputName,
                        onValueChange = { imagesOutputName = it.take(64) },
                        label = { Text("Output file name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfPageSizePreset.entries.forEach { preset ->
                            val selected = preset == pageSizePreset
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colors.accent else colors.subtleChipSurface,
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isWorking) { pageSizePreset = preset }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = preset.label,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = if (selected) Color.White else colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            pickImagesLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pdf_images_add_button")
                    ) {
                        Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick images (${imageItems.size})", fontFamily = InterFontFamily)
                    }
                    if (imageItems.isNotEmpty()) {
                        ReorderableToolList(
                            items = imageItems,
                            onMoveUp = { idx ->
                                if (idx > 0) {
                                    val moved = imageItems.removeAt(idx)
                                    imageItems.add(idx - 1, moved)
                                }
                            },
                            onMoveDown = { idx ->
                                if (idx < imageItems.lastIndex) {
                                    val moved = imageItems.removeAt(idx)
                                    imageItems.add(idx + 1, moved)
                                }
                            },
                            onRemove = { idx -> imageItems.removeAt(idx) }
                        )
                    }
                }
            }

            if (isWorking) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    color = colors.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
            }

            errorMsg?.let { err ->
                Text(
                    text = err,
                    style = JupitorxTextStyles.FileDetail,
                    color = Color(0xFFE5484D)
                )
            }

            Button(
                onClick = {
                    errorMsg = null
                    when (mode) {
                        PdfToolMode.MERGE -> {
                            if (mergeItems.size < 2) {
                                errorMsg = "Add at least 2 PDF files to merge."
                                return@Button
                            }
                            isWorking = true
                            progress = 0f
                            activeJob = scope.launch {
                                val res = PdfToolsEngine.mergePdfs(
                                    context = context,
                                    sourceUris = mergeItems.map { it.uri },
                                    outputName = mergeOutputName,
                                    onProgress = { progress = it }
                                )
                                isWorking = false
                                res.onSuccess { file ->
                                    val pages = PdfToolsEngine.getPageCount(context, Uri.fromFile(file))
                                    onPdfGenerated(file, pages)
                                    onDismiss()
                                }.onFailure { t ->
                                    errorMsg = t.message ?: "Merge failed."
                                }
                            }
                        }

                        PdfToolMode.SPLIT -> {
                            val doc = selectedSplitDoc ?: run {
                                errorMsg = "Choose a PDF document first."
                                return@Button
                            }
                            val parsed = PdfToolsEngine.parsePageRanges(splitRangeInput, splitPageCount.coerceAtLeast(1))
                            if (parsed.isFailure) {
                                errorMsg = parsed.exceptionOrNull()?.message ?: "Invalid page range."
                                return@Button
                            }
                            val pages = parsed.getOrThrow()
                            isWorking = true
                            progress = 0f
                            activeJob = scope.launch {
                                val res = PdfToolsEngine.splitPdf(
                                    context = context,
                                    sourceUri = Uri.parse(doc.uriString),
                                    pages1Indexed = pages,
                                    outputName = splitOutputName,
                                    onProgress = { progress = it }
                                )
                                isWorking = false
                                res.onSuccess { file ->
                                    onPdfGenerated(file, pages.size)
                                    onDismiss()
                                }.onFailure { t ->
                                    errorMsg = t.message ?: "Split failed."
                                }
                            }
                        }

                        PdfToolMode.IMAGES_TO_PDF -> {
                            if (imageItems.isEmpty()) {
                                errorMsg = "Pick at least 1 image."
                                return@Button
                            }
                            isWorking = true
                            progress = 0f
                            activeJob = scope.launch {
                                val res = PdfToolsEngine.imagesToPdf(
                                    context = context,
                                    imageUris = imageItems.map { it.uri },
                                    outputName = imagesOutputName,
                                    pageSizePreset = pageSizePreset,
                                    onProgress = { progress = it }
                                )
                                isWorking = false
                                res.onSuccess { file ->
                                    onPdfGenerated(file, imageItems.size)
                                    onDismiss()
                                }.onFailure { t ->
                                    errorMsg = t.message ?: "Conversion failed."
                                }
                            }
                        }
                    }
                },
                enabled = !isWorking,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pdf_tool_run_button")
            ) {
                val icon = when (mode) {
                    PdfToolMode.MERGE -> Icons.Outlined.MergeType
                    PdfToolMode.SPLIT -> Icons.Outlined.ContentCut
                    PdfToolMode.IMAGES_TO_PDF -> Icons.Outlined.Image
                }
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isWorking -> "Working offline… ${(progress * 100).toInt()}%"
                        mode == PdfToolMode.MERGE -> "Merge & open PDF"
                        mode == PdfToolMode.SPLIT -> "Extract & open PDF"
                        else -> "Create & open PDF"
                    },
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ReorderableToolList(
    items: List<ToolSourceItem>,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (Int) -> Unit
) {
    val colors = JupitorxTheme.colors
    LazyColumn(
        modifier = Modifier.heightIn(max = 160.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        itemsIndexed(items) { idx, item ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.subtleChipSurface,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}. ${item.label}",
                        style = JupitorxTextStyles.FileDetail.copy(fontWeight = FontWeight.Medium),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onMoveUp(idx) },
                        enabled = idx > 0,
                        modifier = Modifier.semantics { contentDescription = "Move up" }
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onMoveDown(idx) },
                        enabled = idx < items.lastIndex,
                        modifier = Modifier.semantics { contentDescription = "Move down" }
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { onRemove(idx) },
                        modifier = Modifier.semantics { contentDescription = "Remove item" }
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
