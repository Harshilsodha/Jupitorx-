package com.example.data.reader

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * Streaming chunked loader for TXT and CSV/TSV files.
 * - Handles UTF-8 with BOM, UTF-16LE/BE with BOM, and fallback UTF-8.
 * - Loads 2,000 lines / rows at a time without loading giant files into memory.
 * - Exact byte offsets that NEVER split UTF-8 multi-byte characters, UTF-16 surrogates,
 *   or quoted CSV fields across chunks.
 */
object TextAndCsvLoader {

    const val CHUNK_SIZE = 2_000
    private const val MAX_SINGLE_LINE_BYTES = 128 * 1024
    private const val MAX_SINGLE_CSV_FIELD_BYTES = 512 * 1024

    private data class BomInfo(val charset: Charset, val bomLength: Int)

    private fun detectBom(file: File): BomInfo {
        val header = ByteArray(4)
        val read = FileInputStream(file).use { it.read(header) }
        return when {
            read >= 3 && header[0] == 0xEF.toByte() && header[1] == 0xBB.toByte() && header[2] == 0xBF.toByte() ->
                BomInfo(StandardCharsets.UTF_8, 3)
            read >= 2 && header[0] == 0xFF.toByte() && header[1] == 0xFE.toByte() ->
                BomInfo(StandardCharsets.UTF_16LE, 2)
            read >= 2 && header[0] == 0xFE.toByte() && header[1] == 0xFF.toByte() ->
                BomInfo(StandardCharsets.UTF_16BE, 2)
            else -> BomInfo(StandardCharsets.UTF_8, 0)
        }
    }

    /** If [raw] ends in an incomplete trailing UTF-8 multi-byte character, returns how many trailing bytes to hold back. */
    internal fun utf8TrailingIncompleteCount(bytes: ByteArray): Int {
        if (bytes.isEmpty()) return 0
        var idx = bytes.size - 1
        var continuationCount = 0
        while (idx >= 0 && continuationCount < 4 && (bytes[idx].toInt() and 0xC0) == 0x80) {
            continuationCount++
            idx--
        }
        if (idx < 0) return bytes.size.coerceAtMost(3)
        val lead = bytes[idx].toInt() and 0xFF
        val expectedSeqLen = when {
            (lead and 0x80) == 0x00 -> 1
            (lead and 0xE0) == 0xC0 -> 2
            (lead and 0xF0) == 0xE0 -> 3
            (lead and 0xF8) == 0xF0 -> 4
            else -> 1
        }
        val actualSeqLen = bytes.size - idx
        return if (actualSeqLen < expectedSeqLen) actualSeqLen else 0
    }

