package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.ui.components.LocalReducedMotion
import com.example.ui.theme.SourceSerif4FontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SplashOrange = Color(0xFFE25A32)
private val SplashCream = Color(0xFFFDEBDD)
private val SplashGlyph = Color(0xFFC4431F)
private val SplashTrack = Color(0xFFB8401F)

private val PlanetPopEasing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)

private enum class OrbitCardKind { PDF, WORD, EXCEL, IMAGE, TEXT }

private data class OrbitCardSpec(
    val kind: OrbitCardKind,
    val phaseOffset: Float, // 0..1 around the 8s orbit
    val appearDelayMs: Int
)

private val SplashOrbitCards = listOf(
    OrbitCardSpec(OrbitCardKind.PDF, phaseOffset = 0.0f, appearDelayMs = 800),
    OrbitCardSpec(OrbitCardKind.WORD, phaseOffset = 0.2f, appearDelayMs = 950),
    OrbitCardSpec(OrbitCardKind.EXCEL, phaseOffset = 0.4f, appearDelayMs = 1100),
    OrbitCardSpec(OrbitCardKind.IMAGE, phaseOffset = 0.6f, appearDelayMs = 1250),
    OrbitCardSpec(OrbitCardKind.TEXT, phaseOffset = 0.8f, appearDelayMs = 1400)
)

/**
 * Full-screen brand launch animation inspired by the JupitorX terracotta-and-cream planet concept:
 * - Tilted cream orbital rings draw themselves around a striped spinning Jupiter planet.
 * - Five cream document cards (PDF, W, X, image, text) orbit in 3D behind and in front of the planet.
 * - Source Serif 4 "JupitorX" title fades in below alongside a sliding cream progress pill.
 * - Respects the system "Remove animations" preference with a clean static frame.
 */
