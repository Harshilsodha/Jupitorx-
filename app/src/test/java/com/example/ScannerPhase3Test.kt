package com.example

import com.example.scanner.export.ExportBudgetMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScannerPhase3Test {

    @Test
    fun exportBudget_perPageByteBudgetScalesDownWithPageCount() {
        val single = ExportBudgetMath.perPageByteBudget(200L * 1024L, pageCount = 1)
        val five = ExportBudgetMath.perPageByteBudget(200L * 1024L, pageCount = 5)
        val twenty = ExportBudgetMath.perPageByteBudget(200L * 1024L, pageCount = 20)

        assertTrue("1-page budget should stay under 200 KB: $single", single in 150_000..200_000)
        assertTrue("5-page budget should be strictly smaller than 1-page", five < single)
        assertTrue("20-page budget should stay usable and floored safely", twenty >= 6_000)
    }

    @Test
    fun exportBudget_compressionLadderDecreasesMonotonically() {
        val ladder = ExportBudgetMath.compressionLadder(initialMaxSide = 1100, initialQuality = 62)
        assertTrue(ladder.size >= 4)
        for (i in 1 until ladder.size) {
            assertTrue(ladder[i].maxSidePx <= ladder[i - 1].maxSidePx)
            assertTrue(ladder[i].jpegQuality < ladder[i - 1].jpegQuality)
        }
    }

    @Test
    fun exportBudget_pdfPageSizePointsPreservesAspectWithinA4Bounds() {
        val (pw, ph) = ExportBudgetMath.pdfPageSizePoints(imageWidth = 1500, imageHeight = 2000)
        assertTrue(pw <= 596f && ph <= 843f)
        assertEquals(0.75f, pw / ph, 0.01f)

        val (lw, lh) = ExportBudgetMath.pdfPageSizePoints(imageWidth = 2000, imageHeight = 1000)
        assertTrue(lw <= 843f && lh <= 596f)
        assertEquals(2.0f, lw / lh, 0.01f)
    }

    @Test
    fun exportBudget_sanitizeExportFileNameCleansUnsafeCharsAndExtension() {
        assertEquals("Invoice_2026_05.pdf", ExportBudgetMath.sanitizeExportFileName("Invoice / 2026:*?05", "pdf"))
        assertEquals("Scan_Document.jpg", ExportBudgetMath.sanitizeExportFileName("   ", ".JPG"))
        assertEquals("report.pdf", ExportBudgetMath.sanitizeExportFileName("report.pdf", "pdf"))
    }

    @Test
    fun exportBudget_formatsHumanReadableByteSizes() {
        assertEquals("512 B", ExportBudgetMath.formatByteSize(512L))
        assertEquals("142 KB", ExportBudgetMath.formatByteSize(142L * 1024L))
        assertEquals("2.50 MB", ExportBudgetMath.formatByteSize((2.5 * 1024 * 1024).toLong()))
    }
}
