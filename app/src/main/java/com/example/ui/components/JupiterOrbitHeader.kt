package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val TEX_W = 512
private const val TEX_H = 256
private const val TAU = (PI * 2.0).toFloat()
private const val TILT_RAD = -0.28f
private const val TILT_DEG = (TILT_RAD * 180.0 / PI).toFloat()
private const val FLAT = 0.34f
private const val ICON_SIZE_SCALE = 0.80f
private const val MAX_SPHERE_TEX_RADIUS = 115f

private data class OrbitSpec(val radiusFactor: Float, val periodSec: Float)

private data class OrbitDocSpec(
    val label: String,
    val bandColor: Int,
    val orbitIndex: Int,
    val startAngle: Float
)

private val ORBITS = arrayOf(
    OrbitSpec(radiusFactor = 1.50f, periodSec = 18f),
    OrbitSpec(radiusFactor = 1.92f, periodSec = 27f),
    OrbitSpec(radiusFactor = 2.34f, periodSec = 38f)
)

private val ORBIT_DOCS = arrayOf(
    OrbitDocSpec("PDF", 0xFFC8453F.toInt(), 0, 0.60f),
    OrbitDocSpec("DOC", 0xFF3469C9.toInt(), 0, 3.75f),
    OrbitDocSpec("XLS", 0xFF24805A.toInt(), 1, 2.20f),
    OrbitDocSpec("PPT", 0xFFC86A2C.toInt(), 1, 5.35f),
    OrbitDocSpec("TXT", 0xFF667085.toInt(), 2, 1.30f),
    OrbitDocSpec("IMG", 0xFF7457B8.toInt(), 2, 4.45f)
)

private val BAND_STOPS = arrayOf(
    floatArrayOf(0.000f, 0x5a.toFloat(), 0x55.toFloat(), 0x52.toFloat()),
    floatArrayOf(0.090f, 0x75.toFloat(), 0x6b.toFloat(), 0x63.toFloat()),
    floatArrayOf(0.160f, 0x8f.toFloat(), 0x82.toFloat(), 0x75.toFloat()),
    floatArrayOf(0.210f, 0xb4.toFloat(), 0xa7.toFloat(), 0x93.toFloat()),
    floatArrayOf(0.250f, 0x8d.toFloat(), 0x7a.toFloat(), 0x68.toFloat()),
    floatArrayOf(0.300f, 0xca.toFloat(), 0xbd.toFloat(), 0xa6.toFloat()),
    floatArrayOf(0.340f, 0xae.toFloat(), 0x97.toFloat(), 0x7c.toFloat()),
    floatArrayOf(0.375f, 0xdc.toFloat(), 0xd2.toFloat(), 0xbd.toFloat()),
    floatArrayOf(0.405f, 0x97.toFloat(), 0x65.toFloat(), 0x4a.toFloat()),
    floatArrayOf(0.445f, 0xab.toFloat(), 0x7b.toFloat(), 0x5a.toFloat()),
    floatArrayOf(0.470f, 0xe4.toFloat(), 0xda.toFloat(), 0xc4.toFloat()),
    floatArrayOf(0.505f, 0xcb.toFloat(), 0xb1.toFloat(), 0x90.toFloat()),
    floatArrayOf(0.530f, 0xe9.toFloat(), 0xdf.toFloat(), 0xca.toFloat()),
    floatArrayOf(0.562f, 0xa8.toFloat(), 0x72.toFloat(), 0x52.toFloat()),
    floatArrayOf(0.590f, 0xc6.toFloat(), 0xa5.toFloat(), 0x85.toFloat()),
    floatArrayOf(0.618f, 0x96.toFloat(), 0x69.toFloat(), 0x4f.toFloat()),
    floatArrayOf(0.655f, 0xde.toFloat(), 0xd4.toFloat(), 0xbf.toFloat()),
    floatArrayOf(0.700f, 0xa5.toFloat(), 0x8d.toFloat(), 0x75.toFloat()),
    floatArrayOf(0.740f, 0xc0.toFloat(), 0xb1.toFloat(), 0x9a.toFloat()),
    floatArrayOf(0.790f, 0x88.toFloat(), 0x77.toFloat(), 0x66.toFloat()),
    floatArrayOf(0.840f, 0x9b.toFloat(), 0x8c.toFloat(), 0x7d.toFloat()),
    floatArrayOf(0.910f, 0x73.toFloat(), 0x68.toFloat(), 0x60.toFloat()),
    floatArrayOf(1.000f, 0x52.toFloat(), 0x4d.toFloat(), 0x4b.toFloat())
)