@Composable
fun LaunchSplashScreen(
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val view = LocalView.current

    // Ensure light status/navigation bar icons over the deep terracotta background
    SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    // One-shot intro animations
    val outerRingDraw = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val innerRingDraw = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val frontArcDraw = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val planetPop = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val titleAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val cardAlphas = remember {
        List(SplashOrbitCards.size) { Animatable(if (reducedMotion) 1f else 0f) }
    }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        launch {
            outerRingDraw.animateTo(1f, tween(durationMillis = 1400, easing = FastOutSlowInEasing))
        }
        launch {
            delay(200L)
            innerRingDraw.animateTo(1f, tween(durationMillis = 1400, easing = FastOutSlowInEasing))
        }
        launch {
            planetPop.animateTo(1f, tween(durationMillis = 800, easing = PlanetPopEasing))
        }
        launch {
            delay(500L)
            frontArcDraw.animateTo(1f, tween(durationMillis = 1000, easing = FastOutSlowInEasing))
        }
        SplashOrbitCards.forEachIndexed { idx, spec ->
            launch {
                delay(spec.appearDelayMs.toLong())
                cardAlphas[idx].animateTo(1f, tween(durationMillis = 500, easing = FastOutSlowInEasing))
            }
        }
        launch {
            delay(1000L)
            titleAlpha.animateTo(1f, tween(durationMillis = 800, easing = FastOutSlowInEasing))
        }
    }

    // Continuous 60fps orbital, band spin, and progress bar loops (paused under reduced motion)
    val orbitProgress: Float
    val bandShift: Float
    val loaderSlide: Float
    if (reducedMotion) {
        orbitProgress = 0.08f
        bandShift = 0f
        loaderSlide = 0.35f
    } else {
        val infinite = rememberInfiniteTransition(label = "jupitorx_splash_loops")
        val orbitAnim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splash_orbit"
        )
        val bandAnim by infinite.animateFloat(
            initialValue = 0f,
            targetValue = -156f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splash_planet_spin"
        )
        val loaderAnim by infinite.animateFloat(
            initialValue = -1f,
            targetValue = 2.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "splash_loader_bar"
        )
        orbitProgress = orbitAnim
        bandShift = bandAnim
        loaderSlide = loaderAnim
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(SplashOrange)
            .statusBarsPadding()
            .navigationBarsPadding()
            .semantics { contentDescription = "JupitorX is loading" }
            .testTag("launch_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        // Scale the 390 x 380 orbital assembly proportionally to fit any screen cleanly
        val heroScale = (minOf(maxWidth.value / 390f, maxHeight.value / 720f)).coerceIn(0.68f, 1.18f)
        val stageW = (390f * heroScale).dp
        val stageH = (380f * heroScale).dp
        val cardW = (44f * heroScale).dp
        val cardH = (54f * heroScale).dp
        val cardRadius = (9f * heroScale).dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Tilted orbital scene (-12° tilt matching the reference HTML)
            Box(
                modifier = Modifier
                    .size(width = stageW, height = stageH)
                    .graphicsLayer { rotationZ = -12f },
                contentAlignment = Alignment.Center
            ) {
                val centerX = with(density) { (stageW / 2).toPx() }
                val centerY = with(density) { (stageH / 2).toPx() }
                val rxPx = with(density) { (165f * heroScale).dp.toPx() }
                val ryPx = with(density) { (62f * heroScale).dp.toPx() }
                val cardWPx = with(density) { cardW.toPx() }
                val cardHPx = with(density) { cardH.toPx() }

                // Layer 1: Full back orbital rings
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = heroScale * density.density
                    drawAnimatedEllipse(
                        cx = size.width / 2f,
                        cy = size.height / 2f,
                        rx = 165f * s,
                        ry = 62f * s,
                        strokeWidth = 4f * s,
                        progress = outerRingDraw.value,
                        color = SplashCream
                    )
                    drawAnimatedEllipse(
                        cx = size.width / 2f,
                        cy = size.height / 2f,
                        rx = 135f * s,
                        ry = 44f * s,
                        strokeWidth = 2f * s,
                        progress = innerRingDraw.value,
                        color = SplashCream
                    )
                }

                // Layer 2: Orbiting cards on the FAR/BACK half (sin(angle) < 0)
                SplashOrbitCards.forEachIndexed { idx, spec ->
                    val t = (orbitProgress + spec.phaseOffset) % 1f
                    val angle = t * 2f * PI.toFloat()
                    if (sin(angle) < 0f) {
                        val x = centerX + rxPx * cos(angle) - cardWPx / 2f
                        val y = centerY + ryPx * sin(angle) - cardHPx / 2f
                        OrbitDocumentCard(
                            kind = spec.kind,
                            scaleFactor = heroScale,
                            depthScale = orbitDepthScale(t),
                            alpha = cardAlphas[idx].value,
                            cornerRadius = cardRadius,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                                .size(width = cardW, height = cardH)
                        )
                    }
                }

                // Layer 3: Striped spinning Jupiter planet (counter-rotated +12° so bands lie level)
                Canvas(
                    modifier = Modifier
                        .size((164f * heroScale).dp)
                        .graphicsLayer {
                            rotationZ = 12f
                            val p = planetPop.value
                            scaleX = 0.4f + 0.6f * p
                            scaleY = 0.4f + 0.6f * p
                            alpha = p.coerceIn(0f, 1f)
                        }
                ) {
                    drawJupiterPlanet(
                        bandShift = bandShift,
                        unitScale = size.minDimension / 164f
                    )
                }

                // Layer 4: Front lower half of the outer ring wrapping in front of the planet
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val s = heroScale * density.density
                    drawAnimatedFrontArc(
                        cx = size.width / 2f,
                        cy = size.height / 2f,
                        rx = 165f * s,
                        ry = 62f * s,
                        strokeWidth = 4f * s,
                        progress = frontArcDraw.value,
                        color = SplashCream
                    )
                }

                // Layer 5: Orbiting cards on the NEAR/FRONT half (sin(angle) >= 0)
                SplashOrbitCards.forEachIndexed { idx, spec ->
                    val t = (orbitProgress + spec.phaseOffset) % 1f
                    val angle = t * 2f * PI.toFloat()
                    if (sin(angle) >= 0f) {
                        val x = centerX + rxPx * cos(angle) - cardWPx / 2f
                        val y = centerY + ryPx * sin(angle) - cardHPx / 2f
                        OrbitDocumentCard(
                            kind = spec.kind,
                            scaleFactor = heroScale,
                            depthScale = orbitDepthScale(t),
                            alpha = cardAlphas[idx].value,
                            cornerRadius = cardRadius,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                                .size(width = cardW, height = cardH)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height((28f * heroScale).dp))

            // Brand wordmark in Source Serif 4 SemiBold
            Text(
                text = "JupitorX",
                fontFamily = SourceSerif4FontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (40f * heroScale).sp,
                color = SplashCream,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value.coerceIn(0f, 1f)
                }
            )

            Spacer(modifier = Modifier.height((36f * heroScale).dp))

            // Slim pill progress bar (120 x 5, 40% sliding cream thumb)
            Box(
                modifier = Modifier
                    .width((120f * heroScale).dp)
                    .height((5f * heroScale).dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(SplashTrack)
            ) {
                val thumbW = (48f * heroScale).dp
                val thumbWPx = with(density) { thumbW.toPx() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset((loaderSlide * thumbWPx).roundToInt(), 0) }
                        .width(thumbW)
                        .height((5f * heroScale).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(SplashCream)
                )
            }
        }
    }
}

