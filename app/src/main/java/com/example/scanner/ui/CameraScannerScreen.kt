package com.example.scanner.ui

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.scanner.api.CapturedScanPage
import com.example.scanner.api.DetectionSource
import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.ScanFilterMode
import com.example.scanner.export.ExportBudgetMath
import com.example.scanner.export.PdfBoxScannerExporter
import com.example.scanner.export.ScanExportFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Lightweight offline **Images → PDF** studio (zero camera permission, zero OpenCV, zero ONNX, zero OCR):
 * - Imports one or multiple photos via Android Photo Picker (`PickMultipleVisualMedia`).
 * - Manual 4-corner perspective crop (`Matrix.setPolyToPoly`) + `Original` / `Clean` filters.
 * - Multi-page batch review, reorder, delete, process-death persistence (`session.json`).
 * - Fast PDF & JPG export (`< 200 KB` preset included).
 */
@Composable
fun CameraScannerScreen(
    onOpenExportedPdf: (File, Int) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val exporter = remember(context) { PdfBoxScannerExporter(context.applicationContext) }

    var editingPageIndex by remember { mutableStateOf<Int?>(null) }
    var reviewSelectedIndex by remember { mutableIntStateOf(0) }

    var showExportSheet by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportCurrentPage by remember { mutableIntStateOf(0) }
    var exportTotalPages by remember { mutableIntStateOf(0) }
    var exportSelectedIndex by remember { mutableIntStateOf(0) }

    val capturedPages = remember { mutableStateListOf<CapturedScanPage>() }

    fun persistSessionAsync() {
        val snapshot = capturedPages.toList()
        scope.launch(Dispatchers.IO) {
            ScannerSessionPersistence.save(context, snapshot)
        }
    }

    LaunchedEffect(Unit) {
        val restored = withContext(Dispatchers.IO) {
            ScannerSessionPersistence.load(context)
        }
        if (restored.isNotEmpty() && capturedPages.isEmpty()) {
            capturedPages.addAll(restored)
            reviewSelectedIndex = restored.lastIndex
            snackbarHostState.showSnackbar("Restored ${restored.size} unsaved ${if (restored.size == 1) "page" else "pages"}")
        }
    }

    val multiPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val startSize = capturedPages.size
                var addedCount = 0
                uris.forEach { uri ->
                    val savedFile = ScannerSessionStorage.copyUriToSessionFile(context, uri)
                    if (savedFile != null) {
                        val dims = withContext(Dispatchers.IO) {
                            ScannerSessionStorage.decodeDetectionInput(savedFile, maxSampleSide = 120)
                        }
                        val w = dims?.first ?: 0
                        val h = dims?.second ?: 0
                        val quad = NormalizedQuad.fullFrame(0.02f)
                        capturedPages.add(
                            CapturedScanPage(
                                id = UUID.randomUUID().toString(),
                                originalFilePath = savedFile.absolutePath,
                                sourceWidth = w,
                                sourceHeight = h,
                                detectedQuad = quad,
                                capturedAtEpochMs = System.currentTimeMillis(),
                                fromGallery = true,
                                detectionSource = DetectionSource.NONE,
                                detectionMs = 0L,
                                cropQuad = quad,
                                adjustment = PageAdjustment(filter = ScanFilterMode.CLEAN),
                                cornersRefined = true
                            )
                        )
                        addedCount++
                    }
                }
                if (addedCount > 0) {
                    reviewSelectedIndex = startSize
                    persistSessionAsync()
                    snackbarHostState.showSnackbar(
                        if (addedCount == 1) "Added 1 photo — tap Crop & Clean to adjust"
                        else "Added $addedCount photos"
                    )
                } else {
                    snackbarHostState.showSnackbar("Could not read selected images")
                }
            }
        }
    }

    val launchGalleryPicker: () -> Unit = {
        multiPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    BackHandler {
        when {
            showExportSheet && !isExporting -> showExportSheet = false
            editingPageIndex != null -> editingPageIndex = null
            else -> onClose()
        }
    }

    val activeEditIdx = editingPageIndex
    if (activeEditIdx != null && capturedPages.isNotEmpty()) {
        ScanEditScreen(
            pages = capturedPages,
            initialPageIndex = activeEditIdx.coerceIn(0, capturedPages.lastIndex),
            onUpdatePage = { updated ->
                val idx = capturedPages.indexOfFirst { it.id == updated.id }
                if (idx >= 0) {
                    capturedPages[idx] = updated
                    persistSessionAsync()
                }
            },
            onApplyAdjustmentToAll = { adjustment ->
                for (i in capturedPages.indices) {
                    capturedPages[i] = capturedPages[i].copy(adjustment = adjustment)
                }
                persistSessionAsync()
            },
            onClose = { editingPageIndex = null },
            modifier = modifier
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        ScannerBatchReviewScreen(
            pages = capturedPages,
            initialSelectedIndex = reviewSelectedIndex,
            onAddPhotos = launchGalleryPicker,
            onEditPage = { idx ->
                reviewSelectedIndex = idx
                editingPageIndex = idx
            },
            onMovePage = { from, to ->
                if (from in capturedPages.indices && to in capturedPages.indices && from != to) {
                    val moved = capturedPages.removeAt(from)
                    capturedPages.add(to, moved)
                    reviewSelectedIndex = to
                    persistSessionAsync()
                }
            },
            onDeletePage = { pageId ->
                val idx = capturedPages.indexOfFirst { it.id == pageId }
                if (idx >= 0) {
                    val removed = capturedPages.removeAt(idx)
                    File(removed.originalFilePath).delete()
                    persistSessionAsync()
                }
            },
            onOpenExport = { selIdx ->
                exportSelectedIndex = selIdx
                showExportSheet = true
            },
            onBack = onClose
        )

        if (showExportSheet) {
            val lowStorage = remember(showExportSheet) {
                !ScannerSessionPersistence.hasSufficientStorage(context)
            }
            ScannerExportSheet(
                pageCount = capturedPages.size,
                lowStorageWarning = lowStorage,
                isExporting = isExporting,
                exportCurrentPage = exportCurrentPage,
                exportTotalPages = exportTotalPages,
                onExport = { rawName, format, preset, exportAllJpg ->
                    if (isExporting) return@ScannerExportSheet
                    scope.launch {
                        isExporting = true
                        exportCurrentPage = 0
                        exportTotalPages = capturedPages.size
                        try {
                            val pagesSnapshot = capturedPages.toList()
                            if (format == ScanExportFormat.PDF) {
                                val pdfFile = exporter.exportCapturedPagesToPdf(
                                    pages = pagesSnapshot,
                                    preset = preset,
                                    baseName = rawName,
                                    onProgress = { cur, tot ->
                                        exportCurrentPage = cur
                                        exportTotalPages = tot
                                    }
                                )
                                val pageCount = pagesSnapshot.size
                                withContext(Dispatchers.IO) {
                                    ScannerSessionPersistence.clearSessionFiles(context, pagesSnapshot)
                                }
                                capturedPages.clear()
                                isExporting = false
                                showExportSheet = false
                                onOpenExportedPdf(pdfFile, pageCount)
                            } else {
                                val targets = if (exportAllJpg) {
                                    pagesSnapshot
                                } else {
                                    listOfNotNull(pagesSnapshot.getOrNull(exportSelectedIndex))
                                }
                                exportTotalPages = targets.size
                                val savedFiles = exporter.exportAllPagesToJpeg(
                                    pages = targets,
                                    preset = preset,
                                    baseName = rawName,
                                    onProgress = { cur, tot ->
                                        exportCurrentPage = cur
                                        exportTotalPages = tot
                                    }
                                )
                                val totalBytes = savedFiles.sumOf { it.length() }
                                isExporting = false
                                showExportSheet = false
                                snackbarHostState.showSnackbar(
                                    "Saved ${savedFiles.size} JPG${if (savedFiles.size == 1) "" else "s"} (${ExportBudgetMath.formatByteSize(totalBytes)})"
                                )
                            }
                        } catch (t: Throwable) {
                            isExporting = false
                            Log.e("PhotoToPdfStudio", "Export failed: ${t.message}", t)
                            snackbarHostState.showSnackbar("Export failed: ${t.message ?: "check storage space"}")
                        }
                    }
                },
                onDismiss = { if (!isExporting) showExportSheet = false }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 120.dp, start = 20.dp, end = 20.dp)
        )
    }
}
