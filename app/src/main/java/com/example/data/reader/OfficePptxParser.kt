package com.example.data.reader

import com.example.data.reader.ZipXmlUtils.attrCompat
import com.example.data.reader.ZipXmlUtils.localNameCompat
import com.example.data.reader.ZipXmlUtils.newParser
import com.example.data.reader.ZipXmlUtils.parseRelationships
import com.example.data.reader.ZipXmlUtils.readDownscaledImageDataUri
import com.example.data.reader.ZipXmlUtils.readEntryBytes
import com.example.data.reader.ZipXmlUtils.sanitizeHexColor
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.Locale
import java.util.zip.ZipFile

/**
 * Pure-Kotlin PPTX parser backed by java.util.zip.ZipFile and android.util.Xml.newPullParser.
 * - Slide order from ppt/presentation.xml and ppt/_rels/presentation.xml.rels
 * - Exact slide size from p:sldSz (true aspect ratio + exact CSS --pt scaling so text fits boxes)
 * - Resolves group shapes (p:grpSp) recursively onto slide coordinates
 * - Parses slide background fills, shape fills/borders, vertical alignment, insets, bullets,
 *   inherited defRPr/lstStyle font sizes, line spacing, tables (a:tbl), and embedded pictures (r:embed)
 * - Keeps text readable with zero clipping and shows "Simplified view" banner at the top
 */
object OfficePptxParser {

    private const val DEFAULT_SLIDE_CX = 12_192_000L // 16:9 standard EMU width (960 pt)
    private const val DEFAULT_SLIDE_CY = 6_858_000L  // 16:9 standard EMU height (540 pt)
    private const val EMU_PER_PT = 12_700.0
    private const val MAX_INLINE_IMAGES = 32
    private const val MAX_TOTAL_IMAGE_B64_CHARS = 7_500_000

    private data class SlidePresentationInfo(
        val slidePaths: List<String>,
        val slideCx: Long,
        val slideCy: Long
    )

    private data class SlideElement(
        val html: String,
        val leftPct: Float?,
        val topPct: Float?,
        val widthPct: Float?,
        val heightPct: Float?,
        val extraCss: String = ""
    )

    private data class ParsedSlide(
        val backgroundHex: String?,
        val elements: List<SlideElement>
    )

    private data class Transform(
        val x: Long? = null,
        val y: Long? = null,
        val cx: Long? = null,
        val cy: Long? = null
    ) {
        val isComplete: Boolean
            get() = x != null && y != null && cx != null && cy != null && cx > 0L && cy > 0L
    }

    private data class GroupTransform(
        val offX: Double = 0.0,
        val offY: Double = 0.0,
        val extX: Double = 1.0,
        val extY: Double = 1.0,
        val chOffX: Double = 0.0,
        val chOffY: Double = 0.0,
        val chExtX: Double = 1.0,
        val chExtY: Double = 1.0
    ) {
        val isValid: Boolean get() = extX > 0.0 && extY > 0.0 && chExtX > 0.0 && chExtY > 0.0

        fun mapRect(x: Double, y: Double, cx: Double, cy: Double): DoubleArray {
            if (!isValid) return doubleArrayOf(x, y, cx, cy)
            val sx = extX / chExtX
            val sy = extY / chExtY
            return doubleArrayOf(
                offX + (x - chOffX) * sx,
                offY + (y - chOffY) * sy,
                cx * sx,
                cy * sy
            )
        }
    }

