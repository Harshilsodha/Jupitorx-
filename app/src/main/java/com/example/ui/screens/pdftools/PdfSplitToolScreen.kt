package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxFilterPill
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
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

/**
 * Offline PDF Split / Extract tool powered by PdfBox-Android PDDocument.importPage.
 * Features a 3-column page thumbnail grid, quick selection pills, synced range input,
 * progress with Cancel, and SAF Save Copy without touching the original.
 */
@Composable
fun PdfSplitToolScreen(
    libraryPdfs: List<DocumentEntity>,
    initialDocument: DocumentEntity?,
    onOpenOutput: (PdfToolOutput) -> Unit,
    onRegisterOutput: (PdfToolOutput) -> Unit,
    onShareOutput: (PdfToolOutput) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var totalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    var selectedPages by remember { mutableStateOf(emptySet<Int>()) }
    var rangeInput by remember { mutableStateOf("") }
    var rangeError by remember { mutableStateOf<String?>(null) }
    var outputName by remember { mutableStateOf("Jupitorx_Split") }

    var step by remember { mutableStateOf(if (initialDocument != null) PdfToolStep.CONFIGURE else PdfToolStep.PICK) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing PDF…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val loadPdf: (Uri, String) -> Unit = { uri, name ->
        sourceUri = uri
        sourceName = name
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_split"
        totalPages = 0
        selectedPages = emptySet()
        rangeInput = ""
        rangeError = null
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first to extract pages."
                    errorLocked = true
                    step = PdfToolStep.ERROR
                }
                is PdfInspectResult.Damaged -> {
                    errorMessage = info.message
                    errorLocked = false
                    step = PdfToolStep.ERROR
                }
            }
        }
    }

    LaunchedEffect(initialDocument?.id) {
        initialDocument?.let { doc ->
            loadPdf(Uri.parse(doc.uriString), doc.displayName)
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            loadPdf(uri, resolvePickedFileName(context, uri))
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            saveCopyWithFeedback(context, scope, out.file, destUri)
        }
    }

    val syncSelection: (Set<Int>) -> Unit = { next ->
        selectedPages = next
        rangeInput = PdfToolsEngine.formatPageRanges(next)
        rangeError = null
    }

    val sortedPages = remember(selectedPages) { selectedPages.sorted() }
    val canExtract = sourceUri != null && sortedPages.isNotEmpty() && rangeError == null

    PdfToolScaffold(
        title = "Split PDF",
        subtitle = if (step == PdfToolStep.CONFIGURE && totalPages > 0) {
            "$totalPages page${if (totalPages == 1) "" else "s"} • ${selectedPages.size} selected"
        } else {
            "Extract chosen pages into a new PDF"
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
                    text = if (sortedPages.isEmpty()) "Select pages to extract"
                    else "Extract ${sortedPages.size} page${if (sortedPages.size == 1) "" else "s"}",
                    icon = Icons.Rounded.ContentCut,
                    enabled = canExtract,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        step = PdfToolStep.PROCESSING
                        progress = 0.04f
                        statusText = "Starting extraction…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.splitPdf(
                                context = context,
                                sourceUri = uri,
                                pages1Indexed = sortedPages,
                                outputName = outputName.ifBlank { "Jupitorx_Split" },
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
                                            ?: "Could not split this PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_primary_button")
                )
            }
        } else {
            null
        }
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to split",
                    description = "Pick a PDF and tap any pages in the 3-column grid or enter a range like 1-3, 5 to create a new copy.",
                    deviceButtonLabel = "Pick PDF from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickFromLibrary = { showLibraryPicker = true }
                )
            }
            PdfToolStep.CONFIGURE -> {
                val uri = sourceUri
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = JupitorxSpacing.ScreenMargin,
                        end = JupitorxSpacing.ScreenMargin,
                        top = 10.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "split_source_card") {
                        Surface(
                            shape = JupitorxRadius.CardShape,
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sourceName,
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (totalPages > 0) append("$totalPages pages")
                                            else append("Inspecting pages…")
                                            if (sourceSizeBytes > 0L) append(" • ${formatFileSize(sourceSizeBytes)}")
                                        },
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                }
                                JupitorxSecondaryButton(
                                    text = "Change",
                                    icon = Icons.Rounded.FolderOpen,
                                    onClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                                )
                            }
                        }
                    }

                    item(span = { GridItemSpan(maxLineSpan) }, key = "split_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "sel_all") {
                                    JupitorxFilterPill(
                                        label = "All",
                                        selected = totalPages > 0 && selectedPages.size == totalPages,
                                        accentColor = colors.accent,
                                        onClick = { syncSelection((1..totalPages).toSet()) }
                                    )
                                }
                                item(key = "sel_odd") {
                                    val odds = (1..totalPages step 2).toSet()
                                    JupitorxFilterPill(
                                        label = "Odd",
                                        selected = odds.isNotEmpty() && selectedPages == odds,
                                        accentColor = colors.accent,
                                        onClick = { syncSelection(odds) }
                                    )
                                }
                                item(key = "sel_even") {
                                    val evens = (2..totalPages step 2).toSet()
                                    JupitorxFilterPill(
                                        label = "Even",
                                        selected = evens.isNotEmpty() && selectedPages == evens,
                                        accentColor = colors.accent,
                                        onClick = { syncSelection(evens) }
                                    )
                                }
                                item(key = "sel_clear") {
                                    JupitorxFilterPill(
                                        label = "Clear",
                                        selected = false,
                                        accentColor = colors.textSecondary,
                                        onClick = { syncSelection(emptySet()) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = rangeInput,
                                onValueChange = { raw ->
                                    rangeInput = raw
                                    if (raw.isBlank()) {
                                        selectedPages = emptySet()
                                        rangeError = null
                                    } else if (totalPages > 0) {
                                        val parsed = PdfToolsEngine.parsePageRanges(raw, totalPages)
                                        parsed.fold(
                                            onSuccess = { pages ->
                                                selectedPages = pages.toSet()
                                                rangeError = null
                                            },
                                            onFailure = { err ->
                                                rangeError = err.message
                                            }
                                        )
                                    }
                                },
                                label = { Text("Pages to extract (e.g. 1-3, 5)", style = JupitorxTextStyles.FileDetail) },
                                isError = rangeError != null,
                                supportingText = rangeError?.let { msg ->
                                    { Text(msg, color = FilePdfColor, style = JupitorxTextStyles.ShortcutLabel) }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.cardBorder,
                                    focusedContainerColor = colors.card,
                                    unfocusedContainerColor = colors.card,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("split_range_input")
                            )

                            OutputFileNameField(
                                value = outputName,
                                onValueChange = { outputName = it },
                                label = "New split file name"
                            )
                        }
                    }

                    if (uri != null && totalPages > 0) {
                        items(
                            count = totalPages,
                            key = { idx -> "split_page_$idx" }
                        ) { pageIndex ->
                            val pageNumber = pageIndex + 1
                            val isSelected = pageNumber in selectedPages
                            val borderColor by animateColorAsState(
                                targetValue = if (isSelected) colors.accent else colors.cardBorder,
                                animationSpec = Motion.fastSpring(reducedMotion),
                                label = "page_border_$pageNumber"
                            )

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.card,
                                    border = BorderStroke(if (isSelected) 2.5.dp else 1.dp, borderColor),
                                    shadowElevation = if (isSelected) 4.dp else 0.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.72f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val next = if (isSelected) selectedPages - pageNumber else selectedPages + pageNumber
                                            syncSelection(next)
                                        }
                                        .testTag("split_page_tile_$pageNumber")
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        PdfPageThumb(
                                            uri = uri,
                                            pageIndex = pageIndex,
                                            maxEdgePx = 260,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(colors.accent.copy(alpha = 0.12f))
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = colors.accent,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "$pageNumber",
                                    fontFamily = InterFontFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (isSelected) colors.accent else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Extracting ${sortedPages.size} page${if (sortedPages.size == 1) "" else "s"}…",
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
                        headline = "Pages extracted successfully",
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
                    primaryActionLabel = "Choose another PDF",
                    onPrimaryAction = {
                        sourceUri = null
                        step = PdfToolStep.PICK
                    },
                    onDismiss = onBack
                )
            }
        }
    }

    if (showLibraryPicker) {
        PdfLibraryPickerSheet(
            title = "Choose a PDF to split",
            documents = libraryPdfs,
            multiSelect = false,
            onConfirm = { chosen ->
                showLibraryPicker = false
                chosen.firstOrNull()?.let { doc ->
                    loadPdf(Uri.parse(doc.uriString), doc.displayName)
                }
            },
            onDismiss = { showLibraryPicker = false }
        )
    }
}
