package com.example.data.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.math.min

internal object ZipXmlUtils {
    private const val MAX_XML_ENTRY_BYTES = 16 * 1024 * 1024L
    private const val MAX_IMAGE_ENTRY_BYTES = 12 * 1024 * 1024L
    private const val MAX_ZIP_ENTRIES = 1024
    private const val MAX_TOTAL_XML_BYTES = 32 * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 10 * 1024 * 1024
    private const val MAX_MEDIA_BYTES = 4 * 1024 * 1024
    private const val MAX_TOTAL_MEDIA_BYTES = 14 * 1024 * 1024
    private const val MAX_SHEET_ROWS = 400
    private const val MAX_SHEET_COLS = 40

    fun readEntryBytes(zip: ZipFile, path: String, maxBytes: Long = MAX_XML_ENTRY_BYTES): ByteArray? {
        val normalized = path.replace('\\', '/').trimStart('/')
        val entry = zip.getEntry(normalized)
            ?: zip.getEntry(path)
            ?: return null
        if (entry.isDirectory) return null
        return try {
            zip.getInputStream(entry).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun newParser(xmlBytes: ByteArray): XmlPullParser {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        return parser
    }

    fun XmlPullParser.localNameCompat(): String {
        val n = name ?: return ""
        val idx = n.indexOf(':')
        return if (idx >= 0) n.substring(idx + 1) else n
    }

    fun XmlPullParser.attrCompat(localName: String): String? {
        val direct = getAttributeValue(null, localName)
        if (direct != null) return direct
        for (i in 0 until attributeCount) {
            val aName = getAttributeName(i) ?: continue
            val aLocal = aName.substringAfter(':', aName)
            if (aLocal == localName) return getAttributeValue(i)
        }
        return null
    }

    fun parseRelationships(zip: ZipFile, relsPath: String, baseDir: String): Map<String, String> {
        val bytes = readEntryBytes(zip, relsPath) ?: return emptyMap()
        val result = HashMap<String, String>()
        try {
            val p = newParser(bytes)
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && p.localNameCompat() == "Relationship") {
                    val id = p.attrCompat("Id")
                    val target = p.attrCompat("Target")
                    val mode = p.attrCompat("TargetMode")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank() && !mode.equals("External", true)) {
                        result[id] = resolvePath(baseDir, target)
                    }
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Best-effort relationships
        }
        return result
    }

    fun resolvePath(baseDir: String, target: String): String {
        val clean = target.replace('\\', '/')
        val combined = if (clean.startsWith("/")) clean.removePrefix("/") else "$baseDir$clean"
        val parts = ArrayDeque<String>()
        for (part in combined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(part)
            }
        }
        return parts.joinToString("/")
    }

