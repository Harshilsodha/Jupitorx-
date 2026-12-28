package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.GlassMode
import com.example.data.model.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccent.copy(alpha = 0.12f),
    onPrimaryContainer = LightAccent,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFE7EDF9),
    onSurfaceVariant = LightTextSecondary,
    outline = LightCardBorder,
    outlineVariant = LightDivider,
    error = FilePdfColor,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = Color(0xFF06112B),
    primaryContainer = DarkAccent.copy(alpha = 0.18f),
    onPrimaryContainer = DarkAccent,
    secondary = DarkTextSecondary,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = Color(0xFF1A2240),
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkCardBorder,
    outlineVariant = DarkDivider,
    error = FilePdfColor,
    onError = Color.White
)

@Immutable
data class JupitorxColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val cardBorder: Color,
    val divider: Color,
    val glassTintFrosted: Color,
    val glassTintClear: Color,
    val glassFallback: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val sheetSurface: Color,
    val subtleChipSurface: Color
)

val LightJupitorxColors = JupitorxColors(
    isDark = false,
    background = LightBackground,
    card = LightCard,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accent = LightAccent,
    cardBorder = LightCardBorder,
    divider = LightDivider,
    glassTintFrosted = GlassTintLightFrosted,
    glassTintClear = GlassTintLightClear,
    glassFallback = GlassFallbackLight,
    glassBorderTop = GlassBorderTop,
    glassBorderBottom = GlassBorderBottom,
    sheetSurface = LightBackground,
    subtleChipSurface = Color(0xFFE7EDF9)
)

val DarkJupitorxColors = JupitorxColors(
    isDark = true,
    background = DarkBackground,
    card = DarkCard,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = DarkAccent,
    cardBorder = DarkCardBorder,
    divider = DarkDivider,
    glassTintFrosted = GlassTintDarkFrosted,
    glassTintClear = GlassTintDarkClear,
    glassFallback = GlassFallbackDark,
    glassBorderTop = GlassBorderDarkTop,
    glassBorderBottom = GlassBorderDarkBottom,
    sheetSurface = DarkBackground,
    subtleChipSurface = Color(0xFF1A2240)
)

val LocalJupitorxColors = staticCompositionLocalOf { LightJupitorxColors }
val LocalGlassMode = staticCompositionLocalOf { GlassMode.FROSTED }

val JupitorxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

object JupitorxTheme {
    val colors: JupitorxColors
        @Composable
        @ReadOnlyComposable
        get() = LocalJupitorxColors.current

    val glassMode: GlassMode
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassMode.current
}

private val ThemeTransitionSpec = tween<Color>(durationMillis = 260)

@Composable
fun JupitorxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    glassMode: GlassMode = GlassMode.FROSTED,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val targetColors = if (darkTheme) DarkJupitorxColors else LightJupitorxColors
    val animatedBg by animateColorAsState(targetColors.background, ThemeTransitionSpec, label = "theme_bg")
    val animatedCard by animateColorAsState(targetColors.card, ThemeTransitionSpec, label = "theme_card")
    val animatedText by animateColorAsState(targetColors.textPrimary, ThemeTransitionSpec, label = "theme_text")
    val animatedTextSec by animateColorAsState(targetColors.textSecondary, ThemeTransitionSpec, label = "theme_text_sec")
    val animatedAccent by animateColorAsState(targetColors.accent, ThemeTransitionSpec, label = "theme_accent")
    val animatedChip by animateColorAsState(targetColors.subtleChipSurface, ThemeTransitionSpec, label = "theme_chip")

    val customColors = targetColors.copy(
        background = animatedBg,
        card = animatedCard,
        textPrimary = animatedText,
        textSecondary = animatedTextSec,
        accent = animatedAccent,
        sheetSurface = animatedBg,
        subtleChipSurface = animatedChip
    )

    CompositionLocalProvider(
        LocalJupitorxColors provides customColors,
        LocalGlassMode provides glassMode
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JupitorxTypography,
            shapes = JupitorxShapes,
            content = content
        )
    }
}
