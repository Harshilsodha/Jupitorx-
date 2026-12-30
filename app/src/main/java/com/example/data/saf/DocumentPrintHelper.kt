package com.example.data.saf

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileInputStream
import java.io.FileOutputStream

object DocumentPrintHelper {

    fun printPdfOrStream(context: Context, uriString: String, jobName: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val uri = Uri.parse(uriString)
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: run {
                            callback.onWriteFailed("Unable to open file for printing.")
                            return
                        }
                    input.use { stream ->
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                if (cancellationSignal?.isCanceled == true) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                val n = stream.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                            }
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (t: Throwable) {
                    callback.onWriteFailed(t.message ?: "Print failed.")
                }
            }
        }
        return runCatching {
            printManager.print(jobName, adapter, null)
            true
        }.getOrDefault(false)
    }

    fun printTextContent(context: Context, title: String, pages: List<String>): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val escaped = buildString {
            append("<html><body style='font-family:serif;padding:24px;line-height:1.6;'>")
            append("<h2>").append(android.text.TextUtils.htmlEncode(title)).append("</h2>")
            pages.forEachIndexed { idx, p ->
                append("<p style='white-space:pre-wrap;'>")
                append(android.text.TextUtils.htmlEncode(p))
                append("</p>")
                if (idx < pages.lastIndex) append("<div style='page-break-after:always;'></div>")
            }
            append("</body></html>")
        }
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        val launchPrint = {
            runCatching {
                val webView = android.webkit.WebView(context)
                webView.settings.apply {
                    javaScriptEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    databaseEnabled = false
                    blockNetworkLoads = true
                    mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                }
                webView.webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: android.webkit.WebView?,
                        request: android.webkit.WebResourceRequest?
                    ): Boolean = true

                    override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                        val baseAdapter = webView.createPrintDocumentAdapter(title)
                        val cleanupAdapter = object : PrintDocumentAdapter() {
                            override fun onStart() {
                                baseAdapter.onStart()
                            }

                            override fun onLayout(
                                oldAttributes: PrintAttributes?,
                                newAttributes: PrintAttributes,
                                cancellationSignal: CancellationSignal?,
                                callback: LayoutResultCallback,
                                extras: Bundle?
                            ) {
                                baseAdapter.onLayout(oldAttributes, newAttributes, cancellationSignal, callback, extras)
                            }

                            override fun onWrite(
                                pagesRange: Array<out PageRange>?,
                                destination: ParcelFileDescriptor,
                                cancellationSignal: CancellationSignal?,
                                callback: WriteResultCallback
                            ) {
                                baseAdapter.onWrite(pagesRange, destination, cancellationSignal, callback)
                            }

                            override fun onFinish() {
                                try {
                                    baseAdapter.onFinish()
                                } finally {
                                    mainHandler.post {
                                        runCatching {
                                            webView.stopLoading()
                                            webView.destroy()
                                        }
                                    }
                                }
                            }
                        }
                        runCatching {
                            printManager.print(title, cleanupAdapter, null)
                        }.onFailure {
                            runCatching {
                                webView.stopLoading()
                                webView.destroy()
                            }
                        }
                    }
                }
                webView.loadDataWithBaseURL(null, escaped, "text/html", "UTF-8", null)
            }
        }
        return if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            launchPrint().isSuccess
        } else {
            mainHandler.post { launchPrint() }
        }
    }
}
