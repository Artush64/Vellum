package com.designviewer.app.parser

import com.designviewer.app.model.InddDocument
import com.designviewer.app.model.InddFontInfo
import com.designviewer.app.model.InddMetadata
import com.designviewer.app.model.InddPagePreview
import com.designviewer.app.model.InddSwatch
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Adobe InDesign (.indd) scanner & parser.
 * Extracts embedded XMP metadata packets (pages, swatches, fonts, linked assets) and locates/validates
 * RGB/grayscale embedded JPEG previews while avoiding inverted 4-channel CMYK JPEGs.
 */
object InddParser {

    private val INDD_GUID = byteArrayOf(
        0x06, 0x06, 0xED.toByte(), 0xF5.toByte(),
        0xD8.toByte(), 0x1D, 0x46, 0xE5.toByte(),
        0xBD.toByte(), 0x31, 0xEF.toByte(), 0xE7.toByte(),
        0xFE.toByte(), 0x74, 0xB7.toByte(), 0x1D
    )

    private val INDD_CONT_GUID = byteArrayOf(
        0xDE.toByte(), 0x39, 0x39, 0x79,
        0x51, 0x88.toByte(), 0x4B, 0xF9.toByte()
    )

    internal data class JpegInfo(
        val width: Int,
        val height: Int,
        val colorChannels: Int
    )

    private data class JpegCandidate(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val colorChannels: Int,
        val source: String
    )

    fun parse(file: File): InddDocument = parse(file.readBytes())

    fun parse(stream: InputStream): InddDocument = parse(stream.readBytes())

    fun parse(bytes: ByteArray): InddDocument {
        val isValidSig = bytes.size >= 16 && (0 until 16).all { bytes[it] == INDD_GUID[it] }
        val allXmpPackets = extractAllXmpPackets(bytes)
        val xmpXml = pickBestInDesignXmp(allXmpPackets)
        val xmpParsed = parseXmpMetadata(xmpXml)

        // Also scan all XMP packets for clean page thumbnails in case the best metadata packet
        // omitted them while another XMP packet in the document carries xmpGImg:image.
        val xmpCandidates = mutableListOf<JpegCandidate>()
        for (xmpJpegBytes in xmpParsed.second) {
            val info = readJpegInfo(xmpJpegBytes)
            if (info != null) {
                xmpCandidates.add(
                    JpegCandidate(
                        bytes = xmpJpegBytes,
                        width = info.width,
                        height = info.height,
                        colorChannels = info.colorChannels,
                        source = "XMP Preview"
                    )
                )
            }
        }
        if (xmpCandidates.isEmpty() && allXmpPackets.size > 1) {
            for (pkt in allXmpPackets) {
                if (pkt == xmpXml) continue
                val parsed = parseXmpMetadata(pkt)
                for (xmpJpegBytes in parsed.second) {
                    val info = readJpegInfo(xmpJpegBytes)
                    if (info != null) {
                        xmpCandidates.add(
                            JpegCandidate(
                                bytes = xmpJpegBytes,
                                width = info.width,
                                height = info.height,
                                colorChannels = info.colorChannels,
                                source = "XMP Preview"
                            )
                        )
                    }
                }
                if (xmpCandidates.isNotEmpty()) break
            }
        }

        // Only scan raw binary JPEGs when XMP provides no previews at all — AND strictly reject
        // 4KB chunked InDesign database streams (containing INDD_CONT_GUID / INDD_GUID) as well
        // as 4-channel CMYK or severely truncated JPEGs so we never show corrupted scanlines.
        val preferredXmp = xmpCandidates.filter { it.colorChannels != 4 }.ifEmpty { xmpCandidates }
        val rawCandidates = if (preferredXmp.isEmpty()) {
            scanEmbeddedJpegs(bytes).mapNotNull { rawJpeg ->
                if (indexOfBytes(rawJpeg, INDD_CONT_GUID, 0) >= 0 ||
                    indexOfBytes(rawJpeg, INDD_GUID, 0) >= 0
                ) {
                    return@mapNotNull null
                }
                val info = readJpegInfo(rawJpeg) ?: return@mapNotNull null
                if (info.width > 4096 || info.height > 4096) return@mapNotNull null
                val minExpectedBytes = (info.width.toLong() * info.height.toLong()) / 120L
                if (rawJpeg.size < minExpectedBytes) return@mapNotNull null
                JpegCandidate(
                    bytes = rawJpeg,
                    width = info.width,
                    height = info.height,
                    colorChannels = info.colorChannels,
                    source = "Embedded JPEG Preview"
                )
            }
        } else {
            emptyList()
        }
        val preferredRaw = rawCandidates.filter { it.colorChannels != 4 }.ifEmpty { rawCandidates }

        val pagePreviews = if (preferredXmp.isNotEmpty()) {
            preferredXmp.mapIndexed { idx, c ->
                InddPagePreview(
                    pageNumber = idx + 1,
                    jpegBytes = c.bytes,
                    width = c.width,
                    height = c.height,
                    colorChannels = c.colorChannels
                )
            }
        } else {
            val bestRaw = preferredRaw.maxByOrNull { it.width * it.height }
            if (bestRaw != null) {
                listOf(
                    InddPagePreview(
                        pageNumber = 1,
                        jpegBytes = bestRaw.bytes,
                        width = bestRaw.width,
                        height = bestRaw.height,
                        colorChannels = bestRaw.colorChannels
                    )
                )
            } else {
                emptyList()
            }
        }

        val bestCandidate = when {
            preferredXmp.isNotEmpty() -> preferredXmp.first()
            else -> preferredRaw.maxByOrNull { it.width * it.height }
        }

        val finalFirst = pagePreviews.firstOrNull()

        return InddDocument(
            fileSizeBytes = bytes.size.toLong(),
            isValidInddSignature = isValidSig,
            jpegPreviewBytes = finalFirst?.jpegBytes ?: bestCandidate?.bytes,
            previewWidth = finalFirst?.width ?: bestCandidate?.width,
            previewHeight = finalFirst?.height ?: bestCandidate?.height,
            previewSource = bestCandidate?.source,
            metadata = xmpParsed.first,
            pagePreviews = pagePreviews
        )
    }

