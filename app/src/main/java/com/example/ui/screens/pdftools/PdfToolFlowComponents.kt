package com.example.ui.screens.pdftools

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DocumentEntity
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxCard
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.components.JupitorxTextButton
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.PdfToolBarPalette
import com.example.data.model.formatFileSize
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PdfToolStep {
    PICK,
    CONFIGURE,
    PROCESSING,
    RESULT,
    ERROR
}

/**
 * Shared scaffold for every PDF tool screen: frosted top bar, scrollable body,
 * and optional pinned frosted bottom bar holding the single primary action button.
 */
@Composable
fun PdfToolScaffold(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    bottomBar: (@Composable (HazeState) -> Unit)? = null,
    content: @Composable (HazeState) -> Unit
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    val barBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val barDividerColor = PdfToolBarPalette.dividerColor(isDark)
    val hazeState = rememberHazeState()

    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Tinted top bar matching the PDF viewer toolbar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = barBgBrush)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("pdf_tool_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = JupitorxTextStyles.ScreenTitle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(barDividerColor)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .hazeSource(state = hazeState)
            ) {
                content(hazeState)
            }

            if (bottomBar != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(brush = barBgBrush)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(barDividerColor)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 12.dp)
                    ) {
                        bottomBar(hazeState)
                    }
                }
            }
        }
    }
}

/**
 * Shared Step 1 picker view: lets the user pick a PDF from device storage (SAF)
 * or directly from their Jupitorx library.
 */
@Composable
fun PdfSourcePickerView(
    headline: String,
    description: String,
    deviceButtonLabel: String,
    libraryCount: Int,
    onPickFromDevice: () -> Unit,
    onPickFromLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = headline,
            style = JupitorxTextStyles.SectionTitle.copy(fontSize = 22.sp),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(modifier = Modifier.height(28.dp))
        JupitorxPrimaryButton(
            text = deviceButtonLabel,
            icon = Icons.Rounded.FolderOpen,
            onClick = onPickFromDevice,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pdf_tool_pick_device")
        )
        if (libraryCount > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            JupitorxSecondaryButton(
                text = "Choose from library ($libraryCount)",
                icon = Icons.Rounded.PictureAsPdf,
                onClick = onPickFromLibrary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_tool_pick_library")
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Processed 100% on your phone • Original files are never modified",
            style = JupitorxTextStyles.ShortcutLabel,
            color = colors.textSecondary.copy(alpha = 0.8f),
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Shared Step 3 progress card with smooth animated indicator and working Cancel action.
 */
@Composable
fun PdfProcessingView(
    title: String,
    statusText: String,
    progress: Float,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "pdf_tool_progress"
    )
    val pct = (smoothProgress * 100f).roundToInt()

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JupitorxSpacing.ScreenMargin),
        contentAlignment = Alignment.Center
    ) {
        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = title,
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                LinearProgressIndicator(
                    progress = { smoothProgress },
                    color = colors.accent,
                    trackColor = colors.accent.copy(alpha = 0.14f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "$pct%",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = colors.accent
                )
                Spacer(modifier = Modifier.height(20.dp))
                JupitorxTextButton(
                    text = "Cancel",
                    onClick = onCancel,
                    contentColor = colors.textSecondary,
                    modifier = Modifier.testTag("pdf_tool_cancel_button")
                )
            }
        }
    }
}

/**
 * Shared Step 4 result card with Open, Share, Save copy (SAF), and Done actions.
 */