    /**
     * Reads an image entry from a ZipFile, downscales it so the longest edge is <= maxEdgePx,
     * and encodes it as a base64 data: URI safe for inline offline HTML.
     */
    fun readDownscaledImageDataUri(
        zip: ZipFile,
        entryPath: String,
        maxEdgePx: Int = 960
    ): String? {
        val raw = readEntryBytes(zip, entryPath, MAX_IMAGE_ENTRY_BYTES) ?: return null
        val ext = entryPath.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext == "svg") {
            val b64 = Base64.encodeToString(raw, Base64.NO_WRAP)
            return "data:image/svg+xml;base64,$b64"
        }
        if (ext in setOf("emf", "wmf")) {
            return null // Unsupported vector metafile formats
        }

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) {
                val mime = mimeForImageExt(ext)
                return if (raw.size <= 350_000) {
                    "data:$mime;base64,${Base64.encodeToString(raw, Base64.NO_WRAP)}"
                } else null
            }

            var sample = 1
            while (maxOf(srcW / sample, srcH / sample) > maxEdgePx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, opts) ?: return null
            val longest = maxOf(decoded.width, decoded.height)
            val scaled = if (longest > maxEdgePx) {
                val ratio = maxEdgePx.toFloat() / longest.toFloat()
                val tw = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val th = (decoded.height * ratio).toInt().coerceAtLeast(1)
                val s = Bitmap.createScaledBitmap(decoded, tw, th, true)
                if (s !== decoded) decoded.recycle()
                s
            } else {
                decoded
            }

            val usePng = ext == "png" || ext == "gif"
            val out = ByteArrayOutputStream()
            if (usePng) {
                scaled.compress(Bitmap.CompressFormat.PNG, 90, out)
            } else {
                scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            scaled.recycle()

            val mime = if (usePng) "image/png" else "image/jpeg"
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            "data:$mime;base64,$b64"
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun mimeForImageExt(ext: String): String = when (ext) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> "application/octet-stream"
    }

    fun sanitizeHexColor(raw: String?): String? {
        if (raw.isNullOrBlank() || raw.equals("auto", true)) return null
        val cleaned = raw.trim().removePrefix("#")
        return if (cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#$cleaned"
        } else {
            null
        }
    }

    fun readZipEntries(bytes: ByteArray, keepMedia: Boolean = true): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        var totalXml = 0
        var totalMedia = 0
        var entryCount = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null && entryCount < MAX_ZIP_ENTRIES) {
                entryCount++
                val name = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !name.contains("..")) {
                    val isXml = name.endsWith(".xml", ignoreCase = true) || name.endsWith(".rels", ignoreCase = true)
                    val isMedia = keepMedia && isSupportedImageEntry(name)
                    if (isXml && totalXml < MAX_TOTAL_XML_BYTES) {
                        val content = readBounded(zis, min(MAX_ENTRY_BYTES, MAX_TOTAL_XML_BYTES - totalXml))
                        if (content != null) {
                            map[name] = content
                            totalXml += content.size
                        }
                    } else if (isMedia && totalMedia < MAX_TOTAL_MEDIA_BYTES) {
                        val content = readBounded(zis, min(MAX_MEDIA_BYTES, MAX_TOTAL_MEDIA_BYTES - totalMedia))
                        if (content != null) {
                            map[name] = content
                            totalMedia += content.size
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val n = zis.read(buffer)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun isSupportedImageEntry(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg")
    }

    fun imageDataUri(name: String, bytes: ByteArray): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = if (ext == "svg") "image/svg+xml" else mimeForImageExt(ext)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:$mime;base64,$b64"
    }

    fun renderGridTableHtml(rows: List<List<String>>, truncated: Boolean = false): String {
        val colCount = rows.maxOfOrNull { it.size } ?: 0
        if (colCount == 0) return "<p>(Empty)</p>"
        val sb = StringBuilder()
        if (truncated) {
            sb.append("<div class=\"notice\">Showing first $MAX_SHEET_ROWS rows × $MAX_SHEET_COLS columns for smooth viewing.</div>")
        }
        sb.append("<div class=\"table-wrap\"><table><thead><tr><th class=\"col-idx\">#</th>")
        for (c in 0 until colCount) {
            sb.append("<th class=\"col-idx\">${indexToColLabel(c)}</th>")
        }
        sb.append("</tr></thead><tbody>")
        rows.forEachIndexed { rIdx, row ->
            val isHeader = rIdx == 0 && row.count { it.isNotBlank() } >= 2 && row.none { isNumericText(it) }
            sb.append(if (isHeader) "<tr class=\"header-row\">" else "<tr>")
            sb.append("<td class=\"col-idx\">${rIdx + 1}</td>")
            for (c in 0 until colCount) {
                val cell = row.getOrNull(c).orEmpty()
                val cls = if (!isHeader && isNumericText(cell)) " class=\"num\"" else ""
                sb.append("<td$cls>${cell.escapeHtml()}</td>")
            }
            sb.append("</tr>")
        }
        sb.append("</tbody></table></div>")
        return sb.toString()
    }

    private fun indexToColLabel(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun isNumericText(s: String): Boolean {
        val cleaned = s.trim().replace(",", "").replace("₹", "").replace("$", "").replace("%", "")
        return cleaned.isNotEmpty() && cleaned.toDoubleOrNull() != null
    }
}

