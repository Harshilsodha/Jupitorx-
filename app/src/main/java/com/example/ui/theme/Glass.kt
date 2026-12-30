package com.example.ui.theme

import android.os.Build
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.GlassMode
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.hazeGlass

/**
 * Clear Liquid Glass surface powered by Haze 2.2.0:
 * - Blurs only what is behind via [hazeGlass] with 6dp blur radius.
 * - Edge refraction explicitly disabled (`refractionStrength = 0f`) to save battery.
 * - ~40% surface tint (customizable via [tintAlpha]) + 1dp light edge highlight.
 * - Falls back to a more opaque surface on Android < 12 or when [hazeState] is null.
 */
@Composable
fun Modifier.liquidGlass(
    hazeState: HazeState?,
    shape: Shape = RoundedCornerShape(JupitorxRadius.Sheet),
    overrideGlassMode: GlassMode? = null,
    onDarkSky: Boolean = false,
    shadowElevation: Dp = 4.dp,
    tintAlpha: Float = 0.42f,
    blurRadius: Dp = 6.dp
): Modifier {
    val colors = JupitorxTheme.colors
    val useRealHaze = hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val borderBrush = remember(onDarkSky, colors.glassBorderTop, colors.glassBorderBottom) {
        if (onDarkSky) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.44f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(colors.glassBorderTop, colors.glassBorderBottom)
            )
        }
    }

    val tintColor = remember(
        useRealHaze,
        tintAlpha,
        colors.isDark,
        colors.glassFallback
    ) {
        if (useRealHaze) {
            if (colors.isDark) {
                Color(0xFF242D52).copy(alpha = tintAlpha.coerceIn(0.28f, 0.72f))
            } else {
                Color.White.copy(alpha = tintAlpha.coerceIn(0.28f, 0.72f))
            }
        } else {
            colors.glassFallback
        }
    }

    val shadowMod = if (shadowElevation > 0.dp) {
        this.shadow(
            elevation = shadowElevation,
            shape = shape,
            ambientColor = colors.softShadow,
            spotColor = colors.softShadow,
            clip = false
        )
    } else {
        this
    }

    val roundedShape = shape as? RoundedCornerShape ?: RoundedCornerShape(JupitorxRadius.Sheet)
    val glassStyle = remember(colors.background, colors.glassFallback, tintColor, roundedShape, blurRadius) {
        GlassStyle.clear.then {
            shape(roundedShape)
            backgroundColor(colors.background)
            fallbackColor(colors.glassFallback)
            tint(tintColor)
            specularIntensity(0f)
            ambientResponse(0f)
            edgeShadow(Color.Transparent)
            optics(
                GlassOptics.clear.copy(
                    refractionStrength = 0f,
                    refractionHeightFraction = 0f,
                    refractionDisplacement = 0.dp,
                    blurRadius = OpticalSizeValue.Fixed(blurRadius),
                    refractionFoldStrength = 0f,
                    refractionDetailIntensity = 0f
                )
            )
        }
    }

    return if (useRealHaze && hazeState != null) {
        shadowMod
            .clip(shape)
            .hazeGlass(
                input = HazeInput.Sources(hazeState),
                style = glassStyle
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
    } else {
        shadowMod
            .clip(shape)
            .background(color = tintColor, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape)
    }
}
