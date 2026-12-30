package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.local.DocumentEntity
import com.example.data.model.DocumentType
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

private object ThumbnailCache {
    private val maxKb = ((Runtime.getRuntime().maxMemory() / 1024L).toInt() / 32).coerceIn(2 * 1024, 16 * 1024)
    private val pdfMutex = Mutex()
    private val lru = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: String): Bitmap? = try {
        lru.get(key)?.takeIf { !it.isRecycled }
    } catch (_: Throwable) {
        null
    }

    fun put(key: String, bitmap: Bitmap) {
        try {
            lru.put(key, bitmap)
        } catch (_: Throwable) {
            // Ignore cache errors
        }
    }

    suspend fun renderPdfFirstPage(context: Context, uriString: String, targetWidthPx: Int = 140): Bitmap? =
        withContext(Dispatchers.IO) {
            get(uriString)?.let { return@withContext it }
            pdfMutex.withLock {
                get(uriString)?.let { return@withLock it }
                var tempFile: File? = null
                try {
                    val uri = Uri.parse(uriString)
                    val cacheDir = File(context.cacheDir, "thumbs").apply { mkdirs() }
                    tempFile = File.createTempFile("thumb_", ".pdf", cacheDir)
                    val input = context.contentResolver.openInputStream(uri) ?: return@withLock null
                    val header = ByteArray(4)
                    var headerRead = 0
                    input.use { stream ->
                        FileOutputStream(tempFile).use { out ->
                            val buf = ByteArray(16 * 1024)
                            var copied = 0L
                            while (copied < 25L * 1024L * 1024L) {
                                val n = stream.read(buf)
                                if (n <= 0) break
                                if (headerRead < 4) {
                                    val take = minOf(4 - headerRead, n)
                                    System.arraycopy(buf, 0, header, headerRead, take)
                                    headerRead += take
                                }
                                out.write(buf, 0, n)
                                copied += n
                            }
                        }
                    }
                    // Strictly verify %PDF header before passing to PdfRenderer
                    val isRealPdf = headerRead == 4 &&
                        header[0] == '%'.code.toByte() &&
                        header[1] == 'P'.code.toByte() &&
                        header[2] == 'D'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                    if (!isRealPdf) return@withLock null

                    android.os.ParcelFileDescriptor.open(
                        tempFile,
                        android.os.ParcelFileDescriptor.MODE_READ_ONLY
                    ).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            if (renderer.pageCount <= 0) return@withLock null
                            renderer.openPage(0).use { page ->
                                val w = targetWidthPx.coerceIn(72, 220)
                                val h = ((w.toFloat() / page.width.coerceAtLeast(1)) * page.height.coerceAtLeast(1))
                                    .toInt()
                                    .coerceIn(72, 320)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(AndroidColor.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                put(uriString, bmp)
                                bmp
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: OutOfMemoryError) {
                    null
                } catch (_: Throwable) {
                    null
                } finally {
                    try {
                        tempFile?.delete()
                    } catch (_: Throwable) {
                        // Ignore cleanup error
                    }
                }
            }
        }
}

/**
 * Safe document thumbnail:
 * - PDF: renders page 1 off main thread after checking %PDF header
 * - IMAGE: downsampled Coil image
 * - All other formats: clean FileTypeIcon
 * Any thumbnail error falls back silently to FileTypeIcon and never crashes the app.
 */
@Composable
fun DocumentThumbnail(
    document: DocumentEntity,
    modifier: Modifier = Modifier,
    width: Dp = 40.dp,
    height: Dp = 50.dp,
    cornerRadius: Dp = 7.dp,
    labelSize: TextUnit = 9.5.sp
) {
    val context = LocalContext.current
    val colors = JupitorxTheme.colors
    val docType = document.documentType

    when (docType) {
        DocumentType.PDF -> {
            var bmp by remember(document.uriString) {
                mutableStateOf<Bitmap?>(ThumbnailCache.get(document.uriString))
            }
            LaunchedEffect(document.uriString) {
                if (bmp == null) {
                    bmp = ThumbnailCache.renderPdfFirstPage(context, document.uriString)
                }
            }
            val currentBmp = bmp
            if (currentBmp != null && !currentBmp.isRecycled) {
                Surface(
                    shape = RoundedCornerShape(cornerRadius),
                    color = Color.White,
                    border = BorderStroke(0.5.dp, colors.cardBorder),
                    shadowElevation = if (colors.isDark) 0.dp else 1.dp,
                    modifier = modifier.size(width = width, height = height)
                ) {
                    Image(
                        bitmap = currentBmp.asImageBitmap(),
                        contentDescription = document.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                FileTypeIcon(
                    type = docType,
                    width = width,
                    height = height,
                    cornerRadius = cornerRadius,
                    labelSize = labelSize,
                    modifier = modifier
                )
            }
        }

        DocumentType.IMAGE -> {
            val request = remember(document.uriString) {
                ImageRequest.Builder(context)
                    .data(Uri.parse(document.uriString))
                    .size(160)
                    .crossfade(false)
                    .build()
            }
            Box(
                modifier = modifier
                    .size(width = width, height = height)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(colors.subtleChipSurface),
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = document.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        FileTypeIcon(
                            type = docType,
                            width = width,
                            height = height,
                            cornerRadius = cornerRadius,
                            labelSize = labelSize
                        )
                    },
                    error = {
                        FileTypeIcon(
                            type = docType,
                            width = width,
                            height = height,
                            cornerRadius = cornerRadius,
                            labelSize = labelSize
                        )
                    }
                )
            }
        }

        else -> {
            FileTypeIcon(
                type = docType,
                width = width,
                height = height,
                cornerRadius = cornerRadius,
                labelSize = labelSize,
                modifier = modifier
            )
        }
    }
}
