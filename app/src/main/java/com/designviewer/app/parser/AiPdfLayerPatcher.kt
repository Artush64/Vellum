package com.designviewer.app.parser

import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AiOcpPatchInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

/**
 * Generates an incremental PDF update that overrides `/OCProperties` in the Document Catalog
 * AND — when the user reorders layers — reorders top-level `/OC ... BDC ... EMC` vector blocks
 * inside the active page's `/Contents` stream(s) using low-memory streaming (`RandomAccessFile` +
 * zero-copy `ByteArray` spans) so peak memory stays small even on 50+ MB Illustrator maps.
 */
object AiPdfLayerPatcher {

    private val STREAM_KEYWORD = "stream".toByteArray(StandardCharsets.US_ASCII)
    private val ENDSTREAM_KEYWORD = "endstream".toByteArray(StandardCharsets.US_ASCII)
    private val ENDOBJ_KEYWORD = "endobj".toByteArray(StandardCharsets.US_ASCII)

    private const val MAX_SINGLE_OBJECT_BYTES = 16 * 1024 * 1024 // 16 MB compressed object cap
    private const val MAX_INFLATED_STREAM_BYTES = 24 * 1024 * 1024 // 24 MB inflated stream cap
    private const val MAX_DICT_READ_BYTES = 65_536 // 64 KB cap for dictionaries (Catalog/Pages/Page/Resources)

    private data class BlockSpan(
        val ocgObjNum: Int,
        val start: Int,
        val end: Int,
        val originalIdx: Int
    )

    fun buildIncrementalUpdate(
        basePdfLength: Long,
        patchInfo: AiOcpPatchInfo,
        visibleObjectNumbers: Set<Int>,
        allLayers: List<AiLayer>,
        basePdfFile: File? = null,
        basePdfBytes: ByteArray? = null,
        activePageIndex: Int? = null,
        desiredOrderTopToBottom: List<Int>? = null
    ): ByteArray {
        val visibleRefs = allLayers
            .filter { it.objectNumber in visibleObjectNumbers }
            .joinToString(" ") { "${it.objectNumber} 0 R" }
        val hiddenRefs = allLayers
            .filter { it.objectNumber !in visibleObjectNumbers }
            .joinToString(" ") { "${it.objectNumber} 0 R" }

        val orderPart = if (desiredOrderTopToBottom != null && desiredOrderTopToBottom.isNotEmpty()) {
            val refs = desiredOrderTopToBottom.joinToString(" ") { "$it 0 R" }
            "/Order[$refs]"
        } else {
            patchInfo.orderEntry?.let { "/Order $it" } ?: ""
        }

        val ocpDict = "/OCProperties<</D<</BaseState/OFF/ON[$visibleRefs]/OFF[$hiddenRefs]$orderPart/RBGroups[]>>/OCGs[${patchInfo.ocgsArrayBody}]>>"

        val catalogDictBody = buildString {
            val baseBody = patchInfo.catalogDictWithoutOcp.trim()
            if (baseBody.isNotEmpty()) {
                append(baseBody)
                if (!baseBody.endsWith(" ") && !baseBody.endsWith(">") && !baseBody.endsWith("]")) {
                    append(' ')
                }
            }
            append(ocpDict)
        }

        val updatedObjects = sortedMapOf<Int, ByteArray>()
        updatedObjects[patchInfo.catalogObjectNumber] =
            "${patchInfo.catalogObjectNumber} 0 obj\n<<$catalogDictBody>>\nendobj\n"
                .toByteArray(StandardCharsets.ISO_8859_1)

        // When user customized layer stacking order, stream-reorder /OC blocks on the active page(s)
        // with strict O(1) xref lookups and memory caps (never loading the whole PDF as a String!).
        if (desiredOrderTopToBottom != null && desiredOrderTopToBottom.size >= 2) {
            runCatching {
                val reorderedStreams = when {
                    basePdfFile != null && basePdfFile.exists() && basePdfLength > 0L -> {
                        buildReorderedStreamsFromFile(
                            file = basePdfFile,
                            basePdfLength = basePdfLength,
                            patchInfo = patchInfo,
                            activePageIndex = activePageIndex,
                            desiredOrderTopToBottom = desiredOrderTopToBottom
                        )
                    }
                    basePdfBytes != null && basePdfBytes.isNotEmpty() -> {
                        buildReorderedStreamsFromBytes(
                            pdfBytes = basePdfBytes,
                            patchInfo = patchInfo,
                            activePageIndex = activePageIndex,
                            desiredOrderTopToBottom = desiredOrderTopToBottom
                        )
                    }
                    else -> emptyMap()
                }
                for ((objNum, objBytes) in reorderedStreams) {
                    if (objNum != patchInfo.catalogObjectNumber) {
                        updatedObjects[objNum] = objBytes
                    }
                }
            }
        }

        val out = ByteArrayOutputStream()
        out.write('\n'.code)

        val offsetsByObj = LinkedHashMap<Int, Long>()
        for ((objNum, objBytes) in updatedObjects) {
            offsetsByObj[objNum] = basePdfLength + out.size().toLong()
            out.write(objBytes)
        }

        val xrefOffset = basePdfLength + out.size().toLong()
        val infoPart = patchInfo.trailerInfoRef?.let { "/Info $it" } ?: ""
        val maxObjNum = (updatedObjects.keys.maxOrNull() ?: 0) + 1
        val trailerSize = maxOf(patchInfo.trailerSize, maxObjNum)

        val trailerText = buildString {
            append("xref\n")
            append("0 1\n")
            append("0000000000 65535 f \n")
            for ((objNum, offset) in offsetsByObj) {
                val formatted = offset.toString().padStart(10, '0')
                append("$objNum 1\n")
                append("$formatted 00000 n \n")
            }
            append("trailer\n")
            append("<</Size $trailerSize/Root ${patchInfo.catalogObjectNumber} 0 R$infoPart/Prev ${patchInfo.prevStartXref}>>\n")
            append("startxref\n")
            append("$xrefOffset\n")
            append("%%EOF\n")
        }
        out.write(trailerText.toByteArray(StandardCharsets.ISO_8859_1))
        return out.toByteArray()
    }

