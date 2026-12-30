package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.R
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.pressScale
import com.example.ui.theme.InterFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

// Exact palette matched to the JupitorX app logo (#E35B33) and attached welcome cards design
private val WelcomeOrange = Color(0xFFE35B33)
private val WelcomeCream = Color(0xFFFDEADA)
private val WelcomeInk = Color(0xFF3B1409)
private val WelcomeTileBg = Color.White.copy(alpha = 0.16f)
private val WelcomeTileHighlight = Color.White.copy(alpha = 0.24f)
private val WelcomeTileBorder = Color.White.copy(alpha = 0.35f)
private val WelcomeShieldHaloInner = WelcomeCream.copy(alpha = 0.18f)
private val WelcomeShieldHaloOuter = WelcomeCream.copy(alpha = 0.09f)

private const val WELCOME_PAGE_COUNT = 4

private data class FormatTileSpec(
    val badge: String,
    val label: String,
    val isLargeGlyph: Boolean = false
)

private enum class PdfToolGlyph { MERGE, SPLIT, COMPRESS, MORE }

private data class ToolTileSpec(
    val glyph: PdfToolGlyph,
    val label: String
)

private val FormatGridRows = listOf(
    FormatTileSpec("PDF", "PDF files") to FormatTileSpec("W", "Word documents", isLargeGlyph = true),
    FormatTileSpec("X", "Excel sheets", isLargeGlyph = true) to FormatTileSpec("IMG", "Images")
)
private val WideFormatTile = FormatTileSpec("TXT", "Text files and notes")

private val ToolGridRows = listOf(
    ToolTileSpec(PdfToolGlyph.MERGE, "Merge PDF") to ToolTileSpec(PdfToolGlyph.SPLIT, "Split PDF"),
    ToolTileSpec(PdfToolGlyph.COMPRESS, "Compress PDF") to ToolTileSpec(PdfToolGlyph.MORE, "More tools")
)

/**
 * First-launch 4-card onboarding experience matching the JupitorX orange & cream visual language.
 * Rendered edge-to-edge with light system bar icons, parallax pager depth, staggered tile reveals,
 * breathing offline shield rings, expanding pill dots, and full reduced-motion support.
 */