/**
 * Immutable cached scene layers for the Jupiter hero header:
 * - [bgLayer]: Deep space radial gradient + seeded stars + bottom legibility scrim (static)
 * - [planetLayer]: Warm atmospheric halo + back orbits + lit 3D Jupiter sphere (with Great Red Spot) + front orbits
 * - [backOrbitsOnly] / [frontOrbitsOnly] split so back icons pass cleanly behind Jupiter!
 *
 * Built ONCE off the main thread per header size, so every frame only draws 4 cached bitmaps
 * plus the 6 orbiting document icons — zero pixel loops, zero setPixels uploads, zero allocations.
 */
private class CachedJupiterScene(
    val widthPx: Int,
    val heightPx: Int,
    val radiusPx: Float,
    val unit: Float,
    val cx: Float,
    val baseCy: Float,
    val bgStarsBitmap: ImageBitmap,
    val backOrbitsBitmap: ImageBitmap,
    val planetAndFrontOrbitsBitmap: ImageBitmap,
    val planetDstSize: Int,
    val icons: Array<ImageBitmap>,
    val iconWidths: IntArray,
    val iconHeights: IntArray
)

private object JupiterSceneCache {
    @Volatile
    private var lastKey: String? = null
    @Volatile
    private var lastScene: CachedJupiterScene? = null

    fun get(widthPx: Int, heightPx: Int, dpr: Float, centerYFraction: Float): CachedJupiterScene? {
        val key = "${widthPx}x${heightPx}@${dpr}_$centerYFraction"
        return if (lastKey == key) lastScene else null
    }

    fun put(widthPx: Int, heightPx: Int, dpr: Float, centerYFraction: Float, scene: CachedJupiterScene) {
        lastKey = "${widthPx}x${heightPx}@${dpr}_$centerYFraction"
        lastScene = scene
    }
}

private object JupiterTextureCache {
    @Volatile
    private var cachedTex: Triple<IntArray, IntArray, IntArray>? = null

    fun getOrBuildTexture(): Triple<IntArray, IntArray, IntArray> {
        cachedTex?.let { return it }
        synchronized(this) {
            cachedTex?.let { return it }
            val built = buildTexture()
            cachedTex = built
            return built
        }
    }

