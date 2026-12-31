package com.example.scanner.export

import kotlin.math.max
import kotlin.math.min

enum class ScanExportFormat {
    PDF,
    JPG
}

enum class ScanSizePreset(
    val label: String,
    val subtitle: String,
    val maxSidePx: Int,
    val jpegQuality: Int,
    val maxTotalBytes: Long?
) {
    UNDER_200_KB(
        label = "Under 200 KB",
        subtitle = "Tiny for portals & forms",
        maxSidePx = 1100,
        jpegQuality = 62,
        maxTotalBytes = 200L * 1024L
    ),
    BALANCED(
        label = "Balanced",
        subtitle = "Clear text, compact size",
        maxSidePx = 1600,
        jpegQuality = 80,
        maxTotalBytes = null
    ),
    HIGH_QUALITY(
        label = "High",
        subtitle = "Sharp print quality",
        maxSidePx = 2200,
        jpegQuality = 92,
        maxTotalBytes = null
    )
}

/**
 * Pure-Kotlin export sizing and filename helpers (unit-testable on JVM).
 */
object ExportBudgetMath {

    data class PageEncodingProfile(
        val maxSidePx: Int,
        val jpegQuality: Int
    )

    /**
     * Computes a clean per-page byte budget when targeting a strict total PDF/JPG file size
     * (reserving small container overhead for PDF headers/XObjects).
     */
    fun perPageByteBudget(totalLimitBytes: Long, pageCount: Int): Int {
        val safePages = max(1, pageCount)
        val pdfOverhead = (6_000L + safePages * 1_600L)
        val usable = (totalLimitBytes - pdfOverhead).coerceAtLeast(safePages * 8_192L)
        return (usable / safePages).toInt().coerceAtLeast(6_000)
    }

    /**
     * Returns an ordered list of progressively smaller `(maxSidePx, jpegQuality)` steps used
     * to fit a multi-page PDF cleanly under a tight limit like `200 KB`.
     */
    fun compressionLadder(initialMaxSide: Int, initialQuality: Int): List<PageEncodingProfile> = listOf(
        PageEncodingProfile(maxSidePx = initialMaxSide, jpegQuality = initialQuality),
        PageEncodingProfile(maxSidePx = min(initialMaxSide, 1000), jpegQuality = 54),
        PageEncodingProfile(maxSidePx = min(initialMaxSide, 880), jpegQuality = 46),
        PageEncodingProfile(maxSidePx = min(initialMaxSide, 760), jpegQuality = 38),
        PageEncodingProfile(maxSidePx = min(initialMaxSide, 640), jpegQuality = 30),
        PageEncodingProfile(maxSidePx = min(initialMaxSide, 540), jpegQuality = 24)
    )

    /**
     * Computes physical PDF page dimensions (in PDF points, 72 pt/in) preserving the scanned
     * image aspect ratio around standard A4 short/long bounds (595×842 pt).
     */
    fun pdfPageSizePoints(imageWidth: Int, imageHeight: Int): Pair<Float, Float> {
        val w = max(1, imageWidth).toFloat()
        val h = max(1, imageHeight).toFloat()
        val isLandscape = w > h
        val a4Short = 595.28f
        val a4Long = 841.89f
        return if (isLandscape) {
            val scale = min(a4Long / w, a4Short / h)
            (w * scale) to (h * scale)
        } else {
            val scale = min(a4Short / w, a4Long / h)
            (w * scale) to (h * scale)
        }
    }

    /** Removes filesystem-unsafe characters and appends the proper extension. */
    fun sanitizeExportFileName(rawName: String, extension: String): String {
        val cleaned = rawName
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .take(48)
        val base = if (cleaned.isNotEmpty()) cleaned else "Scan_Document"
        val ext = extension.trimStart('.').lowercase()
        return if (base.lowercase().endsWith(".$ext")) base else "$base.$ext"
    }

    fun formatByteSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format("%.2f MB", bytes.toFloat() / (1024f * 1024f))
        }
    }
}
