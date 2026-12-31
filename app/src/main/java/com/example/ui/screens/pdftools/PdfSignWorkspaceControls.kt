package com.example.ui.screens.pdftools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Rotate90DegreesCcw
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.pdf.SignatureTransform
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class SignControlTab(val label: String, val icon: ImageVector) {
    ADJUST("Adjust", Icons.Rounded.Edit),
    ROTATE("Rotate", Icons.Rounded.RotateRight),
    SIZE("Size", Icons.Rounded.AspectRatio)
}

internal val SignAccentBlue = Color(0xFF5A57FF)
internal val SignAccentViolet = Color(0xFF7C4DFF)

/**
 * Glassmorphic precision bottom sheet matching the Place Signature reference design:
 * - 3-tab bar: Adjust | Rotate | Size
 * - Adjust tab: Size / Rotation / Opacity sliders + %/° pills on left, Position D-pad on right
 * - Rotate tab: Fine rotation slider + -1°/+1°/-90°/+90°/0° pills
 * - Size tab: Live X/Y/W/H PDF points, -5%/+5%, Fine 0.1pt, Snap, Center, Undo/Redo, Apply page/all
 * - Dual bottom CTA row: Reset + Done
 */
@Composable
internal fun SignPrecisionBottomPanel(
    session: PdfSignSessionState,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    val transform = session.selectedTransformOrNull()
    val hasSelection = transform != null
    val hasDraft = session.activeTransform != null && session.activeAsset != null
    var activeTab by remember { mutableStateOf(SignControlTab.ADJUST) }

    val sheetBgBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val sheetBorder = if (isDark) Color(0xFF3B4878) else PdfToolBarPalette.dividerColor(false)
    val pillBg = if (isDark) Color(0xFF1F1C3D) else Color(0xFFF6F8FD)
    val pillBorder = if (isDark) Color(0xFF3E3A6B) else PdfToolBarPalette.controlBorder(false)
    val labelColor = if (isDark) Color(0xFFD9DCF0) else colors.textSecondary
    val primaryText = if (isDark) Color.White else colors.textPrimary
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    Surface(
        color = Color.Transparent,
        shape = sheetShape,
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(brush = sheetBgBrush, shape = sheetShape)
            .border(width = 1.dp, color = sheetBorder, shape = sheetShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Subtle drag handle indicator
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF6B6E94) else colors.divider)
            )

            // 3-tab segmented switcher (Adjust | Rotate | Size)
            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0xFF1B1835) else Color(0xFFD4DDF2),
                border = BorderStroke(1.dp, sheetBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SignControlTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.background(
                                            Brush.horizontalGradient(listOf(SignAccentBlue, SignAccentViolet))
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { activeTab = tab }
                                .testTag("sign_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = if (selected) Color.White else labelColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = tab.label,
                                    fontFamily = ManropeFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 13.5.sp,
                                    color = if (selected) Color.White else labelColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (transform == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (session.placedSignatures.isNotEmpty()) {
                            "Tap a signature on the page to edit, or tap + New"
                        } else {
                            "Tap + New to draw or import a signature"
                        },
                        fontFamily = ManropeFontFamily,
                        fontSize = 13.5.sp,
                        color = labelColor,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                when (activeTab) {
                    SignControlTab.ADJUST -> {
                        AdjustTabContent(
                            session = session,
                            transform = transform,
                            isDark = isDark,
                            pillBg = pillBg,
                            pillBorder = pillBorder,
                            labelColor = labelColor,
                            primaryText = primaryText
                        )
                    }

                    SignControlTab.ROTATE -> {
                        RotateTabContent(
                            session = session,
                            transform = transform,
                            isDark = isDark,
                            pillBg = pillBg,
                            pillBorder = pillBorder,
                            labelColor = labelColor,
                            primaryText = primaryText
                        )
                    }

                    SignControlTab.SIZE -> {
                        SizeAndPrecisionTabContent(
                            session = session,
                            transform = transform,
                            hasDraft = hasDraft,
                            isDark = isDark,
                            pillBg = pillBg,
                            pillBorder = pillBorder,
                            labelColor = labelColor,
                            primaryText = primaryText
                        )
                    }
                }
            }

            // Bottom dual action buttons matching reference photo: Reset | Done
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillBg,
                    border = BorderStroke(1.dp, pillBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .clickable(enabled = hasSelection) { session.resetSelectedTransform() }
                        .testTag("sign_reset_button")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = if (hasSelection) primaryText else labelColor.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reset",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (hasSelection) primaryText else labelColor.copy(alpha = 0.4f)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .clip(CircleShape)
                        .background(
                            if (session.hasAnyPlacementToSave) {
                                Brush.horizontalGradient(listOf(SignAccentBlue, SignAccentViolet))
                            } else {
                                Brush.horizontalGradient(
                                    listOf(SignAccentBlue.copy(alpha = 0.4f), SignAccentViolet.copy(alpha = 0.4f))
                                )
                            }
                        )
                        .clickable(enabled = true, onClick = onDoneClick)
                        .testTag("sign_done_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Done",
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

@Composable
private fun AdjustTabContent(
    session: PdfSignSessionState,
    transform: SignatureTransform,
    isDark: Boolean,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    primaryText: Color
) {
    val pageW = session.currentPageSizePt.widthPt.coerceAtLeast(1f)
    val sizeFraction = (transform.widthPt / pageW).coerceIn(0.08f, 0.92f)
    val sizePct = (sizeFraction * 100f).roundToInt()
    val rotDeg = transform.rotationDeg.roundToInt()
    val opacityPct = (transform.opacity * 100f).roundToInt()
    val stepPt = if (session.fineMode) 0.1f else 2.0f

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Left sliders column: Size, Rotation, Opacity
        Column(
            modifier = Modifier.weight(1.45f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            LabeledSliderRow(
                label = "Size",
                value = sizeFraction,
                range = 0.10f..0.92f,
                readout = "$sizePct%",
                isDark = isDark,
                pillBg = pillBg,
                pillBorder = pillBorder,
                labelColor = labelColor,
                primaryText = primaryText,
                testTag = "sign_adjust_size_slider",
                onValueChange = { session.setWidthFraction(it, recordUndo = false) },
                onStart = { session.beginGestureEdit() },
                onEnd = { session.endGestureEdit() }
            )
            LabeledSliderRow(
                label = "Rotation",
                value = transform.rotationDeg.coerceIn(-180f, 180f),
                range = -180f..180f,
                readout = "${rotDeg}°",
                isDark = isDark,
                pillBg = pillBg,
                pillBorder = pillBorder,
                labelColor = labelColor,
                primaryText = primaryText,
                testTag = "sign_adjust_rotation_slider",
                onValueChange = { session.setRotationDeg(it, recordUndo = false) },
                onStart = { session.beginGestureEdit() },
                onEnd = { session.endGestureEdit() }
            )
            LabeledSliderRow(
                label = "Opacity",
                value = transform.opacity.coerceIn(0.10f, 1f),
                range = 0.10f..1f,
                readout = "$opacityPct%",
                isDark = isDark,
                pillBg = pillBg,
                pillBorder = pillBorder,
                labelColor = labelColor,
                primaryText = primaryText,
                testTag = "sign_adjust_opacity_slider",
                onValueChange = { session.setOpacity(it, recordUndo = false) },
                onStart = { session.beginGestureEdit() },
                onEnd = { session.endGestureEdit() }
            )
        }

        // Subtle divider
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(124.dp)
                .background(if (isDark) Color(0xFF332F5C) else JupitorxTheme.colors.divider)
        )

        // Right Position D-pad column
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Position",
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = labelColor
            )
            RepeatArrowButton(
                icon = Icons.Rounded.KeyboardArrowUp,
                description = "Move up",
                testTag = "sign_arrow_up",
                bg = pillBg,
                border = pillBorder,
                tint = primaryText,
                onPressStart = { session.beginGestureEdit() },
                onStep = { mult -> session.moveByPt(0f, -stepPt * mult, recordUndo = false) },
                onPressEnd = { session.endGestureEdit() }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RepeatArrowButton(
                    icon = Icons.Rounded.KeyboardArrowLeft,
                    description = "Move left",
                    testTag = "sign_arrow_left",
                    bg = pillBg,
                    border = pillBorder,
                    tint = primaryText,
                    onPressStart = { session.beginGestureEdit() },
                    onStep = { mult -> session.moveByPt(-stepPt * mult, 0f, recordUndo = false) },
                    onPressEnd = { session.endGestureEdit() }
                )
                RepeatArrowButton(
                    icon = Icons.Rounded.KeyboardArrowRight,
                    description = "Move right",
                    testTag = "sign_arrow_right",
                    bg = pillBg,
                    border = pillBorder,
                    tint = primaryText,
                    onPressStart = { session.beginGestureEdit() },
                    onStep = { mult -> session.moveByPt(stepPt * mult, 0f, recordUndo = false) },
                    onPressEnd = { session.endGestureEdit() }
                )
            }
            RepeatArrowButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                description = "Move down",
                testTag = "sign_arrow_down",
                bg = pillBg,
                border = pillBorder,
                tint = primaryText,
                onPressStart = { session.beginGestureEdit() },
                onStep = { mult -> session.moveByPt(0f, stepPt * mult, recordUndo = false) },
                onPressEnd = { session.endGestureEdit() }
            )
        }
    }
}

@Composable
private fun RotateTabContent(
    session: PdfSignSessionState,
    transform: SignatureTransform,
    isDark: Boolean,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    primaryText: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LabeledSliderRow(
            label = "Angle",
            value = transform.rotationDeg.coerceIn(-180f, 180f),
            range = -180f..180f,
            readout = "${transform.rotationDeg.roundToInt()}°",
            isDark = isDark,
            pillBg = pillBg,
            pillBorder = pillBorder,
            labelColor = labelColor,
            primaryText = primaryText,
            testTag = "sign_rotate_slider",
            onValueChange = { session.setRotationDeg(it, recordUndo = false) },
            onStart = { session.beginGestureEdit() },
            onEnd = { session.endGestureEdit() }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniPillButton("−90°", Icons.Rounded.Rotate90DegreesCcw, pillBg, pillBorder, primaryText, "sign_rotate_minus_90") {
                session.rotateByDeg(-90f)
            }
            MiniPillButton("−1°", null, pillBg, pillBorder, primaryText, "sign_rotate_minus_1") {
                session.rotateByDeg(-1f)
            }
            MiniPillButton("0°", Icons.Rounded.Refresh, pillBg, pillBorder, primaryText, "sign_rotate_zero") {
                session.setRotationDeg(0f, recordUndo = true)
            }
            MiniPillButton("+1°", null, pillBg, pillBorder, primaryText, "sign_rotate_plus_1") {
                session.rotateByDeg(1f)
            }
            MiniPillButton("+90°", Icons.Rounded.Rotate90DegreesCw, pillBg, pillBorder, primaryText, "sign_rotate_90") {
                session.rotateByDeg(90f)
            }
        }
    }
}

