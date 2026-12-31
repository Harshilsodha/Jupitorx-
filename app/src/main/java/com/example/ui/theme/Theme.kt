package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.GlassMode
import com.example.data.model.ThemeMode

// ============================================================================
// 1. COLOR TOKENS (Light, Dark, Reader Modes, Liquid Glass, File Types)
// ============================================================================

val LightBackground = Color(0xFFECEEF6)
val LightCard = Color(0xFFFFFFFF)
val LightSheetSurface = Color(0xFFFFFFFF)
val LightTextPrimary = Color(0xFF121834)
val LightTextSecondary = Color(0xFF5B6385)
val LightAccent = Color(0xFF3552E0)
val LightOnAccent = Color(0xFFFFFFFF)
val LightSoftAccent = Color(0xFFE0E5FB)
val LightAmber = Color(0xFFD4862A)
val LightDanger = Color(0xFFB8402C)
val LightCardBorder = Color(0xFF121834).copy(alpha = 0.06f)
val LightDivider = Color(0xFF121834).copy(alpha = 0.085f)
val LightSoftShadow = Color(0xFF192150).copy(alpha = 0.16f)

val DarkBackground = Color(0xFF090D1D)
val DarkCard = Color(0xFF131930)
val DarkSheetSurface = Color(0xFF131930)
val DarkTextPrimary = Color(0xFFEEF0FB)
val DarkTextSecondary = Color(0xFF9AA3C7)
val DarkAccent = Color(0xFF8B9EFF)
val DarkOnAccent = Color(0xFF0A0F2A)
val DarkSoftAccent = Color(0xFF222C57)
val DarkAmber = Color(0xFFEFB262)
val DarkDanger = Color(0xFFFF8F78)
val DarkCardBorder = Color(0xFFFFFFFF).copy(alpha = 0.085f)
val DarkDivider = Color(0xFFFFFFFF).copy(alpha = 0.085f)
val DarkSoftShadow = Color(0xFF000000).copy(alpha = 0.50f)

// File Type Accents
val FilePdfColor = Color(0xFFD9435A)
val FileWordColor = Color(0xFF3D6BE8)
val FileExcelColor = Color(0xFF1F9466)
val FileSlidesColor = Color(0xFFDC5F2B)
val FileTextColor = Color(0xFF66708F)
val FileImageColor = Color(0xFF7B57C8)

// Reader Paper Modes
val SepiaOuterBackground = Color(0xFFEFE5D3)
val SepiaPageBackground = Color(0xFFF6EFE2)
val SepiaTextPrimary = Color(0xFF3B2F23)
val SepiaTextSecondary = Color(0xFF736252)

val OledBackground = Color(0xFF000000)
val OledCard = Color(0xFF0E1118)
val OledTextPrimary = Color(0xFFE8ECF6)
val OledTextSecondary = Color(0xFF929EB8)

// Legacy Sky tokens retained for DocumentModels.SkyPeriod compatibility
val SkyMorningTop = Color(0xFF2456D6)
val SkyMorningBottom = Color(0xFF6FA8FF)
val SkyDayTop = Color(0xFF1D55E8)
val SkyDayBottom = Color(0xFF5B9BFF)
val SkyEveningTop = Color(0xFF4B3FB5)
val SkyEveningBottom = Color(0xFFE9809A)
val SkyNightTop = Color(0xFF0A1030)
val SkyNightBottom = Color(0xFF243A7A)

// Clear Liquid Glass Tints (40% tint with 6dp Haze blur; opaque fallback when blur unsupported)
val GlassTintLightFrosted = Color.White.copy(alpha = 0.92f)
val GlassTintDarkFrosted = Color(0xFF1B2240).copy(alpha = 0.94f)
val GlassTintLightClear = Color.White.copy(alpha = 0.42f)
val GlassTintDarkClear = Color(0xFF242D52).copy(alpha = 0.42f)
val GlassFallbackLight = Color.White.copy(alpha = 0.93f)
val GlassFallbackDark = Color(0xFF19203C).copy(alpha = 0.94f)

