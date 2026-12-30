package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentType
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily

/**
 * Crisp 40×50dp folded-corner file badge matching the redesigned Jupitorx document iconography.
 * Uses drawWithCache so paths and strokes are allocated once per size/type/theme.
 */
@Composable
fun FileTypeIcon(
    type: DocumentType,
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    height: Dp = 50.dp,
    cornerRadius: Dp = 7.dp,
    labelSize: TextUnit = 9.5.sp
) {
    val isDark = JupitorxTheme.colors.isDark
    val accent = type.accentColor
    val paperColor = if (isDark) Color(0xFF1A223D) else Color.White
    val foldColor = remember(accent, isDark) { accent.copy(alpha = if (isDark) 0.48f else 0.35f) }
    val lineColor = remember(accent, isDark) {
        if (isDark) Color.White.copy(alpha = 0.28f) else accent.copy(alpha = 0.42f)
    }
    val outlineColor = remember(accent, isDark) {
        accent.copy(alpha = if (isDark) 0.50f else 0.35f)
    }

    Box(
        modifier = modifier.size(width = width, height = height),
        contentAlignment = Alignment.BottomCenter
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val inset = 1.dp.toPx() * 0.5f
                    val innerW = w - inset * 2
                    val innerH = h - inset * 2
                    val r = cornerRadius.toPx().coerceAtMost(innerW * 0.24f)
                    val fold = innerW * 0.33f
                    val foldCorner = 4.dp.toPx().coerceAtMost(fold * 0.4f)

                    val bandInsetX = w * 0.125f
                    val bandTop = h * 0.56f
                    val bandHeight = h * 0.30f
                    val bandCorner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                    val lineStart = w * 0.225f
                    val lineStroke = (w * 0.06f).coerceIn(1.5.dp.toPx(), 3.dp.toPx())
                    val line1Start = Offset(lineStart, h * 0.30f)
                    val line1End = Offset(w * 0.55f, h * 0.30f)
                    val line2Start = Offset(lineStart, h * 0.42f)
                    val line2End = Offset(w * 0.75f, h * 0.42f)

                    val docPath = Path().apply {
                        moveTo(inset + r, inset)
                        lineTo(w - inset - fold, inset)
                        lineTo(w - inset, inset + fold)
                        lineTo(w - inset, h - inset - r)
                        quadraticTo(w - inset, h - inset, w - inset - r, h - inset)
                        lineTo(inset + r, h - inset)
                        quadraticTo(inset, h - inset, inset, h - inset - r)
                        lineTo(inset, inset + r)
                        quadraticTo(inset, inset, inset + r, inset)
                        close()
                    }

                    val foldPath = Path().apply {
                        moveTo(w - inset - fold, inset)
                        lineTo(w - inset - fold, inset + fold - foldCorner)
                        quadraticTo(
                            w - inset - fold,
                            inset + fold,
                            w - inset - fold + foldCorner,
                            inset + fold
                        )
                        lineTo(w - inset, inset + fold)
                        close()
                    }

                    val outlineStroke = Stroke(width = 1.dp.toPx())

                    onDrawBehind {
                        drawPath(path = docPath, color = paperColor)
                        clipPath(docPath) {
                            drawLine(
                                color = lineColor,
                                start = line1Start,
                                end = line1End,
                                strokeWidth = lineStroke,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = lineColor,
                                start = line2Start,
                                end = line2End,
                                strokeWidth = lineStroke,
                                cap = StrokeCap.Round
                            )
                            drawRoundRect(
                                color = accent,
                                topLeft = Offset(bandInsetX, bandTop),
                                size = Size(w - bandInsetX * 2, bandHeight),
                                cornerRadius = bandCorner
                            )
                        }
                        drawPath(path = foldPath, color = foldColor)
                        drawPath(path = docPath, color = outlineColor, style = outlineStroke)
                    }
                }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = height * 0.14f)
                .height(height * 0.30f)
                .align(Alignment.BottomCenter),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = type.badgeLabel,
                color = Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = ManropeFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = labelSize,
                    lineHeight = labelSize,
                    letterSpacing = 0.2.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            )
        }
    }
}
