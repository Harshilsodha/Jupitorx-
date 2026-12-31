package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scanner.api.CapturedScanPage
import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.ScanFilterMode
import com.example.scanner.vision.CropQuadEditorMath
import com.example.scanner.vision.PureAndroidPageProcessor
import com.example.ui.theme.ManropeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class ScanEditStep { CROP, ENHANCE }

private val EditScreenBg = Color(0xFF060A18)
private val EditAccentColor = Color(0xFF38F2C6)
private val EditPillBg = Color(0xFF10172D)
private val EditPillBorder = Color.White.copy(alpha = 0.14f)

/**
 * Lightweight pure-Android Images-to-PDF editor (zero OpenCV / ONNX dependencies):
 * - Step 1 (**Crop**): manual 4-corner & 4-edge perspective crop with magnifying loupe + Full / Rotate.
 * - Step 2 (**Filter**): `Original` and `Clean` (shadow & yellow-lamp removal) plus Brightness,
 *   Contrast, Rotate, Hold-to-compare, and Apply-to-all.
 */
@Composable
fun ScanEditScreen(
    pages: List<CapturedScanPage>,
    initialPageIndex: Int,
    onUpdatePage: (CapturedScanPage) -> Unit,
    onApplyAdjustmentToAll: (PageAdjustment) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (pages.isEmpty()) {
        onClose()
        return
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val processor = remember { PureAndroidPageProcessor(maxOutputSide = 1600) }

    var pageIndex by remember { mutableIntStateOf(initialPageIndex.coerceIn(0, pages.lastIndex)) }
    val currentPage = pages[pageIndex.coerceIn(0, pages.lastIndex)]

    var step by remember { mutableStateOf(ScanEditStep.CROP) }
    var draftQuad by remember(currentPage.id) { mutableStateOf(currentPage.activeCropQuad) }
    var draftAdjustment by remember(currentPage.id) { mutableStateOf(currentPage.adjustment) }
    var showAdjustPanel by remember { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }

    var sourceBitmap by remember(currentPage.id) { mutableStateOf<Bitmap?>(null) }
    var warpedBitmap by remember(currentPage.id) { mutableStateOf<Bitmap?>(null) }
    var renderedBitmap by remember(currentPage.id) { mutableStateOf<Bitmap?>(null) }
    val filterThumbs = remember(currentPage.id) { mutableStateMapOf<ScanFilterMode, Bitmap>() }

    var isLoadingSource by remember(currentPage.id) { mutableStateOf(true) }
    var isProcessingPreview by remember { mutableStateOf(false) }
    var processingMs by remember { mutableStateOf(0L) }

    fun recycleBitmapSafe(bmp: Bitmap?) {
        if (bmp != null && !bmp.isRecycled) bmp.recycle()
    }

    LaunchedEffect(currentPage.id) {
        isLoadingSource = true
        val file = File(currentPage.originalFilePath)
        sourceBitmap = withContext(Dispatchers.IO) {
            ScannerSessionStorage.decodeWorkingBitmap(file, maxSide = 1600)
        }
        isLoadingSource = false
    }

    LaunchedEffect(step, currentPage.id, draftQuad, sourceBitmap) {
        if (step != ScanEditStep.ENHANCE) return@LaunchedEffect
        val src = sourceBitmap ?: return@LaunchedEffect
        isProcessingPreview = true
        val t0 = System.currentTimeMillis()
        val warped = withContext(Dispatchers.Default) {
            processor.warp(src, draftQuad, outputMaxSide = 1400)
        }
        warpedBitmap = warped

        val thumbScale = 180f / maxOf(warped.width, warped.height).coerceAtLeast(1)
        val thumbW = (warped.width * thumbScale).toInt().coerceAtLeast(24)
        val thumbH = (warped.height * thumbScale).toInt().coerceAtLeast(24)
        val thumbBase = withContext(Dispatchers.Default) {
            Bitmap.createScaledBitmap(warped, thumbW, thumbH, true)
        }
        val generated = withContext(Dispatchers.Default) {
            ScanFilterMode.entries.associateWith { mode ->
                processor.applyAdjustment(thumbBase, PageAdjustment(filter = mode))
            }
        }
        if (thumbBase !== warped) recycleBitmapSafe(thumbBase)
        filterThumbs.clear()
        filterThumbs.putAll(generated)
        processingMs = System.currentTimeMillis() - t0
        isProcessingPreview = false
    }

    LaunchedEffect(warpedBitmap, draftAdjustment, step) {
        if (step != ScanEditStep.ENHANCE) return@LaunchedEffect
        val warped = warpedBitmap ?: return@LaunchedEffect
        delay(35)
        isProcessingPreview = true
        val t0 = System.currentTimeMillis()
        renderedBitmap = withContext(Dispatchers.Default) {
            processor.applyAdjustment(warped, draftAdjustment)
        }
        processingMs = System.currentTimeMillis() - t0
        isProcessingPreview = false
    }

    DisposableEffect(renderedBitmap) {
        val current = renderedBitmap
        onDispose { recycleBitmapSafe(current) }
    }
    DisposableEffect(warpedBitmap) {
        val current = warpedBitmap
        onDispose { recycleBitmapSafe(current) }
    }
    DisposableEffect(sourceBitmap) {
        val current = sourceBitmap
        onDispose { recycleBitmapSafe(current) }
    }
    DisposableEffect(currentPage.id) {
        onDispose {
            filterThumbs.values.forEach { recycleBitmapSafe(it) }
            filterThumbs.clear()
        }
    }

    val commitCurrentDraft: () -> Unit = {
        onUpdatePage(
            currentPage.copy(
                cropQuad = draftQuad,
                adjustment = draftAdjustment,
                cornersRefined = true
            )
        )
    }

    BackHandler {
        if (step == ScanEditStep.ENHANCE) {
            step = ScanEditStep.CROP
        } else {
            commitCurrentDraft()
            onClose()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EditScreenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("scanner_edit_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        if (step == ScanEditStep.ENHANCE) step = ScanEditStep.CROP
                        else {
                            commitCurrentDraft()
                            onClose()
                        }
                    },
                    modifier = Modifier.testTag("scanner_edit_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = EditPillBg,
                    border = BorderStroke(1.dp, EditPillBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        if (pages.size > 1) {
                            IconButton(
                                enabled = pageIndex > 0,
                                onClick = {
                                    commitCurrentDraft()
                                    pageIndex--
                                },
                                modifier = Modifier.testTag("scanner_edit_prev_page")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Previous page",
                                    tint = if (pageIndex > 0) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = if (step == ScanEditStep.CROP) {
                                "Crop · ${pageIndex + 1}/${pages.size}"
                            } else {
                                "Filter · ${pageIndex + 1}/${pages.size}"
                            },
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                        if (pages.size > 1) {
                            IconButton(
                                enabled = pageIndex < pages.lastIndex,
                                onClick = {
                                    commitCurrentDraft()
                                    pageIndex++
                                },
                                modifier = Modifier.testTag("scanner_edit_next_page")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Next page",
                                    tint = if (pageIndex < pages.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = EditPillBg,
                    border = BorderStroke(1.dp, EditPillBorder),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (step == ScanEditStep.ENHANCE && processingMs > 0L) "${processingMs}ms" else "Original safe",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp,
                            color = EditAccentColor
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val src = sourceBitmap
                when {
                    isLoadingSource || src == null -> CircularProgressIndicator(color = EditAccentColor)
                    step == ScanEditStep.CROP -> {
                        CropEditorCanvas(
                            bitmap = src,
                            quad = draftQuad,
                            onQuadChange = { draftQuad = it },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        val display = if (isComparingOriginal) warpedBitmap ?: src else renderedBitmap ?: warpedBitmap ?: src
                        if (!display.isRecycled) {
                            Image(
                                bitmap = display.asImageBitmap(),
                                contentDescription = if (isComparingOriginal) "Original cropped image" else "Filtered page preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onPress = {
                                                isComparingOriginal = true
                                                tryAwaitRelease()
                                                isComparingOriginal = false
                                            }
                                        )
                                    }
                            )
                        }
                        if (isComparingOriginal) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 14.dp)
                            ) {
                                Text(
                                    text = "Original (unfiltered)",
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (isProcessingPreview) {
                            CircularProgressIndicator(
                                color = EditAccentColor,
                                strokeWidth = 3.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(18.dp)
                                    .size(22.dp)
                            )
                        }
                    }
                }
            }

            if (step == ScanEditStep.CROP) {
                Surface(
                    color = EditPillBg,
                    border = BorderStroke(1.dp, EditPillBorder),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CropActionChip(
                                icon = Icons.Rounded.CropFree,
                                label = "Full page",
                                onClick = { draftQuad = NormalizedQuad.fullFrame(0.0f) },
                                tag = "scanner_crop_full",
                                modifier = Modifier.weight(1f)
                            )
                            CropActionChip(
                                icon = Icons.Rounded.RotateRight,
                                label = "Rotate 90°",
                                onClick = {
                                    draftAdjustment = draftAdjustment.copy(
                                        rotationDegrees = CropQuadEditorMath.normalizeRotation(
                                            draftAdjustment.rotationDegrees + 90
                                        )
                                    )
                                },
                                tag = "scanner_crop_rotate",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                commitCurrentDraft()
                                step = ScanEditStep.ENHANCE
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EditAccentColor,
                                contentColor = Color(0xFF07131A)
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("scanner_crop_next_button")
                        ) {
                            Text(
                                text = "Next: Filter",
                                fontFamily = ManropeFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = EditPillBg,
                    border = BorderStroke(1.dp, EditPillBorder),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(top = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AnimatedVisibility(visible = showAdjustPanel) {
                            AdjustmentSlidersPanel(
                                adjustment = draftAdjustment,
                                pageCount = pages.size,
                                onBrightnessChange = { draftAdjustment = draftAdjustment.copy(brightness = it) },
                                onContrastChange = { draftAdjustment = draftAdjustment.copy(contrast = it) },
                                onRotateRight = {
                                    draftAdjustment = draftAdjustment.copy(
                                        rotationDegrees = CropQuadEditorMath.normalizeRotation(
                                            draftAdjustment.rotationDegrees + 90
                                        )
                                    )
                                },
                                onReset = { draftAdjustment = PageAdjustment(filter = draftAdjustment.filter) },
                                onApplyToAll = {
                                    commitCurrentDraft()
                                    onApplyAdjustmentToAll(draftAdjustment)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Applied filter & adjustments to all ${pages.size} pages")
                                    }
                                }
                            )
                        }

                        FilterThumbnailStrip(
                            selectedFilter = draftAdjustment.filter,
                            thumbnails = filterThumbs,
                            onSelectFilter = { mode ->
                                draftAdjustment = draftAdjustment.copy(filter = mode)
                            }
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CropActionChip(
                                icon = Icons.Rounded.Crop,
                                label = "Crop",
                                onClick = { step = ScanEditStep.CROP },
                                tag = "scanner_enhance_crop_tab",
                                modifier = Modifier.weight(0.9f)
                            )
                            CropActionChip(
                                icon = Icons.Rounded.Tune,
                                label = "Adjust",
                                selected = showAdjustPanel,
                                onClick = { showAdjustPanel = !showAdjustPanel },
                                tag = "scanner_enhance_adjust_tab",
                                modifier = Modifier.weight(1f)
                            )
                            CropActionChip(
                                icon = Icons.Rounded.Compare,
                                label = "Hold",
                                onClick = { isComparingOriginal = !isComparingOriginal },
                                selected = isComparingOriginal,
                                tag = "scanner_enhance_compare",
                                modifier = Modifier.weight(0.85f)
                            )
                            Button(
                                onClick = {
                                    commitCurrentDraft()
                                    onClose()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EditAccentColor,
                                    contentColor = Color(0xFF07131A)
                                ),
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1.15f)
                                    .heightIn(min = 48.dp)
                                    .testTag("scanner_edit_done_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Done",
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 172.dp, start = 20.dp, end = 20.dp)
        )
    }
}

@Composable
private fun CropActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    Surface(
        shape = CircleShape,
        color = if (selected) EditAccentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f),
        border = BorderStroke(
            1.dp,
            if (selected) EditAccentColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f)
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) EditAccentColor else Color.White,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = if (selected) EditAccentColor else Color.White,
                maxLines = 1
            )
        }
    }
}
