package com.example.ui.screens.pdftools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.pdf.PdfSignBitmapHelper
import com.example.data.pdf.SignatureAsset
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import kotlinx.coroutines.launch

private val DrawInkColors = listOf(
    0xFF0F172A.toInt() to "Ink Black",
    0xFF1D4ED8.toInt() to "Royal Blue",
    0xFFB91C1C.toInt() to "Crimson",
    0xFF047857.toInt() to "Forest Green"
)

/**
 * Full-screen offline signature drawing canvas with smooth anti-aliased quadratic Bezier paths,
 * pen thickness slider, white/transparent background preview toggle, Undo, Clear, and Save.
 * Always saves as a tight-cropped transparent PNG ready to reuse across PDF pages.
 */
@Composable
fun PdfSignatureDrawScreen(
    savedSignatures: List<SignatureAsset> = emptyList(),
    onSelectSavedSignature: (SignatureAsset) -> Unit = {},
    onDeleteSavedSignature: (SignatureAsset) -> Unit = {},
    onSignatureSaved: (SignatureAsset) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val colors = JupitorxTheme.colors
    val scope = rememberCoroutineScope()

    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var activeStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var inkColorArgb by remember { mutableIntStateOf(DrawInkColors.first().first) }
    var penThicknessPx by remember { mutableFloatStateOf(10f) }
    var useTransparentPreview by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var latestCanvasAspect by remember { mutableFloatStateOf(1.6f) }

    BackHandler(onBack = onCancel)

    val isDark = colors.isDark
    val barBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val barDividerColor = PdfToolBarPalette.dividerColor(isDark)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        // Top bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = barBgBrush)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .semantics { contentDescription = "Back" }
                    .testTag("draw_sign_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = colors.textPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Draw signature",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 20.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = "Saved as a crisp transparent PNG",
                    style = JupitorxTextStyles.FileDetail,
                    color = colors.textSecondary
                )
            }
            // Background preview toggle: White vs Transparent checkerboard
            Surface(
                shape = CircleShape,
                color = if (useTransparentPreview) colors.softAccent else colors.card,
                border = BorderStroke(
                    1.dp,
                    if (useTransparentPreview) colors.accent else colors.cardBorder
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .clickable { useTransparentPreview = !useTransparentPreview }
                    .testTag("draw_sign_bg_toggle")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = if (useTransparentPreview) "Transparent" else "White",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = if (useTransparentPreview) colors.accent else colors.textPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(barDividerColor)
            )
        }

        // Full-screen smooth drawing canvas
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            val canvasAspect = remember(maxWidth, maxHeight) {
                if (maxHeight.value > 0f) (maxWidth.value / maxHeight.value).coerceIn(0.8f, 3.8f) else 2.2f
            }
            latestCanvasAspect = canvasAspect

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (useTransparentPreview) Color.Transparent else Color.White)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(24.dp))
                    .pointerInput(inkColorArgb, penThicknessPx) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                saveError = null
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
                    .testTag("draw_sign_canvas")
            ) {
                if (useTransparentPreview) {
                    TransparencyCheckerboardCanvas(modifier = Modifier.fillMaxSize())
                }

                // Subtle signature baseline guide
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 36.dp, vertical = 72.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color(0xFF94A3B8).copy(alpha = 0.45f))
                )

                if (strokes.isEmpty() && activeStroke.isEmpty()) {
                    Text(
                        text = "Sign smoothly with your finger",
                        fontFamily = ManropeFontFamily,
                        fontSize = 16.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeScale = size.width / 1000f
                    val drawStrokePx = (penThicknessPx * strokeScale).coerceIn(2.5f, 34f)
                    val color = Color(inkColorArgb)
                    val renderOne: (List<Pair<Float, Float>>) -> Unit = { pts ->
                        if (pts.size == 1) {
                            val pt = pts.first()
                            drawCircle(
                                color = color,
                                radius = drawStrokePx * 0.5f,
                                center = Offset(pt.first * size.width, pt.second * size.height)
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
                                color = color,
                                style = Stroke(
                                    width = drawStrokePx,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                    strokes.forEach(renderOne)
                    if (activeStroke.isNotEmpty()) renderOne(activeStroke)
                }

                // Expose aspect ratio to the Save button below via state holder trick?
                // Even cleaner: place controls cleanly inside Column with a remembered latest aspect
                Surface(
                    shape = CircleShape,
                    color = colors.card.copy(alpha = 0.92f),
                    border = BorderStroke(0.5.dp, colors.cardBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            enabled = strokes.isNotEmpty(),
                            modifier = Modifier
                                .semantics { contentDescription = "Undo stroke" }
                                .testTag("draw_sign_undo")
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
                                .semantics { contentDescription = "Clear canvas" }
                                .testTag("draw_sign_clear")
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

            // Bottom control panel anchored right below the canvas
            saveError?.let { msg ->
                Text(
                    text = msg,
                    color = FilePdfColor,
                    style = JupitorxTextStyles.ShortcutLabel,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                )
            }
        }

        if (savedSignatures.isNotEmpty()) {
            SavedSignaturesStrip(
                savedSignatures = savedSignatures,
                onSelect = onSelectSavedSignature,
                onDelete = onDeleteSavedSignature,
                horizontalPadding = 14.dp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Bottom controls card: ink colors, pen thickness slider, Save button
        val panelShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Surface(
            color = Color.Transparent,
            shape = panelShape,
            modifier = Modifier
                .fillMaxWidth()
                .clip(panelShape)
                .background(brush = barBgBrush, shape = panelShape)
                .border(width = 1.dp, color = barDividerColor, shape = panelShape)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DrawInkColors.forEach { (argb, label) ->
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

                    Text(
                        text = "Pen ${penThicknessPx.toInt()} px",
                        fontFamily = ManropeFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = colors.textSecondary
                    )
                }

                Slider(
                    value = penThicknessPx,
                    onValueChange = { penThicknessPx = it },
                    valueRange = 4f..28f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent
                    ),
                    modifier = Modifier.testTag("draw_sign_thickness_slider")
                )

                JupitorxPrimaryButton(
                    text = if (isSaving) "Saving signature…" else "Save signature",
                    icon = Icons.Rounded.Check,
                    enabled = strokes.isNotEmpty() && !isSaving,
                    onClick = {
                        isSaving = true
                        saveError = null
                        scope.launch {
                            PdfSignBitmapHelper.saveDrawnStrokesToPng(
                                context = context,
                                strokes = strokes.toList(),
                                canvasAspectRatio = latestCanvasAspect,
                                colorArgb = inkColorArgb,
                                strokeThicknessPx = penThicknessPx
                            ).onSuccess { asset ->
                                isSaving = false
                                onSignatureSaved(asset)
                            }.onFailure { err ->
                                isSaving = false
                                saveError = err.message ?: "Could not save signature."
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draw_sign_save")
                )
            }
        }
    }
}

@Composable
internal fun TransparencyCheckerboardCanvas(
    modifier: Modifier = Modifier,
    cellSizeDp: Float = 14f
) {
    Canvas(modifier = modifier) {
        val cellPx = cellSizeDp * density
        val cols = (size.width / cellPx).toInt() + 1
        val rows = (size.height / cellPx).toInt() + 1
        val light = Color(0xFFF3F4F6)
        val dark = Color(0xFFE2E8F0)
        for (r in 0..rows) {
            for (c in 0..cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cellPx, r * cellPx),
                    size = Size(cellPx, cellPx)
                )
            }
        }
    }
}
