package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.GlassMode
import dev.chrisbanes.haze.HazeState

/**
 * Lightweight frosted-surface modifier replacing live GPU blur/refraction.
 *
 * Uses a ~92% opaque frosted surface (or slightly lighter Clear tint) with a crisp
 * thin gradient border and zero offscreen RenderEffect passes, ensuring consistent
 * 60–120fps scrolling on every Android device.
 */
@Composable
fun Modifier.liquidGlass(
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState?,
    shape: RoundedCornerShape = RoundedCornerShape(32.dp),
    overrideGlassMode: GlassMode? = null,
    onDarkSky: Boolean = false,
    shadowElevation: Dp = 0.dp
): Modifier {
    val colors = JupitorxTheme.colors
    val mode = overrideGlassMode ?: JupitorxTheme.glassMode

    val borderBrush = remember(onDarkSky, colors.isDark, colors.glassBorderTop, colors.glassBorderBottom) {
        if (onDarkSky) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.42f),
                    Color.White.copy(alpha = 0.14f)
                )
            )
        } else if (colors.isDark) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.18f),
                    Color.White.copy(alpha = 0.07f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0xFF0C1636).copy(alpha = 0.09f),
                    Color(0xFF0C1636).copy(alpha = 0.04f)
                )
            )
        }
    }

    val surfaceColor = remember(onDarkSky, mode, colors.glassTintClear, colors.glassTintFrosted) {
        when {
            onDarkSky && mode == GlassMode.CLEAR -> Color.White.copy(alpha = 0.14f)
            onDarkSky && mode == GlassMode.FROSTED -> Color.White.copy(alpha = 0.20f)
            mode == GlassMode.CLEAR -> colors.glassTintClear
            else -> colors.glassTintFrosted
        }
    }

    val shadowColor = remember(colors.isDark) {
        Color(0xFF0C1636).copy(alpha = if (colors.isDark) 0.36f else 0.12f)
    }

    val shadowMod = if (shadowElevation > 0.dp) {
        this.shadow(
            elevation = shadowElevation,
            shape = shape,
            ambientColor = shadowColor,
            spotColor = shadowColor,
            clip = false
        )
    } else {
        this
    }

    return shadowMod
        .clip(shape)
        .background(color = surfaceColor, shape = shape)
        .border(width = 1.dp, brush = borderBrush, shape = shape)
}
