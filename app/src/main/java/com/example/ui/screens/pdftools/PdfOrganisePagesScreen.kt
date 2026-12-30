package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.OrganisePageSpec
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class OrganisePageItem(
    val uid: String,
    val originalIndex0: Int,
    val rotationDeg: Int = 0
)

/**
 * Offline Organise Pages tool: 3-column thumbnail grid to select, rotate, reorder,
 * or remove pages and save a brand-new PDF copy.
 */
@Composable
fun PdfOrganisePagesScreen(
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
    var totalOriginalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    val pages = remember { mutableStateListOf<OrganisePageItem>() }
    var selectedUids by remember { mutableStateOf(emptySet<String>()) }
    var outputName by remember { mutableStateOf("Jupitorx_Organised") }

    var step by remember { mutableStateOf(if (initialDocument != null) PdfToolStep.CONFIGURE else PdfToolStep.PICK) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing PDF…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val resetPagesFromCount: (Int) -> Unit = { count ->
        pages.clear()
        for (i in 0 until count) {
            pages.add(OrganisePageItem(uid = "pg_$i", originalIndex0 = i, rotationDeg = 0))
        }
        selectedUids = emptySet()
    }

    val loadPdf: (Uri, String) -> Unit = { uri, name ->
        sourceUri = uri
        sourceName = name
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_edited"
        totalOriginalPages = 0
        pages.clear()
        selectedUids = emptySet()
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalOriginalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                    resetPagesFromCount(info.pageCount)
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first to organise pages."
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

    val hasSelection = selectedUids.isNotEmpty()
    val singleSelectedIndex = if (selectedUids.size == 1) {
        pages.indexOfFirst { it.uid in selectedUids }
    } else -1

    PdfToolScaffold(
        title = "Organise pages",
        subtitle = if (step == PdfToolStep.CONFIGURE && pages.isNotEmpty()) {
            "${pages.size} page${if (pages.size == 1) "" else "s"} in new PDF" +
                if (selectedUids.isNotEmpty()) " • ${selectedUids.size} selected" else ""
        } else {
            "Reorder, rotate or remove pages offline"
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
                    text = if (pages.isEmpty()) "Keep at least 1 page"
                    else "Save ${pages.size} page${if (pages.size == 1) "" else "s"} as new PDF",
                    icon = Icons.Rounded.GridView,
                    enabled = sourceUri != null && pages.isNotEmpty(),
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        val specs = pages.map {
                            OrganisePageSpec(
                                sourcePageIndex0 = it.originalIndex0,
                                rotationDeltaDeg = it.rotationDeg
                            )
                        }
                        step = PdfToolStep.PROCESSING
                        progress = 0.05f
                        statusText = "Rebuilding pages…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.organisePagesPdf(
                                context = context,
                                sourceUri = uri,
                                pageSpecs = specs,
                                outputName = outputName.ifBlank { "Jupitorx_Organised" },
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
                                            ?: "Could not save organised PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("organise_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to organise",
                    description = "Tap pages in the 3-column grid to rotate 90°, change page order, or delete unwanted pages before saving a new copy.",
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
                    item(span = { GridItemSpan(maxLineSpan) }, key = "organise_source") {
                        PdfSelectedSourceCard(
                            fileName = sourceName,
                            metaText = buildString {
                                if (totalOriginalPages > 0) append("$totalOriginalPages original pages")
                                else append("Loading pages…")
                                if (sourceSizeBytes > 0L) append(" • ${formatFileSize(sourceSizeBytes)}")
                            },
                            onChangeClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                        )
                    }

                    item(span = { GridItemSpan(maxLineSpan) }, key = "organise_actions") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (hasSelection) {
                                    "Actions for selected page${if (selectedUids.size == 1) "" else "s"}"
                                } else {
                                    "Tap any page below to select it for rotate, move, or remove."
                                },
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary
                            )

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item(key = "act_rotate") {
                                    OrganiseActionChip(
                                        icon = Icons.AutoMirrored.Rounded.RotateRight,
                                        label = "Rotate 90°",
                                        enabled = hasSelection,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            for (i in pages.indices) {
                                                if (pages[i].uid in selectedUids) {
                                                    pages[i] = pages[i].copy(rotationDeg = (pages[i].rotationDeg + 90) % 360)
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("organise_rotate")
                                    )
                                }
                                item(key = "act_left") {
                                    OrganiseActionChip(
                                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                                        label = "Earlier",
                                        enabled = singleSelectedIndex > 0,
                                        onClick = {
                                            val idx = singleSelectedIndex
                                            if (idx > 0) {
                                                val item = pages.removeAt(idx)
                                                pages.add(idx - 1, item)
                                            }
                                        },
                                        modifier = Modifier.testTag("organise_earlier")
                                    )
                                }
                                item(key = "act_right") {
                                    OrganiseActionChip(
                                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                        label = "Later",
                                        enabled = singleSelectedIndex in 0 until pages.lastIndex,
                                        onClick = {
                                            val idx = singleSelectedIndex
                                            if (idx in 0 until pages.lastIndex) {
                                                val item = pages.removeAt(idx)
                                                pages.add(idx + 1, item)
                                            }
                                        },
                                        modifier = Modifier.testTag("organise_later")
                                    )
                                }
                                item(key = "act_delete") {
                                    OrganiseActionChip(
                                        icon = Icons.Rounded.DeleteOutline,
                                        label = "Remove",
                                        enabled = hasSelection && pages.size > selectedUids.size,
                                        tint = colors.danger,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            pages.removeAll { it.uid in selectedUids }
                                            selectedUids = emptySet()
                                        },
                                        modifier = Modifier.testTag("organise_remove")
                                    )
                                }
                                item(key = "act_reset") {
                                    OrganiseActionChip(
                                        icon = Icons.Rounded.RestartAlt,
                                        label = "Reset",
                                        enabled = totalOriginalPages > 0,
                                        onClick = { resetPagesFromCount(totalOriginalPages) },
                                        modifier = Modifier.testTag("organise_reset")
                                    )
                                }
                            }

                            OutputFileNameField(
                                value = outputName,
                                onValueChange = { outputName = it },
                                label = "New organised file name"
                            )
                        }
                    }

                    if (uri != null && pages.isNotEmpty()) {
                        itemsIndexed(
                            items = pages,
                            key = { _, item -> item.uid }
                        ) { positionIndex, item ->
                            val isSelected = item.uid in selectedUids
                            val borderColor by animateColorAsState(
                                targetValue = if (isSelected) colors.accent else colors.cardBorder,
                                animationSpec = Motion.fastSpring(reducedMotion),
                                label = "org_border_${item.uid}"
                            )
                            val animRot by animateFloatAsState(
                                targetValue = item.rotationDeg.toFloat(),
                                animationSpec = Motion.fastSpring(reducedMotion),
                                label = "org_rot_${item.uid}"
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
                                            selectedUids = if (isSelected) {
                                                selectedUids - item.uid
                                            } else {
                                                selectedUids + item.uid
                                            }
                                        }
                                        .testTag("organise_page_${positionIndex + 1}")
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        PdfPageThumb(
                                            uri = uri,
                                            pageIndex = item.originalIndex0,
                                            maxEdgePx = 260,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer { rotationZ = animRot }
                                        )
                                        if (isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(colors.accent.copy(alpha = 0.14f))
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
                                    text = buildString {
                                        append("${positionIndex + 1}")
                                        if (item.originalIndex0 != positionIndex) {
                                            append(" (was ${item.originalIndex0 + 1})")
                                        }
                                        if (item.rotationDeg != 0) {
                                            append(" • ${item.rotationDeg}°")
                                        }
                                    },
                                    fontFamily = InterFontFamily,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = if (isSelected) colors.accent else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Saving organised PDF…",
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
                        headline = "Organised PDF is ready",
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
            title = "Choose a PDF to organise",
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

@Composable
private fun OrganiseActionChip(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = JupitorxTheme.colors.textPrimary
) {
    val colors = JupitorxTheme.colors
    val contentTint = if (enabled) tint else colors.textSecondary.copy(alpha = 0.4f)
    Surface(
        shape = CircleShape,
        color = colors.card,
        border = BorderStroke(1.dp, if (enabled) colors.cardBorder else colors.cardBorder.copy(alpha = 0.45f)),
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = JupitorxTextStyles.ChipLabel,
                color = contentTint
            )
        }
    }
}
