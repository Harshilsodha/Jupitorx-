package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxTheme

/**
 * Smooth, GPU-friendly shimmer brush used strictly for genuine loading states
 * (e.g., PDF page rendering, image decoding, initial document loading).
 */
@Composable
fun Modifier.shimmerLoading(
    shape: Shape = RoundedCornerShape(16.dp)
): Modifier {
    val colors = JupitorxTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val base = if (colors.isDark) Color(0xFF1A2240) else Color(0xFFE7EEF9)
    val highlight = if (colors.isDark) Color(0xFF28345E) else Color(0xFFF6F9FF)

    if (reducedMotion) {
        return this
            .clip(shape)
            .background(base)
    }

    val transition = rememberInfiniteTransition(label = "shimmer_transition")
    val translateAnim = transition.animateFloat(
        initialValue = -420f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )

    return this
        .clip(shape)
        .then(
            Modifier.drawWithCacheCompat(base = base, highlight = highlight, offsetProvider = { translateAnim.value })
        )
}

private fun Modifier.drawWithCacheCompat(
    base: Color,
    highlight: Color,
    offsetProvider: () -> Float
): Modifier = drawWithCache {
    val bandWidth = 420f
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset.Zero,
        end = Offset(bandWidth, 180f)
    )
    onDrawBehind {
        drawRect(color = base)
        translate(left = offsetProvider()) {
            drawRect(brush = brush, size = Size(bandWidth, size.height))
        }
    }
}

/**
 * Calm paper-aspect shimmer placeholder shown while a Drive-style PDF page renders.
 */
@Composable
fun PdfPageShimmerPlaceholder(
    modifier: Modifier = Modifier,
    aspectRatio: Float = 0.72f
) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(JupitorxRadius.PdfPageShape)
            .background(colors.card)
            .border(1.dp, colors.cardBorder, JupitorxRadius.PdfPageShape)
            .padding(24.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .height(18.dp)
                    .shimmerLoading(RoundedCornerShape(6.dp))
            )
            Spacer(modifier = Modifier.height(6.dp))
            repeat(6) { idx ->
                val widthFactor = when (idx % 3) {
                    0 -> 0.96f
                    1 -> 0.88f
                    else -> 0.74f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(widthFactor)
                        .height(11.dp)
                        .shimmerLoading(RoundedCornerShape(5.dp))
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .shimmerLoading(RoundedCornerShape(10.dp))
            )
        }
    }
}

/**
 * Compact 72dp row skeleton used while initial Room documents are loading.
 */
@Composable
fun DocumentRowSkeleton(modifier: Modifier = Modifier) {
    val colors = JupitorxTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(JupitorxRadius.CardShape)
            .background(colors.card)
            .border(1.dp, colors.cardBorder, JupitorxRadius.CardShape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 52.dp)
                .shimmerLoading(RoundedCornerShape(12.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(14.dp)
                    .shimmerLoading(RoundedCornerShape(6.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.42f)
                    .height(10.dp)
                    .shimmerLoading(RoundedCornerShape(5.dp))
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .shimmerLoading(CircleShape)
        )
    }
}
