package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.local.DocumentEntity
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.data.model.formatFileSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class MergeSourceItem(
    val id: String,
    val uri: Uri,
    val name: String,
    val pageCount: Int = 0,
    val sizeBytes: Long = 0L,
    val isLocked: Boolean = false,
    val isDamaged: Boolean = false
)

/**
 * Offline PDF Merge tool powered by PdfBox-Android PDFMergerUtility.
 * Supports multi-select SAF picker, library picker, long-press drag reordering,
 * progress with Cancel, and SAF Save Copy without touching originals.
 */
@Composable
fun PdfMergeToolScreen(
    libraryPdfs: List<DocumentEntity>,
    initialDocuments: List<DocumentEntity>,
    onOpenOutput: (PdfToolOutput) -> Unit,
    onRegisterOutput: (PdfToolOutput) -> Unit,
    onShareOutput: (PdfToolOutput) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val colors = JupitorxTheme.colors

    val items = remember {
        mutableStateListOf<MergeSourceItem>().apply {
            initialDocuments.forEachIndexed { idx, doc ->
                add(
                    MergeSourceItem(
                        id = "${doc.uriString}_$idx",
                        uri = Uri.parse(doc.uriString),
                        name = doc.displayName,
                        pageCount = doc.totalPages,
                        sizeBytes = doc.sizeBytes
                    )
                )
            }
        }
    }

    var step by remember { mutableStateOf(if (items.isNotEmpty()) PdfToolStep.CONFIGURE else PdfToolStep.PICK) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var outputName by remember {
        mutableStateOf(
            if (items.isNotEmpty()) "${items.first().name.removeSuffix(".pdf")}_merged"
            else "Jupitorx_Merged"
        )
    }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing files…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }
    var counter by remember { mutableStateOf(items.size) }

    // Drag-to-reorder tracking
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(density) { 84.dp.toPx() }

    val addUris: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            val newEntries = uris.map { uri ->
                val name = resolvePickedFileName(context, uri)
                MergeSourceItem(
                    id = "${uri}_${counter++}",
                    uri = uri,
                    name = name
                )
            }
            items.addAll(newEntries)
            if (items.size == newEntries.size && outputName == "Jupitorx_Merged") {
                outputName = "${newEntries.first().name.removeSuffix(".pdf")}_merged"
            }
            step = PdfToolStep.CONFIGURE
            // Inspect page count, size, and lock state off the main thread
            scope.launch {
                newEntries.forEach { entry ->
                    when (val info = PdfThumbnailRenderer.inspectPdf(context, entry.uri)) {
                        is PdfInspectResult.Ready -> {
                            val idx = items.indexOfFirst { it.id == entry.id }
                            if (idx >= 0) {
                                items[idx] = items[idx].copy(
                                    pageCount = info.pageCount,
                                    sizeBytes = if (info.sizeBytes > 0L) info.sizeBytes else items[idx].sizeBytes
                                )
                            }
                        }
                        PdfInspectResult.Locked -> {
                            val idx = items.indexOfFirst { it.id == entry.id }
                            if (idx >= 0) items[idx] = items[idx].copy(isLocked = true)
                        }
                        is PdfInspectResult.Damaged -> {
                            val idx = items.indexOfFirst { it.id == entry.id }
                            if (idx >= 0) items[idx] = items[idx].copy(isDamaged = true)
                        }
                    }
                }
            }
        }
    }

    // Inspect any preselected initial documents once
    LaunchedEffect(Unit) {
        initialDocuments.forEach { doc ->
            val uri = Uri.parse(doc.uriString)
            val info = PdfThumbnailRenderer.inspectPdf(context, uri)
            val idx = items.indexOfFirst { it.uri == uri }
            if (idx >= 0) {
                when (info) {
                    is PdfInspectResult.Ready -> items[idx] = items[idx].copy(
                        pageCount = info.pageCount,
                        sizeBytes = if (info.sizeBytes > 0L) info.sizeBytes else items[idx].sizeBytes
                    )
                    PdfInspectResult.Locked -> items[idx] = items[idx].copy(isLocked = true)
                    is PdfInspectResult.Damaged -> items[idx] = items[idx].copy(isDamaged = true)
                }
            }
        }
    }

    val openMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> addUris(uris) }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            saveCopyWithFeedback(context, scope, out.file, destUri)
        }
    }

    val hasInvalidItem = items.any { it.isLocked || it.isDamaged }
    val canMerge = items.size >= 2 && !hasInvalidItem

    PdfToolScaffold(
        title = "Merge PDF",
        subtitle = if (step == PdfToolStep.CONFIGURE && items.isNotEmpty()) {
            val totalPages = items.sumOf { it.pageCount }
            "${items.size} file${if (items.size == 1) "" else "s"}" +
                if (totalPages > 0) " • $totalPages pages total" else ""
        } else {
            "Combine files in your chosen order"
        },
        onBack = {
            if (step == PdfToolStep.PROCESSING) {
                activeJob?.cancel()
                step = PdfToolStep.CONFIGURE
            } else {
                onBack()
            }
        },
        bottomBar = if (step == PdfToolStep.CONFIGURE) {
            {
                JupitorxPrimaryButton(
                    text = when {
                        hasInvalidItem -> "Remove locked or damaged files"
                        items.size < 2 -> "Add at least 2 PDFs"
                        else -> "Merge ${items.size} PDFs"
                    },
                    icon = Icons.Rounded.MergeType,
                    enabled = canMerge,
                    onClick = {
                        step = PdfToolStep.PROCESSING
                        progress = 0.04f
                        statusText = "Starting merge…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.mergePdfs(
                                context = context,
                                sourceUris = items.map { it.uri },
                                outputName = outputName.ifBlank { "Jupitorx_Merged" },
                                onProgress = { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            )
                            result.fold(
                                onSuccess = { output ->
                                    resultOutput = output
                                    onRegisterOutput(output)
                                    step = PdfToolStep.RESULT
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) {
                                        step = PdfToolStep.CONFIGURE
                                    } else {
                                        val toolErr = err as? PdfToolException
                                        errorMessage = toolErr?.userMessage
                                            ?: err.message
                                            ?: "Could not merge these PDFs."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merge_primary_button")
                )
            }
        } else {
            null
        }
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Select PDFs to merge",
                    description = "Pick two or more PDFs, drag them into the order you want, and combine them with selectable text intact.",
                    deviceButtonLabel = "Pick PDFs from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openMultipleLauncher.launch(arrayOf("application/pdf")) },
                    onPickFromLibrary = { showLibraryPicker = true }
                )
            }
            PdfToolStep.CONFIGURE -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = JupitorxSpacing.ScreenMargin,
                        end = JupitorxSpacing.ScreenMargin,
                        top = 12.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "merge_hint") {
                        Text(
                            text = "Press and hold any file to drag and reorder.",
                            style = JupitorxTextStyles.FileDetail,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }

                    itemsIndexed(
                        items = items,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        val isDragging = draggingId == item.id
                        val borderColor = when {
                            item.isLocked || item.isDamaged -> FilePdfColor.copy(alpha = 0.7f)
                            isDragging -> colors.accent
                            else -> colors.cardBorder
                        }
                        Surface(
                            shape = JupitorxRadius.CardShape,
                            color = colors.card,
                            border = BorderStroke(if (isDragging) 1.5.dp else 1.dp, borderColor),
                            shadowElevation = if (isDragging) 10.dp else if (colors.isDark) 0.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 2f else 0f)
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationY = dragOffsetY
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                    }
                                }
                                .pointerInput(item.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggingId = item.id
                                            dragOffsetY = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragOffsetY += dragAmount.y
                                            val currentIdx = items.indexOfFirst { it.id == item.id }
                                            if (currentIdx >= 0) {
                                                if (dragOffsetY > rowHeightPx * 0.55f && currentIdx < items.lastIndex) {
                                                    val moved = items.removeAt(currentIdx)
                                                    items.add(currentIdx + 1, moved)
                                                    dragOffsetY -= rowHeightPx
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (dragOffsetY < -rowHeightPx * 0.55f && currentIdx > 0) {
                                                    val moved = items.removeAt(currentIdx)
                                                    items.add(currentIdx - 1, moved)
                                                    dragOffsetY += rowHeightPx
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        },
                                        onDragCancel = {
                                            draggingId = null
                                            dragOffsetY = 0f
                                        }
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = "Hold to reorder",
                                    tint = colors.textSecondary.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = 42.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                                ) {
                                    PdfPageThumb(
                                        uri = item.uri,
                                        pageIndex = 0,
                                        maxEdgePx = 180,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(3.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    when {
                                        item.isLocked -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = null,
                                                    tint = FilePdfColor,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "Locked • Remove to continue",
                                                    style = JupitorxTextStyles.FileDetail,
                                                    color = FilePdfColor
                                                )
                                            }
                                        }
                                        item.isDamaged -> {
                                            Text(
                                                text = "Damaged PDF • Remove to continue",
                                                style = JupitorxTextStyles.FileDetail,
                                                color = FilePdfColor
                                            )
                                        }
                                        else -> {
                                            Text(
                                                text = buildString {
                                                    if (item.pageCount > 0) append("${item.pageCount} page${if (item.pageCount == 1) "" else "s"}")
                                                    if (item.sizeBytes > 0L) {
                                                        if (isNotEmpty()) append(" • ")
                                                        append(formatFileSize(item.sizeBytes))
                                                    }
                                                    if (isEmpty()) append("Reading info…")
                                                },
                                                style = JupitorxTextStyles.FileDetail,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        items.removeAt(index)
                                        if (items.isEmpty()) step = PdfToolStep.PICK
                                    },
                                    modifier = Modifier.testTag("merge_remove_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove ${item.name}",
                                        tint = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    item(key = "merge_add_buttons") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            JupitorxSecondaryButton(
                                text = "Add from device",
                                icon = Icons.Rounded.FolderOpen,
                                onClick = { openMultipleLauncher.launch(arrayOf("application/pdf")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("merge_add_device")
                            )
                            if (libraryPdfs.isNotEmpty()) {
                                JupitorxSecondaryButton(
                                    text = "Add library",
                                    icon = Icons.Rounded.Add,
                                    onClick = { showLibraryPicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("merge_add_library")
                                )
                            }
                        }
                    }

                    item(key = "merge_output_name") {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New merged file name"
                        )
                    }
                }
            }
            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Merging ${items.size} PDFs…",
                    statusText = statusText,
                    progress = progress,
                    onCancel = {
                        activeJob?.cancel()
                        step = PdfToolStep.CONFIGURE
                    }
                )
            }
            PdfToolStep.RESULT -> {
                val out = resultOutput
                if (out != null) {
                    PdfResultView(
                        headline = "PDFs merged successfully",
                        output = out,
                        onOpen = { onOpenOutput(out) },
                        onShare = { onShareOutput(out) },
                        onSaveCopy = { saveCopyLauncher.launch(out.file.name) },
                        onDone = onDone
                    )
                }
            }
            PdfToolStep.ERROR -> {
                PdfErrorView(
                    message = errorMessage,
                    isLocked = errorLocked,
                    primaryActionLabel = "Back to file list",
                    onPrimaryAction = { step = PdfToolStep.CONFIGURE },
                    onDismiss = onBack
                )
            }
        }
    }

    if (showLibraryPicker) {
        PdfLibraryPickerSheet(
            title = "Add PDFs from library",
            documents = libraryPdfs,
            multiSelect = true,
            alreadySelectedUris = items.map { it.uri.toString() }.toSet(),
            onConfirm = { chosen ->
                showLibraryPicker = false
                val newEntries = chosen.map { doc ->
                    MergeSourceItem(
                        id = "${doc.uriString}_${counter++}",
                        uri = Uri.parse(doc.uriString),
                        name = doc.displayName,
                        pageCount = doc.totalPages,
                        sizeBytes = doc.sizeBytes
                    )
                }
                items.addAll(newEntries)
                if (newEntries.isNotEmpty()) {
                    if (items.size == newEntries.size && outputName == "Jupitorx_Merged") {
                        outputName = "${newEntries.first().name.removeSuffix(".pdf")}_merged"
                    }
                    step = PdfToolStep.CONFIGURE
                }
            },
            onDismiss = { showLibraryPicker = false }
        )
    }
}
