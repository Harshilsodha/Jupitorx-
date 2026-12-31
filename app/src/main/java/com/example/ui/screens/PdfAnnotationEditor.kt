package com.example.ui.screens

import android.graphics.Paint as AndroidPaint
import android.graphics.RectF as AndroidRectF
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoFixNormal
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.pdf.PdfAnnotation
import com.example.data.pdf.PdfEditToolMode
import com.example.data.pdf.PdfStrokePreset
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.PdfToolBarPalette
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Preset palette for highlights, lines, and drawing ink. */
private val MarkupColorSwatches: List<Pair<String, Int>> = listOf(
    "Yellow" to 0xFFFACC15.toInt(),
    "Green" to 0xFF34D399.toInt(),
    "Pink" to 0xFFFB7185.toInt(),
    "Blue" to 0xFF3B82F6.toInt(),
    "Orange" to 0xFFFB923C.toInt(),
    "Ink" to 0xFF121834.toInt()
)

/** Preset palette for text foreground color. */
private val TextColorSwatches: List<Pair<String, Int>> = listOf(
    "Ink" to 0xFF121834.toInt(),
    "Blue" to 0xFF2563EB.toInt(),
    "Crimson" to 0xFFD9435A.toInt(),
    "Forest" to 0xFF1F9466.toInt(),
    "Violet" to 0xFF7B57C8.toInt(),
    "White" to 0xFFFFFFFF.toInt()
)

/** Optional background fill colors for placed text boxes (including paper-white cover). */
private val TextBackgroundSwatches: List<Pair<String, Int?>> = listOf(
    "None" to null,
    "Paper White" to 0xFFFDFEFF.toInt(),
    "Yellow Tint" to 0xCCFEF08A.toInt(),
    "Blue Tint" to 0xCCDBEAFE.toInt(),
    "Mint Tint" to 0xCCD1FAE5.toInt(),
    "Rose Tint" to 0xCCFFE4E6.toInt()
)

internal data class PendingTextPlacement(
    val pageIndex: Int,
    val normX: Float,
    val normY: Float,
    val editingNote: PdfAnnotation.TextNote? = null
)

/**
 * Interactive session controller managing PDF annotations, undo/redo snapshots, and active styling tools.
 */
internal class PdfAnnotationSessionState {
    var annotations by mutableStateOf<List<PdfAnnotation>>(emptyList())
        private set

    private val undoStack = mutableStateListOf<List<PdfAnnotation>>()
    private val redoStack = mutableStateListOf<List<PdfAnnotation>>()

    var activeTool by mutableStateOf(PdfEditToolMode.HIGHLIGHT)
    var selectedAnnotationId by mutableStateOf<String?>(null)
    var markupColorArgb by mutableIntStateOf(0xFFFACC15.toInt())
    var strokePreset by mutableStateOf(PdfStrokePreset.MEDIUM)

    // Defaults remembered across new text annotations in this session
    var defaultTextColorArgb by mutableIntStateOf(0xFF121834.toInt())
    var defaultTextBgArgb by mutableStateOf<Int?>(null)
    var defaultFontSizePt by mutableFloatStateOf(16f)
    var defaultBold by mutableStateOf(false)
    var defaultItalic by mutableStateOf(false)
    var defaultUnderline by mutableStateOf(false)
    var defaultStrikethrough by mutableStateOf(false)

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val hasChanges: Boolean get() = annotations.isNotEmpty()

    val selectedTextNote: PdfAnnotation.TextNote?
        get() = annotations.firstOrNull { it.id == selectedAnnotationId } as? PdfAnnotation.TextNote

    fun selectTool(tool: PdfEditToolMode) {
        activeTool = tool
        if (tool != PdfEditToolMode.PAN_SELECT) {
            selectedAnnotationId = null
        }
        // Smart sensible color defaults when switching between pen/line & highlighter
        if (tool == PdfEditToolMode.HIGHLIGHT && markupColorArgb == 0xFF121834.toInt()) {
            markupColorArgb = 0xFFFACC15.toInt()
        } else if ((tool == PdfEditToolMode.DRAW_PEN ||
                tool == PdfEditToolMode.UNDERLINE ||
                tool == PdfEditToolMode.STRIKETHROUGH) &&
            markupColorArgb == 0xFFFACC15.toInt()
        ) {
            markupColorArgb = 0xFF2563EB.toInt()
        }
    }

    private fun pushSnapshot() {
        undoStack.add(annotations)
        if (undoStack.size > 40) {
            undoStack.removeAt(0)
        }
        redoStack.clear()
    }

    fun addAnnotation(annotation: PdfAnnotation) {
        pushSnapshot()
        annotations = annotations + annotation
        if (annotation is PdfAnnotation.TextNote) {
            selectedAnnotationId = annotation.id
        }
    }

    fun updateTextNote(updated: PdfAnnotation.TextNote, recordHistory: Boolean = true) {
        if (recordHistory) pushSnapshot()
        annotations = annotations.map { if (it.id == updated.id) updated else it }
    }

    /** Records an undo point right before a continuous drag/resize begins. */
    fun beginGestureMutation() {
        pushSnapshot()
    }

    fun replaceAnnotationSilently(updated: PdfAnnotation) {
        annotations = annotations.map { if (it.id == updated.id) updated else it }
    }

    fun removeAnnotation(id: String) {
        if (annotations.none { it.id == id }) return
        pushSnapshot()
        annotations = annotations.filterNot { it.id == id }
        if (selectedAnnotationId == id) {
            selectedAnnotationId = null
        }
    }

