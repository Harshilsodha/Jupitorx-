package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.size
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.model.ReaderPaperMode
import com.example.data.pdf.PdfAnnotation
import com.example.data.pdf.PdfEditToolMode
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.data.reader.ParsedDocument
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.components.JupitorxSecondaryButton
import com.example.ui.screens.pdftools.PdfToolType
import com.example.ui.screens.pdftools.PdfToolsScreen
import com.example.ui.theme.JupitorxRadius
import com.example.ui.theme.JupitorxSpacing
import com.example.data.reader.UniversalDocumentEngine
import com.example.data.saf.DocumentPrintHelper
import com.example.ui.components.BookmarkNoteDialog
import com.example.ui.components.FileTypeIcon
import com.example.ui.components.JumpToPageSheet
import com.example.ui.components.JupitorxMotion
import com.example.ui.components.LocalReducedMotion
import com.example.ui.components.Motion
import com.example.ui.components.PdfPageShimmerPlaceholder
import com.example.ui.components.ReaderFindBar
import com.example.ui.components.ReaderPreferencesSheet
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import com.example.ui.theme.ManropeFontFamily
import com.example.ui.theme.OledBackground
import com.example.ui.theme.OledCard
import com.example.ui.theme.OledTextPrimary
import com.example.ui.theme.OledTextSecondary
import com.example.ui.theme.SepiaOuterBackground
import com.example.ui.theme.SepiaPageBackground
import com.example.ui.theme.SepiaTextPrimary
import com.example.ui.theme.SepiaTextSecondary
import com.example.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LinearProgressIndicator
import com.example.BuildConfig
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.reader.DeviceMemoryBudget
import com.example.data.reader.MemoryTrimRegistry
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.yield
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val A4_ASPECT_RATIO = 210f / 297f // ISO 216 A4 portrait (~0.70707)

private sealed interface ReaderLoadState {
    data class Loading(val copiedBytes: Long = 0L, val totalBytes: Long = 0L) : ReaderLoadState
    data class Ready(val document: ParsedDocument) : ReaderLoadState
    data class Error(val message: String, val isPermissionError: Boolean = false) : ReaderLoadState
}

private data class PdfZoomCropRegion(
    val leftNorm: Float,
    val topNorm: Float,
    val rightNorm: Float,
    val bottomNorm: Float
)

private data class PdfZoomTile(
    val region: PdfZoomCropRegion,
    val bitmap: Bitmap
)

/**
 * Thread-safe PDF rendering helper backed by Android's PdfRenderer + hardware-aware LRU cache.
 *
 * - Opens `file://` and seekable SAF `content://` descriptors with zero copy.
 * - Shows a low-res preview first, then sharp visible-first pages, cancelling scrolled-away pages.
 * - Renders ONLY the visible area with [PdfRenderer.Page.render] `destClip` + `Matrix` when zoomed.
 * - Enforces <= 2.5 MP bitmaps, 1/8 memoryClass cache, and 1-page prefetch on low-RAM devices.
 * - Never recycles bitmaps still held by Compose; clears safely on [onTrimMemory] & [OutOfMemoryError].
 */
