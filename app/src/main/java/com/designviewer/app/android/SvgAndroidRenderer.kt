package com.designviewer.app.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.designviewer.app.model.SvgDocument
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline Android Canvas renderer for `.svg` vector files.
 */
object SvgAndroidRenderer {

    private data class DrawStyle(
        val fillColor: Int? = Color.BLACK,
        val strokeColor: Int? = null,
        val strokeWidth: Float = 1f,
        val opacity: Float = 1f,
        val fillOpacity: Float = 1f,
        val strokeOpacity: Float = 1f
    )

    fun render(svg: SvgDocument, targetMaxDimPx: Int = 2048): Bitmap {
        val doc = com.designviewer.app.parser.SafeXml.parse(
            svg.rawSvgXml.toByteArray(StandardCharsets.UTF_8),
            namespaceAware = true
        )
        val root = doc.documentElement

        val vbParts = svg.viewBox?.trim()?.split(Regex("""[\s,]+"""))?.mapNotNull { it.toFloatOrNull() }
        val vbX = if (vbParts != null && vbParts.size == 4) vbParts[0] else 0f
        val vbY = if (vbParts != null && vbParts.size == 4) vbParts[1] else 0f
        val vbW = if (vbParts != null && vbParts.size == 4 && vbParts[2] > 0f) vbParts[2] else svg.width
        val vbH = if (vbParts != null && vbParts.size == 4 && vbParts[3] > 0f) vbParts[3] else svg.height

        val scale = (targetMaxDimPx.toFloat() / maxOf(vbW, vbH)).coerceIn(0.25f, 16f)
        val bmpW = (vbW * scale).roundToInt().coerceIn(64, targetMaxDimPx)
        val bmpH = (vbH * scale).roundToInt().coerceIn(64, targetMaxDimPx)

        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.translate(-vbX, -vbY)

        drawChildren(canvas, root, DrawStyle())
        return bitmap
    }