    fun parse(file: File, isDark: Boolean): ParsedDocument.RichHtmlDocument {
        ZipFile(file).use { zip ->
            val info = readPresentationInfo(zip)
            val slidePaths = info.slidePaths.ifEmpty {
                findFallbackSlides(zip)
            }
            if (slidePaths.isEmpty()) {
                return ParsedDocument.RichHtmlDocument(
                    html = buildBaseDocumentHtml(
                        "<div class=\"simplified-banner\">Simplified view</div>" +
                            "<div class=\"doc-page\"><p>No readable slides found in this presentation.</p></div>",
                        isDark = isDark,
                        isSlideLayout = true
                    ),
                    totalPages = 1,
                    isSimplifiedSlides = true
                )
            }

            val aspectRatioCss = run {
                val w = info.slideCx.coerceAtLeast(1L).toDouble()
                val h = info.slideCy.coerceAtLeast(1L).toDouble()
                String.format(Locale.US, "%.4f", (w / h).coerceIn(0.5, 3.0))
            }
            val slideWidthPt = (info.slideCx.coerceAtLeast(1L).toDouble() / EMU_PER_PT).coerceIn(200.0, 2400.0)
            val slideWidthPtStr = String.format(Locale.US, "%.2f", slideWidthPt)

            val imageCache = HashMap<String, String?>()
            var imageCount = 0
            var totalB64Chars = 0

            val body = StringBuilder()
            body.append("<div class=\"simplified-banner\">Simplified view &middot; ${slidePaths.size} slide${if (slidePaths.size == 1) "" else "s"}</div>")

            slidePaths.forEachIndexed { idx, slidePath ->
                val slideBytes = readEntryBytes(zip, slidePath) ?: return@forEachIndexed
                val slideFileName = slidePath.substringAfterLast('/')
                val slideDir = slidePath.substringBeforeLast('/', "ppt/slides") + "/"
                val relsPath = "${slideDir}_rels/$slideFileName.rels"
                val rels = parseRelationships(zip, relsPath, slideDir)

                val parsedSlide = parseSlide(
                    slideBytes = slideBytes,
                    slideCx = info.slideCx,
                    slideCy = info.slideCy,
                    resolveImage = { embedId ->
                        if (embedId.isNullOrBlank()) return@parseSlide null
                        val target = rels[embedId] ?: return@parseSlide null
                        if (imageCache.containsKey(target)) return@parseSlide imageCache[target]
                        if (imageCount >= MAX_INLINE_IMAGES || totalB64Chars >= MAX_TOTAL_IMAGE_B64_CHARS) {
                            return@parseSlide null
                        }
                        val uri = readDownscaledImageDataUri(zip, target, maxEdgePx = 1080)
                        if (uri != null) {
                            imageCount++
                            totalB64Chars += uri.length
                        }
                        imageCache[target] = uri
                        uri
                    }
                )

                val positioned = parsedSlide.elements.filter {
                    it.leftPct != null && it.topPct != null && it.widthPct != null && it.heightPct != null
                }
                val stacked = parsedSlide.elements.filter {
                    it.leftPct == null || it.topPct == null || it.widthPct == null || it.heightPct == null
                }

                val bgStyle = parsedSlide.backgroundHex?.let { "background:$it;" } ?: "background:#FFFFFF;"
                val canvasBaseStyle = "aspect-ratio:$aspectRatioCss;--pt:calc(var(--sw) / $slideWidthPtStr);font-size:calc(var(--pt) * 14);$bgStyle"

                body.append("<div class=\"slide-card\">")
                body.append("<div class=\"slide-header\"><span>Slide ${idx + 1}</span><span>${idx + 1} / ${slidePaths.size}</span></div>")

                if (positioned.isNotEmpty()) {
                    body.append("<div class=\"slide-canvas\" style=\"$canvasBaseStyle\">")
                    for (el in positioned) {
                        val l = String.format(Locale.US, "%.2f", el.leftPct!!.coerceIn(-5f, 99f))
                        val t = String.format(Locale.US, "%.2f", el.topPct!!.coerceIn(-5f, 99f))
                        val w = String.format(Locale.US, "%.2f", el.widthPct!!.coerceIn(0.5f, 105f))
                        val h = String.format(Locale.US, "%.2f", el.heightPct!!.coerceIn(0.5f, 105f))
                        body.append("<div class=\"slide-shape\" style=\"left:$l%;top:$t%;width:$w%;height:$h%;${el.extraCss}\">")
                        body.append(el.html)
                        body.append("</div>")
                    }
                    body.append("</div>")
                }

                if (stacked.isNotEmpty()) {
                    val stackedStyle = if (positioned.isEmpty()) {
                        " style=\"$canvasBaseStyle;overflow:auto;\""
                    } else {
                        " style=\"font-size:calc(var(--sw) / $slideWidthPtStr * 14);border-top:1px solid rgba(17,24,39,0.08);\""
                    }
                    body.append("<div class=\"slide-stack\"$stackedStyle>")
                    for (el in stacked) {
                        body.append(el.html)
                    }
                    body.append("</div>")
                } else if (positioned.isEmpty()) {
                    body.append("<div class=\"slide-canvas\" style=\"$canvasBaseStyle;display:flex;align-items:center;justify-content:center;opacity:0.55;\">")
                    body.append("(Empty slide)")
                    body.append("</div>")
                }

                body.append("</div>")
            }

            return ParsedDocument.RichHtmlDocument(
                html = buildBaseDocumentHtml(
                    bodyHtml = body.toString(),
                    isDark = isDark,
                    isSlideLayout = true
                ),
                totalPages = slidePaths.size.coerceAtLeast(1),
                isSimplifiedSlides = true
            )
        }
    }