@Composable
fun WelcomeOnboardingScreen(
    onComplete: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { WELCOME_PAGE_COUNT })

    // Keep status & navigation bar icons crisp white over the orange canvas
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    // Back steps to the previous card when beyond card 0
    BackHandler(enabled = pagerState.currentPage > 0) {
        scope.launch {
            pagerState.animateScrollToPage(
                page = (pagerState.currentPage - 1).coerceAtLeast(0),
                animationSpec = Motion.uiSpring(reducedMotion)
            )
        }
    }

    // Subtle entrance reveal for the whole onboarding container
    val screenReveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reducedMotion) {
            screenReveal.snapTo(1f)
        } else {
            screenReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val isLastPage = pagerState.currentPage == WELCOME_PAGE_COUNT - 1

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WelcomeOrange)
            .graphicsLayer { alpha = screenReveal.value }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar with Skip button (smoothly hides on the final card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp)
                    .height(48.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = !isLastPage,
                    enter = fadeIn(Motion.fastSpring(reducedMotion)) + scaleIn(
                        animationSpec = Motion.fastSpring(reducedMotion),
                        initialScale = 0.92f
                    ),
                    exit = fadeOut(Motion.fastSpring(reducedMotion)) + scaleOut(
                        animationSpec = Motion.fastSpring(reducedMotion),
                        targetScale = 0.92f
                    )
                ) {
                    val skipInteraction = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onComplete()
                        },
                        interactionSource = skipInteraction,
                        modifier = Modifier
                            .pressScale(skipInteraction)
                            .testTag("welcome_skip_button")
                    ) {
                        Text(
                            text = "Skip",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 16.sp,
                            color = WelcomeCream
                        )
                    }
                }
            }

            // Swipeable 4-card pager with continuous parallax & scale
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapAnimationSpec = Motion.uiSpring(reducedMotion)
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("welcome_pager")
            ) { page ->
                WelcomeCardContainer(
                    pagerState = pagerState,
                    page = page,
                    reducedMotion = reducedMotion,
                    artwork = {
                        when (page) {
                            0 -> WelcomeHeroArtwork(reducedMotion = reducedMotion)
                            1 -> FormatsGridArtwork(
                                isCurrentPage = pagerState.currentPage == 1,
                                reducedMotion = reducedMotion
                            )
                            2 -> PdfToolsGridArtwork(
                                isCurrentPage = pagerState.currentPage == 2,
                                reducedMotion = reducedMotion
                            )
                            else -> OfflineShieldArtwork(
                                isCurrentPage = pagerState.currentPage == 3,
                                reducedMotion = reducedMotion
                            )
                        }
                    },
                    title = when (page) {
                        0 -> "Welcome to JupitorX"
                        1 -> "Open every document"
                        2 -> "PDF tools built in"
                        else -> "Fully offline and private"
                    },
                    subtitle = when (page) {
                        0 -> "All your documents, orbiting one simple app."
                        1 -> "View your files in one place, without switching apps."
                        2 -> "Merge, split, compress, and lock PDFs offline in a few taps."
                        else -> "No internet and no login. Your files stay on your phone."
                    }
                )
            }

            // Expanding pill dot indicator
            WelcomePageIndicator(
                pageCount = WELCOME_PAGE_COUNT,
                currentPage = pagerState.currentPage,
                reducedMotion = reducedMotion,
                onDotClick = { index ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        pagerState.animateScrollToPage(
                            page = index,
                            animationSpec = Motion.uiSpring(reducedMotion)
                        )
                    }
                },
                modifier = Modifier.padding(vertical = 10.dp)
            )

            // Primary bottom cream CTA button
            val ctaInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    if (isLastPage) {
                        onComplete()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                page = (pagerState.currentPage + 1).coerceAtMost(WELCOME_PAGE_COUNT - 1),
                                animationSpec = Motion.uiSpring(reducedMotion)
                            )
                        }
                    }
                },
                interactionSource = ctaInteraction,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WelcomeCream,
                    contentColor = WelcomeInk
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 26.dp, end = 26.dp, top = 4.dp, bottom = 24.dp)
                    .height(56.dp)
                    .pressScale(ctaInteraction)
                    .testTag("welcome_next_button")
            ) {
                AnimatedContent(
                    targetState = isLastPage,
                    transitionSpec = {
                        (fadeIn(Motion.fastSpring(reducedMotion)) + scaleIn(
                            animationSpec = Motion.fastSpring(reducedMotion),
                            initialScale = 0.92f
                        )) togetherWith (fadeOut(Motion.fastSpring(reducedMotion)) + scaleOut(
                            animationSpec = Motion.fastSpring(reducedMotion),
                            targetScale = 0.92f
                        ))
                    },
                    label = "welcome_cta_label"
                ) { last ->
                    Text(
                        text = if (last) "Get started" else "Next",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        letterSpacing = (-0.2).sp,
                        color = WelcomeInk
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomeCardContainer(
    pagerState: PagerState,
    page: Int,
    reducedMotion: Boolean,
    artwork: @Composable () -> Unit,
    title: String,
    subtitle: String
) {
    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
    val absOffset = abs(pageOffset).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
                .graphicsLayer {
                    if (!reducedMotion) {
                        val scale = 1f - 0.08f * absOffset
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - 0.35f * absOffset
                        translationX = -pageOffset * size.width * 0.14f
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            artwork()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .graphicsLayer {
                    if (!reducedMotion) {
                        alpha = 1f - 0.45f * absOffset
                        translationX = -pageOffset * size.width * 0.06f
                        translationY = absOffset * 14.dp.toPx()
                    }
                }
        ) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                letterSpacing = (-0.6).sp,
                color = WelcomeCream
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = subtitle,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 17.sp,
                lineHeight = 25.sp,
                color = WelcomeCream.copy(alpha = 0.94f)
            )
        }
    }
}

@Composable
private fun WelcomeHeroArtwork(reducedMotion: Boolean) {
    val floatOffset by if (reducedMotion) {
        remember { mutableStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "hero_float")
        transition.animateFloat(
            initialValue = -5f,
            targetValue = 5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hero_float_y"
        )
    }

    val entryScale = remember { Animatable(if (reducedMotion) 1f else 0.88f) }
    LaunchedEffect(Unit) {
        if (reducedMotion) {
            entryScale.snapTo(1f)
        } else {
            entryScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f)
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                val baseScale = 1.08f * entryScale.value
                scaleX = baseScale
                scaleY = baseScale
                translationY = floatOffset.dp.toPx()
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.jupitorx_app_logo),
            contentDescription = "JupitorX logo: a ringed planet with document icons",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun FormatsGridArtwork(
    isCurrentPage: Boolean,
    reducedMotion: Boolean
) {
    var revealed by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) revealed = true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var tileIndex = 0
        FormatGridRows.forEach { (left, right) ->
            val leftIdx = tileIndex++
            val rightIdx = tileIndex++
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StaggeredTileWrapper(
                    revealed = revealed,
                    index = leftIdx,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f)
                ) {
                    FormatGlassTile(spec = left, wide = false)
                }
                StaggeredTileWrapper(
                    revealed = revealed,
                    index = rightIdx,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f)
                ) {
                    FormatGlassTile(spec = right, wide = false)
                }
            }
        }
        StaggeredTileWrapper(
            revealed = revealed,
            index = tileIndex,
            reducedMotion = reducedMotion,
            modifier = Modifier.fillMaxWidth()
        ) {
            FormatGlassTile(spec = WideFormatTile, wide = true)
        }
    }
}