private class PdfPageController private constructor(
    private val tempFile: File?,
    private val pfd: ParcelFileDescriptor?,
    private val renderer: PdfRenderer?,
    val budget: DeviceMemoryBudget.PdfRenderBudget,
    val openErrorMessage: String? = null,
    val isLocked: Boolean = false
) : AutoCloseable {
    private val mutex = Mutex()
    private val activeVisibleRenders = AtomicInteger(0)

    val pageCount: Int = renderer?.pageCount ?: 0
    val isValid: Boolean = renderer != null && pageCount > 0

    private val cache = object : LruCache<String, Bitmap>(budget.cacheBudgetKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val trimListener: (Int) -> Unit = { level ->
        trimMemory(level)
    }

    init {
        if (isValid) {
            MemoryTrimRegistry.register(trimListener)
        }
    }

    // Background-measured aspect ratios (all pages) vs Compose-visible ratios (never mutates above scroll offset)
    private val measuredRatios = ConcurrentHashMap<Int, Float>()
    private val aspectRatioMap = mutableStateMapOf<Int, Float>()

    fun cachedAspectRatio(index: Int): Float =
        aspectRatioMap[index] ?: measuredRatios[index] ?: 0.7727f

    private fun cacheKey(index: Int, widthPx: Int): String = "$index|$widthPx"

    private fun previewCacheKey(index: Int): String = "$index|preview"

    fun getCachedPreview(index: Int): Bitmap? = cache.get(previewCacheKey(index))

    /** Returns an exact-width cached bitmap or the sharpest cached bitmap available for [index]. */
    fun getCachedBestForPage(index: Int, desiredWidthPx: Int): Bitmap? {
        cache.get(cacheKey(index, desiredWidthPx))?.let { return it }
        val prefix = "$index|"
        var bestBmp: Bitmap? = null
        var bestWidth = -1
        for ((k, bmp) in cache.snapshot()) {
            if (k.startsWith(prefix)) {
                val suffix = k.substringAfter('|')
                val w = if (suffix == "preview") 360 else suffix.toIntOrNull() ?: 0
                if (w > bestWidth) {
                    bestWidth = w
                    bestBmp = bmp
                }
            }
        }
        return bestBmp
    }

    suspend fun measureInitialPage(priorityIndex: Int) {
        val r = renderer ?: return
        if (pageCount <= 0) return
        val safeIdx = priorityIndex.coerceIn(0, pageCount - 1)
        val ratio = withContext(Dispatchers.IO) {
            mutex.withLock {
                readPageRatioLocked(r, safeIdx)
            }
        }
        if (ratio != null) {
            measuredRatios[safeIdx] = ratio
            aspectRatioMap[safeIdx] = ratio
        }
    }

    /**
     * Measures remaining page aspect ratios in the background, yielding whenever visible renders
     * are waiting, and avoiding mutating Compose ratios *above* [firstVisibleIndexProvider] so
     * scrolling never jumps.
     */
    suspend fun measureRemainingRatios(
        firstVisibleIndexProvider: () -> Int,
        maxSample: Int = 600
    ) {
        val r = renderer ?: return
        val count = pageCount.coerceAtMost(maxSample)
        for (i in 0 until count) {
            coroutineContext.ensureActive()
            if (measuredRatios.containsKey(i)) continue
            while (activeVisibleRenders.get() > 0) {
                delay(25L)
                coroutineContext.ensureActive()
            }
            val ratio = withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (measuredRatios.containsKey(i)) null else readPageRatioLocked(r, i)
                }
            }
            if (ratio != null) {
                measuredRatios[i] = ratio
                if (i >= firstVisibleIndexProvider()) {
                    aspectRatioMap[i] = ratio
                }
            }
            if (i % 12 == 11) yield()
        }
    }

    private fun readPageRatioLocked(r: PdfRenderer, index: Int): Float? = runCatching {
        r.openPage(index).use { p ->
            if (p.width > 0 && p.height > 0) {
                (p.width.toFloat() / p.height.toFloat()).coerceIn(0.35f, 3.0f)
            } else null
        }
    }.getOrNull()

    suspend fun getOrRenderPreview(index: Int): Bitmap? {
        val key = previewCacheKey(index)
        cache.get(key)?.let { return it }
        val r = renderer ?: return null
        val rendered = withContext(Dispatchers.IO) {
            activeVisibleRenders.incrementAndGet()
            try {
                coroutineContext.ensureActive()
                mutex.withLock {
                    coroutineContext.ensureActive()
                    cache.get(key)?.let { return@withLock it to null }
                    renderLocked(
                        r = r,
                        index = index,
                        targetWidthPx = 360,
                        cacheKey = key,
                        maxPixelsCap = 260_000.0
                    )
                }
            } finally {
                activeVisibleRenders.decrementAndGet()
            }
        }
        rendered.second?.let { ratio ->
            measuredRatios[index] = ratio
            if (aspectRatioMap[index] != ratio) {
                aspectRatioMap[index] = ratio
            }
        }
        return rendered.first
    }

    suspend fun getOrRenderPage(index: Int, targetWidthPx: Int): Bitmap? {
        val key = cacheKey(index, targetWidthPx)
        cache.get(key)?.let { return it }
        val r = renderer ?: return null
        val rendered = withContext(Dispatchers.IO) {
            activeVisibleRenders.incrementAndGet()
            try {
                coroutineContext.ensureActive()
                mutex.withLock {
                    coroutineContext.ensureActive()
                    cache.get(key)?.let { return@withLock it to null }
                    renderLocked(
                        r = r,
                        index = index,
                        targetWidthPx = targetWidthPx,
                        cacheKey = key,
                        maxPixelsCap = budget.maxPagePixels
                    )
                }
            } finally {
                activeVisibleRenders.decrementAndGet()
            }
        }
        rendered.second?.let { ratio ->
            measuredRatios[index] = ratio
            if (aspectRatioMap[index] != ratio) {
                aspectRatioMap[index] = ratio
            }
        }
        return rendered.first
    }

    /**
     * Renders ONLY the visible crop [region] at zoomed sharpness using [PdfRenderer.Page.render]
     * with a `destClip` and `android.graphics.Matrix`, staying within [budget.maxPagePixels]
     * (2.5 MP on low-RAM devices) even at 5x zoom.
     */
    suspend fun getOrRenderZoomRegion(
        index: Int,
        region: PdfZoomCropRegion,
        fullPageWidthPx: Int,
        maxRenderWidthPx: Int
    ): Bitmap? {
        val visW = (region.rightNorm - region.leftNorm).coerceIn(0.08f, 1f)
        val visH = (region.bottomNorm - region.topNorm).coerceIn(0.08f, 1f)
        val quantKey = buildString {
            append(index)
            append("|z|")
            append((region.leftNorm * 20f).roundToInt())
            append('_')
            append((region.topNorm * 20f).roundToInt())
            append('_')
            append((visW * 20f).roundToInt())
            append('_')
            append((visH * 20f).roundToInt())
            append('|')
            append(maxRenderWidthPx)
        }
        cache.get(quantKey)?.let { return it }
        val r = renderer ?: return null
        return withContext(Dispatchers.IO) {
            activeVisibleRenders.incrementAndGet()
            try {
                coroutineContext.ensureActive()
                mutex.withLock {
                    coroutineContext.ensureActive()
                    cache.get(quantKey)?.let { return@withLock it }
                    renderZoomRegionLocked(
                        r = r,
                        index = index,
                        region = region,
                        fullPageWidthPx = fullPageWidthPx,
                        maxRenderWidthPx = maxRenderWidthPx,
                        cacheKey = quantKey
                    )
                }
            } finally {
                activeVisibleRenders.decrementAndGet()
            }
        }
    }

    /** Pre-renders adjacent pages (+/- radius) closest-first off the main thread and trims far pages. */
    suspend fun prefetchNearbyPages(
        centerIndex: Int,
        targetWidthPx: Int,
        radius: Int = budget.prefetchRadius
    ) {
        val r = renderer ?: return
        if (pageCount <= 0 || radius <= 0) return
        val order = buildList {
            for (d in 1..radius) {
                val next = centerIndex + d
                val prev = centerIndex - d
                if (next < pageCount) add(next)
                if (prev >= 0) add(prev)
            }
        }
        val measuredUpdates = withContext(Dispatchers.IO) {
            trimFarPages(centerIndex, maxDistance = radius + 2)
            val updates = mutableListOf<Pair<Int, Float>>()
            for (i in order) {
                coroutineContext.ensureActive()
                while (activeVisibleRenders.get() > 0) {
                    delay(30L)
                    coroutineContext.ensureActive()
                }
                val key = cacheKey(i, targetWidthPx)
                if (cache.get(key) != null) continue
                mutex.withLock {
                    if (activeVisibleRenders.get() == 0 && cache.get(key) == null) {
                        val (_, ratio) = renderLocked(
                            r = r,
                            index = i,
                            targetWidthPx = targetWidthPx,
                            cacheKey = key,
                            maxPixelsCap = budget.maxPagePixels
                        )
                        if (ratio != null) updates.add(i to ratio)
                    }
                }
            }
            updates
        }
        for ((idx, ratio) in measuredUpdates) {
            measuredRatios[idx] = ratio
            if (aspectRatioMap[idx] != ratio) {
                aspectRatioMap[idx] = ratio
            }
        }
    }

    fun trimMemory(level: Int) {
        runCatching {
            when {
                level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                    level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> cache.evictAll()
                level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ->
                    cache.trimToSize((budget.cacheBudgetKb / 3).coerceAtLeast(1024))
                else ->
                    cache.trimToSize((budget.cacheBudgetKb / 2).coerceAtLeast(2048))
            }
        }
    }

    private fun trimFarPages(centerIndex: Int, maxDistance: Int) {
        runCatching {
            val keysToRemove = cache.snapshot().keys.filter { key ->
                val pageIdx = key.substringBefore('|').toIntOrNull() ?: return@filter false
                abs(pageIdx - centerIndex) > maxDistance
            }
            for (key in keysToRemove) {
                cache.remove(key)
            }
        }
    }

    private fun renderLocked(
        r: PdfRenderer,
        index: Int,
        targetWidthPx: Int,
        cacheKey: String,
        maxPixelsCap: Double
    ): Pair<Bitmap?, Float?> {
        return try {
            r.openPage(index).use { page ->
                val rawRatio = (page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()).coerceIn(0.35f, 3.0f)
                renderPageBitmapWithOomRetry(
                    page = page,
                    rawRatio = rawRatio,
                    targetWidthPx = targetWidthPx,
                    maxPixelsCap = maxPixelsCap
                )?.also { bmp ->
                    cache.put(cacheKey, bmp)
                } to rawRatio
            }
        } catch (_: Throwable) {
            null to null
        }
    }

    private fun renderPageBitmapWithOomRetry(
        page: PdfRenderer.Page,
        rawRatio: Float,
        targetWidthPx: Int,
        maxPixelsCap: Double
    ): Bitmap? {
        val attempts = doubleArrayOf(maxPixelsCap, maxPixelsCap * 0.5)
        for ((attemptIdx, cap) in attempts.withIndex()) {
            var w = if (attemptIdx == 0) {
                targetWidthPx.coerceIn(280, 3200)
            } else {
                (targetWidthPx * 0.5f).roundToInt().coerceIn(280, 1600)
            }
            var h = (w / rawRatio).toInt().coerceAtLeast(160)
            val totalPixels = w.toDouble() * h.toDouble()
            if (totalPixels > cap) {
                val scale = sqrt(cap / totalPixels)
                w = (w * scale).toInt().coerceAtLeast(240)
                h = (h * scale).toInt().coerceAtLeast(160)
            }
            try {
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bmp
            } catch (_: OutOfMemoryError) {
                // Clear caches and retry once at half resolution
                runCatching { cache.evictAll() }
                runCatching { PdfThumbnailRenderer.clearCache() }
            }
        }
        return null
    }

    private fun renderZoomRegionLocked(
        r: PdfRenderer,
        index: Int,
        region: PdfZoomCropRegion,
        fullPageWidthPx: Int,
        maxRenderWidthPx: Int,
        cacheKey: String
    ): Bitmap? {
        return try {
            r.openPage(index).use { page ->
                val pW = page.width.coerceAtLeast(1).toFloat()
                val pH = page.height.coerceAtLeast(1).toFloat()
                val rawRatio = (pW / pH).coerceIn(0.35f, 3.0f)
                val visW = (region.rightNorm - region.leftNorm).coerceIn(0.08f, 1f)
                val visH = (region.bottomNorm - region.topNorm).coerceIn(0.08f, 1f)

                val caps = doubleArrayOf(budget.maxPagePixels, budget.maxPagePixels * 0.5)
                for ((attemptIdx, cap) in caps.withIndex()) {
                    val scaleFactor = if (attemptIdx == 0) 1f else 0.5f
                    var outW = (fullPageWidthPx * visW * scaleFactor).roundToInt()
                        .coerceIn(320, maxRenderWidthPx)
                    var outH = (outW * (visH / (visW * rawRatio))).roundToInt().coerceIn(200, 3200)
                    val pixels = outW.toDouble() * outH.toDouble()
                    if (pixels > cap) {
                        val s = sqrt(cap / pixels)
                        outW = (outW * s).toInt().coerceAtLeast(240)
                        outH = (outH * s).toInt().coerceAtLeast(180)
                    }
                    try {
                        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        val matrix = android.graphics.Matrix().apply {
                            setTranslate(-region.leftNorm * pW, -region.topNorm * pH)
                            postScale(outW / (visW * pW), outH / (visH * pH))
                        }
                        val destClip = Rect(0, 0, outW, outH)
                        page.render(bmp, destClip, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        cache.put(cacheKey, bmp)
                        return bmp
                    } catch (_: OutOfMemoryError) {
                        runCatching { cache.evictAll() }
                        runCatching { PdfThumbnailRenderer.clearCache() }
                    }
                }
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun closeRendererOnly() {
        MemoryTrimRegistry.unregister(trimListener)
        runCatching { cache.evictAll() }
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
    }

    override fun close() {
        closeRendererOnly()
        runCatching { if (tempFile?.exists() == true) tempFile.delete() }
    }

    companion object {
        /** Buckets base width slightly above viewport for crisp unzoomed text within device RAM caps. */
        fun baseWidthForDevice(viewportWidthPx: Int, budget: DeviceMemoryBudget.PdfRenderBudget): Int {
            val maxW = if (budget.isLowRam) 1280 else 1800
            return viewportWidthPx.coerceIn(720, maxW)
        }

        /** Opens the ParcelFileDescriptor and PdfRenderer strictly on Dispatchers.IO with clear errors. */
        suspend fun open(context: Context, pdfFile: ParsedDocument.PdfFile): PdfPageController =
            withContext(Dispatchers.IO) {
                val budget = DeviceMemoryBudget.pdfRenderBudget(context)
                val tempFile: File? = if (pdfFile.isTempFile && !pdfFile.localFilePath.isNullOrBlank()) {
                    File(pdfFile.localFilePath)
                } else {
                    null
                }
                val directFile: File? = if (!pdfFile.localFilePath.isNullOrBlank()) {
                    File(pdfFile.localFilePath)
                } else {
                    null
                }
                val (pfd, openErr) = try {
                    val descriptor = when {
                        directFile != null && directFile.exists() ->
                            ParcelFileDescriptor.open(directFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        else ->
                            context.contentResolver.openFileDescriptor(Uri.parse(pdfFile.uriString), "r")
                    }
                    if (descriptor == null) {
                        null to "Could not open a file descriptor for this PDF."
                    } else {
                        descriptor to null
                    }
                } catch (_: SecurityException) {
                    null to "Permission to read this PDF expired. Please choose the file again."
                } catch (t: Throwable) {
                    null to (t.message?.takeIf { it.isNotBlank() } ?: "Could not open this PDF file.")
                }

                if (pfd == null) {
                    return@withContext PdfPageController(tempFile, null, null, budget, openErr)
                }

                var renderer: PdfRenderer? = null
                var renderErr: String? = null
                var isLockedErr = false
                try {
                    renderer = PdfRenderer(pfd)
                    if (renderer.pageCount <= 0) {
                        renderErr = "This PDF is empty and has no pages."
                    }
                } catch (_: SecurityException) {
                    isLockedErr = true
                    renderErr = "This PDF is password-protected."
                } catch (t: Throwable) {
                    val msg = t.message.orEmpty().lowercase()
                    if (msg.contains("password") || msg.contains("encrypt") || msg.contains("security")) {
                        isLockedErr = true
                        renderErr = "This PDF is password-protected."
                    } else {
                        renderErr = "This PDF looks corrupted or damaged and cannot be rendered."
                    }
                }
                if (renderErr != null) {
                    runCatching { renderer?.close() }
                    runCatching { pfd.close() }
                    PdfPageController(tempFile, null, null, budget, renderErr, isLocked = isLockedErr)
                } else {
                    PdfPageController(tempFile, pfd, renderer, budget, null, isLocked = false)
                }
            }
    }
}

/**
 * Universal offline document viewer preserving the exact existing Jupitorx UI, toolbar,
 * colors, glass chrome, shimmer placeholders, and shared-element icon transition.
 *
 * Supports: PDF, DOC, DOCX, XLS, XLSX, PPT, PPTX, TXT, RTF, CSV/TSV, ODT, ODS, ODP, and Images.
 * Automatically fits page width to the viewport with smooth clamped pinch-to-zoom & double-tap zoom.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun DocumentReaderScreen(
    document: DocumentEntity,
    hazeState: HazeState,
    onProgressChange: (page: Int, totalPages: Int) -> Unit,
    onToggleFavourite: () -> Unit,
    onShare: () -> Unit,
    onOpenWithAnotherApp: () -> Unit,
    onChooseFileAgain: () -> Unit,
    onBack: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    modifier: Modifier = Modifier,
    sharedCardKey: String = "doc_card_${document.id}",
    bookmarks: List<BookmarkEntity> = emptyList(),
    paperMode: ReaderPaperMode = ReaderPaperMode.MATCH_APP,
    fontScale: Float = 1.0f,
    lineSpacing: Float = 1.6f,
    keepScreenOn: Boolean = false,
    onPaperModeChange: (ReaderPaperMode) -> Unit = {},
    onFontScaleChange: (Float) -> Unit = {},
    onLineSpacingChange: (Float) -> Unit = {},
    onKeepScreenOnChange: (Boolean) -> Unit = {},
    onToggleBookmark: (Int) -> Unit = {},
    onSaveBookmarkNote: (Int, String) -> Unit = { _, _ -> },
    onDeleteBookmark: (Long) -> Unit = {},
    onBackdropDarknessChange: (Boolean) -> Unit = {},
    onRegisterEditedPdf: (PdfToolOutput) -> Unit = {},
    onOpenEditedPdf: (PdfToolOutput) -> Unit = {},
    onShareEditedPdf: (File) -> Unit = {},
    instantOpen: Boolean = false
) {
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var backProgress by remember { mutableFloatStateOf(0f) }

    val colors = JupitorxTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    var showChrome by remember { mutableStateOf(true) }
    var showFindBar by remember(document.id) { mutableStateOf(false) }
    var findQuery by remember(document.id) { mutableStateOf("") }
    var pdfSearchState by remember(document.id) { mutableStateOf<PdfSearchState>(PdfSearchState.Idle) }
    var showFullNameDialog by remember(document.id) { mutableStateOf(false) }
    var webMatchActive by remember(document.id) { mutableIntStateOf(0) }
    var webMatchTotal by remember(document.id) { mutableIntStateOf(0) }
    var textMatchActiveIdx by remember(document.id) { mutableIntStateOf(0) }
    var showJumpSheet by remember(document.id) { mutableStateOf(false) }
    var showToolsSheet by remember(document.id) { mutableStateOf(false) }
    var showMoreMenu by remember(document.id) { mutableStateOf(false) }
    var showPageBadge by remember(document.id) { mutableStateOf(false) }
    var pageBadgeTrigger by remember(document.id) { mutableIntStateOf(0) }
    var bookmarkNoteTargetPage by remember(document.id) { mutableStateOf<Int?>(null) }

    // In-viewer PDF editor session state
    val pdfEditSession = remember(document.id) { PdfAnnotationSessionState() }
    var isPdfEditMode by remember(document.id) { mutableStateOf(false) }
    var pendingTextPlacement by remember(document.id) { mutableStateOf<PendingTextPlacement?>(null) }
    var showDiscardEditsDialog by remember(document.id) { mutableStateOf(false) }
    var pdfEditErrorMessage by remember(document.id) { mutableStateOf<String?>(null) }
    var isSavingPdfEdits by remember(document.id) { mutableStateOf(false) }
    var savePdfProgress by remember(document.id) { mutableFloatStateOf(0f) }
    var savePdfStatus by remember(document.id) { mutableStateOf("Preparing…") }
    var activeSaveJob by remember(document.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var savedPdfOutput by remember(document.id) { mutableStateOf<PdfToolOutput?>(null) }

    // In-viewer PDF tools & locked-PDF session unlock state
    var activePdfTool by remember(document.id) { mutableStateOf<PdfToolType?>(null) }
    var showAllPdfToolsSheet by remember(document.id) { mutableStateOf(false) }
    var isPdfLocked by remember(document.id) { mutableStateOf(false) }
    var unlockedTempFile by remember(document.id) { mutableStateOf<File?>(null) }
    var isUnlockingPdf by remember(document.id) { mutableStateOf(false) }
    var unlockPasswordError by remember(document.id) { mutableStateOf<String?>(null) }
    var webScrollFraction by remember(document.id) { mutableFloatStateOf(0f) }

    // Clean up decrypted session temp file when leaving the reader (preserve during rotation)
    DisposableEffect(unlockedTempFile) {
        val temp = unlockedTempFile
        onDispose {
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (temp != null && !isRotating) {
                runCatching { if (temp.exists()) temp.delete() }
            }
        }
    }

    // Local HazeState tied to the reader viewport so the PDF floating glass bar & scroll bubble blur real PDF pages
    val readerHazeState = rememberHazeState()

    var activeRichWebView by remember(document.id) { mutableStateOf<WebView?>(null) }

    var retryKey by remember(document.id) { mutableIntStateOf(0) }
    var openStartedElapsedMs by remember(document.id, document.uriString, retryKey) {
        mutableStateOf(SystemClock.elapsedRealtime())
    }
    var firstPageLogged by remember(document.id, document.uriString, retryKey) { mutableStateOf(false) }
    val logFirstPageReadyOnce: (String) -> Unit = { stage ->
        if (BuildConfig.DEBUG && !firstPageLogged) {
            firstPageLogged = true
            val elapsed = SystemClock.elapsedRealtime() - openStartedElapsedMs
            Log.d(
                "JupitorxPerf",
                "first_page_ready doc=${document.displayName} type=${document.documentType.name} stage=$stage elapsedMs=$elapsed"
            )
        }
    }

    var loadState by remember(document.id) { mutableStateOf<ReaderLoadState>(ReaderLoadState.Loading()) }
    var activeLoadJob by remember(document.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val parsedDocument = (loadState as? ReaderLoadState.Ready)?.document
    val isPdfMode = document.documentType == DocumentType.PDF || parsedDocument is ParsedDocument.PdfFile
    val isLoading = loadState is ReaderLoadState.Loading
    val errorState = loadState as? ReaderLoadState.Error
    val errorMessage = errorState?.message
    val isPermissionError = errorState?.isPermissionError == true
    var totalPages by remember(document.id) { mutableIntStateOf(document.totalPages.coerceAtLeast(1)) }
    var trackedPage by remember(document.id) { mutableIntStateOf(document.lastPage.coerceAtLeast(1)) }

    val saveEditedCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val output = savedPdfOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            scope.launch(Dispatchers.IO) {
                val res = runCatching {
                    val stream = context.contentResolver.openOutputStream(destUri)
                        ?: throw IllegalStateException("Could not open destination file.")
                    stream.use { out ->
                        output.file.inputStream().use { inp -> inp.copyTo(out) }
                    }
                }
                withContext(Dispatchers.Main) {
                    if (res.isSuccess) {
                        android.widget.Toast.makeText(context, "Saved copy successfully", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        pdfEditErrorMessage = "Could not save a copy to that folder."
                    }
                }
            }
        }
    }

    // Effective reader paper palette (hybrid default matches Google Drive, Word Mobile & Acrobat:
    // app chrome/outer desk follows Light/Dark theme, document page defaults to crisp #FFFFFF white)
    val effectiveModeKey = remember(paperMode) {
        when (paperMode) {
            ReaderPaperMode.MATCH_APP -> "white_auto"
            ReaderPaperMode.LIGHT -> "light"
            ReaderPaperMode.SEPIA -> "sepia"
            ReaderPaperMode.DARK -> "dark"
            ReaderPaperMode.OLED -> "oled"
        }
    }
    val useDarkPaper = effectiveModeKey == "dark" || effectiveModeKey == "oled"
    val webThemeMode = remember(effectiveModeKey, colors.isDark) {
        when (effectiveModeKey) {
            "white_auto" -> if (colors.isDark) "white_auto" else "light"
            else -> effectiveModeKey
        }
    }
    val readerOuterBg = remember(effectiveModeKey, colors.isDark) {
        when (effectiveModeKey) {
            "sepia" -> SepiaOuterBackground
            "oled" -> OledBackground
            "dark" -> Color(0xFF0A0F22)
            "light" -> Color(0xFFE9EEF7)
            else -> if (colors.isDark) Color(0xFF0A0F22) else Color(0xFFE9EEF7)
        }
    }
    val readerPageBg = remember(effectiveModeKey) {
        when (effectiveModeKey) {
            "sepia" -> SepiaPageBackground
            "oled" -> OledCard
            "dark" -> Color(0xFF121830)
            else -> Color.White
        }
    }
    val readerTextPrimary = remember(effectiveModeKey) {
        when (effectiveModeKey) {
            "sepia" -> SepiaTextPrimary
            "oled" -> OledTextPrimary
            "dark" -> Color(0xFFEEF2FF)
            else -> Color(0xFF0C1636)
        }
    }
    val readerTextSecondary = remember(effectiveModeKey) {
        when (effectiveModeKey) {
            "sepia" -> SepiaTextSecondary
            "oled" -> OledTextSecondary
            "dark" -> Color(0xFF9AA6C8)
            else -> Color(0xFF56617F)
        }
    }

    // Keep system status bar icons contrasted against the reader's actual outer desk color
    val isReaderBackdropDark = remember(readerOuterBg) { readerOuterBg.luminance() < 0.45f }
    LaunchedEffect(isReaderBackdropDark) {
        onBackdropDarknessChange(isReaderBackdropDark)
    }

    // Keep toolbar pinned open while search or 3-dot menu is open
    LaunchedEffect(showFindBar, showMoreMenu) {
        if (showFindBar || showMoreMenu) showChrome = true
    }

    // Auto-hide reader toolbar on scroll down, show on scroll up (for LazyColumn viewers)
    LaunchedEffect(listState, document.id) {
        var prevIdx = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged()
            .collect { (idx, offset) ->
                if (idx == 0 && offset < 28) {
                    showChrome = true
                } else if (idx > prevIdx || (idx == prevIdx && offset > prevOffset + 24)) {
                    if (!showFindBar && !showMoreMenu) showChrome = false
                } else if (idx < prevIdx || (idx == prevIdx && offset < prevOffset - 20)) {
                    showChrome = true
                }
                prevIdx = idx
                prevOffset = offset
            }
    }

    // Wake compact page counter capsule while scrolling LazyColumn
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            showPageBadge = true
            pageBadgeTrigger++
        }
    }

    // Fade page counter capsule out smoothly after 1.5s of inactivity
    LaunchedEffect(pageBadgeTrigger) {
        if (pageBadgeTrigger > 0) {
            delay(1500L)
            showPageBadge = false
        }
    }

    // Keep screen awake while reading if enabled
    DisposableEffect(view, keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    PredictiveBackHandler { progressFlow ->
        try {
            progressFlow.collect { event ->
                backProgress = if (reducedMotion) 0f else event.progress
            }
            when {
                isSavingPdfEdits -> {
                    activeSaveJob?.cancel()
                    isSavingPdfEdits = false
                }
                pdfEditErrorMessage != null -> pdfEditErrorMessage = null
                savedPdfOutput != null -> savedPdfOutput = null
                showDiscardEditsDialog -> showDiscardEditsDialog = false
                pendingTextPlacement != null -> pendingTextPlacement = null
                isPdfEditMode -> {
                    if (pdfEditSession.hasChanges) {
                        showDiscardEditsDialog = true
                    } else {
                        isPdfEditMode = false
                    }
                }
                showFullNameDialog -> showFullNameDialog = false
                showAllPdfToolsSheet -> showAllPdfToolsSheet = false
                activePdfTool != null -> activePdfTool = null
                bookmarkNoteTargetPage != null -> bookmarkNoteTargetPage = null
                showJumpSheet -> showJumpSheet = false
                showToolsSheet -> showToolsSheet = false
                showFindBar -> {
                    showFindBar = false
                    findQuery = ""
                    pdfSearchState = PdfSearchState.Idle
                    activeRichWebView?.clearMatches()
                }
                else -> onBack()
            }
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    // Clamped zoom state (used for Compose-rendered PDF, text, and images)
    var zoomScale by remember(document.id) { mutableFloatStateOf(1f) }
    var settledZoom by remember(document.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(document.id) { mutableStateOf(Offset.Zero) }
    val animatedZoom by animateFloatAsState(
        targetValue = zoomScale,
        animationSpec = Motion.uiSpring(reducedMotion),
        label = "reader_zoom"
    )
    // Debounce settled zoom so pinching stays 60fps and sharp text re-renders once zoom settles
    LaunchedEffect(zoomScale) {
        delay(180L)
        settledZoom = zoomScale
    }

    // Refresh WebView HTML docs only if paper polarity or app theme changes (never reloads PDFs)
    var htmlPaperReloadKey by remember(document.id, document.uriString) { mutableIntStateOf(0) }
    var lastHtmlIsDark by remember(document.id, document.uriString) { mutableStateOf<Boolean?>(null) }
    var lastHtmlUseDarkPaper by remember(document.id, document.uriString) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(colors.isDark, useDarkPaper, parsedDocument is ParsedDocument.RichHtmlDocument) {
        if (parsedDocument is ParsedDocument.RichHtmlDocument &&
            (lastHtmlIsDark != colors.isDark || lastHtmlUseDarkPaper != useDarkPaper)
        ) {
            htmlPaperReloadKey++
        }
    }

    // Load document when ID, URI, Retry, or HTML-paper polarity changes
    LaunchedEffect(document.id, document.uriString, retryKey, htmlPaperReloadKey) {
        openStartedElapsedMs = SystemClock.elapsedRealtime()
        firstPageLogged = false
        loadState = ReaderLoadState.Loading()
        zoomScale = 1f
        panOffset = Offset.Zero

        val requestedIsDark = colors.isDark
        val requestedUseDarkPaper = useDarkPaper
        val loadJob = launch {
            val result = try {
                UniversalDocumentEngine.loadDocument(
                    context = context,
                    uriString = document.uriString,
                    displayName = document.displayName,
                    mimeType = document.mimeType,
                    isDark = requestedIsDark,
                    useDarkPaper = requestedUseDarkPaper,
                    onCopyProgress = { copied, total ->
                        loadState = ReaderLoadState.Loading(copiedBytes = copied, totalBytes = total)
                    }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Result.failure(t)
            }

            lastHtmlIsDark = requestedIsDark
            lastHtmlUseDarkPaper = requestedUseDarkPaper

            result.onSuccess { doc ->
                when (doc) {
                    is ParsedDocument.TextPagesDocument -> {
                        totalPages = doc.pages.size.coerceAtLeast(1)
                        logFirstPageReadyOnce("text_pages")
                    }
                    is ParsedDocument.RichHtmlDocument -> {
                        totalPages = doc.totalPages.coerceAtLeast(1)
                        logFirstPageReadyOnce("rich_html")
                    }
                    is ParsedDocument.BundledOfficeDocument -> Unit // real count & perf logged via JS onReady
                    is ParsedDocument.UnsupportedLegacyDocument -> totalPages = 1
                    is ParsedDocument.ImageDocument -> {
                        totalPages = 1
                        logFirstPageReadyOnce("image")
                    }
                    is ParsedDocument.SpreadsheetDocument -> {
                        totalPages = doc.sheets.size.coerceAtLeast(1)
                        logFirstPageReadyOnce("spreadsheet_native")
                    }
                    is ParsedDocument.CsvDocument -> {
                        totalPages = 1
                        logFirstPageReadyOnce("csv_native")
                    }
                    is ParsedDocument.StreamingTextDocument -> {
                        totalPages = 1
                        logFirstPageReadyOnce("streaming_text")
                    }
                    is ParsedDocument.PdfFile -> Unit // populated by PdfPageController below
                }
                loadState = ReaderLoadState.Ready(doc)
            }.onFailure { err ->
                val rawMsg = err.message.orEmpty()
                val permissionDenied = err is SecurityException ||
                    err.cause is SecurityException ||
                    rawMsg.contains("Permission Denial", ignoreCase = true) ||
                    rawMsg.contains("grantUriPermission", ignoreCase = true) ||
                    rawMsg.contains("requires the provider be exported", ignoreCase = true) ||
                    rawMsg.contains("permission expired", ignoreCase = true)
                loadState = ReaderLoadState.Error(
                    message = if (permissionDenied) {
                        "Android revoked temporary access to this file from its original app (such as WhatsApp). Choose the file again to save a private offline copy in Jupitorx."
                    } else {
                        rawMsg.takeIf { it.isNotBlank() }
                            ?: "Could not open this document. It may be corrupted, password-protected, or moved."
                    },
                    isPermissionError = permissionDenied
                )
            }
        }
        activeLoadJob = loadJob
        try {
            loadJob.join()
        } finally {
            if (activeLoadJob === loadJob) {
                activeLoadJob = null
            }
        }
    }

    // Lifecycle-scoped PDF controller opened asynchronously off the main thread
    val pdfFileSpec = parsedDocument as? ParsedDocument.PdfFile
    val effectivePdfFileSpec = remember(pdfFileSpec, unlockedTempFile) {
        val base = pdfFileSpec ?: return@remember null
        val unlocked = unlockedTempFile
        if (unlocked != null && unlocked.exists()) {
            base.copy(
                uriString = Uri.fromFile(unlocked).toString(),
                localFilePath = unlocked.absolutePath,
                isTempFile = false
            )
        } else {
            base
        }
    }
    var pdfController by remember(effectivePdfFileSpec?.uriString, effectivePdfFileSpec?.localFilePath) {
        mutableStateOf<PdfPageController?>(null)
    }
    LaunchedEffect(effectivePdfFileSpec?.uriString, effectivePdfFileSpec?.localFilePath) {
        val spec = effectivePdfFileSpec ?: return@LaunchedEffect
        val opened = PdfPageController.open(context, spec)
        if (!kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]!!.isActive) {
            opened.close()
            return@LaunchedEffect
        }
        pdfController = opened
        if (opened.isValid) {
            isPdfLocked = false
            unlockPasswordError = null
            totalPages = opened.pageCount
            val resumeIdx = (document.lastPage - 1).coerceIn(0, (opened.pageCount - 1).coerceAtLeast(0))
            // Measure initial visible page first so Page 1 shows immediately
            opened.measureInitialPage(resumeIdx)
            if (resumeIdx > 0) {
                runCatching { listState.scrollToItem(resumeIdx) }
            }
            // Measure remaining page ratios in the background without mutating heights above scroll offset
            launch {
                opened.measureRemainingRatios(
                    firstVisibleIndexProvider = { listState.firstVisibleItemIndex }
                )
            }
        } else if (opened.isLocked) {
            isPdfLocked = true
        } else {
            isPdfLocked = false
            loadState = ReaderLoadState.Error(
                opened.openErrorMessage
                    ?: "Could not render this PDF. It may be password-protected or damaged."
            )
        }
    }
    DisposableEffect(pdfController) {
        val current = pdfController
        onDispose {
            val keepTemp = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (keepTemp && current != null) {
                runCatching { current.closeRendererOnly() }
            } else {
                current?.close()
            }
        }
    }

    // Live incremental page-by-page PDF text search (PdfBox-Android) updating results as each page is scanned
    LaunchedEffect(effectivePdfFileSpec?.uriString, effectivePdfFileSpec?.localFilePath, showFindBar, findQuery) {
        val spec = effectivePdfFileSpec ?: return@LaunchedEffect
        if (!showFindBar || isPdfLocked) {
            pdfSearchState = PdfSearchState.Idle
            return@LaunchedEffect
        }
        val trimmed = findQuery.trim()
        if (trimmed.isEmpty()) {
            pdfSearchState = PdfSearchState.Idle
            return@LaunchedEffect
        }
        pdfSearchState = PdfSearchState.Searching()
        delay(280L)
        var scrolledToFirstHit = false
        PdfSearchHelper.searchPagesFlow(
            context = context,
            uriString = spec.uriString,
            localFilePath = spec.localFilePath,
            query = trimmed
        ).collect { nextState ->
            pdfSearchState = nextState
            if (!scrolledToFirstHit && nextState is PdfSearchState.Matches && nextState.pages.isNotEmpty()) {
                scrolledToFirstHit = true
                runCatching { listState.animateScrollToItem((nextState.pages.first() - 1).coerceAtLeast(0)) }
            }
        }
    }

    // Resume saved page for multi-page text docs
    LaunchedEffect(parsedDocument, isLoading) {
        if (!isLoading && parsedDocument is ParsedDocument.TextPagesDocument) {
            val pages = (parsedDocument as ParsedDocument.TextPagesDocument).pages
            val resumeIdx = (document.lastPage - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            if (resumeIdx > 0) {
                runCatching { listState.scrollToItem(resumeIdx) }
            }
        }
    }

    // Live visible page calculation for LazyColumn-backed viewers (PDF & Text)
    val isWebViewMode = parsedDocument is ParsedDocument.RichHtmlDocument ||
        parsedDocument is ParsedDocument.BundledOfficeDocument
    val lazyCurrentPage by remember(totalPages) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                1
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val centered = visibleItems.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }
                ((centered?.index ?: listState.firstVisibleItemIndex) + 1).coerceIn(1, totalPages.coerceAtLeast(1))
            }
        }
    }

    val displayedPage = if (isWebViewMode) trackedPage else lazyCurrentPage
    val isCurrentPageBookmarked = remember(bookmarks, displayedPage) {
        bookmarks.any { it.pageNumber == displayedPage }
    }

    // Show page counter capsule briefly when document opens or page changes
    LaunchedEffect(displayedPage, totalPages, isLoading) {
        if (!isLoading && errorMessage == null && parsedDocument != null &&
            parsedDocument !is ParsedDocument.UnsupportedLegacyDocument
        ) {
            showPageBadge = true
            pageBadgeTrigger++
        }
    }

    // Text search matches for TextPagesDocument (TXT, Markdown)
    val textPages = (parsedDocument as? ParsedDocument.TextPagesDocument)?.pages.orEmpty()
    val textMatches = remember(textPages, findQuery) {
        val q = findQuery.trim()
        if (q.isEmpty() || textPages.isEmpty()) {
            emptyList()
        } else {
            val qLower = q.lowercase()
            buildList {
                textPages.forEachIndexed { pageIdx, page ->
                    val pLower = page.lowercase()
                    var from = 0
                    while (from < pLower.length) {
                        val hit = pLower.indexOf(qLower, from)
                        if (hit < 0) break
                        add(pageIdx to hit)
                        from = hit + qLower.length.coerceAtLeast(1)
                    }
                }
            }
        }
    }

    // Run WebView findAllAsync when query changes
    LaunchedEffect(findQuery, showFindBar, activeRichWebView) {
        if (!showFindBar) {
            webMatchActive = 0
            webMatchTotal = 0
            activeRichWebView?.clearMatches()
            return@LaunchedEffect
        }
        val targetWv = activeRichWebView
        if (targetWv != null) {
            val q = findQuery.trim()
            if (q.isEmpty()) {
                webMatchActive = 0
                webMatchTotal = 0
                targetWv.clearMatches()
            } else {
                targetWv.setFindListener { activeOrdinal, count, _ ->
                    webMatchTotal = count
                    webMatchActive = if (count > 0) activeOrdinal + 1 else 0
                }
                targetWv.findAllAsync(q)
            }
        } else if (textMatches.isNotEmpty()) {
            textMatchActiveIdx = 0
            scope.launch {
                runCatching { listState.animateScrollToItem(textMatches.first().first) }
            }
        }
    }

    val jumpToPage: (Int) -> Unit = { targetPage ->
        val safePage = targetPage.coerceIn(1, totalPages.coerceAtLeast(1))
        when {
            parsedDocument is ParsedDocument.BundledOfficeDocument -> {
                trackedPage = safePage
                activeRichWebView?.evaluateJavascript(
                    "if (window.jumpToPage) window.jumpToPage($safePage);",
                    null
                )
            }
            parsedDocument is ParsedDocument.RichHtmlDocument -> {
                trackedPage = safePage
                activeRichWebView?.let { wv ->
                    val frac = if (totalPages > 1) ((safePage - 1).toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f) else 0f
                    if (wv is TrackingWebView) {
                        wv.scrollToFraction(frac)
                    } else {
                        val contentH = (wv.contentHeight * wv.resources.displayMetrics.density).toInt()
                        val scrollable = (contentH - wv.height).coerceAtLeast(0)
                        wv.scrollTo(0, (scrollable * frac).toInt())
                    }
                }
            }
            else -> {
                scope.launch {
                    runCatching { listState.animateScrollToItem(safePage - 1) }
                }
            }
        }
    }

    // Debounced auto-persist reading progress back to Room
    LaunchedEffect(displayedPage, totalPages, isLoading, parsedDocument, errorMessage) {
        if (!isLoading && errorMessage == null && totalPages >= 1 && parsedDocument != null) {
            delay(600L)
            onProgressChange(displayedPage, totalPages)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                if (backProgress > 0f) {
                    translationX = size.width * (backProgress * 0.28f)
                    alpha = 1f - backProgress * 0.16f
                }
            }
            .background(readerOuterBg)
    ) {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val topChromeReserve = statusBarTop + 76.dp
        val bottomChromeReserve = navBarBottom + 76.dp
        val pdfTopReserve = statusBarTop + PdfTopBarContentClearance
        val pdfBottomReserve = if (isPdfMode && !isPdfLocked) navBarBottom + 88.dp else navBarBottom + 16.dp
        val availablePageWidth = (maxWidth - 24.dp).coerceAtLeast(180.dp)
        val availablePageHeight = (maxHeight - topChromeReserve - bottomChromeReserve).coerceAtLeast(180.dp)

        // Exact ISO A4 dimensions (210:297) guaranteed to fit 100% inside both width & height (non-PDF)
        val a4PageWidth = if (availablePageWidth / availablePageHeight > A4_ASPECT_RATIO) {
            availablePageHeight * A4_ASPECT_RATIO
        } else {
            availablePageWidth
        }
        val a4PageHeight = a4PageWidth / A4_ASPECT_RATIO

        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(360f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(480f)
        // Recalculate fit & clamp pan cleanly when the screen rotates or resizes
        LaunchedEffect(viewportWidthPx, viewportHeightPx) {
            val maxPanX = (viewportWidthPx * (zoomScale - 1f)) * 0.5f
            val maxPanY = (viewportHeightPx * (zoomScale - 1f)) * 0.5f
            panOffset = if (zoomScale <= 1.02f) {
                Offset.Zero
            } else {
                Offset(
                    x = panOffset.x.coerceIn(-maxPanX, maxPanX),
                    y = panOffset.y.coerceIn(-maxPanY, maxPanY)
                )
            }
        }

        // PDF base page width bounded by device RAM tier; zoomed detail renders ONLY visible crop via destClip
        val rawViewportWidthPx = with(density) { maxWidth.toPx() }.toInt()
        val deviceBudget = remember(context) { DeviceMemoryBudget.pdfRenderBudget(context) }
        val basePdfRenderWidthPx = PdfPageController.baseWidthForDevice(rawViewportWidthPx, deviceBudget)
        val maxAllowedZoom = 5f

        // Smart non-interfering pinch-to-zoom & pan modifier ONLY for non-WebView surfaces.
        // At 1.0x zoom, single-finger drags pass 100% untouched to LazyColumn so vertical scrolling
        // never stutters, clips, or triggers unexpected zoom changes.
        val composeZoomModifier = if (isWebViewMode) {
            Modifier
        } else {
            val allowTapGestures = !isPdfEditMode
            val allowSingleFingerPan = !isPdfEditMode || pdfEditSession.activeTool == PdfEditToolMode.PAN_SELECT
            Modifier
                .then(
                    if (allowTapGestures) {
                        Modifier.pointerInput(document.id, viewportWidthPx, viewportHeightPx) {
                            detectTapGestures(
                                onTap = { showChrome = !showChrome },
                                onDoubleTap = { tapOffset ->
                                    if (zoomScale > 1.05f) {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    } else {
                                        val targetZoom = 2.5f
                                        val maxPanX = (viewportWidthPx * (targetZoom - 1f)) * 0.5f
                                        val maxPanY = (viewportHeightPx * (targetZoom - 1f)) * 0.5f
                                        zoomScale = targetZoom
                                        // Zoom smoothly toward the tapped spot without toggling the top bar
                                        panOffset = Offset(
                                            x = ((viewportWidthPx * 0.5f - tapOffset.x) * (targetZoom - 1f))
                                                .coerceIn(-maxPanX, maxPanX),
                                            y = ((viewportHeightPx * 0.5f - tapOffset.y) * (targetZoom - 1f))
                                                .coerceIn(-maxPanY, maxPanY)
                                        )
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .pointerInput(document.id, viewportWidthPx, viewportHeightPx, maxAllowedZoom, allowSingleFingerPan) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2) {
                                // Smooth multi-touch pinch zoom (1x–5x)
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val nextZoom = (zoomScale * zoomChange).coerceIn(1f, maxAllowedZoom)
                                    val maxPanX = (viewportWidthPx * (nextZoom - 1f)) * 0.5f
                                    val maxPanY = (viewportHeightPx * (nextZoom - 1f)) * 0.5f
                                    zoomScale = nextZoom
                                    panOffset = if (nextZoom <= 1.02f) {
                                        Offset.Zero
                                    } else {
                                        Offset(
                                            x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        )
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } else if (allowSingleFingerPan && pointerCount == 1 && zoomScale > 1.03f) {
                                // Smooth horizontal + bounded vertical panning, seamlessly yielding to LazyColumn at edges
                                val panChange = event.calculatePan()
                                if (panChange != Offset.Zero) {
                                    val maxPanX = (viewportWidthPx * (zoomScale - 1f)) * 0.5f
                                    val maxPanY = (viewportHeightPx * (zoomScale - 1f)) * 0.5f
                                    if (abs(panChange.x) > abs(panChange.y) * 1.15f) {
                                        panOffset = Offset(
                                            x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                            y = panOffset.y
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else {
                                        val nextY = (panOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                        if (abs(nextY - panOffset.y) > 0.5f) {
                                            panOffset = Offset(
                                                x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                                y = nextY
                                            )
                                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                                        }
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoomScale < 1.03f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        }
                    }
                }
        }

        // Main document viewport (local Haze source for the floating frosted glass chrome)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .hazeSource(state = readerHazeState)
                .then(composeZoomModifier)
        ) {
            when {
                isLoading || (pdfFileSpec != null && pdfController == null && errorMessage == null) -> {
                    val copyProgress = loadState as? ReaderLoadState.Loading
                    if (copyProgress != null && copyProgress.copiedBytes > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = JupitorxRadius.CardShape,
                                color = colors.card,
                                border = BorderStroke(1.dp, colors.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Preparing large file…",
                                        style = JupitorxTextStyles.SectionTitle,
                                        color = colors.textPrimary
                                    )
                                    val totalB = copyProgress.totalBytes
                                    if (totalB > 0L) {
                                        val frac = (copyProgress.copiedBytes.toFloat() / totalB.toFloat()).coerceIn(0f, 1f)
                                        LinearProgressIndicator(
                                            progress = { frac },
                                            color = colors.accent,
                                            trackColor = colors.softAccent,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "${DeviceMemoryBudget.formatMb(copyProgress.copiedBytes)} of ${DeviceMemoryBudget.formatMb(totalB)}",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.textSecondary
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            color = colors.accent,
                                            trackColor = colors.softAccent,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "${DeviceMemoryBudget.formatMb(copyProgress.copiedBytes)} copied…",
                                            style = JupitorxTextStyles.FileDetail,
                                            color = colors.textSecondary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            activeLoadJob?.cancel()
                                            onBack()
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("reader_cancel_copy_button")
                                    ) {
                                        Text("Cancel", fontFamily = ManropeFontFamily, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    } else if (instantOpen) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(readerPageBg)
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = pdfTopReserve),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(A4_ASPECT_RATIO)
                            ) {
                                PdfPageShimmerPlaceholder(aspectRatio = A4_ASPECT_RATIO)
                            }
                        }
                    }
                }

                isPdfLocked && unlockedTempFile == null -> {
                    PdfPasswordPromptCard(
                        fileName = document.displayName,
                        isUnlocking = isUnlockingPdf,
                        errorMessage = unlockPasswordError,
                        onClearError = { unlockPasswordError = null },
                        onSubmitPassword = { enteredPassword ->
                            val sourceSpec = pdfFileSpec
                            val targetUri = when {
                                !sourceSpec?.localFilePath.isNullOrBlank() && File(sourceSpec!!.localFilePath!!).exists() ->
                                    Uri.fromFile(File(sourceSpec.localFilePath!!))
                                !sourceSpec?.uriString.isNullOrBlank() ->
                                    Uri.parse(sourceSpec!!.uriString)
                                else -> Uri.parse(document.uriString)
                            }
                            isUnlockingPdf = true
                            unlockPasswordError = null
                            scope.launch {
                                val res = PdfToolsEngine.decryptPdfToTempFile(
                                    context = context,
                                    sourceUri = targetUri,
                                    password = enteredPassword
                                )
                                isUnlockingPdf = false
                                res.onSuccess { session ->
                                    unlockedTempFile = session.tempFile
                                    isPdfLocked = false
                                    unlockPasswordError = null
                                }.onFailure { err ->
                                    val msg = (err as? PdfToolException)?.userMessage
                                        ?: "Incorrect password. Please try again."
                                    unlockPasswordError = msg
                                }
                            }
                        },
                        onOpenExternally = onOpenWithAnotherApp,
                        onBack = onBack
                    )
                }

                errorMessage != null -> {
                    ReaderErrorCard(
                        title = if (isPermissionError) "Access to this file expired" else "Couldn't open this file",
                        message = errorMessage,
                        primaryActionLabel = if (isPermissionError) "Choose file again" else "Open with another app",
                        showPrimaryAction = true,
                        onPrimaryAction = if (isPermissionError) onChooseFileAgain else onOpenWithAnotherApp,
                        onRetry = if (!isPermissionError) ({ retryKey++ }) else null
                    )
                }

                parsedDocument is ParsedDocument.UnsupportedLegacyDocument -> {
                    val legacy = parsedDocument as ParsedDocument.UnsupportedLegacyDocument
                    val label = if (legacy.format == com.example.data.reader.DocumentFormat.UNKNOWN) {
                        "File format not supported"
                    } else {
                        "Old .${legacy.format.name.lowercase()} format not supported"
                    }
                    ReaderErrorCard(
                        title = label,
                        message = legacy.reason,
                        primaryActionLabel = "Open with another app",
                        showPrimaryAction = true,
                        onPrimaryAction = onOpenWithAnotherApp,
                        onRetry = null
                    )
                }

                parsedDocument is ParsedDocument.BundledOfficeDocument -> {
                    val officeDoc = parsedDocument as ParsedDocument.BundledOfficeDocument
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        OfflineBundledOfficeWebView(
                            doc = officeDoc,
                            themeMode = webThemeMode,
                            backgroundColor = readerOuterBg.toArgb(),
                            initialPage = document.lastPage,
                            onWebViewReady = { wv -> activeRichWebView = wv },
                            onReady = { count ->
                                totalPages = count.coerceAtLeast(1)
                                logFirstPageReadyOnce("bundled_office")
                            },
                            onPageChanged = { page ->
                                trackedPage = page
                                showPageBadge = true
                                pageBadgeTrigger++
                            },
                            onTapToggleChrome = {
                                showChrome = !showChrome
                                if (showChrome) {
                                    showPageBadge = true
                                    pageBadgeTrigger++
                                }
                            },
                            onScrollDirectionChanged = { isScrollingDown ->
                                showPageBadge = true
                                pageBadgeTrigger++
                                if (isScrollingDown && !showFindBar && !showMoreMenu) showChrome = false
                                else if (!isScrollingDown) showChrome = true
                            },
                            onScrollFractionChanged = { frac ->
                                webScrollFraction = frac
                            },
                            onError = { msg ->
                                activeRichWebView = null
                                loadState = ReaderLoadState.Error(msg)
                            },
                            onRenderProcessGone = {
                                activeRichWebView = null
                                loadState = ReaderLoadState.Error(
                                    "The preview renderer stopped unexpectedly. Tap Retry to reload this document."
                                )
                            }
                        )
                    }
                }

                parsedDocument is ParsedDocument.RichHtmlDocument -> {
                    val richDoc = parsedDocument as ParsedDocument.RichHtmlDocument
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        OfflineRichDocumentWebView(
                            html = richDoc.html,
                            totalPages = richDoc.totalPages,
                            initialPage = document.lastPage,
                            backgroundColor = readerOuterBg.toArgb(),
                            onWebViewReady = { wv -> activeRichWebView = wv },
                            onPageChanged = { page ->
                                trackedPage = page
                                showPageBadge = true
                                pageBadgeTrigger++
                            },
                            onTapToggleChrome = {
                                showChrome = !showChrome
                                if (showChrome) {
                                    showPageBadge = true
                                    pageBadgeTrigger++
                                }
                            },
                            onScrollDirectionChanged = { isScrollingDown ->
                                showPageBadge = true
                                pageBadgeTrigger++
                                if (isScrollingDown && !showFindBar && !showMoreMenu) showChrome = false
                                else if (!isScrollingDown) showChrome = true
                            },
                            onScrollFractionChanged = { frac ->
                                webScrollFraction = frac
                            },
                            onRenderProcessGone = {
                                activeRichWebView = null
                                loadState = ReaderLoadState.Error(
                                    "The preview renderer stopped unexpectedly. Tap Retry to reload this document."
                                )
                            }
                        )
                    }
                }

                parsedDocument is ParsedDocument.SpreadsheetDocument -> {
                    SpreadsheetReaderView(
                        doc = parsedDocument as ParsedDocument.SpreadsheetDocument,
                        pageBg = readerPageBg,
                        textPrimary = readerTextPrimary,
                        textSecondary = readerTextSecondary,
                        isDark = effectiveModeKey == "dark" || effectiveModeKey == "oled",
                        onError = { msg -> loadState = ReaderLoadState.Error(msg) }
                    )
                }

                parsedDocument is ParsedDocument.CsvDocument -> {
                    CsvReaderView(
                        doc = parsedDocument as ParsedDocument.CsvDocument,
                        pageBg = readerPageBg,
                        textPrimary = readerTextPrimary,
                        textSecondary = readerTextSecondary,
                        isDark = effectiveModeKey == "dark" || effectiveModeKey == "oled",
                        onError = { msg -> loadState = ReaderLoadState.Error(msg) }
                    )
                }

                parsedDocument is ParsedDocument.StreamingTextDocument -> {
                    StreamingTextReaderView(
                        doc = parsedDocument as ParsedDocument.StreamingTextDocument,
                        listState = listState,
                        pageBg = readerPageBg,
                        textPrimary = readerTextPrimary,
                        textSecondary = readerTextSecondary,
                        fontScale = fontScale,
                        lineSpacing = lineSpacing,
                        findQuery = findQuery,
                        accentColor = colors.accent,
                        onError = { msg -> loadState = ReaderLoadState.Error(msg) },
                        a4PageWidth = a4PageWidth,
                        a4PageHeight = a4PageHeight,
                        topPadding = pdfTopReserve,
                        bottomPadding = pdfBottomReserve
                    )
                }

                parsedDocument is ParsedDocument.ImageDocument -> {
                    val imgDoc = parsedDocument as ParsedDocument.ImageDocument
                    DisposableEffect(imgDoc.localFilePath, imgDoc.ownsTempFile) {
                        onDispose {
                            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
                            if (imgDoc.ownsTempFile && !isRotating) {
                                runCatching {
                                    val f = File(imgDoc.localFilePath)
                                    if (f.exists()) f.delete()
                                }
                            }
                        }
                    }
                    val imageModel = remember(imgDoc.localFilePath, imgDoc.uriString) {
                        val file = File(imgDoc.localFilePath)
                        val data: Any = if (file.exists()) file else Uri.parse(imgDoc.uriString)
                        ImageRequest.Builder(context)
                            .data(data)
                            .size(2048)
                            .allowHardware(true)
                            .crossfade(true)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .padding(
                                top = pdfTopReserve,
                                bottom = pdfBottomReserve
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = imageModel,
                            contentDescription = document.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                pdfController != null && pdfController!!.isValid -> {
                    val controller = pdfController!!
                    // Prefetch nearby pages off the main thread; trim radius to 1 on low-RAM or while zoomed
                    LaunchedEffect(controller, lazyCurrentPage, basePdfRenderWidthPx, settledZoom) {
                        val effectiveRadius = if (controller.budget.isLowRam || settledZoom > 1.25f) 1 else controller.budget.prefetchRadius
                        controller.prefetchNearbyPages(
                            centerIndex = (lazyCurrentPage - 1).coerceAtLeast(0),
                            targetWidthPx = basePdfRenderWidthPx,
                            radius = effectiveRadius
                        )
                    }
                    val allowLazyPdfScroll = !isPdfEditMode ||
                        pdfEditSession.activeTool == PdfEditToolMode.PAN_SELECT ||
                        pdfEditSession.activeTool == PdfEditToolMode.ADD_TEXT ||
                        pdfEditSession.activeTool == PdfEditToolMode.ERASE
                    // Full-width edge-to-edge continuous PDF viewer with original per-page aspect ratios
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = allowLazyPdfScroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .testTag("reader_vertical_scroll"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(
                            top = pdfTopReserve,
                            bottom = if (isPdfEditMode) navBarBottom + 152.dp else pdfBottomReserve,
                            start = 0.dp,
                            end = 0.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            count = totalPages,
                            key = { pageIndex -> "pdf_page_${document.id}_$pageIndex" },
                            contentType = { "pdf_page" }
                        ) { pageIndex ->
                            val showOverlay = isPdfEditMode ||
                                pdfEditSession.annotations.any { it.pageIndex == pageIndex }
                            DrivePdfPageItem(
                                controller = controller,
                                listState = listState,
                                pageIndex = pageIndex,
                                totalPages = totalPages,
                                baseWidthPx = basePdfRenderWidthPx,
                                settledZoom = settledZoom,
                                panOffset = panOffset,
                                viewportWidthPx = viewportWidthPx,
                                viewportHeightPx = viewportHeightPx,
                                effectiveModeKey = effectiveModeKey,
                                pageBackground = readerPageBg,
                                showShimmer = !instantOpen,
                                onFirstPageRendered = { logFirstPageReadyOnce("pdf_bitmap") },
                                overlayContent = if (showOverlay) {
                                    {
                                        PdfPageAnnotationOverlay(
                                            pageIndex = pageIndex,
                                            isEditMode = isPdfEditMode,
                                            session = pdfEditSession,
                                            onRequestAddText = { pIdx, nx, ny ->
                                                pendingTextPlacement = PendingTextPlacement(
                                                    pageIndex = pIdx,
                                                    normX = nx,
                                                    normY = ny
                                                )
                                            },
                                            onRequestEditText = { existingNote ->
                                                pendingTextPlacement = PendingTextPlacement(
                                                    pageIndex = existingNote.pageIndex,
                                                    normX = existingNote.normX,
                                                    normY = existingNote.normY,
                                                    editingNote = existingNote
                                                )
                                            }
                                        )
                                    }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }

                parsedDocument is ParsedDocument.TextPagesDocument -> {
                    val textDoc = parsedDocument as ParsedDocument.TextPagesDocument
                    val pages = textDoc.pages
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .testTag("reader_vertical_scroll"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(
                            top = pdfTopReserve,
                            bottom = pdfBottomReserve,
                            start = 0.dp,
                            end = 0.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        textDoc.previewNotice?.takeIf { it.isNotBlank() }?.let { notice ->
                            item(key = "text_preview_notice") {
                                Surface(
                                    color = colors.softAccent,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = notice,
                                        style = JupitorxTextStyles.FileDetail,
                                        color = colors.accent,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = pages,
                            key = { idx, _ -> "doc_page_${document.id}_$idx" },
                            contentType = { _, _ -> "text_page" }
                        ) { idx, pageContent ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(A4_ASPECT_RATIO)
                                    .background(readerPageBg)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp, vertical = 18.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        val qTrim = findQuery.trim()
                                        val highlighted = remember(pageContent, qTrim, colors.accent) {
                                            if (qTrim.isEmpty()) {
                                                null
                                            } else {
                                                val lower = pageContent.lowercase()
                                                val qLow = qTrim.lowercase()
                                                if (!lower.contains(qLow)) {
                                                    null
                                                } else {
                                                    buildAnnotatedString {
                                                        append(pageContent)
                                                        var start = 0
                                                        while (start < lower.length) {
                                                            val hit = lower.indexOf(qLow, start)
                                                            if (hit < 0) break
                                                            addStyle(
                                                                SpanStyle(
                                                                    background = colors.accent.copy(alpha = 0.28f),
                                                                    fontWeight = FontWeight.SemiBold
                                                                ),
                                                                start = hit,
                                                                end = (hit + qLow.length).coerceAtMost(pageContent.length)
                                                            )
                                                            start = hit + qLow.length.coerceAtLeast(1)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        val bodyStyle = JupitorxTextStyles.ReadingBody.copy(
                                            fontSize = (17f * fontScale).sp,
                                            lineHeight = (17f * fontScale * lineSpacing).sp
                                        )
                                        if (highlighted != null) {
                                            Text(
                                                text = highlighted,
                                                style = bodyStyle,
                                                color = readerTextPrimary
                                            )
                                        } else {
                                            Text(
                                                text = pageContent,
                                                style = bodyStyle,
                                                color = readerTextPrimary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Page ${idx + 1} of $totalPages",
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        color = readerTextSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Solid status bar backing so scrolled page text never runs beneath system status bar icons
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop)
                .background(readerOuterBg)
        )

        // Unified slim floating frosted glass top bar (52dp, 16dp radius, 8dp side margin) for ALL document viewers
        val activeSearchState = remember(isPdfMode, isWebViewMode, pdfSearchState, findQuery, webMatchActive, webMatchTotal, textMatches, textMatchActiveIdx) {
            when {
                isPdfMode -> pdfSearchState
                findQuery.isBlank() -> PdfSearchState.Idle
                isWebViewMode -> {
                    if (webMatchTotal > 0) {
                        PdfSearchState.Matches(
                            pages = List(webMatchTotal) { it + 1 },
                            activeIndex = (webMatchActive - 1).coerceIn(0, webMatchTotal - 1)
                        )
                    } else {
                        PdfSearchState.Empty("No matches found.")
                    }
                }
                textMatches.isNotEmpty() -> {
                    PdfSearchState.Matches(
                        pages = textMatches.map { it.first + 1 },
                        activeIndex = textMatchActiveIdx.coerceIn(0, textMatches.lastIndex)
                    )
                }
                else -> PdfSearchState.Empty("No matches found.")
            }
        }
        val searchPlaceholder = remember(document.documentType) {
            when (document.documentType) {
                DocumentType.PDF -> "Search in PDF…"
                DocumentType.WORD -> "Search in Word…"
                DocumentType.SLIDES -> "Search in slides…"
                DocumentType.EXCEL -> "Search in sheet…"
                else -> "Search in document…"
            }
        }

        val resolvedPdfUri = remember(effectivePdfFileSpec, document.uriString) {
            val localPath = effectivePdfFileSpec?.localFilePath.orEmpty()
            val localFile = localPath.takeIf { it.isNotBlank() }?.let { File(it) }
            when {
                localFile != null && localFile.exists() -> Uri.fromFile(localFile)
                !effectivePdfFileSpec?.uriString.isNullOrBlank() -> Uri.parse(effectivePdfFileSpec!!.uriString)
                else -> Uri.parse(document.uriString)
            }
        }

        val startSavePdfEdits: (Boolean) -> Unit = { exitAfterDialog ->
            val targetUri = resolvedPdfUri
            activeSaveJob?.cancel()
            isSavingPdfEdits = true
            savePdfProgress = 0.08f
            savePdfStatus = "Preparing PDF document…"
            val outputName = "${document.displayName.substringBeforeLast('.')}_edited"
            activeSaveJob = scope.launch {
                val res = PdfToolsEngine.saveAnnotatedPdf(
                    context = context,
                    sourceUri = targetUri,
                    annotations = pdfEditSession.annotations,
                    outputName = outputName,
                    onProgress = { progress, msg ->
                        savePdfProgress = progress
                        savePdfStatus = msg
                    }
                )
                isSavingPdfEdits = false
                res.onSuccess { output ->
                    onRegisterEditedPdf(output)
                    if (exitAfterDialog) {
                        pdfEditSession.resetAll()
                        isPdfEditMode = false
                    }
                    savedPdfOutput = output
                }.onFailure { err ->
                    val msg = (err as? PdfToolException)?.userMessage
                        ?: err.message
                        ?: "Could not save edits to this PDF."
                    pdfEditErrorMessage = msg
                }
            }
        }

        AnimatedVisibility(
            visible = !isPdfEditMode && (showChrome || showFindBar || showMoreMenu),
            enter = slideInVertically(
                animationSpec = tween(if (reducedMotion) 0 else 250, easing = FastOutSlowInEasing)
            ) { -it } + fadeIn(
                animationSpec = tween(if (reducedMotion) 0 else 250, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                animationSpec = tween(if (reducedMotion) 0 else 250, easing = FastOutSlowInEasing)
            ) { -it } + fadeOut(
                animationSpec = tween(if (reducedMotion) 0 else 250, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            PdfFloatingTopBar(
                fileName = document.displayName,
                hazeState = readerHazeState,
                showSearchBar = showFindBar,
                searchQuery = findQuery,
                searchState = activeSearchState,
                showMoreMenu = showMoreMenu,
                isCurrentPageBookmarked = isCurrentPageBookmarked,
                currentPage = displayedPage,
                isFavourite = document.isFavourite,
                searchPlaceholder = searchPlaceholder,
                onBack = onBack,
                onTitleClick = { showFullNameDialog = true },
                onMoreMenuExpandedChange = { showMoreMenu = it },
                onStartEditPdf = if (isPdfMode && pdfController?.isValid == true) {
                    {
                        scope.launch {
                            val check = PdfToolsEngine.checkPdfEditable(context, resolvedPdfUri)
                            check.onSuccess {
                                showFindBar = false
                                findQuery = ""
                                pdfSearchState = PdfSearchState.Idle
                                showChrome = true
                                isPdfEditMode = true
                            }.onFailure { err ->
                                pdfEditErrorMessage = (err as? PdfToolException)?.userMessage
                                    ?: "This PDF cannot be edited right now."
                            }
                        }
                    }
                } else {
                    null
                },
                onOpenPdfTool = if (isPdfMode && pdfController?.isValid == true) {
                    { tool ->
                        showFindBar = false
                        findQuery = ""
                        pdfSearchState = PdfSearchState.Idle
                        activePdfTool = tool
                    }
                } else {
                    null
                },
                onOpenAllPdfTools = if (isPdfMode && pdfController?.isValid == true) {
                    { showAllPdfToolsSheet = true }
                } else {
                    null
                },
                isDecryptedLockedPdf = unlockedTempFile != null,
                onOpenSearch = {
                    showChrome = true
                    showFindBar = true
                },
                onOpenAdjust = { showToolsSheet = true },
                onToggleBookmark = { onToggleBookmark(displayedPage) },
                onToggleFavourite = onToggleFavourite,
                onSearchQueryChange = { findQuery = it },
                onSearchPrev = {
                    when {
                        isPdfMode -> {
                            val current = pdfSearchState
                            if (current is PdfSearchState.Matches && current.pages.isNotEmpty()) {
                                val prevIdx = if (current.activeIndex - 1 < 0) current.pages.lastIndex else current.activeIndex - 1
                                pdfSearchState = current.copy(activeIndex = prevIdx)
                                scope.launch {
                                    runCatching { listState.animateScrollToItem((current.pages[prevIdx] - 1).coerceAtLeast(0)) }
                                }
                            }
                        }
                        activeRichWebView != null -> activeRichWebView?.findNext(false)
                        textMatches.isNotEmpty() -> {
                            textMatchActiveIdx = if (textMatchActiveIdx - 1 < 0) textMatches.lastIndex else textMatchActiveIdx - 1
                            scope.launch {
                                runCatching { listState.animateScrollToItem(textMatches[textMatchActiveIdx].first) }
                            }
                        }
                    }
                },
                onSearchNext = {
                    when {
                        isPdfMode -> {
                            val current = pdfSearchState
                            if (current is PdfSearchState.Matches && current.pages.isNotEmpty()) {
                                val nextIdx = (current.activeIndex + 1) % current.pages.size
                                pdfSearchState = current.copy(activeIndex = nextIdx)
                                scope.launch {
                                    runCatching { listState.animateScrollToItem((current.pages[nextIdx] - 1).coerceAtLeast(0)) }
                                }
                            }
                        }
                        activeRichWebView != null -> activeRichWebView?.findNext(true)
                        textMatches.isNotEmpty() -> {
                            textMatchActiveIdx = (textMatchActiveIdx + 1) % textMatches.size
                            scope.launch {
                                runCatching { listState.animateScrollToItem(textMatches[textMatchActiveIdx].first) }
                            }
                        }
                    }
                },
                onCloseSearch = {
                    showFindBar = false
                    findQuery = ""
                    pdfSearchState = PdfSearchState.Idle
                    activeRichWebView?.clearMatches()
                }
            )
        }

        AnimatedVisibility(
            visible = isPdfEditMode,
            enter = slideInVertically(
                animationSpec = tween(if (reducedMotion) 0 else 220, easing = FastOutSlowInEasing)
            ) { -it } + fadeIn(tween(if (reducedMotion) 0 else 220)),
            exit = slideOutVertically(
                animationSpec = tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)
            ) { -it } + fadeOut(tween(if (reducedMotion) 0 else 200)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            PdfEditTopBar(
                currentPage = displayedPage,
                totalPages = totalPages,
                canUndo = pdfEditSession.canUndo,
                canRedo = pdfEditSession.canRedo,
                canSave = pdfEditSession.hasChanges && !isSavingPdfEdits,
                hazeState = readerHazeState,
                onClose = {
                    if (pdfEditSession.hasChanges) {
                        showDiscardEditsDialog = true
                    } else {
                        isPdfEditMode = false
                    }
                },
                onUndo = { pdfEditSession.undo() },
                onRedo = { pdfEditSession.redo() },
                onSave = { startSavePdfEdits(false) }
            )
        }

        AnimatedVisibility(
            visible = isPdfEditMode,
            enter = slideInVertically(
                animationSpec = tween(if (reducedMotion) 0 else 240, easing = FastOutSlowInEasing)
            ) { it } + fadeIn(tween(if (reducedMotion) 0 else 240)),
            exit = slideOutVertically(
                animationSpec = tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)
            ) { it } + fadeOut(tween(if (reducedMotion) 0 else 200)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PdfEditBottomDock(
                session = pdfEditSession,
                currentPageIndex = (displayedPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                hazeState = readerHazeState,
                onAddTextOnCurrentPage = {
                    pendingTextPlacement = PendingTextPlacement(
                        pageIndex = (displayedPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                        normX = 0.14f,
                        normY = 0.24f
                    )
                },
                onEditSelectedText = { note ->
                    pendingTextPlacement = PendingTextPlacement(
                        pageIndex = note.pageIndex,
                        normX = note.normX,
                        normY = note.normY,
                        editingNote = note
                    )
                }
            )
        }

        // Floating Adobe Acrobat-style horizontally scrollable bottom tools bar for PDFs
        AnimatedVisibility(
            visible = isPdfMode &&
                pdfController?.isValid == true &&
                !isPdfLocked &&
                !isLoading &&
                errorMessage == null &&
                !isPdfEditMode &&
                !showFindBar &&
                showChrome,
            enter = slideInVertically(
                animationSpec = tween(if (reducedMotion) 0 else 240, easing = FastOutSlowInEasing)
            ) { it } + fadeIn(
                animationSpec = tween(if (reducedMotion) 0 else 220, easing = FastOutSlowInEasing)
            ),
            exit = slideOutVertically(
                animationSpec = tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)
            ) { it } + fadeOut(
                animationSpec = tween(if (reducedMotion) 0 else 180, easing = FastOutSlowInEasing)
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PdfViewerBottomToolsBar(
                hazeState = readerHazeState,
                isDecryptedLockedPdf = unlockedTempFile != null,
                onEditPdf = {
                    scope.launch {
                        val check = PdfToolsEngine.checkPdfEditable(context, resolvedPdfUri)
                        check.onSuccess {
                            showFindBar = false
                            findQuery = ""
                            pdfSearchState = PdfSearchState.Idle
                            showChrome = true
                            isPdfEditMode = true
                        }.onFailure { err ->
                            pdfEditErrorMessage = (err as? PdfToolException)?.userMessage
                                ?: "This PDF cannot be edited right now."
                        }
                    }
                },
                onOpenPdfTool = { tool ->
                    showFindBar = false
                    findQuery = ""
                    pdfSearchState = PdfSearchState.Idle
                    activePdfTool = tool
                },
                onOpenAllTools = {
                    showAllPdfToolsSheet = true
                }
            )
        }

        // Right-edge smooth continuous fast scrollbar with frosted "3 / 12" bubble (fades after 1.6s) across all multi-page viewers
        val canShowFastScrollbar = !isLoading && errorMessage == null &&
            !isPdfLocked &&
            !isPdfEditMode &&
            totalPages > 1 &&
            parsedDocument !is ParsedDocument.UnsupportedLegacyDocument &&
            parsedDocument !is ParsedDocument.ImageDocument
        if (canShowFastScrollbar) {
            PdfFastScrollBar(
                listState = listState,
                currentPage = displayedPage,
                totalPages = totalPages,
                topInset = pdfTopReserve,
                bottomInset = pdfBottomReserve,
                hazeState = readerHazeState,
                isEnabled = isWebViewMode || zoomScale <= 1.05f,
                scrollActivityTrigger = if (isWebViewMode) pageBadgeTrigger else 0,
                externalScrollFraction = if (isWebViewMode) webScrollFraction else null,
                onJumpToFraction = if (isWebViewMode) {
                    { frac ->
                        webScrollFraction = frac
                        val nextPage = (1 + (frac * (totalPages - 1)).toInt()).coerceIn(1, totalPages)
                        trackedPage = nextPage
                        activeRichWebView?.let { wv ->
                            if (wv is TrackingWebView) {
                                wv.scrollToFraction(frac)
                            } else {
                                val contentH = (wv.contentHeight * wv.resources.displayMetrics.density).toInt()
                                val scrollable = (contentH - wv.height).coerceAtLeast(0)
                                wv.scrollTo(0, (scrollable * frac).toInt())
                            }
                        }
                    }
                } else null,
                onJumpToPage = if (isWebViewMode) jumpToPage else null,
                modifier = Modifier.align(Alignment.CenterEnd)
            )
        }

        if (showAllPdfToolsSheet) {
            PdfViewerToolsSheet(
                fileName = document.displayName,
                isDecryptedLockedPdf = unlockedTempFile != null,
                onSelectTool = { tool ->
                    showAllPdfToolsSheet = false
                    showFindBar = false
                    findQuery = ""
                    pdfSearchState = PdfSearchState.Idle
                    activePdfTool = tool
                },
                onDismiss = { showAllPdfToolsSheet = false }
            )
        }

        if (showFullNameDialog) {
            PdfFullNameDialog(
                fileName = document.displayName,
                onDismiss = { showFullNameDialog = false }
            )
        }

        if (showJumpSheet) {
            JumpToPageSheet(
                currentPage = displayedPage,
                totalPages = totalPages.coerceAtLeast(1),
                bookmarks = bookmarks,
                onJumpToPage = jumpToPage,
                onAddBookmarkClick = { bookmarkNoteTargetPage = displayedPage },
                onDeleteBookmark = onDeleteBookmark,
                onDismiss = { showJumpSheet = false },
                hazeState = readerHazeState
            )
        }

        if (showToolsSheet) {
            ReaderPreferencesSheet(
                paperMode = paperMode,
                fontScale = fontScale,
                lineSpacing = lineSpacing,
                keepScreenOn = keepScreenOn,
                showTypographyControls = parsedDocument is ParsedDocument.TextPagesDocument ||
                    parsedDocument is ParsedDocument.StreamingTextDocument,
                onPaperModeChange = onPaperModeChange,
                onFontScaleChange = onFontScaleChange,
                onLineSpacingChange = onLineSpacingChange,
                onKeepScreenOnChange = onKeepScreenOnChange,
                onPrint = {
                    val doc = parsedDocument
                    when (doc) {
                        is ParsedDocument.TextPagesDocument ->
                            DocumentPrintHelper.printTextContent(context, document.displayName, doc.pages)
                        is ParsedDocument.PdfFile -> {
                            val activeDoc = effectivePdfFileSpec ?: doc
                            val printableUri = activeDoc.localFilePath
                                ?.takeIf { it.isNotBlank() && File(it).exists() }
                                ?.let { Uri.fromFile(File(it)).toString() }
                                ?: activeDoc.uriString
                            DocumentPrintHelper.printPdfOrStream(context, printableUri, document.displayName)
                        }
                        else ->
                            DocumentPrintHelper.printPdfOrStream(context, document.uriString, document.displayName)
                    }
                },
                onOpenWithAnotherApp = onOpenWithAnotherApp,
                showExternalActions = true,
                onDismiss = { showToolsSheet = false },
                onShare = onShare,
                hazeState = readerHazeState
            )
        }

        bookmarkNoteTargetPage?.let { targetPage ->
            val existing = bookmarks.firstOrNull { it.pageNumber == targetPage }
            BookmarkNoteDialog(
                pageNumber = targetPage,
                initialNote = existing?.note.orEmpty(),
                onDismiss = { bookmarkNoteTargetPage = null },
                onSave = { note ->
                    onSaveBookmarkNote(targetPage, note)
                    bookmarkNoteTargetPage = null
                }
            )
        }

        pendingTextPlacement?.let { placement ->
            PdfTextEditorDialog(
                initialNote = placement.editingNote,
                session = pdfEditSession,
                pageIndex = placement.pageIndex,
                normX = placement.normX,
                normY = placement.normY,
                onDismiss = { pendingTextPlacement = null },
                onConfirm = { note ->
                    if (placement.editingNote != null) {
                        pdfEditSession.updateTextNote(note)
                    } else {
                        pdfEditSession.addAnnotation(note)
                        pdfEditSession.selectTool(PdfEditToolMode.PAN_SELECT)
                        pdfEditSession.selectedAnnotationId = note.id
                    }
                    pendingTextPlacement = null
                }
            )
        }

        if (isSavingPdfEdits) {
            PdfSavingEditsDialog(
                progress = savePdfProgress,
                statusLabel = savePdfStatus,
                onCancel = {
                    activeSaveJob?.cancel()
                    isSavingPdfEdits = false
                }
            )
        }

        savedPdfOutput?.let { output ->
            PdfEditsSavedDialog(
                output = output,
                onOpenEdited = {
                    savedPdfOutput = null
                    pdfEditSession.resetAll()
                    isPdfEditMode = false
                    onOpenEditedPdf(output)
                },
                onSaveCopyToDevice = {
                    saveEditedCopyLauncher.launch(output.file.name)
                },
                onShare = {
                    onShareEditedPdf(output.file)
                },
                onKeepEditing = {
                    savedPdfOutput = null
                }
            )
        }

        if (showDiscardEditsDialog) {
            PdfDiscardEditsDialog(
                onDiscard = {
                    showDiscardEditsDialog = false
                    pdfEditSession.resetAll()
                    isPdfEditMode = false
                },
                onKeepEditing = { showDiscardEditsDialog = false },
                onSaveAndExit = {
                    showDiscardEditsDialog = false
                    startSavePdfEdits(true)
                }
            )
        }

        pdfEditErrorMessage?.let { msg ->
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pdfEditErrorMessage = null },
                containerColor = colors.card,
                shape = RoundedCornerShape(24.dp),
                title = {
                    Text(
                        text = "Cannot edit PDF",
                        style = JupitorxTextStyles.SectionTitle,
                        color = colors.textPrimary
                    )
                },
                text = {
                    Text(
                        text = msg,
                        style = JupitorxTextStyles.FileDetail,
                        color = colors.textSecondary
                    )
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { pdfEditErrorMessage = null }) {
                        Text(
                            text = "OK",
                            fontFamily = ManropeFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = colors.accent
                        )
                    }
                }
            )
        }

        activePdfTool?.let { selectedTool ->
            val toolTargetDoc = remember(selectedTool, document, resolvedPdfUri, unlockedTempFile) {
                if (selectedTool == PdfToolType.UNLOCK && unlockedTempFile != null) {
                    document
                } else {
                    document.copy(uriString = resolvedPdfUri.toString())
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                PdfToolsScreen(
                    availablePdfs = listOf(toolTargetDoc),
                    initialTool = selectedTool,
                    preselectedPdfIds = listOf(toolTargetDoc.id),
                    initialSignPageIndex = (displayedPage - 1).coerceAtLeast(0),
                    isRootTab = false,
                    onOpenGeneratedPdf = { output ->
                        activePdfTool = null
                        onOpenEditedPdf(output)
                    },
                    onRegisterGeneratedPdf = onRegisterEditedPdf,
                    onShareFile = { output -> onShareEditedPdf(output.file) },
                    onOpenExistingPdf = { activePdfTool = null },
                    onBack = { activePdfTool = null }
                )
            }
        }
    }
}

@Composable
private fun DrivePdfPageItem(
    controller: PdfPageController,
    listState: LazyListState,
    pageIndex: Int,
    totalPages: Int,
    baseWidthPx: Int,
    settledZoom: Float,
    panOffset: Offset,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    effectiveModeKey: String,
    pageBackground: Color,
    showShimmer: Boolean = true,
    onFirstPageRendered: () -> Unit = {},
    overlayContent: (@Composable () -> Unit)? = null
) {
    val reducedMotion = LocalReducedMotion.current
    // Seed immediately from cached sharp bitmap or low-res preview (zero white flash)
    var bitmap by remember(controller, pageIndex) {
        mutableStateOf(
            controller.getCachedBestForPage(pageIndex, baseWidthPx)
                ?: controller.getCachedPreview(pageIndex)
        )
    }
    var zoomTile by remember(controller, pageIndex) { mutableStateOf<PdfZoomTile?>(null) }

    // Two-stage render: fast low-res preview first (when cold), then sharp full-width base page.
    // Launching in LaunchedEffect guarantees off-screen pages scrolled away cancel immediately.
    LaunchedEffect(controller, pageIndex, baseWidthPx) {
        if (bitmap == null) {
            val preview = controller.getOrRenderPreview(pageIndex)
            if (preview != null && bitmap == null) {
                bitmap = preview
                onFirstPageRendered()
            }
        }
        val sharp = controller.getOrRenderPage(pageIndex, baseWidthPx)
        if (sharp != null) {
            bitmap = sharp
            onFirstPageRendered()
        }
    }

    // When zoomed (> 1.15x), compute ONLY the visible cropped region in unscaled page space
    // and render it with PdfRenderer.Page.render(..., destClip, Matrix, RENDER_MODE_FOR_DISPLAY).
    LaunchedEffect(controller, pageIndex, settledZoom, panOffset, baseWidthPx, viewportWidthPx, viewportHeightPx) {
        if (settledZoom <= 1.15f) {
            zoomTile = null
            return@LaunchedEffect
        }
        val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == pageIndex }
        if (itemInfo == null || itemInfo.size <= 0) {
            zoomTile = null
            return@LaunchedEffect
        }
        val w = viewportWidthPx.coerceAtLeast(1f)
        val h = viewportHeightPx.coerceAtLeast(1f)
        val unscaledLeft = w * 0.5f + (-w * 0.5f - panOffset.x) / settledZoom
        val unscaledRight = w * 0.5f + (w * 0.5f - panOffset.x) / settledZoom
        val unscaledTop = h * 0.5f + (-h * 0.5f - panOffset.y) / settledZoom
        val unscaledBottom = h * 0.5f + (h * 0.5f - panOffset.y) / settledZoom

        val itemTop = itemInfo.offset.toFloat()
        val itemHeight = itemInfo.size.toFloat()

        // Skip if page does not overlap visible viewport
        if (unscaledBottom <= itemTop || unscaledTop >= itemTop + itemHeight) {
            zoomTile = null
            return@LaunchedEffect
        }

        // Pad visible rect slightly (~6%) so minor drags stay crisp without re-rendering
        val rawLeft = (unscaledLeft / w - 0.06f).coerceIn(0f, 0.90f)
        val rawRight = (unscaledRight / w + 0.06f).coerceIn((rawLeft + 0.08f).coerceAtMost(1f), 1f)
        val rawTop = ((unscaledTop - itemTop) / itemHeight - 0.06f).coerceIn(0f, 0.90f)
        val rawBottom = ((unscaledBottom - itemTop) / itemHeight + 0.06f).coerceIn((rawTop + 0.08f).coerceAtMost(1f), 1f)

        val region = PdfZoomCropRegion(rawLeft, rawTop, rawRight, rawBottom)
        val desiredFullWidth = (baseWidthPx * settledZoom).toInt().coerceIn(baseWidthPx, 4800)
        val maxTileWidth = if (controller.budget.isLowRam) 1440 else 2200
        val renderedTile = controller.getOrRenderZoomRegion(
            index = pageIndex,
            region = region,
            fullPageWidthPx = desiredFullWidth,
            maxRenderWidthPx = maxTileWidth
        )
        zoomTile = renderedTile?.let { PdfZoomTile(region, it) }
    }

    val pageAspectRatio = controller.cachedAspectRatio(pageIndex)

    val renderedAlpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = Motion.fastSpring(reducedMotion),
        label = "pdf_page_fade_$pageIndex"
    )

    val paperColorFilter = remember(effectiveModeKey) {
        when (effectiveModeKey) {
            "sepia" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.86f, 0f, 0f, 0f, 26f,
                        0f, 0.84f, 0f, 0f, 24f,
                        0f, 0f, 0.79f, 0f, 20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            "dark" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.82f, 0f, 0f, 0f, 229f,
                        0f, -0.82f, 0f, 0f, 235f,
                        0f, 0f, -0.80f, 0f, 250f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            "oled" -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.84f, 0f, 0f, 0f, 226f,
                        0f, -0.84f, 0f, 0f, 232f,
                        0f, 0f, -0.84f, 0f, 245f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
            else -> null // Light / default white_auto keeps crisp true white paper
        }
    }

    // 100% screen width, exact native aspect ratio (portrait & landscape), no corners/border/shadow/padding
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(pageAspectRatio)
            .background(pageBackground),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap == null) {
            if (showShimmer) {
                PdfPageShimmerPlaceholder(aspectRatio = pageAspectRatio)
            }
        } else {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1} of $totalPages",
                contentScale = ContentScale.FillWidth,
                colorFilter = paperColorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = renderedAlpha }
            )
            zoomTile?.let { tile ->
                val visW = (tile.region.rightNorm - tile.region.leftNorm).coerceIn(0.05f, 1f)
                val visH = (tile.region.bottomNorm - tile.region.topNorm).coerceIn(0.05f, 1f)
                Image(
                    bitmap = tile.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    colorFilter = paperColorFilter,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = maxWidth * tile.region.leftNorm, y = maxHeight * tile.region.topNorm)
                        .size(width = maxWidth * visW, height = maxHeight * visH)
                )
            }
        }
        if (overlayContent != null) {
            overlayContent()
        }
    }
}

/**
 * Security-hardened offline WebView for HTML converted from DOCX, PPTX, ODT, ODP, RTF, and SVG.
 *
 * - JavaScript completely disabled
 * - File access, content access, and all network loads blocked
 * - Inline data:image base64 URIs work offline
 * - Pinch zoom enabled, zoom buttons hidden
 * - Overrides onRenderProcessGone: returns true, removes and destroys the dead WebView, triggers Retry UI
 */
private class TrackingWebView(context: Context) : WebView(context) {
    fun scrollProgressFraction(): Float {
        val range = computeVerticalScrollRange()
        val extent = computeVerticalScrollExtent()
        val maxScroll = (range - extent).coerceAtLeast(0)
        if (maxScroll <= 0) return 0f
        return (scrollY.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
    }

    fun scrollToFraction(fraction: Float) {
        val range = computeVerticalScrollRange()
        val extent = computeVerticalScrollExtent()
        val maxScroll = (range - extent).coerceAtLeast(0)
        scrollTo(0, (maxScroll * fraction.coerceIn(0f, 1f)).toInt())
    }
}

@SuppressLint("ClickableViewAccessibility")
@Composable
private fun OfflineRichDocumentWebView(
    html: String,
    totalPages: Int,
    initialPage: Int,
    backgroundColor: Int,
    onWebViewReady: (WebView) -> Unit,
    onPageChanged: (Int) -> Unit,
    onTapToggleChrome: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit = {},
    onScrollFractionChanged: (Float) -> Unit = {},
    onRenderProcessGone: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<TrackingWebView?>(null) }
    var lastLoadedHtml by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                (parent as? ViewGroup)?.removeView(this)
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reader_rich_webview"),
        factory = { ctx ->
            TrackingWebView(ctx).apply {
                setBackgroundColor(backgroundColor)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    blockNetworkLoads = true
                    blockNetworkImage = false // Allow inline base64 data:image URIs offline
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    textZoom = 100
                    layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        val scheme = request.url?.scheme?.lowercase()
                        if (scheme == "data") {
                            return null
                        }
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            403,
                            "Blocked",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest
                    ): Boolean = true

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail
                    ): Boolean {
                        runCatching {
                            view.stopLoading()
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        onRenderProcessGone()
                        return true
                    }
                }

                // Track vertical scroll for page badge & auto-hide toolbar on scroll down
                var scrollAnchorY = 0
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    val fraction = scrollProgressFraction()
                    onScrollFractionChanged(fraction)
                    if (totalPages > 1) {
                        val page = (1 + (fraction * (totalPages - 1) + 0.5f).toInt()).coerceIn(1, totalPages)
                        onPageChanged(page)
                    } else {
                        onPageChanged(1)
                    }
                    if (scrollY <= 16) {
                        scrollAnchorY = scrollY
                        onScrollDirectionChanged(false)
                    } else if (scrollY - scrollAnchorY > 28) {
                        scrollAnchorY = scrollY
                        onScrollDirectionChanged(true)
                    } else if (scrollAnchorY - scrollY > 24) {
                        scrollAnchorY = scrollY
                        onScrollDirectionChanged(false)
                    }
                }

                val tapDetector = android.view.GestureDetector(
                    ctx,
                    object : android.view.GestureDetector.SimpleOnGestureListener() {
                        override fun onSingleTapConfirmed(e: android.view.MotionEvent): Boolean {
                            onTapToggleChrome()
                            return false
                        }
                    }
                )
                setOnTouchListener { _, event ->
                    tapDetector.onTouchEvent(event)
                    false
                }

                webViewRef = this
                onWebViewReady(this)
                loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                lastLoadedHtml = html

                if (initialPage > 1 && totalPages > 1) {
                    postDelayed({
                        val frac = ((initialPage - 1).toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f)
                        scrollToFraction(frac)
                    }, 350L)
                }
            }
        },
        update = { wv ->
            wv.setBackgroundColor(backgroundColor)
            if (lastLoadedHtml != html) {
                wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                lastLoadedHtml = html
            }
        }
    )
}

