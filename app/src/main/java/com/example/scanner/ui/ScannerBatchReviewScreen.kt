package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scanner.api.CapturedScanPage
import com.example.scanner.vision.PureAndroidPageProcessor
import com.example.ui.theme.ManropeFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val BatchBg = Color(0xFF060A18)
private val BatchCard = Color(0xFF10172D)
private val BatchBorder = Color.White.copy(alpha = 0.12f)
private val BatchAccent = Color(0xFF38F2C6)

/**
 * Pure-Android multi-page Images-to-PDF batch review workspace:
 * - Active page preview with manual 4-corner crop & `Original` / `Clean` filter applied
 * - Reorder left/right, Crop & Filter, Delete, Add more photos via Photo Picker
 * - PDF/JPG export (incl. strict `< 200 KB`)
 */
@Composable
fun ScannerBatchReviewScreen(
    pages: List<CapturedScanPage>,
    initialSelectedIndex: Int = 0,
    onAddPhotos: () -> Unit,
    onEditPage: (Int) -> Unit,
    onMovePage: (fromIndex: Int, toIndex: Int) -> Unit,
    onDeletePage: (String) -> Unit,
    onOpenExport: (selectedIndex: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewProcessor = remember { PureAndroidPageProcessor(maxOutputSide = 1200) }
    val thumbProcessor = remember { PureAndroidPageProcessor(maxOutputSide = 220) }
    var selectedIndex by remember { mutableIntStateOf(initialSelectedIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) }
    val stripState = rememberLazyListState()

    if (selectedIndex >= pages.size && pages.isNotEmpty()) {
        selectedIndex = pages.lastIndex
    }

    LaunchedEffect(selectedIndex, pages.size) {
        if (pages.isNotEmpty() && selectedIndex in pages.indices) {
            stripState.animateScrollToItem(selectedIndex)
        }
    }

    val activePage = pages.getOrNull(selectedIndex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BatchBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("scanner_batch_review")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("scanner_review_close")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (pages.isEmpty()) "Images to PDF" else "Page ${selectedIndex + 1} of ${pages.size}",
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = Color.White
                )
                if (activePage != null) {
                    Text(
                        text = "${activePage.adjustment.filter.displayLabel()} · Originals kept safe",
                        fontFamily = ManropeFontFamily,
                        fontSize = 11.5.sp,
                        color = BatchAccent.copy(alpha = 0.88f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    enabled = pages.isNotEmpty(),
                    onClick = { onOpenExport(selectedIndex) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BatchAccent,
                        contentColor = Color(0xFF07131A)
                    ),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("scanner_open_export_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.IosShare,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Export",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (activePage == null) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(horizontal = 28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(BatchAccent.copy(alpha = 0.14f))
                            .border(1.dp, BatchAccent.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = BatchAccent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = "Pick photos from your gallery",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 19.sp,
                        color = Color.White
                    )
                    Text(
                        text = "Take photos with your phone camera, then select them here to crop, apply Clean filter, and export a PDF.",
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        lineHeight = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Button(
                        onClick = onAddPhotos,
                        colors = ButtonDefaults.buttonColors(containerColor = BatchAccent, contentColor = Color(0xFF07131A)),
                        shape = CircleShape,
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("scanner_pick_photos_button")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Select Photos",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        } else {
            ActivePagePreview(
                page = activePage,
                processor = previewProcessor,
                onTapToEdit = { onEditPage(selectedIndex) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BatchToolButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    label = "Move",
                    enabled = selectedIndex > 0,
                    onClick = {
                        val target = selectedIndex - 1
                        onMovePage(selectedIndex, target)
                        selectedIndex = target
                    },
                    tag = "scanner_move_left"
                )
                BatchToolButton(
                    icon = Icons.Rounded.Crop,
                    label = "Crop & Clean",
                    accent = true,
                    onClick = { onEditPage(selectedIndex) },
                    tag = "scanner_edit_selected_page"
                )
                BatchToolButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    danger = true,
                    onClick = {
                        val deleteId = activePage.id
                        onDeletePage(deleteId)
                        if (selectedIndex > 0) selectedIndex--
                    },
                    tag = "scanner_delete_selected_page"
                )
                BatchToolButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    label = "Move",
                    enabled = selectedIndex < pages.lastIndex,
                    onClick = {
                        val target = selectedIndex + 1
                        onMovePage(selectedIndex, target)
                        selectedIndex = target
                    },
                    tag = "scanner_move_right"
                )
            }

            Surface(
                color = BatchCard,
                border = BorderStroke(1.dp, BatchBorder),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    state = stripState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(pages, key = { _, page -> page.id }) { idx, page ->
                        BatchThumbnailTile(
                            index = idx + 1,
                            page = page,
                            selected = idx == selectedIndex,
                            processor = thumbProcessor,
                            onClick = { selectedIndex = idx }
                        )
                    }
                    item(key = "add_page_tile") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, BatchAccent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .size(width = 62.dp, height = 82.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onAddPhotos)
                                .testTag("scanner_add_page_tile")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Add photos",
                                    tint = BatchAccent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Add",
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = BatchAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePagePreview(
    page: CapturedScanPage,
    processor: PureAndroidPageProcessor,
    onTapToEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var preview by remember(page.id, page.activeCropQuad, page.adjustment, page.originalFilePath) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(page.id, page.activeCropQuad, page.adjustment, page.originalFilePath) {
        preview = withContext(Dispatchers.Default) {
            val raw = ScannerSessionStorage.decodeWorkingBitmap(File(page.originalFilePath), maxSide = 1200)
                ?: return@withContext null
            try {
                processor.process(raw, page.activeCropQuad, page.adjustment)
            } finally {
                if (!raw.isRecycled) raw.recycle()
            }
        }
    }
    DisposableEffect(preview) {
        val current = preview
        onDispose {
            if (current != null && !current.isRecycled) current.recycle()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A0F20))
            .border(1.dp, BatchBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onTapToEdit),
        contentAlignment = Alignment.Center
    ) {
        val bmp = preview
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Selected page preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
            )
        } else {
            CircularProgressIndicator(color = BatchAccent)
        }
    }
}

@Composable
private fun BatchThumbnailTile(
    index: Int,
    page: CapturedScanPage,
    selected: Boolean,
    processor: PureAndroidPageProcessor,
    onClick: () -> Unit
) {
    var thumb by remember(page.id, page.activeCropQuad, page.adjustment, page.originalFilePath) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(page.id, page.activeCropQuad, page.adjustment, page.originalFilePath) {
        thumb = withContext(Dispatchers.Default) {
            val raw = ScannerSessionStorage.decodeWorkingBitmap(File(page.originalFilePath), maxSide = 260)
                ?: return@withContext null
            try {
                processor.process(raw, page.activeCropQuad, page.adjustment)
            } finally {
                if (!raw.isRecycled) raw.recycle()
            }
        }
    }
    DisposableEffect(thumb) {
        val current = thumb
        onDispose {
            if (current != null && !current.isRecycled) current.recycle()
        }
    }

    Box(
        modifier = Modifier
            .size(width = 62.dp, height = 82.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF19223E))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) BatchAccent else BatchBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag("scanner_thumb_$index"),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumb
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Page $index thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(CircleShape)
                .background(if (selected) BatchAccent else Color.Black.copy(alpha = 0.68f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = index.toString(),
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp,
                color = if (selected) Color(0xFF07131A) else Color.White
            )
        }
    }
}

@Composable
private fun BatchToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tag: String,
    enabled: Boolean = true,
    accent: Boolean = false,
    danger: Boolean = false
) {
    val tint = when {
        !enabled -> Color.White.copy(alpha = 0.28f)
        danger -> Color(0xFFFF8F78)
        accent -> BatchAccent
        else -> Color.White
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    when {
                        accent && enabled -> BatchAccent.copy(alpha = 0.16f)
                        danger && enabled -> Color(0xFFFF8F78).copy(alpha = 0.14f)
                        else -> Color.White.copy(alpha = 0.08f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            color = tint
        )
    }
}
