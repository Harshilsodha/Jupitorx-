package com.example.ui.components

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp

/**
 * Compatibility facade delegating to the canonical [Motion] spring tokens
 * (base: dampingRatio = 0.85, stiffness = 400).
 */
object JupitorxMotion {
    fun <T> uiSpring(): SpringSpec<T> = spring(
        dampingRatio = Motion.DEFAULT_DAMPING,
        stiffness = Motion.DEFAULT_STIFFNESS
    )

    fun <T> fastSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 620f
    )

    fun <T> bouncySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.68f,
        stiffness = 500f
    )

    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 320f
    )

    fun <T> sheetSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.84f,
        stiffness = 380f
    )

    fun pillLeadingSpring(): SpringSpec<Dp> = spring(
        dampingRatio = 0.84f,
        stiffness = 540f
    )

    fun pillTrailingSpring(): SpringSpec<Dp> = spring(
        dampingRatio = Motion.DEFAULT_DAMPING,
        stiffness = 340f
    )
}

/**
 * Zero-recomposition press-scale feedback executed purely in the graphicsLayer phase.
 * Scales to 0.96 on press, springs back on release, fires a light haptic tick, and
 * disables motion when the system "Remove animations" setting is enabled.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    targetScale: Float = Motion.PRESS_SCALE,
    enableHaptic: Boolean = true
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current

    if (pressed && enableHaptic) {
        LaunchedEffect(Unit) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val scaleState = animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) targetScale else 1f,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "press_scale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Lightweight standalone draw-phase press feedback for non-InteractionSource surfaces.
 */
@Composable
fun Modifier.tapScaleFeedback(
    targetScale: Float = Motion.PRESS_SCALE
): Modifier {
    val reducedMotion = LocalReducedMotion.current
    var pressed by remember { mutableStateOf(false) }
    val scaleState = animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) targetScale else 1f,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "tap_scale"
    )
    return this
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                }
            )
        }
}
