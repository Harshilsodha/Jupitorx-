package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.PdfPageSizePt
import com.example.data.pdf.PdfSavedSignaturesStore
import com.example.data.pdf.PdfSignBitmapHelper
import com.example.data.pdf.PdfSignGeometry
import com.example.data.pdf.PdfToolsEngine
import com.example.data.pdf.PlacedSignature
import com.example.data.pdf.SignatureAsset
import com.example.data.pdf.SignatureTransform
import com.example.ui.screens.pdftools.PdfSignSessionState
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfSignPrecisionTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    @Test
    fun `placement matrix preserves dimensions and orthogonality across rotations and non-zero cropbox`() {
        val llx = 36f
        val lly = 48f
        val cropW = 500f
        val cropH = 700f
        val transform = SignatureTransform(
            xPt = 100f,
            yPt = 150f,
            widthPt = 160f,
            heightPt = 64f,
            rotationDeg = 27f
        )

        listOf(0, 90, 180, 270).forEach { pageRot ->
            val m = PdfSignGeometry.computeExactRotatedPlacementMatrix(
                transform = transform,
                lowerLeftX = llx,
                lowerLeftY = lly,
                cropWidth = cropW,
                cropHeight = cropH,
                pageRotationDeg = pageRot
            )
            val widthLen = hypot(m[0], m[1])
            val heightLen = hypot(m[2], m[3])
            val dot = m[0] * m[2] + m[1] * m[3]

            assertEquals("rot=$pageRot width", transform.widthPt, widthLen, 0.05f)
            assertEquals("rot=$pageRot height", transform.heightPt, heightLen, 0.05f)
            assertEquals("rot=$pageRot orthogonality", 0f, dot, 0.5f)
        }
    }

    @Test
    fun `scaleKeepingAspect keeps aspect ratio locked and preserves center`() {
        val page = PdfPageSizePt.A4
        val start = PdfSignGeometry.centerTransform(page, aspectRatio = 2.5f)
        val startRatio = start.widthPt / start.heightPt
        val startCx = start.xPt + start.widthPt * 0.5f
        val startCy = start.yPt + start.heightPt * 0.5f

        val larger = PdfSignGeometry.scaleKeepingAspect(start, 1.05f, page)
        val smaller = PdfSignGeometry.scaleKeepingAspect(larger, 0.95f, page)

        assertEquals(startRatio, larger.widthPt / larger.heightPt, 0.01f)
        assertEquals(startRatio, smaller.widthPt / smaller.heightPt, 0.01f)
        assertEquals(startCx, larger.xPt + larger.widthPt * 0.5f, 0.05f)
        assertEquals(startCy, larger.yPt + larger.heightPt * 0.5f, 0.05f)
    }

    @Test
    fun `snapToGuides snaps to page center and standard margin`() {
        val page = PdfPageSizePt(600f, 800f)
        val centered = SignatureTransform(xPt = 204f, yPt = 365f, widthPt = 200f, heightPt = 70f)
        val (snappedCenter, centerGuides) = PdfSignGeometry.snapToGuides(centered, page)
        assertEquals(200f, snappedCenter.xPt, 0.01f)
        assertEquals(365f, snappedCenter.yPt, 0.01f)
        assertEquals(300f, centerGuides.verticalXPt ?: -1f, 0.01f)
        assertEquals(400f, centerGuides.horizontalYPt ?: -1f, 0.01f)

        val nearLeftMargin = SignatureTransform(xPt = 39f, yPt = 120f, widthPt = 120f, heightPt = 48f)
        val (snappedMargin, marginGuides) = PdfSignGeometry.snapToGuides(nearLeftMargin, page)
        assertEquals(PdfSignGeometry.DEFAULT_MARGIN_PT, snappedMargin.xPt, 0.01f)
        assertEquals(PdfSignGeometry.DEFAULT_MARGIN_PT, marginGuides.verticalXPt ?: -1f, 0.01f)
    }

    @Test
    fun `session state supports normal and fine steps, undo redo, page changes, and apply all`() {
        val tmpPng = File(context.cacheDir, "session_test_sig.png").apply { writeBytes(byteArrayOf(1)) }
        try {
            val session = PdfSignSessionState(totalPages = 4, initialPageIndex = 1)
            session.setPageSizePt(PdfPageSizePt.A4)
            session.loadNewSignatureAsset(SignatureAsset(pngFile = tmpPng, widthPx = 400, heightPx = 160))

            val initial = session.activeTransform!!
            session.moveByPt(dxPt = session.activeStepPt, dyPt = 0f)
            assertEquals(initial.xPt + 1.0f, session.activeTransform!!.xPt, 0.001f)

            session.fineMode = true
            assertEquals(0.1f, session.activeStepPt, 0.0001f)
            session.moveByPt(dxPt = 0f, dyPt = session.activeStepPt)
            assertEquals(initial.yPt + 0.1f, session.activeTransform!!.yPt, 0.001f)

            // Switching pages must not lose the active draft signature
            session.setCurrentPage(3)
            assertEquals(3, session.currentPageIndex)
            assertNotNull(session.activeTransform)

            // Apply to page 4 (index 3) and verify undo/redo
            session.applyToCurrentPage()
            assertEquals(1, session.placedSignatures.size)
            assertEquals(3, session.placedSignatures.first().pageIndex)
            assertTrue(session.canUndo)

            session.undo()
            assertEquals(0, session.placedSignatures.size)
            assertNotNull(session.activeTransform)
            assertTrue(session.canRedo)

            session.redo()
            assertEquals(1, session.placedSignatures.size)

            // Select and apply to all pages
            val placedId = session.placedSignatures.first().id
            session.selectPlacedSignature(placedId)
            session.rotateByDeg(90f)
            assertEquals(90f, session.selectedTransformOrNull()!!.rotationDeg, 0.01f)

            session.applyToAllPages()
            assertEquals(4, session.placedSignatures.size)
            assertEquals(setOf(0, 1, 2, 3), session.placedSignatures.map { it.pageIndex }.toSet())
            assertEquals(4, session.buildPlacementsForSave().size)

            // Delete one placement cleanly
            session.setCurrentPage(2)
            val page2Sig = session.placementsForCurrentPage.first()
            session.selectPlacedSignature(page2Sig.id)
            session.deleteActiveOrSelected()
            assertEquals(3, session.placedSignatures.size)
            assertFalse(session.placedSignatures.any { it.pageIndex == 2 })
        } finally {
            tmpPng.delete()
        }
    }

    @Test
    fun `removeWhiteBackground clears white paper while keeping dark and blue ink opaque`() {
        val bmp = Bitmap.createBitmap(4, 1, Bitmap.Config.ARGB_8888)
        bmp.setPixel(0, 0, Color.rgb(255, 255, 255)) // pure white paper
        bmp.setPixel(1, 0, Color.rgb(232, 232, 230)) // off-white paper
        bmp.setPixel(2, 0, Color.rgb(15, 23, 42))    // dark ink
        bmp.setPixel(3, 0, Color.rgb(29, 78, 216))   // royal blue ink

        val out = PdfSignBitmapHelper.removeWhiteBackground(bmp)
        assertEquals(0, Color.alpha(out.getPixel(0, 0)))
        assertEquals(0, Color.alpha(out.getPixel(1, 0)))
        assertEquals(255, Color.alpha(out.getPixel(2, 0)))
        assertEquals(255, Color.alpha(out.getPixel(3, 0)))
    }

    @Test
    fun `session controls support opacity, width fraction, reset, and duplicate`() {
        val tmpPng = File(context.cacheDir, "session_ctrl_sig.png").apply { writeBytes(byteArrayOf(1)) }
        try {
            val session = PdfSignSessionState(totalPages = 3, initialPageIndex = 0)
            session.setPageSizePt(PdfPageSizePt.A4)
            session.loadNewSignatureAsset(SignatureAsset(pngFile = tmpPng, widthPx = 400, heightPx = 160))

            session.setWidthFraction(0.55f, recordUndo = true)
            session.setRotationDeg(22f, recordUndo = true)
            session.setOpacity(0.65f, recordUndo = true)
            val adjusted = session.selectedTransformOrNull()!!
            assertEquals(PdfPageSizePt.A4.widthPt * 0.55f, adjusted.widthPt, 0.5f)
            assertEquals(22f, adjusted.rotationDeg, 0.01f)
            assertEquals(0.65f, adjusted.opacity, 0.01f)

            session.duplicateSelectedOnCurrentPage()
            assertEquals(2, session.placementsForCurrentPage.size)

            session.resetSelectedTransform()
            val reset = session.selectedTransformOrNull()!!
            assertEquals(0f, reset.rotationDeg, 0.01f)
            assertEquals(1f, reset.opacity, 0.01f)
        } finally {
            tmpPng.delete()
        }
    }

    @Test
    fun `cropBitmap trims normalized bounds cleanly`() {
        val src = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val cropped = PdfSignBitmapHelper.cropBitmap(src, 0.1f, 0.25f, 0.9f, 0.75f)
        assertEquals(80, cropped.width)
        assertEquals(40, cropped.height)
    }

    @Test
    fun `saved signatures store persists, orders newest-first, and deletes cleanly`() = runBlocking {
        val dir = File(context.cacheDir, "sig_store_test").apply { mkdirs() }
        val f1 = File(dir, "one.png")
        val f2 = File(dir, "two.png")
        val b1 = Bitmap.createBitmap(160, 64, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(200, 80, Bitmap.Config.ARGB_8888)
        FileOutputStream(f1).use { b1.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(f2).use { b2.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val persisted1 = PdfSavedSignaturesStore.persistSignature(
            context, SignatureAsset(pngFile = f1, widthPx = 160, heightPx = 64), "draw"
        )
        Thread.sleep(25)
        val persisted2 = PdfSavedSignaturesStore.persistSignature(
            context, SignatureAsset(pngFile = f2, widthPx = 200, heightPx = 80), "gallery"
        )
        try {
            val loaded = PdfSavedSignaturesStore.loadSavedSignatures(context)
            assertTrue("Expected both saved signatures", loaded.size >= 2)
            assertEquals(persisted2.pngFile.absolutePath, loaded.first().pngFile.absolutePath)
            assertEquals(200, loaded.first().widthPx)
            assertEquals(80, loaded.first().heightPx)

            assertTrue(PdfSavedSignaturesStore.deleteSignature(persisted2))
            val afterDelete = PdfSavedSignaturesStore.loadSavedSignatures(context)
            assertFalse(afterDelete.any { it.pngFile.absolutePath == persisted2.pngFile.absolutePath })
            assertTrue(afterDelete.any { it.pngFile.absolutePath == persisted1.pngFile.absolutePath })
        } finally {
            PdfSavedSignaturesStore.deleteSignature(persisted1)
            PdfSavedSignaturesStore.deleteSignature(persisted2)
            f1.delete()
            f2.delete()
            dir.delete()
        }
    }

    @Test
    fun `saveSignedPdfExact stamps rotated and cropbox pages and preserves original`() = runBlocking {
        val src = File(context.cacheDir, "sign_exact_src.pdf").apply { delete() }
        val sigPng = File(context.cacheDir, "sign_exact_sig.png").apply { delete() }

        PDDocument().use { doc ->
            val p1 = PDPage(PDRectangle(20f, 30f, 560f, 780f))
            val p2 = PDPage(PDRectangle.A4).apply { rotation = 90 }
            doc.addPage(p1)
            doc.addPage(p2)
            doc.save(src)
        }
        val originalBytes = src.readBytes()

        val sigBmp = Bitmap.createBitmap(200, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.TRANSPARENT)
            for (x in 20..180) {
                setPixel(x, 40, Color.rgb(15, 23, 42))
            }
        }
        FileOutputStream(sigPng).use { fos ->
            sigBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        PdfSignBitmapHelper.putCachedBitmap(sigPng.absolutePath, sigBmp)

        val placements = listOf(
            PlacedSignature(
                pageIndex = 0,
                pngFilePath = sigPng.absolutePath,
                aspectRatio = 2.5f,
                transform = SignatureTransform(xPt = 80f, yPt = 120f, widthPt = 160f, heightPt = 64f, rotationDeg = 0f)
            ),
            PlacedSignature(
                pageIndex = 1,
                pngFilePath = sigPng.absolutePath,
                aspectRatio = 2.5f,
                transform = SignatureTransform(xPt = 200f, yPt = 150f, widthPt = 150f, heightPt = 60f, rotationDeg = 15f)
            )
        )

        val result = PdfToolsEngine.saveSignedPdfExact(
            context = context,
            sourceUri = Uri.fromFile(src),
            placements = placements,
            outputName = "sign_exact_out",
            verifyWithRenderer = false // PdfRenderer is not implemented in Robolectric JVM
        )
        assertTrue("saveSignedPdfExact failed: ${result.exceptionOrNull()}", result.isSuccess)
        val out = result.getOrThrow()
        try {
            assertTrue("Original PDF must remain unchanged", originalBytes.contentEquals(src.readBytes()))
            assertEquals(2, out.pageCount)
            assertTrue(out.sizeBytes > 0L)
            PDDocument.load(out.file).use { signedDoc ->
                assertEquals(2, signedDoc.numberOfPages)
                val p0XObjs = signedDoc.getPage(0).resources.xObjectNames.toList()
                val p1XObjs = signedDoc.getPage(1).resources.xObjectNames.toList()
                assertTrue("Page 1 should contain signature XObject", p0XObjs.isNotEmpty())
                assertTrue("Page 2 should contain signature XObject", p1XObjs.isNotEmpty())
                val obj0 = signedDoc.getPage(0).resources.getXObject(p0XObjs.first()).cosObject
                val obj1 = signedDoc.getPage(1).resources.getXObject(p1XObjs.first()).cosObject
                assertTrue("Same signature PNG should reuse one PDImageXObject across pages", obj0 === obj1)
            }
        } finally {
            out.file.delete()
            src.delete()
            sigPng.delete()
        }
    }
}
