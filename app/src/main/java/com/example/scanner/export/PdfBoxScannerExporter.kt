package com.example.scanner.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.scanner.api.CapturedScanPage
import com.example.scanner.api.ExportOptions
import com.example.scanner.api.Exporter
import com.example.scanner.ui.ScannerSessionStorage
import com.example.scanner.vision.PureAndroidPageProcessor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max

/**
 * Offline PDF/JPG exporter reusing Jupitorx's bundled `PdfBox-Android 2.0.27.0` (Apache 2.0).
 * Processes one page at a time and recycles every bitmap immediately so 30+ page exports stay
 * fast and flat in RAM. Writes via temp staging file and verifies PDF readability with `PdfRenderer`.
 */
class PdfBoxScannerExporter(
    private val context: Context
) : Exporter {

    private val importedDocsDir: File
        get() = File(context.filesDir, "imported_docs").apply { if (!exists()) mkdirs() }

    fun resolveOutputFile(baseName: String, format: ScanExportFormat): File {
        val ext = if (format == ScanExportFormat.PDF) "pdf" else "jpg"
        val fileName = ExportBudgetMath.sanitizeExportFileName(baseName, ext)
        var candidate = File(importedDocsDir, fileName)
        if (!candidate.exists()) return candidate
        val stem = fileName.substringBeforeLast('.')
        var counter = 2
        while (candidate.exists()) {
            candidate = File(importedDocsDir, "${stem}_$counter.$ext")
            counter++
        }
        return candidate
    }

    /**
     * Full non-destructive multi-page PDF export applying each page's saved crop quad, filter,
     * rotation, brightness/contrast, and optional size budget (including strict `Under 200 KB`).
     */
    suspend fun exportCapturedPagesToPdf(
        pages: List<CapturedScanPage>,
        preset: ScanSizePreset,
        baseName: String,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "No pages to export" }
        val outputFile = resolveOutputFile(baseName, ScanExportFormat.PDF)
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        val maxLimit = preset.maxTotalBytes
        val ladder = if (maxLimit != null) {
            ExportBudgetMath.compressionLadder(preset.maxSidePx, preset.jpegQuality)
        } else {
            listOf(ExportBudgetMath.PageEncodingProfile(preset.maxSidePx, preset.jpegQuality))
        }

        var lastAttemptSize = Long.MAX_VALUE
        for (profile in ladder) {
            val perPageBudget = maxLimit?.let { ExportBudgetMath.perPageByteBudget(it, pages.size) }
            val processor = PureAndroidPageProcessor(maxOutputSide = profile.maxSidePx)
            val doc = PDDocument()
            try {
                pages.forEachIndexed { index, page ->
                    onProgress(index + 1, pages.size)
                    val rendered = renderPageBitmap(page, processor, profile.maxSidePx)
                    try {
                        val jpegBytes = compressToJpegBytes(rendered, profile.jpegQuality, perPageBudget)
                        val (pageW, pageH) = ExportBudgetMath.pdfPageSizePoints(rendered.width, rendered.height)
                        val pdPage = PDPage(PDRectangle(pageW, pageH))
                        doc.addPage(pdPage)

                        val imageObj = JPEGFactory.createFromByteArray(doc, jpegBytes)
                        PDPageContentStream(doc, pdPage).use { stream ->
                            stream.drawImage(imageObj, 0f, 0f, pageW, pageH)
                        }
                    } finally {
                        if (!rendered.isRecycled) {
                            rendered.recycle()
                        }
                    }
                }
                doc.save(tempFile)
            } finally {
                runCatching { doc.close() }
            }

            lastAttemptSize = tempFile.length()
            if (maxLimit == null || lastAttemptSize <= maxLimit) {
                break
            }
        }

        if (!verifyPdfReadable(tempFile)) {
            tempFile.delete()
            throw IOException("Exported PDF failed readability verification.")
        }
        moveAtomically(tempFile, outputFile)
        Log.i(TAG, "Exported ${pages.size}-page PDF (${ExportBudgetMath.formatByteSize(outputFile.length())}) to ${outputFile.name}")
        outputFile
    }

    /**
     * Exports a single captured page as a cropped, filtered JPG saved inside `filesDir/imported_docs/`.
     */
    suspend fun exportCapturedPageToJpeg(
        page: CapturedScanPage,
        preset: ScanSizePreset,
        baseName: String
    ): File = withContext(Dispatchers.IO) {
        val outputFile = resolveOutputFile(baseName, ScanExportFormat.JPG)
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        val processor = PureAndroidPageProcessor(maxOutputSide = preset.maxSidePx)
        val rendered = renderPageBitmap(page, processor, preset.maxSidePx)
        try {
            val bytes = compressToJpegBytes(
                bitmap = rendered,
                startQuality = preset.jpegQuality,
                maxBytes = preset.maxTotalBytes?.toInt()
            )
            FileOutputStream(tempFile).use { it.write(bytes) }
        } finally {
            if (!rendered.isRecycled) {
                rendered.recycle()
            }
        }
        moveAtomically(tempFile, outputFile)
        outputFile
    }

    /** Exports every captured page as numbered JPG files inside `filesDir/imported_docs/`. */
    suspend fun exportAllPagesToJpeg(
        pages: List<CapturedScanPage>,
        preset: ScanSizePreset,
        baseName: String,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> }
    ): List<File> = withContext(Dispatchers.IO) {
        pages.mapIndexed { idx, page ->
            onProgress(idx + 1, pages.size)
            val name = if (pages.size == 1) baseName else "${baseName}_page_${idx + 1}"
            exportCapturedPageToJpeg(page, preset, name)
        }
    }

    /** Interface implementation for raw file lists. */
    override suspend fun exportPdf(
        pages: List<File>,
        options: ExportOptions
    ): File = withContext(Dispatchers.IO) {
        val wrapped = pages.mapIndexed { i, file ->
            CapturedScanPage(
                id = "raw_$i",
                originalFilePath = file.absolutePath,
                sourceWidth = 0,
                sourceHeight = 0,
                detectedQuad = null,
                capturedAtEpochMs = System.currentTimeMillis()
            )
        }
        val preset = when {
            options.maxFileSizeBytes != null && options.maxFileSizeBytes <= 220L * 1024L -> ScanSizePreset.UNDER_200_KB
            options.jpegQuality >= 90 -> ScanSizePreset.HIGH_QUALITY
            else -> ScanSizePreset.BALANCED
        }
        val tempOut = exportCapturedPagesToPdf(
            pages = wrapped,
            preset = preset,
            baseName = options.outputFile.nameWithoutExtension
        )
        if (tempOut.absolutePath != options.outputFile.absolutePath) {
            moveAtomically(tempOut, options.outputFile)
            options.outputFile
        } else {
            tempOut
        }
    }

    override suspend fun exportJpeg(page: File, options: ExportOptions): File = withContext(Dispatchers.IO) {
        val wrapped = CapturedScanPage(
            id = "raw_jpg",
            originalFilePath = page.absolutePath,
            sourceWidth = 0,
            sourceHeight = 0,
            detectedQuad = null,
            capturedAtEpochMs = System.currentTimeMillis()
        )
        val out = exportCapturedPageToJpeg(
            page = wrapped,
            preset = if (options.maxFileSizeBytes != null && options.maxFileSizeBytes <= 220L * 1024L) {
                ScanSizePreset.UNDER_200_KB
            } else {
                ScanSizePreset.BALANCED
            },
            baseName = options.outputFile.nameWithoutExtension
        )
        if (out.absolutePath != options.outputFile.absolutePath) {
            moveAtomically(out, options.outputFile)
            options.outputFile
        } else {
            out
        }
    }

    private fun renderPageBitmap(
        page: CapturedScanPage,
        processor: PureAndroidPageProcessor,
        maxSide: Int
    ): Bitmap {
        val raw = ScannerSessionStorage.decodeWorkingBitmap(File(page.originalFilePath), maxSide = maxSide)
            ?: throw IOException("Could not decode source image for page ${page.id}")
        return try {
            processor.process(raw, page.activeCropQuad, page.adjustment)
        } finally {
            if (!raw.isRecycled) {
                raw.recycle()
            }
        }
    }

    private fun compressToJpegBytes(
        bitmap: Bitmap,
        startQuality: Int,
        maxBytes: Int?
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        var quality = startQuality.coerceIn(22, 95)
        var current = bitmap
        var scaledTemp: Bitmap? = null

        try {
            while (true) {
                baos.reset()
                current.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                if (maxBytes == null || baos.size() <= maxBytes || (quality <= 22 && max(current.width, current.height) <= 480)) {
                    return baos.toByteArray()
                }
                if (quality > 26) {
                    quality = (quality - 10).coerceAtLeast(22)
                } else {
                    val nextW = (current.width * 0.82f).toInt().coerceAtLeast(320)
                    val nextH = (current.height * 0.82f).toInt().coerceAtLeast(320)
                    val next = Bitmap.createScaledBitmap(current, nextW, nextH, true)
                    if (scaledTemp != null && scaledTemp !== next && !scaledTemp.isRecycled) {
                        scaledTemp.recycle()
                    }
                    scaledTemp = next
                    current = next
                    quality = 42
                }
            }
        } finally {
            if (scaledTemp != null && scaledTemp !== bitmap && !scaledTemp.isRecycled) {
                scaledTemp.recycle()
            }
        }
    }

    private fun verifyPdfReadable(pdfFile: File): Boolean {
        if (!pdfFile.exists() || pdfFile.length() < 100L) return false
        return try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount > 0
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "PdfRenderer verification failed: ${t.message}")
            false
        }
    }

    private fun moveAtomically(src: File, dst: File) {
        if (dst.exists()) dst.delete()
        if (!src.renameTo(dst)) {
            src.copyTo(dst, overwrite = true)
            src.delete()
        }
    }

    companion object {
        private const val TAG = "PdfBoxScannerExporter"
    }
}
