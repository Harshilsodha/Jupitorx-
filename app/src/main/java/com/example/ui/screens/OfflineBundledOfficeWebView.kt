package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.example.data.reader.DocumentFormat
import com.example.data.reader.ParsedDocument
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

private const val LOCAL_VIEWER_HOST = "appassets.androidplatform.net"

/**
 * Sandboxed 100% offline WebView that runs our bundled Office rendering engines
 * (docx-preview, pptx-preview, SheetJS + DOMPurify) directly from app/src/main/assets/viewer/.
 *
 * Security model (same architecture as Gander):
 * - Zero INTERNET permission in AndroidManifest.xml (OS-level network block).
 * - shouldInterceptRequest serves ONLY:
 *   1) /assets/viewer/... via WebViewAssetLoader.AssetsPathHandler
 *   2) /doc/<docFileName> streamed from the single cached local copy
 * - Every other host/path immediately receives HTTP 404 Blocked.
 * - allowFileAccess, allowContentAccess, domStorage, database, and navigation are disabled.
 * - onRenderProcessGone destroys the dead WebView safely and triggers Retry UI.
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun OfflineBundledOfficeWebView(
    doc: ParsedDocument.BundledOfficeDocument,
    themeMode: String, // "light", "white_auto", "sepia", "dark", "oled"
    backgroundColor: Int,
    initialPage: Int,
    onWebViewReady: (WebView) -> Unit,
    onReady: (totalPages: Int) -> Unit,
    onPageChanged: (page: Int) -> Unit,
    onTapToggleChrome: () -> Unit,
    onScrollDirectionChanged: (Boolean) -> Unit = {},
    onScrollFractionChanged: (Float) -> Unit = {},
    onError: (message: String) -> Unit,
    onRenderProcessGone: () -> Unit
) {
    val latestOnReady by rememberUpdatedState(onReady)
    val latestOnPageChanged by rememberUpdatedState(onPageChanged)
    val latestOnTapToggleChrome by rememberUpdatedState(onTapToggleChrome)
    val latestOnScrollDirectionChanged by rememberUpdatedState(onScrollDirectionChanged)
    val latestOnScrollFractionChanged by rememberUpdatedState(onScrollFractionChanged)
    val latestOnError by rememberUpdatedState(onError)
    val latestOnRenderProcessGone by rememberUpdatedState(onRenderProcessGone)
    val latestOnWebViewReady by rememberUpdatedState(onWebViewReady)

    var webViewRef by remember(doc.localFilePath) { mutableStateOf<WebView?>(null) }
    var isViewerReady by remember(doc.localFilePath) { mutableStateOf(false) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val context = LocalContext.current

    DisposableEffect(doc.localFilePath, doc.ownsTempFile) {
        onDispose {
            webViewRef?.apply {
                runCatching {
                    stopLoading()
                    removeJavascriptInterface("AndroidBridge")
                    (parent as? ViewGroup)?.removeView(this)
                    destroy()
                }
            }
            webViewRef = null
            val isRotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (doc.ownsTempFile && !isRotating) {
                runCatching {
                    val f = File(doc.localFilePath)
                    if (f.exists()) f.delete()
                }
            }
        }
    }

    // Smoothly update theme without reloading or re-parsing the Office file
    LaunchedEffect(themeMode, isViewerReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (isViewerReady) {
            val safeTheme = themeMode.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { "white_auto" }
            wv.evaluateJavascript("if (window.setReaderTheme) window.setReaderTheme('$safeTheme');", null)
        }
    }

    val startUrl = remember(doc.viewerHtmlName, doc.docFileName) {
        val encodedFile = URLEncoder.encode(doc.docFileName, StandardCharsets.UTF_8.name())
        val safeTheme = themeMode.filter { it.isLetterOrDigit() || it == '_' }.ifBlank { "white_auto" }
        "https://$LOCAL_VIEWER_HOST/assets/viewer/${doc.viewerHtmlName}?file=$encodedFile&theme=$safeTheme"
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reader_office_webview"),
        factory = { ctx ->
            val localFile = File(doc.localFilePath)
            val docMime = when (doc.format) {
                DocumentFormat.DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                DocumentFormat.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                DocumentFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                else -> "application/octet-stream"
            }

            // Stream the local document file via WebViewAssetLoader.PathHandler (/doc/) — never base64
            val docPathHandler = WebViewAssetLoader.PathHandler { relativePath ->
                val cleanName = relativePath.trimStart('/')
                if (cleanName != doc.docFileName) {
                    return@PathHandler blockedResponse(404, "Blocked")
                }
                if (!localFile.exists() || !localFile.canRead()) {
                    return@PathHandler blockedResponse(404, "File missing")
                }
                try {
                    WebResourceResponse(
                        docMime,
                        null,
                        200,
                        "OK",
                        mapOf(
                            "Cache-Control" to "no-store",
                            "X-Content-Type-Options" to "nosniff"
                        ),
                        FileInputStream(localFile)
                    )
                } catch (_: Throwable) {
                    blockedResponse(500, "Read failed")
                }
            }

            val assetLoader = WebViewAssetLoader.Builder()
                .setDomain(LOCAL_VIEWER_HOST)
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                .addPathHandler("/doc/", docPathHandler)
                .build()

            WebView(ctx).apply {
                setBackgroundColor(backgroundColor)
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false

                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                    domStorageEnabled = false
                    databaseEnabled = false
                    javaScriptCanOpenWindowsAutomatically = false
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
                    object {
                        @JavascriptInterface
                        fun onReady(totalPages: Int) {
                            mainHandler.post {
                                isViewerReady = true
                                val safePages = totalPages.coerceAtLeast(1)
                                latestOnReady(safePages)
                                if (initialPage > 1 && safePages > 1) {
                                    val target = initialPage.coerceIn(1, safePages)
                                    evaluateJavascript("if (window.jumpToPage) window.jumpToPage($target);", null)
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onPageChanged(page: Int) {
                            mainHandler.post {
                                latestOnPageChanged(page.coerceAtLeast(1))
                            }
                        }

                        @JavascriptInterface
                        fun onError(message: String?) {
                            mainHandler.post {
                                latestOnError(
                                    message?.takeIf { it.isNotBlank() }
                                        ?: "Could not render this document offline."
                                )
                            }
                        }
                    },
                    "AndroidBridge"
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse {
                        val uri = request.url ?: return blockedResponse()
                        val scheme = uri.scheme?.lowercase()
                        val host = uri.host?.lowercase()
                        val path = uri.path.orEmpty()

                        // Only serve our virtual local origin; block everything else unconditionally
                        if (scheme != "https" || host != LOCAL_VIEWER_HOST) {
                            return blockedResponse()
                        }

                        // Serve ONLY bundled viewer assets (/assets/viewer/) and active doc stream (/doc/) via PathHandlers
                        if (path.startsWith("/doc/") || path.startsWith("/assets/viewer/")) {
                            val assetResp = assetLoader.shouldInterceptRequest(uri)
                            if (assetResp != null) {
                                // Ensure reliable JS MIME type across all Android System WebView versions (including Workers)
                                if (path.endsWith(".js", ignoreCase = true)) {
                                    assetResp.mimeType = "text/javascript"
                                } else if (path.endsWith(".html", ignoreCase = true)) {
                                    assetResp.mimeType = "text/html"
                                }
                                return assetResp
                            }
                        }

                        return blockedResponse()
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
                            view.removeJavascriptInterface("AndroidBridge")
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                        if (webViewRef === view) {
                            webViewRef = null
                        }
                        latestOnRenderProcessGone()
                        return true
                    }
                }

                val tapDetector = GestureDetector(
                    ctx,
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            latestOnTapToggleChrome()
                            return false
                        }
                    }
                )
                setOnTouchListener { _, event ->
                    tapDetector.onTouchEvent(event)
                    false
                }

                var scrollAnchorY = 0
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    val contentPx = (contentHeight * resources.displayMetrics.density).toInt()
                    val maxScroll = (contentPx - height).coerceAtLeast(0)
                    if (maxScroll > 0) {
                        latestOnScrollFractionChanged((scrollY.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f))
                    } else {
                        latestOnScrollFractionChanged(0f)
                    }
                    if (scrollY <= 16) {
                        scrollAnchorY = scrollY
                        latestOnScrollDirectionChanged(false)
                    } else if (scrollY - scrollAnchorY > 28) {
                        scrollAnchorY = scrollY
                        latestOnScrollDirectionChanged(true)
                    } else if (scrollAnchorY - scrollY > 24) {
                        scrollAnchorY = scrollY
                        latestOnScrollDirectionChanged(false)
                    }
                }

                webViewRef = this
                latestOnWebViewReady(this)
                loadUrl(startUrl)
            }
        },
        update = { wv ->
            wv.setBackgroundColor(backgroundColor)
        }
    )
}

private fun blockedResponse(code: Int = 404, reason: String = "Blocked"): WebResourceResponse =
    WebResourceResponse(
        "text/plain",
        "UTF-8",
        code,
        reason,
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(ByteArray(0))
    )
