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
}