@Composable
private fun SizeAndPrecisionTabContent(
    session: PdfSignSessionState,
    transform: SignatureTransform,
    hasDraft: Boolean,
    isDark: Boolean,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    primaryText: Color
) {
    val xStr = String.format(Locale.US, "%.1f", transform.xPt)
    val yStr = String.format(Locale.US, "%.1f", transform.yPt)
    val wStr = String.format(Locale.US, "%.1f", transform.widthPt)
    val hStr = String.format(Locale.US, "%.1f", transform.heightPt)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Exact PDF-point coordinates + -5% / +5% step buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = pillBg,
                border = BorderStroke(1.dp, pillBorder),
                modifier = Modifier
                    .weight(1f)
                    .testTag("sign_coords_readout")
            ) {
                Text(
                    text = "X $xStr  Y $yStr  W $wStr  H $hStr pt",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    color = primaryText,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            RepeatIconButton(
                icon = Icons.Rounded.Remove,
                description = "Decrease size 5%",
                testTag = "sign_size_minus",
                bg = pillBg,
                border = pillBorder,
                tint = primaryText,
                onPressStart = { session.beginGestureEdit() },
                onStep = { session.scaleByFactor(0.95f, recordUndo = false) },
                onPressEnd = { session.endGestureEdit() }
            )
            Spacer(modifier = Modifier.width(6.dp))
            RepeatIconButton(
                icon = Icons.Rounded.Add,
                description = "Increase size 5%",
                testTag = "sign_size_plus",
                bg = pillBg,
                border = pillBorder,
                tint = primaryText,
                onPressStart = { session.beginGestureEdit() },
                onStep = { session.scaleByFactor(1.05f, recordUndo = false) },
                onPressEnd = { session.endGestureEdit() }
            )
        }

        // Precision toggles & multi-page actions
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToggleChip(
                label = if (session.fineMode) "Fine 0.1pt" else "Normal 1pt",
                active = session.fineMode,
                isDark = isDark,
                pillBg = pillBg,
                pillBorder = pillBorder,
                labelColor = labelColor,
                testTag = "sign_fine_mode_toggle",
                onClick = { session.fineMode = !session.fineMode }
            )
            ToggleChip(
                label = "Snap",
                icon = Icons.Rounded.GridOn,
                active = session.snapEnabled,
                isDark = isDark,
                pillBg = pillBg,
                pillBorder = pillBorder,
                labelColor = labelColor,
                testTag = "sign_snap_toggle",
                onClick = { session.snapEnabled = !session.snapEnabled }
            )
            MiniPillButton("Center", Icons.Rounded.CenterFocusStrong, pillBg, pillBorder, primaryText, "sign_center_button") {
                session.centerOnPage()
            }
            IconButton(
                onClick = { session.undo() },
                enabled = session.canUndo,
                modifier = Modifier
                    .semantics { contentDescription = "Undo" }
                    .testTag("sign_undo_placement")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = if (session.canUndo) primaryText else labelColor.copy(alpha = 0.35f)
                )
            }
            IconButton(
                onClick = { session.redo() },
                enabled = session.canRedo,
                modifier = Modifier
                    .semantics { contentDescription = "Redo" }
                    .testTag("sign_redo_placement")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = null,
                    tint = if (session.canRedo) primaryText else labelColor.copy(alpha = 0.35f)
                )
            }
            MiniPillButton(
                label = "Apply page",
                icon = Icons.Rounded.Check,
                bg = if (hasDraft) pillBg else pillBg.copy(alpha = 0.5f),
                border = pillBorder,
                fg = if (hasDraft) primaryText else labelColor.copy(alpha = 0.4f),
                testTag = "sign_apply_page_button",
                enabled = hasDraft
            ) {
                session.applyToCurrentPage()
            }
            MiniPillButton(
                label = "Apply all",
                icon = Icons.Rounded.DoneAll,
                bg = if (session.totalPages > 1) pillBg else pillBg.copy(alpha = 0.5f),
                border = pillBorder,
                fg = if (session.totalPages > 1) primaryText else labelColor.copy(alpha = 0.4f),
                testTag = "sign_apply_all_button",
                enabled = session.totalPages > 1
            ) {
                session.applyToAllPages()
            }
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    isDark: Boolean,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    primaryText: Color,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onStart: () -> Unit,
    onEnd: () -> Unit
) {
    val latestStart by rememberUpdatedState(onStart)
    val latestEnd by rememberUpdatedState(onEnd)
    var dragging by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontFamily = ManropeFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            color = labelColor,
            modifier = Modifier.width(52.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { next ->
                if (!dragging) {
                    dragging = true
                    latestStart()
                }
                onValueChange(next)
            },
            onValueChangeFinished = {
                if (dragging) {
                    dragging = false
                    latestEnd()
                }
            },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = SignAccentViolet,
                inactiveTrackColor = if (isDark) Color(0xFF2B284C) else JupitorxTheme.colors.divider
            ),
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .testTag(testTag)
        )
        Surface(
            shape = CircleShape,
            color = pillBg,
            border = BorderStroke(1.dp, pillBorder),
            modifier = Modifier.widthIn(min = 50.dp)
        ) {
            Text(
                text = readout,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                color = primaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ToggleChip(
    label: String,
    active: Boolean,
    isDark: Boolean,
    pillBg: Color,
    pillBorder: Color,
    labelColor: Color,
    testTag: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val activeFg = if (isDark) Color.White else SignAccentBlue
    Surface(
        shape = CircleShape,
        color = if (active) SignAccentBlue.copy(alpha = if (isDark) 0.25f else 0.16f) else pillBg,
        border = BorderStroke(1.dp, if (active) SignAccentBlue else pillBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) activeFg else labelColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 12.sp,
                color = if (active) activeFg else labelColor
            )
        }
    }
}

