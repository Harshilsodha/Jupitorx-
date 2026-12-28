package com.example

import com.example.data.model.DocumentType
import com.example.data.pdf.PdfToolsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JupitorxCoreUnitTest {

    @Test
    fun `document type classifies presentations as SLIDES`() {
        assertEquals(DocumentType.SLIDES, DocumentType.fromMimeOrName(null, "deck.pptx"))
        assertEquals(DocumentType.SLIDES, DocumentType.fromMimeOrName("", "slides.ppt"))
        assertEquals(DocumentType.SLIDES, DocumentType.fromMimeOrName("application/octet-stream", "talk.odp"))
        assertEquals(
            DocumentType.SLIDES,
            DocumentType.fromMimeOrName("application/vnd.openxmlformats-officedocument.presentationml.presentation", "file")
        )
        assertEquals(DocumentType.SLIDES, DocumentType.fromMimeOrName("application/vnd.ms-powerpoint", "file"))
    }

    @Test
    fun `document type preserves core document classifications`() {
        assertEquals(DocumentType.PDF, DocumentType.fromMimeOrName("application/pdf", "paper.pdf"))
        assertEquals(DocumentType.WORD, DocumentType.fromMimeOrName("application/octet-stream", "notes.docx"))
        assertEquals(DocumentType.EXCEL, DocumentType.fromMimeOrName("application/octet-stream", "budget.xlsx"))
        assertEquals(DocumentType.IMAGE, DocumentType.fromMimeOrName("image/jpeg", "photo"))
        assertEquals(DocumentType.TEXT, DocumentType.fromMimeOrName("text/plain", "readme.txt"))
    }

    @Test
    fun `parsePageRanges handles valid single, ranged, reversed, and duplicate pages`() {
        val result = PdfToolsEngine.parsePageRanges("1-3, 5, 3, 4-2", totalPages = 6)
        assertTrue(result.isSuccess)
        assertEquals(listOf(1, 2, 3, 5, 4), result.getOrThrow())
    }

    @Test
    fun `parsePageRanges rejects blank, out of range, and malformed input`() {
        assertTrue(PdfToolsEngine.parsePageRanges("", totalPages = 5).isFailure)
        assertTrue(PdfToolsEngine.parsePageRanges("   ", totalPages = 5).isFailure)
        assertTrue(PdfToolsEngine.parsePageRanges("0", totalPages = 5).isFailure)
        assertTrue(PdfToolsEngine.parsePageRanges("1-6", totalPages = 5).isFailure)
        assertTrue(PdfToolsEngine.parsePageRanges("abc", totalPages = 5).isFailure)
        assertTrue(PdfToolsEngine.parsePageRanges("1-2-3", totalPages = 5).isFailure)
    }

    @Test
    fun `document format detects all office and open document formats`() {
        assertEquals(com.example.data.reader.DocumentFormat.PDF, com.example.data.reader.DocumentFormat.detect(null, "a.pdf"))
        assertEquals(com.example.data.reader.DocumentFormat.DOCX, com.example.data.reader.DocumentFormat.detect(null, "a.docx"))
        assertEquals(com.example.data.reader.DocumentFormat.DOCX, com.example.data.reader.DocumentFormat.detect(null, "a.docm"))
        assertEquals(com.example.data.reader.DocumentFormat.DOC, com.example.data.reader.DocumentFormat.detect(null, "a.doc"))
        assertEquals(com.example.data.reader.DocumentFormat.PPTX, com.example.data.reader.DocumentFormat.detect(null, "a.pptx"))
        assertEquals(com.example.data.reader.DocumentFormat.PPTX, com.example.data.reader.DocumentFormat.detect(null, "a.ppsx"))
        assertEquals(com.example.data.reader.DocumentFormat.PPT, com.example.data.reader.DocumentFormat.detect(null, "a.ppt"))
        assertEquals(com.example.data.reader.DocumentFormat.XLSX, com.example.data.reader.DocumentFormat.detect(null, "a.xlsx"))
        assertEquals(com.example.data.reader.DocumentFormat.XLS, com.example.data.reader.DocumentFormat.detect(null, "a.xls"))
        assertEquals(com.example.data.reader.DocumentFormat.CSV, com.example.data.reader.DocumentFormat.detect(null, "a.csv"))
        assertEquals(com.example.data.reader.DocumentFormat.CSV, com.example.data.reader.DocumentFormat.detect(null, "a.tsv"))
        assertEquals(com.example.data.reader.DocumentFormat.RTF, com.example.data.reader.DocumentFormat.detect(null, "a.rtf"))
        assertEquals(com.example.data.reader.DocumentFormat.ODT, com.example.data.reader.DocumentFormat.detect(null, "a.odt"))
        assertEquals(com.example.data.reader.DocumentFormat.ODS, com.example.data.reader.DocumentFormat.detect(null, "a.ods"))
        assertEquals(com.example.data.reader.DocumentFormat.ODP, com.example.data.reader.DocumentFormat.detect(null, "a.odp"))
        assertEquals(com.example.data.reader.DocumentFormat.TXT, com.example.data.reader.DocumentFormat.detect(null, "a.txt"))
        assertEquals(com.example.data.reader.DocumentFormat.IMAGE, com.example.data.reader.DocumentFormat.detect(null, "a.png"))
        assertEquals(com.example.data.reader.DocumentFormat.IMAGE, com.example.data.reader.DocumentFormat.detect(null, "a.svg"))
    }
}