    private fun extractAllXmpPackets(bytes: ByteArray): List<String> {
        val startTag = "<x:xmpmeta".toByteArray(StandardCharsets.UTF_8)
        val endTag = "</x:xmpmeta>".toByteArray(StandardCharsets.UTF_8)
        val packets = mutableListOf<String>()
        var cursor = 0
        while (cursor < bytes.size) {
            val startIdx = indexOfBytes(bytes, startTag, cursor)
            if (startIdx < 0) break
            val endIdx = indexOfBytes(bytes, endTag, startIdx)
            if (endIdx < 0) break
            packets.add(String(bytes, startIdx, (endIdx + endTag.size) - startIdx, StandardCharsets.UTF_8))
            cursor = endIdx + endTag.size
        }
        return packets
    }

    private fun pickBestInDesignXmp(packets: List<String>): String? {
        if (packets.isEmpty()) return null
        if (packets.size == 1) return packets[0]
        var best: String = packets.last()
        var bestScore = Int.MIN_VALUE
        // Iterate forward and update on `>=` so newer appended packets win ties
        for (pkt in packets) {
            var score = 0
            if (pkt.contains("InDesign", ignoreCase = true)) score += 10
            if (pkt.contains("xmpGImg:image", ignoreCase = true)) score += 6
            if (pkt.contains("NPages", ignoreCase = true)) score += 4
            if (pkt.contains("Colorants", ignoreCase = true)) score += 2
            if (score >= bestScore) {
                bestScore = score
                best = pkt
            }
        }
        return best
    }