@Composable
private fun FormatGlassTile(
    spec: FormatTileSpec,
    wide: Boolean
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, WelcomeTileBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(WelcomeTileHighlight, WelcomeTileBg)
                )
            )
    ) {
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                FoldedBadge(badge = spec.badge, isLargeGlyph = spec.isLargeGlyph)
                Text(
                    text = spec.label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = WelcomeCream
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 18.dp)
            ) {
                FoldedBadge(badge = spec.badge, isLargeGlyph = spec.isLargeGlyph)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = spec.label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = WelcomeCream,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun FoldedBadge(
    badge: String,
    isLargeGlyph: Boolean
) {
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 56.dp)
            .clip(
                RoundedCornerShape(
                    topStart = 9.dp,
                    topEnd = 18.dp,
                    bottomEnd = 9.dp,
                    bottomStart = 9.dp
                )
            )
            .background(WelcomeCream),
        contentAlignment = Alignment.Center
    ) {
        // Subtle dog-ear fold crease at the top-right rounded corner
        Canvas(modifier = Modifier.fillMaxSize()) {
            val crease = 13.dp.toPx()
            val path = Path().apply {
                moveTo(size.width - crease, 0f)
                lineTo(size.width - crease, crease)
                lineTo(size.width, crease)
            }
            drawPath(
                path = path,
                color = WelcomeOrange.copy(alpha = 0.20f),
                style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        Text(
            text = badge,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (isLargeGlyph) 20.sp else 14.sp,
            color = WelcomeOrange,
            letterSpacing = if (isLargeGlyph) 0.sp else (-0.3).sp
        )
    }
}

@Composable
private fun PdfToolsGridArtwork(
    isCurrentPage: Boolean,
    reducedMotion: Boolean
) {
    var revealed by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) revealed = true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        var idx = 0
        ToolGridRows.forEach { (left, right) ->
            val leftIdx = idx++
            val rightIdx = idx++
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StaggeredTileWrapper(
                    revealed = revealed,
                    index = leftIdx,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f)
                ) {
                    ToolGlassTile(spec = left)
                }
                StaggeredTileWrapper(
                    revealed = revealed,
                    index = rightIdx,
                    reducedMotion = reducedMotion,
                    modifier = Modifier.weight(1f)
                ) {
                    ToolGlassTile(spec = right)
                }
            }
        }
    }
}