@Composable
private fun MiniPillButton(
    label: String,
    icon: ImageVector?,
    bg: Color,
    border: Color,
    fg: Color,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                fontFamily = ManropeFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RepeatArrowButton(
    icon: ImageVector,
    description: String,
    testTag: String,
    bg: Color,
    border: Color,
    tint: Color,
    onPressStart: () -> Unit,
    onStep: (Float) -> Unit,
    onPressEnd: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val currentStep by rememberUpdatedState(onStep)
    val currentStart by rememberUpdatedState(onPressStart)
    val currentEnd by rememberUpdatedState(onPressEnd)
    var isPressed by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    currentStart()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentStep(1f)
                    val repeatJob = scope.launch {
                        delay(200L)
                        var ticks = 0
                        while (isActive) {
                            ticks++
                            val mult = when {
                                ticks < 6 -> 1f
                                ticks < 16 -> 2f
                                else -> 4f
                            }
                            val intervalMs = when {
                                ticks < 6 -> 65L
                                ticks < 16 -> 42L
                                else -> 26L
                            }
                            currentStep(mult)
                            delay(intervalMs)
                        }
                    }
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        repeatJob.cancel()
                        isPressed = false
                        currentEnd()
                    }
                }
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = if (isPressed) SignAccentBlue.copy(alpha = 0.24f) else bg,
            border = BorderStroke(1.dp, if (isPressed) SignAccentBlue else border),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isPressed) SignAccentBlue else tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun RepeatIconButton(
    icon: ImageVector,
    description: String,
    testTag: String,
    bg: Color,
    border: Color,
    tint: Color,
    onPressStart: () -> Unit,
    onStep: () -> Unit,
    onPressEnd: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val currentStep by rememberUpdatedState(onStep)
    val currentStart by rememberUpdatedState(onPressStart)
    val currentEnd by rememberUpdatedState(onPressEnd)

    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    currentStart()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentStep()
                    val job = scope.launch {
                        delay(300L)
                        while (isActive) {
                            currentStep()
                            delay(90L)
                        }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                    currentEnd()
                }
            }
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Page picker modal sheet combining a quick page slider and a tappable number grid.
 * Pages that already contain a placed signature show a small accent dot.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SignPagePickerSheet(
    totalPages: Int,
    currentPageIndex: Int,
    signedPageIndices: Set<Int>,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = JupitorxTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sliderPage by remember(currentPageIndex) { mutableIntStateOf(currentPageIndex + 1) }
    val safeTotal = totalPages.coerceAtLeast(1)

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
                .padding(horizontal = JupitorxSpacing.ScreenMargin),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jump to page",
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Your signature stays saved when switching pages",
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close page picker",
                        tint = colors.textSecondary
                    )
                }
            }

            if (safeTotal > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "$sliderPage / $safeTotal",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = SignAccentViolet
                    )
                    Slider(
                        value = sliderPage.toFloat(),
                        onValueChange = { sliderPage = it.roundToInt().coerceIn(1, safeTotal) },
                        onValueChangeFinished = {
                            onSelectPage(sliderPage - 1)
                            onDismiss()
                        },
                        valueRange = 1f..safeTotal.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = SignAccentViolet
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sign_page_slider")
                    )
                }
            }

            val pageNumbers = remember(safeTotal) { (1..safeTotal).toList() }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 56.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = pageNumbers, key = { it }) { pageNum ->
                    val idx = pageNum - 1
                    val isCurrent = idx == currentPageIndex
                    val hasSig = idx in signedPageIndices
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = when {
                            isCurrent -> SignAccentBlue
                            hasSig -> SignAccentBlue.copy(alpha = 0.2f)
                            else -> colors.card
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = when {
                                isCurrent -> SignAccentBlue
                                hasSig -> SignAccentViolet.copy(alpha = 0.55f)
                                else -> colors.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectPage(idx)
                                onDismiss()
                            }
                            .testTag("sign_page_grid_$pageNum")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$pageNum",
                                fontFamily = InterFontFamily,
                                fontWeight = if (isCurrent || hasSig) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp,
                                color = if (isCurrent) Color.White else colors.textPrimary
                            )
                            if (hasSig) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isCurrent) Color.White else SignAccentViolet)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
