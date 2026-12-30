package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.PdfCompressionLevel
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Offline Compress PDF tool powered by PdfBox-Android.
 * Downscales large embedded raster images according to the selected preset while leaving
 * vector text crisp and selectable, and displays before/after file sizes on completion.
 */
@Composable
fun PdfCompressToolScreen(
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

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var totalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    var compressionLevel by remember { mutableStateOf(PdfCompressionLevel.BALANCED) }
    var outputName by remember { mutableStateOf("Jupitorx_Compressed") }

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
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_small"
        totalPages = 0
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first to compress it."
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

    PdfToolScaffold(
        title = "Compress PDF",
        subtitle = if (step == PdfToolStep.CONFIGURE && sourceSizeBytes > 0L) {
            "Current size: ${formatFileSize(sourceSizeBytes)}"
        } else {
            "Shrink image weight while keeping text sharp"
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
                    text = "Compress PDF",
                    icon = Icons.Rounded.Compress,
                    enabled = sourceUri != null,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        step = PdfToolStep.PROCESSING
                        progress = 0.05f
                        statusText = "Starting compression…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.compressPdf(
                                context = context,
                                sourceUri = uri,
                                level = compressionLevel,
                                outputName = outputName.ifBlank { "Jupitorx_Compressed" },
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
                                            ?: "Could not compress this PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compress_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to compress",
                    description = "Reduce file size for easy sharing. Large photos inside the PDF are downscaled while selectable text stays untouched.",
                    deviceButtonLabel = "Pick PDF from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickFromLibrary = { showLibraryPicker = true }
                )
            }

            PdfToolStep.CONFIGURE -> {
                val uri = sourceUri
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = JupitorxSpacing.ScreenMargin,
                        end = JupitorxSpacing.ScreenMargin,
                        top = 12.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "compress_source") {
                        PdfSelectedSourceCard(
                            fileName = sourceName,
                            metaText = buildString {
                                if (totalPages > 0) append("$totalPages page${if (totalPages == 1) "" else "s"}")
                                else append("Inspecting PDF…")
                                if (sourceSizeBytes > 0L) append(" • ${formatFileSize(sourceSizeBytes)}")
                            },
                            onChangeClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                        )
                    }

                    if (uri != null) {
                        item(key = "compress_preview_row") {
                            Surface(
                                shape = JupitorxRadius.CardShape,
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    PdfPageThumb(
                                        uri = uri,
                                        pageIndex = 0,
                                        maxEdgePx = 220,
                                        modifier = Modifier
                                            .size(width = 52.dp, height = 68.dp)
                                            .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "First page preview",
                                            style = JupitorxTextStyles.FileName,
                                            color = colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "Original stays untouched. Text-only PDFs save lightly; photo-heavy scans shrink the most.",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "compress_levels") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Compression strength",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            PdfCompressionLevel.entries.forEach { level ->
                                val selected = compressionLevel == level
                                Surface(
                                    shape = JupitorxRadius.CardShape,
                                    color = if (selected) colors.softAccent.copy(alpha = 0.45f) else colors.card,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) colors.accent else colors.cardBorder
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 64.dp)
                                        .clip(JupitorxRadius.CardShape)
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            compressionLevel = level
                                        }
                                        .testTag("compress_level_${level.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        RadioButton(
                                            selected = selected,
                                            onClick = { compressionLevel = level },
                                            colors = RadioButtonDefaults.colors(selectedColor = colors.accent)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = level.title,
                                                style = JupitorxTextStyles.FileName,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = level.subtitle,
                                                style = JupitorxTextStyles.FileDetail,
                                                color = colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "compress_output_name") {
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New compressed file name"
                        )
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Compressing PDF…",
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
                        headline = "Compressed copy is ready",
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
            title = "Choose a PDF to compress",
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