// 1dp Light Edge Highlight Gradient Stops
val GlassBorderTop = Color.White.copy(alpha = 0.85f)
val GlassBorderBottom = Color.White.copy(alpha = 0.42f)
val GlassBorderDarkTop = Color.White.copy(alpha = 0.34f)
val GlassBorderDarkBottom = Color.White.copy(alpha = 0.14f)

// Scrim
val SubtleScrim = Color(0xFF06091A).copy(alpha = 0.40f)

private val LightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightOnAccent,
    primaryContainer = LightSoftAccent,
    onPrimaryContainer = LightAccent,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSoftAccent,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider,
    outlineVariant = LightDivider,
    error = LightDanger,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkOnAccent,
    primaryContainer = DarkSoftAccent,
    onPrimaryContainer = DarkAccent,
    secondary = DarkTextSecondary,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSoftAccent,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkDivider,
    outlineVariant = DarkDivider,
    error = DarkDanger,
    onError = DarkOnAccent
)

@Immutable
data class JupitorxColors(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val softAccent: Color,
    val amber: Color,
    val danger: Color,
    val cardBorder: Color,
    val divider: Color,
    val softShadow: Color,
    val glassTintFrosted: Color,
    val glassTintClear: Color,
    val glassFallback: Color,
    val glassBlurOverlayFrosted: Color,
    val glassBlurOverlayClear: Color,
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
    onAccent = LightOnAccent,
    softAccent = LightSoftAccent,
    amber = LightAmber,
    danger = LightDanger,
    cardBorder = LightCardBorder,
    divider = LightDivider,
    softShadow = LightSoftShadow,
    glassTintFrosted = GlassTintLightFrosted,
    glassTintClear = GlassTintLightClear,
    glassFallback = GlassFallbackLight,
    glassBlurOverlayFrosted = Color.White.copy(alpha = 0.45f),
    glassBlurOverlayClear = Color.White.copy(alpha = 0.40f),
    glassBorderTop = GlassBorderTop,
    glassBorderBottom = GlassBorderBottom,
    sheetSurface = LightSheetSurface,
    subtleChipSurface = LightSoftAccent
)

val DarkJupitorxColors = JupitorxColors(
    isDark = true,
    background = DarkBackground,
    card = DarkCard,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = DarkAccent,
    onAccent = DarkOnAccent,
    softAccent = DarkSoftAccent,
    amber = DarkAmber,
    danger = DarkDanger,
    cardBorder = DarkCardBorder,
    divider = DarkDivider,
    softShadow = DarkSoftShadow,
    glassTintFrosted = GlassTintDarkFrosted,
    glassTintClear = GlassTintDarkClear,
    glassFallback = GlassFallbackDark,
    glassBlurOverlayFrosted = Color(0xFF242D52).copy(alpha = 0.48f),
    glassBlurOverlayClear = Color(0xFF242D52).copy(alpha = 0.40f),
    glassBorderTop = GlassBorderDarkTop,
    glassBorderBottom = GlassBorderDarkBottom,
    sheetSurface = DarkSheetSurface,
    subtleChipSurface = DarkSoftAccent
)

/**
 * Shared tinted surface palette matching the PDF viewer bottom toolbar so every
 * PDF viewer and PDF tool bar stands out clearly above white pages in Light mode
 * while staying cohesive in Dark mode.
 */