@Composable
private fun ToolGlassTile(spec: ToolTileSpec) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, WelcomeTileBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(WelcomeTileHighlight, WelcomeTileBg)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 56.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = 9.dp,
                            topEnd = 18.dp,
                            bottomEnd = 9.dp,
                            bottomStart = 9.dp
                        )
                    )
                    .background(WelcomeCream),
                contentAlignment = Alignment.Center
            ) {
                PdfToolGlyphIcon(glyph = spec.glyph, color = WelcomeOrange)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = spec.label,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = WelcomeCream,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PdfToolGlyphIcon(glyph: PdfToolGlyph, color: Color) {
    Canvas(modifier = Modifier.size(24.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val cx = size.width / 2f
        val cy = size.height / 2f
        when (glyph) {
            PdfToolGlyph.MERGE -> {
                // Circle plus (⊕)
                val r = size.minDimension * 0.42f
                drawCircle(color = color, radius = r, center = Offset(cx, cy), style = stroke)
                val arm = r * 0.52f
                drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PdfToolGlyph.SPLIT -> {
                // Two page halves separated by a crisp horizontal cut line
                val s = size.minDimension / 24f
                drawRoundRect(
                    color = color,
                    topLeft = Offset(5f * s, 3.5f * s),
                    size = androidx.compose.ui.geometry.Size(14f * s, 6f * s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * s, 2f * s),
                    style = stroke
                )
                drawLine(
                    color = color,
                    start = Offset(2.5f * s, 12f * s),
                    end = Offset(21.5f * s, 12f * s),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(5f * s, 14.5f * s),
                    size = androidx.compose.ui.geometry.Size(14f * s, 6f * s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * s, 2f * s),
                    style = stroke
                )
            }
            PdfToolGlyph.COMPRESS -> {
                // Inward arrows indicating smaller file size
                val s = size.minDimension / 24f
                drawLine(color, Offset(12f * s, 3f * s), Offset(12f * s, 9.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(8.5f * s, 6.5f * s), Offset(12f * s, 10f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(15.5f * s, 6.5f * s), Offset(12f * s, 10f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(5f * s, 12f * s), Offset(19f * s, 12f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(12f * s, 21f * s), Offset(12f * s, 14.5f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(8.5f * s, 17.5f * s), Offset(12f * s, 14f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
                drawLine(color, Offset(15.5f * s, 17.5f * s), Offset(12f * s, 14f * s), strokeWidth = stroke.width, cap = StrokeCap.Round)
            }
            PdfToolGlyph.MORE -> {
                // Three balanced rounded dots (⋯)
                val dotRadius = 2.1.dp.toPx()
                val gap = 6.5.dp.toPx()
                drawCircle(color, radius = dotRadius, center = Offset(cx - gap, cy))
                drawCircle(color, radius = dotRadius, center = Offset(cx, cy))
                drawCircle(color, radius = dotRadius, center = Offset(cx + gap, cy))
            }
        }
    }
}

@Composable
private fun OfflineShieldArtwork(
    isCurrentPage: Boolean,
    reducedMotion: Boolean
) {
    val haloPulse by if (reducedMotion || !isCurrentPage) {
        remember { mutableStateOf(1f) }
    } else {
        val transition = rememberInfiniteTransition(label = "shield_halo")
        transition.animateFloat(
            initialValue = 0.98f,
            targetValue = 1.055f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "shield_halo_scale"
        )
    }

    val shieldPop = remember { Animatable(if (reducedMotion) 1f else 0.86f) }
    val checkDraw = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(isCurrentPage) {
        if (isCurrentPage) {
            if (reducedMotion) {
                shieldPop.snapTo(1f)
                checkDraw.snapTo(1f)
            } else {
                launch {
                    shieldPop.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 300f)
                    )
                }
                delay(180L)
                checkDraw.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .size(294.dp)
            .semantics { contentDescription = "Offline and private shield" },
        contentAlignment = Alignment.Center
    ) {
        // Outer halo ring (52dp beyond the 190dp circle)
        Box(
            modifier = Modifier
                .size(294.dp)
                .graphicsLayer {
                    scaleX = haloPulse
                    scaleY = haloPulse
                }
                .clip(CircleShape)
                .background(WelcomeShieldHaloOuter)
        )
        // Inner halo ring (24dp beyond the 190dp circle)
        Box(
            modifier = Modifier
                .size(238.dp)
                .graphicsLayer {
                    val innerScale = 1f + (haloPulse - 1f) * 0.65f
                    scaleX = innerScale
                    scaleY = innerScale
                }
                .clip(CircleShape)
                .background(WelcomeShieldHaloInner)
        )
        // Core cream circle (190dp)
        Box(
            modifier = Modifier
                .size(190.dp)
                .graphicsLayer {
                    scaleX = shieldPop.value
                    scaleY = shieldPop.value
                }
                .clip(CircleShape)
                .background(WelcomeCream),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(96.dp)) {
                val s = size.minDimension / 24f
                val stroke = Stroke(
                    width = 1.8f * s,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                // Exact shield path from the JupitorX welcome cards HTML
                val shieldPath = Path().apply {
                    moveTo(12f * s, 2f * s)
                    lineTo(4f * s, 5f * s)
                    lineTo(4f * s, 11f * s)
                    cubicTo(4f * s, 16f * s, 7.5f * s, 20f * s, 12f * s, 22f * s)
                    cubicTo(16.5f * s, 20f * s, 20f * s, 16f * s, 20f * s, 11f * s)
                    lineTo(20f * s, 5f * s)
                    close()
                }
                drawPath(path = shieldPath, color = WelcomeOrange, style = stroke)

                // Checkmark drawn progressively via PathMeasure
                val progress = checkDraw.value
                if (progress > 0f) {
                    val checkPath = Path().apply {
                        moveTo(8.5f * s, 12f * s)
                        lineTo(11f * s, 14.5f * s)
                        lineTo(15.5f * s, 9.5f * s)
                    }
                    val measure = PathMeasure().apply { setPath(checkPath, false) }
                    val partial = Path()
                    measure.getSegment(0f, measure.length * progress, partial, true)
                    drawPath(path = partial, color = WelcomeOrange, style = stroke)
                }
            }
        }
    }
}

@Composable
private fun StaggeredTileWrapper(
    revealed: Boolean,
    index: Int,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(if (reducedMotion || revealed) 1f else 0f) }
    LaunchedEffect(revealed) {
        if (revealed) {
            if (reducedMotion) {
                progress.snapTo(1f)
            } else {
                delay(index * 55L)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f)
                )
            }
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            val s = 0.92f + 0.08f * p
            scaleX = s
            scaleY = s
            translationY = (1f - p) * 20.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun WelcomePageIndicator(
    pageCount: Int,
    currentPage: Int,
    reducedMotion: Boolean,
    onDotClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (selected) 26.dp else 8.dp,
                animationSpec = if (reducedMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 480f),
                label = "dot_width_$index"
            )
            val alpha by animateFloatAsState(
                targetValue = if (selected) 1f else 0.45f,
                animationSpec = Motion.fastSpring(reducedMotion),
                label = "dot_alpha_$index"
            )
            Box(
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onDotClick(index) }
                    )
                    .padding(horizontal = 4.dp, vertical = 14.dp)
                    .semantics { contentDescription = "Go to welcome card ${index + 1}" },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(width)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(WelcomeCream.copy(alpha = alpha))
                )
            }
        }
    }
}
