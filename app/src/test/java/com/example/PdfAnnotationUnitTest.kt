package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.PdfAnnotation
import com.example.data.pdf.PdfCoordinateMapper
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolsEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfAnnotationUnitTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    @Test
    fun `coordinate mapper transforms visual coordinates cleanly for all rotations`() {
        // 0 deg: screen (0,0) top-left -> raw (0,1) top-left of bottom-left PDF
        assertEquals(0f to 1f, PdfCoordinateMapper.visualNormToRawNorm(0f, 0f, 0))
        assertEquals(1f to 0f, PdfCoordinateMapper.visualNormToRawNorm(1f, 1f, 0))

        // 90 deg CW: raw (0,0) -> visual (0,0); raw (1,1) -> visual (1,1)
        assertEquals(0f to 0f, PdfCoordinateMapper.visualNormToRawNorm(0f, 0f, 90))
        assertEquals(1f to 1f, PdfCoordinateMapper.visualNormToRawNorm(1f, 1f, 90))

        // 180 deg: visual (0,0) -> raw (1,0)
        assertEquals(1f to 0f, PdfCoordinateMapper.visualNormToRawNorm(0f, 0f, 180))

        // 270 deg CW: visual (0,0) -> raw (1,1)
        assertEquals(1f to 1f, PdfCoordinateMapper.visualNormToRawNorm(0f, 0f, 270))

        // Positive upright determinant check for all rotations
        listOf(0, 90, 180, 270, 360, -90).forEach { rot ->
            val m = PdfCoordinateMapper.computeUprightBoxMatrix(
                sxLeft = 0.1f,
                syTop = 0.2f,
                sxRight = 0.5f,
                syBottom = 0.4f,
                lowerLeftX = 20f,
                lowerLeftY = 30f,
                cropWidth = 595f,
                cropHeight = 842f,
                rotationDeg = rot
            )
            val det = m[0] * m[3] - m[1] * m[2]
            assertTrue("Matrix determinant must stay positive (upright) for rotation $rot", det > 0f)
        }
    }

    @Test
    fun `saveAnnotatedPdf stamps styled text highlights ink and preserves original file`() = runBlocking {
        val srcFile = File(context.cacheDir, "unit_src_annotate.pdf").apply { delete() }
        val doc = PDDocument()
        doc.addPage(PDPage(PDRectangle.A4))
        doc.addPage(PDPage(PDRectangle.A4).apply { rotation = 90 })
        doc.save(srcFile)
        doc.close()

        val originalBytes = srcFile.readBytes()
        val srcUri = Uri.fromFile(srcFile)

        val editableCheck = PdfToolsEngine.checkPdfEditable(context, srcUri)
        assertTrue(editableCheck.isSuccess)
        assertEquals(2, editableCheck.getOrThrow())

        val annotations = listOf(
            PdfAnnotation.HighlightRect(
                pageIndex = 0,
                normLeft = 0.10f,
                normTop = 0.20f,
                normRight = 0.65f,
                normBottom = 0.24f,
                colorArgb = 0xFFFACC15.toInt()
            ),
            PdfAnnotation.LineMarkup(
                pageIndex = 0,
                startX = 0.12f,
                startY = 0.32f,
                endX = 0.58f,
                endY = 0.32f,
                colorArgb = 0xFFD9435A.toInt(),
                isStrikethrough = true
            ),
            PdfAnnotation.InkStroke(
                pageIndex = 0,
                points = listOf(0.15f to 0.45f, 0.25f to 0.50f, 0.40f to 0.48f),
                colorArgb = 0xFF2563EB.toInt()
            ),
            PdfAnnotation.TextNote(
                pageIndex = 1,
                normX = 0.15f,
                normY = 0.25f,
                normWidth = 0.50f,
                text = "Bold Italic Note + જ્યુપિટર એક્સ",
                fontSizePt = 18f,
                colorArgb = 0xFF121834.toInt(),
                backgroundColorArgb = 0xCCFEF08A.toInt(),
                isBold = true,
                isItalic = true,
                isUnderline = true,
                isStrikethrough = false
            )
        )

        val result = PdfToolsEngine.saveAnnotatedPdf(
            context = context,
            sourceUri = srcUri,
            annotations = annotations,
            outputName = "unit_src_annotate_edited"
        )
        assertTrue("Expected saveAnnotatedPdf to succeed: ${result.exceptionOrNull()}", result.isSuccess)

        val output = result.getOrThrow()
        try {
            assertTrue(output.file.exists())
            assertTrue(output.sizeBytes > originalBytes.size.toLong())
            assertEquals(2, output.pageCount)
            assertNotEquals(srcFile.absolutePath, output.file.absolutePath)
            // Original must stay untouched
            assertTrue(originalBytes.contentEquals(srcFile.readBytes()))

            // Output PDF must parse cleanly
            PDDocument.load(output.file).use { reloaded ->
                assertEquals(2, reloaded.numberOfPages)
            }
        } finally {
            output.file.delete()
            srcFile.delete()
        }
    }

    @Test
    fun `checkPdfEditable rejects password-protected PDF cleanly`() = runBlocking {
        val lockedFile = File(context.cacheDir, "unit_locked_edit_check.pdf").apply { delete() }
        val doc = PDDocument()
        doc.addPage(PDPage(PDRectangle.A4))
        doc.protect(
            StandardProtectionPolicy("secret", "secret", AccessPermission()).apply {
                encryptionKeyLength = 128
            }
        )
        doc.save(lockedFile)
        doc.close()

        try {
            val check = PdfToolsEngine.checkPdfEditable(context, Uri.fromFile(lockedFile))
            assertTrue(check.isFailure)
            val err = check.exceptionOrNull() as? PdfToolException
            assertTrue("Expected PdfToolException with isLocked=true", err?.isLocked == true)
        } finally {
            lockedFile.delete()
        }
    }
}