object PdfToolBarPalette {
    fun backgroundBrush(isDark: Boolean): androidx.compose.ui.graphics.Brush =
        if (isDark) {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color(0xFF1F2848).copy(alpha = 0.96f),
                    Color(0xFF151C36).copy(alpha = 0.96f)
                )
            )
        } else {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color(0xFFEAEEF9).copy(alpha = 0.97f),
                    Color(0xFFDCE4F4).copy(alpha = 0.97f)
                )
            )
        }

    fun borderBrush(isDark: Boolean): androidx.compose.ui.graphics.Brush =
        if (isDark) {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color(0xFF536394),
                    Color(0xFF303D68)
                )
            )
        } else {
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(
                    Color(0xFFAAB8D9),
                    Color(0xFF8899C2)
                )
            )
        }

    fun dividerColor(isDark: Boolean): Color =
        if (isDark) Color(0xFF3A497A) else Color(0xFF9FB0D4)

    fun fadeColor(isDark: Boolean): Color =
        if (isDark) Color(0xFF1A223F).copy(alpha = 0.96f) else Color(0xFFE2E8F6).copy(alpha = 0.97f)

    fun controlSurface(isDark: Boolean): Color =
        if (isDark) Color(0xCC1B2340) else Color(0xFFE4EAF7)

    fun controlBorder(isDark: Boolean): Color =
        if (isDark) Color(0xFF3E4D7C) else Color(0xFFA3B3D6)

    fun sheetSurface(isDark: Boolean): Color =
        if (isDark) DarkSheetSurface else Color(0xFFE6ECF8)
}

// ============================================================================
// 2. SPACING GRID (Strict 4/8dp scale, 20dp screen margins)
// ============================================================================

object JupitorxSpacing {
    val Xxs: Dp = 4.dp
    val Xs: Dp = 8.dp
    val Sm: Dp = 12.dp
    val Md: Dp = 16.dp
    val ScreenMargin: Dp = 20.dp
    val Lg: Dp = 24.dp
    val Xl: Dp = 32.dp

    val ButtonHeight: Dp = 52.dp
    val FilterPillHeight: Dp = 38.dp
    val MinTouchTarget: Dp = 48.dp
    val CardElevationLight: Dp = 3.dp
    val CardElevationDark: Dp = 0.dp
}

// ============================================================================
// 3. RADIUS & SHAPE TOKENS (Cards 24dp, Controls/Tiles 18dp, Sheet 38dp, Chips full)
// ============================================================================

object JupitorxRadius {
    val PdfPage: Dp = 8.dp
    val Thumbnail: Dp = 7.dp
    val Tile: Dp = 18.dp
    val Control: Dp = 18.dp
    val GridTile: Dp = 22.dp
    val Card: Dp = 24.dp
    val Dialog: Dp = 24.dp
    val Sheet: Dp = 38.dp

    val CardShape = RoundedCornerShape(Card)
    val TileShape = RoundedCornerShape(Tile)
    val ControlShape = RoundedCornerShape(Control)
    val GridTileShape = RoundedCornerShape(GridTile)
    val DialogShape = RoundedCornerShape(Dialog)
    val SheetTopShape = RoundedCornerShape(topStart = Sheet, topEnd = Sheet)
    val SheetFloatingShape = RoundedCornerShape(Sheet)
    val PdfPageShape = RoundedCornerShape(PdfPage)
    val PillShape = CircleShape
}

val JupitorxShapes = Shapes(
    small = RoundedCornerShape(JupitorxRadius.PdfPage),
    medium = RoundedCornerShape(JupitorxRadius.Card),
    large = RoundedCornerShape(JupitorxRadius.Sheet),
    extraLarge = CircleShape
)

// ============================================================================
// 4. TYPOGRAPHY TOKENS (Bundled Newsreader, Manrope, Noto Sans Gujarati)
// ============================================================================

@OptIn(ExperimentalTextApi::class)
val NewsreaderFontFamily = FontFamily(
    Font(
        resId = R.font.newsreader,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.newsreader,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.newsreader,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.newsreader,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

@OptIn(ExperimentalTextApi::class)
val ManropeFontFamily = FontFamily(
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    ),
    Font(
        resId = R.font.manrope,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800))
    )
)

