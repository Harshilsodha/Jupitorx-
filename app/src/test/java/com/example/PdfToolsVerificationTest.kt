package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.OrganisePageSpec
import com.example.data.pdf.PdfCompressionLevel
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolsEngine
import com.example.data.pdf.SignatureSpec
import com.example.data.pdf.WatermarkPosition
import com.example.data.pdf.WatermarkSpec
import com.example.ui.screens.pdftools.PdfToolType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfToolsVerificationTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    private fun createSamplePdf(name: String, pageCount: Int, rotateSecond: Boolean = false): File {
        val file = File(context.cacheDir, name).apply { delete() }
        PDDocument().use { doc ->
            repeat(pageCount) { idx ->
                val page = PDPage(PDRectangle.A4)
                if (rotateSecond && idx == 1) {
                    page.rotation = 90
                }
                doc.addPage(page)
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun `all pdf tools are marked ready`() {
        PdfToolType.entries.forEach { tool ->
            assertTrue("Expected tool ${tool.name} to have isReady = true", tool.isReady)
        }
    }

    @Test
    fun `lockPdf decryptPdfToTempFile and unlockPdf work with AES-256`() = runBlocking {
        val src = createSamplePdf("verify_lock_src.pdf", pageCount = 2)
        val originalBytes = src.readBytes()

        val lockRes = PdfToolsEngine.lockPdf(
            context = context,
            sourceUri = Uri.fromFile(src),
            password = "MySecretPassword123",
            outputName = "verify_locked_out"
        )
        assertTrue("lockPdf failed: ${lockRes.exceptionOrNull()}", lockRes.isSuccess)
        val lockedOut = lockRes.getOrThrow()

        try {
            assertTrue(originalBytes.contentEquals(src.readBytes()))
            assertTrue("Expected encrypted PDF to be detected", PdfToolsEngine.isPdfEncrypted(context, Uri.fromFile(lockedOut.file)))
            assertFalse("Expected plain PDF not to be detected as encrypted", PdfToolsEngine.isPdfEncrypted(context, Uri.fromFile(src)))

            // Wrong password must fail cleanly with isLocked = true
            val wrongRes = PdfToolsEngine.decryptPdfToTempFile(
                context = context,
                sourceUri = Uri.fromFile(lockedOut.file),
                password = "wrong_password"
            )
            assertTrue(wrongRes.isFailure)
            val wrongErr = wrongRes.exceptionOrNull() as? PdfToolException
            assertTrue("Expected PdfToolException with isLocked=true", wrongErr?.isLocked == true)

            // Right password decrypts to a readable temp file without modifying original locked file
            val sessionRes = PdfToolsEngine.decryptPdfToTempFile(
                context = context,
                sourceUri = Uri.fromFile(lockedOut.file),
                password = "MySecretPassword123"
            )
            assertTrue("decryptPdfToTempFile failed: ${sessionRes.exceptionOrNull()}", sessionRes.isSuccess)
            val session = sessionRes.getOrThrow()
            try {
                assertEquals(2, session.pageCount)
                assertTrue(session.tempFile.exists())
                PDDocument.load(session.tempFile).use { dec ->
                    assertFalse(dec.isEncrypted)
                    assertEquals(2, dec.numberOfPages)
                }
            } finally {
                session.tempFile.delete()
            }

            // Permanent unlock produces an unencrypted copy
            val unlockRes = PdfToolsEngine.unlockPdf(
                context = context,
                sourceUri = Uri.fromFile(lockedOut.file),
                password = "MySecretPassword123",
                outputName = "verify_unlocked_out"
            )
            assertTrue("unlockPdf failed: ${unlockRes.exceptionOrNull()}", unlockRes.isSuccess)
            val unlockedOut = unlockRes.getOrThrow()
            try {
                PDDocument.load(unlockedOut.file).use { dec ->
                    assertFalse(dec.isEncrypted)
                    assertEquals(2, dec.numberOfPages)
                }
            } finally {
                unlockedOut.file.delete()
            }
        } finally {
            lockedOut.file.delete()
            src.delete()
        }
    }

    @Test
    fun `watermarkPdf stamps center tiled and unicode watermarks cleanly`() = runBlocking {
        val src = createSamplePdf("verify_wm_src.pdf", pageCount = 3, rotateSecond = true)
        val originalBytes = src.readBytes()

        val centerRes = PdfToolsEngine.watermarkPdf(
            context = context,
            sourceUri = Uri.fromFile(src),
            spec = WatermarkSpec(
                text = "CONFIDENTIAL • જ્યુપિટર",
                colorArgb = 0xFFDC2626.toInt(),
                opacity = 0.25f,
                fontSizePt = 42f,
                rotationDeg = -35f,
                position = WatermarkPosition.CENTER,
                pages1Indexed = listOf(1, 2)
            ),
            outputName = "verify_wm_center"
        )
        assertTrue("watermarkPdf (center) failed: ${centerRes.exceptionOrNull()}", centerRes.isSuccess)
        val centerOut = centerRes.getOrThrow()

        val tiledRes = PdfToolsEngine.watermarkPdf(
            context = context,
            sourceUri = Uri.fromFile(src),
            spec = WatermarkSpec(
                text = "DRAFT",
                colorArgb = 0xFF64748B.toInt(),
                opacity = 0.18f,
                fontSizePt = 30f,
                rotationDeg = -30f,
                position = WatermarkPosition.TILED,
                pages1Indexed = listOf(1, 2, 3)
            ),
            outputName = "verify_wm_tiled"
        )
        assertTrue("watermarkPdf (tiled) failed: ${tiledRes.exceptionOrNull()}", tiledRes.isSuccess)
        val tiledOut = tiledRes.getOrThrow()

        try {
            assertTrue(originalBytes.contentEquals(src.readBytes()))
            assertTrue(centerOut.sizeBytes > originalBytes.size.toLong())
            assertTrue(tiledOut.sizeBytes > originalBytes.size.toLong())
            PDDocument.load(centerOut.file).use { assertEquals(3, it.numberOfPages) }
            PDDocument.load(tiledOut.file).use { assertEquals(3, it.numberOfPages) }
        } finally {
            centerOut.file.delete()
            tiledOut.file.delete()
            src.delete()
        }
    }

    @Test
    fun `signPdf stamps drawn and typed signatures cleanly`() = runBlocking {
        val src = createSamplePdf("verify_sign_src.pdf", pageCount = 2, rotateSecond = true)
        val originalBytes = src.readBytes()

        val drawnRes = PdfToolsEngine.signPdf(
            context = context,
            sourceUri = Uri.fromFile(src),
            spec = SignatureSpec(
                strokes = listOf(
                    listOf(0.10f to 0.65f, 0.28f to 0.30f, 0.45f to 0.68f, 0.72f to 0.42f, 0.90f to 0.55f)
                ),
                colorArgb = 0xFF1D4ED8.toInt(),
                strokeWidthNorm = 0.016f,
                pages1Indexed = listOf(2),
                normX = 0.50f,
                normY = 0.75f,
                normWidth = 0.36f,
                aspectRatio = 2.6f
            ),
            outputName = "verify_sign_drawn"
        )
        assertTrue("signPdf (drawn) failed: ${drawnRes.exceptionOrNull()}", drawnRes.isSuccess)
        val drawnOut = drawnRes.getOrThrow()

        val typedRes = PdfToolsEngine.signPdf(
            context = context,
            sourceUri = Uri.fromFile(src),
            spec = SignatureSpec(
                typedText = "Alex Mercer",
                colorArgb = 0xFF111827.toInt(),
                pages1Indexed = listOf(1, 2),
                normX = 0.48f,
                normY = 0.78f,
                normWidth = 0.38f,
                aspectRatio = 2.6f
            ),
            outputName = "verify_sign_typed"
        )
        assertTrue("signPdf (typed) failed: ${typedRes.exceptionOrNull()}", typedRes.isSuccess)
        val typedOut = typedRes.getOrThrow()

        try {
            assertTrue(originalBytes.contentEquals(src.readBytes()))
            assertTrue(drawnOut.sizeBytes > originalBytes.size.toLong())
            assertTrue(typedOut.sizeBytes > originalBytes.size.toLong())
            PDDocument.load(drawnOut.file).use { assertEquals(2, it.numberOfPages) }
            PDDocument.load(typedOut.file).use { assertEquals(2, it.numberOfPages) }
        } finally {
            drawnOut.file.delete()
            typedOut.file.delete()
            src.delete()
        }
    }

    @Test
    fun `merge split organise and compress work end to end`() = runBlocking {
        val pdfA = createSamplePdf("verify_merge_a.pdf", pageCount = 2)
        val pdfB = createSamplePdf("verify_merge_b.pdf", pageCount = 2)

        val mergeRes = PdfToolsEngine.mergePdfs(
            context = context,
            sourceUris = listOf(Uri.fromFile(pdfA), Uri.fromFile(pdfB)),
            outputName = "verify_merged"
        )
        assertTrue("mergePdfs failed: ${mergeRes.exceptionOrNull()}", mergeRes.isSuccess)
        val merged = mergeRes.getOrThrow()

        val splitRes = PdfToolsEngine.splitPdf(
            context = context,
            sourceUri = Uri.fromFile(merged.file),
            pages1Indexed = listOf(1, 3),
            outputName = "verify_split"
        )
        assertTrue("splitPdf failed: ${splitRes.exceptionOrNull()}", splitRes.isSuccess)
        val split = splitRes.getOrThrow()

        val orgRes = PdfToolsEngine.organisePagesPdf(
            context = context,
            sourceUri = Uri.fromFile(merged.file),
            pageSpecs = listOf(
                OrganisePageSpec(sourcePageIndex0 = 3, rotationDeltaDeg = 90),
                OrganisePageSpec(sourcePageIndex0 = 0, rotationDeltaDeg = 0)
            ),
            outputName = "verify_organised"
        )
        assertTrue("organisePagesPdf failed: ${orgRes.exceptionOrNull()}", orgRes.isSuccess)
        val organised = orgRes.getOrThrow()

        val compRes = PdfToolsEngine.compressPdf(
            context = context,
            sourceUri = Uri.fromFile(merged.file),
            level = PdfCompressionLevel.BALANCED,
            outputName = "verify_compressed"
        )
        assertTrue("compressPdf failed: ${compRes.exceptionOrNull()}", compRes.isSuccess)
        val compressed = compRes.getOrThrow()

        try {
            assertEquals(4, merged.pageCount)
            assertEquals(2, split.pageCount)
            assertEquals(2, organised.pageCount)
            assertEquals(4, compressed.pageCount)
            PDDocument.load(organised.file).use { doc ->
                assertEquals(90, doc.getPage(0).rotation)
            }
        } finally {
            merged.file.delete()
            split.file.delete()
            organised.file.delete()
            compressed.file.delete()
            pdfA.delete()
            pdfB.delete()
        }
    }
}
