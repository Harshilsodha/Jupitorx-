package com.example.ui.screens.pdftools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.pdf.PdfSignBitmapHelper
import com.example.data.pdf.SignatureAsset
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class GalleryImportStep {
    CROP,
    REMOVE_BG
}

/**
 * Reliable 2-step offline gallery signature importer:
 * - Step 1: Crop picked image cleanly (with rotate 90°, reset, and "Next" button)
 * - Step 2: Automatically removes white/paper background into a transparent PNG preview
 *   with a toggle + cleanup strength slider, then opens the Place Signature screen.
 */
@Composable
fun PdfSignatureGalleryCropScreen(
    imageUri: Uri,
    onSignatureReady: (SignatureAsset) -> Unit,
    onPickAnotherImage: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val colors = JupitorxTheme.colors
    val scope = rememberCoroutineScope()

    val isDark = colors.isDark
    val screenBg = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0A0820), Color(0xFF120F2E), Color(0xFF09071A)))
    } else {
        Brush.verticalGradient(listOf(colors.background, colors.background))
    }
    val accentBlue = Color(0xFF5B5BFF)
    val accentViolet = Color(0xFF7B4BFF)

    var step by remember(imageUri) { mutableStateOf(GalleryImportStep.CROP) }
    var sourceBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var croppedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var cleanedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }

    var isLoading by remember(imageUri) { mutableStateOf(true) }
    var isProcessingBg by remember(imageUri) { mutableStateOf(false) }
    var loadError by remember(imageUri) { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var cropLeft by remember(imageUri) { mutableFloatStateOf(0.06f) }
    var cropTop by remember(imageUri) { mutableFloatStateOf(0.12f) }
    var cropRight by remember(imageUri) { mutableFloatStateOf(0.94f) }
    var cropBottom by remember(imageUri) { mutableFloatStateOf(0.88f) }

    var removeWhiteBg by remember(imageUri) { mutableStateOf(true) }
    var bgThreshold by remember(imageUri) { mutableIntStateOf(212) }

    val handleBack: () -> Unit = {
        if (step == GalleryImportStep.REMOVE_BG) {
            step = GalleryImportStep.CROP
        } else {
            onCancel()
        }
    }

    BackHandler(onBack = handleBack)

    // Decode gallery image safely via single temp-file copy + software ARGB_8888 ImageDecoder
    LaunchedEffect(imageUri) {
        isLoading = true
        loadError = null
        sourceBitmap = null
        croppedBitmap = null
        cleanedBitmap = null
        step = GalleryImportStep.CROP
        PdfSignBitmapHelper.decodeGalleryBitmapDownscaled(context, imageUri, maxEdgePx = 1000)
            .onSuccess { bmp ->
                sourceBitmap = bmp
                isLoading = false
            }
            .onFailure { err ->
                loadError = err.message ?: "Could not load selected image."
                isLoading = false
            }
    }

    // Automatically remove white background whenever entering Step 2 or adjusting threshold
    LaunchedEffect(step, croppedBitmap, removeWhiteBg, bgThreshold) {
        if (step != GalleryImportStep.REMOVE_BG) return@LaunchedEffect
        val base = croppedBitmap ?: return@LaunchedEffect
        if (!removeWhiteBg) {
            cleanedBitmap = base
            isProcessingBg = false
            return@LaunchedEffect
        }
        isProcessingBg = true
        val processed = withContext(Dispatchers.Default) {
            runCatching { PdfSignBitmapHelper.removeWhiteBackground(base, bgThreshold) }.getOrDefault(base)
        }
        cleanedBitmap = processed
        isProcessingBg = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = PdfToolBarPalette.controlSurface(isDark),
                border = BorderStroke(1.dp, PdfToolBarPalette.controlBorder(isDark)),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = handleBack,
                    modifier = Modifier.semantics { contentDescription = "Back" }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = if (isDark) Color.White else colors.textPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (step == GalleryImportStep.CROP) "Crop Signature" else "Transparent PNG",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 20.sp),
                    color = if (isDark) Color.White else colors.textPrimary
                )
                Text(
                    text = if (step == GalleryImportStep.CROP) {
                        "Step 1 of 2 • Trim around your signature"
                    } else {
                        "Step 2 of 2 • Background removed automatically"
                    },
                    style = JupitorxTextStyles.FileDetail,
                    color = if (isDark) Color(0xFFB5B7D6) else colors.textSecondary
                )
            }
            if (step == GalleryImportStep.CROP && sourceBitmap != null) {
                Surface(
                    shape = CircleShape,
                    color = PdfToolBarPalette.controlSurface(isDark),
                    border = BorderStroke(1.dp, PdfToolBarPalette.controlBorder(isDark)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = {
                            val src = sourceBitmap ?: return@IconButton
                            scope.launch(Dispatchers.Default) {
                                val rotated = PdfSignBitmapHelper.rotateBitmap90(src)
                                sourceBitmap = rotated
                                cropLeft = 0.06f
                                cropTop = 0.12f
                                cropRight = 0.94f
                                cropBottom = 0.88f
                            }
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "Rotate image 90 degrees" }
                            .testTag("gallery_sign_rotate")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Rotate90DegreesCw,
                            contentDescription = null,
                            tint = if (isDark) Color.White else colors.textPrimary
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = PdfToolBarPalette.controlSurface(isDark),
                    border = BorderStroke(1.dp, PdfToolBarPalette.controlBorder(isDark)),
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = {
                            cropLeft = 0f
                            cropTop = 0f
                            cropRight = 1f
                            cropBottom = 1f
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "Reset crop" }
                            .testTag("gallery_sign_reset_crop")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = if (isDark) Color.White else colors.textPrimary
                        )
                    }
                }
            }
        }

        // Main preview area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = accentViolet)
                        Text(
                            text = "Loading photo…",
                            fontFamily = ManropeFontFamily,
                            fontSize = 14.sp,
                            color = if (isDark) Color(0xFFB5B7D6) else colors.textSecondary
                        )
                    }
                }

                loadError != null -> {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isDark) Color(0xFF1A1833) else colors.card,
                        border = BorderStroke(1.dp, if (isDark) Color(0xFF3C3866) else colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = FilePdfColor,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Could not open image",
                                style = JupitorxTextStyles.SectionTitle,
                                color = if (isDark) Color.White else colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = loadError.orEmpty(),
                                style = JupitorxTextStyles.FileDetail,
                                color = if (isDark) Color(0xFFB5B7D6) else colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            JupitorxPrimaryButton(
                                text = "Choose another photo",
                                icon = Icons.Rounded.PhotoLibrary,
                                onClick = onPickAnotherImage,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                step == GalleryImportStep.CROP && sourceBitmap != null -> {
                    val bmp = sourceBitmap!!
                    val imgAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                        .coerceIn(0.45f, 2.8f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(imgAspect)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.dp, accentBlue.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .pointerInput(bmp) {
                                // 0=TL,1=TR,2=BL,3=BR,4=L,5=R,6=T,7=B,8=move
                                var activeHandle = -1
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val nx = (start.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        val ny = (start.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        val thresh = 0.11f
                                        val midX = (cropLeft + cropRight) * 0.5f
                                        val midY = (cropTop + cropBottom) * 0.5f
                                        activeHandle = when {
                                            abs(nx - cropLeft) < thresh && abs(ny - cropTop) < thresh -> 0
                                            abs(nx - cropRight) < thresh && abs(ny - cropTop) < thresh -> 1
                                            abs(nx - cropLeft) < thresh && abs(ny - cropBottom) < thresh -> 2
                                            abs(nx - cropRight) < thresh && abs(ny - cropBottom) < thresh -> 3
                                            abs(nx - cropLeft) < thresh && abs(ny - midY) < thresh -> 4
                                            abs(nx - cropRight) < thresh && abs(ny - midY) < thresh -> 5
                                            abs(nx - midX) < thresh && abs(ny - cropTop) < thresh -> 6
                                            abs(nx - midX) < thresh && abs(ny - cropBottom) < thresh -> 7
                                            nx in cropLeft..cropRight && ny in cropTop..cropBottom -> 8
                                            else -> -1
                                        }
                                    },
                                    onDrag = { change, drag ->
                                        change.consume()
                                        val dx = drag.x / size.width.toFloat()
                                        val dy = drag.y / size.height.toFloat()
                                        val minSpan = 0.10f
                                        when (activeHandle) {
                                            0 -> {
                                                cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                            }
                                            1 -> {
                                                cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                            }
                                            2 -> {
                                                cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                                cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                            }
                                            3 -> {
                                                cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                                cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                            }
                                            4 -> cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minSpan)
                                            5 -> cropRight = (cropRight + dx).coerceIn(cropLeft + minSpan, 1f)
                                            6 -> cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minSpan)
                                            7 -> cropBottom = (cropBottom + dy).coerceIn(cropTop + minSpan, 1f)
                                            8 -> {
                                                val w = cropRight - cropLeft
                                                val h = cropBottom - cropTop
                                                val nl = (cropLeft + dx).coerceIn(0f, 1f - w)
                                                val nt = (cropTop + dy).coerceIn(0f, 1f - h)
                                                cropLeft = nl
                                                cropRight = nl + w
                                                cropTop = nt
                                                cropBottom = nt + h
                                            }
                                        }
                                    },
                                    onDragEnd = { activeHandle = -1 },
                                    onDragCancel = { activeHandle = -1 }
                                )
                            }
                            .testTag("gallery_sign_crop_box")
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Photo to crop",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val l = cropLeft * size.width
                            val t = cropTop * size.height
                            val r = cropRight * size.width
                            val b = cropBottom * size.height
                            val dim = Color(0x99060512)
                            drawRect(dim, Offset.Zero, Size(size.width, t))
                            drawRect(dim, Offset(0f, b), Size(size.width, size.height - b))
                            drawRect(dim, Offset(0f, t), Size(l, b - t))
                            drawRect(dim, Offset(r, t), Size(size.width - r, b - t))

                            // Crisp border + 8 handles matching Place Signature visual language
                            drawRect(
                                color = accentBlue,
                                topLeft = Offset(l, t),
                                size = Size(r - l, b - t),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            val handleR = 7.dp.toPx()
                            val midX = (l + r) * 0.5f
                            val midY = (t + b) * 0.5f
                            listOf(
                                Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b),
                                Offset(midX, t), Offset(midX, b), Offset(l, midY), Offset(r, midY)
                            ).forEach { pt ->
                                drawCircle(color = Color.White, radius = handleR, center = pt)
                                drawCircle(color = accentBlue, radius = handleR, center = pt, style = Stroke(width = 2.dp.toPx()))
                            }
                        }
                    }
                }

                step == GalleryImportStep.REMOVE_BG -> {
                    val bmp = cleanedBitmap ?: croppedBitmap
                    if (bmp != null) {
                        val imgAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                            .coerceIn(0.6f, 3.4f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(imgAspect)
                                .clip(RoundedCornerShape(18.dp))
                                .border(1.5.dp, accentBlue.copy(alpha = 0.6f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            TransparencyCheckerboardCanvas(modifier = Modifier.fillMaxSize())
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Transparent signature preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp)
                            )
                            if (isProcessingBg) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(30.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom frosted action card
        val bottomPanelShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        Surface(
            color = Color.Transparent,
            shape = bottomPanelShape,
            modifier = Modifier
                .fillMaxWidth()
                .clip(bottomPanelShape)
                .background(brush = PdfToolBarPalette.backgroundBrush(isDark), shape = bottomPanelShape)
                .border(width = 1.dp, color = PdfToolBarPalette.dividerColor(isDark), shape = bottomPanelShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (step == GalleryImportStep.CROP) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = null,
                            tint = accentViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Drag handles tightly around your signature, then tap Next to remove the background.",
                            fontFamily = ManropeFontFamily,
                            fontSize = 13.sp,
                            color = if (isDark) Color(0xFFC4C6E0) else colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        JupitorxSecondaryButton(
                            text = "Repick",
                            icon = Icons.Rounded.PhotoLibrary,
                            onClick = onPickAnotherImage,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(accentBlue, accentViolet))
                                )
                                .testTag("gallery_sign_next_button")
                        ) {
                            IconButton(
                                onClick = {
                                    val src = sourceBitmap ?: return@IconButton
                                    croppedBitmap = PdfSignBitmapHelper.cropBitmap(
                                        src,
                                        cropLeft,
                                        cropTop,
                                        cropRight,
                                        cropBottom
                                    )
                                    cleanedBitmap = null
                                    removeWhiteBg = true
                                    step = GalleryImportStep.REMOVE_BG
                                },
                                enabled = sourceBitmap != null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Next",
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = accentViolet,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Remove background",
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = if (isDark) Color.White else colors.textPrimary
                                )
                                Text(
                                    text = "Exports as a transparent PNG",
                                    style = JupitorxTextStyles.FileDetail,
                                    color = if (isDark) Color(0xFFB5B7D6) else colors.textSecondary
                                )
                            }
                        }
                        Switch(
                            checked = removeWhiteBg,
                            onCheckedChange = { removeWhiteBg = it },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accentBlue,
                                checkedThumbColor = Color.White
                            ),
                            modifier = Modifier.testTag("gallery_sign_remove_bg_switch")
                        )
                    }

                    if (removeWhiteBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Cleanup",
                                fontFamily = ManropeFontFamily,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDark) Color(0xFFC4C6E0) else colors.textSecondary
                            )
                            Slider(
                                value = bgThreshold.toFloat(),
                                onValueChange = { bgThreshold = it.roundToInt() },
                                valueRange = 155f..240f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = accentViolet,
                                    inactiveTrackColor = if (isDark) Color(0xFF2D2A52) else colors.subtleChipSurface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("gallery_sign_threshold_slider")
                            )
                            Text(
                                text = "$bgThreshold",
                                fontFamily = ManropeFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color.White else colors.textPrimary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        JupitorxSecondaryButton(
                            text = "Re-crop",
                            icon = Icons.Rounded.Crop,
                            onClick = { step = GalleryImportStep.CROP },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Transparent,
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(accentBlue, accentViolet))
                                )
                                .testTag("gallery_sign_use_button")
                        ) {
                            IconButton(
                                enabled = !isSaving && !isProcessingBg && (cleanedBitmap != null || croppedBitmap != null),
                                onClick = {
                                    val finalBmp = cleanedBitmap ?: croppedBitmap ?: return@IconButton
                                    isSaving = true
                                    scope.launch {
                                        PdfSignBitmapHelper.savePreparedSignaturePng(context, finalBmp)
                                            .onSuccess { asset ->
                                                isSaving = false
                                                onSignatureReady(asset)
                                            }
                                            .onFailure { err ->
                                                isSaving = false
                                                loadError = err.message ?: "Could not save PNG signature."
                                            }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (isSaving) "Saving PNG…" else "Use signature",
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