    fun clearPage(pageIndex: Int) {
        if (annotations.none { it.pageIndex == pageIndex }) return
        pushSnapshot()
        annotations = annotations.filterNot { it.pageIndex == pageIndex }
        if (annotations.none { it.id == selectedAnnotationId }) {
            selectedAnnotationId = null
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(annotations)
        annotations = undoStack.removeAt(undoStack.lastIndex)
        if (annotations.none { it.id == selectedAnnotationId }) {
            selectedAnnotationId = null
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(annotations)
        annotations = redoStack.removeAt(redoStack.lastIndex)
        if (annotations.none { it.id == selectedAnnotationId }) {
            selectedAnnotationId = null
        }
    }

    fun resetAll() {
        annotations = emptyList()
        undoStack.clear()
        redoStack.clear()
        selectedAnnotationId = null
    }
}

/**
 * Per-page WYSIWYG annotation canvas & draggable text-box layer mounted directly on top of a PDF page.
 * All coordinates are normalized `[0f..1f]` relative to the page box so zooming and rotation stay locked.
 */
@Composable
internal fun PdfPageAnnotationOverlay(
    pageIndex: Int,
    isEditMode: Boolean,
    session: PdfAnnotationSessionState,
    onRequestAddText: (pageIndex: Int, normX: Float, normY: Float) -> Unit,
    onRequestEditText: (PdfAnnotation.TextNote) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var pageSize by remember { mutableStateOf(IntSize.Zero) }

    val pageAnnotations = remember(session.annotations, pageIndex) {
        session.annotations.filter { it.pageIndex == pageIndex }
    }
    val highlights = remember(pageAnnotations) {
        pageAnnotations.filterIsInstance<PdfAnnotation.HighlightRect>()
    }
    val lines = remember(pageAnnotations) {
        pageAnnotations.filterIsInstance<PdfAnnotation.LineMarkup>()
    }
    val inks = remember(pageAnnotations) {
        pageAnnotations.filterIsInstance<PdfAnnotation.InkStroke>()
    }
    val texts = remember(pageAnnotations) {
        pageAnnotations.filterIsInstance<PdfAnnotation.TextNote>()
    }

    // Active drag previews (only rendered while user finger is down)
    var activeHighlight by remember(pageIndex) { mutableStateOf<PdfAnnotation.HighlightRect?>(null) }
    var activeLine by remember(pageIndex) { mutableStateOf<PdfAnnotation.LineMarkup?>(null) }
    var activeInkPoints by remember(pageIndex) { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    val currentTool by rememberUpdatedState(session.activeTool)
    val currentColor by rememberUpdatedState(session.markupColorArgb)
    val currentStrokePreset by rememberUpdatedState(session.strokePreset)
    val currentPageAnnotations by rememberUpdatedState(pageAnnotations)

    val pageGestureModifier = when {
        !isEditMode -> Modifier
        session.activeTool == PdfEditToolMode.ADD_TEXT -> {
            Modifier.pointerInput(pageIndex, pageSize) {
                detectTapGestures(
                    onTap = { tap ->
                        if (pageSize.width > 0 && pageSize.height > 0) {
                            val nx = (tap.x / pageSize.width.toFloat()).coerceIn(0.02f, 0.78f)
                            val ny = (tap.y / pageSize.height.toFloat()).coerceIn(0.02f, 0.90f)
                            onRequestAddText(pageIndex, nx, ny)
                        }
                    }
                )
            }
        }
        session.activeTool == PdfEditToolMode.ERASE -> {
            Modifier.pointerInput(pageIndex, pageSize) {
                detectTapGestures(
                    onTap = { tap ->
                        if (pageSize.width <= 0 || pageSize.height <= 0) return@detectTapGestures
                        val nx = tap.x / pageSize.width.toFloat()
                        val ny = tap.y / pageSize.height.toFloat()
                        val hit = findAnnotationAtPoint(currentPageAnnotations, nx, ny)
                        if (hit != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.removeAnnotation(hit.id)
                        }
                    }
                )
            }
        }
        session.activeTool == PdfEditToolMode.PAN_SELECT -> {
            Modifier.pointerInput(pageIndex) {
                detectTapGestures(
                    onTap = { session.selectedAnnotationId = null }
                )
            }
        }
        else -> {
            // HIGHLIGHT, UNDERLINE, STRIKETHROUGH, DRAW_PEN: capture 1-finger strokes, yield >=2 fingers for zoom
            Modifier.pointerInput(pageIndex, pageSize, session.activeTool) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (pageSize.width <= 0 || pageSize.height <= 0) return@awaitEachGesture
                    val w = pageSize.width.toFloat()
                    val h = pageSize.height.toFloat()
                    val startX = (down.position.x / w).coerceIn(0f, 1f)
                    val startY = (down.position.y / h).coerceIn(0f, 1f)
                    val tool = currentTool
                    val color = currentColor
                    val preset = currentStrokePreset
                    var cancelledForMultiTouch = false
                    var moved = false

                    if (tool == PdfEditToolMode.DRAW_PEN) {
                        activeInkPoints = listOf(startX to startY)
                    } else if (tool == PdfEditToolMode.HIGHLIGHT) {
                        val halfH = preset.highlightHeightNorm * 0.5f
                        activeHighlight = PdfAnnotation.HighlightRect(
                            pageIndex = pageIndex,
                            normLeft = startX,
                            normTop = (startY - halfH).coerceIn(0f, 1f),
                            normRight = startX,
                            normBottom = (startY + halfH).coerceIn(0f, 1f),
                            colorArgb = color
                        )
                    } else if (tool == PdfEditToolMode.UNDERLINE || tool == PdfEditToolMode.STRIKETHROUGH) {
                        activeLine = PdfAnnotation.LineMarkup(
                            pageIndex = pageIndex,
                            startX = startX,
                            startY = startY,
                            endX = startX,
                            endY = startY,
                            colorArgb = color,
                            strokeWidthNorm = preset.widthNorm,
                            isStrikethrough = tool == PdfEditToolMode.STRIKETHROUGH
                        )
                    }

                    down.consume()

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            cancelledForMultiTouch = true
                            activeHighlight = null
                            activeLine = null
                            activeInkPoints = emptyList()
                            break
                        }
                        val primary = pressed.firstOrNull() ?: event.changes.firstOrNull()
                        if (primary != null && primary.positionChanged()) {
                            val px = (primary.position.x / w).coerceIn(0f, 1f)
                            val py = (primary.position.y / h).coerceIn(0f, 1f)
                            if (hypot((px - startX) * w, (py - startY) * h) > 5f) {
                                moved = true
                            }
                            when (tool) {
                                PdfEditToolMode.HIGHLIGHT -> {
                                    val bandHalf = preset.highlightHeightNorm * 0.5f
                                    // If drag is mostly horizontal, snap vertically to clean highlighter band height
                                    val dy = abs(py - startY)
                                    val top = if (dy < bandHalf * 1.4f) {
                                        (startY - bandHalf).coerceIn(0f, 1f)
                                    } else {
                                        min(startY, py)
                                    }
                                    val bottom = if (dy < bandHalf * 1.4f) {
                                        (startY + bandHalf).coerceIn(0f, 1f)
                                    } else {
                                        max(startY, py)
                                    }
                                    activeHighlight = activeHighlight?.copy(
                                        normLeft = min(startX, px),
                                        normTop = top,
                                        normRight = max(startX, px),
                                        normBottom = bottom
                                    )
                                }
                                PdfEditToolMode.UNDERLINE, PdfEditToolMode.STRIKETHROUGH -> {
                                    // Gently snap near-horizontal lines for clean document typography
                                    val snapY = if (abs(py - startY) * h < 18f) startY else py
                                    activeLine = activeLine?.copy(
                                        endX = px,
                                        endY = snapY
                                    )
                                }
                                PdfEditToolMode.DRAW_PEN -> {
                                    val last = activeInkPoints.lastOrNull()
                                    if (last == null || hypot((px - last.first) * w, (py - last.second) * h) >= 3f) {
                                        activeInkPoints = activeInkPoints + (px to py)
                                    }
                                }
                                else -> Unit
                            }
                            primary.consume()
                        }
                    } while (event.changes.any { it.pressed })

                    if (!cancelledForMultiTouch && moved) {
                        when (tool) {
                            PdfEditToolMode.HIGHLIGHT -> {
                                activeHighlight?.let { hl ->
                                    if ((hl.normRight - hl.normLeft) * w >= 12f) {
                                        session.addAnnotation(hl)
                                    }
                                }
                            }
                            PdfEditToolMode.UNDERLINE, PdfEditToolMode.STRIKETHROUGH -> {
                                activeLine?.let { ln ->
                                    if (hypot((ln.endX - ln.startX) * w, (ln.endY - ln.startY) * h) >= 14f) {
                                        session.addAnnotation(ln)
                                    }
                                }
                            }
                            PdfEditToolMode.DRAW_PEN -> {
                                if (activeInkPoints.size >= 2) {
                                    session.addAnnotation(
                                        PdfAnnotation.InkStroke(
                                            pageIndex = pageIndex,
                                            points = activeInkPoints,
                                            colorArgb = color,
                                            strokeWidthNorm = preset.widthNorm
                                        )
                                    )
                                }
                            }
                            else -> Unit
                        }
                    }
                    activeHighlight = null
                    activeLine = null
                    activeInkPoints = emptyList()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { pageSize = it }
            .then(pageGestureModifier)
    ) {
        // Vector canvas layer: highlights, lines, and ink strokes
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val allHighlights = if (activeHighlight != null) highlights + activeHighlight!! else highlights
            for (hl in allHighlights) {
                val left = min(hl.normLeft, hl.normRight) * w
                val right = max(hl.normLeft, hl.normRight) * w
                val top = min(hl.normTop, hl.normBottom) * h
                val bottom = max(hl.normTop, hl.normBottom) * h
                drawRect(
                    color = Color(hl.colorArgb).copy(alpha = hl.alpha),
                    topLeft = Offset(left, top),
                    size = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(4f))
                )
            }

            val allLines = if (activeLine != null) lines + activeLine!! else lines
            for (ln in allLines) {
                drawLine(
                    color = Color(ln.colorArgb),
                    start = Offset(ln.startX * w, ln.startY * h),
                    end = Offset(ln.endX * w, ln.endY * h),
                    strokeWidth = (ln.strokeWidthNorm * w).coerceIn(2f, 28f),
                    cap = StrokeCap.Round
                )
            }

            for (ink in inks) {
                drawSmoothInkPath(
                    points = ink.points,
                    w = w,
                    h = h,
                    color = Color(ink.colorArgb),
                    strokeWidthPx = (ink.strokeWidthNorm * w).coerceIn(2.5f, 36f)
                )
            }
            if (activeInkPoints.size >= 2) {
                drawSmoothInkPath(
                    points = activeInkPoints,
                    w = w,
                    h = h,
                    color = Color(session.markupColorArgb),
                    strokeWidthPx = (session.strokePreset.widthNorm * w).coerceIn(2.5f, 36f)
                )
            }
        }

        // Styled text annotations layer (StaticLayout renders identical Bold/Italic/Underline/Gujarati on screen & PDF)
        if (pageSize.width > 0 && pageSize.height > 0) {
            val pageW = pageSize.width.toFloat()
            val pageH = pageSize.height.toFloat()
            for (note in texts) {
                val isSelected = isEditMode && session.selectedAnnotationId == note.id
                val boxWidthPx = (note.normWidth.coerceIn(0.14f, 0.94f) * pageW).roundToInt().coerceAtLeast(48)
                val padXPx = pageW * 0.012f
                val padYPx = pageW * 0.008f
                val fontSizePx = pageW * (note.fontSizePt / 595f)
                val textPaint = remember(
                    note.text,
                    note.fontSizePt,
                    note.colorArgb,
                    note.isBold,
                    note.isItalic,
                    note.isUnderline,
                    note.isStrikethrough,
                    pageW
                ) {
                    PdfToolsEngine.buildAnnotationTextPaint(context, note, fontSizePx)
                }
                val contentW = (boxWidthPx - padXPx * 2f).roundToInt().coerceAtLeast(16)
                val staticLayout = remember(note.text, textPaint, contentW) {
                    PdfToolsEngine.buildAnnotationStaticLayout(note.text, textPaint, contentW)
                }
                val boxHeightPx = (staticLayout.height + padYPx * 2f).roundToInt().coerceAtLeast(24)
                val offsetX = (note.normX * pageW).roundToInt().coerceIn(0, (pageSize.width - boxWidthPx).coerceAtLeast(0))
                val offsetY = (note.normY * pageH).roundToInt().coerceIn(0, (pageSize.height - boxHeightPx).coerceAtLeast(0))

                val canManipulateBox = isEditMode &&
                    (session.activeTool == PdfEditToolMode.PAN_SELECT ||
                        session.activeTool == PdfEditToolMode.ADD_TEXT ||
                        session.activeTool == PdfEditToolMode.ERASE)

                val boxWidthDp = with(density) { boxWidthPx.toDp() }
                val boxHeightDp = with(density) { boxHeightPx.toDp() }

                val latestNote by rememberUpdatedState(note)
                val latestTool by rememberUpdatedState(session.activeTool)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(offsetX, offsetY) }
                        .size(width = boxWidthDp, height = boxHeightDp)
                        .then(
                            if (canManipulateBox) {
                                Modifier
                                    .pointerInput(note.id, pageSize) {
                                        detectTapGestures(
                                            onTap = {
                                                when (latestTool) {
                                                    PdfEditToolMode.ERASE -> {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        session.removeAnnotation(latestNote.id)
                                                    }
                                                    else -> {
                                                        if (session.selectedAnnotationId == latestNote.id) {
                                                            onRequestEditText(latestNote)
                                                        } else {
                                                            session.selectedAnnotationId = latestNote.id
                                                        }
                                                    }
                                                }
                                            },
                                            onDoubleTap = {
                                                if (latestTool != PdfEditToolMode.ERASE) {
                                                    session.selectedAnnotationId = latestNote.id
                                                    onRequestEditText(latestNote)
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(note.id, pageSize) {
                                        detectDragGestures(
                                            onDragStart = {
                                                if (latestTool != PdfEditToolMode.ERASE) {
                                                    session.selectedAnnotationId = latestNote.id
                                                    session.beginGestureMutation()
                                                }
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (latestTool == PdfEditToolMode.ERASE) return@detectDragGestures
                                                change.consume()
                                                val current = latestNote
                                                val maxNormX = (1f - current.normWidth).coerceAtLeast(0f)
                                                val maxNormY = (1f - (boxHeightPx / pageH)).coerceAtLeast(0f)
                                                val nextX = (current.normX + dragAmount.x / pageW).coerceIn(0f, maxNormX)
                                                val nextY = (current.normY + dragAmount.y / pageH).coerceIn(0f, maxNormY)
                                                session.replaceAnnotationSilently(current.copy(normX = nextX, normY = nextY))
                                            }
                                        )
                                    }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            note.backgroundColorArgb?.let { bg ->
                                val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                    color = bg
                                    style = AndroidPaint.Style.FILL
                                }
                                val r = padXPx * 0.7f
                                nc.drawRoundRect(
                                    AndroidRectF(0f, 0f, size.width, size.height),
                                    r,
                                    r,
                                    bgPaint
                                )
                            }
                            nc.save()
                            nc.translate(padXPx, padYPx)
                            staticLayout.draw(nc)
                            nc.restore()
                        }
                        if (isSelected) {
                            drawRect(
                                color = Color(0xFF2563EB),
                                style = Stroke(
                                    width = 2.5f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                                )
                            )
                        }
                    }

                    // Width resize handle on selected text box (>= 48dp touch area)
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .offset(x = 18.dp)
                                .size(48.dp)
                                .pointerInput(note.id, pageSize) {
                                    detectDragGestures(
                                        onDragStart = { session.beginGestureMutation() },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val current = latestNote
                                            val nextW = (current.normWidth + dragAmount.x / pageW)
                                                .coerceIn(0.16f, (1f - current.normX).coerceAtLeast(0.16f))
                                            session.replaceAnnotationSilently(current.copy(normWidth = nextW))
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF2563EB),
                                border = BorderStroke(2.dp, Color.White),
                                shadowElevation = 3.dp,
                                modifier = Modifier.size(18.dp)
                            ) {}
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSmoothInkPath(
    points: List<Pair<Float, Float>>,
    w: Float,
    h: Float,
    color: Color,
    strokeWidthPx: Float
) {
    if (points.size < 2) return
    val path = Path().apply {
        moveTo(points.first().first * w, points.first().second * h)
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = ((prev.first + curr.first) * 0.5f) * w
            val midY = ((prev.second + curr.second) * 0.5f) * h
            quadraticTo(prev.first * w, prev.second * h, midX, midY)
        }
        lineTo(points.last().first * w, points.last().second * h)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

private fun findAnnotationAtPoint(
    annotations: List<PdfAnnotation>,
    nx: Float,
    ny: Float
): PdfAnnotation? {
    val tolerance = 0.045f
    // Check top-most (last added) first
    for (ann in annotations.asReversed()) {
        when (ann) {
            is PdfAnnotation.TextNote -> {
                val estH = max(0.055f, (ann.fontSizePt / 595f) * 2.2f)
                if (nx in (ann.normX - 0.02f)..(ann.normX + ann.normWidth + 0.02f) &&
                    ny in (ann.normY - 0.02f)..(ann.normY + estH + 0.03f)
                ) {
                    return ann
                }
            }
            is PdfAnnotation.HighlightRect -> {
                val l = min(ann.normLeft, ann.normRight) - tolerance * 0.5f
                val r = max(ann.normLeft, ann.normRight) + tolerance * 0.5f
                val t = min(ann.normTop, ann.normBottom) - tolerance * 0.5f
                val b = max(ann.normTop, ann.normBottom) + tolerance * 0.5f
                if (nx in l..r && ny in t..b) return ann
            }
            is PdfAnnotation.LineMarkup -> {
                if (distanceToSegment(nx, ny, ann.startX, ann.startY, ann.endX, ann.endY) <= tolerance) {
                    return ann
                }
            }
            is PdfAnnotation.InkStroke -> {
                for (i in 0 until ann.points.size - 1) {
                    val a = ann.points[i]
                    val b = ann.points[i + 1]
                    if (distanceToSegment(nx, ny, a.first, a.second, b.first, b.second) <= tolerance) {
                        return ann
                    }
                }
            }
        }
    }
    return null
}

private fun distanceToSegment(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float
): Float {
    val abX = bx - ax
    val abY = by - ay
    val lenSq = abX * abX + abY * abY
    if (lenSq <= 1e-6f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * abX + (py - ay) * abY) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * abX), py - (ay + t * abY))
}

/**
 * Floating Liquid-Glass Top Bar shown while in PDF Edit Mode.
 */
@Composable
internal fun PdfEditTopBar(
    currentPage: Int,
    totalPages: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    canSave: Boolean,
    hazeState: HazeState,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    val barBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val barBorderBrush = remember(isDark) { PdfToolBarPalette.borderBrush(isDark) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 6.dp, start = 8.dp, end = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .shadow(
                    elevation = if (isDark) 10.dp else 8.dp,
                    shape = CircleShape,
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow,
                    clip = false
                )
                .clip(CircleShape)
                .background(brush = barBgBrush, shape = CircleShape)
                .border(
                    width = if (isDark) 1.dp else 1.25.dp,
                    brush = barBorderBrush,
                    shape = CircleShape
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .semantics { contentDescription = "Exit edit mode" }
                    .testTag("pdf_editor_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Edit PDF",
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Page $currentPage of $totalPages",
                    fontFamily = ManropeFontFamily,
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier
                    .semantics { contentDescription = "Undo" }
                    .testTag("pdf_editor_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = if (canUndo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier
                    .semantics { contentDescription = "Redo" }
                    .testTag("pdf_editor_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = null,
                    tint = if (canRedo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .padding(end = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (canSave) colors.accent else colors.softAccent,
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(CircleShape)
                        .clickable(enabled = canSave, onClick = onSave)
                        .testTag("pdf_editor_save_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = if (canSave) Color.White else colors.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Save",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (canSave) Color.White else colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating Liquid-Glass Bottom Annotation Dock with contextual text formatting & markup controls.
 */
@Composable
internal fun PdfEditBottomDock(
    session: PdfAnnotationSessionState,
    currentPageIndex: Int,
    hazeState: HazeState,
    onAddTextOnCurrentPage: () -> Unit,
    onEditSelectedText: (PdfAnnotation.TextNote) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    val barBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val barBorderBrush = remember(isDark) { PdfToolBarPalette.borderBrush(isDark) }
    val selectedNote = session.selectedTextNote
    val currentPageHasEdits = remember(session.annotations, currentPageIndex) {
        session.annotations.any { it.pageIndex == currentPageIndex }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Contextual sub-bar (selected text quick formatting OR ink/highlight colors & thickness)
        val contextShape = RoundedCornerShape(22.dp)
        Surface(
            shape = contextShape,
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isDark) 10.dp else 8.dp,
                    shape = contextShape,
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow,
                    clip = false
                )
                .clip(contextShape)
                .background(brush = barBgBrush, shape = contextShape)
                .border(
                    width = if (isDark) 1.dp else 1.25.dp,
                    brush = barBorderBrush,
                    shape = contextShape
                )
        ) {
            AnimatedContent(
                targetState = selectedNote?.id ?: session.activeTool.name,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "pdf_edit_context_strip"
            ) { _ ->
                when {
                    selectedNote != null -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            QuickStyleChip(
                                icon = Icons.Outlined.Edit,
                                label = "Edit",
                                selected = false,
                                onClick = { onEditSelectedText(selectedNote) }
                            )
                            QuickToggleIconButton(
                                icon = Icons.Outlined.FormatBold,
                                description = "Bold",
                                selected = selectedNote.isBold,
                                onClick = {
                                    session.updateTextNote(selectedNote.copy(isBold = !selectedNote.isBold))
                                }
                            )
                            QuickToggleIconButton(
                                icon = Icons.Outlined.FormatItalic,
                                description = "Italic",
                                selected = selectedNote.isItalic,
                                onClick = {
                                    session.updateTextNote(selectedNote.copy(isItalic = !selectedNote.isItalic))
                                }
                            )
                            QuickToggleIconButton(
                                icon = Icons.Outlined.FormatUnderlined,
                                description = "Underline",
                                selected = selectedNote.isUnderline,
                                onClick = {
                                    session.updateTextNote(selectedNote.copy(isUnderline = !selectedNote.isUnderline))
                                }
                            )
                            QuickToggleIconButton(
                                icon = Icons.Outlined.FormatStrikethrough,
                                description = "Strikethrough",
                                selected = selectedNote.isStrikethrough,
                                onClick = {
                                    session.updateTextNote(selectedNote.copy(isStrikethrough = !selectedNote.isStrikethrough))
                                }
                            )
                            IconButton(
                                onClick = {
                                    val nextSize = (selectedNote.fontSizePt - 2f).coerceAtLeast(10f)
                                    session.updateTextNote(selectedNote.copy(fontSizePt = nextSize))
                                },
                                modifier = Modifier.semantics { contentDescription = "Decrease text size" }
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "${selectedNote.fontSizePt.roundToInt()}pt",
                                fontFamily = ManropeFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = colors.textPrimary
                            )
                            IconButton(
                                onClick = {
                                    val nextSize = (selectedNote.fontSizePt + 2f).coerceAtMost(36f)
                                    session.updateTextNote(selectedNote.copy(fontSizePt = nextSize))
                                },
                                modifier = Modifier.semantics { contentDescription = "Increase text size" }
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { session.removeAnnotation(selectedNote.id) },
                                modifier = Modifier.semantics { contentDescription = "Delete text" }
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    session.activeTool == PdfEditToolMode.HIGHLIGHT ||
                        session.activeTool == PdfEditToolMode.UNDERLINE ||
                        session.activeTool == PdfEditToolMode.STRIKETHROUGH ||
                        session.activeTool == PdfEditToolMode.DRAW_PEN -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MarkupColorSwatches.forEach { (label, argb) ->
                                val selected = session.markupColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { session.markupColorArgb = argb }
                                        .semantics { contentDescription = "$label color" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (selected) 26.dp else 21.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) colors.textPrimary else Color.White.copy(alpha = 0.7f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                            if (session.activeTool == PdfEditToolMode.DRAW_PEN ||
                                session.activeTool == PdfEditToolMode.HIGHLIGHT
                            ) {
                                Spacer(modifier = Modifier.width(4.dp))
                                PdfStrokePreset.entries.forEach { preset ->
                                    val selected = session.strokePreset == preset
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) colors.accent.copy(alpha = if (isDark) 0.24f else 0.16f) else Color.Transparent,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) colors.accent else PdfToolBarPalette.controlBorder(isDark)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable { session.strokePreset = preset }
                                    ) {
                                        Text(
                                            text = preset.label,
                                            fontFamily = ManropeFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = if (selected) colors.accent else colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    session.activeTool == PdfEditToolMode.ADD_TEXT -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Tap anywhere on a page to add text",
                                fontFamily = ManropeFontFamily,
                                fontSize = 12.5.sp,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            QuickStyleChip(
                                icon = Icons.Rounded.Add,
                                label = "Add here",
                                selected = true,
                                onClick = onAddTextOnCurrentPage
                            )
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (session.activeTool == PdfEditToolMode.ERASE) {
                                    "Tap any text, highlight, line, or ink to erase"
                                } else {
                                    "Scroll pages or tap & drag text boxes"
                                },
                                fontFamily = ManropeFontFamily,
                                fontSize = 12.5.sp,
                                color = colors.textSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentPageHasEdits) {
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = { session.clearPage(currentPageIndex) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "Clear page",
                                        fontFamily = ManropeFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = colors.danger
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary tool row
        val primaryBarShape = RoundedCornerShape(26.dp)
        Surface(
            shape = primaryBarShape,
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (isDark) 12.dp else 10.dp,
                    shape = primaryBarShape,
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow,
                    clip = false
                )
                .clip(primaryBarShape)
                .background(brush = barBgBrush, shape = primaryBarShape)
                .border(
                    width = if (isDark) 1.dp else 1.25.dp,
                    brush = barBorderBrush,
                    shape = primaryBarShape
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                PdfEditToolButton(
                    icon = Icons.Outlined.PanTool,
                    label = PdfEditToolMode.PAN_SELECT.label,
                    selected = session.activeTool == PdfEditToolMode.PAN_SELECT,
                    onClick = { session.selectTool(PdfEditToolMode.PAN_SELECT) },
                    testTag = "pdf_tool_scroll"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.TextFields,
                    label = PdfEditToolMode.ADD_TEXT.label,
                    selected = session.activeTool == PdfEditToolMode.ADD_TEXT,
                    onClick = { session.selectTool(PdfEditToolMode.ADD_TEXT) },
                    testTag = "pdf_tool_text"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.BorderColor,
                    label = PdfEditToolMode.HIGHLIGHT.label,
                    selected = session.activeTool == PdfEditToolMode.HIGHLIGHT,
                    onClick = { session.selectTool(PdfEditToolMode.HIGHLIGHT) },
                    testTag = "pdf_tool_highlight"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.FormatUnderlined,
                    label = PdfEditToolMode.UNDERLINE.label,
                    selected = session.activeTool == PdfEditToolMode.UNDERLINE,
                    onClick = { session.selectTool(PdfEditToolMode.UNDERLINE) },
                    testTag = "pdf_tool_underline"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.FormatStrikethrough,
                    label = PdfEditToolMode.STRIKETHROUGH.label,
                    selected = session.activeTool == PdfEditToolMode.STRIKETHROUGH,
                    onClick = { session.selectTool(PdfEditToolMode.STRIKETHROUGH) },
                    testTag = "pdf_tool_strike"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.Draw,
                    label = PdfEditToolMode.DRAW_PEN.label,
                    selected = session.activeTool == PdfEditToolMode.DRAW_PEN,
                    onClick = { session.selectTool(PdfEditToolMode.DRAW_PEN) },
                    testTag = "pdf_tool_draw"
                )
                PdfEditToolButton(
                    icon = Icons.Outlined.AutoFixNormal,
                    label = PdfEditToolMode.ERASE.label,
                    selected = session.activeTool == PdfEditToolMode.ERASE,
                    onClick = { session.selectTool(PdfEditToolMode.ERASE) },
                    testTag = "pdf_tool_erase"
                )
            }
        }
    }
}

@Composable
private fun PdfEditToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.accent.copy(alpha = if (isDark) 0.26f else 0.16f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.accent.copy(alpha = 0.40f)) else null,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.accent else colors.textPrimary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
                color = if (selected) colors.accent else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickToggleIconButton(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = JupitorxTheme.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description }
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) colors.softAccent else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.textPrimary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun QuickStyleChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Surface(
        shape = CircleShape,
        color = if (selected) colors.softAccent else colors.subtleChipSurface,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.textPrimary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = if (selected) colors.accent else colors.textPrimary
            )
        }
    }
}

/**
 * Rich text formatting dialog with live preview, Bold, Italic, Underline, Strikethrough,
 * font size, text color, and background fill/cover options (works offline including Gujarati).
 */
@Composable
internal fun PdfTextEditorDialog(
    initialNote: PdfAnnotation.TextNote?,
    session: PdfAnnotationSessionState,
    pageIndex: Int,
    normX: Float,
    normY: Float,
    onDismiss: () -> Unit,
    onConfirm: (PdfAnnotation.TextNote) -> Unit
) {
    val colors = JupitorxTheme.colors
    val context = LocalContext.current

    var textValue by remember(initialNote?.id) { mutableStateOf(initialNote?.text.orEmpty()) }
    var isBold by remember(initialNote?.id) { mutableStateOf(initialNote?.isBold ?: session.defaultBold) }
    var isItalic by remember(initialNote?.id) { mutableStateOf(initialNote?.isItalic ?: session.defaultItalic) }
    var isUnderline by remember(initialNote?.id) { mutableStateOf(initialNote?.isUnderline ?: session.defaultUnderline) }
    var isStrikethrough by remember(initialNote?.id) {
        mutableStateOf(initialNote?.isStrikethrough ?: session.defaultStrikethrough)
    }
    var fontSizePt by remember(initialNote?.id) { mutableFloatStateOf(initialNote?.fontSizePt ?: session.defaultFontSizePt) }
    var textColorArgb by remember(initialNote?.id) {
        mutableIntStateOf(initialNote?.colorArgb ?: session.defaultTextColorArgb)
    }
    var bgColorArgb by remember(initialNote?.id) {
        mutableStateOf(if (initialNote != null) initialNote.backgroundColorArgb else session.defaultTextBgArgb)
    }

    val previewNote = remember(
        textValue,
        isBold,
        isItalic,
        isUnderline,
        isStrikethrough,
        fontSizePt,
        textColorArgb,
        bgColorArgb
    ) {
        PdfAnnotation.TextNote(
            pageIndex = pageIndex,
            normX = normX,
            normY = normY,
            text = textValue.ifBlank { "Sample PDF text preview" },
            fontSizePt = fontSizePt,
            colorArgb = textColorArgb,
            backgroundColorArgb = bgColorArgb,
            isBold = isBold,
            isItalic = isItalic,
            isUnderline = isUnderline,
            isStrikethrough = isStrikethrough
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (initialNote == null) "Add text to page ${pageIndex + 1}" else "Edit text",
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.semantics { contentDescription = "Close text editor" }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = colors.textSecondary)
                    }
                }

                // Live WYSIWYG StaticLayout preview card (adapts when light ink has no background fill)
                val density = LocalDensity.current
                val inkLum = run {
                    val c = previewNote.colorArgb
                    val r = android.graphics.Color.red(c)
                    val g = android.graphics.Color.green(c)
                    val b = android.graphics.Color.blue(c)
                    0.299 * r + 0.587 * g + 0.114 * b
                }
                val previewCardBg = if (previewNote.backgroundColorArgb == null && inkLum > 195.0) {
                    Color(0xFF1E2538)
                } else {
                    Color(0xFFF6F8FC)
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = previewCardBg,
                    border = BorderStroke(1.dp, colors.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp, max = 160.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val contentWPx = with(density) { (maxWidth - 16.dp).toPx() }.roundToInt().coerceAtLeast(48)
                        val previewPaint = remember(previewNote, contentWPx) {
                            PdfToolsEngine.buildAnnotationTextPaint(
                                context = context,
                                note = previewNote,
                                textSizePx = with(density) { (fontSizePt * 1.15f).sp.toPx() }.coerceIn(20f, 68f)
                            )
                        }
                        val previewLayout = remember(previewNote.text, previewPaint, contentWPx) {
                            PdfToolsEngine.buildAnnotationStaticLayout(
                                text = previewNote.text,
                                paint = previewPaint,
                                contentWidthPx = contentWPx
                            )
                        }
                        val canvasHeightDp = with(density) { (previewLayout.height + 16).toDp() }.coerceAtLeast(32.dp)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(canvasHeightDp)
                        ) {
                            drawIntoCanvas { canvas ->
                                val nc = canvas.nativeCanvas
                                previewNote.backgroundColorArgb?.let { bg ->
                                    val bgPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                        color = bg
                                        style = AndroidPaint.Style.FILL
                                    }
                                    nc.drawRoundRect(
                                        AndroidRectF(0f, 0f, size.width, size.height),
                                        12f,
                                        12f,
                                        bgPaint
                                    )
                                }
                                nc.save()
                                nc.translate(8f, 6f)
                                previewLayout.draw(nc)
                                nc.restore()
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    placeholder = {
                        Text(
                            text = "Type note, heading, or Gujarati text…",
                            fontFamily = ManropeFontFamily,
                            color = colors.textSecondary
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.divider,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_text_editor_input")
                )

                // Formatting toggles row: Bold, Italic, Underline, Strikethrough
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyleFormatToggleButton(
                        icon = Icons.Outlined.FormatBold,
                        label = "Bold",
                        selected = isBold,
                        onClick = { isBold = !isBold },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_text_bold_toggle"
                    )
                    StyleFormatToggleButton(
                        icon = Icons.Outlined.FormatItalic,
                        label = "Italic",
                        selected = isItalic,
                        onClick = { isItalic = !isItalic },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_text_italic_toggle"
                    )
                    StyleFormatToggleButton(
                        icon = Icons.Outlined.FormatUnderlined,
                        label = "Underline",
                        selected = isUnderline,
                        onClick = { isUnderline = !isUnderline },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_text_underline_toggle"
                    )
                    StyleFormatToggleButton(
                        icon = Icons.Outlined.FormatStrikethrough,
                        label = "Strike",
                        selected = isStrikethrough,
                        onClick = { isStrikethrough = !isStrikethrough },
                        modifier = Modifier.weight(1f),
                        testTag = "pdf_text_strike_toggle"
                    )
                }

                // Font size slider
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Font size",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${fontSizePt.roundToInt()} pt",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = colors.accent
                        )
                    }
                    Slider(
                        value = fontSizePt,
                        onValueChange = { fontSizePt = it },
                        valueRange = 10f..36f,
                        colors = SliderDefaults.colors(
                            thumbColor = colors.accent,
                            activeTrackColor = colors.accent
                        )
                    )
                }

                // Text Color
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Text color",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextColorSwatches.forEach { (label, argb) ->
                            val selected = textColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { textColorArgb = argb }
                                    .semantics { contentDescription = "Text color $label" },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 28.dp else 23.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) colors.accent else colors.divider,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }

                // Background highlight / paper cover
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Background fill",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextBackgroundSwatches.forEach { (label, argb) ->
                            val selected = bgColorArgb == argb
                            Surface(
                                shape = CircleShape,
                                color = argb?.let { Color(it) } ?: colors.subtleChipSurface,
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) colors.accent else colors.divider
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { bgColorArgb = argb }
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (argb == null) colors.textPrimary else Color(0xFF121834),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JupitorxSecondaryButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    JupitorxPrimaryButton(
                        text = if (initialNote == null) "Place text" else "Apply",
                        enabled = textValue.isNotBlank(),
                        onClick = {
                            session.defaultBold = isBold
                            session.defaultItalic = isItalic
                            session.defaultUnderline = isUnderline
                            session.defaultStrikethrough = isStrikethrough
                            session.defaultFontSizePt = fontSizePt
                            session.defaultTextColorArgb = textColorArgb
                            session.defaultTextBgArgb = bgColorArgb

                            val note = (initialNote ?: PdfAnnotation.TextNote(
                                pageIndex = pageIndex,
                                normX = normX,
                                normY = normY,
                                text = textValue.trim()
                            )).copy(
                                text = textValue.trim(),
                                fontSizePt = fontSizePt,
                                colorArgb = textColorArgb,
                                backgroundColorArgb = bgColorArgb,
                                isBold = isBold,
                                isItalic = isItalic,
                                isUnderline = isUnderline,
                                isStrikethrough = isStrikethrough
                            )
                            onConfirm(note)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pdf_text_editor_confirm")
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleFormatToggleButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    val colors = JupitorxTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.softAccent else colors.subtleChipSurface,
        border = BorderStroke(1.dp, if (selected) colors.accent else colors.divider),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.accent else colors.textPrimary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp,
                color = if (selected) colors.accent else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun PdfSavingEditsDialog(
    progress: Float,
    statusLabel: String,
    onCancel: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Saving edited PDF",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = statusLabel,
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0.05f, 1f) },
                    color = colors.accent,
                    trackColor = colors.softAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCancel) {
                        Text(
                            text = "Cancel",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.danger
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PdfEditsSavedDialog(
    output: PdfToolOutput,
    onOpenEdited: () -> Unit,
    onSaveCopyToDevice: () -> Unit,
    onShare: () -> Unit,
    onKeepEditing: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Dialog(onDismissRequest = onKeepEditing) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Edited PDF saved",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "Saved as a new copy (${output.file.name}) so your original PDF stays untouched.",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
                JupitorxPrimaryButton(
                    text = "Open edited copy",
                    onClick = onOpenEdited,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSaveCopyToDevice,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.divider),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to…", fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, colors.divider),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                TextButton(
                    onClick = onKeepEditing,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = "Keep editing",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
internal fun PdfDiscardEditsDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
    onSaveAndExit: () -> Unit
) {
    val colors = JupitorxTheme.colors
    Dialog(onDismissRequest = onKeepEditing) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Unsaved edits",
                    style = JupitorxTextStyles.SectionTitle,
                    color = colors.textPrimary
                )
                Text(
                    text = "Save your highlights, text, or drawings as a new PDF copy before exiting edit mode?",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
                JupitorxPrimaryButton(
                    text = "Save new copy",
                    onClick = onSaveAndExit,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JupitorxSecondaryButton(
                        text = "Keep editing",
                        onClick = onKeepEditing,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onDiscard,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.danger.copy(alpha = 0.14f),
                            contentColor = colors.danger
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "Discard",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