@OptIn(ExperimentalTextApi::class)
val NotoSansGujaratiFontFamily = FontFamily(
    Font(
        resId = R.font.noto_sans_gujarati,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400))
    ),
    Font(
        resId = R.font.noto_sans_gujarati,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500))
    ),
    Font(
        resId = R.font.noto_sans_gujarati,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600))
    ),
    Font(
        resId = R.font.noto_sans_gujarati,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700))
    )
)

// Compatibility aliases so existing callers continue compiling cleanly
val SourceSerif4FontFamily: FontFamily = NewsreaderFontFamily
val InterFontFamily: FontFamily = ManropeFontFamily

private val IndicSafePlatformStyle = PlatformTextStyle(includeFontPadding = true)

private fun isGujaratiChar(ch: Char): Boolean = ch in '\u0A80'..'\u0AFF'

/**
 * Applies the bundled offline [NotoSansGujaratiFontFamily] to Gujarati script runs inside mixed
 * English/Gujarati filenames or titles, with optional search-match highlighting.
 */
fun formatDocumentText(
    text: String,
    highlightQuery: String = "",
    highlightBackground: Color = Color.Unspecified,
    highlightTextColor: Color = Color.Unspecified
): AnnotatedString {
    val hasGujarati = text.any(::isGujaratiChar)
    val q = highlightQuery.trim()
    if (!hasGujarati && q.isEmpty()) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        append(text)
        if (hasGujarati) {
            var idx = 0
            while (idx < text.length) {
                if (isGujaratiChar(text[idx])) {
                    val start = idx
                    while (idx < text.length && isGujaratiChar(text[idx])) {
                        idx++
                    }
                    addStyle(
                        style = SpanStyle(fontFamily = NotoSansGujaratiFontFamily),
                        start = start,
                        end = idx
                    )
                } else {
                    idx++
                }
            }
        }
        if (q.isNotEmpty()) {
            val lower = text.lowercase()
            val needle = q.lowercase()
            var searchStart = 0
            while (searchStart < lower.length) {
                val match = lower.indexOf(needle, startIndex = searchStart)
                if (match < 0) break
                val end = (match + needle.length).coerceAtMost(text.length)
                addStyle(
                    style = SpanStyle(
                        background = highlightBackground,
                        color = highlightTextColor,
                        fontWeight = FontWeight.Bold
                    ),
                    start = match,
                    end = end
                )
                searchStart = end
            }
        }
    }
}

object JupitorxTextStyles {
    val LargeTitle = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.5).sp,
        platformStyle = IndicSafePlatformStyle
    )

    val AppName = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
        platformStyle = IndicSafePlatformStyle
    )

    val ScreenTitle = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp,
        platformStyle = IndicSafePlatformStyle
    )

    val Tagline = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Normal,
        fontStyle = FontStyle.Italic,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val ReadingBody = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.1.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val SectionTitle = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.28).sp,
        platformStyle = IndicSafePlatformStyle
    )

    val SubSectionTitle = TextStyle(
        fontFamily = NewsreaderFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.24).sp,
        platformStyle = IndicSafePlatformStyle
    )

    // Generous lineHeight + includeFontPadding so Gujarati vowel marks never clip
    val FileName = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp,
        platformStyle = IndicSafePlatformStyle
    )

    val FileDetail = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val ButtonLabel = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val ChipLabel = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val ShortcutLabel = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        platformStyle = IndicSafePlatformStyle
    )

    val TabLabel = TextStyle(
        fontFamily = ManropeFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
        platformStyle = IndicSafePlatformStyle
    )
}

val JupitorxTypography = Typography(
    displaySmall = JupitorxTextStyles.LargeTitle,
    headlineSmall = JupitorxTextStyles.ScreenTitle,
    titleLarge = JupitorxTextStyles.SectionTitle,
    titleMedium = JupitorxTextStyles.FileName,
    bodyLarge = JupitorxTextStyles.ReadingBody,
    bodyMedium = JupitorxTextStyles.FileDetail,
    labelLarge = JupitorxTextStyles.ButtonLabel,
    labelMedium = JupitorxTextStyles.ShortcutLabel,
    labelSmall = JupitorxTextStyles.TabLabel
)

