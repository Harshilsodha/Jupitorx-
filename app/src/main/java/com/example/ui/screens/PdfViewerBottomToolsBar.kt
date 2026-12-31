package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.pressScale
import com.example.ui.screens.pdftools.PdfToolType
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.PdfToolBarPalette
import dev.chrisbanes.haze.HazeState

@Immutable
private data class ViewerDockAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val iconColor: Color,
    val isHighlighted: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Floating horizontally scrollable bottom tools bar for the PDF viewer.
 * Uses a distinct tinted surface and crisp border in Light mode so it stands out cleanly
 * above white document pages, paired with vibrant per-tool icon colors and tinted badges.
 */
@Composable
internal fun PdfViewerBottomToolsBar(
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState,
    isDecryptedLockedPdf: Boolean,
    onEditPdf: () -> Unit,
    onOpenPdfTool: (PdfToolType) -> Unit,
    onOpenAllTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JupitorxTheme.colors
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val rowState = rememberLazyListState()

    val canScrollStart by remember {
        derivedStateOf { rowState.canScrollBackward }
    }
    val canScrollEnd by remember {
        derivedStateOf { rowState.canScrollForward }
    }

    val actions = remember(isDecryptedLockedPdf, isDark, onEditPdf, onOpenPdfTool, onOpenAllTools) {
        listOf(
            ViewerDockAction(
                id = "edit",
                label = "Edit",
                icon = Icons.Outlined.Edit,
                iconColor = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                isHighlighted = true,
                onClick = onEditPdf
            ),
            ViewerDockAction(
                id = "sign",
                label = "Sign",
                icon = Icons.Rounded.Draw,
                iconColor = if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED),
                onClick = { onOpenPdfTool(PdfToolType.SIGN) }
            ),
            ViewerDockAction(
                id = "watermark",
                label = "Watermark",
                icon = Icons.Rounded.AutoFixHigh,
                iconColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                onClick = { onOpenPdfTool(PdfToolType.WATERMARK) }
            ),
            ViewerDockAction(
                id = "compress",
                label = "Compress",
                icon = Icons.Rounded.Compress,
                iconColor = if (isDark) Color(0xFF34D399) else Color(0xFF059669),
                onClick = { onOpenPdfTool(PdfToolType.COMPRESS) }
            ),
            ViewerDockAction(
                id = "split",
                label = "Split",
                icon = Icons.Rounded.ContentCut,
                iconColor = if (isDark) Color(0xFFFB7185) else Color(0xFFE11D48),
                onClick = { onOpenPdfTool(PdfToolType.SPLIT) }
            ),
            ViewerDockAction(
                id = "organise",
                label = "Organise",
                icon = Icons.Rounded.GridView,
                iconColor = if (isDark) Color(0xFF22D3EE) else Color(0xFF0891B2),
                onClick = { onOpenPdfTool(PdfToolType.EDIT_PAGES) }
            ),
            ViewerDockAction(
                id = if (isDecryptedLockedPdf) "unlock" else "lock",
                label = if (isDecryptedLockedPdf) "Unlock" else "Lock",
                icon = if (isDecryptedLockedPdf) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                iconColor = if (isDecryptedLockedPdf) {
                    if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                } else {
                    if (isDark) Color(0xFFFB923C) else Color(0xFFEA580C)
                },
                onClick = {
                    onOpenPdfTool(if (isDecryptedLockedPdf) PdfToolType.UNLOCK else PdfToolType.LOCK)
                }
            ),
            ViewerDockAction(
                id = "images",
                label = "Images",
                icon = Icons.Rounded.Collections,
                iconColor = if (isDark) Color(0xFFE879F9) else Color(0xFFC026D3),
                onClick = { onOpenPdfTool(PdfToolType.PDF_TO_IMAGES) }
            ),
            ViewerDockAction(
                id = "merge",
                label = "Merge",
                icon = Icons.Rounded.MergeType,
                iconColor = if (isDark) Color(0xFF818CF8) else Color(0xFF4F46E5),
                onClick = { onOpenPdfTool(PdfToolType.MERGE) }
            ),
            ViewerDockAction(
                id = "more",
                label = "More",
                icon = Icons.Rounded.MoreHoriz,
                iconColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF334155),
                onClick = onOpenAllTools
            )
        )
    }

    val barShape = RoundedCornerShape(28.dp)
    val barBackgroundBrush = remember(isDark) { PdfToolBarPalette.backgroundBrush(isDark) }
    val barBorderBrush = remember(isDark) { PdfToolBarPalette.borderBrush(isDark) }
    val fadeBaseColor = PdfToolBarPalette.fadeColor(isDark)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = if (isDark) 12.dp else 10.dp,
                    shape = barShape,
                    ambientColor = colors.softShadow,
                    spotColor = colors.softShadow,
                    clip = false
                )
                .clip(barShape)
                .background(brush = barBackgroundBrush, shape = barShape)
                .border(
                    width = if (isDark) 1.dp else 1.25.dp,
                    brush = barBorderBrush,
                    shape = barShape
                )
                .testTag("pdf_viewer_bottom_tools_bar")
        ) {
            LazyRow(
                state = rowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_viewer_bottom_tools_row"),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(items = actions, key = { it.id }) { action ->
                    val interactionSource = remember { MutableInteractionSource() }
                    val badgeBg = action.iconColor.copy(
                        alpha = when {
                            action.isHighlighted && isDark -> 0.26f
                            action.isHighlighted -> 0.18f
                            isDark -> 0.20f
                            else -> 0.14f
                        }
                    )
                    Column(
                        modifier = Modifier
                            .pressScale(interactionSource)
                            .widthIn(min = 66.dp)
                            .heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    action.onClick()
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                            .semantics { contentDescription = action.label }
                            .testTag("viewer_dock_${action.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(badgeBg)
                                .then(
                                    if (action.isHighlighted) {
                                        Modifier.border(
                                            width = 1.dp,
                                            color = action.iconColor.copy(alpha = 0.45f),
                                            shape = CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = null,
                                tint = action.iconColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = action.label,
                            fontFamily = ManropeFontFamily,
                            fontWeight = if (action.isHighlighted) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            color = if (action.isHighlighted) action.iconColor else colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (canScrollStart) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(24.dp)
                        .height(72.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(fadeBaseColor, Color.Transparent)
                            )
                        )
                )
            }

            if (canScrollEnd) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(72.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, fadeBaseColor)
                            )
                        )
                )
            }
        }
    }
}