/**
 * Clean Liquid-Glass inline password prompt shown inside the PDF viewer when opening a locked PDF.
 */
@Composable
private fun PdfPasswordPromptCard(
    fileName: String,
    isUnlocking: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onOpenExternally: () -> Unit,
    onBack: () -> Unit
) {
    val colors = JupitorxTheme.colors
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = JupitorxRadius.CardShape,
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reader_pdf_password_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "Password-protected PDF",
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 19.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Enter the password for $fileName to view it securely in Jupitorx.",
                    style = JupitorxTextStyles.FileDetail.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        if (errorMessage != null) onClearError()
                    },
                    label = { Text("Password", style = JupitorxTextStyles.FileDetail) },
                    singleLine = true,
                    enabled = !isUnlocking,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        {
                            Text(
                                text = msg,
                                color = Color(0xFFDC2626),
                                style = JupitorxTextStyles.ShortcutLabel,
                                modifier = Modifier.testTag("reader_pdf_password_error")
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.isNotEmpty() && !isUnlocking) {
                                onSubmitPassword(password)
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.semantics {
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            }
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = colors.textSecondary
                            )
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.cardBorder,
                        focusedContainerColor = colors.card,
                        unfocusedContainerColor = colors.card,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_pdf_password_input")
                )

                JupitorxPrimaryButton(
                    text = if (isUnlocking) "Unlocking…" else "Unlock & open",
                    enabled = password.isNotEmpty() && !isUnlocking,
                    onClick = { onSubmitPassword(password) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_pdf_unlock_button")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JupitorxSecondaryButton(
                        text = "Back",
                        onClick = onBack,
                        modifier = Modifier.weight(1f)
                    )
                    JupitorxSecondaryButton(
                        text = "Open outside",
                        icon = Icons.Outlined.OpenInNew,
                        onClick = onOpenExternally,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * Clear error / unsupported-format screen with Retry and "Open with another app".
 */
@Composable
private fun ReaderErrorCard(
    title: String,
    message: String,
    primaryActionLabel: String,
    showPrimaryAction: Boolean,
    onPrimaryAction: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = JupitorxRadius.CardShape,
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) JupitorxSpacing.CardElevationDark else JupitorxSpacing.CardElevationLight,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reader_error_card")
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(colors.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = title,
                    style = JupitorxTextStyles.SectionTitle.copy(fontSize = 18.sp),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = message,
                    style = JupitorxTextStyles.FileDetail.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (onRetry != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    JupitorxSecondaryButton(
                        text = "Retry",
                        icon = Icons.Outlined.Refresh,
                        onClick = onRetry,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reader_retry_button")
                    )
                }
                if (showPrimaryAction) {
                    if (onRetry == null) Spacer(modifier = Modifier.height(6.dp))
                    JupitorxPrimaryButton(
                        text = primaryActionLabel,
                        icon = Icons.Outlined.OpenInNew,
                        onClick = onPrimaryAction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_with_another_app_button")
                    )
                }
            }
        }
    }
}


