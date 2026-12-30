package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.pdf.PdfPageSizePreset
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxFilterPill
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private data class PickedImageEntry(
    val id: String,
    val uri: Uri,
    val name: String
)

/**
 * Offline Images-to-PDF converter powered by the zero-permission Android Photo Picker
 * ([ActivityResultContracts.PickMultipleVisualMedia]) and [android.graphics.pdf.PdfDocument].
 */
@Composable
fun PdfImagesToPdfScreen(
    onOpenOutput: (PdfToolOutput) -> Unit,
    onRegisterOutput: (PdfToolOutput) -> Unit,
    onShareOutput: (PdfToolOutput) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JupitorxTheme.colors

    val images = remember { mutableStateListOf<PickedImageEntry>() }
    var idCounter by remember { mutableIntStateOf(0) }
    var pageSizePreset by remember { mutableStateOf(PdfPageSizePreset.A4) }
    var outputName by remember { mutableStateOf("Jupitorx_Photos") }

    var step by remember { mutableStateOf(PdfToolStep.PICK) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing images…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                images.add(
                    PickedImageEntry(
                        id = "${uri}_${idCounter++}",
                        uri = uri,
                        name = resolvePickedFileName(context, uri, fallback = "Photo ${images.size + 1}")
                    )
                )
            }
            step = PdfToolStep.CONFIGURE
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

    val launchPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    PdfToolScaffold(
        title = "Images to PDF",
        subtitle = if (step == PdfToolStep.CONFIGURE && images.isNotEmpty()) {
            "${images.size} photo${if (images.size == 1) "" else "s"} selected"
        } else {
            "Turn photos into a clean offline PDF"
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
                    text = if (images.isEmpty()) "Pick photos first"
                    else "Create PDF (${images.size} page${if (images.size == 1) "" else "s"})",
                    icon = Icons.Rounded.PictureAsPdf,
                    enabled = images.isNotEmpty(),
                    onClick = {
                        step = PdfToolStep.PROCESSING
                        progress = 0.05f
                        statusText = "Converting photos…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.imagesToPdfOutput(
                                context = context,
                                imageUris = images.map { it.uri },
                                outputName = outputName.ifBlank { "Jupitorx_Photos" },
                                pageSizePreset = pageSizePreset,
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
                                        errorMessage = (err as? PdfToolException)?.userMessage
                                            ?: err.message
                                            ?: "Could not convert these photos."
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("img2pdf_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                Column(
                    modifier = Modifier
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
                            imageVector = Icons.Rounded.Collections,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Pick photos to combine",
                        style = JupitorxTextStyles.SectionTitle.copy(fontSize = 22.sp),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Select JPG or PNG photos from your gallery, reorder them, pick A4 or Original page size, and create a PDF offline.",
                        style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    JupitorxPrimaryButton(
                        text = "Pick photos from gallery",
                        icon = Icons.Rounded.AddPhotoAlternate,
                        onClick = launchPicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("img2pdf_pick_photos")
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Uses Android Photo Picker • Zero storage permissions needed",
                        style = JupitorxTextStyles.ShortcutLabel,
                        color = colors.textSecondary.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "img2pdf_page_size") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Page size",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PdfPageSizePreset.entries.forEach { preset ->
                                    item(key = "preset_${preset.name}") {
                                        JupitorxFilterPill(
                                            label = preset.label,
                                            selected = pageSizePreset == preset,
                                            accentColor = colors.accent,
                                            onClick = { pageSizePreset = preset }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "img2pdf_order_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Page order",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${images.size} selected",
                                style = JupitorxTextStyles.FileDetail,
                                color = colors.textSecondary
                            )
                        }
                    }

                    itemsIndexed(
                        items = images,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        Surface(
                            shape = JupitorxRadius.CardShape,
                            color = colors.card,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 60.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.subtleChipSurface)
                                ) {
                                    AsyncImage(
                                        model = item.uri,
                                        contentDescription = "Photo ${index + 1}",
                                        contentScale = ContentScale.Crop,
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
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = JupitorxTextStyles.FileName,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Page ${index + 1}",
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.textSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val moved = images.removeAt(index)
                                            images.add(index - 1, moved)
                                        }
                                    },
                                    enabled = index > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = "Move earlier",
                                        tint = if (index > 0) colors.textPrimary else colors.textSecondary.copy(alpha = 0.3f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < images.lastIndex) {
                                            val moved = images.removeAt(index)
                                            images.add(index + 1, moved)
                                        }
                                    },
                                    enabled = index < images.lastIndex,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = "Move later",
                                        tint = if (index < images.lastIndex) colors.textPrimary else colors.textSecondary.copy(alpha = 0.3f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        images.removeAt(index)
                                        if (images.isEmpty()) step = PdfToolStep.PICK
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove photo",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "img2pdf_add_more") {
                        JupitorxSecondaryButton(
                            text = "Add more photos",
                            icon = Icons.Rounded.AddPhotoAlternate,
                            onClick = launchPicker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("img2pdf_add_more")
                        )
                    }

                    item(key = "img2pdf_output_name") {
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New PDF file name"
                        )
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Creating PDF from ${images.size} photo${if (images.size == 1) "" else "s"}…",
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
                        headline = "PDF created from photos",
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
                    isLocked = false,
                    primaryActionLabel = "Pick photos again",
                    onPrimaryAction = {
                        step = if (images.isEmpty()) PdfToolStep.PICK else PdfToolStep.CONFIGURE
                    },
                    onDismiss = onBack
                )
            }
        }
    }
}