    private fun drawChildren(canvas: Canvas, parent: Element, inherited: DrawStyle) {
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val child = nodes.item(i) as? Element ?: continue
            drawElement(canvas, child, inherited)
        }
    }

    private fun drawElement(canvas: Canvas, el: Element, inherited: DrawStyle) {
        val tag = (el.localName ?: el.tagName).lowercase()
        if (tag in setOf("defs", "title", "desc", "metadata", "style", "clippath", "mask")) return

        val styleMap = parseStyleAttr(el.getAttribute("style"))
        fun attr(name: String): String? {
            return el.getAttribute(name).ifBlank { null } ?: styleMap[name]
        }

        if (attr("display") == "none" || attr("visibility") == "hidden") return

        val style = DrawStyle(
            fillColor = attr("fill")?.let(::parseSvgColor) ?: inherited.fillColor,
            strokeColor = attr("stroke")?.let(::parseSvgColor) ?: inherited.strokeColor,
            strokeWidth = attr("stroke-width")?.let { parseNumeric(it) } ?: inherited.strokeWidth,
            opacity = (attr("opacity")?.toFloatOrNull() ?: 1f) * inherited.opacity,
            fillOpacity = (attr("fill-opacity")?.toFloatOrNull() ?: 1f) * inherited.fillOpacity,
            strokeOpacity = (attr("stroke-opacity")?.toFloatOrNull() ?: 1f) * inherited.strokeOpacity
        )

        val saveCount = canvas.save()
        attr("transform")?.let { applyTransform(canvas, it) }

        when (tag) {
            "g", "svg", "a" -> drawChildren(canvas, el, style)
            "rect" -> {
                val x = parseNumeric(el.getAttribute("x")) ?: 0f
                val y = parseNumeric(el.getAttribute("y")) ?: 0f
                val w = parseNumeric(el.getAttribute("width")) ?: 0f
                val h = parseNumeric(el.getAttribute("height")) ?: 0f
                val rx = parseNumeric(el.getAttribute("rx")) ?: 0f
                val ry = parseNumeric(el.getAttribute("ry")) ?: rx
                if (w > 0f && h > 0f) {
                    val path = Path().apply {
                        if (rx > 0f || ry > 0f) {
                            addRoundRect(RectF(x, y, x + w, y + h), rx, ry, Path.Direction.CW)
                        } else {
                            addRect(x, y, x + w, y + h, Path.Direction.CW)
                        }
                    }
                    paintPath(canvas, path, style)
                }
            }
            "circle" -> {
                val cx = parseNumeric(el.getAttribute("cx")) ?: 0f
                val cy = parseNumeric(el.getAttribute("cy")) ?: 0f
                val r = parseNumeric(el.getAttribute("r")) ?: 0f
                if (r > 0f) {
                    val path = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
                    paintPath(canvas, path, style)
                }
            }
            "ellipse" -> {
                val cx = parseNumeric(el.getAttribute("cx")) ?: 0f
                val cy = parseNumeric(el.getAttribute("cy")) ?: 0f
                val rx = parseNumeric(el.getAttribute("rx")) ?: 0f
                val ry = parseNumeric(el.getAttribute("ry")) ?: 0f
                if (rx > 0f && ry > 0f) {
                    val path = Path().apply {
                        addOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), Path.Direction.CW)
                    }
                    paintPath(canvas, path, style)
                }
            }
            "line" -> {
                val x1 = parseNumeric(el.getAttribute("x1")) ?: 0f
                val y1 = parseNumeric(el.getAttribute("y1")) ?: 0f
                val x2 = parseNumeric(el.getAttribute("x2")) ?: 0f
                val y2 = parseNumeric(el.getAttribute("y2")) ?: 0f
                val path = Path().apply {
                    moveTo(x1, y1)
                    lineTo(x2, y2)
                }
                paintPath(canvas, path, style.copy(fillColor = null))
            }
            "polyline", "polygon" -> {
                val pts = parseNumberTokens(el.getAttribute("points"))
                if (pts.size >= 4) {
                    val path = Path().apply {
                        moveTo(pts[0], pts[1])
                        var idx = 2
                        while (idx + 1 < pts.size) {
                            lineTo(pts[idx], pts[idx + 1])
                            idx += 2
                        }
                        if (tag == "polygon") close()
                    }
                    paintPath(canvas, path, style)
                }
            }
            "path" -> {
                val d = el.getAttribute("d")
                if (d.isNotBlank()) {
                    val path = parseSvgPath(d)
                    paintPath(canvas, path, style)
                }
            }
            "text" -> {
                val x = parseNumeric(el.getAttribute("x")) ?: 0f
                val y = parseNumeric(el.getAttribute("y")) ?: 0f
                val size = attr("font-size")?.let(::parseNumeric) ?: 16f
                val text = collectText(el)
                if (text.isNotBlank()) {
                    val color = style.fillColor ?: Color.BLACK
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = applyOpacity(color, style.opacity * style.fillOpacity)
                        textSize = size
                    }
                    canvas.drawText(text, x, y, paint)
                }
            }
        }
        canvas.restoreToCount(saveCount)
    }

    private fun collectText(el: Element): String {
        val sb = StringBuilder()
        val children = el.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.TEXT_NODE || n.nodeType == Node.CDATA_SECTION_NODE) {
                sb.append(n.textContent ?: "")
            } else if (n is Element) {
                sb.append(collectText(n))
            }
        }
        return sb.toString().trim()
    }

    private fun paintPath(canvas: Canvas, path: Path, style: DrawStyle) {
        if (style.fillColor != null) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.FILL
                color = applyOpacity(style.fillColor, style.opacity * style.fillOpacity)
            }
            canvas.drawPath(path, fillPaint)
        }
        if (style.strokeColor != null && style.strokeWidth > 0f) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = style.strokeWidth
                color = applyOpacity(style.strokeColor, style.opacity * style.strokeOpacity)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, strokePaint)
        }
    }

    private fun applyOpacity(color: Int, alphaMul: Float): Int {
        val baseA = Color.alpha(color)
        val a = (baseA * alphaMul.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun parseStyleAttr(styleStr: String): Map<String, String> {
        if (styleStr.isBlank()) return emptyMap()
        val map = HashMap<String, String>()
        for (part in styleStr.split(';')) {
            val colon = part.indexOf(':')
            if (colon > 0) {
                val k = part.substring(0, colon).trim().lowercase()
                val v = part.substring(colon + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) map[k] = v
            }
        }
        return map
    }

    private fun parseSvgColor(raw: String): Int? {
        val s = raw.trim().lowercase()
        if (s == "none" || s == "transparent") return null
        if (s.startsWith("#")) {
            return runCatching {
                if (s.length == 4) {
                    val r = s[1].toString().repeat(2)
                    val g = s[2].toString().repeat(2)
                    val b = s[3].toString().repeat(2)
                    Color.parseColor("#$r$g$b")
                } else {
                    Color.parseColor(s)
                }
            }.getOrNull()
        }
        if (s.startsWith("rgb(")) {
            val nums = parseNumberTokens(s.substring(4))
            if (nums.size >= 3) {
                return Color.rgb(
                    nums[0].roundToInt().coerceIn(0, 255),
                    nums[1].roundToInt().coerceIn(0, 255),
                    nums[2].roundToInt().coerceIn(0, 255)
                )
            }
        }
        return runCatching { Color.parseColor(s) }.getOrNull()
    }

    private fun parseNumeric(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return Regex("""-?\d+(?:\.\d+)?""").find(raw)?.value?.toFloatOrNull()
    }

    private fun parseNumberTokens(raw: String): List<Float> {
        return Regex("""-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?""")
            .findAll(raw)
            .mapNotNull { it.value.toFloatOrNull() }
            .toList()
    }

    private fun applyTransform(canvas: Canvas, transform: String) {
        val fnRegex = Regex("""(translate|scale|rotate|matrix)\(([^)]+)\)""")
        val m = Matrix()
        fnRegex.findAll(transform).forEach { match ->
            val fn = match.groupValues[1].lowercase()
            val args = parseNumberTokens(match.groupValues[2])
            when (fn) {
                "translate" -> if (args.isNotEmpty()) {
                    m.preTranslate(args[0], args.getOrElse(1) { 0f })
                }
                "scale" -> if (args.isNotEmpty()) {
                    val sx = args[0]
                    val sy = args.getOrElse(1) { sx }
                    m.preScale(sx, sy)
                }
                "rotate" -> if (args.isNotEmpty()) {
                    val deg = args[0]
                    if (args.size >= 3) m.preRotate(deg, args[1], args[2]) else m.preRotate(deg)
                }
                "matrix" -> if (args.size >= 6) {
                    val mat = Matrix()
                    mat.setValues(
                        floatArrayOf(
                            args[0], args[2], args[4],
                            args[1], args[3], args[5],
                            0f, 0f, 1f
                        )
                    )
                    m.preConcat(mat)
                }
            }
        }
        canvas.concat(m)
    }

    private fun parseSvgPath(d: String): Path {
        val path = Path()
        val tokens = Regex("""[a-zA-Z]|-?\d*\.?\d+(?:[eE][+-]?\d+)?""").findAll(d).map { it.value }.toList()
        var idx = 0
        var cmd = ' '
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f
        var lastCtrlX = 0f
        var lastCtrlY = 0f

        fun nextFloat(): Float = tokens[idx++].toFloatOrNull() ?: 0f
        fun hasNumber(): Boolean = idx < tokens.size && tokens[idx][0].let { it !in 'a'..'z' && it !in 'A'..'Z' }

        while (idx < tokens.size) {
            val tok = tokens[idx]
            if (tok.length == 1 && tok[0].isLetter()) {
                cmd = tok[0]
                idx++
            }
            when (cmd) {
                'M', 'm' -> {
                    var first = true
                    while (hasNumber()) {
                        var nx = nextFloat()
                        var ny = nextFloat()
                        if (cmd == 'm') { nx += curX; ny += curY }
                        if (first) {
                            path.moveTo(nx, ny)
                            startX = nx; startY = ny
                            first = false
                        } else {
                            path.lineTo(nx, ny)
                        }
                        curX = nx; curY = ny
                    }
                    lastCtrlX = curX; lastCtrlY = curY
                }
                'L', 'l' -> while (hasNumber()) {
                    var nx = nextFloat()
                    var ny = nextFloat()
                    if (cmd == 'l') { nx += curX; ny += curY }
                    path.lineTo(nx, ny)
                    curX = nx; curY = ny
                    lastCtrlX = curX; lastCtrlY = curY
                }
                'H', 'h' -> while (hasNumber()) {
                    var nx = nextFloat()
                    if (cmd == 'h') nx += curX
                    path.lineTo(nx, curY)
                    curX = nx
                    lastCtrlX = curX; lastCtrlY = curY
                }
                'V', 'v' -> while (hasNumber()) {
                    var ny = nextFloat()
                    if (cmd == 'v') ny += curY
                    path.lineTo(curX, ny)
                    curY = ny
                    lastCtrlX = curX; lastCtrlY = curY
                }
                'C', 'c' -> while (hasNumber()) {
                    var x1 = nextFloat(); var y1 = nextFloat()
                    var x2 = nextFloat(); var y2 = nextFloat()
                    var x3 = nextFloat(); var y3 = nextFloat()
                    if (cmd == 'c') {
                        x1 += curX; y1 += curY
                        x2 += curX; y2 += curY
                        x3 += curX; y3 += curY
                    }
                    path.cubicTo(x1, y1, x2, y2, x3, y3)
                    lastCtrlX = x2; lastCtrlY = y2
                    curX = x3; curY = y3
                }
                'S', 's' -> while (hasNumber()) {
                    val x1 = 2f * curX - lastCtrlX
                    val y1 = 2f * curY - lastCtrlY
                    var x2 = nextFloat(); var y2 = nextFloat()
                    var x3 = nextFloat(); var y3 = nextFloat()
                    if (cmd == 's') {
                        x2 += curX; y2 += curY
                        x3 += curX; y3 += curY
                    }
                    path.cubicTo(x1, y1, x2, y2, x3, y3)
                    lastCtrlX = x2; lastCtrlY = y2
                    curX = x3; curY = y3
                }
                'Q', 'q' -> while (hasNumber()) {
                    var x1 = nextFloat(); var y1 = nextFloat()
                    var x2 = nextFloat(); var y2 = nextFloat()
                    if (cmd == 'q') {
                        x1 += curX; y1 += curY
                        x2 += curX; y2 += curY
                    }
                    path.quadTo(x1, y1, x2, y2)
                    lastCtrlX = x1; lastCtrlY = y1
                    curX = x2; curY = y2
                }
                'T', 't' -> while (hasNumber()) {
                    val x1 = 2f * curX - lastCtrlX
                    val y1 = 2f * curY - lastCtrlY
                    var x2 = nextFloat(); var y2 = nextFloat()
                    if (cmd == 't') { x2 += curX; y2 += curY }
                    path.quadTo(x1, y1, x2, y2)
                    lastCtrlX = x1; lastCtrlY = y1
                    curX = x2; curY = y2
                }
                'A', 'a' -> while (hasNumber()) {
                    val rx = nextFloat()
                    val ry = nextFloat()
                    val rot = nextFloat()
                    val largeArc = nextFloat() != 0f
                    val sweep = nextFloat() != 0f
                    var x2 = nextFloat()
                    var y2 = nextFloat()
                    if (cmd == 'a') { x2 += curX; y2 += curY }
                    drawArcTo(path, curX, curY, x2, y2, rx, ry, rot, largeArc, sweep)
                    curX = x2; curY = y2
                    lastCtrlX = curX; lastCtrlY = curY
                }
                'Z', 'z' -> {
                    path.close()
                    curX = startX; curY = startY
                    lastCtrlX = curX; lastCtrlY = curY
                }
                else -> if (idx < tokens.size) idx++
            }
        }
        return path
    }

    private fun drawArcTo(
        path: Path,
        x0: Float,
        y0: Float,
        x: Float,
        y: Float,
        rxIn: Float,
        ryIn: Float,
        angleDeg: Float,
        largeArcFlag: Boolean,
        sweepFlag: Boolean
    ) {
        if (rxIn == 0f || ryIn == 0f || (x0 == x && y0 == y)) {
            path.lineTo(x, y)
            return
        }
        val dx2 = (x0 - x) / 2.0
        val dy2 = (y0 - y) / 2.0
        val rad = Math.toRadians(angleDeg.toDouble() % 360.0)
        val cosA = cos(rad)
        val sinA = sin(rad)
        val x1 = cosA * dx2 + sinA * dy2
        val y1 = -sinA * dx2 + cosA * dy2

        var rx = abs(rxIn.toDouble())
        var ry = abs(ryIn.toDouble())
        val pCheck = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
        if (pCheck > 1.0) {
            val s = sqrt(pCheck)
            rx *= s
            ry *= s
        }

        val sign = if (largeArcFlag == sweepFlag) -1.0 else 1.0
        val num = max(0.0, rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1)
        val den = rx * rx * y1 * y1 + ry * ry * x1 * x1
        val sq = if (den == 0.0) 0.0 else sign * sqrt(num / den)
        val cx1 = sq * (rx * y1) / ry
        val cy1 = sq * -(ry * x1) / rx

        val cx = cosA * cx1 - sinA * cy1 + (x0 + x) / 2.0
        val cy = sinA * cx1 + cosA * cy1 + (y0 + y) / 2.0

        fun vecAngle(ux: Double, uy: Double, vx: Double, vy: Double): Double {
            val dot = ux * vx + uy * vy
            val len = sqrt((ux * ux + uy * uy) * (vx * vx + vy * vy))
            if (len == 0.0) return 0.0
            val c = (dot / len).coerceIn(-1.0, 1.0)
            val ang = acos(c)
            return if (ux * vy - uy * vx < 0) -ang else ang
        }

        val ux = (x1 - cx1) / rx
        val uy = (y1 - cy1) / ry
        val vx = (-x1 - cx1) / rx
        val vy = (-y1 - cy1) / ry
        val theta1 = vecAngle(1.0, 0.0, ux, uy)
        var dTheta = vecAngle(ux, uy, vx, vy)
        if (!sweepFlag && dTheta > 0) dTheta -= 2 * PI
        if (sweepFlag && dTheta < 0) dTheta += 2 * PI

        val segs = max(1, ceil(abs(dTheta) / (PI / 2)).toInt())
        val step = dTheta / segs
        for (i in 0 until segs) {
            val t1 = theta1 + i * step
            val t2 = t1 + step
            val alpha = (4.0 / 3.0) * kotlin.math.tan(step / 4.0)
            val cos1 = cos(t1); val sin1 = sin(t1)
            val cos2 = cos(t2); val sin2 = sin(t2)

            val p1x = rx * (cos1 - alpha * sin1)
            val p1y = ry * (sin1 + alpha * cos1)
            val p2x = rx * (cos2 + alpha * sin2)
            val p2y = ry * (sin2 - alpha * cos2)
            val px = rx * cos2
            val py = ry * sin2

            val c1x = (cx + cosA * p1x - sinA * p1y).toFloat()
            val c1y = (cy + sinA * p1x + cosA * p1y).toFloat()
            val c2x = (cx + cosA * p2x - sinA * p2y).toFloat()
            val c2y = (cy + sinA * p2x + cosA * p2y).toFloat()
            val ex = (cx + cosA * px - sinA * py).toFloat()
            val ey = (cy + sinA * px + cosA * py).toFloat()
            path.cubicTo(c1x, c1y, c2x, c2y, ex, ey)
        }
    }
}
