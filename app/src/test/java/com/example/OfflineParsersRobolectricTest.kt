package com.example

import com.example.data.reader.DocumentFormat
import com.example.data.reader.FileRouter
import com.example.data.reader.OfficeDocxParser
import com.example.data.reader.OfficePptxParser
import com.example.data.reader.OfficeXlsxParser
import com.example.data.reader.TextAndCsvLoader
import org.junit.Assert.assertEquals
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
class OfflineParsersRobolectricTest {

    private fun createZip(entries: Map<String, String>, ext: String): File {
        val f = File.createTempFile("jpx_test_", ".$ext")
        f.deleteOnExit()
        ZipOutputStream(FileOutputStream(f)).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return f
    }

    @Test
    fun fileRouter_routesByMagicBytesAndZipLayout() {
        val fakePdfZip = createZip(mapOf("word/document.xml" to "<w:document/>"), "pdf")
        assertEquals(DocumentFormat.DOCX, FileRouter.route(fakePdfZip, "application/pdf", "renamed.pdf"))

        val realPdf = File.createTempFile("jpx_pdf_", ".pdf").apply {
            deleteOnExit()
            writeBytes("%PDF-1.7\n".toByteArray(StandardCharsets.US_ASCII))
        }
        assertEquals(DocumentFormat.PDF, FileRouter.route(realPdf, "application/octet-stream", "file.bin"))

        val nonPdfWithPdfExt = File.createTempFile("jpx_bad_", ".pdf").apply {
            deleteOnExit()
            writeText("not a pdf")
        }
        assertEquals(DocumentFormat.UNKNOWN, FileRouter.route(nonPdfWithPdfExt, "application/pdf", "bad.pdf"))

        val oleDoc = File.createTempFile("jpx_ole_", ".docx").apply {
            deleteOnExit()
            writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(), 0xA1.toByte()))
        }
        assertEquals(DocumentFormat.DOC, FileRouter.route(oleDoc, "application/msword", "locked.docx"))
    }

    @Test
    fun docxParser_handlesStylesTablesListsIndicAndEscaping() {
        val docx = createZip(
            mapOf(
                "word/document.xml" to """
                    <w:document>
                      <w:body>
                        <w:p>
                          <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                          <w:r><w:t>Hello &lt;World&gt;</w:t></w:r>
                        </w:p>
                        <w:p>
                          <w:r><w:rPr><w:b/><w:color w:val="FF0000"/></w:rPr><w:t>ગુજરાતી हिन्दी</w:t></w:r>
                        </w:p>
                        <w:tbl>
                          <w:tr>
                            <w:tc><w:tcPr><w:gridSpan w:val="2"/></w:tcPr><w:p><w:r><w:t>Merged Header</w:t></w:r></w:p></w:tc>
                          </w:tr>
                          <w:tr>
                            <w:tc><w:p><w:r><w:t>A</w:t></w:r></w:p></w:tc>
                            <w:tc><w:p><w:r><w:t>B</w:t></w:r></w:p></w:tc>
                          </w:tr>
                        </w:tbl>
                      </w:body>
                    </w:document>
                """.trimIndent()
            ),
            "docx"
        )
        val parsed = OfficeDocxParser.parse(docx, isDark = false)
        assertTrue(parsed.html.contains("<h1>Hello &lt;World&gt;</h1>"))
        assertTrue(parsed.html.contains("ગુજરાતી हिन्दी"))
        assertTrue(parsed.html.contains("colspan=\"2\""))
    }

    @Test
    fun xlsxParser_placesCellsByReferenceAndFormatsDatesBooleans() {
        val xlsx = createZip(
            mapOf(
                "xl/workbook.xml" to """
                    <workbook>
                      <sheets>
                        <sheet name="Summary" sheetId="1" r:id="rId1"/>
                      </sheets>
                    </workbook>
                """.trimIndent(),
                "xl/_rels/workbook.xml.rels" to """
                    <Relationships>
                      <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                """.trimIndent(),
                "xl/sharedStrings.xml" to """
                    <sst><si><t>Item</t></si><si><t>Flag</t></si><si><t>Date</t></si></sst>
                """.trimIndent(),
                "xl/styles.xml" to """
                    <styleSheet>
                      <cellXfs>
                        <xf numFmtId="0"/>
                        <xf numFmtId="14"/>
                      </cellXfs>
                    </styleSheet>
                """.trimIndent(),
                "xl/worksheets/sheet1.xml" to """
                    <worksheet>
                      <sheetData>
                        <row r="1">
                          <c r="A1" t="s"><v>0</v></c>
                          <c r="C1" t="s"><v>1</v></c>
                          <c r="D1" t="s"><v>2</v></c>
                        </row>
                        <row r="2">
                          <c r="A2" t="inlineStr"><is><t>Pen</t></is></c>
                          <c r="C2" t="b"><v>1</v></c>
                          <c r="D2" s="1"><v>46023</v></c>
                        </row>
                      </sheetData>
                    </worksheet>
                """.trimIndent()
            ),
            "xlsx"
        )
        val doc = OfficeXlsxParser.parseInitial(xlsx)
        assertEquals(listOf("Summary"), doc.sheets.map { it.name })
        val sheet = doc.initialSheetData
        assertEquals(listOf("Item", "", "Flag", "Date"), sheet.headerRow)
        assertEquals(listOf("Pen", "", "TRUE", "2026-01-01"), sheet.rows.first())
    }

    @Test
    fun pptxParser_usesSlideOrderSizeAndSimplifiedBanner() {
        val pptx = createZip(
            mapOf(
                "ppt/presentation.xml" to """
                    <p:presentation>
                      <p:sldSz cx="12192000" cy="6858000"/>
                      <p:sldIdLst>
                        <p:sldId id="256" r:id="rId2"/>
                        <p:sldId id="257" r:id="rId1"/>
                      </p:sldIdLst>
                    </p:presentation>
                """.trimIndent(),
                "ppt/_rels/presentation.xml.rels" to """
                    <Relationships>
                      <Relationship Id="rId1" Target="slides/slide1.xml"/>
                      <Relationship Id="rId2" Target="slides/slide2.xml"/>
                    </Relationships>
                """.trimIndent(),
                "ppt/slides/slide1.xml" to """
                    <p:sld><p:cSld><p:spTree><p:sp><p:txBody><p:p><p:r><p:t>Second Slide</p:t></p:r></p:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>
                """.trimIndent(),
                "ppt/slides/slide2.xml" to """
                    <p:sld><p:cSld><p:spTree><p:sp>
                      <p:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="6096000" cy="3429000"/></a:xfrm></p:spPr>
                      <p:txBody><p:p><p:r><p:t>First Slide</p:t></p:r></p:p></p:txBody>
                    </p:sp></p:spTree></p:cSld></p:sld>
                """.trimIndent()
            ),
            "pptx"
        )
        val parsed = OfficePptxParser.parse(pptx, isDark = false)
        assertTrue(parsed.html.contains("Simplified view"))
        assertEquals(2, parsed.totalPages)
        assertTrue(parsed.html.indexOf("First Slide") < parsed.html.indexOf("Second Slide"))
        assertTrue(parsed.html.contains("left:0.00%"))
    }

    @Test
    fun csvLoader_handlesUtf8BomAndQuotedFields() {
        val csv = File.createTempFile("jpx_csv_", ".csv").apply {
            deleteOnExit()
            val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
            val content = "Name,Note\n\"Sodha, Harshil\",\"Line 1 \"\"quoted\"\"\"\n"
            writeBytes(bom + content.toByteArray(StandardCharsets.UTF_8))
        }
        val chunk = TextAndCsvLoader.readCsvChunk(csv, delimiter = ',')
        assertEquals(listOf("Name", "Note"), chunk.headerRow)
        assertEquals(listOf("Sodha, Harshil", "Line 1 \"quoted\""), chunk.rows.first())
    }

    @Test
    fun pptxParser_scalesFontsProportionallyAndMapsGroupShapesAndTables() {
        val pptx = createZip(
            mapOf(
                "ppt/presentation.xml" to """
                    <p:presentation>
                      <p:sldSz cx="12192000" cy="6858000"/>
                      <p:sldIdLst>
                        <p:sldId id="256" r:id="rId1"/>
                      </p:sldIdLst>
                    </p:presentation>
                """.trimIndent(),
                "ppt/_rels/presentation.xml.rels" to """
                    <Relationships>
                      <Relationship Id="rId1" Target="slides/slide1.xml"/>
                    </Relationships>
                """.trimIndent(),
                "ppt/slides/slide1.xml" to """
                    <p:sld><p:cSld>
                      <p:bg><p:bgPr><a:solidFill><a:srgbClr val="F8FAFC"/></a:solidFill></p:bgPr></p:bg>
                      <p:spTree>
                        <p:grpSp>
                          <p:grpSpPr>
                            <a:xfrm>
                              <a:off x="6096000" y="0"/><a:ext cx="6096000" cy="6858000"/>
                              <a:chOff x="0" y="0"/><a:chExt cx="1000" cy="1000"/>
                            </a:xfrm>
                          </p:grpSpPr>
                          <p:sp>
                            <p:spPr><a:xfrm><a:off x="0" y="500"/><a:ext cx="500" cy="250"/></a:xfrm></p:spPr>
                            <p:txBody><a:p><a:r><a:rPr sz="4000"><a:solidFill><a:srgbClr val="0C1636"/></a:solidFill></a:rPr><a:t>THE INITIATIVE</a:t></a:r></a:p></p:txBody>
                          </p:sp>
                        </p:grpSp>
                        <p:graphicFrame>
                          <p:xfrm><a:off x="0" y="0"/><a:ext cx="6096000" cy="3429000"/></p:xfrm>
                          <a:graphic><a:graphicData>
                            <a:tbl>
                              <a:tr><a:tc><a:txBody><a:p><a:r><a:t>CellA</a:t></a:r></a:p></a:txBody></a:tc></a:tr>
                            </a:tbl>
                          </a:graphicData></a:graphic>
                        </p:graphicFrame>
                      </p:spTree>
                    </p:cSld></p:sld>
                """.trimIndent()
            ),
            "pptx"
        )
        val parsed = OfficePptxParser.parse(pptx, isDark = true)
        assertTrue(parsed.html.contains("--pt:calc(var(--sw) / 960.00)"))
        assertTrue(parsed.html.contains("font-size:calc(var(--pt) * 40.00)"))
        assertTrue(parsed.html.contains("background:#F8FAFC"))
        // Group child at chX=0 inside group offX=50% must land at left:50.00%
        assertTrue(parsed.html.contains("left:50.00%;top:50.00%;width:25.00%;height:25.00%;"))
        assertTrue(parsed.html.contains("<table><tr><td>CellA</td></tr></table>"))
        // .slide-shape must never slice text with overflow: hidden
        assertTrue(parsed.html.contains("overflow: visible;"))
    }

    @Test
    fun docxParser_scalesFontsWithDptAndAdjustsNearBlackTextInDarkMode() {
        val docx = createZip(
            mapOf(
                "word/document.xml" to """
                    <w:document>
                      <w:body>
                        <w:p>
                          <w:r>
                            <w:rPr><w:sz w:val="28"/><w:color w:val="000000"/></w:rPr>
                            <w:t>Dark Safe Title</w:t>
                          </w:r>
                        </w:p>
                        <w:p>
                          <w:r>
                            <w:rPr><w:sz w:val="24"/><w:color w:val="2563EB"/></w:rPr>
                            <w:t>Accent Text</w:t>
                          </w:r>
                        </w:p>
                        <w:tbl>
                          <w:tr>
                            <w:tc>
                              <w:tcPr><w:shd w:fill="EEF3FC"/></w:tcPr>
                              <w:p><w:r><w:t>Shaded</w:t></w:r></w:p>
                            </w:tc>
                          </w:tr>
                        </w:tbl>
                      </w:body>
                    </w:document>
                """.trimIndent()
            ),
            "docx"
        )
        val light = OfficeDocxParser.parse(docx, isDark = false)
        assertTrue(light.html.contains("font-size:calc(var(--dpt) * 14.0)"))
        assertTrue(light.html.contains("color:#000000"))
        assertTrue(light.html.contains("background:#EEF3FC"))

        val dark = OfficeDocxParser.parse(docx, isDark = true)
        assertTrue(dark.html.contains("font-size:calc(var(--dpt) * 14.0)"))
        assertTrue(!dark.html.contains("color:#000000"))
        assertTrue(dark.html.contains("color:#2563EB"))
    }

    @Test
    fun docxParser_autoPaginatesLongContentAndRepeatsTableHeaders() {
        val longParagraphs = (1..36).joinToString("") { idx ->
            "<w:p><w:r><w:t>Paragraph $idx: Uniform ISO 216 A4 pagination ensures consistent page length across documents without manual page breaks.</w:t></w:r></w:p>"
        }
        val manyRows = (1..48).joinToString("") { idx ->
            "<w:tr><w:tc><w:p><w:r><w:t>Row $idx</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>Details for entry $idx with enough text to wrap naturally inside the cell.</w:t></w:r></w:p></w:tc></w:tr>"
        }
        val docx = createZip(
            mapOf(
                "word/document.xml" to """
                    <w:document>
                      <w:body>
                        $longParagraphs
                        <w:tbl>
                          <w:tr>
                            <w:tc><w:p><w:r><w:t>Item Header</w:t></w:r></w:p></w:tc>
                            <w:tc><w:p><w:r><w:t>Description Header</w:t></w:r></w:p></w:tc>
                          </w:tr>
                          $manyRows
                        </w:tbl>
                      </w:body>
                    </w:document>
                """.trimIndent()
            ),
            "docx"
        )
        val parsed = OfficeDocxParser.parse(docx, isDark = false, useDarkPaper = false)
        assertTrue("Expected auto-pagination to create >= 3 A4 pages, got ${parsed.totalPages}", parsed.totalPages >= 3)
        assertTrue(parsed.html.contains("height: calc(var(--dw) * 1.4142);"))
        assertTrue(parsed.html.contains("class=\"doc-page-body\""))
        assertTrue(parsed.html.contains("Page 1 of ${parsed.totalPages}"))
        assertTrue(parsed.html.contains("Page ${parsed.totalPages} of ${parsed.totalPages}"))
        val headerRepeats = Regex("Item Header").findAll(parsed.html).count()
        assertTrue("Expected table header to repeat across split pages, count=$headerRepeats", headerRepeats >= 2)
    }

    @Test
    fun docxParser_hybridWhitePaperInDarkModeKeepsWhitePageAndBlackText() {
        val docx = createZip(
            mapOf(
                "word/document.xml" to """
                    <w:document>
                      <w:body>
                        <w:p>
                          <w:r>
                            <w:rPr><w:color w:val="000000"/></w:rPr>
                            <w:t>Crisp ink on white paper</w:t>
                          </w:r>
                        </w:p>
                      </w:body>
                    </w:document>
                """.trimIndent()
            ),
            "docx"
        )
        val hybrid = OfficeDocxParser.parse(docx, isDark = true, useDarkPaper = false)
        assertTrue("Outer desk should follow dark theme", hybrid.html.contains("background: #0A0F22;"))
        assertTrue("Document page should remain white by default", hybrid.html.contains("background: #FFFFFF;"))
        assertTrue("Black document ink should be preserved on white paper", hybrid.html.contains("color:#000000"))
    }
}
