package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.reader.DeviceMemoryBudget
import com.example.data.reader.DocumentFormat
import com.example.data.reader.FileRouter
import com.example.data.reader.OfficeXlsxParser
import com.example.data.reader.TextAndCsvLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class LargeFileSafetyTest {

    @Test
    fun textLoader_neverSplitsUtf8MultiByteCharsOnSingleLongLine() {
        // 3-byte Gujarati char + 4-byte rocket emoji repeated beyond 128 KB MAX_SINGLE_LINE_BYTES
        val unit = "ગુજરાતી🚀"
        val sb = StringBuilder(160_000)
        while (sb.toString().toByteArray(StandardCharsets.UTF_8).size < 145_000) {
            sb.append(unit)
        }
        val expected = sb.toString()
        val f = File.createTempFile("jpx_utf8_long_", ".txt").apply {
            deleteOnExit()
            writeBytes(expected.toByteArray(StandardCharsets.UTF_8))
        }

        val combined = StringBuilder()
        var offset = 0L
        var safety = 0
        do {
            val chunk = TextAndCsvLoader.readTextChunk(f, startByteOffset = offset, maxLines = 1)
            chunk.lines.forEach { combined.append(it) }
            offset = chunk.nextByteOffset
            safety++
            if (!chunk.hasMore) break
        } while (safety < 20)

        assertTrue("Expected multi-chunk split for >128KB line", safety >= 2)
        assertFalse("Decoded text must contain zero replacement characters (U+FFFD)", combined.toString().contains('\uFFFD'))
        assertEquals(expected, combined.toString())
    }

    @Test
    fun textLoader_handlesUtf16LeAndBeExactOffsetsAcrossChunks() {
        val sample = "Line1 Hello\r\nગુજરાતી line 2\r\n🚀 Surrogate pair line 3\n"
        for ((charset, bom) in listOf(
            StandardCharsets.UTF_16LE to byteArrayOf(0xFF.toByte(), 0xFE.toByte()),
            StandardCharsets.UTF_16BE to byteArrayOf(0xFE.toByte(), 0xFF.toByte())
        )) {
            val f = File.createTempFile("jpx_u16_", ".txt").apply {
                deleteOnExit()
                writeBytes(bom + sample.toByteArray(charset))
            }
            val collected = mutableListOf<String>()
            var offset = 0L
            var guard = 0
            do {
                val chunk = TextAndCsvLoader.readTextChunk(f, startByteOffset = offset, maxLines = 1)
                collected.addAll(chunk.lines)
                offset = chunk.nextByteOffset
                guard++
                if (!chunk.hasMore) break
            } while (guard < 10)

            assertEquals(listOf("Line1 Hello", "ગુજરાતી line 2", "🚀 Surrogate pair line 3"), collected)
        }
    }

    @Test
    fun csvLoader_neverSplitsQuotedMultilineFieldsAcrossChunks() {
        val csv = File.createTempFile("jpx_csv_chunks_", ".csv").apply {
            deleteOnExit()
            writeText(
                "Col1,Col2\n" +
                    "\"Row 1\nStill row 1\",\"Quoted \"\"inner\"\" text\"\n" +
                    "\"Row 2\r\nMulti\nLine\",Done\n",
                StandardCharsets.UTF_8
            )
        }

        val c1 = TextAndCsvLoader.readCsvChunk(csv, delimiter = ',', startByteOffset = 0L, maxRows = 1)
        assertEquals(listOf("Col1", "Col2"), c1.headerRow)
        assertEquals(1, c1.rows.size)
        assertEquals(listOf("Row 1\nStill row 1", "Quoted \"inner\" text"), c1.rows.first())
        assertTrue(c1.hasMore)

        val c2 = TextAndCsvLoader.readCsvChunk(csv, delimiter = ',', startByteOffset = c1.nextByteOffset, maxRows = 1)
        assertEquals(1, c2.rows.size)
        assertEquals(listOf("Row 2\r\nMulti\nLine", "Done"), c2.rows.first())
        assertFalse(c2.hasMore)
    }

    @Test
    fun xlsxLightPreview_capsAt1000RowsAndIncludesNotice() {
        val rowsXml = buildString {
            for (r in 1..1_250) {
                append("<row r=\"$r\"><c r=\"A$r\" t=\"inlineStr\"><is><t>Val$r</t></is></c></row>")
            }
        }
        val xlsx = File.createTempFile("jpx_big_", ".xlsx").apply { deleteOnExit() }
        ZipOutputStream(FileOutputStream(xlsx)).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write("""<workbook><sheets><sheet name="Data" sheetId="1" r:id="rId1"/></sheets></workbook>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write("""<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write("""<worksheet><sheetData>$rowsXml</sheetData></worksheet>""".toByteArray())
            zos.closeEntry()
        }

        val doc = OfficeXlsxParser.parseLightPreview(
            file = xlsx,
            maxTotalRows = 1_000,
            ownsTempFile = false,
            previewNotice = "Large workbook — showing light preview."
        )
        assertEquals("Large workbook — showing light preview.", doc.previewNotice)
        assertEquals(1_000, doc.maxTotalRows)
        // Page 1 holds 500 rows (1 header + 499 data rows)
        assertTrue(doc.initialSheetData.hasMore)

        val chunk2 = OfficeXlsxParser.loadSheetChunk(
            file = xlsx,
            sheet = doc.sheets.first(),
            isDate1904 = doc.isDate1904,
            startRowOffset = doc.initialSheetData.nextRowOffset,
            rowLimit = OfficeXlsxParser.ROWS_PER_PAGE,
            maxTotalRows = doc.maxTotalRows
        )
        assertEquals(500, chunk2.rows.size)
        assertFalse("Must stop cleanly at 1,000 rows", chunk2.hasMore)
    }

    @Test
    fun fileRouter_detectsCorruptZipSafely() {
        val badZip = File.createTempFile("jpx_corrupt_", ".docx").apply {
            deleteOnExit()
            writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01, 0x02))
        }
        val info = FileRouter.inspectOfficeZip(badZip, DocumentFormat.DOCX)
        assertTrue(info.isCorrupt)
    }

    @Test
    fun deviceMemoryBudget_computesSensibleLimitsAndFormatting() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val pdfBudget = DeviceMemoryBudget.pdfRenderBudget(ctx)
        assertTrue(pdfBudget.maxPagePixels >= 2_500_000.0)
        assertTrue(pdfBudget.cacheBudgetKb >= 6 * 1024)
        assertTrue(pdfBudget.prefetchRadius in 1..2)
        assertTrue(DeviceMemoryBudget.formatMb(5 * 1024 * 1024).contains("MB"))
        assertTrue(DeviceMemoryBudget.hasEnoughStorage(ctx.cacheDir, 1024L, safetyReserveBytes = 1024L))
    }
}