@Composable
fun PdfResultView(
    headline: String,
    output: PdfToolOutput,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F9D63).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Completed",
                        tint = Color(0xFF1F9D63),
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = headline,
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 21.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.subtleChipSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PdfPageThumb(
                            uri = Uri.fromFile(output.file),
                            pageIndex = 0,
                            maxEdgePx = 220,
                            modifier = Modifier
                                .size(width = 44.dp, height = 56.dp)
                                .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = output.file.name,
                                style = JupitorxTextStyles.FileName,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (output.originalSizeBytes > 0L) {
                                    "${formatFileSize(output.originalSizeBytes)} → ${formatFileSize(output.sizeBytes)}"
                                } else {
                                    "${output.pageCount} page${if (output.pageCount == 1) "" else "s"} • ${formatFileSize(output.sizeBytes)}"
                                },
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary
                            )
                            if (output.originalSizeBytes > 0L) {
                                val savedBytes = (output.originalSizeBytes - output.sizeBytes).coerceAtLeast(0L)
                                val savedPct = ((savedBytes.toDouble() / output.originalSizeBytes.toDouble()) * 100.0).roundToInt()
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (savedPct > 0) {
                                        "Reduced by $savedPct% (${formatFileSize(savedBytes)} saved)"
                                    } else {
                                        "Already optimised • ${output.pageCount} pages"
                                    },
                                    style = JupitorxTextStyles.ShortcutLabel,
                                    color = if (savedPct > 0) Color(0xFF1F9D63) else colors.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                JupitorxPrimaryButton(
                    text = "Open PDF",
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = onOpen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_result_open")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JupitorxSecondaryButton(
                        text = "Share",
                        icon = Icons.Rounded.Share,
                        onClick = onShare,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pdf_result_share")
                    )
                    JupitorxSecondaryButton(
                        text = "Save copy",
                        icon = Icons.Rounded.SaveAlt,
                        onClick = onSaveCopy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pdf_result_save")
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                JupitorxTextButton(
                    text = "Done",
                    onClick = onDone,
                    contentColor = colors.textSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_result_done")
                )
            }
        }
    }
}

/**
 * Clear error card for locked, damaged, or unreadable PDFs.
 */
@Composable
fun PdfErrorView(
    message: String,
    isLocked: Boolean,
    primaryActionLabel: String = "Choose another file",
    onPrimaryAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val accent = if (isLocked) Color(0xFFF08C00) else FilePdfColor
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = JupitorxSpacing.ScreenMargin),
        contentAlignment = Alignment.Center
    ) {
        JupitorxCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (isLocked) "Password-protected PDF" else "Could not open PDF",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))
                JupitorxPrimaryButton(
                    text = primaryActionLabel,
                    onClick = onPrimaryAction,
                    modifier = Modifier.fillMaxWidth()
                )
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    JupitorxSecondaryButton(
                        text = secondaryActionLabel,
                        onClick = onSecondaryAction,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (onDismiss != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    JupitorxTextButton(
                        text = "Back",
                        onClick = onDismiss,
                        contentColor = colors.textSecondary
                    )
                }
            }
        }
    }
}

/**
 * Clean output filename input matching Jupitorx rounding and dark mode tokens.
 */