    private fun parseXmpMetadata(xmpXml: String?): Pair<InddMetadata, List<ByteArray>> {
        if (xmpXml.isNullOrBlank()) {
            return Pair(
                InddMetadata(
                    title = null,
                    creatorTool = null,
                    createDate = null,
                    modifyDate = null,
                    format = null,
                    pageCount = null,
                    pageWidth = null,
                    pageHeight = null,
                    pageUnit = null,
                    fonts = emptyList(),
                    swatches = emptyList(),
                    rawXmpXml = null
                ),
                emptyList()
            )
        }

        var title: String? = null
        var creatorTool: String? = null
        var createDate: String? = null
        var modifyDate: String? = null
        var format: String? = null
        var pageCount: Int? = null
        var pageWidth: String? = null
        var pageHeight: String? = null
        var pageUnit: String? = null
        val fonts = mutableListOf<String>()
        val swatches = mutableListOf<String>()
        val fontDetails = mutableListOf<InddFontInfo>()
        val swatchDetails = mutableListOf<InddSwatch>()
        val linkedAssets = mutableListOf<String>()
        val xmpThumbnailList = mutableListOf<ByteArray>()

        try {
            val doc = SafeXml.parse(xmpXml.toByteArray(StandardCharsets.UTF_8), namespaceAware = true)

            fun textOfLocal(localName: String): String? {
                val nodes = doc.getElementsByTagNameNS("*", localName)
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i) as? Element ?: continue
                    val liNodes = el.getElementsByTagNameNS("*", "li")
                    if (liNodes.length > 0) {
                        val txt = liNodes.item(0)?.textContent?.trim()
                        if (!txt.isNullOrEmpty()) return txt
                    }
                    val txt = el.textContent?.trim()
                    if (!txt.isNullOrEmpty()) return txt
                }
                return null
            }

            fun childText(parent: Element, localName: String): String? {
                val nodes = parent.getElementsByTagNameNS("*", localName)
                if (nodes.length > 0) {
                    return nodes.item(0)?.textContent?.trim()?.ifEmpty { null }
                }
                return null
            }

            title = textOfLocal("title")
            creatorTool = textOfLocal("CreatorTool")
            createDate = textOfLocal("CreateDate")
            modifyDate = textOfLocal("ModifyDate")
            format = textOfLocal("format")
            pageCount = textOfLocal("NPages")?.toIntOrNull()

            val maxPageNodes = doc.getElementsByTagNameNS("*", "MaxPageSize")
            if (maxPageNodes.length > 0) {
                val el = maxPageNodes.item(0) as? Element
                if (el != null) {
                    pageWidth = el.getAttributeNS("*", "w").ifBlank { el.getAttribute("stDim:w") }.ifBlank { null }
                    pageHeight = el.getAttributeNS("*", "h").ifBlank { el.getAttribute("stDim:h") }.ifBlank { null }
                    pageUnit = el.getAttributeNS("*", "unit").ifBlank { el.getAttribute("stDim:unit") }.ifBlank { null }
                }
            }

            val fontNodes = doc.getElementsByTagNameNS("*", "fontName")
            val seenFontNames = LinkedHashSet<String>()
            for (i in 0 until fontNodes.length) {
                val el = fontNodes.item(i) as? Element ?: continue
                val txt = el.textContent?.trim()
                if (!txt.isNullOrEmpty() && seenFontNames.add(txt)) {
                    fonts.add(txt)
                    val parent = el.parentNode as? Element
                    val fam = parent?.let { childText(it, "fontFamily") }
                    val style = parent?.let { childText(it, "fontStyleName") }
                    val type = parent?.let { childText(it, "fontType") }
                    fontDetails.add(InddFontInfo(name = txt, family = fam, style = style, type = type))
                }
            }

            val swatchNodes = doc.getElementsByTagNameNS("*", "swatchName")
            val seenSwatches = LinkedHashSet<String>()
            for (i in 0 until swatchNodes.length) {
                val el = swatchNodes.item(i) as? Element ?: continue
                val txt = el.textContent?.trim()
                if (!txt.isNullOrEmpty() && seenSwatches.add(txt)) {
                    swatches.add(txt)
                    val parent = el.parentNode as? Element
                    if (parent != null) {
                        val mode = childText(parent, "mode") ?: childText(parent, "type") ?: ""
                        val parsedColor = parseSwatchColor(parent, mode)
                        swatchDetails.add(
                            InddSwatch(
                                name = txt,
                                mode = mode.ifBlank { "Swatch" },
                                colorArgb = parsedColor.first,
                                summary = parsedColor.second
                            )
                        )
                    } else {
                        swatchDetails.add(InddSwatch(name = txt, mode = "Swatch", colorArgb = null, summary = txt))
                    }
                }
            }

