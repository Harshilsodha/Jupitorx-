package com.example.data.reader

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal, hardened pure-Kotlin reader for Microsoft OLE2 Compound File Binary (CFB)
 * containers used by legacy `.doc`, `.xls`, and `.ppt` files.
 *
 * Strictly zero native C/C++ libraries and full bounds checks against malformed files.
 */
class Ole2Reader(private val data: ByteArray) {

    data class DirectoryEntry(
        val name: String,
        val objectType: Int, // 1 = storage, 2 = stream, 5 = root
        val startSector: Int,
        val streamSize: Long
    )

    private val sectorSize: Int
    private val miniSectorSize: Int
    private val miniStreamCutoff: Int
    private val fat: IntArray
    private val miniFat: IntArray
    private val entries: List<DirectoryEntry>
    private val miniStream: ByteArray

    val isValid: Boolean

    init {
        val signatureValid = data.size >= 512 &&
            data[0] == 0xD0.toByte() &&
            data[1] == 0xCF.toByte() &&
            data[2] == 0x11.toByte() &&
            data[3] == 0xE0.toByte() &&
            data[4] == 0xA1.toByte() &&
            data[5] == 0xB1.toByte() &&
            data[6] == 0x1A.toByte() &&
            data[7] == 0xE1.toByte()

        if (!signatureValid) {
            sectorSize = 512
            miniSectorSize = 64
            miniStreamCutoff = 4096
            fat = IntArray(0)
            miniFat = IntArray(0)
            entries = emptyList()
            miniStream = ByteArray(0)
            isValid = false
        } else {
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val sectorShift = buf.getShort(30).toInt() and 0xFFFF
            val miniShift = buf.getShort(32).toInt() and 0xFFFF
            sectorSize = (1 shl sectorShift).coerceIn(512, 4096)
            miniSectorSize = (1 shl miniShift).coerceIn(64, 512)
            miniStreamCutoff = buf.getInt(56).coerceAtLeast(0)

            val firstDirSector = buf.getInt(48)
            val firstMiniFatSector = buf.getInt(60)
            val numMiniFatSectors = buf.getInt(64).coerceIn(0, 1024)
            val firstDifatSector = buf.getInt(68)
            val numDifatSectors = buf.getInt(72).coerceIn(0, 1024)

            // Collect FAT sector IDs (109 inline + optional DIFAT chain)
            val fatSectorIds = mutableListOf<Int>()
            for (i in 0 until 109) {
                val sid = buf.getInt(76 + i * 4)
                if (sid >= 0) fatSectorIds.add(sid)
            }
            var difatSid = firstDifatSector
            var difatCount = 0
            while (difatSid >= 0 && difatCount < numDifatSectors) {
                val off = sectorOffset(difatSid)
                if (off < 0 || off + sectorSize > data.size) break
                val entriesPerSector = (sectorSize / 4) - 1
                for (i in 0 until entriesPerSector) {
                    val sid = buf.getInt(off + i * 4)
                    if (sid >= 0) fatSectorIds.add(sid)
                }
                difatSid = buf.getInt(off + entriesPerSector * 4)
                difatCount++
            }

            // Build FAT table
            val fatList = ArrayList<Int>(fatSectorIds.size * (sectorSize / 4))
            for (sid in fatSectorIds) {
                val off = sectorOffset(sid)
                if (off < 0 || off + sectorSize > data.size) break
                var p = 0
                while (p + 4 <= sectorSize) {
                    fatList.add(buf.getInt(off + p))
                    p += 4
                }
            }
            fat = fatList.toIntArray()

            // Parse directory entries
            val dirBytes = readFatChain(firstDirSector, maxBytes = 2 * 1024 * 1024)
            val parsedEntries = mutableListOf<DirectoryEntry>()
            val entryCount = dirBytes.size / 128
            for (i in 0 until entryCount) {
                val base = i * 128
                val nameLen = ((dirBytes[base + 64].toInt() and 0xFF) or
                    ((dirBytes[base + 65].toInt() and 0xFF) shl 8)).coerceIn(0, 64)
                val objType = dirBytes[base + 66].toInt() and 0xFF
                if (objType == 0 || nameLen < 2) continue
                val nameBytes = dirBytes.copyOfRange(base, base + nameLen - 2)
                val name = String(nameBytes, Charsets.UTF_16LE)
                val eBuf = ByteBuffer.wrap(dirBytes, base, 128).order(ByteOrder.LITTLE_ENDIAN)
                val startSec = eBuf.getInt(116)
                val sizeLow = eBuf.getInt(120).toLong() and 0xFFFFFFFFL
                val sizeHigh = eBuf.getInt(124).toLong() and 0xFFFFFFFFL
                val streamSize = if (sectorSize >= 4096) (sizeHigh shl 32) or sizeLow else sizeLow
                parsedEntries.add(DirectoryEntry(name, objType, startSec, streamSize))
            }
            entries = parsedEntries

            // Build miniFAT
            val miniFatBytes = if (firstMiniFatSector >= 0 && numMiniFatSectors > 0) {
                readFatChain(firstMiniFatSector, maxBytes = numMiniFatSectors * sectorSize)
            } else {
                ByteArray(0)
            }
            val miniFatList = ArrayList<Int>(miniFatBytes.size / 4)
            val mfBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
            var p = 0
            while (p + 4 <= miniFatBytes.size) {
                miniFatList.add(mfBuf.getInt(p))
                p += 4
            }
            miniFat = miniFatList.toIntArray()

            // Load root mini-stream container
            val rootEntry = entries.firstOrNull { it.objectType == 5 }
            miniStream = if (rootEntry != null && rootEntry.startSector >= 0 && rootEntry.streamSize > 0) {
                readFatChain(
                    rootEntry.startSector,
                    maxBytes = rootEntry.streamSize.coerceAtMost(8L * 1024 * 1024).toInt()
                )
            } else {
                ByteArray(0)
            }

            isValid = entries.isNotEmpty()
        }
    }

