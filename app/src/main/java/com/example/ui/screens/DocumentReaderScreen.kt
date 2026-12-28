package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.size
import coil.compose.AsyncImage
import com.example.data.local.BookmarkEntity
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.data.model.ReaderPaperMode
import com.example.data.model.SkyPeriod
import com.example.data.reader.ParsedDocument
import com.example.data.reader.UniversalDocumentEngine
import com.example.data.repository.SampleDocumentContent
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
import com.example.ui.components.SampleBadge
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Thread-safe PDF rendering helper backed by Android's PdfRenderer + LRU Bitmap cache.
 * Supports both direct seekable SAF URIs and cached local temp files (fixes blank/failed PDFs
 * from Gmail, WhatsApp, and cloud providers). Pre-measures exact page aspect ratios so
 * LazyColumn scrolling never jumps, clips, or overlaps while pages load.
 */
private class PdfPageController private constructor(
    private val tempFile: File?,
    private val pfd: ParcelFileDescriptor?,
    private val renderer: PdfRenderer?
) : AutoCloseable {
    private val mutex = Mutex()

    val pageCount: Int = renderer?.pageCount ?: 0
    val isValid: Boolean = renderer != null && pageCount > 0

    // Cache up to ~40MB of crisp rendered page bitmaps for smooth scrolling
    private val cache = object : LruCache<Int, Bitmap>(40 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount / 1024
    }

    private val aspectRatioCache = mutableMapOf<Int, Float>()

    fun cachedAspectRatio(index: Int): Float = aspectRatioCache[index] ?: 0.7727f // standard US Letter fallback

    suspend fun preloadPageRatios(maxSample: Int = 40) {
        val r = renderer ?: return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val count = pageCount.coerceAtMost(maxSample)
                for (i in 0 until count) {
                    if (!aspectRatioCache.containsKey(i)) {
                        runCatching {
                            r.openPage(i).use { p ->
                                if (p.width > 0 && p.height > 0) {
                                    aspectRatioCache[i] = (p.width.toFloat() / p.height.toFloat()).coerceIn(0.35f, 3.0f)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun getOrRenderPage(index: Int, targetWidthPx: Int): Bitmap? {
        cache.get(index)?.let { return it }
        val r = renderer ?: return null
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                cache.get(index)?.let { return@withLock it }
                renderLocked(r, index, targetWidthPx)
            }
        }
    }

    /** Pre-renders adjacent pages (+/- radius) off the main thread so flinging feels instant. */
    suspend fun prefetchNearbyPages(centerIndex: Int, targetWidthPx: Int, radius: Int = 2) {
        val r = renderer ?: return
        if (pageCount <= 0) return
        val start = (centerIndex - radius).coerceAtLeast(0)
        val end = (centerIndex + radius).coerceAtMost(pageCount - 1)
        withContext(Dispatchers.IO) {
            for (i in start..end) {
                if (i == centerIndex || cache.get(i) != null) continue
                mutex.withLock {
                    if (cache.get(i) == null) {
                        renderLocked(r, i, targetWidthPx)
                    }
                }
            }
        }
    }

    private fun renderLocked(r: PdfRenderer, index: Int, targetWidthPx: Int): Bitmap? = runCatching {
        r.openPage(index).use { page ->
            val wRatio = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
            aspectRatioCache[index] = wRatio.coerceIn(0.35f, 3.0f)
            val w = targetWidthPx.coerceIn(720, 1800)
            val h = (w / wRatio).toInt().coerceIn(200, 4200)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            cache.put(index, bmp)
            bmp
        }
    }.getOrNull()

    override fun close() {
        runCatching { cache.evictAll() }
        runCatching { renderer?.close() }
        runCatching { pfd?.close() }
        runCatching { if (tempFile?.exists() == true) tempFile.delete() }
    }

    companion object {
        /** Opens the ParcelFileDescriptor and PdfRenderer strictly on Dispatchers.IO. */
        suspend fun open(context: Context, pdfFile: ParsedDocument.PdfFile): PdfPageController =
            withContext(Dispatchers.IO) {
                val tempFile: File? = if (pdfFile.isTempFile && !pdfFile.localFilePath.isNullOrBlank()) {
                    File(pdfFile.localFilePath)
                } else {
                    null
                }
                val pfd: ParcelFileDescriptor? = runCatching {
                    if (tempFile != null && tempFile.exists()) {
                        ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    } else {
                        context.contentResolver.openFileDescriptor(Uri.parse(pdfFile.uriString), "r")
                    }
                }.getOrNull()
                val renderer: PdfRenderer? = pfd?.let {
                    runCatching { PdfRenderer(it) }.getOrNull()
                }
                PdfPageController(tempFile, pfd, renderer)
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
    onDeleteBookmark: (Long) -> Unit = {}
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
    var webMatchActive by remember(document.id) { mutableIntStateOf(0) }
    var webMatchTotal by remember(document.id) { mutableIntStateOf(0) }
    var textMatchActiveIdx by remember(document.id) { mutableIntStateOf(0) }
    var showJumpSheet by remember(document.id) { mutableStateOf(false) }
    var showToolsSheet by remember(document.id) { mutableStateOf(false) }
    var bookmarkNoteTargetPage by remember(document.id) { mutableStateOf<Int?>(null) }

    var activeAssetWebView by remember(document.id) { mutableStateOf<WebView?>(null) }
    var activeRichWebView by remember(document.id) { mutableStateOf<WebView?>(null) }

    var isLoading by remember(document.id) { mutableStateOf(true) }
    var isWebAssetReady by remember(document.id) { mutableStateOf(false) }
    var parsedDocument by remember(document.id) { mutableStateOf<ParsedDocument?>(null) }
    var totalPages by remember(document.id) { mutableIntStateOf(document.totalPages.coerceAtLeast(1)) }
    var trackedPage by remember(document.id) { mutableIntStateOf(document.lastPage.coerceAtLeast(1)) }
    var errorMessage by remember(document.id) { mutableStateOf<String?>(null) }
    var isPermissionError by remember(document.id) { mutableStateOf(false) }
    var reloadKey by remember(document.id) { mutableIntStateOf(0) }
    var fallbackTriggered by remember(document.id) { mutableStateOf(false) }
    var isFallbackLoading by remember(document.id) { mutableStateOf(false) }
    var showFallbackBanner by remember(document.id) { mutableStateOf(true) }

    // Effective reader paper palette (never forces a full document reload when changed)
    val effectiveModeKey = remember(paperMode, colors.isDark) {
        when (paperMode) {
            ReaderPaperMode.MATCH_APP -> if (colors.isDark) "dark" else "light"
            ReaderPaperMode.LIGHT -> "light"
            ReaderPaperMode.SEPIA -> "sepia"
            ReaderPaperMode.DARK -> "dark"
            ReaderPaperMode.OLED -> "oled"
        }
    }
    val readerOuterBg = remember(effectiveModeKey) {
        when (effectiveModeKey) {
            "sepia" -> SepiaOuterBackground
            "oled" -> OledBackground
            "dark" -> Color(0xFF0A0F22)
            else -> Color(0xFFE9EEF7)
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
                bookmarkNoteTargetPage != null -> bookmarkNoteTargetPage = null
                showJumpSheet -> showJumpSheet = false
                showToolsSheet -> showToolsSheet = false
                showFindBar -> {
                    showFindBar = false
                    findQuery = ""
                    activeAssetWebView?.clearMatches()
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
    var panOffset by remember(document.id) { mutableStateOf(Offset.Zero) }
    val animatedZoom by animateFloatAsState(
        targetValue = zoomScale,
        animationSpec = Motion.uiSpring(reducedMotion),
        label = "reader_zoom"
    )

    // Load document ONLY when document ID, URI, or explicit retry changes (NOT on theme/paper toggle)
    LaunchedEffect(document.id, document.uriString, reloadKey) {
        isLoading = true
        isWebAssetReady = false
        errorMessage = null
        isPermissionError = false
        fallbackTriggered = false
        isFallbackLoading = false
        showFallbackBanner = true
        zoomScale = 1f
        panOffset = Offset.Zero

        if (document.isSample) {
            if (document.documentType == DocumentType.IMAGE) {
                parsedDocument = ParsedDocument.TextPagesDocument(
                    SampleDocumentContent.getSamplePages(document.uriString)
                )
                totalPages = 1
            } else {
                val pages = SampleDocumentContent.getSamplePages(document.uriString)
                parsedDocument = ParsedDocument.TextPagesDocument(pages)
                totalPages = pages.size.coerceAtLeast(1)
            }
            isLoading = false
        } else {
            val result = UniversalDocumentEngine.loadDocument(
                context = context,
                uriString = document.uriString,
                displayName = document.displayName,
                mimeType = document.mimeType,
                isDark = effectiveModeKey == "dark" || effectiveModeKey == "oled"
            )
            result.onSuccess { doc ->
                parsedDocument = doc
                when (doc) {
                    is ParsedDocument.TextPagesDocument -> totalPages = doc.pages.size.coerceAtLeast(1)
                    is ParsedDocument.RichHtmlDocument -> totalPages = doc.totalPages.coerceAtLeast(1)
                    is ParsedDocument.AssetWebViewDocument -> Unit // preserve saved totalPages until JS reports onReady
                    is ParsedDocument.UnsupportedLegacyDocument -> totalPages = 1
                    is ParsedDocument.ImageDocument -> totalPages = 1
                    is ParsedDocument.PdfFile -> Unit // populated by PdfPageController below
                }
            }.onFailure { err ->
                val rawMsg = err.message.orEmpty()
                val permissionDenied = err is SecurityException ||
                    err.cause is SecurityException ||
                    rawMsg.contains("Permission Denial", ignoreCase = true) ||
                    rawMsg.contains("grantUriPermission", ignoreCase = true) ||
                    rawMsg.contains("requires the provider be exported", ignoreCase = true) ||
                    rawMsg.contains("permission expired", ignoreCase = true)
                isPermissionError = permissionDenied
                errorMessage = if (permissionDenied) {
                    "Android revoked temporary access to this file from its original app (such as WhatsApp). Choose the file again to save a private offline copy in Jupitorx."
                } else {
                    rawMsg.takeIf { it.isNotBlank() }
                        ?: "Could not open this document. It may be corrupted, password-protected, or moved."
                }
            }
            isLoading = false
        }
    }

    val triggerOfficeFallback: (ParsedDocument.AssetWebViewDocument, String) -> Unit = { assetDoc, reason ->
        if (!fallbackTriggered && !isFallbackLoading) {
            fallbackTriggered = true
            isFallbackLoading = true
            scope.launch {
                val fallbackResult = UniversalDocumentEngine.loadNativeFallback(
                    context = context,
                    uriString = document.uriString,
                    stagedFilePath = assetDoc.docFilePath,
                    displayName = document.displayName,
                    format = assetDoc.format,
                    isDark = effectiveModeKey == "dark" || effectiveModeKey == "oled"
                )
                fallbackResult.onSuccess { richDoc ->
                    parsedDocument = richDoc
                    totalPages = richDoc.totalPages.coerceAtLeast(1)
                    trackedPage = document.lastPage.coerceIn(1, totalPages)
                    isWebAssetReady = true
                    errorMessage = null
                }.onFailure {
                    isWebAssetReady = true
                    errorMessage = reason.ifBlank {
                        "Could not render this ${assetDoc.format.name} file. It may be encrypted or damaged."
                    }
                }
                isFallbackLoading = false
            }
        }
    }

    // Watchdog: if the offline JS WebView hangs (e.g., slow/corrupt file), auto-fallback to pure-Kotlin parser
    val currentAssetDoc = parsedDocument as? ParsedDocument.AssetWebViewDocument
    LaunchedEffect(currentAssetDoc?.docFilePath, isWebAssetReady, fallbackTriggered) {
        if (currentAssetDoc != null && !isWebAssetReady && !fallbackTriggered && errorMessage == null) {
            delay(12_000L)
            if (!isWebAssetReady && !fallbackTriggered && errorMessage == null) {
                triggerOfficeFallback(
                    currentAssetDoc,
                    "This ${currentAssetDoc.format.name} file took too long to render."
                )
            }
        }
    }

    // Push reader theme changes LIVE to active offline JS WebView without reloading the document
    LaunchedEffect(activeAssetWebView, isWebAssetReady, effectiveModeKey) {
        if (isWebAssetReady) {
            activeAssetWebView?.evaluateJavascript("window.setReaderTheme && window.setReaderTheme('$effectiveModeKey')", null)
        }
    }

    // Lifecycle-scoped PDF controller opened asynchronously off the main thread
    val pdfFileSpec = parsedDocument as? ParsedDocument.PdfFile
    var pdfController by remember(pdfFileSpec?.uriString, pdfFileSpec?.localFilePath) {
        mutableStateOf<PdfPageController?>(null)
    }
    LaunchedEffect(pdfFileSpec?.uriString, pdfFileSpec?.localFilePath) {
        if (pdfFileSpec != null) {
            val opened = PdfPageController.open(context, pdfFileSpec)
            pdfController = opened
            if (opened.isValid) {
                totalPages = opened.pageCount
                opened.preloadPageRatios()
                val resumeIdx = (document.lastPage - 1).coerceIn(0, (opened.pageCount - 1).coerceAtLeast(0))
                if (resumeIdx > 0) {
                    runCatching { listState.scrollToItem(resumeIdx) }
                }
            } else {
                errorMessage = "Could not render this PDF. It may be password-protected or damaged."
            }
        }
    }
    DisposableEffect(pdfController) {
        val current = pdfController
        onDispose { current?.close() }
    }

    // Resume saved page for multi-page text/sample docs
    LaunchedEffect(parsedDocument, isLoading) {
        if (!isLoading && parsedDocument is ParsedDocument.TextPagesDocument) {
            val pages = (parsedDocument as ParsedDocument.TextPagesDocument).pages
            val resumeIdx = (document.lastPage - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            if (resumeIdx > 0) {
                runCatching { listState.scrollToItem(resumeIdx) }
            }
        }
    }

    // Live visible page calculation for LazyColumn-backed viewers (PDF & Text/Sample)
    val isWebViewMode = parsedDocument is ParsedDocument.RichHtmlDocument ||
        parsedDocument is ParsedDocument.AssetWebViewDocument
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

    // Text search matches for TextPagesDocument (samples, TXT, Markdown)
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
    LaunchedEffect(findQuery, showFindBar, activeAssetWebView, activeRichWebView) {
        if (!showFindBar) {
            webMatchActive = 0
            webMatchTotal = 0
            activeAssetWebView?.clearMatches()
            activeRichWebView?.clearMatches()
            return@LaunchedEffect
        }
        val targetWv = activeAssetWebView ?: activeRichWebView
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
            parsedDocument is ParsedDocument.AssetWebViewDocument -> {
                trackedPage = safePage
                activeAssetWebView?.evaluateJavascript("window.jumpToPage && window.jumpToPage($safePage)", null)
            }
            parsedDocument is ParsedDocument.RichHtmlDocument -> {
                trackedPage = safePage
                activeRichWebView?.let { wv ->
                    val contentH = (wv.contentHeight * wv.scale).toInt()
                    val scrollable = (contentH - wv.height).coerceAtLeast(0)
                    val frac = if (totalPages > 1) ((safePage - 1).toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f) else 0f
                    wv.scrollTo(0, (scrollable * frac).toInt())
                }
            }
            else -> {
                scope.launch {
                    runCatching { listState.animateScrollToItem(safePage - 1) }
                }
            }
        }
    }

    // Debounced auto-persist reading progress back to Room (never updates lastOpenedAt, never overwrites totalPages prematurely)
    LaunchedEffect(displayedPage, totalPages, isLoading, isWebAssetReady, parsedDocument, errorMessage) {
        val assetPending = parsedDocument is ParsedDocument.AssetWebViewDocument && !isWebAssetReady
        if (!isLoading && !assetPending && errorMessage == null && totalPages >= 1) {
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
        val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(360f)
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(480f)
        // Render PDF pages slightly above screen width for sharp text after automatic page fit
        val optimalPdfRenderWidthPx = (viewportWidthPx * 1.35f).toInt().coerceIn(960, 1800)

        // Smart non-interfering pinch-to-zoom & pan modifier ONLY for non-WebView surfaces.
        // At 1.0x zoom, single-finger drags pass 100% untouched to LazyColumn so vertical scrolling
        // never stutters, clips, or triggers unexpected zoom changes.
        val composeZoomModifier = if (isWebViewMode) {
            Modifier
        } else {
            Modifier
                .pointerInput(document.id) {
                    detectTapGestures(
                        onTap = { showChrome = !showChrome },
                        onDoubleTap = {
                            if (zoomScale > 1.05f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                zoomScale = 2.0f
                                panOffset = Offset.Zero
                            }
                        }
                    )
                }
                .pointerInput(document.id, viewportWidthPx, viewportHeightPx) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2) {
                                // Multi-touch pinch zoom
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val nextZoom = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                                    val maxPanX = (viewportWidthPx * (nextZoom - 1f)) * 0.5f
                                    val maxPanY = if (parsedDocument is ParsedDocument.ImageDocument) {
                                        (viewportHeightPx * (nextZoom - 1f)) * 0.5f
                                    } else {
                                        // Keep vertical pan modest so LazyColumn remains the primary vertical scroller
                                        (viewportHeightPx * (nextZoom - 1f)) * 0.35f
                                    }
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
                            } else if (pointerCount == 1 && zoomScale > 1.03f) {
                                // When zoomed in, allow horizontal panning without hijacking vertical page scroll
                                val panChange = event.calculatePan()
                                if (abs(panChange.x) > abs(panChange.y) * 1.15f) {
                                    val maxPanX = (viewportWidthPx * (zoomScale - 1f)) * 0.5f
                                    panOffset = Offset(
                                        x = (panOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                        y = panOffset.y
                                    )
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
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

        // Main document viewport (no full-screen live blur capture pass)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .then(composeZoomModifier)
        ) {
            when {
                isLoading || (pdfFileSpec != null && pdfController == null && errorMessage == null) -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(top = 74.dp, start = 14.dp, end = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PdfPageShimmerPlaceholder(aspectRatio = 0.78f)
                        PdfPageShimmerPlaceholder(aspectRatio = 0.78f)
                    }
                }

                errorMessage != null -> {
                    ReaderErrorCard(
                        title = if (isPermissionError) "Access to this file expired" else "Couldn't open this file",
                        message = errorMessage.orEmpty(),
                        primaryActionLabel = if (isPermissionError && !document.isSample) "Choose file again" else "Open with another app",
                        showPrimaryAction = !document.isSample,
                        onPrimaryAction = if (isPermissionError) onChooseFileAgain else onOpenWithAnotherApp,
                        showRetryAction = !document.isSample && !isPermissionError,
                        onRetry = { reloadKey++ }
                    )
                }

                parsedDocument is ParsedDocument.UnsupportedLegacyDocument -> {
                    val legacy = parsedDocument as ParsedDocument.UnsupportedLegacyDocument
                    ReaderErrorCard(
                        title = "Old .${legacy.format.name} format not supported",
                        message = legacy.reason,
                        primaryActionLabel = "Open with another app",
                        showPrimaryAction = !document.isSample,
                        onPrimaryAction = onOpenWithAnotherApp
                    )
                }

                parsedDocument is ParsedDocument.AssetWebViewDocument -> {
                    val assetDoc = parsedDocument as ParsedDocument.AssetWebViewDocument
                    Box(modifier = Modifier.fillMaxSize()) {
                        OfflineAssetDocumentWebView(
                            doc = assetDoc,
                            initialThemeKey = effectiveModeKey,
                            backgroundColor = readerOuterBg.toArgb(),
                            onWebViewReady = { wv -> activeAssetWebView = wv },
                            onReady = { count ->
                                val safeCount = count.coerceAtLeast(1)
                                totalPages = safeCount
                                isWebAssetReady = true
                                val resumePage = document.lastPage.coerceIn(1, safeCount)
                                trackedPage = resumePage
                                if (resumePage > 1) {
                                    activeAssetWebView?.evaluateJavascript(
                                        "window.jumpToPage && window.jumpToPage($resumePage)",
                                        null
                                    )
                                }
                                activeAssetWebView?.evaluateJavascript(
                                    "window.setReaderTheme && window.setReaderTheme('$effectiveModeKey')",
                                    null
                                )
                            },
                            onPageChanged = { page -> trackedPage = page },
                            onError = { msg ->
                                triggerOfficeFallback(assetDoc, msg)
                            },
                            onTapToggleChrome = { showChrome = !showChrome }
                        )
                        if (!isWebAssetReady) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(readerOuterBg)
                                    .statusBarsPadding()
                                    .padding(top = 74.dp, start = 14.dp, end = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.card.copy(alpha = 0.85f))
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isFallbackLoading) {
                                            "Switching to fast offline preview…"
                                        } else {
                                            "Opening ${assetDoc.format.name}…"
                                        },
                                        style = JupitorxTextStyles.FileDetail.copy(fontSize = 12.5.sp),
                                        color = readerTextSecondary
                                    )
                                }
                                val shimmerRatio = if (assetDoc.format == com.example.data.reader.DocumentFormat.PPTX) 1.6f else 0.78f
                                PdfPageShimmerPlaceholder(aspectRatio = shimmerRatio)
                                PdfPageShimmerPlaceholder(aspectRatio = shimmerRatio)
                            }
                        }
                    }
                }

                parsedDocument is ParsedDocument.RichHtmlDocument -> {
                    val richDoc = parsedDocument as ParsedDocument.RichHtmlDocument
                    Box(modifier = Modifier.fillMaxSize()) {
                        OfflineRichDocumentWebView(
                            html = richDoc.html,
                            totalPages = richDoc.totalPages,
                            initialPage = document.lastPage,
                            backgroundColor = readerOuterBg.toArgb(),
                            paperModeKey = effectiveModeKey,
                            onWebViewReady = { wv -> activeRichWebView = wv },
                            onPageChanged = { page -> trackedPage = page },
                            onTapToggleChrome = { showChrome = !showChrome }
                        )
                        if (richDoc.isFallbackPreview && showFallbackBanner && showChrome) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.card.copy(alpha = 0.94f),
                                border = BorderStroke(1.dp, colors.cardBorder),
                                shadowElevation = if (colors.isDark) 0.dp else 3.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clickable { showFallbackBanner = false }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Info,
                                        contentDescription = null,
                                        tint = colors.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Opened in fast offline preview",
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!document.isSample) {
                                        Text(
                                            text = "External app",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = colors.accent,
                                            modifier = Modifier.clickable { onOpenWithAnotherApp() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                parsedDocument is ParsedDocument.ImageDocument -> {
                    val imgDoc = parsedDocument as ParsedDocument.ImageDocument
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .padding(horizontal = 8.dp, vertical = 88.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = Uri.parse(imgDoc.uriString),
                            contentDescription = document.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }

                document.isSample && document.documentType == DocumentType.IMAGE -> {
                    val sky = remember { SkyPeriod.current() }
                    val pages = (parsedDocument as? ParsedDocument.TextPagesDocument)?.pages.orEmpty()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                            .verticalScroll(rememberScrollState())
                            .padding(top = 100.dp, bottom = 100.dp, start = 16.dp, end = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Brush.verticalGradient(listOf(sky.topColor, sky.bottomColor))),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                text = "Sample image preview",
                                style = JupitorxTextStyles.Tagline,
                                color = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                        Text(
                            text = pages.firstOrNull().orEmpty(),
                            style = JupitorxTextStyles.ReadingBody,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }

                pdfController != null && pdfController!!.isValid -> {
                    val controller = pdfController!!
                    // Prefetch nearby pages (+/- 2) into LRU cache off the main thread
                    LaunchedEffect(controller, lazyCurrentPage, optimalPdfRenderWidthPx) {
                        controller.prefetchNearbyPages(
                            centerIndex = (lazyCurrentPage - 1).coerceAtLeast(0),
                            targetWidthPx = optimalPdfRenderWidthPx,
                            radius = 2
                        )
                    }
                    // Auto page-width fitted continuous vertical PDF viewer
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
                        contentPadding = PaddingValues(
                            top = 98.dp,
                            bottom = 96.dp,
                            start = 8.dp,
                            end = 8.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            count = totalPages,
                            key = { pageIndex -> "pdf_page_${document.id}_$pageIndex" },
                            contentType = { "pdf_page" }
                        ) { pageIndex ->
                            DrivePdfPageItem(
                                controller = controller,
                                pageIndex = pageIndex,
                                totalPages = totalPages,
                                targetWidthPx = optimalPdfRenderWidthPx
                            )
                        }
                    }
                }

                parsedDocument is ParsedDocument.TextPagesDocument -> {
                    val pages = (parsedDocument as ParsedDocument.TextPagesDocument).pages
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
                        contentPadding = PaddingValues(
                            top = 98.dp,
                            bottom = 96.dp,
                            start = 12.dp,
                            end = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(
                            items = pages,
                            key = { idx, _ -> "doc_page_${document.id}_$idx" },
                            contentType = { _, _ -> "text_page" }
                        ) { idx, pageContent ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = readerPageBg,
                                border = BorderStroke(1.dp, if (effectiveModeKey == "dark" || effectiveModeKey == "oled") Color.White.copy(alpha = 0.08f) else colors.cardBorder),
                                shadowElevation = if (effectiveModeKey == "dark" || effectiveModeKey == "oled") 0.dp else 2.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (document.isSample && idx == 0) {
                                            SampleBadge()
                                        } else {
                                            Spacer(modifier = Modifier.width(1.dp))
                                        }
                                        Text(
                                            text = "Page ${idx + 1} of $totalPages",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.sp,
                                            color = readerTextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(14.dp))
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
                            }
                        }
                    }
                }
            }
        }

        // Top Floating Glass Reader Bar + Find Bar
        AnimatedVisibility(
            visible = showChrome || showFindBar,
            enter = slideInVertically(Motion.uiSpring(reducedMotion)) { -it } + fadeIn(Motion.uiSpring(reducedMotion)),
            exit = slideOutVertically(Motion.uiSpring(reducedMotion)) { -it } + fadeOut(Motion.uiSpring(reducedMotion)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .liquidGlass(
                            hazeState = hazeState,
                            shape = CircleShape,
                            shadowElevation = 6.dp
                        )
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .semantics { contentDescription = "Back" }
                            .testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = colors.textPrimary
                        )
                    }

                    FileTypeIcon(
                        type = document.documentType,
                        width = 24.dp,
                        height = 30.dp,
                        cornerRadius = 6.dp,
                        labelSize = 6.sp
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = document.displayName,
                        style = JupitorxTextStyles.FileName.copy(fontSize = 14.sp),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(
                        onClick = { showFindBar = !showFindBar },
                        modifier = Modifier
                            .semantics { contentDescription = "Find in document" }
                            .testTag("reader_find_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = if (showFindBar) colors.accent else colors.textPrimary
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleBookmark(displayedPage)
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "Toggle bookmark" }
                            .testTag("reader_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isCurrentPageBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = null,
                            tint = if (isCurrentPageBookmarked) colors.accent else colors.textPrimary
                        )
                    }

                    var starPopped by remember { mutableStateOf(false) }
                    LaunchedEffect(starPopped) {
                        if (starPopped) {
                            delay(150)
                            starPopped = false
                        }
                    }
                    val starScale by animateFloatAsState(
                        targetValue = if (starPopped && !reducedMotion) 1.32f else 1f,
                        animationSpec = Motion.bouncySpring(reducedMotion),
                        label = "reader_star_pop"
                    )
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            starPopped = true
                            onToggleFavourite()
                        },
                        modifier = Modifier
                            .semantics { contentDescription = "Toggle favourite" }
                            .testTag("reader_favourite_button")
                    ) {
                        Icon(
                            imageVector = if (document.isFavourite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            tint = if (document.isFavourite) Color(0xFFF5A623) else colors.textPrimary,
                            modifier = Modifier.graphicsLayer {
                                scaleX = starScale
                                scaleY = starScale
                            }
                        )
                    }
                    IconButton(
                        onClick = { showToolsSheet = true },
                        modifier = Modifier
                            .semantics { contentDescription = "Reading tools" }
                            .testTag("reader_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = colors.textPrimary
                        )
                    }
                }

                AnimatedVisibility(visible = showFindBar) {
                    val isPdfDoc = parsedDocument is ParsedDocument.PdfFile
                    val activeCount = if (isWebViewMode) webMatchActive else if (textMatches.isNotEmpty()) textMatchActiveIdx + 1 else 0
                    val totalCount = if (isWebViewMode) webMatchTotal else textMatches.size
                    val statusNote = when {
                        isPdfDoc && findQuery.isNotBlank() -> "In-document search is supported for Word, Excel, PowerPoint, and Text files."
                        else -> null
                    }
                    ReaderFindBar(
                        query = findQuery,
                        activeMatch = activeCount,
                        totalMatches = totalCount,
                        statusNote = statusNote,
                        hazeState = hazeState,
                        onQueryChange = { findQuery = it },
                        onNext = {
                            val wv = activeAssetWebView ?: activeRichWebView
                            if (wv != null) {
                                wv.findNext(true)
                            } else if (textMatches.isNotEmpty()) {
                                textMatchActiveIdx = (textMatchActiveIdx + 1) % textMatches.size
                                scope.launch {
                                    runCatching { listState.animateScrollToItem(textMatches[textMatchActiveIdx].first) }
                                }
                            }
                        },
                        onPrevious = {
                            val wv = activeAssetWebView ?: activeRichWebView
                            if (wv != null) {
                                wv.findNext(false)
                            } else if (textMatches.isNotEmpty()) {
                                textMatchActiveIdx = if (textMatchActiveIdx - 1 < 0) textMatches.lastIndex else textMatchActiveIdx - 1
                                scope.launch {
                                    runCatching { listState.animateScrollToItem(textMatches[textMatchActiveIdx].first) }
                                }
                            }
                        },
                        onClose = {
                            showFindBar = false
                            findQuery = ""
                            activeAssetWebView?.clearMatches()
                            activeRichWebView?.clearMatches()
                        }
                    )
                }
            }
        }

        // Subtle reading progress hairline at the very top of the reader viewport
        if (!isLoading && errorMessage == null && totalPages > 1) {
            val progressFraction by animateFloatAsState(
                targetValue = (displayedPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f),
                animationSpec = Motion.uiSpring(reducedMotion),
                label = "reader_progress_bar"
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(colors.accent.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .height(2.5.dp)
                        .background(colors.accent)
                )
            }
        }

        // Bottom-left zoom level pill when zoomed in on PDF / Text / Image
        AnimatedVisibility(
            visible = !isWebViewMode && zoomScale > 1.05f && !isLoading && errorMessage == null,
            enter = fadeIn(Motion.uiSpring(reducedMotion)) + slideInVertically(Motion.uiSpring(reducedMotion)) { it / 2 },
            exit = fadeOut(Motion.uiSpring(reducedMotion)) + slideOutVertically(Motion.uiSpring(reducedMotion)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 18.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .liquidGlass(
                        hazeState = hazeState,
                        shape = CircleShape,
                        shadowElevation = 6.dp
                    )
                    .clip(CircleShape)
                    .clickable {
                        zoomScale = 1f
                        panOffset = Offset.Zero
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
                    .testTag("reader_zoom_reset"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = String.format(java.util.Locale.US, "%.1f×", zoomScale),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = colors.accent
                )
                Text(
                    text = "Reset",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = colors.textSecondary
                )
            }
        }

        // Bottom-right floating glass quick-navigation pill (prev / unit+page / next)
        val unitLabel = remember(document.documentType, parsedDocument) {
            when {
                document.documentType == DocumentType.SLIDES -> "Slide"
                document.documentType == DocumentType.EXCEL -> "Sheet"
                parsedDocument is ParsedDocument.RichHtmlDocument && (parsedDocument as ParsedDocument.RichHtmlDocument).isFixedSlideLayout -> "Slide"
                parsedDocument is ParsedDocument.RichHtmlDocument && (parsedDocument as ParsedDocument.RichHtmlDocument).isWideTable -> "Sheet"
                else -> "Page"
            }
        }
        AnimatedVisibility(
            visible = showChrome && !isLoading && errorMessage == null &&
                parsedDocument !is ParsedDocument.UnsupportedLegacyDocument,
            enter = fadeIn(Motion.uiSpring(reducedMotion)) + slideInVertically(Motion.uiSpring(reducedMotion)) { it / 2 },
            exit = fadeOut(Motion.uiSpring(reducedMotion)) + slideOutVertically(Motion.uiSpring(reducedMotion)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .liquidGlass(
                        hazeState = hazeState,
                        shape = CircleShape,
                        shadowElevation = 6.dp
                    )
                    .clip(CircleShape)
                    .padding(horizontal = if (totalPages > 1) 4.dp else 14.dp, vertical = if (totalPages > 1) 2.dp else 9.dp)
                    .testTag("reader_page_badge"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (totalPages > 1) {
                    IconButton(
                        onClick = { jumpToPage(displayedPage - 1) },
                        enabled = displayedPage > 1,
                        modifier = Modifier
                            .size(34.dp)
                            .semantics { contentDescription = "Previous $unitLabel" }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = if (displayedPage > 1) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = if (totalPages > 1) "$unitLabel $displayedPage / $totalPages" else "$unitLabel 1",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp,
                    color = colors.textPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showJumpSheet = true }
                        .padding(horizontal = if (totalPages > 1) 6.dp else 2.dp, vertical = 6.dp)
                )
                if (totalPages > 1) {
                    IconButton(
                        onClick = { jumpToPage(displayedPage + 1) },
                        enabled = displayedPage < totalPages,
                        modifier = Modifier
                            .size(34.dp)
                            .semantics { contentDescription = "Next $unitLabel" }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (displayedPage < totalPages) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (showJumpSheet) {
            JumpToPageSheet(
                currentPage = displayedPage,
                totalPages = totalPages.coerceAtLeast(1),
                bookmarks = bookmarks,
                onJumpToPage = jumpToPage,
                onAddBookmarkClick = { bookmarkNoteTargetPage = displayedPage },
                onDeleteBookmark = onDeleteBookmark,
                onDismiss = { showJumpSheet = false }
            )
        }

        if (showToolsSheet) {
            ReaderPreferencesSheet(
                paperMode = paperMode,
                fontScale = fontScale,
                lineSpacing = lineSpacing,
                keepScreenOn = keepScreenOn,
                showTypographyControls = parsedDocument is ParsedDocument.TextPagesDocument,
                onPaperModeChange = onPaperModeChange,
                onFontScaleChange = onFontScaleChange,
                onLineSpacingChange = onLineSpacingChange,
                onKeepScreenOnChange = onKeepScreenOnChange,
                onPrint = {
                    val doc = parsedDocument
                    when (doc) {
                        is ParsedDocument.TextPagesDocument ->
                            DocumentPrintHelper.printTextContent(context, document.displayName, doc.pages)
                        else ->
                            DocumentPrintHelper.printPdfOrStream(context, document.uriString, document.displayName)
                    }
                },
                onOpenWithAnotherApp = onOpenWithAnotherApp,
                showExternalActions = !document.isSample,
                onDismiss = { showToolsSheet = false },
                onShare = onShare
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
    }
}

@Composable
private fun DrivePdfPageItem(
    controller: PdfPageController,
    pageIndex: Int,
    totalPages: Int,
    targetWidthPx: Int
) {
    val colors = JupitorxTheme.colors
    var bitmap by remember(controller, pageIndex, targetWidthPx) { mutableStateOf<Bitmap?>(null) }
    val aspect = remember(controller, pageIndex, bitmap) {
        bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1).toFloat() }
            ?: controller.cachedAspectRatio(pageIndex)
    }

    LaunchedEffect(controller, pageIndex, targetWidthPx) {
        bitmap = controller.getOrRenderPage(pageIndex, targetWidthPx)
    }

    val renderedAlpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = JupitorxMotion.uiSpring(),
        label = "pdf_page_fade_$pageIndex"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .shadow(if (colors.isDark) 0.dp else 2.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
    ) {
        if (bitmap == null) {
            PdfPageShimmerPlaceholder(aspectRatio = aspect)
        } else {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Page ${pageIndex + 1} of $totalPages",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = renderedAlpha }
            )
        }
    }
}

/**
 * Security-hardened offline WebView for rich formatted DOCX, DOC, XLSX, XLS, PPTX, PPT,
 * RTF, CSV, TSV, ODT, ODS, ODP, SVG, and structured text files.
 *
 * - JavaScript completely disabled
 * - File access, content access, and network loading completely disabled
 * - Automatic viewport width fit + native hardware-accelerated pinch-to-zoom & smooth scroll
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun OfflineRichDocumentWebView(
    html: String,
    totalPages: Int,
    initialPage: Int,
    backgroundColor: Int,
    paperModeKey: String = "light",
    onWebViewReady: (WebView) -> Unit,
    onPageChanged: (Int) -> Unit,
    onTapToggleChrome: () -> Unit
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastLoadedHtml by remember { mutableStateOf<String?>(null) }
    val themedHtml = remember(html, paperModeKey) {
        if (paperModeKey == "sepia") {
            html.replace(
                "</style>",
                "body { filter: sepia(0.24) brightness(0.97); background: #EFE5D3 !important; }\n</style>"
            )
        } else if (paperModeKey == "oled") {
            html.replace(
                "</style>",
                "html, body { background: #000000 !important; }\n</style>"
            )
        } else {
            html
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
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
            WebView(ctx).apply {
                setBackgroundColor(backgroundColor)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    blockNetworkImage = false // data:image base64 URIs remain allowed offline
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

                // Track vertical scroll ratio cleanly to update the existing floating page badge
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    if (totalPages > 1) {
                        val contentH = (contentHeight * scale).toInt()
                        val scrollable = (contentH - height).coerceAtLeast(1)
                        val fraction = (scrollY.toFloat() / scrollable.toFloat()).coerceIn(0f, 1f)
                        val page = (1 + (fraction * (totalPages - 1) + 0.5f).toInt()).coerceIn(1, totalPages)
                        onPageChanged(page)
                    } else {
                        onPageChanged(1)
                    }
                }

                // Detect gentle single tap to toggle top toolbar without blocking WebView scroll/pinch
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
                loadDataWithBaseURL(null, themedHtml, "text/html", "UTF-8", null)
                lastLoadedHtml = themedHtml

                if (initialPage > 1 && totalPages > 1) {
                    postDelayed({
                        val contentH = (contentHeight * scale).toInt()
                        val scrollable = (contentH - height).coerceAtLeast(0)
                        val frac = ((initialPage - 1).toFloat() / (totalPages - 1).toFloat()).coerceIn(0f, 1f)
                        scrollTo(0, (scrollable * frac).toInt())
                    }, 350L)
                }
            }
        },
        update = { wv ->
            wv.setBackgroundColor(backgroundColor)
            if (lastLoadedHtml != themedHtml) {
                wv.loadDataWithBaseURL(null, themedHtml, "text/html", "UTF-8", null)
                lastLoadedHtml = themedHtml
            }
        }
    )
}

/**
 * Reusable clear error / legacy-format screen with an explicit "Open with another app" action
 * so Jupitorx never fails silently.
 */
@Composable
private fun ReaderErrorCard(
    title: String,
    message: String,
    primaryActionLabel: String,
    showPrimaryAction: Boolean,
    onPrimaryAction: () -> Unit,
    showRetryAction: Boolean = false,
    onRetry: () -> Unit = {}
) {
    val colors = JupitorxTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.cardBorder),
            shadowElevation = if (colors.isDark) 0.dp else 4.dp,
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
                if (showPrimaryAction || showRetryAction) {
                    Spacer(modifier = Modifier.height(6.dp))
                }
                if (showRetryAction) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accent.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onRetry)
                            .testTag("reader_retry_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Try again",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.accent
                            )
                        }
                    }
                }
                if (showPrimaryAction) {
                    Button(
                        onClick = onPrimaryAction,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("open_with_another_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = primaryActionLabel,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}

private class OfflineViewerBridge(
    private val onReadyCallback: (Int) -> Unit,
    private val onPageCallback: (Int) -> Unit,
    private val onErrorCallback: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onReady(totalPages: Int) {
        mainHandler.post { onReadyCallback(totalPages) }
    }

    @JavascriptInterface
    fun onPageChanged(page: Int) {
        mainHandler.post { onPageCallback(page) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        mainHandler.post { onErrorCallback(message) }
    }
}

/**
 * Offline WebView backed by AndroidX WebViewAssetLoader for DOCX (docx-preview + JSZip),
 * XLSX/XLS/CSV (SheetJS 0.20.3), and PPTX (pptx-preview).
 *
 * Security & performance guarantees:
 * - Serves bundled local JS assets from /assets/viewer/ via HTTPS origin (no CDNs).
 * - Streams the single active document file from /doc/<name> via FileInputStream (no Base64 bloat).
 * - Blocks all external hosts, external navigation, file:// access, and content:// access.
 * - Cleans up staged cache file and destroys WebView cleanly on dispose.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun OfflineAssetDocumentWebView(
    doc: ParsedDocument.AssetWebViewDocument,
    initialThemeKey: String,
    backgroundColor: Int,
    onWebViewReady: (WebView) -> Unit,
    onReady: (Int) -> Unit,
    onPageChanged: (Int) -> Unit,
    onError: (String) -> Unit,
    onTapToggleChrome: () -> Unit
) {
    var webViewRef by remember(doc.docFilePath) { mutableStateOf<WebView?>(null) }

    DisposableEffect(doc.docFilePath) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("AndroidBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    val themeParam = remember(doc.docFilePath) { if (initialThemeKey == "dark" || initialThemeKey == "oled") "dark" else "light" }
    val viewerUrl = remember(doc.viewerPage, doc.docFileName, themeParam) {
        val encoded = URLEncoder.encode(doc.docFileName, "UTF-8")
        "https://appassets.androidplatform.net/assets/viewer/${doc.viewerPage}?file=$encoded&theme=$themeParam"
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reader_asset_webview"),
        factory = { ctx ->
            val allowedHost = "appassets.androidplatform.net"
            val docFile = File(doc.docFilePath)
            val docMime = when (doc.format) {
                com.example.data.reader.DocumentFormat.DOCX ->
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                com.example.data.reader.DocumentFormat.XLSX ->
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                com.example.data.reader.DocumentFormat.XLS -> "application/vnd.ms-excel"
                com.example.data.reader.DocumentFormat.CSV ->
                    if (doc.docFileName.endsWith(".tsv", true)) "text/tab-separated-values" else "text/csv"
                com.example.data.reader.DocumentFormat.PPTX ->
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                else -> "application/octet-stream"
            }

            val assetLoader = WebViewAssetLoader.Builder()
                .setDomain(allowedHost)
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                .addPathHandler("/doc/") { path ->
                    if (path == doc.docFileName && docFile.exists()) {
                        runCatching {
                            WebResourceResponse(
                                docMime,
                                null,
                                200,
                                "OK",
                                mapOf("Cache-Control" to "no-store"),
                                FileInputStream(docFile)
                            )
                        }.getOrNull()
                    } else {
                        WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            403,
                            "Forbidden",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                }
                .build()

            WebView(ctx).apply {
                setBackgroundColor(backgroundColor)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    databaseEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    blockNetworkLoads = false // enforced strictly via shouldInterceptRequest + CSP + no INTERNET permission
                    blockNetworkImage = false // allow offline data:/blob: images; external hosts are blocked in shouldInterceptRequest
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    textZoom = 100
                }

                addJavascriptInterface(
                    OfflineViewerBridge(
                        onReadyCallback = onReady,
                        onPageCallback = onPageChanged,
                        onErrorCallback = onError
                    ),
                    "AndroidBridge"
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        val url = request.url
                        val scheme = url.scheme?.lowercase()
                        if (scheme == "https" && url.host == allowedHost) {
                            return assetLoader.shouldInterceptRequest(url)
                        }
                        if (scheme == "data" || scheme == "blob") {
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
                    ): Boolean {
                        return true
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: android.webkit.WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            onError("Could not load offline ${doc.format.name} viewer.")
                        }
                    }

                    override fun onReceivedHttpError(
                        view: WebView,
                        request: WebResourceRequest,
                        errorResponse: WebResourceResponse
                    ) {
                        if (request.isForMainFrame || request.url.path?.startsWith("/doc/") == true) {
                            onError("Could not read ${doc.format.name} file (HTTP ${errorResponse.statusCode}).")
                        }
                    }

                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: android.webkit.RenderProcessGoneDetail
                    ): Boolean {
                        onError("Offline ${doc.format.name} renderer reset.")
                        return true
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
                loadUrl(viewerUrl)
            }
        },
        update = { wv ->
            wv.setBackgroundColor(backgroundColor)
        }
    )
}

