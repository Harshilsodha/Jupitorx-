package com.example.ui.screens.pdftools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.data.pdf.WatermarkPosition
import com.example.data.pdf.WatermarkSpec
import com.example.ui.components.JupitorxCard
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class WatermarkPageScope(val label: String) {
    ALL("All pages"),
    FIRST("First page"),
    ODD("Odd"),
    EVEN("Even"),
    CUSTOM("Custom")
}

private val WatermarkPresets = listOf("CONFIDENTIAL", "DRAFT", "COPY", "SAMPLE", "APPROVED")

private val WatermarkColors = listOf(
    0xFF64748B.toInt() to "Slate",
    0xFFDC2626.toInt() to "Crimson",
    0xFF1D4ED8.toInt() to "Royal Blue",
    0xFF047857.toInt() to "Emerald",
    0xFFD97706.toInt() to "Amber",
    0xFF111827.toInt() to "Charcoal"
)

private val WatermarkAngles = listOf(-45f, -30f, 0f, 30f, 90f)

/**
 * Offline Watermark PDF tool with real WYSIWYG preview powered by PdfToolsEngine.renderWatermarkBitmap.
 */
@Composable
fun PdfWatermarkToolScreen(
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
    val colors = JupitorxTheme.colors

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var totalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    var outputName by remember { mutableStateOf("Jupitorx_Watermarked") }

    var watermarkText by remember { mutableStateOf("CONFIDENTIAL") }
    var position by remember { mutableStateOf(WatermarkPosition.CENTER) }
    var colorArgb by remember { mutableIntStateOf(WatermarkColors.first().first) }
    var opacity by remember { mutableFloatStateOf(0.24f) }
    var fontSizePt by remember { mutableFloatStateOf(44f) }
    var rotationDeg by remember { mutableFloatStateOf(-35f) }
    var pageScope by remember { mutableStateOf(WatermarkPageScope.ALL) }
    var customRangeText by remember { mutableStateOf("") }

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
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_watermarked"
        totalPages = 0
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first before adding a watermark."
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
        if (uri != null) loadPdf(uri, resolvePickedFileName(context, uri))
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) saveCopyWithFeedback(context, scope, out.file, destUri)
    }

    val parsedCustomRange = remember(customRangeText, totalPages, pageScope) {
        if (pageScope != WatermarkPageScope.CUSTOM || totalPages <= 0) {
            null
        } else {
            PdfToolsEngine.parsePageRanges(customRangeText, totalPages)
        }
    }

    val targetPages = remember(pageScope, totalPages, parsedCustomRange) {
        when {
            totalPages <= 0 -> emptyList()
            pageScope == WatermarkPageScope.ALL -> (1..totalPages).toList()
            pageScope == WatermarkPageScope.FIRST -> listOf(1)
            pageScope == WatermarkPageScope.ODD -> (1..totalPages).filter { it % 2 == 1 }
            pageScope == WatermarkPageScope.EVEN -> (1..totalPages).filter { it % 2 == 0 }.ifEmpty { listOf(1) }
            else -> parsedCustomRange?.getOrNull().orEmpty()
        }
    }

    val previewSpec = remember(watermarkText, colorArgb, opacity, fontSizePt, rotationDeg, position) {
        WatermarkSpec(
            text = watermarkText.trim(),
            colorArgb = colorArgb,
            opacity = opacity,
            fontSizePt = fontSizePt,
            rotationDeg = rotationDeg,
            position = position
        )
    }

    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(previewSpec) {
        if (previewSpec.text.isBlank()) {
            previewBitmap = null
        } else {
            val bmp = withContext(Dispatchers.Default) {
                runCatching {
                    PdfToolsEngine.renderWatermarkBitmap(
                        context = context,
                        spec = previewSpec,
                        pageWidthPx = 480,
                        pageHeightPx = 678
                    )
                }.getOrNull()
            }
            previewBitmap = bmp
        }
    }

    val canApply = sourceUri != null && watermarkText.isNotBlank() && targetPages.isNotEmpty()

    PdfToolScaffold(
        title = "Watermark PDF",
        subtitle = "Stamp text across pages offline",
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
                    text = "Add watermark",
                    icon = Icons.Rounded.AutoFixHigh,
                    enabled = canApply,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        val spec = previewSpec.copy(pages1Indexed = targetPages)
                        step = PdfToolStep.PROCESSING
                        progress = 0.08f
                        statusText = "Preparing watermark…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.watermarkPdf(
                                context = context,
                                sourceUri = uri,
                                spec = spec,
                                outputName = outputName.ifBlank { "Jupitorx_Watermarked" },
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
                                            ?: "Could not watermark this PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watermark_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to watermark",
                    description = "Add a diagonal, tiled, header, or footer text watermark while keeping your original file untouched.",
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
                        bottom = 28.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "wm_source") {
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

                    // Live WYSIWYG preview card
                    val uri = sourceUri
                    if (uri != null) {
                        item(key = "wm_preview") {
                            JupitorxCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Live preview",
                                        style = JupitorxTextStyles.SubSectionTitle.copy(fontSize = 15.sp),
                                        color = colors.textPrimary,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.68f)
                                            .aspectRatio(0.707f)
                                            .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                                            .background(Color.White)
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(JupitorxRadius.PdfPage))
                                    ) {
                                        PdfPageThumb(
                                            uri = uri,
                                            pageIndex = ((targetPages.firstOrNull() ?: 1) - 1).coerceAtLeast(0),
                                            maxEdgePx = 480,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        val bmp = previewBitmap
                                        if (bmp != null && !bmp.isRecycled) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Watermark preview",
                                                contentScale = ContentScale.FillBounds,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "wm_text_and_presets") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = watermarkText,
                                onValueChange = { watermarkText = it },
                                label = { Text("Watermark text", style = JupitorxTextStyles.FileDetail) },
                                maxLines = 2,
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
                                    .testTag("watermark_text_input")
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WatermarkPresets.forEach { preset ->
                                    val selected = watermarkText.trim().equals(preset, ignoreCase = true)
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colors.softAccent else colors.card,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) colors.accent else colors.cardBorder
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { watermarkText = preset }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Text(
                                                text = preset,
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                color = if (selected) colors.accent else colors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "wm_style") {
                        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Position",
                                    style = JupitorxTextStyles.SubSectionTitle.copy(fontSize = 15.sp),
                                    color = colors.textPrimary
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WatermarkPosition.entries.forEach { pos ->
                                        val selected = position == pos
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) colors.accent else colors.subtleChipSurface,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    position = pos
                                                    if (pos == WatermarkPosition.TOP || pos == WatermarkPosition.BOTTOM) {
                                                        rotationDeg = 0f
                                                    } else if (rotationDeg == 0f) {
                                                        rotationDeg = -35f
                                                    }
                                                }
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 14.dp)
                                            ) {
                                                Text(
                                                    text = pos.label,
                                                    fontFamily = ManropeFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp,
                                                    color = if (selected) colors.onAccent else colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                }

                                // Color swatches
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    WatermarkColors.forEach { (argb, label) ->
                                        val selected = colorArgb == argb
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { colorArgb = argb }
                                                .semantics { contentDescription = label },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(argb))
                                                    .border(
                                                        width = if (selected) 2.5.dp else 1.dp,
                                                        color = if (selected) colors.accent else Color.Black.copy(alpha = 0.15f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Opacity slider
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Opacity",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = "${(opacity * 100f).roundToInt()}%",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.accent
                                        )
                                    }
                                    Slider(
                                        value = opacity,
                                        onValueChange = { opacity = it },
                                        valueRange = 0.08f..0.75f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = colors.accent,
                                            activeTrackColor = colors.accent
                                        ),
                                        modifier = Modifier.testTag("watermark_opacity_slider")
                                    )
                                }

                                // Font size slider
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Size",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = "${fontSizePt.roundToInt()} pt",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.accent
                                        )
                                    }
                                    Slider(
                                        value = fontSizePt,
                                        onValueChange = { fontSizePt = it },
                                        valueRange = 18f..96f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = colors.accent,
                                            activeTrackColor = colors.accent
                                        ),
                                        modifier = Modifier.testTag("watermark_size_slider")
                                    )
                                }

                                // Angle presets
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Angle",
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        WatermarkAngles.forEach { angle ->
                                            val selected = rotationDeg.roundToInt() == angle.roundToInt()
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) colors.softAccent else colors.subtleChipSurface,
                                                border = if (selected) BorderStroke(1.dp, colors.accent) else null,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .clip(CircleShape)
                                                    .clickable { rotationDeg = angle }
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(horizontal = 14.dp)
                                                ) {
                                                    Text(
                                                        text = "${angle.roundToInt()}°",
                                                        fontFamily = ManropeFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.sp,
                                                        color = if (selected) colors.accent else colors.textPrimary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "wm_page_scope") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Apply to pages",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WatermarkPageScope.entries.forEach { scopeOpt ->
                                    val selected = pageScope == scopeOpt
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colors.accent else colors.card,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) colors.accent else colors.cardBorder
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { pageScope = scopeOpt }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Text(
                                                text = scopeOpt.label,
                                                fontFamily = ManropeFontFamily,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = if (selected) colors.onAccent else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            if (pageScope == WatermarkPageScope.CUSTOM) {
                                val err = parsedCustomRange?.exceptionOrNull()?.message
                                OutlinedTextField(
                                    value = customRangeText,
                                    onValueChange = { customRangeText = it },
                                    label = { Text("Pages (e.g. 1, 3-5)", style = JupitorxTextStyles.FileDetail) },
                                    singleLine = true,
                                    isError = customRangeText.isNotBlank() && err != null,
                                    supportingText = if (customRangeText.isNotBlank() && err != null) {
                                        { Text(err, color = FilePdfColor, style = JupitorxTextStyles.ShortcutLabel) }
                                    } else null,
                                    shape = RoundedCornerShape(14.dp),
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

                    item(key = "wm_output_name") {
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New watermarked file name"
                        )
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Adding watermark…",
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
                        headline = "Watermarked PDF is ready",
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
            title = "Choose a PDF to watermark",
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
