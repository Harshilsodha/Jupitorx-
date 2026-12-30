package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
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
import com.example.ui.theme.JupitorxMotionTokens

/**
 * CompositionLocal reflecting the Android system "Remove animations" setting
 * (`ANIMATOR_DURATION_SCALE == 0f`). When true, transitions snap immediately.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * Compatibility facade delegating to [JupitorxMotionTokens] in Theme.kt.
 */
object Motion {
    const val DEFAULT_DAMPING = JupitorxMotionTokens.DEFAULT_DAMPING
    const val DEFAULT_STIFFNESS = JupitorxMotionTokens.DEFAULT_STIFFNESS
    const val PRESS_SCALE = JupitorxMotionTokens.PRESS_SCALE
    const val LAUNCH_REVEAL_MS = JupitorxMotionTokens.LAUNCH_REVEAL_MS
    const val NAV_DURATION_MS = JupitorxMotionTokens.NAV_DURATION_MS
    val NavEasing = JupitorxMotionTokens.NavEasing

    fun navOffsetTween(reducedMotion: Boolean = false): FiniteAnimationSpec<IntOffset> =
        JupitorxMotionTokens.navOffsetTween(reducedMotion)

    fun navFloatTween(reducedMotion: Boolean = false): FiniteAnimationSpec<Float> =
        JupitorxMotionTokens.navFloatTween(reducedMotion)

    fun <T> uiSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        JupitorxMotionTokens.uiSpring(reducedMotion)

    fun <T> fastSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        JupitorxMotionTokens.fastSpring(reducedMotion)

    fun <T> bouncySpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        JupitorxMotionTokens.bouncySpring(reducedMotion)

    fun <T> gentleSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        JupitorxMotionTokens.gentleSpring(reducedMotion)

    fun <T> sheetSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<T> =
        JupitorxMotionTokens.sheetSpring(reducedMotion)

    fun pillLeadingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        JupitorxMotionTokens.pillLeadingSpring(reducedMotion)

    fun pillTrailingSpring(reducedMotion: Boolean = false): FiniteAnimationSpec<Dp> =
        JupitorxMotionTokens.pillTrailingSpring(reducedMotion)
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
