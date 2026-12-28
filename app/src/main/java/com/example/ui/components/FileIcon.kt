package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Brush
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
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTheme

/**
 * Custom 44×52dp folded-corner file icon with 12dp radius and crisp type label.
 * Contains zero third-party brand logos or emblems.
 * Uses drawWithCache so paths, gradients, and strokes are allocated once per size/type/theme.
 */
@Composable
fun FileTypeIcon(
    type: DocumentType,
    modifier: Modifier = Modifier,
    width: Dp = 44.dp,
    height: Dp = 52.dp,
    cornerRadius: Dp = 12.dp,
    labelSize: TextUnit = 9.5.sp
) {
    val isDark = JupitorxTheme.colors.isDark
    val accent = type.accentColor
    val paperColor = if (isDark) Color(0xFF1D2542) else Color.White
    val foldColor = remember(accent, isDark) { accent.copy(alpha = if (isDark) 0.42f else 0.24f) }
    val lineColor = remember(accent, isDark) {
        if (isDark) Color.White.copy(alpha = 0.22f) else accent.copy(alpha = 0.26f)
    }
    val outlineColor = remember(accent, isDark) {
        accent.copy(alpha = if (isDark) 0.45f else 0.28f)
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
                    val r = cornerRadius.toPx().coerceAtMost(w * 0.35f)
                    val fold = w * 0.28f
                    val foldCorner = 3.dp.toPx()
                    val bandHeight = h * 0.37f
                    val bandTopLeft = Offset(0f, h - bandHeight)
                    val bandSize = Size(w, bandHeight + r)
                    val bandCorner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    val lineStart = w * 0.20f
                    val lineStroke = 2.dp.toPx()
                    val line1Start = Offset(lineStart, h * 0.27f)
                    val line1End = Offset(w * 0.56f, h * 0.27f)
                    val line2Start = Offset(lineStart, h * 0.40f)
                    val line2End = Offset(w * 0.78f, h * 0.40f)

                    val docPath = Path().apply {
                        moveTo(r, 0f)
                        lineTo(w - fold, 0f)
                        lineTo(w, fold)
                        lineTo(w, h - r)
                        quadraticTo(w, h, w - r, h)
                        lineTo(r, h)
                        quadraticTo(0f, h, 0f, h - r)
                        lineTo(0f, r)
                        quadraticTo(0f, 0f, r, 0f)
                        close()
                    }

                    val foldPath = Path().apply {
                        moveTo(w - fold, 0f)
                        lineTo(w - fold, fold - foldCorner)
                        quadraticTo(w - fold, fold, w - fold + foldCorner, fold)
                        lineTo(w, fold)
                        close()
                    }

                    val washBrush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isDark) 0.14f else 0.08f),
                            accent.copy(alpha = if (isDark) 0.04f else 0.02f)
                        )
                    )
                    val outlineStroke = Stroke(width = 1.dp.toPx())

                    onDrawBehind {
                        drawPath(path = docPath, color = paperColor)
                        clipPath(docPath) {
                            drawRect(brush = washBrush)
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
                                topLeft = bandTopLeft,
                                size = bandSize,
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
                .height(height * 0.37f)
                .align(Alignment.BottomCenter),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = type.badgeLabel,
                color = Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = labelSize,
                    lineHeight = labelSize,
                    letterSpacing = 0.5.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                )
            )
        }
    }
}