    private fun readPresentationInfo(zip: ZipFile): SlidePresentationInfo {
        val bytes = readEntryBytes(zip, "ppt/presentation.xml")
            ?: return SlidePresentationInfo(emptyList(), DEFAULT_SLIDE_CX, DEFAULT_SLIDE_CY)
        val rels = parseRelationships(zip, "ppt/_rels/presentation.xml.rels", "ppt/")
        val slidePaths = mutableListOf<String>()
        var cx = DEFAULT_SLIDE_CX
        var cy = DEFAULT_SLIDE_CY

        try {
            val p = newParser(bytes)
            var event = p.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (p.localNameCompat()) {
                        "sldSz" -> {
                            p.attrCompat("cx")?.toLongOrNull()?.takeIf { it > 0L }?.let { cx = it }
                            p.attrCompat("cy")?.toLongOrNull()?.takeIf { it > 0L }?.let { cy = it }
                        }
                        "sldId" -> {
                            val rId = p.getAttributeValue(null, "r:id")
                                ?: p.attrCompat("r:id")
                                ?: p.attrCompat("id")
                            val target = rId?.let { rels[it] }
                            if (!target.isNullOrBlank()) {
                                slidePaths.add(target)
                            }
                        }
                    }
                }
                event = p.next()
            }
        } catch (_: Throwable) {
            // Fall back to enumerating slides
        }

        return SlidePresentationInfo(slidePaths, cx, cy)
    }

    private fun findFallbackSlides(zip: ZipFile): List<String> {
        val names = mutableListOf<String>()
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val name = entries.nextElement().name.replace('\\', '/')
            if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml", true)) {
                names.add(name)
            }
        }
        return names.sortedBy { n ->
            n.substringAfter("slide").substringBefore('.').toIntOrNull() ?: Int.MAX_VALUE
        }
    }

    private fun parseSlide(
        slideBytes: ByteArray,
        slideCx: Long,
        slideCy: Long,
        resolveImage: (String?) -> String?
    ): ParsedSlide {
        val elements = mutableListOf<SlideElement>()
        var slideBgHex: String? = null

        val p = newParser(slideBytes)
        var event = p.eventType

        // Group shape stack
        val groupStack = ArrayDeque<GroupTransform>()
        var inGrpSpPr = false
        var grpHasOff = false
        var grpHasExt = false
        var grpHasChOff = false
        var grpHasChExt = false
        var pendingGrpXfrm = GroupTransform()
        val grpTagDepths = ArrayDeque<Int>()

        var depth = 0
        var inBg = false
        var inBgPr = false
        var inSp = false
        var inPic = false
        var inGraphicFrame = false
        var inSpPr = false
        var inLn = false
        var inXfrm = false
        var inTxBody = false
        var inLstStyle = false
        var inP = false
        var inPPr = false
        var inR = false
        var inRPr = false
        var inDefRPr = false
        var inEndParaRPr = false
        var inT = false
        var inSolidFill = false
        var inNoFill = false
        var inLnSpc = false

        // Tables inside graphicFrame
        var inTbl = false
        var inTr = false
        var inTc = false
        val tblHtml = StringBuilder()
        var tcBuf = StringBuilder()

        var curXfrm = Transform()
        var shapeFillHex: String? = null
        var shapeBorderHex: String? = null
        var shapeBorderWidthPt: Float? = null
        var shapeNoFill = false
        var bodyAnchor = "flex-start"
        var bodyInsCss = ""
        var defaultShapeFontPt: Float? = null
        var defaultParaFontPt: Float? = null
        var pLineHeight: Float? = null
        var pBulletChar: String? = null

        val shapeHtml = StringBuilder()
        var picEmbedId: String? = null

        var pAlign: String? = null
        val pBuf = StringBuilder()
        var runBold = false
        var runItalic = false
        var runUnderline = false
        var runColor: String? = null
        var runSizePt: Float? = null
        val runBuf = StringBuilder()

        fun resolveRect(xfrm: Transform): FloatArray? {
            if (!xfrm.isComplete || slideCx <= 0L || slideCy <= 0L) return null
            var rect = doubleArrayOf(
                xfrm.x!!.toDouble(),
                xfrm.y!!.toDouble(),
                xfrm.cx!!.toDouble(),
                xfrm.cy!!.toDouble()
            )
            // Apply group transforms from innermost out to slide root
            for (i in groupStack.indices.reversed()) {
                rect = groupStack[i].mapRect(rect[0], rect[1], rect[2], rect[3])
            }
            return floatArrayOf(
                (rect[0] / slideCx.toDouble()).toFloat() * 100f,
                (rect[1] / slideCy.toDouble()).toFloat() * 100f,
                (rect[2] / slideCx.toDouble()).toFloat() * 100f,
                (rect[3] / slideCy.toDouble()).toFloat() * 100f
            )
        }

        fun addElement(html: String, xfrm: Transform, extraCss: String = "") {
            if (html.isBlank()) return
            val rect = resolveRect(xfrm)
            if (rect != null) {
                elements.add(
                    SlideElement(
                        html = html,
                        leftPct = rect[0],
                        topPct = rect[1],
                        widthPct = rect[2],
                        heightPct = rect[3],
                        extraCss = extraCss
                    )
                )
            } else {
                elements.add(SlideElement(html, null, null, null, null, extraCss))
            }
        }

        fun formatFontCss(pt: Float): String {
            val safe = pt.coerceIn(5f, 160f)
            return String.format(Locale.US, "font-size:calc(var(--pt) * %.2f)", safe)
        }

        fun flushRun() {
            if (runBuf.isEmpty()) return
            val effectivePt = runSizePt ?: defaultParaFontPt ?: defaultShapeFontPt
            val styles = mutableListOf<String>()
            runColor?.let { styles.add("color:$it") }
            effectivePt?.let { styles.add(formatFontCss(it)) }
            if (runUnderline) styles.add("text-decoration:underline")
            val styleAttr = if (styles.isNotEmpty()) " style=\"${styles.joinToString(";")}\"" else ""
            val target = if (inTc) tcBuf else pBuf
            if (runBold) target.append("<strong>")
            if (runItalic) target.append("<em>")
            if (styleAttr.isNotEmpty()) target.append("<span$styleAttr>")
            target.append(runBuf)
            if (styleAttr.isNotEmpty()) target.append("</span>")
            if (runItalic) target.append("</em>")
            if (runBold) target.append("</strong>")
            runBuf.setLength(0)
        }

        fun flushParagraph() {
            flushRun()
            if (inTc) {
                if (tcBuf.isNotEmpty() && !tcBuf.endsWith("<br/>")) {
                    tcBuf.append("<br/>")
                }
                pAlign = null
                pLineHeight = null
                pBulletChar = null
                defaultParaFontPt = null
                return
            }
            val text = pBuf.toString().trim()
            pBuf.setLength(0)
            if (text.isNotEmpty()) {
                val bulletPrefix = pBulletChar?.takeIf { it.isNotBlank() }?.let { "${it.escapeHtml()} " }.orEmpty()
                val pStyles = mutableListOf("margin:0", "padding:0")
                pAlign?.let { pStyles.add("text-align:$it") }
                pLineHeight?.let { lh ->
                    pStyles.add(String.format(Locale.US, "line-height:%.2f", lh.coerceIn(0.9f, 2.2f)))
                }
                defaultParaFontPt?.let { pStyles.add(formatFontCss(it)) }
                shapeHtml.append("<p style=\"${pStyles.joinToString(";")}\">")
                    .append(bulletPrefix)
                    .append(text)
                    .append("</p>")
            }
            pAlign = null
            pLineHeight = null
            pBulletChar = null
            defaultParaFontPt = null
        }

        while (event != XmlPullParser.END_DOCUMENT) {
            val tag = p.localNameCompat()
            when (event) {
                XmlPullParser.START_TAG -> {
                    depth++
                    when (tag) {
                        "bg" -> inBg = true
                        "bgPr" -> if (inBg) inBgPr = true
                        "grpSp" -> {
                            grpTagDepths.addLast(depth)
                            groupStack.addLast(GroupTransform())
                        }
                        "grpSpPr" -> if (groupStack.isNotEmpty()) {
                            inGrpSpPr = true
                            pendingGrpXfrm = GroupTransform()
                            grpHasOff = false
                            grpHasExt = false
                            grpHasChOff = false
                            grpHasChExt = false
                        }
                        "sp" -> {
                            inSp = true
                            curXfrm = Transform()
                            shapeHtml.setLength(0)
                            shapeFillHex = null
                            shapeBorderHex = null
                            shapeBorderWidthPt = null
                            shapeNoFill = false
                            bodyAnchor = "flex-start"
                            bodyInsCss = ""
                            defaultShapeFontPt = null
                        }
                        "pic" -> {
                            inPic = true
                            curXfrm = Transform()
                            picEmbedId = null
                        }
                        "graphicFrame" -> {
                            inGraphicFrame = true
                            curXfrm = Transform()
                            tblHtml.setLength(0)
                        }
                        "spPr" -> if (inSp || inPic) {
                            inSpPr = true
                            inNoFill = false
                        }
                        "ln" -> if (inSpPr) {
                            inLn = true
                            p.attrCompat("w")?.toLongOrNull()?.let { emuW ->
                                if (emuW > 0L) {
                                    shapeBorderWidthPt = (emuW.toDouble() / EMU_PER_PT).toFloat().coerceIn(0.4f, 6f)
                                }
                            }
                        }
                        "xfrm" -> {
                            if (inSpPr || inGraphicFrame || inGrpSpPr) {
                                inXfrm = true
                                if (!inGrpSpPr) curXfrm = Transform()
                            }
                        }
                        "off" -> if (inXfrm) {
                            val x = p.attrCompat("x")?.toLongOrNull()
                            val y = p.attrCompat("y")?.toLongOrNull()
                            if (inGrpSpPr && x != null && y != null) {
                                pendingGrpXfrm = pendingGrpXfrm.copy(offX = x.toDouble(), offY = y.toDouble())
                                grpHasOff = true
                            } else if (!inGrpSpPr) {
                                curXfrm = curXfrm.copy(x = x, y = y)
                            }
                        }
                        "ext" -> if (inXfrm) {
                            val cx = p.attrCompat("cx")?.toLongOrNull()
                            val cy = p.attrCompat("cy")?.toLongOrNull()
                            if (inGrpSpPr && cx != null && cy != null && cx > 0L && cy > 0L) {
                                pendingGrpXfrm = pendingGrpXfrm.copy(extX = cx.toDouble(), extY = cy.toDouble())
                                grpHasExt = true
                            } else if (!inGrpSpPr) {
                                curXfrm = curXfrm.copy(cx = cx, cy = cy)
                            }
                        }
                        "chOff" -> if (inXfrm && inGrpSpPr) {
                            val x = p.attrCompat("x")?.toLongOrNull()
                            val y = p.attrCompat("y")?.toLongOrNull()
                            if (x != null && y != null) {
                                pendingGrpXfrm = pendingGrpXfrm.copy(chOffX = x.toDouble(), chOffY = y.toDouble())
                                grpHasChOff = true
                            }
                        }
                        "chExt" -> if (inXfrm && inGrpSpPr) {
                            val cx = p.attrCompat("cx")?.toLongOrNull()
                            val cy = p.attrCompat("cy")?.toLongOrNull()
                            if (cx != null && cy != null && cx > 0L && cy > 0L) {
                                pendingGrpXfrm = pendingGrpXfrm.copy(chExtX = cx.toDouble(), chExtY = cy.toDouble())
                                grpHasChExt = true
                            }
                        }
                        "blip" -> if (inPic) {
                            picEmbedId = p.getAttributeValue(null, "r:embed")
                                ?: p.attrCompat("embed")
                                ?: p.getAttributeValue(null, "r:link")
                                ?: p.attrCompat("link")
                        }
                        "tbl" -> if (inGraphicFrame) {
                            inTbl = true
                            tblHtml.append("<table>")
                        }
                        "tr" -> if (inTbl) {
                            inTr = true
                            tblHtml.append("<tr>")
                        }
                        "tc" -> if (inTr) {
                            inTc = true
                            tcBuf = StringBuilder()
                        }
                        "txBody" -> if (inSp || inTc) inTxBody = true
                        "bodyPr" -> if (inTxBody && inSp) {
                            bodyAnchor = when (p.attrCompat("anchor")?.lowercase(Locale.ROOT)) {
                                "ctr" -> "center"
                                "b" -> "flex-end"
                                else -> "flex-start"
                            }
                            val lIns = p.attrCompat("lIns")?.toLongOrNull()?.let { it.toDouble() / EMU_PER_PT } ?: 4.0
                            val tIns = p.attrCompat("tIns")?.toLongOrNull()?.let { it.toDouble() / EMU_PER_PT } ?: 2.0
                            val rIns = p.attrCompat("rIns")?.toLongOrNull()?.let { it.toDouble() / EMU_PER_PT } ?: 4.0
                            val bIns = p.attrCompat("bIns")?.toLongOrNull()?.let { it.toDouble() / EMU_PER_PT } ?: 2.0
                            bodyInsCss = String.format(
                                Locale.US,
                                "padding:calc(var(--pt) * %.1f) calc(var(--pt) * %.1f) calc(var(--pt) * %.1f) calc(var(--pt) * %.1f);",
                                tIns.coerceIn(0.0, 36.0),
                                rIns.coerceIn(0.0, 36.0),
                                bIns.coerceIn(0.0, 36.0),
                                lIns.coerceIn(0.0, 36.0)
                            )
                        }
                        "lstStyle" -> if (inTxBody) inLstStyle = true
                        "p" -> if (inTxBody || inTc) {
                            inP = true
                            pAlign = null
                            pLineHeight = null
                            pBulletChar = null
                            defaultParaFontPt = null
                            pBuf.setLength(0)
                        }
                        "pPr" -> if (inP) {
                            inPPr = true
                            pAlign = when (p.attrCompat("algn")?.lowercase(Locale.ROOT)) {
                                "ctr" -> "center"
                                "r" -> "right"
                                "just" -> "justify"
                                else -> null
                            }
                        }
                        "lnSpc" -> if (inPPr) inLnSpc = true
                        "spcPct" -> if (inLnSpc) {
                            p.attrCompat("val")?.toFloatOrNull()?.let { pct ->
                                if (pct > 0f) pLineHeight = pct / 100_000f * 1.12f
                            }
                        }
                        "buChar" -> if (inPPr) {
                            pBulletChar = p.attrCompat("char")
                        }
                        "buNone" -> if (inPPr) {
                            pBulletChar = null
                        }
                        "defRPr" -> {
                            inDefRPr = true
                            val sz = p.attrCompat("sz")?.toFloatOrNull()?.div(100f)
                            if (sz != null && sz > 0f) {
                                if (inLstStyle && defaultShapeFontPt == null) {
                                    defaultShapeFontPt = sz
                                } else if (inPPr) {
                                    defaultParaFontPt = sz
                                }
                            }
                        }
                        "endParaRPr" -> {
                            inEndParaRPr = true
                            val sz = p.attrCompat("sz")?.toFloatOrNull()?.div(100f)
                            if (sz != null && sz > 0f && defaultParaFontPt == null) {
                                defaultParaFontPt = sz
                            }
                        }
                        "r" -> if (inP) {
                            inR = true
                            runBold = false
                            runItalic = false
                            runUnderline = false
                            runColor = null
                            runSizePt = null
                        }
                        "rPr" -> if (inR) {
                            inRPr = true
                            p.attrCompat("b")?.let { runBold = it == "1" || it.equals("true", true) }
                            p.attrCompat("i")?.let { runItalic = it == "1" || it.equals("true", true) }
                            p.attrCompat("u")?.let { runUnderline = !it.equals("none", true) }
                            p.attrCompat("sz")?.toFloatOrNull()?.let { hundredths ->
                                if (hundredths > 0f) runSizePt = hundredths / 100f
                            }
                        }
                        "noFill" -> if (inSpPr && !inLn) {
                            inNoFill = true
                            shapeNoFill = true
                        }
                        "solidFill" -> inSolidFill = true
                        "srgbClr" -> if (inSolidFill) {
                            val hex = sanitizeHexColor(p.attrCompat("val"))
                            if (hex != null) {
                                when {
                                    inRPr -> runColor = hex
                                    inBgPr && slideBgHex == null -> slideBgHex = hex
                                    inLn && inSpPr -> shapeBorderHex = hex
                                    inSpPr && !inDefRPr && !inEndParaRPr && !shapeNoFill -> shapeFillHex = hex
                                }
                            }
                        }
                        "t" -> if (inR) inT = true
                        "br" -> if (inP) {
                            val target = if (inTc) tcBuf else runBuf
                            target.append("<br/>")
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inT) {
                        val txt = p.text.orEmpty()
                        if (txt.isNotEmpty()) runBuf.append(txt.escapeHtml())
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "t" -> inT = false
                        "solidFill" -> inSolidFill = false
                        "noFill" -> inNoFill = false
                        "lnSpc" -> inLnSpc = false
                        "defRPr" -> inDefRPr = false
                        "endParaRPr" -> inEndParaRPr = false
                        "rPr" -> inRPr = false
                        "r" -> if (inR) {
                            flushRun()
                            inR = false
                        }
                        "pPr" -> inPPr = false
                        "p" -> if (inP) {
                            flushParagraph()
                            inP = false
                        }
                        "lstStyle" -> inLstStyle = false
                        "txBody" -> inTxBody = false
                        "tc" -> if (inTc) {
                            val cellContent = tcBuf.toString().removeSuffix("<br/>").ifBlank { "&nbsp;" }
                            tblHtml.append("<td>").append(cellContent).append("</td>")
                            inTc = false
                        }
                        "tr" -> if (inTr) {
                            tblHtml.append("</tr>")
                            inTr = false
                        }
                        "tbl" -> if (inTbl) {
                            tblHtml.append("</table>")
                            inTbl = false
                        }
                        "ln" -> inLn = false
                        "xfrm" -> {
                            inXfrm = false
                            if (inGrpSpPr && groupStack.isNotEmpty() && grpHasOff && grpHasExt && grpHasChOff && grpHasChExt) {
                                groupStack[groupStack.lastIndex] = pendingGrpXfrm
                            }
                        }
                        "grpSpPr" -> inGrpSpPr = false
                        "grpSp" -> {
                            if (grpTagDepths.isNotEmpty() && grpTagDepths.last() == depth) {
                                grpTagDepths.removeLast()
                                if (groupStack.isNotEmpty()) groupStack.removeLast()
                            }
                        }
                        "spPr" -> inSpPr = false
                        "bgPr" -> inBgPr = false
                        "bg" -> inBg = false
                        "sp" -> if (inSp) {
                            val content = shapeHtml.toString()
                            if (content.isNotBlank() || (shapeFillHex != null && !shapeNoFill) || shapeBorderHex != null) {
                                val css = buildString {
                                    append("justify-content:").append(bodyAnchor).append(';')
                                    append(bodyInsCss)
                                    if (shapeFillHex != null && !shapeNoFill) {
                                        append("background:").append(shapeFillHex).append(';')
                                    }
                                    if (shapeBorderHex != null) {
                                        val wPt = shapeBorderWidthPt ?: 0.75f
                                        append(
                                            String.format(
                                                Locale.US,
                                                "border:max(1px, calc(var(--pt) * %.2f)) solid %s;",
                                                wPt,
                                                shapeBorderHex
                                            )
                                        )
                                    }
                                }
                                addElement(content.ifBlank { "<span></span>" }, curXfrm, css)
                            }
                            shapeHtml.setLength(0)
                            inSp = false
                        }
                        "graphicFrame" -> if (inGraphicFrame) {
                            if (tblHtml.isNotEmpty()) {
                                addElement(tblHtml.toString(), curXfrm, "justify-content:flex-start;")
                                tblHtml.setLength(0)
                            }
                            inGraphicFrame = false
                        }
                        "pic" -> if (inPic) {
                            val dataUri = resolveImage(picEmbedId)
                            if (dataUri != null) {
                                val imgStyle = if (curXfrm.isComplete) {
                                    "width:100%;height:100%;object-fit:contain;margin:0;"
                                } else {
                                    "max-width:100%;height:auto;margin:6px auto;"
                                }
                                addElement("<img src=\"$dataUri\" style=\"$imgStyle\" alt=\"Slide image\" />", curXfrm)
                            }
                            picEmbedId = null
                            inPic = false
                        }
                    }
                    depth--
                }
            }
            event = p.next()
        }

        return ParsedSlide(backgroundHex = slideBgHex, elements = elements)
    }

    /**
     * Lightweight streaming text preview for huge PPTX presentations exceeding WebView memory limits.
     */
    fun parseLightPreview(
        file: File,
        maxSlides: Int = 80,
        previewNotice: String = "Large presentation — showing fast slide text preview."
    ): ParsedDocument.TextPagesDocument {
        val pages = mutableListOf<String>()
        ZipFile(file).use { zip ->
            val info = readPresentationInfo(zip)
            val slidePaths = info.slidePaths.ifEmpty { findFallbackSlides(zip) }
            val cap = slidePaths.size.coerceAtMost(maxSlides)
            for (idx in 0 until cap) {
                val entry = zip.getEntry(slidePaths[idx]) ?: continue
                val sb = StringBuilder()
                sb.append("Slide ${idx + 1} of ${slidePaths.size}\n\n")
                zip.getInputStream(entry).use { input ->
                    val p = android.util.Xml.newPullParser()
                    p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    p.setInput(input, "UTF-8")
                    var event = p.eventType
                    var inP = false
                    var inT = false
                    val pBuf = StringBuilder()
                    while (event != XmlPullParser.END_DOCUMENT) {
                        val tag = p.localNameCompat()
                        when (event) {
                            XmlPullParser.START_TAG -> when (tag) {
                                "p" -> {
                                    inP = true
                                    pBuf.setLength(0)
                                }
                                "t" -> if (inP) inT = true
                            }
                            XmlPullParser.TEXT -> if (inT) pBuf.append(p.text.orEmpty())
                            XmlPullParser.END_TAG -> when (tag) {
                                "t" -> inT = false
                                "p" -> if (inP) {
                                    inP = false
                                    val txt = pBuf.toString().trim()
                                    if (txt.isNotEmpty()) sb.append(txt).append("\n\n")
                                }
                            }
                        }
                        event = p.next()
                    }
                }
                pages.add(sb.toString().trimEnd())
            }
            if (slidePaths.size > maxSlides) {
                pages.add("… Showing first $maxSlides of ${slidePaths.size} slides to keep memory low.")
            }
        }
        return ParsedDocument.TextPagesDocument(
            pages = pages.ifEmpty { listOf("(No readable text in this presentation.)") },
            previewNotice = previewNotice
        )
    }
}
