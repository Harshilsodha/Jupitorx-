package com.example.scanner.ui

import android.content.Context
import android.os.StatFs
import android.util.Log
import com.example.scanner.api.CapturedScanPage
import com.example.scanner.api.DetectionSource
import com.example.scanner.api.NormalizedQuad
import com.example.scanner.api.PageAdjustment
import com.example.scanner.api.PagePoint
import com.example.scanner.api.ScanFilterMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Process-death and rotation-safe JSON persistence for the active scan batch.
 * Stores metadata inside `filesDir/scanner_session/session.json` while keeping original JPEGs untouched.
 */
object ScannerSessionPersistence {

    private const val TAG = "ScannerSessionStore"
    private const val SESSION_FILE_NAME = "session.json"
    const val MIN_RECOMMENDED_FREE_BYTES = 25L * 1024L * 1024L

    private fun sessionFile(context: Context): File =
        File(ScannerSessionStorage.sessionDir(context), SESSION_FILE_NAME)

    fun save(context: Context, pages: List<CapturedScanPage>) {
        val target = sessionFile(context)
        val temp = File(target.parentFile, "$SESSION_FILE_NAME.tmp")
        try {
            val array = JSONArray()
            pages.forEach { page ->
                val obj = JSONObject().apply {
                    put("id", page.id)
                    put("path", page.originalFilePath)
                    put("srcW", page.sourceWidth)
                    put("srcH", page.sourceHeight)
                    put("ts", page.capturedAtEpochMs)
                    put("fromGallery", page.fromGallery)
                    put("source", page.detectionSource.name)
                    put("detMs", page.detectionMs)
                    put("refined", page.cornersRefined)
                    page.detectedQuad?.let { put("detectedQuad", quadToJson(it)) }
                    page.cropQuad?.let { put("cropQuad", quadToJson(it)) }
                    put("filter", page.adjustment.filter.name)
                    put("rotation", page.adjustment.rotationDegrees)
                    put("brightness", page.adjustment.brightness.toDouble())
                    put("contrast", page.adjustment.contrast.toDouble())
                }
                array.put(obj)
            }
            temp.writeText(array.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed saving scanner session: ${t.message}")
            temp.delete()
        }
    }

    fun load(context: Context): List<CapturedScanPage> {
        val target = sessionFile(context)
        if (!target.exists()) return emptyList()
        return try {
            val array = JSONArray(target.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val path = obj.optString("path")
                    if (path.isBlank() || !File(path).exists()) continue
                    val detected = obj.optJSONArray("detectedQuad")?.let { jsonToQuad(it) }
                    val crop = obj.optJSONArray("cropQuad")?.let { jsonToQuad(it) } ?: detected
                    val source = runCatching {
                        DetectionSource.valueOf(obj.optString("source", DetectionSource.NONE.name))
                    }.getOrDefault(DetectionSource.NONE)
                    val filter = when (obj.optString("filter", ScanFilterMode.CLEAN.name)) {
                        ScanFilterMode.ORIGINAL.name -> ScanFilterMode.ORIGINAL
                        else -> ScanFilterMode.CLEAN
                    }
                    add(
                        CapturedScanPage(
                            id = obj.optString("id"),
                            originalFilePath = path,
                            sourceWidth = obj.optInt("srcW", 0),
                            sourceHeight = obj.optInt("srcH", 0),
                            detectedQuad = detected,
                            capturedAtEpochMs = obj.optLong("ts", System.currentTimeMillis()),
                            fromGallery = obj.optBoolean("fromGallery", false),
                            detectionSource = source,
                            detectionMs = obj.optLong("detMs", 0L),
                            cropQuad = crop,
                            adjustment = PageAdjustment(
                                filter = filter,
                                rotationDegrees = obj.optInt("rotation", 0),
                                brightness = obj.optDouble("brightness", 0.0).toFloat(),
                                contrast = obj.optDouble("contrast", 1.0).toFloat()
                            ),
                            cornersRefined = obj.optBoolean("refined", false)
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed restoring scanner session: ${t.message}")
            emptyList()
        }
    }

    fun clearSessionFiles(context: Context, pages: List<CapturedScanPage>) {
        pages.forEach { page ->
            runCatching { File(page.originalFilePath).delete() }
        }
        runCatching { sessionFile(context).delete() }
    }

    fun availableStorageBytes(context: Context): Long {
        return try {
            val stats = StatFs(context.filesDir.absolutePath)
            stats.availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    }

    fun hasSufficientStorage(context: Context, minBytes: Long = MIN_RECOMMENDED_FREE_BYTES): Boolean =
        availableStorageBytes(context) >= minBytes

    private fun quadToJson(quad: NormalizedQuad): JSONArray = JSONArray().apply {
        quad.asList().forEach { pt ->
            put(JSONObject().apply {
                put("x", pt.x.toDouble())
                put("y", pt.y.toDouble())
            })
        }
    }

    private fun jsonToQuad(array: JSONArray): NormalizedQuad? {
        if (array.length() != 4) return null
        val pts = ArrayList<PagePoint>(4)
        for (i in 0 until 4) {
            val o = array.optJSONObject(i) ?: return null
            pts.add(PagePoint(o.optDouble("x", 0.0).toFloat(), o.optDouble("y", 0.0).toFloat()))
        }
        return NormalizedQuad.fromList(pts)
    }
}