    private fun buildTexture(): Triple<IntArray, IntArray, IntArray> {
        var seed = 11L
        fun rnd(): Double {
            seed = (seed * 16807L) % 2147483647L
            return seed.toDouble() / 2147483647.0
        }

        val perm = IntArray(512)
        val vals = DoubleArray(256)
        for (i in 0 until 256) {
            perm[i] = i
            vals[i] = rnd()
        }
        for (i in 255 downTo 1) {
            val j = (rnd() * (i + 1)).toInt()
            val tmp = perm[i]
            perm[i] = perm[j]
            perm[j] = tmp
        }
        for (i in 0 until 256) perm[i + 256] = perm[i]

        fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
        fun smooth(a: Double, b: Double, x: Double): Double {
            val t = ((x - a) / (b - a)).coerceIn(0.0, 1.0)
            return t * t * (3.0 - 2.0 * t)
        }

        fun noise(x: Double, y: Double, z: Double): Double {
            val xi = floor(x).toInt()
            val yi = floor(y).toInt()
            val zi = floor(z).toInt()
            var fx = x - xi
            var fy = y - yi
            var fz = z - zi
            fx *= fx * (3.0 - 2.0 * fx)
            fy *= fy * (3.0 - 2.0 * fy)
            fz *= fz * (3.0 - 2.0 * fz)
            val a = perm[xi and 255] + (yi and 255)
            val b = perm[(xi and 255) + 1] + (yi and 255)
            val zMask = zi and 255
            val aa = perm[a] + zMask
            val ab = perm[a + 1] + zMask
            val ba = perm[b] + zMask
            val bb = perm[b + 1] + zMask
            return lerp(
                lerp(
                    lerp(vals[perm[aa]], vals[perm[ba]], fx),
                    lerp(vals[perm[ab]], vals[perm[bb]], fx),
                    fy
                ),
                lerp(
                    lerp(vals[perm[aa + 1]], vals[perm[ba + 1]], fx),
                    lerp(vals[perm[ab + 1]], vals[perm[bb + 1]], fx),
                    fy
                ),
                fz
            )
        }

        fun fbm(x: Double, y: Double, z: Double, octaves: Int): Double {
            var sum = 0.0
            var amp = 0.5
            var norm = 0.0
            var px = x
            var py = y
            var pz = z
            repeat(octaves) {
                sum += amp * noise(px, py, pz)
                norm += amp
                amp *= 0.5
                px *= 2.03
                py *= 2.03
                pz *= 2.03
            }
            return sum / norm
        }

        val total = TEX_W * TEX_H
        val tr = IntArray(total)
        val tg = IntArray(total)
        val tb = IntArray(total)
        val twoPi = PI * 2.0

        for (y in 0 until TEX_H) {
            val v = y.toDouble() / (TEX_H - 1).toDouble()
            for (x in 0 until TEX_W) {
                val u = x.toDouble() / TEX_W.toDouble()
                val cx = cos(u * twoPi)
                val cz = sin(u * twoPi)
                val warp = fbm(cx * 3.2 + 7.0, v * 15.0, cz * 3.2 + 7.0, 4) - 0.5
                val fine = fbm(cx * 8.0 + 20.0 + warp * 4.0, v * 52.0 + warp * 9.0, cz * 8.0 + 20.0, 3) - 0.5
                var vv = v + warp * 0.05 + fine * 0.022

                var du = u - 0.30
                du -= floor(du + 0.5)
                val dx = du / 0.058
                val dy = (v - 0.622) / 0.044
                val d = hypot(dx, dy)
                if (d < 2.0) {
                    vv += (if (dy < 0.0) -1.0 else 1.0) * 0.018 * (1.0 - smooth(1.0, 2.0, d))
                }
                vv = vv.coerceIn(0.0, 1.0)

                var k = 1
                while (k < BAND_STOPS.size - 1 && BAND_STOPS[k][0] < vv) k++
                val sA = BAND_STOPS[k - 1]
                val sB = BAND_STOPS[k]
                val t = smooth(sA[0].toDouble(), sB[0].toDouble(), vv)
                var r = lerp(sA[1].toDouble(), sB[1].toDouble(), t)
                var g = lerp(sA[2].toDouble(), sB[2].toDouble(), t)
                var bl = lerp(sA[3].toDouble(), sB[3].toDouble(), t)

                val streak = 1.0 + fine * 0.34 + (fbm(cx * 2.0, v * 95.0, cz * 2.0, 2) - 0.5) * 0.16
                r *= streak
                g *= streak
                bl *= streak

                if (d < 1.6) {
                    val halo = smooth(1.6, 1.1, d) * smooth(0.8, 1.15, d) * 0.7
                    r = lerp(r, 226.0, halo)
                    g = lerp(g, 215.0, halo)
                    bl = lerp(bl, 194.0, halo)
                    val ang = atan2(dy, dx) + (1.6 - d) * 3.2
                    val sw = noise(cos(ang) * 2.2 + 5.0, sin(ang) * 2.2 + 5.0, d * 5.0)
                    val core = smooth(1.15, 0.65, d) * 0.92
                    val m = 0.8 + sw * 0.4
                    r = lerp(r, 170.0 * m, core)
                    g = lerp(g, 92.0 * m, core)
                    bl = lerp(bl, 64.0 * m, core)
                }

                val i = y * TEX_W + x
                tr[i] = r.toInt().coerceIn(0, 255)
                tg[i] = g.toInt().coerceIn(0, 255)
                tb[i] = bl.toInt().coerceIn(0, 255)
            }
        }
        return Triple(tr, tg, tb)
    }

