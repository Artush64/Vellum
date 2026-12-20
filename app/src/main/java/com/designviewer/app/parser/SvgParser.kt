package com.designviewer.app.parser

import com.designviewer.app.model.SvgDocument
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin SVG metadata & geometry parser.
 */
object SvgParser {

    fun parse(file: File): SvgDocument = parse(file.readBytes())

    fun parse(stream: InputStream): SvgDocument = parse(stream.readBytes())

    fun parse(bytes: ByteArray): SvgDocument {
        val rawXml = String(bytes, StandardCharsets.UTF_8)
        require(rawXml.contains("<svg", ignoreCase = true)) { "Not a valid SVG document" }

        var width = 800f
        var height = 600f
        var viewBox: String? = null
        var title: String? = null
        var elementCount = 0

        try {
            val doc = SafeXml.parse(bytes, namespaceAware = true)
            val root = doc.documentElement

            viewBox = root.getAttribute("viewBox").ifBlank { null }
            val vbParts = viewBox?.trim()?.split(Regex("""[\s,]+"""))?.mapNotNull { it.toFloatOrNull() }
            val vbW = if (vbParts != null && vbParts.size == 4 && vbParts[2] > 0f) vbParts[2] else null
            val vbH = if (vbParts != null && vbParts.size == 4 && vbParts[3] > 0f) vbParts[3] else null

            val parsedW = parseLengthAttr(root.getAttribute("width"))
            val parsedH = parseLengthAttr(root.getAttribute("height"))

            width = parsedW ?: vbW ?: 800f
            height = parsedH ?: vbH ?: 600f

            val titles = root.getElementsByTagName("title")
            if (titles.length > 0) {
                title = titles.item(0)?.textContent?.trim()?.ifEmpty { null }
            }

            val shapeTags = setOf("path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "text")
            val all = root.getElementsByTagName("*")
            for (i in 0 until all.length) {
                val el = all.item(i) as? Element ?: continue
                val local = (el.localName ?: el.tagName).lowercase()
                if (local in shapeTags) elementCount++
            }
        } catch (_: Exception) {
            // Regex fallback for non-strict SVG fragments
            viewBox = Regex("""viewBox\s*=\s*["']([^"']+)["']""").find(rawXml)?.groupValues?.get(1)
            val vbParts = viewBox?.trim()?.split(Regex("""[\s,]+"""))?.mapNotNull { it.toFloatOrNull() }
            if (vbParts != null && vbParts.size == 4 && vbParts[2] > 0f && vbParts[3] > 0f) {
                width = vbParts[2]
                height = vbParts[3]
            }
        }

        return SvgDocument(
            width = width.coerceAtLeast(1f),
            height = height.coerceAtLeast(1f),
            viewBox = viewBox,
            title = title,
            elementCount = elementCount,
            rawSvgXml = rawXml
        )
    }

    internal fun parseLengthAttr(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val s = raw.trim().lowercase()
        if (s.endsWith("%")) return null
        val num = Regex("""^-?\d+(?:\.\d+)?""").find(s)?.value?.toFloatOrNull() ?: return null
        if (num <= 0f) return null
        return when {
            s.endsWith("mm") -> num * 3.7795f
            s.endsWith("cm") -> num * 37.795f
            s.endsWith("in") -> num * 96f
            s.endsWith("pt") -> num * 1.3333f
            else -> num
        }
    }
}