    fun readTextChunk(
        file: File,
        startByteOffset: Long = 0L,
        maxLines: Int = CHUNK_SIZE
    ): TextChunk {
        val bom = detectBom(file)
        val fileLen = file.length()
        val effectiveStart = if (startByteOffset == 0L) bom.bomLength.toLong() else startByteOffset
        if (effectiveStart >= fileLen) {
            return TextChunk(emptyList(), fileLen, false, bom.charset.name())
        }

        val lines = mutableListOf<String>()
        var nextOffset = effectiveStart
        val isUtf16LE = bom.charset == StandardCharsets.UTF_16LE
        val isUtf16BE = bom.charset == StandardCharsets.UTF_16BE

        RandomAccessFile(file, "r").use { raf ->
            raf.seek(effectiveStart)
            if (!isUtf16LE && !isUtf16BE) {
                val rawLine = ByteArrayOutputStream(256)
                val buf = ByteArray(16 * 1024)
                var pos = effectiveStart
                while (lines.size < maxLines) {
                    val n = raf.read(buf)
                    if (n <= 0) break
                    var i = 0
                    while (i < n && lines.size < maxLines) {
                        val b = buf[i]
                        pos++
                        if (b == '\n'.code.toByte()) {
                            var bytes = rawLine.toByteArray()
                            if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                                bytes = bytes.copyOf(bytes.size - 1)
                            }
                            lines.add(String(bytes, bom.charset))
                            rawLine.reset()
                            nextOffset = pos
                        } else {
                            rawLine.write(b.toInt())
                            // Guard against gigabyte single-line files without splitting a UTF-8 codepoint
                            if (rawLine.size() >= MAX_SINGLE_LINE_BYTES) {
                                val snapshot = rawLine.toByteArray()
                                val incomplete = utf8TrailingIncompleteCount(snapshot)
                                val safeLen = snapshot.size - incomplete
                                if (safeLen > 0) {
                                    lines.add(String(snapshot, 0, safeLen, bom.charset))
                                    rawLine.reset()
                                    if (incomplete > 0) {
                                        rawLine.write(snapshot, safeLen, incomplete)
                                    }
                                    nextOffset = pos - incomplete
                                }
                            }
                        }
                        i++
                    }
                    if (lines.size >= maxLines) break
                }
                if (lines.size < maxLines && rawLine.size() > 0) {
                    var bytes = rawLine.toByteArray()
                    if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                        bytes = bytes.copyOf(bytes.size - 1)
                    }
                    lines.add(String(bytes, bom.charset))
                    nextOffset = fileLen
                }
            } else {
                // Byte-exact UTF-16LE/BE reader: tracks raw bytes directly so chunks never drift or split surrogates
                val rawLine = ByteArrayOutputStream(256)
                val buf = ByteArray(16 * 1024)
                var pos = effectiveStart
                var pendingByte: Int = -1
                while (lines.size < maxLines) {
                    val n = raf.read(buf)
                    if (n <= 0) break
                    var i = 0
                    while (i < n && lines.size < maxLines) {
                        val byteVal = buf[i].toInt() and 0xFF
                        i++
                        pos++
                        if (pendingByte == -1) {
                            pendingByte = byteVal
                            continue
                        }
                        val b0 = pendingByte
                        val b1 = byteVal
                        pendingByte = -1
                        val codeUnit = if (isUtf16LE) ((b1 shl 8) or b0) else ((b0 shl 8) or b1)
                        if (codeUnit == 0x000A) { // '\n'
                            val bytes = rawLine.toByteArray()
                            val trimmedLen = if (bytes.size >= 2) {
                                val lastCu = if (isUtf16LE) {
                                    ((bytes[bytes.size - 1].toInt() and 0xFF) shl 8) or (bytes[bytes.size - 2].toInt() and 0xFF)
                                } else {
                                    ((bytes[bytes.size - 2].toInt() and 0xFF) shl 8) or (bytes[bytes.size - 1].toInt() and 0xFF)
                                }
                                if (lastCu == 0x000D) bytes.size - 2 else bytes.size
                            } else {
                                bytes.size
                            }
                            lines.add(String(bytes, 0, trimmedLen, bom.charset))
                            rawLine.reset()
                            nextOffset = pos
                        } else {
                            rawLine.write(b0)
                            rawLine.write(b1)
                            val ch = codeUnit.toChar()
                            if (rawLine.size() >= MAX_SINGLE_LINE_BYTES && !ch.isHighSurrogate()) {
                                lines.add(String(rawLine.toByteArray(), bom.charset))
                                rawLine.reset()
                                nextOffset = pos
                            }
                        }
                    }
                    if (lines.size >= maxLines) break
                }
                if (lines.size < maxLines && rawLine.size() > 0) {
                    val bytes = rawLine.toByteArray()
                    lines.add(String(bytes, bom.charset))
                    nextOffset = fileLen
                }
            }
        }

        val hasMore = nextOffset < fileLen
        return TextChunk(
            lines = lines,
            nextByteOffset = nextOffset,
            hasMore = hasMore,
            detectedCharsetName = bom.charset.name()
        )
    }

    /**
     * Parses a chunk of up to maxRows CSV/TSV rows starting at startByteOffset.
     * Supports UTF-8 BOM, quoted fields, escaped "" quotes, and newlines inside quotes,
     * never splitting quoted fields or multi-byte UTF-8 sequences across chunks.
     */
    fun readCsvChunk(
        file: File,
        delimiter: Char = ',',
        startByteOffset: Long = 0L,
        maxRows: Int = CHUNK_SIZE
    ): CsvChunk {
        val bom = detectBom(file)
        val fileLen = file.length()
        val effectiveStart = if (startByteOffset == 0L) bom.bomLength.toLong() else startByteOffset
        if (effectiveStart >= fileLen) {
            return CsvChunk(emptyList(), emptyList(), 0, fileLen, false, bom.charset.name())
        }

        val allRows = mutableListOf<List<String>>()
        var maxCols = 0
        var nextOffset = effectiveStart
        val targetRecordCount = if (startByteOffset == 0L) {
            maxRows.toLong().plus(1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        } else {
            maxRows.coerceAtLeast(1)
        }

        RandomAccessFile(file, "r").use { raf ->
            raf.seek(effectiveStart)
            // Read bytes sequentially so byte offset stays exact on UTF-8 multi-byte scripts (Gujarati/Hindi)
            val buf = ByteArray(16 * 1024)
            val currentField = ByteArrayOutputStream(64)
            val currentRow = mutableListOf<String>()
            var inQuotes = false
            var pendingQuote = false
            var pos = effectiveStart

            fun commitField() {
                currentRow.add(String(currentField.toByteArray(), bom.charset))
                currentField.reset()
            }

            fun commitRow(endPos: Long) {
                commitField()
                if (currentRow.any { it.isNotEmpty() }) {
                    val snapshot = currentRow.toList()
                    if (snapshot.size > maxCols) maxCols = snapshot.size
                    allRows.add(snapshot)
                }
                currentRow.clear()
                nextOffset = endPos
            }

            val delimByte = delimiter.code.toByte()
            while (allRows.size < targetRecordCount) {
                val n = raf.read(buf)
                if (n <= 0) {
                    if (currentField.size() > 0 || currentRow.isNotEmpty()) {
                        commitRow(fileLen)
                    } else {
                        nextOffset = fileLen
                    }
                    break
                }
                var i = 0
                while (i < n && allRows.size < targetRecordCount) {
                    val b = buf[i]
                    pos++
                    if (pendingQuote) {
                        pendingQuote = false
                        if (b == '"'.code.toByte()) {
                            // Escaped quote ""
                            currentField.write('"'.code)
                            i++
                            continue
                        } else {
                            // End of quoted section — process current byte normally
                            inQuotes = false
                        }
                    }

                    when {
                        inQuotes -> {
                            if (b == '"'.code.toByte()) {
                                pendingQuote = true
                            } else if (currentField.size() < MAX_SINGLE_CSV_FIELD_BYTES) {
                                currentField.write(b.toInt())
                            }
                        }
                        b == '"'.code.toByte() -> {
                            if (currentField.size() == 0) {
                                inQuotes = true
                            } else if (currentField.size() < MAX_SINGLE_CSV_FIELD_BYTES) {
                                currentField.write(b.toInt())
                            }
                        }
                        b == delimByte -> {
                            commitField()
                        }
                        b == '\r'.code.toByte() -> {
                            // Skip CR; LF will finish the row
                        }
                        b == '\n'.code.toByte() -> {
                            commitRow(pos)
                        }
                        else -> {
                            if (currentField.size() < MAX_SINGLE_CSV_FIELD_BYTES) {
                                currentField.write(b.toInt())
                            }
                        }
                    }
                    i++
                }
            }
        }

        val normalized = allRows.map { row ->
            if (row.size >= maxCols) row else row + List(maxCols - row.size) { "" }
        }
        val isFirstPage = startByteOffset == 0L
        val header = if (isFirstPage && normalized.isNotEmpty()) normalized.first() else emptyList()
        val bodyRows = if (isFirstPage && normalized.isNotEmpty()) normalized.drop(1) else normalized

        return CsvChunk(
            headerRow = header,
            rows = bodyRows,
            maxColumns = maxCols,
            nextByteOffset = nextOffset,
            hasMore = nextOffset < fileLen,
            detectedCharsetName = bom.charset.name()
        )
    }
}