    /** Renders the static lit Jupiter sphere ONCE into an ARGB Bitmap with Great Red Spot facing front-left. */
    fun buildSphereBitmap(radiusPx: Float): Bitmap {
        val (tr, tg, tb) = getOrBuildTexture()
        val texRadius = min(radiusPx, MAX_SPHERE_TEX_RADIUS)
        val diameter = ceil(texRadius.toDouble() * 2.0).toInt() + 2
        val pixels = IntArray(diameter * diameter)

        val lx = -0.62
        val ly = -0.40
        val lz = 0.68
        val ll = sqrt(lx * lx + ly * ly + lz * lz)
        val ct = cos(0.12)
        val st = sin(0.12)
        val halfD = diameter * 0.5
        val offset = 0.85 * TEX_W // showcases the Great Red Spot in hero position

        for (py in 0 until diameter) {
            for (px in 0 until diameter) {
                var x = (px + 0.5 - halfD) / texRadius
                var y = (py + 0.5 - halfD) / texRadius
                val dist = hypot(x, y)
                val alpha = ((1.0 - dist) * texRadius + 0.5).coerceIn(0.0, 1.0)
                if (alpha <= 0.0) continue
                if (dist > 0.999) {
                    val s = 0.999 / dist
                    x *= s
                    y *= s
                }
                val z = sqrt(max(0.0, 1.0 - x * x - y * y))
                val xr = x * ct - y * st
                val yr = x * st + y * ct
                val v = 0.5 + asin(yr.coerceIn(-1.0, 1.0)) / PI
                val u = atan2(xr, z) / (PI * 2.0) + 0.5
                val dot = (x * lx + y * ly + z * lz) / ll
                val lt = ((dot + 0.22) / 1.17).coerceIn(0.0, 1.0)
                val lit = lt * lt * (3.0 - 2.0 * lt)
                val shade = (min(1.0, (0.045 + 1.08 * lit) * (0.42 + 0.58 * z.pow(0.45))) * 256.0).toInt()

                val rowIdx = min(TEX_H - 1, (v * TEX_H).toInt()) * TEX_W
                val colF = (u * TEX_W + offset) % TEX_W
                val c0 = floor(colF).toInt() % TEX_W
                val c1 = (c0 + 1) % TEX_W
                val f = ((colF - floor(colF)) * 256.0).toInt()
                val g = 256 - f

                val a = rowIdx + c0
                val b = rowIdx + c1
                val rr = ((tr[a] * g + tr[b] * f) * shade) shr 16
                val gg = ((tg[a] * g + tg[b] * f) * shade) shr 16
                val bb = ((tb[a] * g + tb[b] * f) * shade) shr 16
                val aa = (alpha * 255.0).toInt()
                pixels[py * diameter + px] = (aa shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
        return Bitmap.createBitmap(pixels, diameter, diameter, Bitmap.Config.ARGB_8888)
    }
}

private fun buildSceneOffThread(
    widthPx: Int,
    heightPx: Int,
    dpr: Float,
    centerYFraction: Float
): CachedJupiterScene {
    val w = widthPx.toFloat()
    val h = heightPx.toFloat()
    val radiusPx = min(min(w * 0.162f, h * 0.215f), 68f * dpr)
    val unit = (radiusPx / (74f * dpr)).coerceIn(0.68f, 1.35f)
    val cx = w * 0.5f
    val baseCy = h * centerYFraction

    // 1. Static deep-space sky + stars + subtle bottom legibility scrim
    val bgBmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val bgCanvas = AndroidCanvas(bgBmp)
    val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, baseCy, max(w, h) * 0.82f,
            intArrayOf(0xFF0D1426.toInt(), 0xFF04060C.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    bgCanvas.drawRect(0f, 0f, w, h, skyPaint)

    var seed = 99L
    fun rnd(): Float {
        seed = (seed * 16807L) % 2147483647L
        return (seed.toDouble() / 2147483647.0).toFloat()
    }
    val starCount = min(140, max(45, ((w / dpr) * (h / dpr) / 3400f).toInt()))
    val starPaint = Paint()
    repeat(starCount) {
        val alpha = ((0.15f + rnd() * 0.60f) * 255f).toInt().coerceIn(0, 255)
        val warm = rnd() > 0.80f
        val sizePx = (if (rnd() > 0.94f) 1.6f else 0.95f) * dpr
        val sx = rnd() * w
        val sy = rnd() * h
        starPaint.color = ((alpha shl 24) or (if (warm) 0xFFE9C9 else 0xDBE6FF))
        bgCanvas.drawRect(sx, sy, sx + sizePx, sy + sizePx, starPaint)
    }

    val scrimPaint = Paint().apply {
        shader = LinearGradient(
            0f, h * 0.58f, 0f, h,
            0x0004060C,
            0xB804060C.toInt(),
            Shader.TileMode.CLAMP
        )
    }
    bgCanvas.drawRect(0f, h * 0.58f, w, h, scrimPaint)

    // 2. Cached back orbits + warm atmospheric glow
    val backBmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val backCanvas = AndroidCanvas(backBmp)
    val glowRadius = radiusPx * 1.48f
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, baseCy, glowRadius,
            intArrayOf(0x2BD6B084, 0x2BD6B084, 0x00D6B084),
            floatArrayOf(0f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    backCanvas.drawCircle(cx, baseCy, glowRadius, glowPaint)

    val orbitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.85f * dpr
        color = 0x21AABEE6
    }
    drawOrbitHalfOnCanvas(backCanvas, cx, baseCy, radiusPx, 180f, orbitPaint)

    // 3. Cached Jupiter sphere + front orbits composited into one single bitmap
    val planetBmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val planetCanvas = AndroidCanvas(planetBmp)
    val rawSphere = JupiterTextureCache.buildSphereBitmap(radiusPx)
    val sphereDst = (radiusPx * 2f).roundToInt() + 2
    val dstRect = RectF(
        cx - sphereDst * 0.5f,
        baseCy - sphereDst * 0.5f,
        cx + sphereDst * 0.5f,
        baseCy + sphereDst * 0.5f
    )
    planetCanvas.drawBitmap(rawSphere, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    rawSphere.recycle()

    orbitPaint.color = 0x42AABEE6
    drawOrbitHalfOnCanvas(planetCanvas, cx, baseCy, radiusPx, 0f, orbitPaint)

    // 4. Cached vector document icon bitmaps
    val iconScale = dpr * unit * ICON_SIZE_SCALE * 1.08f
    val iconBitmaps = Array(ORBIT_DOCS.size) { i ->
        buildOrbitDocBitmap(ORBIT_DOCS[i].label, ORBIT_DOCS[i].bandColor, iconScale).asImageBitmap()
    }
    val iconWidths = IntArray(ORBIT_DOCS.size) { iconBitmaps[it].width }
    val iconHeights = IntArray(ORBIT_DOCS.size) { iconBitmaps[it].height }

    return CachedJupiterScene(
        widthPx = widthPx,
        heightPx = heightPx,
        radiusPx = radiusPx,
        unit = unit,
        cx = cx,
        baseCy = baseCy,
        bgStarsBitmap = bgBmp.asImageBitmap(),
        backOrbitsBitmap = backBmp.asImageBitmap(),
        planetAndFrontOrbitsBitmap = planetBmp.asImageBitmap(),
        planetDstSize = sphereDst,
        icons = iconBitmaps,
        iconWidths = iconWidths,
        iconHeights = iconHeights
    )
}

private fun drawOrbitHalfOnCanvas(
    c: AndroidCanvas,
    cx: Float,
    cy: Float,
    radiusPx: Float,
    startAngleDeg: Float,
    paint: Paint
) {
    c.save()
    c.rotate(TILT_DEG, cx, cy)
    val oval = RectF()
    for (orbit in ORBITS) {
        val rx = radiusPx * orbit.radiusFactor
        val ry = rx * FLAT
        oval.set(cx - rx, cy - ry, cx + rx, cy + ry)
        c.drawArc(oval, startAngleDeg, 180f, false, paint)
    }
    c.restore()
}

private fun buildOrbitDocBitmap(label: String, bandColor: Int, scalePx: Float): Bitmap {
    val w = max(1, ceil(38.0 * scalePx).toInt())
    val h = max(1, ceil(46.0 * scalePx).toInt())
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    c.scale(scalePx, scalePx)
    c.translate(2f, 2f)

    val body = AndroidPath().apply {
        moveTo(4f, 0f)
        lineTo(23f, 0f)
        lineTo(34f, 11f)
        lineTo(34f, 38f)
        quadTo(34f, 42f, 30f, 42f)
        lineTo(4f, 42f)
        quadTo(0f, 42f, 0f, 38f)
        lineTo(0f, 4f)
        quadTo(0f, 0f, 4f, 0f)
        close()
    }

    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 34f, 42f,
            0xFF39435C.toInt(),
            0xFF111727.toInt(),
            Shader.TileMode.CLAMP
        )
    }
    c.drawPath(body, bodyPaint)

    val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bandColor }
    c.drawRect(0f, 24.5f, 34f, 37.5f, bandPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x73E1E8FF
        strokeWidth = 0.9f
    }
    c.drawPath(body, borderPaint)

    val flap = AndroidPath().apply {
        moveTo(23f, 0f)
        lineTo(23f, 8f)
        quadTo(23f, 11f, 26f, 11f)
        lineTo(34f, 11f)
        close()
    }
    val flapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4DE1E8FF }
    c.drawPath(flap, flapPaint)

    val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xBFE1E8FF.toInt()
        strokeWidth = 1.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    drawDocGlyph(c, label, glyphPaint)

    val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFFFFF.toInt()
        strokeWidth = 1.4f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    label.forEachIndexed { idx, ch ->
        c.save()
        c.translate(7.6f + idx * 7.4f, 27.6f)
        c.scale(1f, 1.12f)
        drawVectorLetter(c, ch, letterPaint)
        c.restore()
    }

    return bmp
}

private fun drawDocGlyph(c: AndroidCanvas, label: String, p: Paint) {
    val path = AndroidPath()
    when (label) {
        "PDF" -> {
            path.moveTo(9f, 6f); path.lineTo(19f, 6f); path.lineTo(19f, 22f)
            path.lineTo(14f, 18.4f); path.lineTo(9f, 22f); path.close()
            c.drawPath(path, p)
        }
        "DOC" -> {
            c.drawLine(6f, 8f, 19f, 8f, p)
            c.drawLine(6f, 12.5f, 28f, 12.5f, p)
            c.drawLine(6f, 17f, 28f, 17f, p)
            c.drawLine(6f, 21.5f, 20f, 21.5f, p)
        }
        "XLS" -> {
            c.drawRoundRect(RectF(6f, 7f, 28f, 22f), 1.5f, 1.5f, p)
            c.drawLine(6f, 12f, 28f, 12f, p)
            c.drawLine(6f, 17f, 28f, 17f, p)
            c.drawLine(13.5f, 7f, 13.5f, 22f, p)
        }
        "PPT" -> {
            val pie = AndroidPath().apply {
                moveTo(15f, 7f)
                arcTo(RectF(7.5f, 7f, 22.5f, 22f), -90f, -270f, false)
                lineTo(15f, 14.5f)
                close()
            }
            c.drawPath(pie, p)
            val slice = AndroidPath().apply {
                moveTo(18.5f, 5.5f)
                arcTo(RectF(12.5f, 5.5f, 24.5f, 17.5f), -90f, 90f, false)
                lineTo(18.5f, 11.5f)
                close()
            }
            c.drawPath(slice, p)
        }
        "TXT" -> {
            path.moveTo(6f, 9.5f); path.lineTo(6f, 7f); path.lineTo(18f, 7f); path.lineTo(18f, 9.5f)
            c.drawPath(path, p)
            c.drawLine(12f, 7f, 12f, 22f, p)
            c.drawLine(9.5f, 22f, 14.5f, 22f, p)
            c.drawLine(20f, 14f, 28f, 14f, p)
            c.drawLine(20f, 18f, 28f, 18f, p)
            c.drawLine(20f, 22f, 28f, 22f, p)
        }
        "IMG" -> {
            c.drawRoundRect(RectF(6f, 7f, 28f, 22f), 2f, 2f, p)
            c.drawCircle(12f, 12f, 1.8f, p)
            path.moveTo(8f, 21f); path.lineTo(15.5f, 14.5f); path.lineTo(20f, 19f)
            path.lineTo(23f, 16.5f); path.lineTo(28f, 21f)
            c.drawPath(path, p)
        }
    }
}

private fun drawVectorLetter(c: AndroidCanvas, ch: Char, p: Paint) {
    val path = AndroidPath()
    when (ch) {
        'P' -> {
            path.moveTo(0f, 6f); path.lineTo(0f, 0f); path.lineTo(2.4f, 0f)
            path.cubicTo(4.6f, 0f, 4.6f, 3.2f, 2.4f, 3.2f); path.lineTo(0f, 3.2f)
        }
        'D' -> {
            path.moveTo(0f, 0f); path.lineTo(0f, 6f); path.lineTo(1.4f, 6f)
            path.cubicTo(5f, 6f, 5f, 0f, 1.4f, 0f); path.close()
        }
        'F' -> {
            path.moveTo(4f, 0f); path.lineTo(0f, 0f); path.lineTo(0f, 6f)
            path.moveTo(0f, 3f); path.lineTo(3f, 3f)
        }
        'O' -> path.addOval(RectF(0f, 0f, 4f, 6f), AndroidPath.Direction.CW)
        'C' -> {
            path.moveTo(4f, 0.9f)
            path.cubicTo(2.4f, -0.8f, 0f, 0.2f, 0f, 3f)
            path.cubicTo(0f, 5.8f, 2.4f, 6.8f, 4f, 5.1f)
        }
        'X' -> {
            path.moveTo(0f, 0f); path.lineTo(4f, 6f)
            path.moveTo(4f, 0f); path.lineTo(0f, 6f)
        }
        'L' -> { path.moveTo(0f, 0f); path.lineTo(0f, 6f); path.lineTo(3.6f, 6f) }
        'S' -> {
            path.moveTo(3.8f, 0.8f)
            path.cubicTo(2.6f, -0.5f, 0.2f, 0f, 0.2f, 1.5f)
            path.cubicTo(0.2f, 3f, 3.9f, 3f, 3.9f, 4.5f)
            path.cubicTo(3.9f, 6f, 1.4f, 6.5f, 0.1f, 5.2f)
        }
        'T' -> { path.moveTo(0f, 0f); path.lineTo(4f, 0f); path.moveTo(2f, 0f); path.lineTo(2f, 6f) }
        'I' -> {
            path.moveTo(2f, 0f); path.lineTo(2f, 6f)
            path.moveTo(0.8f, 0f); path.lineTo(3.2f, 0f)
            path.moveTo(0.8f, 6f); path.lineTo(3.2f, 6f)
        }
        'M' -> {
            path.moveTo(0f, 6f); path.lineTo(0f, 0f); path.lineTo(2f, 3f)
            path.lineTo(4f, 0f); path.lineTo(4f, 6f)
        }
        'G' -> {
            path.moveTo(4f, 0.9f)
            path.cubicTo(2.4f, -0.8f, 0f, 0.2f, 0f, 3f)
            path.cubicTo(0f, 5.8f, 2.4f, 6.8f, 4f, 5.1f)
            path.lineTo(4f, 3.2f); path.lineTo(2.3f, 3.2f)
        }
    }
    c.drawPath(path, p)
}

private class OrbitDrawItem(
    var docIndex: Int = 0,
    var depth: Float = 0f,
    var x: Float = 0f,
    var y: Float = 0f
)

/**
 * High-FPS Jupiter Orbit Header:
 * - Planet, warm glow, stars, and back/front rings are baked ONCE off the main thread into bitmaps.
 * - ONLY the 6 orbiting document icons animate each frame.
 * - Elapsed time and scroll offset are read strictly in the draw phase (zero recomposition).
 * - Zero object allocations during draw.
 * - Automatically pauses when scrolled off-screen, backgrounded, disabled in Settings,
 *   or when system animations are turned off.
 */
@Composable
fun JupiterOrbitCanvas(
    animationEnabled: Boolean,
    centerYFraction: Float,
    scrollOffsetProvider: () -> Float,
    isOnScreenProvider: () -> Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val systemAnimationsOn = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        }.getOrDefault(true)
    }

    val isOnScreen by remember { derivedStateOf { isOnScreenProvider() } }
    val shouldAnimate = animationEnabled && isResumed && isOnScreen && systemAnimationsOn

    val density = LocalDensity.current.density
    var canvasWidthPx by remember { mutableStateOf(0) }
    var canvasHeightPx by remember { mutableStateOf(0) }
    var canvasDensity by remember { mutableFloatStateOf(density) }
    var cachedScene by remember { mutableStateOf<CachedJupiterScene?>(null) }

    LaunchedEffect(canvasWidthPx, canvasHeightPx, canvasDensity, centerYFraction) {
        if (canvasWidthPx > 0 && canvasHeightPx > 0) {
            val hit = JupiterSceneCache.get(canvasWidthPx, canvasHeightPx, canvasDensity, centerYFraction)
            if (hit != null) {
                cachedScene = hit
            } else {
                val built = withContext(Dispatchers.Default) {
                    buildSceneOffThread(canvasWidthPx, canvasHeightPx, canvasDensity, centerYFraction)
                }
                JupiterSceneCache.put(canvasWidthPx, canvasHeightPx, canvasDensity, centerYFraction, built)
                cachedScene = built
            }
        }
    }

    val elapsedSecState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSecState.floatValue += dt
                }
                lastNanos = frameNanos
            }
        }
    }

    val sortBuffer = remember { Array(ORBIT_DOCS.size) { OrbitDrawItem(docIndex = it) } }

    Spacer(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0 &&
                    (size.width != canvasWidthPx || size.height != canvasHeightPx || density != canvasDensity)
                ) {
                    canvasWidthPx = size.width
                    canvasHeightPx = size.height
                    canvasDensity = density
                    JupiterSceneCache.get(size.width, size.height, density, centerYFraction)?.let {
                        cachedScene = it
                    }
                }
            }
            .drawWithCache {
                val cosTilt = cos(TILT_RAD)
                val sinTilt = sin(TILT_RAD)

                onDrawBehind {
                    val scene = cachedScene
                    if (scene == null) {
                        // Instant deep-space fill while the cached scene builds off-thread
                        drawRect(color = androidx.compose.ui.graphics.Color(0xFF060A16))
                        return@onDrawBehind
                    }

                    val t = elapsedSecState.floatValue
                    val parallaxY = -scrollOffsetProvider() * 0.18f

                    // 1. Static cached sky + stars + scrim
                    drawImage(image = scene.bgStarsBitmap)

                    // 2. Compute & depth-sort the 6 orbiting document icons in-place (zero allocation)
                    val cx = scene.cx
                    val cy = scene.baseCy
                    val r = scene.radiusPx
                    for (i in ORBIT_DOCS.indices) {
                        val doc = ORBIT_DOCS[i]
                        val orbit = ORBITS[doc.orbitIndex]
                        val angle = doc.startAngle + t * TAU / orbit.periodSec
                        val ex = cos(angle) * r * orbit.radiusFactor
                        val ey = sin(angle) * r * orbit.radiusFactor * FLAT
                        val item = sortBuffer[i]
                        item.docIndex = i
                        item.depth = sin(angle)
                        item.x = cx + ex * cosTilt - ey * sinTilt
                        item.y = cy + ex * sinTilt + ey * cosTilt
                    }
                    for (i in 1 until sortBuffer.size) {
                        val key = sortBuffer[i]
                        val keyDepth = key.depth
                        var j = i - 1
                        while (j >= 0 && sortBuffer[j].depth > keyDepth) {
                            sortBuffer[j + 1] = sortBuffer[j]
                            j--
                        }
                        sortBuffer[j + 1] = key
                    }

                    // 3. Draw cached back orbits, back icons, cached Jupiter + front orbits, front icons
                    translate(top = parallaxY) {
                        drawImage(image = scene.backOrbitsBitmap)

                        for (item in sortBuffer) {
                            if (item.depth < 0f) {
                                drawCachedOrbitIcon(item, scene, density)
                            }
                        }

                        drawImage(image = scene.planetAndFrontOrbitsBitmap)

                        for (item in sortBuffer) {
                            if (item.depth >= 0f) {
                                drawCachedOrbitIcon(item, scene, density)
                            }
                        }
                    }
                }
            }
    )
}

private fun DrawScope.drawCachedOrbitIcon(
    item: OrbitDrawItem,
    scene: CachedJupiterScene,
    dpr: Float
) {
    val idx = item.docIndex
    val bmp = scene.icons[idx]
    val k = (0.86f + 0.20f * item.depth) * scene.unit * ICON_SIZE_SCALE * dpr
    val drawW = (38f * k).roundToInt().coerceAtLeast(1)
    val drawH = (46f * k).roundToInt().coerceAtLeast(1)
    val alpha = (0.78f + 0.22f * item.depth).coerceIn(0f, 1f)
    drawImage(
        image = bmp,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(scene.iconWidths[idx], scene.iconHeights[idx]),
        dstOffset = IntOffset(
            (item.x - drawW * 0.5f).roundToInt(),
            (item.y - drawH * 0.5f).roundToInt()
        ),
        dstSize = IntSize(drawW, drawH),
        alpha = alpha
    )
}
