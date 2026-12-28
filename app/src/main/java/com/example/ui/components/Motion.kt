package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * CompositionLocal reflecting the Android system "Remove animations" setting
 * (`ANIMATOR_DURATION_SCALE == 0f`). When true, transitions snap immediately.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Shared motion tokens for Jupitorx:
 * - Page navigation: 250ms cubic-bezier(0.22, 1, 0.36, 1) bidirectional horizontal slide.
 * - Micro-interactions: dampingRatio = 0.85, stiffness = 400 (crisp, zero mushy overshoot).
 */
object Motion {
    const val DEFAULT_DAMPING = 0.85f
    const val DEFAULT_STIFFNESS = 400f
    const val PRESS_SCALE = 0.96f
    const val LAUNCH_REVEAL_MS = 480
    const val NAV_DURATION_MS = 250
    val NavEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    fun navOffsetTween(reducedMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
        if (reducedMotion) snap() else tween(
            durationMillis = NAV_DURATION_MS,
            easing = NavEasing
        )

    fun navFloatTween(reducedMotion: Boolean = false): FiniteAnimationSpec<Float> =
        if (reducedMotion) snap() else tween(
            durationMillis = NAV_DURATION_MS,
            easing = NavEasing
        )

    fun <T> uiSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = DEFAULT_DAMPING,
            stiffness = DEFAULT_STIFFNESS
        )

    fun <T> fastSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.88f,
            stiffness = 540f
        )

    fun <T> bouncySpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.56f,
            stiffness = 460f
        )

    fun <T> gentleSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.88f,
            stiffness = Spring.StiffnessLow
        )

    fun pillLeadingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        if (reducedMotion) snap() else spring(
            dampingRatio = 0.82f,
            stiffness = 500f
        )

    fun pillTrailingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        if (reducedMotion) snap() else spring(
            dampingRatio = DEFAULT_DAMPING,
            stiffness = 300f
        )
}

/**
 * Observes the system "Remove animations" accessibility toggle cleanly whenever the app resumes.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun readReduced(): Boolean = runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) <= 0f
    }.getOrDefault(false)

    var reduced by remember(context) { mutableStateOf(readReduced()) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reduced = readReduced()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return reduced
}
