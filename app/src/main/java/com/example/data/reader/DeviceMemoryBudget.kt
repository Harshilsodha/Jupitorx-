package com.example.data.reader

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import java.io.File
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Hardware-aware memory & storage budgets so large documents run smoothly
 * on both flagship phones and 2 GB low-RAM Android devices.
 */
object DeviceMemoryBudget {

    data class PdfRenderBudget(
        val isLowRam: Boolean,
        val memoryClassMb: Int,
        val maxPagePixels: Double,
        val cacheBudgetKb: Int,
        val prefetchRadius: Int
    )

    data class OfficeLimits(
        val isLowRam: Boolean,
        val maxZipBytes: Long,
        val maxUncompressedBytes: Long,
        val maxEntryCount: Int
    )

    fun isLowRamDevice(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memClass = am?.memoryClass ?: 256
        return (am?.isLowRamDevice == true) || memClass <= 192
    }

    fun pdfRenderBudget(context: Context): PdfRenderBudget {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memClassMb = (am?.memoryClass ?: 192).coerceAtLeast(32)
        val lowRam = (am?.isLowRamDevice == true) || memClassMb <= 192
        val memClassKb = memClassMb * 1024
        return if (lowRam) {
            // Low-RAM budget: max 2.5 MP per page, cache max 1/8 of memoryClass, prerender 1 page
            PdfRenderBudget(
                isLowRam = true,
                memoryClassMb = memClassMb,
                maxPagePixels = 2_500_000.0,
                cacheBudgetKb = (memClassKb / 8).coerceIn(6 * 1024, 32 * 1024),
                prefetchRadius = 1
            )
        } else {
            val runtimeMaxKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(32 * 1024)
            PdfRenderBudget(
                isLowRam = false,
                memoryClassMb = memClassMb,
                maxPagePixels = 6_000_000.0,
                cacheBudgetKb = minOf(memClassKb / 4, runtimeMaxKb / 8).coerceIn(16 * 1024, 48 * 1024),
                prefetchRadius = 2
            )
        }
    }

    fun officeLimits(context: Context): OfficeLimits {
        val lowRam = isLowRamDevice(context)
        return if (lowRam) {
            OfficeLimits(
                isLowRam = true,
                maxZipBytes = 8L * 1024L * 1024L,
                maxUncompressedBytes = 18L * 1024L * 1024L,
                maxEntryCount = 1_500
            )
        } else {
            OfficeLimits(
                isLowRam = false,
                maxZipBytes = 20L * 1024L * 1024L,
                maxUncompressedBytes = 45L * 1024L * 1024L,
                maxEntryCount = 4_000
            )
        }
    }

    fun availableStorageBytes(directory: File): Long {
        return runCatching {
            val target = if (directory.exists()) directory else directory.parentFile ?: directory
            val statBytes = StatFs(target.absolutePath).availableBytes
            if (statBytes > 0L) statBytes else target.usableSpace
        }.getOrElse {
            runCatching {
                val target = if (directory.exists()) directory else directory.parentFile ?: directory
                target.usableSpace
            }.getOrDefault(Long.MAX_VALUE)
        }
    }

    fun hasEnoughStorage(directory: File, requiredBytes: Long, safetyReserveBytes: Long = 16L * 1024L * 1024L): Boolean {
        val avail = availableStorageBytes(directory)
        return avail >= (requiredBytes.coerceAtLeast(0L) + safetyReserveBytes)
    }

    fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 10.0) "${mb.toInt()} MB" else String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}

/**
 * Lightweight registry notified from [com.example.JupitorxApplication.onTrimMemory]
 * so active PDF controllers and caches release off-screen memory immediately under OS pressure.
 */
object MemoryTrimRegistry {
    private val listeners = CopyOnWriteArraySet<(Int) -> Unit>()

    fun register(listener: (Int) -> Unit) {
        listeners.add(listener)
    }

    fun unregister(listener: (Int) -> Unit) {
        listeners.remove(listener)
    }

    fun dispatchTrim(level: Int) {
        for (listener in listeners) {
            runCatching { listener(level) }
        }
    }
}