    fun getStream(name: String): ByteArray? {
        if (!isValid) return null
        val entry = entries.firstOrNull {
            it.objectType == 2 && it.name.equals(name, ignoreCase = true)
        } ?: return null
        if (entry.streamSize <= 0L || entry.startSector < 0) return ByteArray(0)
        val cappedSize = entry.streamSize.coerceAtMost(24L * 1024 * 1024).toInt()
        return if (entry.streamSize < miniStreamCutoff && miniStream.isNotEmpty() && miniFat.isNotEmpty()) {
            readMiniChain(entry.startSector, cappedSize)
        } else {
            readFatChain(entry.startSector, cappedSize)
        }
    }

    fun streamNames(): List<String> = entries.filter { it.objectType == 2 }.map { it.name }

    private fun sectorOffset(sectorId: Int): Int {
        if (sectorId < 0) return -1
        val off = (sectorId.toLong() + 1L) * sectorSize.toLong()
        return if (off > Int.MAX_VALUE || off < 0L) -1 else off.toInt()
    }

    private fun readFatChain(startSector: Int, maxBytes: Int): ByteArray {
        val out = ArrayList<Byte>(maxBytes.coerceAtMost(262_144))
        val visited = HashSet<Int>()
        var sid = startSector
        var remaining = maxBytes
        while (sid >= 0 && sid < fat.size && remaining > 0 && visited.add(sid)) {
            val off = sectorOffset(sid)
            if (off < 0 || off >= data.size) break
            val available = (data.size - off).coerceAtMost(sectorSize).coerceAtMost(remaining)
            for (i in 0 until available) {
                out.add(data[off + i])
            }
            remaining -= available
            sid = fat[sid]
        }
        return out.toByteArray()
    }

    private fun readMiniChain(startMiniSector: Int, maxBytes: Int): ByteArray {
        val out = ArrayList<Byte>(maxBytes.coerceAtMost(65_536))
        val visited = HashSet<Int>()
        var sid = startMiniSector
        var remaining = maxBytes
        while (sid >= 0 && sid < miniFat.size && remaining > 0 && visited.add(sid)) {
            val off = sid * miniSectorSize
            if (off < 0 || off >= miniStream.size) break
            val available = (miniStream.size - off).coerceAtMost(miniSectorSize).coerceAtMost(remaining)
            for (i in 0 until available) {
                out.add(miniStream[off + i])
            }
            remaining -= available
            sid = miniFat[sid]
        }
        return out.toByteArray()
    }
}