    /**
     * Convenience wrapper for JVM unit tests working on `String` content streams.
     */
    internal fun reorderContentStreamText(
        streamText: String,
        propNameToOcgObj: Map<String, Int>,
        desiredOrderTopToBottom: List<Int>
    ): String? {
        val raw = streamText.toByteArray(StandardCharsets.ISO_8859_1)
        val spans = findReorderableOcBlockSpans(raw, propNameToOcgObj, desiredOrderTopToBottom) ?: return null
        val out = ByteArrayOutputStream(raw.size + 16)
        writeReorderedStreamBytes(raw, spans, out)
        return String(out.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    /**
     * Zero-allocation linear byte scanner over decoded PDF content-stream bytes.
     * Finds top-level `/OC /PropName BDC ... EMC` blocks (including optional enclosing `q ... Q`
     * wrappers emitted by Adobe Illustrator) and returns them sorted in desired paint order.
     */
    private fun findReorderableOcBlockSpans(
        data: ByteArray,
        propNameToOcgObj: Map<String, Int>,
        desiredOrderTopToBottom: List<Int>
    ): Pair<Pair<Int, Int>, List<BlockSpan>>? {
        if (propNameToOcgObj.isEmpty() || desiredOrderTopToBottom.size < 2) return null

        val paintRankByOcg = HashMap<Int, Int>(desiredOrderTopToBottom.size)
        desiredOrderTopToBottom.asReversed().forEachIndexed { rank, objNum ->
            paintRankByOcg[objNum] = rank
        }

        val blocks = ArrayList<BlockSpan>(64)
        var firstBlockStart = -1
        var lastBlockEnd = -1

        val len = data.size
        var i = 0
        var mcDepth = 0
        var curBlockStart = -1
        var curBlockOcg = -1

        while (i < len) {
            val b = data[i].toInt() and 0xFF
            when (b) {
                '('.code -> {
                    // Skip PDF literal string (...)
                    i++
                    var parens = 1
                    while (i < len && parens > 0) {
                        val c = data[i].toInt() and 0xFF
                        if (c == '\\'.code) {
                            i += 2
                            continue
                        }
                        if (c == '('.code) parens++
                        else if (c == ')'.code) parens--
                        i++
                    }
                }
                '%'.code -> {
                    // Skip PDF comment to end of line
                    while (i < len && data[i] != '\n'.code.toByte() && data[i] != '\r'.code.toByte()) i++
                }
                '/'.code -> {
                    // Check for `/OC /PropName BDC` or other `/Tag ... BDC` / `/Tag BMC` without allocating Strings!
                    if (i + 3 < len &&
                        data[i + 1] == 'O'.code.toByte() &&
                        data[i + 2] == 'C'.code.toByte() &&
                        isWhitespaceByte(data[i + 3])
                    ) {
                        var p = skipWs(data, i + 3)
                        if (p < len && data[p] == '/'.code.toByte()) {
                            val nameStart = p + 1
                            p = skipNameChars(data, nameStart)
                            val nameEnd = p
                            val afterName = skipWs(data, p)
                            if (matchesToken(data, afterName, 'B', 'D', 'C')) {
                                if (mcDepth == 0 && nameEnd > nameStart) {
                                    val propName = String(data, nameStart, nameEnd - nameStart, StandardCharsets.ISO_8859_1)
                                    val ocgNum = propNameToOcgObj[propName]
                                    if (ocgNum != null) {
                                        curBlockStart = i
                                        curBlockOcg = ocgNum
                                        if (firstBlockStart < 0) firstBlockStart = i
                                    }
                                }
                                mcDepth++
                                i = afterName + 3
                                continue
                            }
                        }
                    }

                    // Check for any other nested `/Tag BMC` or `/Tag /Prop BDC` or `/Tag <<...>> BDC`
                    if (mcDepth > 0) {
                        val tagEnd = skipNameChars(data, i + 1)
                        val p1 = skipWs(data, tagEnd)
                        if (matchesToken(data, p1, 'B', 'M', 'C')) {
                            mcDepth++
                            i = p1 + 3
                            continue
                        } else if (p1 < len && data[p1] == '/'.code.toByte()) {
                            val propEnd = skipNameChars(data, p1 + 1)
                            val p2 = skipWs(data, propEnd)
                            if (matchesToken(data, p2, 'B', 'D', 'C')) {
                                mcDepth++
                                i = p2 + 3
                                continue
                            }
                        } else if (p1 + 1 < len && data[p1] == '<'.code.toByte() && data[p1 + 1] == '<'.code.toByte()) {
                            val dictEnd = skipBalancedDictBytes(data, p1, minOf(len, p1 + 4096))
                            if (dictEnd > p1) {
                                val p2 = skipWs(data, dictEnd)
                                if (matchesToken(data, p2, 'B', 'D', 'C')) {
                                    mcDepth++
                                    i = p2 + 3
                                    continue
                                }
                            }
                        }
                    }
                    i++
                }
                'E'.code -> {
                    if (mcDepth > 0 &&
                        (i == 0 || isWhitespaceOrDelimiterByte(data[i - 1])) &&
                        matchesToken(data, i, 'E', 'M', 'C')
                    ) {
                        mcDepth--
                        var endPos = i + 3
                        while (endPos < len && (data[endPos] == '\r'.code.toByte() || data[endPos] == '\n'.code.toByte())) {
                            endPos++
                        }
                        if (mcDepth == 0 && curBlockStart >= 0 && curBlockOcg >= 0) {
                            blocks.add(
                                BlockSpan(
                                    ocgObjNum = curBlockOcg,
                                    start = curBlockStart,
                                    end = endPos,
                                    originalIdx = blocks.size
                                )
                            )
                            lastBlockEnd = endPos
                            curBlockStart = -1
                            curBlockOcg = -1
                        }
                        i = endPos
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }

        val distinctOcgs = blocks.mapTo(HashSet()) { it.ocgObjNum }
        if (distinctOcgs.size < 2 || firstBlockStart < 0 || lastBlockEnd <= firstBlockStart) {
            return null
        }

        // Expand each block to include immediately paired `q ... Q` wrappers if Illustrator emitted them
        val normalizedBlocks = ArrayList<BlockSpan>(blocks.size)
        for (idx in blocks.indices) {
            val b = blocks[idx]
            val prevEnd = if (idx == 0) 0 else normalizedBlocks[idx - 1].end
            val nextStart = if (idx + 1 < blocks.size) blocks[idx + 1].start else len

            val prevQ = findImmediatePrecedingToken(data, prevEnd, b.start, 'q'.code.toByte())
            val nextQ = findImmediateFollowingToken(data, b.end, nextStart, 'Q'.code.toByte())
            if (prevQ >= 0 && nextQ > b.end) {
                normalizedBlocks.add(b.copy(start = prevQ, end = nextQ))
            } else {
                normalizedBlocks.add(b)
            }
        }

        val spanStart = normalizedBlocks.first().start
        val spanEnd = normalizedBlocks.last().end

        // Verify gaps between blocks contain only whitespace (no unguarded graphics operators)
        for (idx in 0 until normalizedBlocks.size - 1) {
            val gapStart = normalizedBlocks[idx].end
            val gapEnd = normalizedBlocks[idx + 1].start
            for (g in gapStart until gapEnd) {
                if (!isWhitespaceByte(data[g])) {
                    return null
                }
            }
        }

        val sorted = normalizedBlocks.sortedWith(
            compareBy<BlockSpan>(
                { paintRankByOcg[it.ocgObjNum] ?: (Int.MAX_VALUE / 2) },
                { it.originalIdx }
            )
        )
        return (spanStart to spanEnd) to sorted
    }

    private fun writeReorderedStreamBytes(
        data: ByteArray,
        plan: Pair<Pair<Int, Int>, List<BlockSpan>>,
        out: java.io.OutputStream
    ) {
        val (bounds, sortedBlocks) = plan
        val (spanStart, spanEnd) = bounds
        if (spanStart > 0) {
            out.write(data, 0, spanStart)
        }
        for (b in sortedBlocks) {
            val len = b.end - b.start
            if (len > 0) {
                out.write(data, b.start, len)
                if (data[b.end - 1] != '\n'.code.toByte()) {
                    out.write('\n'.code)
                }
            }
        }
        if (spanEnd < data.size) {
            out.write(data, spanEnd, data.size - spanEnd)
        }
    }

    /**
     * Low-memory file-based stream reorder using O(1) xref table lookups (`RandomAccessFile`).
     * Reads ONLY Catalog -> Pages -> active Page -> Resources/Properties -> page Contents stream(s).
     */
    private fun buildReorderedStreamsFromFile(
        file: File,
        basePdfLength: Long,
        patchInfo: AiOcpPatchInfo,
        activePageIndex: Int?,
        desiredOrderTopToBottom: List<Int>
    ): Map<Int, ByteArray> {
        RandomAccessFile(file, "r").use { raf ->
            val xrefOffsets = parseXrefChain(raf, basePdfLength, patchInfo.prevStartXref)
            if (xrefOffsets.isEmpty()) return emptyMap()

            fun readDictText(objNum: Int): String? {
                val off = xrefOffsets[objNum] ?: return null
                if (off < 0L || off >= basePdfLength) return null
                val toRead = minOf(MAX_DICT_READ_BYTES.toLong(), basePdfLength - off).toInt()
                if (toRead <= 0) return null
                val buf = ByteArray(toRead)
                raf.seek(off)
                raf.readFully(buf)
                val endIdx = indexOfBytes(buf, ENDOBJ_KEYWORD, 0, buf.size)
                val actualLen = if (endIdx > 0) endIdx else buf.size
                return String(buf, 0, actualLen, StandardCharsets.ISO_8859_1)
            }

            fun readRawObjectBytes(objNum: Int): ByteArray? {
                val off = xrefOffsets[objNum] ?: return null
                if (off < 0L || off >= basePdfLength) return null
                // Determine upper bound using the next nearest object offset or MAX_SINGLE_OBJECT_BYTES
                val headLen = minOf(4096L, basePdfLength - off).toInt()
                if (headLen <= 0) return null
                val headBuf = ByteArray(headLen)
                raf.seek(off)
                raf.readFully(headBuf)
                val headText = String(headBuf, StandardCharsets.ISO_8859_1)
                val declaredLen = resolveStreamLength(headText, ::readDictText)
                val streamKw = indexOfBytes(headBuf, STREAM_KEYWORD, 0, headBuf.size)

                val estimatedTotal = if (streamKw >= 0 && declaredLen != null && declaredLen in 1..MAX_SINGLE_OBJECT_BYTES) {
                    minOf(basePdfLength - off, (streamKw + declaredLen + 128).toLong()).toInt()
                } else {
                    minOf(basePdfLength - off, MAX_SINGLE_OBJECT_BYTES.toLong()).toInt()
                }
                if (estimatedTotal <= 0 || estimatedTotal > MAX_SINGLE_OBJECT_BYTES) return null

                val buf = ByteArray(estimatedTotal)
                raf.seek(off)
                raf.readFully(buf)
                val endObj = indexOfBytes(buf, ENDOBJ_KEYWORD, 0, buf.size)
                return if (endObj > 0) buf.copyOfRange(0, endObj) else null
            }

            val catalogText = readDictText(patchInfo.catalogObjectNumber) ?: return emptyMap()
            val pagesObjNum = Regex("""/Pages\s+(\d+)\s+\d+\s+R""")
                .find(catalogText)?.groupValues?.get(1)?.toIntOrNull() ?: return emptyMap()

            val pageObjNums = mutableListOf<Int>()
            collectPageObjNums(pagesObjNum, HashSet(), pageObjNums, ::readDictText)
            if (pageObjNums.isEmpty()) return emptyMap()

            val targetPages = if (activePageIndex != null && activePageIndex in pageObjNums.indices) {
                listOf(pageObjNums[activePageIndex])
            } else {
                pageObjNums.take(4)
            }

            val result = LinkedHashMap<Int, ByteArray>()
            for (pageObj in targetPages) {
                val pageText = readDictText(pageObj) ?: continue
                val propMap = extractPagePropertiesOcgMap(pageText, ::readDictText)
                if (propMap.size < 2) continue
                val contentObjs = extractContentsObjNums(pageText)
                for (cObj in contentObjs) {
                    if (result.containsKey(cObj)) continue
                    val rawObj = readRawObjectBytes(cObj) ?: continue
                    val reordered = reorderSingleStreamObject(
                        objBytes = rawObj,
                        objNum = cObj,
                        propMap = propMap,
                        desiredOrderTopToBottom = desiredOrderTopToBottom
                    )
                    if (reordered != null) {
                        result[cObj] = reordered
                    }
                }
            }
            return result
        }
    }

    /**
     * In-memory byte-array path used only by small files / JVM unit tests.
     */
    private fun buildReorderedStreamsFromBytes(
        pdfBytes: ByteArray,
        patchInfo: AiOcpPatchInfo,
        activePageIndex: Int?,
        desiredOrderTopToBottom: List<Int>
    ): Map<Int, ByteArray> {
        if (pdfBytes.size > MAX_SINGLE_OBJECT_BYTES) return emptyMap()
        val tmp = File.createTempFile("ai_patch_mem_", ".pdf")
        return try {
            tmp.writeBytes(pdfBytes)
            buildReorderedStreamsFromFile(
                file = tmp,
                basePdfLength = pdfBytes.size.toLong(),
                patchInfo = patchInfo,
                activePageIndex = activePageIndex,
                desiredOrderTopToBottom = desiredOrderTopToBottom
            )
        } finally {
            tmp.delete()
        }
    }

    private fun parseXrefChain(
        raf: RandomAccessFile,
        fileLen: Long,
        initialStartXref: Long
    ): Map<Int, Long> {
        val offsets = HashMap<Int, Long>(1024)
        var curXref: Long? = initialStartXref
        var hops = 0
        while (curXref != null && curXref in 0L until fileLen && hops < 12) {
            hops++
            raf.seek(curXref)
            val firstLine = raf.readLine()?.trim() ?: break
            if (!firstLine.startsWith("xref")) break

            var prevFromTrailer: Long? = null
            while (raf.filePointer < fileLen) {
                val line = raf.readLine()?.trim() ?: break
                if (line.isEmpty()) continue
                if (line.startsWith("trailer")) {
                    val rem = minOf(4096L, fileLen - raf.filePointer).toInt()
                    if (rem > 0) {
                        val tBuf = ByteArray(rem)
                        raf.readFully(tBuf)
                        val tText = line + "\n" + String(tBuf, StandardCharsets.ISO_8859_1)
                        prevFromTrailer = Regex("""/Prev\s+(\d+)""")
                            .find(tText)?.groupValues?.get(1)?.toLongOrNull()
                    }
                    break
                }
                val parts = line.split(' ').filter { it.isNotEmpty() }
                if (parts.size == 2) {
                    val startObj = parts[0].toIntOrNull()
                    val count = parts[1].toIntOrNull()
                    if (startObj != null && count != null && count in 0..500_000) {
                        for (k in 0 until count) {
                            val entryLine = raf.readLine()?.trim() ?: break
                            if (entryLine.length >= 17 && entryLine.endsWith("n")) {
                                val objOffset = entryLine.substring(0, 10).trim().toLongOrNull()
                                if (objOffset != null && objOffset > 0L) {
                                    // First-seen wins (latest incremental xref overrides earlier ones)
                                    offsets.putIfAbsent(startObj + k, objOffset)
                                }
                            }
                        }
                    }
                }
            }
            curXref = prevFromTrailer
        }
        return offsets
    }

    private fun collectPageObjNums(
        nodeObjNum: Int,
        visited: MutableSet<Int>,
        outPages: MutableList<Int>,
        readDictText: (Int) -> String?
    ) {
        if (!visited.add(nodeObjNum)) return
        val body = readDictText(nodeObjNum) ?: return
        if (Regex("""/Type\s*/Pages\b""").containsMatchIn(body)) {
            val kidsMatch = Regex("""/Kids\s*\[([^\]]*)\]""").find(body) ?: return
            for (m in Regex("""(\d+)\s+\d+\s+R""").findAll(kidsMatch.groupValues[1])) {
                val child = m.groupValues[1].toIntOrNull() ?: continue
                collectPageObjNums(child, visited, outPages, readDictText)
            }
        } else if (Regex("""/Type\s*/Page(?![a-zA-Z0-9_])""").containsMatchIn(body)) {
            outPages.add(nodeObjNum)
        }
    }

    private fun resolveStreamLength(headText: String, readDictText: (Int) -> String?): Int? {
        val direct = Regex("""/Length\s+(\d+)(?!\s+\d+\s+R)""").find(headText)?.groupValues?.get(1)?.toIntOrNull()
        if (direct != null) return direct
        val refObj = Regex("""/Length\s+(\d+)\s+\d+\s+R""").find(headText)?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        val refBody = readDictText(refObj) ?: return null
        return Regex("""\bobj\s+(\d+)""").find(refBody)?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""^\s*(\d+)""").find(refBody)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun extractPagePropertiesOcgMap(
        pageText: String,
        getObjectText: (Int) -> String?
    ): Map<String, Int> {
        val resDict = run {
            val inline = Regex("""/Resources\s*<<""").find(pageText)
            if (inline != null) {
                extractBalancedDict(pageText, inline.range.last - 1)
            } else {
                val ref = Regex("""/Resources\s+(\d+)\s+0\s+R""").find(pageText)?.groupValues?.get(1)?.toIntOrNull()
                ref?.let(getObjectText)
            }
        } ?: return emptyMap()

        val propsDict = run {
            val inline = Regex("""/Properties\s*<<""").find(resDict)
            if (inline != null) {
                extractBalancedDict(resDict, inline.range.last - 1)
            } else {
                val ref = Regex("""/Properties\s+(\d+)\s+0\s+R""").find(resDict)?.groupValues?.get(1)?.toIntOrNull()
                ref?.let(getObjectText)
            }
        } ?: return emptyMap()

        val map = LinkedHashMap<String, Int>()
        val entryRegex = Regex("""/([^\s/\[\]<>()]+)\s+(\d+)\s+0\s+R""")
        for (m in entryRegex.findAll(propsDict)) {
            val name = m.groupValues[1]
            val targetObj = m.groupValues[2].toIntOrNull() ?: continue
            map[name] = targetObj
        }
        return map
    }

    private fun extractContentsObjNums(pageText: String): List<Int> {
        val single = Regex("""/Contents\s+(\d+)\s+0\s+R""").find(pageText)
        if (single != null) {
            return listOfNotNull(single.groupValues[1].toIntOrNull())
        }
        val arrMatch = Regex("""/Contents\s*\[([^\]]*)\]""").find(pageText) ?: return emptyList()
        return Regex("""(\d+)\s+0\s+R""").findAll(arrMatch.groupValues[1])
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toList()
    }

    private fun reorderSingleStreamObject(
        objBytes: ByteArray,
        objNum: Int,
        propMap: Map<String, Int>,
        desiredOrderTopToBottom: List<Int>
    ): ByteArray? {
        val streamKw = indexOfBytes(objBytes, STREAM_KEYWORD, 0, objBytes.size)
        if (streamKw < 0) return null
        val endStreamKw = indexOfBytes(objBytes, ENDSTREAM_KEYWORD, streamKw + STREAM_KEYWORD.size, objBytes.size)
        if (endStreamKw < 0) return null

        val dictText = String(objBytes, 0, streamKw, StandardCharsets.ISO_8859_1)
        val isFlate = Regex("""/Filter\s*(?:/FlateDecode|\[\s*/FlateDecode\s*\])""").containsMatchIn(dictText)
        val hasOtherFilter = Regex("""/Filter\b""").containsMatchIn(dictText) && !isFlate
        if (hasOtherFilter) return null

        var dataStart = streamKw + STREAM_KEYWORD.size
        if (dataStart < endStreamKw && objBytes[dataStart] == '\r'.code.toByte()) dataStart++
        if (dataStart < endStreamKw && objBytes[dataStart] == '\n'.code.toByte()) dataStart++
        var dataEnd = endStreamKw
        if (dataEnd > dataStart && objBytes[dataEnd - 1] == '\n'.code.toByte()) dataEnd--
        if (dataEnd > dataStart && objBytes[dataEnd - 1] == '\r'.code.toByte()) dataEnd--
        if (dataEnd <= dataStart) return null

        val decodedBytes = if (isFlate) {
            inflateBytesCapped(objBytes, dataStart, dataEnd - dataStart, MAX_INFLATED_STREAM_BYTES) ?: return null
        } else {
            if (dataEnd - dataStart > MAX_INFLATED_STREAM_BYTES) return null
            objBytes.copyOfRange(dataStart, dataEnd)
        }

        val plan = findReorderableOcBlockSpans(decodedBytes, propMap, desiredOrderTopToBottom) ?: return null

        val compressedOut = ByteArrayOutputStream(minOf(decodedBytes.size, 262_144))
        if (isFlate) {
            DeflaterOutputStream(compressedOut, Deflater(Deflater.DEFAULT_COMPRESSION)).use { defOut ->
                writeReorderedStreamBytes(decodedBytes, plan, defOut)
            }
        } else {
            writeReorderedStreamBytes(decodedBytes, plan, compressedOut)
        }
        val payload = compressedOut.toByteArray()
        val filterPart = if (isFlate) "/Filter/FlateDecode" else ""

        val out = ByteArrayOutputStream(payload.size + 96)
        out.write("$objNum 0 obj\n<</Length ${payload.size}$filterPart>>\nstream\n".toByteArray(StandardCharsets.ISO_8859_1))
        out.write(payload)
        out.write("\nendstream\nendobj\n".toByteArray(StandardCharsets.ISO_8859_1))
        return out.toByteArray()
    }

    private fun findImmediatePrecedingToken(data: ByteArray, lowerLimit: Int, pos: Int, tokenByte: Byte): Int {
        var p = pos - 1
        while (p >= lowerLimit && isWhitespaceByte(data[p])) p--
        if (p >= lowerLimit && data[p] == tokenByte && (p == lowerLimit || isWhitespaceOrDelimiterByte(data[p - 1]))) {
            return p
        }
        return -1
    }

    private fun findImmediateFollowingToken(data: ByteArray, pos: Int, upperLimit: Int, tokenByte: Byte): Int {
        var p = pos
        while (p < upperLimit && isWhitespaceByte(data[p])) p++
        if (p < upperLimit && data[p] == tokenByte && (p + 1 == upperLimit || isWhitespaceOrDelimiterByte(data[p + 1]))) {
            p++
            while (p < upperLimit && (data[p] == '\r'.code.toByte() || data[p] == '\n'.code.toByte())) p++
            return p
        }
        return -1
    }

    private fun skipWs(data: ByteArray, start: Int): Int {
        var p = start
        while (p < data.size && isWhitespaceByte(data[p])) p++
        return p
    }

    private fun skipNameChars(data: ByteArray, start: Int): Int {
        var p = start
        while (p < data.size && !isWhitespaceOrDelimiterByte(data[p])) p++
        return p
    }

    private fun matchesToken(data: ByteArray, pos: Int, c0: Char, c1: Char, c2: Char): Boolean {
        if (pos < 0 || pos + 3 > data.size) return false
        if (data[pos] != c0.code.toByte() || data[pos + 1] != c1.code.toByte() || data[pos + 2] != c2.code.toByte()) {
            return false
        }
        return pos + 3 == data.size || isWhitespaceOrDelimiterByte(data[pos + 3])
    }

    private fun skipBalancedDictBytes(data: ByteArray, openPos: Int, maxPos: Int): Int {
        var depth = 0
        var i = openPos
        while (i + 1 < maxPos) {
            if (data[i] == '<'.code.toByte() && data[i + 1] == '<'.code.toByte()) {
                depth++
                i += 2
                continue
            } else if (data[i] == '>'.code.toByte() && data[i + 1] == '>'.code.toByte()) {
                depth--
                i += 2
                if (depth == 0) return i
                continue
            }
            i++
        }
        return -1
    }

    private fun isWhitespaceByte(b: Byte): Boolean = when (b.toInt() and 0xFF) {
        0x00, 0x09, 0x0A, 0x0C, 0x0D, 0x20 -> true
        else -> false
    }

    private fun isWhitespaceOrDelimiterByte(b: Byte): Boolean = when (b.toInt() and 0xFF) {
        0x00, 0x09, 0x0A, 0x0C, 0x0D, 0x20,
        '('.code, ')'.code, '<'.code, '>'.code, '['.code, ']'.code, '{'.code, '}'.code, '/'.code, '%'.code -> true
        else -> false
    }

    private fun extractBalancedDict(text: String, openPos: Int): String? {
        if (openPos < 0 || openPos + 1 >= text.length || text[openPos] != '<' || text[openPos + 1] != '<') return null
        var depth = 0
        var i = openPos
        while (i + 1 < text.length) {
            if (text[i] == '<' && text[i + 1] == '<') {
                depth++
                i += 2
                continue
            } else if (text[i] == '>' && text[i + 1] == '>') {
                depth--
                i += 2
                if (depth == 0) {
                    return text.substring(openPos + 2, i - 2)
                }
                continue
            }
            i++
        }
        return null
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, start: Int, end: Int = haystack.size): Int {
        val limit = minOf(end, haystack.size) - needle.size
        if (needle.isEmpty() || limit < start) return -1
        outer@ for (i in start..limit) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun inflateBytesCapped(input: ByteArray, offset: Int, length: Int, maxOutputBytes: Int): ByteArray? {
        val inflater = Inflater()
        return try {
            inflater.setInput(input, offset, length)
            val out = ByteArrayOutputStream(minOf(length * 3, 262_144))
            val buf = ByteArray(16_384)
            var total = 0
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n > 0) {
                    total += n
                    if (total > maxOutputBytes) return null
                    out.write(buf, 0, n)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                }
            }
            out.toByteArray()
        } catch (_: Throwable) {
            null
        } finally {
            inflater.end()
        }
    }
}
