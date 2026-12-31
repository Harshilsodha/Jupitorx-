package com.example.ui.screens.pdftools

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.pdf.PdfPageSizePt
import com.example.data.pdf.PdfSignGeometry
import com.example.data.pdf.PlacedSignature
import com.example.data.pdf.SignatureAsset
import com.example.data.pdf.SignatureTransform
import com.example.data.pdf.SnapGuides

@Immutable
private data class SignHistorySnapshot(
    val activeTransform: SignatureTransform?,
    val placedSignatures: List<PlacedSignature>,
    val selectedPlacedId: String?
)

/**
 * Lightweight state holder for precision PDF signature placement.
 * Updating [activeTransform] or [snapGuides] only redraws the lightweight overlay
 * without re-rendering the underlying PDF page bitmap.
 */
@Stable
class PdfSignSessionState(
    val totalPages: Int,
    initialPageIndex: Int
) {
    var currentPageIndex by mutableIntStateOf(initialPageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
        private set

    var activeAsset by mutableStateOf<SignatureAsset?>(null)
        private set

    /** Uncommitted movable signature object centered on the visible page area. */
    var activeTransform by mutableStateOf<SignatureTransform?>(null)
        private set

    /** Committed placements across all pages (kept editable until Save / Done). */
    var placedSignatures by mutableStateOf<List<PlacedSignature>>(emptyList())
        private set

    var selectedPlacedId by mutableStateOf<String?>(null)
        private set

    var currentPageSizePt by mutableStateOf(PdfPageSizePt.A4)
        private set

    var fineMode by mutableStateOf(false)
    var snapEnabled by mutableStateOf(true)
    var snapGuides by mutableStateOf(SnapGuides())
        private set

    private val undoStack = ArrayDeque<SignHistorySnapshot>()
    private val redoStack = ArrayDeque<SignHistorySnapshot>()

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    // Cached reference size & anchor so drag/arrow operations run smoothly without snap-trapping or drift
    private var lastTransformUpdateWasRepeat = false
    private var currentZoomScale by mutableFloatStateOf(1f)
    private var dragAnchorTransform: SignatureTransform? = null

    val activeStepPt: Float
        get() = if (fineMode) 0.1f else 1.0f

    val hasAnyPlacementToSave: Boolean
        get() = placedSignatures.isNotEmpty() || (activeAsset != null && activeTransform != null)

    val placementsForCurrentPage: List<PlacedSignature>
        get() = placedSignatures.filter { it.pageIndex == currentPageIndex }

    fun setPageSizePt(size: PdfPageSizePt) {
        currentPageSizePt = size
        val t = activeTransform
        if (t != null) {
            activeTransform = PdfSignGeometry.clampToPage(t, size)
        }
    }

    fun setCurrentPage(pageIndex: Int) {
        val clamped = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (clamped == currentPageIndex) return
        currentPageIndex = clamped
        selectedPlacedId = null
        dragAnchorTransform = null
        snapGuides = SnapGuides()
    }

    fun loadNewSignatureAsset(asset: SignatureAsset) {
        pushUndoSnapshot()
        activeAsset = asset
        selectedPlacedId = null
        dragAnchorTransform = null
        activeTransform = PdfSignGeometry.centerTransform(
            pageSize = currentPageSizePt,
            aspectRatio = asset.aspectRatio
        )
        snapGuides = SnapGuides()
    }

    fun selectPlacedSignature(id: String) {
        placedSignatures.firstOrNull { it.id == id && it.pageIndex == currentPageIndex }
            ?: return
        selectedPlacedId = id
        dragAnchorTransform = null
        snapGuides = SnapGuides()
    }

    fun clearSelection() {
        selectedPlacedId = null
        dragAnchorTransform = null
        snapGuides = SnapGuides()
    }

    fun updateActiveZoom(scale: Float) {
        currentZoomScale = scale.coerceIn(1f, 4f)
    }

    /**
     * Records an undo checkpoint once at the start of a continuous drag or button hold.
     */
    fun beginGestureEdit() {
        if (!lastTransformUpdateWasRepeat) {
            pushUndoSnapshot()
            lastTransformUpdateWasRepeat = true
        }
        dragAnchorTransform = selectedTransformOrNull()
    }

    /** Updates the drag anchor to the current transform (e.g. after a pinch-zoom transition). */
    fun rebaseDragAnchor() {
        dragAnchorTransform = selectedTransformOrNull()
    }

    fun endGestureEdit() {
        lastTransformUpdateWasRepeat = false
        dragAnchorTransform = null
        snapGuides = SnapGuides()
    }

    /**
     * Moves the currently selected signature (draft or selected placed item) by exact PDF points.
     * Arrow nudges never snap back to margins/center so the signature never gets stuck.
     */
    fun moveByPt(dxPt: Float, dyPt: Float, recordUndo: Boolean = true) {
        if (recordUndo && !lastTransformUpdateWasRepeat) {
            pushUndoSnapshot()
        }
        val pageSize = currentPageSizePt
        snapGuides = SnapGuides()
        updateSelectedTransform { current ->
            PdfSignGeometry.clampToPage(
                current.copy(xPt = current.xPt + dxPt, yPt = current.yPt + dyPt),
                pageSize
            )
        }
    }

    /**
     * Moves smoothly during finger drag using total delta from the gesture's unrotated
     * anchor transform so snap guides never trap the signature or corrupt either axis.
     */
    fun dragByTotalDeltaPt(totalDxPt: Float, totalDyPt: Float) {
        val anchor = dragAnchorTransform ?: selectedTransformOrNull() ?: return
        val pageSize = currentPageSizePt
        val raw = PdfSignGeometry.clampToPage(
            anchor.copy(
                xPt = anchor.xPt + totalDxPt,
                yPt = anchor.yPt + totalDyPt
            ),
            pageSize
        )
        updateSelectedTransform {
            if (snapEnabled) {
                val (snapped, guides) = PdfSignGeometry.snapToGuides(raw, pageSize)
                snapGuides = guides
                snapped
            } else {
                snapGuides = SnapGuides()
                raw
            }
        }
    }

    /**
     * Moves smoothly during finger drag with optional snap-to-margin / snap-to-center guides.
     */
    fun dragByPt(dxPt: Float, dyPt: Float) {
        val base = dragAnchorTransform ?: selectedTransformOrNull() ?: return
        val pageSize = currentPageSizePt
        val raw = PdfSignGeometry.clampToPage(
            base.copy(xPt = base.xPt + dxPt, yPt = base.yPt + dyPt),
            pageSize
        )
        dragAnchorTransform = raw
        updateSelectedTransform {
            if (snapEnabled) {
                val (snapped, guides) = PdfSignGeometry.snapToGuides(raw, pageSize)
                snapGuides = guides
                snapped
            } else {
                snapGuides = SnapGuides()
                raw
            }
        }
    }

    fun scaleByFactor(factor: Float, recordUndo: Boolean = true) {
        if (recordUndo && !lastTransformUpdateWasRepeat) {
            pushUndoSnapshot()
        }
        val pageSize = currentPageSizePt
        updateSelectedTransform { current ->
            PdfSignGeometry.scaleKeepingAspect(current, factor, pageSize)
        }
    }

    fun rotateByDeg(deltaDeg: Float, recordUndo: Boolean = true) {
        if (recordUndo && !lastTransformUpdateWasRepeat) {
            pushUndoSnapshot()
        }
        val pageSize = currentPageSizePt
        updateSelectedTransform { current ->
            PdfSignGeometry.clampToPage(
                current.copy(rotationDeg = PdfSignGeometry.normalizeAngle180(current.rotationDeg + deltaDeg)),
                pageSize
            )
        }
    }

    fun centerOnPage() {
        val asset = activeAsset ?: return
        pushUndoSnapshot()
        val current = selectedTransformOrNull()
        val ratio = if (current != null && current.heightPt > 0f) {
            current.widthPt / current.heightPt
        } else {
            asset.aspectRatio
        }
        val targetW = current?.widthPt ?: (currentPageSizePt.widthPt * 0.34f)
        val targetH = targetW / ratio.coerceIn(0.4f, 6.0f)
        updateSelectedTransform {
            PdfSignGeometry.clampToPage(
                it.copy(
                    xPt = (currentPageSizePt.widthPt - targetW) * 0.5f,
                    yPt = (currentPageSizePt.heightPt - targetH) * 0.5f,
                    widthPt = targetW,
                    heightPt = targetH
                ),
                currentPageSizePt
            )
        }
        snapGuides = SnapGuides(
            verticalXPt = currentPageSizePt.widthPt * 0.5f,
            horizontalYPt = currentPageSizePt.heightPt * 0.5f
        )
    }

    /** Sets signature width as a percentage of the page width (15%..100%) while locking aspect ratio. */
    fun setWidthFraction(fraction: Float, recordUndo: Boolean = false) {
        if (recordUndo && !lastTransformUpdateWasRepeat) pushUndoSnapshot()
        val pageSize = currentPageSizePt
        updateSelectedTransform { current ->
            val targetW = (pageSize.widthPt * fraction.coerceIn(0.08f, 0.92f))
                .coerceAtLeast(PdfSignGeometry.MIN_WIDTH_PT)
            val factor = targetW / current.widthPt.coerceAtLeast(1f)
            PdfSignGeometry.scaleKeepingAspect(current, factor, pageSize)
        }
    }

    /** Sets signature rotation angle directly (-180°..180°). */
    fun setRotationDeg(angleDeg: Float, recordUndo: Boolean = false) {
        if (recordUndo && !lastTransformUpdateWasRepeat) pushUndoSnapshot()
        val pageSize = currentPageSizePt
        updateSelectedTransform { current ->
            PdfSignGeometry.clampToPage(
                current.copy(rotationDeg = PdfSignGeometry.normalizeAngle180(angleDeg)),
                pageSize
            )
        }
    }

    /** Sets signature opacity (0.1..1.0) so it previews live and writes into the saved PDF. */
    fun setOpacity(opacity: Float, recordUndo: Boolean = false) {
        if (recordUndo && !lastTransformUpdateWasRepeat) pushUndoSnapshot()
        updateSelectedTransform { current ->
            current.copy(opacity = opacity.coerceIn(0.1f, 1f))
        }
    }

    /** Resets the selected or active signature back to centered default size, 0° rotation, 100% opacity. */
    fun resetSelectedTransform() {
        val asset = activeAsset ?: return
        val current = selectedTransformOrNull() ?: return
        pushUndoSnapshot()
        val ratio = if (current.heightPt > 0f) current.widthPt / current.heightPt else asset.aspectRatio
        updateSelectedTransform {
            PdfSignGeometry.centerTransform(
                pageSize = currentPageSizePt,
                aspectRatio = ratio,
                initialWidthFraction = 0.34f
            ).copy(opacity = 1f)
        }
        snapGuides = SnapGuides()
    }

    /** Duplicates the currently selected/active signature slightly offset on the current page. */
    fun duplicateSelectedOnCurrentPage() {
        val selId = selectedPlacedId
        val sourcePlaced = selId?.let { id -> placedSignatures.firstOrNull { it.id == id } }
        val asset = activeAsset
        val basePath = sourcePlaced?.pngFilePath ?: asset?.pngFile?.absolutePath ?: return
        val baseRatio = sourcePlaced?.aspectRatio ?: asset?.aspectRatio ?: 2.4f
        val baseTransform = sourcePlaced?.transform ?: activeTransform ?: return
        pushUndoSnapshot()
        val committed = if (sourcePlaced == null && activeTransform != null) {
            listOf(
                PlacedSignature(
                    pageIndex = currentPageIndex,
                    pngFilePath = basePath,
                    aspectRatio = baseRatio,
                    transform = activeTransform!!
                )
            )
        } else {
            emptyList()
        }
        val offsetTransform = PdfSignGeometry.clampToPage(
            baseTransform.copy(xPt = baseTransform.xPt + 18f, yPt = baseTransform.yPt + 18f),
            currentPageSizePt
        )
        val copy = PlacedSignature(
            pageIndex = currentPageIndex,
            pngFilePath = basePath,
            aspectRatio = baseRatio,
            transform = offsetTransform
        )
        placedSignatures = placedSignatures + committed + copy
        activeTransform = null
        selectedPlacedId = copy.id
        snapGuides = SnapGuides()
    }

    /**
     * Commits the current draft signature onto [currentPageIndex] while keeping it editable.
     */
    fun applyToCurrentPage() {
        val asset = activeAsset ?: return
        val t = activeTransform ?: return
        pushUndoSnapshot()
        val placed = PlacedSignature(
            pageIndex = currentPageIndex,
            pngFilePath = asset.pngFile.absolutePath,
            aspectRatio = asset.aspectRatio,
            transform = t
        )
        placedSignatures = placedSignatures + placed
        selectedPlacedId = placed.id
        activeTransform = null
        snapGuides = SnapGuides()
    }

    /**
     * Applies the active (or selected) signature at the same PDF-point coordinates to every page.
     */
    fun applyToAllPages() {
        val asset = activeAsset ?: return
        val t = selectedTransformOrNull() ?: return
        pushUndoSnapshot()
        val allPages = (0 until totalPages).map { idx ->
            PlacedSignature(
                pageIndex = idx,
                pngFilePath = asset.pngFile.absolutePath,
                aspectRatio = asset.aspectRatio,
                transform = t
            )
        }
        // Keep existing placements on other signatures; add current asset across all pages cleanly
        placedSignatures = placedSignatures.filterNot { it.pngFilePath == asset.pngFile.absolutePath } + allPages
        selectedPlacedId = placedSignatures.firstOrNull { it.pageIndex == currentPageIndex }?.id
        activeTransform = null
        snapGuides = SnapGuides()
    }

    fun deleteActiveOrSelected() {
        val selId = selectedPlacedId
        if (selId != null) {
            pushUndoSnapshot()
            placedSignatures = placedSignatures.filterNot { it.id == selId }
            selectedPlacedId = null
            snapGuides = SnapGuides()
        } else if (activeTransform != null) {
            pushUndoSnapshot()
            activeTransform = null
            snapGuides = SnapGuides()
        }
    }

    /**
     * Returns all placements to write into the PDF, including the active uncommitted draft if present.
     */
    fun buildPlacementsForSave(): List<PlacedSignature> {
        val result = placedSignatures.toMutableList()
        val asset = activeAsset
        val draft = activeTransform
        if (asset != null && draft != null) {
            result.add(
                PlacedSignature(
                    pageIndex = currentPageIndex,
                    pngFilePath = asset.pngFile.absolutePath,
                    aspectRatio = asset.aspectRatio,
                    transform = draft
                )
            )
        }
        return result
    }

    fun selectedTransformOrNull(): SignatureTransform? {
        val selId = selectedPlacedId
        if (selId != null) {
            placedSignatures.firstOrNull { it.id == selId }?.let { return it.transform }
        }
        return activeTransform
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(captureSnapshot())
        restoreSnapshot(undoStack.removeLast())
        syncHistoryFlags()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(captureSnapshot())
        restoreSnapshot(redoStack.removeLast())
        syncHistoryFlags()
    }

    private fun updateSelectedTransform(block: (SignatureTransform) -> SignatureTransform) {
        val selId = selectedPlacedId
        if (selId != null) {
            val idx = placedSignatures.indexOfFirst { it.id == selId }
            if (idx >= 0) {
                val item = placedSignatures[idx]
                val next = block(item.transform)
                placedSignatures = placedSignatures.toMutableList().apply {
                    this[idx] = item.copy(transform = next)
                }
                return
            }
        }
        val draft = activeTransform ?: return
        activeTransform = block(draft)
    }

    private fun captureSnapshot(): SignHistorySnapshot = SignHistorySnapshot(
        activeTransform = activeTransform,
        placedSignatures = placedSignatures,
        selectedPlacedId = selectedPlacedId
    )

    private fun restoreSnapshot(snapshot: SignHistorySnapshot) {
        activeTransform = snapshot.activeTransform
        placedSignatures = snapshot.placedSignatures
        selectedPlacedId = snapshot.selectedPlacedId
        snapGuides = SnapGuides()
    }

    private fun pushUndoSnapshot() {
        if (undoStack.size >= 40) {
            undoStack.removeFirst()
        }
        undoStack.addLast(captureSnapshot())
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }
}