// ============================================================================
// 5. MOTION TOKENS (150-300ms springs, press scale 0.97)
// ============================================================================

object JupitorxMotionTokens {
    const val DEFAULT_DAMPING = 0.85f
    const val DEFAULT_STIFFNESS = 440f
    const val PRESS_SCALE = 0.97f
    const val LAUNCH_REVEAL_MS = 260
    const val NAV_DURATION_MS = 240
    const val THEME_TRANSITION_MS = 200
    val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun navOffsetTween(reducedMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
        if (reducedMotion) snap() else tween(durationMillis = NAV_DURATION_MS, easing = NavEasing)

    fun navFloatTween(reducedMotion: Boolean = false): FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(durationMillis = NAV_DURATION_MS, easing = NavEasing)

    fun <T> uiSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = DEFAULT_DAMPING, stiffness = DEFAULT_STIFFNESS)

    fun <T> fastSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.88f, stiffness = 620f)

    fun <T> bouncySpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.68f, stiffness = 500f)

    fun <T> gentleSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.88f, stiffness = 320f)

    fun <T> sheetSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 380f)

    fun pillLeadingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        if (reducedMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 540f)

    fun pillTrailingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        if (reducedMotion) snap() else spring(dampingRatio = DEFAULT_DAMPING, stiffness = 340f)
}

// ============================================================================
// 6. THEME PROVIDER & ACCESSOR
// ============================================================================

val LocalJupitorxColors = staticCompositionLocalOf { LightJupitorxColors }
val LocalGlassMode = staticCompositionLocalOf { GlassMode.CLEAR }

object JupitorxTheme {
    val colors: JupitorxColors
        @Composable
        @ReadOnlyComposable
        get() = LocalJupitorxColors.current

    val spacing: JupitorxSpacing = JupitorxSpacing
    val radius: JupitorxRadius = JupitorxRadius
    val type: JupitorxTextStyles = JupitorxTextStyles
    val motion: JupitorxMotionTokens = JupitorxMotionTokens

    val glassMode: GlassMode
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassMode.current
}

private val ThemeTransitionSpec = tween<Color>(durationMillis = JupitorxMotionTokens.THEME_TRANSITION_MS)

@Composable
fun JupitorxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    glassMode: GlassMode = GlassMode.CLEAR,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val targetColors = if (darkTheme) DarkJupitorxColors else LightJupitorxColors
    val colorSpec: FiniteAnimationSpec<Color> = if (reducedMotion) snap() else ThemeTransitionSpec
    val animatedBg by animateColorAsState(targetColors.background, colorSpec, label = "theme_bg")
    val animatedCard by animateColorAsState(targetColors.card, colorSpec, label = "theme_card")
    val animatedSheet by animateColorAsState(targetColors.sheetSurface, colorSpec, label = "theme_sheet")
    val animatedText by animateColorAsState(targetColors.textPrimary, colorSpec, label = "theme_text")
    val animatedTextSec by animateColorAsState(targetColors.textSecondary, colorSpec, label = "theme_text_sec")
    val animatedAccent by animateColorAsState(targetColors.accent, colorSpec, label = "theme_accent")
    val animatedOnAccent by animateColorAsState(targetColors.onAccent, colorSpec, label = "theme_on_accent")
    val animatedSoftAccent by animateColorAsState(targetColors.softAccent, colorSpec, label = "theme_soft_accent")
    val animatedChip by animateColorAsState(targetColors.subtleChipSurface, colorSpec, label = "theme_chip")

    val customColors = targetColors.copy(
        background = animatedBg,
        card = animatedCard,
        sheetSurface = animatedSheet,
        textPrimary = animatedText,
        textSecondary = animatedTextSec,
        accent = animatedAccent,
        onAccent = animatedOnAccent,
        softAccent = animatedSoftAccent,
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
