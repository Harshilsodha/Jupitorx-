package com.example.ui.screens.pdftools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.pdf.PdfPageSizePt
import com.example.data.pdf.PdfSignBitmapHelper
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.SignatureTransform
import com.example.data.pdf.SnapGuides
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Place Signature workspace modeled on the user's reference design:
 * - Top bar: Circular Back, PDF badge, "Place Signature" + filename, gradient "+ New" pill
 * - Sub-toolbar: "1 / 51 v" page picker pill, zoom pill (- 100% +), Fit-to-page button
 * - Lazy single-page PDF preview with 8-handle blue selection border + floating Delete/Rotate/Duplicate bar
 * - Precision bottom sheet with Adjust / Rotate / Size tabs, D-pad, Opacity, Reset, and Done
 */
@Composable
fun PdfSignWorkspaceScreen(
    sourceUri: Uri,
    documentName: String,
    session: PdfSignSessionState,
    defaultOutputName: String,
    onAddOrChangeSignature: () -> Unit,
    onConfirmSave: (outputName: String) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark

    val deskBg = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xFF0A0820), Color(0xFF141036), Color(0xFF09071A)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFEAEFF7), Color(0xFFE3E9F4)))
    }
    val chromeBg = PdfToolBarPalette.controlSurface(isDark)
    val chromeBorder = PdfToolBarPalette.controlBorder(isDark)
    val primaryText = if (isDark) Color.White else colors.textPrimary
    val secondaryText = if (isDark) Color(0xFFB7B9D9) else colors.textSecondary

    var pageBitmap by remember(sourceUri, session.currentPageIndex) { mutableStateOf<Bitmap?>(null) }
    var pageLoading by remember(sourceUri, session.currentPageIndex) { mutableStateOf(true) }
    var previewZoom by remember { mutableFloatStateOf(1f) }
    var showPagePicker by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var pendingOutputName by remember(defaultOutputName) { mutableStateOf(defaultOutputName) }

    val handleExit: () -> Unit = {
        if (session.hasAnyPlacementToSave) showDiscardDialog = true else onExit()
    }

    BackHandler(onBack = handleExit)

    // Lazily fetch upright PDF-point size + crisp page preview for the current page only
    LaunchedEffect(sourceUri, session.currentPageIndex) {
        pageLoading = true
        val measured = PdfThumbnailRenderer.readPageVisualSizePt(
            context = context,
            uri = sourceUri,
            pageIndex = session.currentPageIndex
        )
        if (measured != null) session.setPageSizePt(measured)
        pageBitmap = PdfThumbnailRenderer.renderPage(
            context = context,
            uri = sourceUri,
            pageIndex = session.currentPageIndex,
            maxEdgePx = 1280,
            maxLowRamEdgePx = 900
        )
        pageLoading = false
    }

    val signedPageIndices = remember(session.placedSignatures) {
        session.placedSignatures.map { it.pageIndex }.toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(deskBg)
            .statusBarsPadding()
    ) {
        // Top header bar matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = chromeBg,
                border = BorderStroke(1.dp, chromeBorder),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = handleExit,
                    modifier = Modifier
                        .semantics { contentDescription = "Back" }
                        .testTag("sign_workspace_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = primaryText
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Red PDF file icon badge
            Box(
                modifier = Modifier
                    .size(width = 32.dp, height = 38.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xFFDC2626)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PDF",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 9.sp,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Place Signature",
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = documentName,
                    fontFamily = ManropeFontFamily,
                    fontSize = 12.sp,
                    color = secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Gradient "+ New" pill
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(SignAccentBlue, SignAccentViolet)))
                    .clickable(onClick = onAddOrChangeSignature)
                    .padding(horizontal = 16.dp)
                    .testTag("sign_change_signature_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "New",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                }
            }
        }

        // Sub-toolbar row: "1 / 51 v" | Zoom pill (- 100% +) | Fit button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Page picker pill
            Surface(
                shape = CircleShape,
                color = chromeBg,
                border = BorderStroke(1.dp, chromeBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable { showPagePicker = true }
                    .testTag("sign_page_picker_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${session.currentPageIndex + 1} / ${session.totalPages.coerceAtLeast(1)}",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp,
                        color = primaryText
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Choose page",
                        tint = secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Zoom pill (- 100% +)
            Surface(
                shape = CircleShape,
                color = chromeBg,
                border = BorderStroke(1.dp, chromeBorder),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = null,
                        tint = SignAccentViolet,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp)
                    )
                    IconButton(
                        onClick = { previewZoom = (previewZoom - 0.25f).coerceAtLeast(1f) },
                        modifier = Modifier
                            .semantics { contentDescription = "Zoom out page" }
                            .testTag("sign_zoom_out")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = null,
                            tint = primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${(previewZoom * 100f).roundToInt()}%",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = primaryText,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    IconButton(
                        onClick = { previewZoom = (previewZoom + 0.25f).coerceAtMost(2.5f) },
                        modifier = Modifier
                            .semantics { contentDescription = "Zoom in page" }
                            .testTag("sign_zoom_in")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Fit to page icon button
            Surface(
                shape = CircleShape,
                color = chromeBg,
                border = BorderStroke(1.dp, chromeBorder),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = { previewZoom = 1f },
                    modifier = Modifier
                        .semantics { contentDescription = "Fit page" }
                        .testTag("sign_fit_page")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FitScreen,
                        contentDescription = null,
                        tint = primaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Lazy PDF page stage (only overlay recomposes while adjusting signature)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val pageSize = session.currentPageSizePt
            val pageAspect = (pageSize.widthPt / pageSize.heightPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.2f)

            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                val availW = maxWidth
                val availH = maxHeight
                val fitModifier = if (availW.value / availH.value.coerceAtLeast(1f) > pageAspect) {
                    Modifier
                        .height(availH)
                        .aspectRatio(pageAspect)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspect)
                }

                Box(
                    modifier = fitModifier
                        .graphicsLayer {
                            scaleX = previewZoom
                            scaleY = previewZoom
                            transformOrigin = TransformOrigin.Center
                        }
                        .shadow(elevation = 10.dp, shape = RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .testTag("sign_page_canvas")
                ) {
                    PdfStaticPageLayer(
                        bitmap = pageBitmap,
                        isLoading = pageLoading,
                        pageNumber1Indexed = session.currentPageIndex + 1,
                        modifier = Modifier.fillMaxSize()
                    )

                    SignaturePageOverlay(
                        session = session,
                        pageSizePt = pageSize,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Bottom precision sheet matching reference screenshot
        SignPrecisionBottomPanel(
            session = session,
            onDoneClick = {
                if (session.hasAnyPlacementToSave) showSaveDialog = true else onExit()
            }
        )
    }

    if (showPagePicker) {
        SignPagePickerSheet(
            totalPages = session.totalPages,
            currentPageIndex = session.currentPageIndex,
            signedPageIndices = signedPageIndices,
            onSelectPage = { idx -> session.setCurrentPage(idx) },
            onDismiss = { showPagePicker = false }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Save signed PDF",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "A new signed copy will be created. Your original PDF stays unchanged.",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                    OutputFileNameField(
                        value = pendingOutputName,
                        onValueChange = { pendingOutputName = it },
                        label = "Signed file name"
                    )
                }
            },
            confirmButton = {
                JupitorxPrimaryButton(
                    text = "Save copy",
                    onClick = {
                        showSaveDialog = false
                        onConfirmSave(pendingOutputName.ifBlank { defaultOutputName })
                    },
                    modifier = Modifier.testTag("sign_confirm_save_dialog_button")
                )
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Keep editing", color = colors.textSecondary)
                }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.card,
            title = {
                Text(
                    text = "Discard signature?",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = "You have unsaved signature placements. Save to keep them in a new PDF copy.",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onExit()
                    }
                ) {
                    Text("Discard", color = FilePdfColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PdfStaticPageLayer(
    bitmap: Bitmap?,
    isLoading: Boolean,
    pageNumber1Indexed: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "PDF page $pageNumber1Indexed",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isLoading) {
            CircularProgressIndicator(
                color = SignAccentViolet,
                modifier = Modifier.size(32.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = "Page unavailable",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(40.dp)
            )
        }
    }
}

@Composable
private fun SignaturePageOverlay(
    session: PdfSignSessionState,
    pageSizePt: PdfPageSizePt,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val selectionBlue = Color(0xFF3355FF)
    val currentPagePlacements = session.placementsForCurrentPage
    val draftAsset = session.activeAsset
    val draftTransform = session.activeTransform
    val snapGuides = session.snapGuides

    BoxWithConstraints(modifier = modifier) {
        val pageWPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val pageHPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val pxPerPtX = pageWPx / pageSizePt.widthPt.coerceAtLeast(1f)
        val pxPerPtY = pageHPx / pageSizePt.heightPt.coerceAtLeast(1f)

        SnapGuideLinesOverlay(
            guides = snapGuides,
            pageSizePt = pageSizePt,
            accent = selectionBlue,
            modifier = Modifier.fillMaxSize()
        )

        val currentSession by rememberUpdatedState(session)
        val currentPxPerPtX by rememberUpdatedState(pxPerPtX)
        val currentPxPerPtY by rememberUpdatedState(pxPerPtY)
        val currentDraftAsset by rememberUpdatedState(draftAsset)
        val currentDraftTransform by rememberUpdatedState(draftTransform)
        val currentPlacementsState by rememberUpdatedState(currentPagePlacements)
        val hitPadPx = with(density) { 14.dp.toPx() }
        val currentHitPadPx by rememberUpdatedState(hitPadPx)

        // Render committed placements on current page (pure visual layer; gestures live in stationary page space)
        currentPagePlacements.forEach { placed ->
            val bmp = remember(placed.pngFilePath) {
                PdfSignBitmapHelper.getCachedBitmap(placed.pngFilePath)
            }
            val isSelected = session.selectedPlacedId == placed.id
            SignatureVisualBox(
                bitmap = bmp,
                transform = placed.transform,
                pxPerPtX = pxPerPtX,
                pxPerPtY = pxPerPtY,
                isSelected = isSelected,
                selectionColor = selectionBlue,
                testTag = if (isSelected) "sign_selected_placed_box" else "sign_placed_box_${placed.pageIndex}"
            )
        }

        // Render active uncommitted draft signature on top
        if (draftAsset != null && draftTransform != null) {
            val bmp = remember(draftAsset.pngFile.absolutePath) {
                PdfSignBitmapHelper.getCachedBitmap(draftAsset.pngFile.absolutePath)
            }
            val isDraftActive = session.selectedPlacedId == null
            SignatureVisualBox(
                bitmap = bmp,
                transform = draftTransform,
                pxPerPtX = pxPerPtX,
                pxPerPtY = pxPerPtY,
                isSelected = isDraftActive,
                selectionColor = selectionBlue,
                testTag = "sign_active_box"
            )
        }

        // Stationary, unrotated page-space gesture layer:
        // Moving right on screen ALWAYS moves pure +X in PDF points regardless of signature rotation or offset.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val touchSlopPx = viewConfiguration.touchSlop.coerceAtLeast(4f) * 0.25f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val pxX = currentPxPerPtX.coerceAtLeast(0.01f)
                        val pxY = currentPxPerPtY.coerceAtLeast(0.01f)
                        val padPx = currentHitPadPx

                        // Hit test top-most first: draft signature, then committed placements reversed
                        val draftT = currentDraftTransform
                        val hitDraft = currentDraftAsset != null && draftT != null &&
                            hitTestRotatedSignature(downPos, draftT, pxX, pxY, padPx)
                        val hitPlacedId = if (!hitDraft) {
                            currentPlacementsState.asReversed().firstOrNull { placed ->
                                hitTestRotatedSignature(downPos, placed.transform, pxX, pxY, padPx)
                            }?.id
                        } else {
                            null
                        }

                        if (!hitDraft && hitPlacedId == null) {
                            return@awaitEachGesture
                        }

                        var startedEdit = false
                        var moved = false
                        var wasPinching = false
                        var dragOriginPos = downPos
                        val activePointerId = down.id

                        try {
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                if (pressedCount >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val hasPinch = abs(zoom - 1f) > 0.005f
                                    val hasPan = pan.getDistance() > 0.4f
                                    if (hasPinch || hasPan) {
                                        if (!startedEdit) {
                                            if (hitDraft) currentSession.clearSelection()
                                            else if (hitPlacedId != null) currentSession.selectPlacedSignature(hitPlacedId)
                                            currentSession.beginGestureEdit()
                                            startedEdit = true
                                        }
                                        moved = true
                                        wasPinching = true
                                        if (hasPan) {
                                            currentSession.dragByPt(pan.x / pxX, pan.y / pxY)
                                        }
                                        if (hasPinch && event.calculateCentroidSize(useCurrent = false) > 0f) {
                                            currentSession.scaleByFactor(zoom, recordUndo = false)
                                            currentSession.rebaseDragAnchor()
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } else {
                                    val change = event.changes.firstOrNull { it.id == activePointerId && it.pressed }
                                        ?: event.changes.firstOrNull { it.pressed }
                                        ?: break
                                    if (wasPinching) {
                                        // Smoothly re-anchor single-finger drag when lifting the second finger
                                        dragOriginPos = change.position
                                        currentSession.rebaseDragAnchor()
                                        wasPinching = false
                                    }
                                    val totalDelta = change.position - dragOriginPos
                                    if (!startedEdit && totalDelta.getDistance() >= touchSlopPx) {
                                        if (hitDraft) currentSession.clearSelection()
                                        else if (hitPlacedId != null) currentSession.selectPlacedSignature(hitPlacedId)
                                        currentSession.beginGestureEdit()
                                        startedEdit = true
                                        moved = true
                                        dragOriginPos = change.position
                                    } else if (startedEdit) {
                                        moved = true
                                        currentSession.dragByTotalDeltaPt(
                                            totalDxPt = totalDelta.x / pxX,
                                            totalDyPt = totalDelta.y / pxY
                                        )
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (!moved) {
                                if (hitDraft) currentSession.clearSelection()
                                else if (hitPlacedId != null) currentSession.selectPlacedSignature(hitPlacedId)
                            }
                        } finally {
                            if (startedEdit) {
                                currentSession.endGestureEdit()
                            }
                        }
                    }
                }
        )

        // Floating Delete | Rotate 90° | Duplicate pill anchored above the selected signature (above gesture layer)
        val selectedTransform = session.selectedTransformOrNull()
        if (selectedTransform != null) {
            val toolbarWPx = with(density) { 156.dp.toPx() }
            val toolbarHPx = with(density) { 48.dp.toPx() }
            val sigCenterX = (selectedTransform.xPt + selectedTransform.widthPt * 0.5f) * pxPerPtX
            val sigTopY = selectedTransform.yPt * pxPerPtY
            val sigBottomY = (selectedTransform.yPt + selectedTransform.heightPt) * pxPerPtY
            val targetX = (sigCenterX - toolbarWPx * 0.5f).coerceIn(6f, (pageWPx - toolbarWPx - 6f).coerceAtLeast(6f))
            val aboveY = sigTopY - toolbarHPx - 10f
            val targetY = if (aboveY >= 6f) aboveY else (sigBottomY + 10f).coerceAtMost((pageHPx - toolbarHPx - 6f).coerceAtLeast(6f))

            FloatingSignatureToolbar(
                onDelete = { session.deleteActiveOrSelected() },
                onRotate90 = { session.rotateByDeg(90f) },
                onDuplicate = { session.duplicateSelectedOnCurrentPage() },
                modifier = Modifier.offset {
                    IntOffset(targetX.roundToInt(), targetY.roundToInt())
                }
            )
        }
    }
}

@Composable
private fun FloatingSignatureToolbar(
    onDelete: () -> Unit,
    onRotate90: () -> Unit,
    onDuplicate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xF0181630),
        border = BorderStroke(1.dp, Color(0xFF423F73)),
        shadowElevation = 8.dp,
        modifier = modifier.testTag("sign_floating_toolbar")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Delete signature" }
                    .testTag("sign_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(Color(0xFF3E3A6B))
            )
            IconButton(
                onClick = onRotate90,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Rotate signature 90 degrees" }
                    .testTag("sign_floating_rotate")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RotateRight,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(22.dp)
                    .background(Color(0xFF3E3A6B))
            )
            IconButton(
                onClick = onDuplicate,
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "Duplicate signature" }
                    .testTag("sign_floating_duplicate")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun SnapGuideLinesOverlay(
    guides: SnapGuides,
    pageSizePt: PdfPageSizePt,
    accent: Color,
    modifier: Modifier = Modifier
) {
    if (guides.verticalXPt == null && guides.horizontalYPt == null) return
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    Canvas(modifier = modifier) {
        guides.verticalXPt?.let { xPt ->
            val x = (xPt / pageSizePt.widthPt.coerceAtLeast(1f)) * size.width
            drawLine(
                color = accent.copy(alpha = 0.78f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = dash
            )
        }
        guides.horizontalYPt?.let { yPt ->
            val y = (yPt / pageSizePt.heightPt.coerceAtLeast(1f)) * size.height
            drawLine(
                color = accent.copy(alpha = 0.78f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = dash
            )
        }
    }
}

/** Checks whether a page-space pointer falls inside a possibly rotated signature box (with padding). */
private fun hitTestRotatedSignature(
    pointPx: Offset,
    transform: SignatureTransform,
    pxPerPtX: Float,
    pxPerPtY: Float,
    paddingPx: Float
): Boolean {
    val wPx = transform.widthPt * pxPerPtX
    val hPx = transform.heightPt * pxPerPtY
    val cx = transform.xPt * pxPerPtX + wPx * 0.5f
    val cy = transform.yPt * pxPerPtY + hPx * 0.5f
    val dx = pointPx.x - cx
    val dy = pointPx.y - cy
    val rad = Math.toRadians((-transform.rotationDeg).toDouble())
    val cosA = cos(rad).toFloat()
    val sinA = sin(rad).toFloat()
    val localX = dx * cosA - dy * sinA
    val localY = dx * sinA + dy * cosA
    val halfW = wPx * 0.5f + paddingPx
    val halfH = hPx * 0.5f + paddingPx
    return abs(localX) <= halfW && abs(localY) <= halfH
}

@Composable
private fun SignatureVisualBox(
    bitmap: Bitmap?,
    transform: SignatureTransform,
    pxPerPtX: Float,
    pxPerPtY: Float,
    isSelected: Boolean,
    selectionColor: Color,
    testTag: String
) {
    val density = LocalDensity.current
    val boxW = with(density) { (transform.widthPt * pxPerPtX).toDp() }
    val boxH = with(density) { (transform.heightPt * pxPerPtY).toDp() }

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (transform.xPt * pxPerPtX).roundToInt(),
                    y = (transform.yPt * pxPerPtY).roundToInt()
                )
            }
            .size(width = boxW, height = boxH)
            .graphicsLayer {
                rotationZ = transform.rotationDeg
                alpha = transform.opacity.coerceIn(0.1f, 1f)
                transformOrigin = TransformOrigin.Center
            }
            .testTag(testTag)
    ) {
        if (bitmap != null && !bitmap.isRecycled) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Placed signature",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(selectionColor.copy(alpha = 0.08f))
            )
        }

        if (isSelected) {
            // Vivid blue selection frame with 8 circular handles (4 corners + 4 mid-edges)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, selectionColor, RoundedCornerShape(2.dp))
            )
            val handleAlignments = listOf(
                Alignment.TopStart,
                Alignment.TopCenter,
                Alignment.TopEnd,
                Alignment.CenterStart,
                Alignment.CenterEnd,
                Alignment.BottomStart,
                Alignment.BottomCenter,
                Alignment.BottomEnd
            )
            handleAlignments.forEach { align ->
                Box(
                    modifier = Modifier
                        .align(align)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, selectionColor, CircleShape)
                )
            }
        }
    }
}