/** Matches the HTML keyframes: 0->1.0, 0.25->1.12, 0.5->0.92, 0.75->0.75, 1.0->1.0. */
private fun orbitDepthScale(t: Float): Float = when {
    t < 0.25f -> 1.0f + (0.12f * (t / 0.25f))
    t < 0.50f -> 1.12f - (0.20f * ((t - 0.25f) / 0.25f))
    t < 0.75f -> 0.92f - (0.17f * ((t - 0.50f) / 0.25f))
    else -> 0.75f + (0.25f * ((t - 0.75f) / 0.25f))
}

@Composable
private fun OrbitDocumentCard(
    kind: OrbitCardKind,
    scaleFactor: Float,
    depthScale: Float,
    alpha: Float,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .graphicsLayer {
                rotationZ = 12f
                scaleX = depthScale
                scaleY = depthScale
                this.alpha = alpha.coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(SplashCream),
        contentAlignment = Alignment.Center
    ) {
        when (kind) {
            OrbitCardKind.PDF -> Text(
                text = "PDF",
                color = SplashGlyph,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (12.5f * scaleFactor).sp,
                maxLines = 1
            )
            OrbitCardKind.WORD -> Text(
                text = "W",
                color = SplashGlyph,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (17f * scaleFactor).sp,
                maxLines = 1
            )
            OrbitCardKind.EXCEL -> Text(
                text = "X",
                color = SplashGlyph,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (17f * scaleFactor).sp,
                maxLines = 1
            )
            OrbitCardKind.IMAGE -> Canvas(modifier = Modifier.size((26f * scaleFactor).dp)) {
                val u = size.minDimension / 24f
                drawCircle(color = SplashGlyph, radius = 3f * u, center = Offset(8f * u, 7f * u))
                val mountain = Path().apply {
                    moveTo(2f * u, 21f * u)
                    lineTo(9f * u, 12f * u)
                    lineTo(13f * u, 17f * u)
                    lineTo(16f * u, 13f * u)
                    lineTo(22f * u, 21f * u)
                    close()
                }
                drawPath(path = mountain, color = SplashGlyph)
            }
            OrbitCardKind.TEXT -> Canvas(modifier = Modifier.size((26f * scaleFactor).dp)) {
                val u = size.minDimension / 24f
                val sw = 3f * u
                drawLine(SplashGlyph, Offset(5f * u, 6f * u), Offset(19f * u, 6f * u), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(SplashGlyph, Offset(5f * u, 12f * u), Offset(19f * u, 12f * u), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(SplashGlyph, Offset(5f * u, 18f * u), Offset(19f * u, 18f * u), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawAnimatedEllipse(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    strokeWidth: Float,
    progress: Float,
    color: Color
) {
    if (progress <= 0f) return
    val ovalPath = Path().apply {
        addOval(Rect(cx - rx, cy - ry, cx + rx, cy + ry))
    }
    if (progress >= 0.999f) {
        drawPath(ovalPath, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    } else {
        val measure = PathMeasure().apply { setPath(ovalPath, forceClosed = true) }
        val seg = Path()
        measure.getSegment(0f, measure.length * progress, seg, startWithMoveTo = true)
        drawPath(seg, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawAnimatedFrontArc(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    strokeWidth: Float,
    progress: Float,
    color: Color
) {
    if (progress <= 0f) return
    val arcPath = Path().apply {
        arcTo(
            rect = Rect(cx - rx, cy - ry, cx + rx, cy + ry),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 180f,
            forceMoveTo = true
        )
    }
    if (progress >= 0.999f) {
        drawPath(arcPath, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    } else {
        val measure = PathMeasure().apply { setPath(arcPath, forceClosed = false) }
        val seg = Path()
        measure.getSegment(0f, measure.length * progress, seg, startWithMoveTo = true)
        drawPath(seg, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}

private fun DrawScope.drawJupiterPlanet(
    bandShift: Float,
    unitScale: Float
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = 80f * unitScale
    val innerR = 78f * unitScale

    // Outer terracotta ring cuts cleanly across the back orbital lines
    drawCircle(color = SplashOrange, radius = outerR, center = Offset(cx, cy))
    // Cream planet disc
    drawCircle(color = SplashCream, radius = innerR, center = Offset(cx, cy))

    val clipCircle = Path().apply {
        addOval(Rect(cx - innerR, cy - innerR, cx + innerR, cy + innerR))
    }

    clipPath(clipCircle) {
        translate(left = cx + bandShift * unitScale, top = cy) {
            drawWaveBand(baseY = -40f * unitScale, amp = 16f * unitScale, strokeWidth = 11f * unitScale, period = 156f * unitScale)
            drawWaveBand(baseY = -8f * unitScale, amp = 18f * unitScale, strokeWidth = 15f * unitScale, period = 156f * unitScale)
            drawWaveBand(baseY = 54f * unitScale, amp = 12f * unitScale, strokeWidth = 7f * unitScale, period = 156f * unitScale)

            // Great Red Spot ovals (seamlessly tiled every 156 units)
            val spotW = 44f * unitScale
            val spotH = 24f * unitScale
            val spotTop = 26f * unitScale - spotH / 2f
            drawOval(
                color = SplashOrange,
                topLeft = Offset((4f - 22f) * unitScale, spotTop),
                size = Size(spotW, spotH)
            )
            drawOval(
                color = SplashOrange,
                topLeft = Offset((160f - 22f) * unitScale, spotTop),
                size = Size(spotW, spotH)
            )
        }
    }
}

private fun DrawScope.drawWaveBand(
    baseY: Float,
    amp: Float,
    strokeWidth: Float,
    period: Float
) {
    val half = period / 2f
    val quarter = period / 4f
    val startX = -half
    val wave = Path().apply {
        moveTo(startX, baseY)
        // Four half-wavelength quadratic curves matching HTML "q39 -amp 78 0 t78 0 t78 0 t78 0"
        quadraticTo(startX + quarter, baseY - amp, startX + half, baseY)
        quadraticTo(startX + half + quarter, baseY + amp, startX + period, baseY)
        quadraticTo(startX + period + quarter, baseY - amp, startX + period + half, baseY)
        quadraticTo(startX + period + half + quarter, baseY + amp, startX + period * 2f, baseY)
    }
    drawPath(
        path = wave,
        color = SplashOrange,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )
}