            val linkFileNodes = doc.getElementsByTagNameNS("*", "filePath")
            for (i in 0 until linkFileNodes.length) {
                val p = linkFileNodes.item(i)?.textContent?.trim()
                if (!p.isNullOrEmpty() && p !in linkedAssets) {
                    linkedAssets.add(p)
                }
            }
            val docIdNodes = doc.getElementsByTagNameNS("*", "documentID")
            for (i in 0 until docIdNodes.length) {
                val p = docIdNodes.item(i)?.parentNode?.let { pNode ->
                    (pNode as? Element)?.let { childText(it, "filePath") }
                }
                if (!p.isNullOrEmpty() && p !in linkedAssets) {
                    linkedAssets.add(p)
                }
            }

            val imgNodes = doc.getElementsByTagNameNS("*", "image")
            for (i in 0 until imgNodes.length) {
                val node = imgNodes.item(i)
                if (node.nodeType == Node.ELEMENT_NODE) {
                    val b64 = node.textContent
                        ?.replace("&#xA;", "")
                        ?.replace("&#xD;", "")
                        ?.replace(Regex("\\s+"), "")
                        ?.trim()
                    if (!b64.isNullOrEmpty()) {
                        try {
                            val decoded = Base64.getDecoder().decode(b64)
                            if (decoded.size >= 4 &&
                                decoded[0] == 0xFF.toByte() &&
                                decoded[1] == 0xD8.toByte()
                            ) {
                                xmpThumbnailList.add(decoded)
                            }
                        } catch (_: IllegalArgumentException) {
                            // Ignore malformed base64
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Regex fallback if XML has non-standard XMP formatting
            title = title ?: extractTagRegex(xmpXml, "dc:title")
            creatorTool = creatorTool ?: extractTagRegex(xmpXml, "xmp:CreatorTool")
            pageCount = pageCount ?: extractTagRegex(xmpXml, "xmpTPg:NPages")?.toIntOrNull()
        }

        return Pair(
            InddMetadata(
                title = title,
                creatorTool = creatorTool,
                createDate = createDate,
                modifyDate = modifyDate,
                format = format,
                pageCount = pageCount,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                pageUnit = pageUnit,
                fonts = fonts.distinct(),
                swatches = swatches.distinct(),
                rawXmpXml = xmpXml,
                swatchDetails = swatchDetails,
                fontDetails = fontDetails,
                linkedAssets = linkedAssets.distinct()
            ),
            xmpThumbnailList
        )
    }

    private fun parseSwatchColor(parent: Element, mode: String): Pair<Int?, String> {
        fun num(localName: String): Float? {
            val nodes = parent.getElementsByTagNameNS("*", localName)
            return if (nodes.length > 0) nodes.item(0)?.textContent?.trim()?.toFloatOrNull() else null
        }

        val c = num("cyan")
        val m = num("magenta")
        val y = num("yellow")
        val k = num("black")
        if (c != null || m != null || y != null || k != null) {
            val cf = ((c ?: 0f) / 100f).coerceIn(0f, 1f)
            val mf = ((m ?: 0f) / 100f).coerceIn(0f, 1f)
            val yf = ((y ?: 0f) / 100f).coerceIn(0f, 1f)
            val kf = ((k ?: 0f) / 100f).coerceIn(0f, 1f)
            val r = (255f * (1f - cf) * (1f - kf)).roundToInt().coerceIn(0, 255)
            val g = (255f * (1f - mf) * (1f - kf)).roundToInt().coerceIn(0, 255)
            val b = (255f * (1f - yf) * (1f - kf)).roundToInt().coerceIn(0, 255)
            val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val hex = "#%02X%02X%02X".format(r, g, b)
            return argb to "CMYK ${(c ?: 0f).roundToInt()}/${(m ?: 0f).roundToInt()}/${(y ?: 0f).roundToInt()}/${(k ?: 0f).roundToInt()} · $hex"
        }

        val red = num("red")
        val green = num("green")
        val blue = num("blue")
        if (red != null && green != null && blue != null) {
            val r = red.roundToInt().coerceIn(0, 255)
            val g = green.roundToInt().coerceIn(0, 255)
            val b = blue.roundToInt().coerceIn(0, 255)
            val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            return argb to "RGB $r,$g,$b · #%02X%02X%02X".format(r, g, b)
        }

        return null to mode.ifBlank { "Swatch" }
    }

    private fun extractTagRegex(xml: String, tag: String): String? {
        val m = Regex("<$tag[^>]*>([^<]+)</$tag>").find(xml)
        return m?.groupValues?.get(1)?.trim()?.ifEmpty { null }
    }

    private fun scanEmbeddedJpegs(bytes: ByteArray): List<ByteArray> {
        val results = mutableListOf<ByteArray>()
        var i = 0
        while (i + 3 < bytes.size) {
            if (bytes[i] == 0xFF.toByte() &&
                bytes[i + 1] == 0xD8.toByte() &&
                bytes[i + 2] == 0xFF.toByte()
            ) {
                val endOffset = findJpegEnd(bytes, i)
                if (endOffset > i + 16) {
                    results.add(bytes.copyOfRange(i, endOffset))
                    i = endOffset
                    continue
                }
            }
            i++
        }
        return results
    }

    private fun findJpegEnd(bytes: ByteArray, start: Int): Int {
        var pos = start + 2
        while (pos + 1 < bytes.size) {
            if (bytes[pos] != 0xFF.toByte()) {
                pos++
                continue
            }
            while (pos < bytes.size && bytes[pos] == 0xFF.toByte()) {
                pos++
            }
            if (pos >= bytes.size) return -1
            val marker = bytes[pos++].toInt() and 0xFF
            if (marker == 0xD9) {
                return pos
            }
            if (marker == 0x00 || (marker in 0xD0..0xD7) || marker == 0x01) {
                continue
            }
            if (marker == 0xDA) {
                while (pos + 1 < bytes.size) {
                    if (bytes[pos] == 0xFF.toByte()) {
                        val next = bytes[pos + 1].toInt() and 0xFF
                        if (next == 0xD9) {
                            return pos + 2
                        }
                        if (next != 0x00 && next !in 0xD0..0xD7) {
                            pos += 2
                            continue
                        }
                    }
                    pos++
                }
                return -1
            }
            if (pos + 2 > bytes.size) return -1
            val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
            if (segLen < 2) return -1
            pos += segLen
        }
        return -1
    }

    /**
     * Walks JPEG segments to extract width, height, and color channel count from SOF0/SOF1/SOF2 markers.
     */
    internal fun readJpegInfo(jpegBytes: ByteArray): JpegInfo? {
        if (jpegBytes.size < 4) return null
        if (jpegBytes[0] != 0xFF.toByte() || jpegBytes[1] != 0xD8.toByte()) return null
        if (jpegBytes[jpegBytes.size - 2] != 0xFF.toByte() || jpegBytes[jpegBytes.size - 1] != 0xD9.toByte()) {
            return null
        }

        var pos = 2
        while (pos + 3 < jpegBytes.size) {
            if (jpegBytes[pos] != 0xFF.toByte()) {
                pos++
                continue
            }
            while (pos < jpegBytes.size && jpegBytes[pos] == 0xFF.toByte()) {
                pos++
            }
            if (pos >= jpegBytes.size) break
            val marker = jpegBytes[pos++].toInt() and 0xFF
            if (marker == 0xD9 || marker == 0xDA) break
            if (marker == 0x00 || (marker in 0xD0..0xD7) || marker == 0x01) continue
            if (pos + 2 > jpegBytes.size) break
            val segLen = ((jpegBytes[pos].toInt() and 0xFF) shl 8) or (jpegBytes[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > jpegBytes.size) break

            if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                if (pos + 8 <= jpegBytes.size) {
                    val height = ((jpegBytes[pos + 3].toInt() and 0xFF) shl 8) or (jpegBytes[pos + 4].toInt() and 0xFF)
                    val width = ((jpegBytes[pos + 5].toInt() and 0xFF) shl 8) or (jpegBytes[pos + 6].toInt() and 0xFF)
                    val channels = jpegBytes[pos + 7].toInt() and 0xFF
                    if (width > 0 && height > 0) {
                        return JpegInfo(width, height, channels)
                    }
                }
            }
            pos += segLen
        }
        return null
    }

    internal fun readJpegDimensions(jpegBytes: ByteArray): Pair<Int, Int>? =
        readJpegInfo(jpegBytes)?.let { it.width to it.height }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        if (needle.isEmpty()) return fromIndex
        val max = haystack.size - needle.size
        for (i in fromIndex.coerceAtLeast(0)..max) {
            var matched = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return i
        }
        return -1
    }
}