@Composable
fun OutputFileNameField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Output file name",
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = JupitorxTextStyles.FileDetail) },
        suffix = { Text(".pdf", style = JupitorxTextStyles.FileDetail, color = colors.textSecondary) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.cardBorder,
            focusedContainerColor = colors.card,
            unfocusedContainerColor = colors.card,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.textSecondary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/**
 * Asynchronous single-page PDF thumbnail backed by the mutex-protected [PdfThumbnailRenderer].
 */
@Composable
fun PdfPageThumb(
    uri: Uri,
    pageIndex: Int,
    maxEdgePx: Int = 280,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val key = "${uri}|$pageIndex|$maxEdgePx"
    var bitmap by remember(key) {
        mutableStateOf<Bitmap?>(PdfThumbnailRenderer.getCached(uri.toString(), pageIndex, maxEdgePx))
    }

    LaunchedEffect(key) {
        if (bitmap == null || bitmap?.isRecycled == true) {
            bitmap = PdfThumbnailRenderer.renderPage(context, uri, pageIndex, maxEdgePx)
        }
    }

    val bmp = bitmap
    Box(
        modifier = modifier
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1} preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(JupitorxTheme.colors.subtleChipSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    tint = FilePdfColor.copy(alpha = 0.55f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Reusable modal bottom sheet to pick 1 or multiple PDFs from the user's Jupitorx library.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfLibraryPickerSheet(
    title: String,
    documents: List<DocumentEntity>,
    multiSelect: Boolean,
    alreadySelectedUris: Set<String> = emptySet(),
    onConfirm: (List<DocumentEntity>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var checkedIds by remember { mutableStateOf(emptySet<Long>()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = JupitorxRadius.SheetTopShape,
        containerColor = colors.sheetSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary
                    )
                }
            }

            if (documents.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No PDFs in your library yet.",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    contentPadding = PaddingValues(horizontal = JupitorxSpacing.ScreenMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = documents, key = { "lib_pdf_${it.id}" }) { doc ->
                        val isAdded = doc.uriString in alreadySelectedUris
                        val isChecked = doc.id in checkedIds
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isChecked) colors.accent.copy(alpha = 0.08f) else colors.card,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isChecked) colors.accent else colors.cardBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !isAdded) {
                                    if (multiSelect) {
                                        checkedIds = if (isChecked) checkedIds - doc.id else checkedIds + doc.id
                                    } else {
                                        onConfirm(listOf(doc))
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PdfPageThumb(
                                    uri = Uri.parse(doc.uriString),
                                    pageIndex = 0,
                                    maxEdgePx = 180,
                                    modifier = Modifier
                                        .size(width = 40.dp, height = 50.dp)
                                        .clip(RoundedCornerShape(JupitorxRadius.PdfPage))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doc.displayName,
                                        style = JupitorxTextStyles.FileName,
                                        color = if (isAdded) colors.textSecondary else colors.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (doc.totalPages > 0) append("${doc.totalPages} pages • ")
                                            append(formatFileSize(doc.sizeBytes))
                                            if (isAdded) append(" • Added")
                                        },
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                }
                                if (multiSelect && !isAdded) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = {
                                            checkedIds = if (it) checkedIds + doc.id else checkedIds - doc.id
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (multiSelect) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = JupitorxSpacing.ScreenMargin, vertical = 12.dp)
                ) {
                    JupitorxPrimaryButton(
                        text = if (checkedIds.isEmpty()) "Select PDFs" else "Add ${checkedIds.size} PDF${if (checkedIds.size == 1) "" else "s"}",
                        enabled = checkedIds.isNotEmpty(),
                        onClick = {
                            val chosen = documents.filter { it.id in checkedIds }
                            onConfirm(chosen)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
fun PdfSelectedSourceCard(
    fileName: String,
    metaText: String,
    onChangeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    Surface(
        shape = JupitorxRadius.CardShape,
        color = colors.card,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = modifier.fillMaxWidth()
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
                    text = fileName,
                    style = JupitorxTextStyles.FileName,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaText,
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
            }
            JupitorxSecondaryButton(
                text = "Change",
                icon = Icons.Rounded.FolderOpen,
                onClick = onChangeClick,
                modifier = Modifier.testTag("pdf_tool_change_file")
            )
        }
    }
}

fun resolvePickedFileName(
    context: android.content.Context,
    uri: Uri,
    fallback: String = "Document.pdf"
): String {
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { fallback } ?: fallback
}

fun saveCopyWithFeedback(
    context: android.content.Context,
    scope: CoroutineScope,
    sourceFile: File,
    destinationUri: Uri
) {
    scope.launch {
        PdfToolsEngine.copyFileToSafUri(context, sourceFile, destinationUri).fold(
            onSuccess = {
                Toast.makeText(context, "Saved copy", Toast.LENGTH_SHORT).show()
            },
            onFailure = { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Could not save copy.",
                    Toast.LENGTH_LONG
                ).show()
            }
        )
    }
}
