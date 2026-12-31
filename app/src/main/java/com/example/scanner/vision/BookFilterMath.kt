package com.example.scanner.vision

import kotlin.math.abs
import kotlin.math.max

/**
 * Pure-Kotlin pixel helpers for verifying Book-filter background division behavior and
 * preserving colored illustrations/photos while cleaning shadowed paper backgrounds.
 */
object BookFilterMath {

    /**
     * Divides a pixel channel value by its estimated local background illumination and returns
     * a `[0, 255]` normalized value. Protects against division by very dark shadows.
     */
    fun divideByBackground(pixel: Int, background: Int): Int {
        val safeBg = max(24, background)
        val ratio = (pixel.toFloat() / safeBg.toFloat()) * 252f
        return ratio.toInt().coerceIn(0, 255)
    }

    /**
     * Computes a blend weight in `[0f, 1f]` determining how strongly to apply background
     * normalization. Strongly saturated pixels (photos, colored stamps, highlighter marks)
     * keep more of their original tonal balance so pictures do not wash out.
     */
    fun photoPreservingBlendWeight(r: Int, g: Int, b: Int, baseStrength: Float = 0.92f): Float {
        val maxC = max(r, max(g, b))
        val minC = minOf(r, minOf(g, b))
        val chroma = maxC - minC
        // Paper/ink/yellow-lamp cast typically has low local chroma; rich photos exceed ~45.
        val saturationFactor = ((chroma - 36f) / 90f).coerceIn(0f, 1f)
        // Guard against pure shadows being treated as photos.
        val isShadow = maxC < 65 && abs(r - g) < 18 && abs(g - b) < 18
        return if (isShadow) {
            baseStrength
        } else {
            (baseStrength * (1f - saturationFactor * 0.62f)).coerceIn(0.28f, baseStrength)
        }
    }

    fun applyBrightnessContrast(value: Int, contrast: Float, brightnessOffset: Float): Int {
        val centered = (value - 128f) * contrast + 128f + brightnessOffset
        return centered.toInt().coerceIn(0, 255)
    }
}
