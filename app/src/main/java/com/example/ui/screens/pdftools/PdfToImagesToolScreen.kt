package com.example.ui.screens.pdftools

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.PdfImageFormat
import com.example.data.pdf.PdfImagesOutput
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxCard
import com.example.ui.components.JupitorxFilterPill
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.components.JupitorxTextButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Offline PDF-to-Images exporter powered by Android PdfRenderer behind the shared mutex.
 * Saves JPG/PNG images to Pictures/Jupitorx (API 29+ zero-permission MediaStore) or a chosen
 * SAF folder (API 26–28) and supports sharing multiple images cleanly via FileProvider.
 */
@Composable
fun PdfToImagesToolScreen(
    libraryPdfs: List<DocumentEntity>,
    initialDocument: DocumentEntity?,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JupitorxTheme.colors

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var totalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    var format by remember { mutableStateOf(PdfImageFormat.JPG) }
    var exportAll by remember { mutableStateOf(true) }
    var rangeInput by remember { mutableStateOf("1") }
    var rangeError by remember { mutableStateOf<String?>(null) }

    var step by remember { mutableStateOf(if (initialDocument != null) PdfToolStep.CONFIGURE else PdfToolStep.PICK) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing PDF…") }
    var resultOutput by remember { mutableStateOf<PdfImagesOutput?>(null) }
    var savedGalleryStatus by remember { mutableStateOf<String?>(null) }
    var isSavingGallery by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val loadPdf: (Uri, String) -> Unit = { uri, name ->
        sourceUri = uri
        sourceName = name
        totalPages = 0
        exportAll = true
        rangeInput = "1"
        rangeError = null
        savedGalleryStatus = null
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                    rangeInput = if (info.pageCount == 1) "1" else "1-${minOf(info.pageCount, 3)}"
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first to save images."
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

    val safFolderSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (treeUri != null && !isSavingGallery) {
            isSavingGallery = true
            scope.launch {
                val res = PdfToolsEngine.saveImagesToTreeUri(context, treeUri, out)
                isSavingGallery = false
                res.fold(
                    onSuccess = { count ->
                        savedGalleryStatus = "Saved $count ${out.format.label} image${if (count == 1) "" else "s"} to folder"
                    },
                    onFailure = { err ->
                        savedGalleryStatus = err.message ?: "Could not save to chosen folder."
                    }
                )
            }
        }
    }

    val pagesToExport = remember(exportAll, rangeInput, totalPages) {
        if (totalPages <= 0) {
            emptyList()
        } else if (exportAll) {
            (1..totalPages).toList()
        } else {
            PdfToolsEngine.parsePageRanges(rangeInput, totalPages).getOrDefault(emptyList())
        }
    }
    val canExport = sourceUri != null && pagesToExport.isNotEmpty() && (exportAll || rangeError == null)

    PdfToolScaffold(
        title = "PDF to images",
        subtitle = if (step == PdfToolStep.CONFIGURE && totalPages > 0) {
            "${pagesToExport.size} of $totalPages page${if (totalPages == 1) "" else "s"} as ${format.label}"
        } else {
            "Save each page as a crisp picture"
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
                    text = if (pagesToExport.isEmpty()) "Choose valid pages"
                    else "Save ${pagesToExport.size} page${if (pagesToExport.size == 1) "" else "s"} as ${format.label}",
                    icon = Icons.Rounded.Collections,
                    enabled = canExport,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        step = PdfToolStep.PROCESSING
                        progress = 0.05f
                        statusText = "Preparing image export…"
                        savedGalleryStatus = null
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.pdfToImages(
                                context = context,
                                sourceUri = uri,
                                sourceDisplayName = sourceName,
                                pages1Indexed = pagesToExport,
                                format = format,
                                onProgress = { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            )
                            result.fold(
                                onSuccess = { output ->
                                    resultOutput = output
                                    step = PdfToolStep.RESULT
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) {
                                        step = PdfToolStep.CONFIGURE
                                    } else {
                                        val toolErr = err as? PdfToolException
                                        errorMessage = toolErr?.userMessage
                                            ?: err.message
                                            ?: "Could not export images."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf2img_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to export",
                    description = "Render PDF pages into sharp JPG or PNG images offline so you can save them to your gallery or share them easily.",
                    deviceButtonLabel = "Pick PDF from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openPdfLauncher.launch(arrayOf("application/pdf")) },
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
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "pdf2img_source") {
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

                    item(key = "pdf2img_format") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Picture type",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PdfImageFormat.entries.forEach { fmt ->
                                    item(key = "fmt_${fmt.name}") {
                                        JupitorxFilterPill(
                                            label = if (fmt == PdfImageFormat.JPG) "JPG (Smaller)" else "PNG (Sharpest)",
                                            selected = format == fmt,
                                            accentColor = colors.accent,
                                            onClick = { format = fmt }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "pdf2img_pages") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Pages to save",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item(key = "all_pages") {
                                    JupitorxFilterPill(
                                        label = "All pages",
                                        selected = exportAll,
                                        accentColor = colors.accent,
                                        onClick = {
                                            exportAll = true
                                            rangeError = null
                                        }
                                    )
                                }
                                item(key = "range_pages") {
                                    JupitorxFilterPill(
                                        label = "Page range",
                                        selected = !exportAll,
                                        accentColor = colors.accent,
                                        onClick = { exportAll = false }
                                    )
                                }
                            }

                            if (!exportAll) {
                                OutlinedTextField(
                                    value = rangeInput,
                                    onValueChange = { raw ->
                                        rangeInput = raw
                                        if (totalPages > 0) {
                                            val parsed = PdfToolsEngine.parsePageRanges(raw, totalPages)
                                            rangeError = parsed.exceptionOrNull()?.message
                                        }
                                    },
                                    label = { Text("Pages (e.g. 1-3, 5)", style = JupitorxTextStyles.FileDetail) },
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
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Exporting ${pagesToExport.size} page${if (pagesToExport.size == 1) "" else "s"}…",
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
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 22.dp, vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1F9D63).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Completed",
                                        tint = Color(0xFF1F9D63),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "${out.files.size} ${out.format.label} image${if (out.files.size == 1) "" else "s"} ready",
                                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 21.sp),
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Total size: ${formatFileSize(out.totalSizeBytes)}",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = colors.textSecondary
                                )

                                Spacer(modifier = Modifier.height(16.dp))
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(items = out.files.take(12), key = { it.absolutePath }) { imgFile ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, colors.cardBorder),
                                            modifier = Modifier
                                                .size(width = 68.dp, height = 92.dp)
                                                .aspectRatio(0.74f)
                                        ) {
                                            AsyncImage(
                                                model = imgFile,
                                                contentDescription = imgFile.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }

                                if (savedGalleryStatus != null) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = savedGalleryStatus.orEmpty(),
                                        style = JupitorxTextStyles.ShortcutLabel,
                                        color = colors.accent,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(modifier = Modifier.height(20.dp))
                                JupitorxPrimaryButton(
                                    text = if (isSavingGallery) "Saving…"
                                    else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Save to Pictures/Jupitorx"
                                    else "Save to folder",
                                    icon = Icons.Rounded.SaveAlt,
                                    enabled = !isSavingGallery,
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            isSavingGallery = true
                                            scope.launch {
                                                val res = PdfToolsEngine.saveImagesToDeviceGallery(context, out)
                                                isSavingGallery = false
                                                res.fold(
                                                    onSuccess = { count ->
                                                        savedGalleryStatus = "Saved $count image${if (count == 1) "" else "s"} to Pictures/Jupitorx"
                                                    },
                                                    onFailure = { err ->
                                                        savedGalleryStatus = err.message ?: "Could not save images."
                                                    }
                                                )
                                            }
                                        } else {
                                            safFolderSaveLauncher.launch(null)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pdf2img_save_gallery")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    JupitorxSecondaryButton(
                                        text = "Share images",
                                        icon = Icons.Rounded.Share,
                                        onClick = { PdfToolsEngine.shareImageFiles(context, out) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pdf2img_share")
                                    )
                                    JupitorxTextButton(
                                        text = "Done",
                                        onClick = onDone,
                                        contentColor = colors.textSecondary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("pdf2img_done")
                                    )
                                }
                            }
                        }
                    }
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
            title = "Choose a PDF to export",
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
