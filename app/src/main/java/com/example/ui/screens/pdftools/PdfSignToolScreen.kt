package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.data.pdf.SignatureSpec
import com.example.ui.components.JupitorxCard
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SignatureInputMode(val label: String) {
    DRAW("Draw"),
    TYPE("Type")
}

private enum class SignPageScope(val label: String) {
    LAST("Last page"),
    FIRST("First page"),
    ALL("All pages"),
    CUSTOM("Custom")
}

private val SignatureInkColors = listOf(
    0xFF111827.toInt() to "Ink Black",
    0xFF1D4ED8.toInt() to "Royal Blue",
    0xFFB91C1C.toInt() to "Crimson",
    0xFF047857.toInt() to "Forest Green"
)

private val SignatureStrokeWidths = listOf(
    0.009f to "Fine",
    0.014f to "Medium",
    0.022f to "Bold"
)

/**
 * Offline Sign PDF tool: draw or type a signature, drag it directly over the target page preview,
 * choose page scope, and save a brand-new signed PDF copy without modifying the original.
 */
@Composable
fun PdfSignToolScreen(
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
    var outputName by remember { mutableStateOf("Jupitorx_Signed") }

    var inputMode by remember { mutableStateOf(SignatureInputMode.DRAW) }
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var typedName by remember { mutableStateOf("") }
    var inkColorArgb by remember { mutableIntStateOf(SignatureInkColors.first().first) }
    var strokeWidthNorm by remember { mutableFloatStateOf(SignatureStrokeWidths[1].first) }

    var pageScope by remember { mutableStateOf(SignPageScope.LAST) }
    var customRangeText by remember { mutableStateOf("") }

    var normX by remember { mutableFloatStateOf(0.50f) }
    var normY by remember { mutableFloatStateOf(0.76f) }
    var normWidth by remember { mutableFloatStateOf(0.38f) }
    val sigAspectRatio = 2.6f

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
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_signed"
        totalPages = 0
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is password-protected. Unlock it first before adding a signature."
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
        if (pageScope != SignPageScope.CUSTOM || totalPages <= 0) {
            null
        } else {
            PdfToolsEngine.parsePageRanges(customRangeText, totalPages)
        }
    }

    val hasSignature = when (inputMode) {
        SignatureInputMode.DRAW -> strokes.isNotEmpty()
        SignatureInputMode.TYPE -> typedName.isNotBlank()
    }

    val targetPages = remember(pageScope, totalPages, parsedCustomRange) {
        when {
            totalPages <= 0 -> emptyList()
            pageScope == SignPageScope.LAST -> listOf(totalPages)
            pageScope == SignPageScope.FIRST -> listOf(1)
            pageScope == SignPageScope.ALL -> (1..totalPages).toList()
            else -> parsedCustomRange?.getOrNull().orEmpty()
        }
    }

    val previewPageIndex = remember(targetPages, totalPages) {
        ((targetPages.firstOrNull() ?: totalPages.coerceAtLeast(1)) - 1).coerceAtLeast(0)
    }

    val canSign = sourceUri != null && hasSignature && targetPages.isNotEmpty()

    PdfToolScaffold(
        title = "Sign PDF",
        subtitle = "Draw or type your signature offline",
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
                    text = if (targetPages.size > 1) "Sign ${targetPages.size} pages" else "Sign PDF",
                    icon = Icons.Rounded.Draw,
                    enabled = canSign,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        val spec = SignatureSpec(
                            strokes = if (inputMode == SignatureInputMode.DRAW) strokes.toList() else emptyList(),
                            typedText = if (inputMode == SignatureInputMode.TYPE) typedName.trim() else "",
                            colorArgb = inkColorArgb,
                            strokeWidthNorm = strokeWidthNorm,
                            pages1Indexed = targetPages,
                            normX = normX,
                            normY = normY,
                            normWidth = normWidth,
                            aspectRatio = sigAspectRatio
                        )
                        step = PdfToolStep.PROCESSING
                        progress = 0.08f
                        statusText = "Preparing signature…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.signPdf(
                                context = context,
                                sourceUri = uri,
                                spec = spec,
                                outputName = outputName.ifBlank { "Jupitorx_Signed" },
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
                                            ?: "Could not sign this PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to sign",
                    description = "Draw or type your signature, place it directly on any page, and save a signed copy offline.",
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
                    item(key = "sign_source") {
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

                    item(key = "sign_mode_selector") {
                        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Segmented Draw / Type pill
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .background(colors.subtleChipSurface)
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SignatureInputMode.entries.forEach { mode ->
                                        val selected = inputMode == mode
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) colors.card else Color.Transparent,
                                            shadowElevation = if (selected) 2.dp else 0.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(CircleShape)
                                                .clickable { inputMode = mode }
                                                .testTag("sign_mode_${mode.name.lowercase()}")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = if (mode == SignatureInputMode.DRAW) {
                                                        Icons.Rounded.Draw
                                                    } else {
                                                        Icons.Rounded.Keyboard
                                                    },
                                                    contentDescription = null,
                                                    tint = if (selected) colors.accent else colors.textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = mode.label,
                                                    fontFamily = ManropeFontFamily,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 14.sp,
                                                    color = if (selected) colors.textPrimary else colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }

                                if (inputMode == SignatureInputMode.DRAW) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(sigAspectRatio)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Color(0xFFFAFBFD))
                                                .border(1.dp, Color(0xFFD5DCE8), RoundedCornerShape(16.dp))
                                                .pointerInput(inkColorArgb, strokeWidthNorm) {
                                                    detectDragGestures(
                                                        onDragStart = { offset ->
                                                            val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                            val ny = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                                            activeStroke = listOf(nx to ny)
                                                        },
                                                        onDrag = { change, _ ->
                                                            change.consume()
                                                            val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                            val ny = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                                            activeStroke = activeStroke + (nx to ny)
                                                        },
                                                        onDragEnd = {
                                                            if (activeStroke.isNotEmpty()) {
                                                                strokes.add(activeStroke)
                                                            }
                                                            activeStroke = emptyList()
                                                        },
                                                        onDragCancel = {
                                                            activeStroke = emptyList()
                                                        }
                                                    )
                                                }
                                                .testTag("sign_draw_pad")
                                        ) {
                                            // Subtle baseline guide
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .padding(horizontal = 24.dp, vertical = 28.dp)
                                                    .fillMaxWidth()
                                                    .height(1.dp)
                                                    .background(Color(0xFFD1D5DB))
                                            )
                                            if (strokes.isEmpty() && activeStroke.isEmpty()) {
                                                Text(
                                                    text = "Draw your signature here",
                                                    fontFamily = ManropeFontFamily,
                                                    fontSize = 14.sp,
                                                    color = Color(0xFF94A3B8),
                                                    modifier = Modifier.align(Alignment.Center)
                                                )
                                            }
                                            SignatureStrokesCanvas(
                                                strokes = strokes,
                                                activeStroke = activeStroke,
                                                inkColor = Color(inkColorArgb),
                                                strokeWidthNorm = strokeWidthNorm,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            // Stroke width chips
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                SignatureStrokeWidths.forEach { (wNorm, label) ->
                                                    val selected = strokeWidthNorm == wNorm
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (selected) colors.softAccent else colors.subtleChipSurface,
                                                        border = if (selected) BorderStroke(1.dp, colors.accent) else null,
                                                        modifier = Modifier
                                                            .heightIn(min = 48.dp)
                                                            .clip(CircleShape)
                                                            .clickable { strokeWidthNorm = wNorm }
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.padding(horizontal = 12.dp)
                                                        ) {
                                                            Text(
                                                                text = label,
                                                                fontFamily = ManropeFontFamily,
                                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                fontSize = 12.sp,
                                                                color = if (selected) colors.accent else colors.textSecondary
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex)
                                                    },
                                                    enabled = strokes.isNotEmpty(),
                                                    modifier = Modifier
                                                        .semantics { contentDescription = "Undo last stroke" }
                                                        .testTag("sign_undo_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                                                        contentDescription = null,
                                                        tint = if (strokes.isNotEmpty()) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        strokes.clear()
                                                        activeStroke = emptyList()
                                                    },
                                                    enabled = strokes.isNotEmpty(),
                                                    modifier = Modifier
                                                        .semantics { contentDescription = "Clear signature" }
                                                        .testTag("sign_clear_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = if (strokes.isNotEmpty()) FilePdfColor else colors.textSecondary.copy(alpha = 0.35f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = typedName,
                                            onValueChange = { typedName = it },
                                            label = { Text("Type your name", style = JupitorxTextStyles.FileDetail) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = colors.accent,
                                                unfocusedBorderColor = colors.cardBorder,
                                                focusedTextColor = colors.textPrimary,
                                                unfocusedTextColor = colors.textPrimary
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("sign_type_input")
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(92.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Color(0xFFFAFBFD))
                                                .border(1.dp, Color(0xFFD5DCE8), RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = typedName.ifBlank { "Your Signature" },
                                                fontFamily = NewsreaderFontFamily,
                                                fontStyle = FontStyle.Italic,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 30.sp,
                                                color = if (typedName.isBlank()) Color(0xFF94A3B8) else Color(inkColorArgb),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }

                                // Ink color swatches
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Ink",
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                    SignatureInkColors.forEach { (argb, label) ->
                                        val selected = inkColorArgb == argb
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .clickable { inkColorArgb = argb }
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
                            }
                        }
                    }

                    // Live draggable page placement preview
                    val uri = sourceUri
                    if (uri != null && totalPages > 0) {
                        item(key = "sign_placement_preview") {
                            JupitorxCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Drag to place (page ${previewPageIndex + 1})",
                                            style = JupitorxTextStyles.SubSectionTitle.copy(fontSize = 15.sp),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "${(normWidth * 100f).roundToInt()}%",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.accent
                                        )
                                    }

                                    BoxWithConstraints(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(0.707f)
                                            .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                                            .border(1.dp, colors.cardBorder, RoundedCornerShape(JupitorxRadius.PdfPage))
                                    ) {
                                        val density = LocalDensity.current
                                        val pageW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                                        val pageH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                                        val sigWPx = (normWidth * pageW).coerceIn(48f, pageW * 0.85f)
                                        val sigHPx = (sigWPx / sigAspectRatio).coerceAtMost(pageH * 0.45f)
                                        val clampedX = normX.coerceIn(0f, (1f - sigWPx / pageW).coerceAtLeast(0f))
                                        val clampedY = normY.coerceIn(0f, (1f - sigHPx / pageH).coerceAtLeast(0f))

                                        PdfPageThumb(
                                            uri = uri,
                                            pageIndex = previewPageIndex,
                                            maxEdgePx = 640,
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        val sigW = with(density) { sigWPx.toDp() }
                                        val sigH = with(density) { sigHPx.toDp() }

                                        Box(
                                            modifier = Modifier
                                                .offset {
                                                    IntOffset(
                                                        x = (clampedX * pageW).roundToInt(),
                                                        y = (clampedY * pageH).roundToInt()
                                                    )
                                                }
                                                .size(width = sigW, height = sigH)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.accent.copy(alpha = 0.08f))
                                                .border(
                                                    width = 1.5.dp,
                                                    color = colors.accent.copy(alpha = 0.78f),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .pointerInput(pageW, pageH, sigWPx, sigHPx) {
                                                    detectDragGestures { change, dragAmount ->
                                                        change.consume()
                                                        val maxNx = (1f - sigWPx / pageW).coerceAtLeast(0f)
                                                        val maxNy = (1f - sigHPx / pageH).coerceAtLeast(0f)
                                                        normX = (normX + dragAmount.x / pageW).coerceIn(0f, maxNx)
                                                        normY = (normY + dragAmount.y / pageH).coerceIn(0f, maxNy)
                                                    }
                                                }
                                                .testTag("sign_placement_box"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            when {
                                                inputMode == SignatureInputMode.DRAW && strokes.isNotEmpty() -> {
                                                    SignatureStrokesCanvas(
                                                        strokes = strokes,
                                                        activeStroke = emptyList(),
                                                        inkColor = Color(inkColorArgb),
                                                        strokeWidthNorm = strokeWidthNorm,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                inputMode == SignatureInputMode.TYPE && typedName.isNotBlank() -> {
                                                    Text(
                                                        text = typedName.trim(),
                                                        fontFamily = NewsreaderFontFamily,
                                                        fontStyle = FontStyle.Italic,
                                                        fontSize = 16.sp,
                                                        color = Color(inkColorArgb),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    )
                                                }
                                                else -> {
                                                    Text(
                                                        text = "Signature",
                                                        fontFamily = ManropeFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 11.sp,
                                                        color = colors.accent,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Slider(
                                        value = normWidth,
                                        onValueChange = { next ->
                                            normWidth = next.coerceIn(0.18f, 0.65f)
                                            normX = normX.coerceIn(0f, (1f - normWidth).coerceAtLeast(0f))
                                        },
                                        valueRange = 0.18f..0.65f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = colors.accent,
                                            activeTrackColor = colors.accent
                                        ),
                                        modifier = Modifier.testTag("sign_size_slider")
                                    )
                                }
                            }
                        }
                    }

                    item(key = "sign_page_scope") {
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
                                SignPageScope.entries.forEach { scopeOpt ->
                                    val selected = pageScope == scopeOpt
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colors.accent else colors.card,
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (selected) colors.accent else colors.cardBorder
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .clickable { pageScope = scopeOpt }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 16.dp)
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
                            if (pageScope == SignPageScope.CUSTOM) {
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

                    item(key = "sign_output_name") {
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New signed file name"
                        )
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Signing PDF…",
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
                        headline = "Signed PDF is ready",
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
            title = "Choose a PDF to sign",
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
private fun SignatureStrokesCanvas(
    strokes: List<List<Pair<Float, Float>>>,
    activeStroke: List<Pair<Float, Float>>,
    inkColor: Color,
    strokeWidthNorm: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = (strokeWidthNorm * size.width).coerceIn(2f, 22f)
        val drawOne: (List<Pair<Float, Float>>) -> Unit = { pts ->
            if (pts.size == 1) {
                val pt = pts.first()
                drawCircle(
                    color = inkColor,
                    radius = strokePx * 0.5f,
                    center = androidx.compose.ui.geometry.Offset(pt.first * size.width, pt.second * size.height)
                )
            } else if (pts.size >= 2) {
                val path = Path().apply {
                    moveTo(pts.first().first * size.width, pts.first().second * size.height)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val curr = pts[i]
                        val midX = ((prev.first + curr.first) * 0.5f) * size.width
                        val midY = ((prev.second + curr.second) * 0.5f) * size.height
                        quadraticTo(prev.first * size.width, prev.second * size.height, midX, midY)
                    }
                    lineTo(pts.last().first * size.width, pts.last().second * size.height)
                }
                drawPath(
                    path = path,
                    color = inkColor,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
        strokes.forEach(drawOne)
        if (activeStroke.isNotEmpty()) drawOne(activeStroke)
    }
}
