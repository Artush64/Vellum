package com.designviewer.app.parser

import com.designviewer.app.model.AiArtboard
import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AiLayer
import com.designviewer.app.model.AiOcpPatchInfo
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin Adobe Illustrator (.ai) parser.
 * Modern Illustrator files saved with "Create PDF Compatible File" embed a complete PDF stream
 * starting with `%PDF-` and ending with `%%EOF`, including `/OCProperties` / `/OCG` layer definitions.
 *
 * Use [parseFile] for large `.ai` files on Android to stream from disk with < 1 MB RAM usage.
 */
object AiParser {

    private val PDF_HEADER = "%PDF-".toByteArray(StandardCharsets.US_ASCII)
    private val PDF_EOF = "%%EOF".toByteArray(StandardCharsets.US_ASCII)
    private val END_OBJ = "endobj".toByteArray(StandardCharsets.US_ASCII)

    private const val STREAM_WINDOW_BYTES = 262_144 // 256 KB
    private const val STREAM_OVERLAP_BYTES = 16_384  // 16 KB

    private data class TrailerScanResult(
        val catalogObjNum: Int?,
        val trailerSize: Int?,
        val infoRef: String?,
        val startXref: Long?
    )

    private data class OcgHierarchyMeta(
        val parentObjectNumber: Int? = null,
        val groupPath: List<String> = emptyList(),
        val depth: Int = 0
    )

    private data class OcpParseResult(
        val layers: List<AiLayer>,
        val patchInfo: AiOcpPatchInfo?,
        val ocgObjNumbers: List<Int>,
        val baseStateOff: Boolean,
        val onIds: Set<Int>,
        val offIds: Set<Int>,
        val hierarchyByObjNum: Map<Int, OcgHierarchyMeta> = emptyMap()
    )

    fun parse(file: File): AiDocument = parseFile(file)

    fun parse(stream: InputStream): AiDocument = parse(stream.readBytes())

    /**
     * Streaming file parser that keeps peak memory under ~1 MB even for 50–100+ MB `.ai` files.
     */
    fun parseFile(file: File): AiDocument {
        val totalLen = file.length()
        if (totalLen <= 0L) {
            return incompatibleAiDocument()
        }

        val pdfStart = findPatternInFile(file, PDF_HEADER, 0L)
        if (pdfStart < 0L) {
            return incompatibleAiDocument()
        }

        val lastEof = findLastEofInFile(file, pdfStart)
        val pdfEnd = if (lastEof >= pdfStart) {
            computePdfEndAfterEof(file, lastEof + PDF_EOF.size, totalLen)
        } else {
            totalLen
        }

        val trimmedFile = if (pdfStart == 0L && pdfEnd == totalLen) {
            null
        } else {
            File.createTempFile("ai_trimmed_", ".pdf", file.parentFile).also { tmp ->
                try {
                    copyFileRange(file, tmp, pdfStart, pdfEnd)
                } catch (t: Throwable) {
                    tmp.delete()
                    throw t
                }
            }
        }
        val activePdfFile = trimmedFile ?: file
        try {
            val activeLen = activePdfFile.length()

        val headSlice = readFileSlice(activePdfFile, 0L, minOf(activeLen, 131_072L).toInt())
        val headText = String(headSlice, StandardCharsets.ISO_8859_1)
        val pdfVersion = Regex("""%PDF-(\d+\.\d+)""").find(headText)?.groupValues?.get(1)

        val tailSize = minOf(activeLen, 16_384L).toInt()
        val tailSlice = readFileSlice(activePdfFile, (activeLen - tailSize).coerceAtLeast(0L), tailSize)
        val tailText = String(tailSlice, StandardCharsets.ISO_8859_1)
        val trailer = parseTrailer(tailText)

        val xrefOffsets = trailer.startXref?.let { parseClassicXrefTable(activePdfFile, it) }
        val fastDoc = if (xrefOffsets != null && trailer.catalogObjNum != null) {
            tryParseViaXref(
                file = activePdfFile,
                fileLen = activeLen,
                pdfVersion = pdfVersion,
                trailer = trailer,
                xrefOffsets = xrefOffsets
            )
        } else {
            null
        }
        if (fastDoc != null) {
            return fastDoc
        }

        val catalogObjNum = trailer.catalogObjNum ?: findCatalogObjNumInText(headText)
        val catalogBody = catalogObjNum?.let { objNum ->
            findObjectBodyInText(headSlice, headText, objNum)
                ?: findObjectBodyInFile(activePdfFile, objNum)
        }

        val ocpInterim = if (catalogObjNum != null && catalogBody != null) {
            parseCatalogOcpInterim(
                catalogObjNum = catalogObjNum,
                catalogBody = catalogBody,
                trailer = trailer,
                resolveArrayFromFile = { refNum ->
                    findObjectBodyInText(headSlice, headText, refNum)
                        ?: findObjectBodyInFile(activePdfFile, refNum)
                }
            )
        } else {
            null
        }

        val infoObjNum = trailer.infoRef?.substringBefore(' ')?.toIntOrNull()
        val wantedObjNums = HashSet<Int>().apply {
            ocpInterim?.ocgObjNumbers?.let(::addAll)
            if (infoObjNum != null) add(infoObjNum)
        }

        // Single streaming sliding-window pass for pages, MediaBoxes, Info, and OCG object bodies
        var pageMatches = 0
        var pagesCountFallback = 0
        val mediaBoxes = mutableListOf<Pair<Float, Float>>()
        val foundObjBodies = HashMap<Int, String>()
        var fallbackTitle: String? = null
        var fallbackCreator: String? = null
        var fallbackProducer: String? = null

        val pageRegex = Regex("""/Type\s*/Page(?![a-zA-Z0-9_])""")
        val countRegex = Regex("""/Type\s*/Pages\b[^>]*?/Count\s+(\d+)""")
        val mediaBoxRegex = Regex(
            """/MediaBox\s*\[\s*(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s*\]"""
        )

        val stepBytes = STREAM_WINDOW_BYTES - STREAM_OVERLAP_BYTES
        RandomAccessFile(activePdfFile, "r").use { raf ->
            val buf = ByteArray(STREAM_WINDOW_BYTES)
            var offset = 0L
            while (offset < activeLen) {
                raf.seek(offset)
                val readLen = readFullyUpTo(raf, buf, STREAM_WINDOW_BYTES)
                if (readLen <= 0) break

                val isLastChunk = offset + readLen >= activeLen
                val uniqueLimit = if (isLastChunk) readLen else minOf(readLen, stepBytes)
                val chunkText = String(buf, 0, readLen, StandardCharsets.ISO_8859_1)

                pageMatches += pageRegex.findAll(chunkText)
                    .count { it.range.first < uniqueLimit }

                countRegex.findAll(chunkText).forEach { m ->
                    if (m.range.first < uniqueLimit) {
                        val c = m.groupValues[1].toIntOrNull() ?: 0
                        if (c > pagesCountFallback) pagesCountFallback = c
                    }
                }

                mediaBoxRegex.findAll(chunkText).forEach { match ->
                    if (match.range.first < uniqueLimit) {
                        val x1 = match.groupValues[1].toFloatOrNull() ?: 0f
                        val y1 = match.groupValues[2].toFloatOrNull() ?: 0f
                        val x2 = match.groupValues[3].toFloatOrNull() ?: 0f
                        val y2 = match.groupValues[4].toFloatOrNull() ?: 0f
                        mediaBoxes.add(Pair(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)))
                    }
                }

                if (fallbackTitle == null) fallbackTitle = extractPdfInfoField(chunkText, "Title")
                if (fallbackCreator == null) fallbackCreator = extractPdfInfoField(chunkText, "Creator")
                if (fallbackProducer == null) fallbackProducer = extractPdfInfoField(chunkText, "Producer")

                if (wantedObjNums.isNotEmpty()) {
                    for (objNum in wantedObjNums) {
                        if (foundObjBodies.containsKey(objNum)) continue
                        val objOffsetInChunk = findObjectMarkerOffset(buf, readLen, uniqueLimit, objNum)
                        if (objOffsetInChunk >= 0) {
                            val absAfterMarker = offset + objOffsetInChunk
                            val slice = readObjectUntilEndObj(activePdfFile, absAfterMarker)
                            if (slice != null) {
                                foundObjBodies[objNum] = slice
                            }
                        }
                    }
                }

                if (isLastChunk) break
                offset += stepBytes
            }
        }

        val infoBody = infoObjNum?.let { foundObjBodies[it] }
        val title = infoBody?.let { extractPdfInfoField(it, "Title") } ?: fallbackTitle
        val creator = infoBody?.let { extractPdfInfoField(it, "Creator") } ?: fallbackCreator
        val producer = infoBody?.let { extractPdfInfoField(it, "Producer") } ?: fallbackProducer

        val pageCount = maxOf(pageMatches, pagesCountFallback, 1)
        val artboards = buildArtboards(pageCount, mediaBoxes)

        val layers = ocpInterim?.let { interim ->
            interim.ocgObjNumbers.mapIndexed { index, objNum ->
                val body = foundObjBodies[objNum]
                val name = body?.let(::extractOcgName) ?: "Layer ${index + 1}"
                val initiallyVisible = if (interim.baseStateOff) {
                    objNum in interim.onIds
                } else {
                    objNum !in interim.offIds
                }
                val meta = interim.hierarchyByObjNum[objNum]
                AiLayer(
                    objectNumber = objNum,
                    name = name,
                    initiallyVisible = initiallyVisible,
                    parentObjectNumber = meta?.parentObjectNumber,
                    groupPath = meta?.groupPath ?: emptyList(),
                    depth = meta?.depth ?: 0
                )
            }
        } ?: emptyList()

        return AiDocument(
            pdfBytes = ByteArray(0),
            pdfFilePath = activePdfFile.absolutePath,
            pdfByteLength = activeLen,
            isPdfCompatible = true,
            pdfVersion = pdfVersion,
            pageCount = pageCount,
            artboards = artboards,
            title = title,
            creator = creator,
            producer = producer,
            layers = layers,
            ocpPatchInfo = ocpInterim?.patchInfo
        )
        } catch (t: Throwable) {
            trimmedFile?.delete()
            throw t
        }
    }

    fun parse(bytes: ByteArray): AiDocument {
        val pdfStart = indexOfBytes(bytes, PDF_HEADER, 0)
        if (pdfStart < 0) {
            return incompatibleAiDocument()
        }

        val lastEof = lastIndexOfBytes(bytes, PDF_EOF)
        val pdfEnd = if (lastEof >= pdfStart) {
            var end = lastEof + PDF_EOF.size
            while (end < bytes.size && (bytes[end] == '\r'.code.toByte() || bytes[end] == '\n'.code.toByte())) {
                end++
            }
            end
        } else {
            bytes.size
        }

        val pdfBytes = bytes.copyOfRange(pdfStart, pdfEnd)
        val pdfText = String(pdfBytes, StandardCharsets.ISO_8859_1)

        val pdfVersion = Regex("""%PDF-(\d+\.\d+)""").find(pdfText)?.groupValues?.get(1)
        val title = extractPdfInfoField(pdfText, "Title")
        val creator = extractPdfInfoField(pdfText, "Creator")
        val producer = extractPdfInfoField(pdfText, "Producer")

        val pageMatches = Regex("""/Type\s*/Page(?![a-zA-Z0-9_])""").findAll(pdfText).count()
        val countFallback = Regex("""/Type\s*/Pages\b[^>]*?/Count\s+(\d+)""")
            .find(pdfText)
            ?.groupValues?.get(1)
            ?.toIntOrNull() ?: 0
        val pageCount = maxOf(pageMatches, countFallback, 1)

        val mediaBoxRegex = Regex(
            """/MediaBox\s*\[\s*(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s*\]"""
        )
        val mediaBoxes = mediaBoxRegex.findAll(pdfText).map { match ->
            val x1 = match.groupValues[1].toFloatOrNull() ?: 0f
            val y1 = match.groupValues[2].toFloatOrNull() ?: 0f
            val x2 = match.groupValues[3].toFloatOrNull() ?: 0f
            val y2 = match.groupValues[4].toFloatOrNull() ?: 0f
            Pair(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1))
        }.toList()

        val artboards = buildArtboards(pageCount, mediaBoxes)
        val (layers, patchInfo) = parseOptionalContentLayers(pdfBytes, pdfText)

        return AiDocument(
            pdfBytes = pdfBytes,
            pdfFilePath = null,
            pdfByteLength = pdfBytes.size.toLong(),
            isPdfCompatible = true,
            pdfVersion = pdfVersion,
            pageCount = pageCount,
            artboards = artboards,
            title = title,
            creator = creator,
            producer = producer,
            layers = layers,
            ocpPatchInfo = patchInfo
        )
    }

    private fun incompatibleAiDocument(): AiDocument {
        return AiDocument(
            pdfBytes = ByteArray(0),
            pdfFilePath = null,
            pdfByteLength = 0L,
            isPdfCompatible = false,
            pdfVersion = null,
            pageCount = 0,
            artboards = emptyList(),
            title = null,
            creator = null,
            producer = null
        )
    }

    private fun buildArtboards(pageCount: Int, mediaBoxes: List<Pair<Float, Float>>): List<AiArtboard> {
        return (0 until pageCount).map { idx ->
            val dims = mediaBoxes.getOrNull(idx) ?: mediaBoxes.lastOrNull()
            val label = if (dims != null) {
                "Artboard ${idx + 1} (${dims.first.toInt()} × ${dims.second.toInt()} pt)"
            } else {
                "Artboard ${idx + 1}"
            }
            AiArtboard(
                index = idx,
                title = label,
                widthPt = dims?.first,
                heightPt = dims?.second
            )
        }
    }

    private fun tryParseViaXref(
        file: File,
        fileLen: Long,
        pdfVersion: String?,
        trailer: TrailerScanResult,
        xrefOffsets: Map<Int, Long>
    ): AiDocument? {
        val catalogObjNum = trailer.catalogObjNum ?: return null
        if (!xrefOffsets.containsKey(catalogObjNum)) return null

        val readObjFast: (Int) -> String? = { objNum ->
            val off = xrefOffsets[objNum]
            if (off != null && off in 0L until fileLen) {
                readObjectBodyAtOffset(file, off)
            } else {
                null
            }
        }

        val catalogBody = readObjFast(catalogObjNum) ?: return null
        val pagesObjNum = Regex("""/Pages\s+(\d+)\s+\d+\s+R""")
            .find(catalogBody)
            ?.groupValues?.get(1)
            ?.toIntOrNull() ?: return null

        val pageMediaBoxes = mutableListOf<Pair<Float, Float>?>()
        collectPagesFromTree(
            nodeObjNum = pagesObjNum,
            inheritedMediaBox = null,
            visited = HashSet(),
            outMediaBoxes = pageMediaBoxes,
            readObj = readObjFast
        )
        if (pageMediaBoxes.isEmpty()) return null

        val ocpInterim = parseCatalogOcpInterim(
            catalogObjNum = catalogObjNum,
            catalogBody = catalogBody,
            trailer = trailer,
            resolveArrayFromFile = readObjFast
        )

        val layers = ocpInterim?.let { interim ->
            interim.ocgObjNumbers.mapIndexed { index, objNum ->
                val body = readObjFast(objNum)
                val name = body?.let(::extractOcgName) ?: "Layer ${index + 1}"
                val initiallyVisible = if (interim.baseStateOff) {
                    objNum in interim.onIds
                } else {
                    objNum !in interim.offIds
                }
                val meta = interim.hierarchyByObjNum[objNum]
                AiLayer(
                    objectNumber = objNum,
                    name = name,
                    initiallyVisible = initiallyVisible,
                    parentObjectNumber = meta?.parentObjectNumber,
                    groupPath = meta?.groupPath ?: emptyList(),
                    depth = meta?.depth ?: 0
                )
            }
        } ?: emptyList()

        val infoObjNum = trailer.infoRef?.substringBefore(' ')?.toIntOrNull()
        val infoBody = infoObjNum?.let(readObjFast)
        val title = infoBody?.let { extractPdfInfoField(it, "Title") }
        val creator = infoBody?.let { extractPdfInfoField(it, "Creator") }
        val producer = infoBody?.let { extractPdfInfoField(it, "Producer") }

        val nonNullBoxes = pageMediaBoxes.mapNotNull { it }
        val artboards = (pageMediaBoxes.indices).map { idx ->
            val dims = pageMediaBoxes[idx] ?: nonNullBoxes.lastOrNull()
            val label = if (dims != null) {
                "Artboard ${idx + 1} (${dims.first.toInt()} × ${dims.second.toInt()} pt)"
            } else {
                "Artboard ${idx + 1}"
            }
            AiArtboard(
                index = idx,
                title = label,
                widthPt = dims?.first,
                heightPt = dims?.second
            )
        }

        return AiDocument(
            pdfBytes = ByteArray(0),
            pdfFilePath = file.absolutePath,
            pdfByteLength = fileLen,
            isPdfCompatible = true,
            pdfVersion = pdfVersion,
            pageCount = pageMediaBoxes.size,
            artboards = artboards,
            title = title,
            creator = creator,
            producer = producer,
            layers = layers,
            ocpPatchInfo = ocpInterim?.patchInfo
        )
    }

    private fun collectPagesFromTree(
        nodeObjNum: Int,
        inheritedMediaBox: Pair<Float, Float>?,
        visited: MutableSet<Int>,
        outMediaBoxes: MutableList<Pair<Float, Float>?>,
        readObj: (Int) -> String?
    ) {
        if (!visited.add(nodeObjNum)) return
        val body = readObj(nodeObjNum) ?: return

        val ownMediaBox = Regex(
            """/MediaBox\s*\[\s*(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s+(-?\d+(?:\.\d+)?)\s*\]"""
        ).find(body)?.let { match ->
            val x1 = match.groupValues[1].toFloatOrNull() ?: 0f
            val y1 = match.groupValues[2].toFloatOrNull() ?: 0f
            val x2 = match.groupValues[3].toFloatOrNull() ?: 0f
            val y2 = match.groupValues[4].toFloatOrNull() ?: 0f
            Pair(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1))
        }
        val effectiveBox = ownMediaBox ?: inheritedMediaBox

        val kidsArrayBody = extractArrayForKeyWithResolver(body, "Kids", readObj)
        if (kidsArrayBody != null) {
            val childRefs = Regex("""(\d+)\s+\d+\s+R""").findAll(kidsArrayBody)
                .mapNotNull { it.groupValues[1].toIntOrNull() }
                .toList()
            for (childObj in childRefs) {
                collectPagesFromTree(childObj, effectiveBox, visited, outMediaBoxes, readObj)
            }
        } else {
            outMediaBoxes.add(effectiveBox)
        }
    }

    private fun parseClassicXrefTable(file: File, startXrefOffset: Long): Map<Int, Long>? {
        val len = file.length()
        if (startXrefOffset < 0L || startXrefOffset >= len) return null

        val offsets = HashMap<Int, Long>()
        val visited = HashSet<Long>()
        var currentOffset: Long? = startXrefOffset

        RandomAccessFile(file, "r").use { raf ->
            while (true) {
                val off = currentOffset ?: break
                if (off < 0L || off >= len || !visited.add(off)) break
                raf.seek(off)

                val firstLine = raf.readLine()?.trim() ?: return null
                if (!firstLine.startsWith("xref")) {
                    return if (offsets.isEmpty()) null else offsets
                }

                var nextPrev: Long? = null
                while (true) {
                    val line = raf.readLine() ?: break
                    val trimmed = line.trim()
                    if (trimmed.isEmpty()) continue
                    if (trimmed.startsWith("trailer")) {
                        val trailerSb = StringBuilder(trimmed)
                        while (trailerSb.length < 4096) {
                            val tLine = raf.readLine() ?: break
                            trailerSb.append('\n').append(tLine)
                            if (tLine.contains("startxref") || tLine.contains("%%EOF")) break
                        }
                        nextPrev = Regex("""/Prev\s+(\d+)""")
                            .find(trailerSb.toString())
                            ?.groupValues?.get(1)
                            ?.toLongOrNull()
                        break
                    }

                    val parts = trimmed.split(Regex("""\s+"""))
                    if (parts.size < 2) break
                    val firstObj = parts[0].toIntOrNull() ?: break
                    val count = parts[1].toIntOrNull() ?: break

                    for (i in 0 until count) {
                        val entryLine = raf.readLine()?.trim() ?: break
                        val eParts = entryLine.split(Regex("""\s+"""))
                        if (eParts.size >= 3 && eParts[2] == "n") {
                            val objOffset = eParts[0].toLongOrNull()
                            if (objOffset != null) {
                                val objNum = firstObj + i
                                if (!offsets.containsKey(objNum)) {
                                    offsets[objNum] = objOffset
                                }
                            }
                        }
                    }
                }
                currentOffset = nextPrev
            }
        }
        return if (offsets.isEmpty()) null else offsets
    }

    private fun readObjectBodyAtOffset(file: File, offset: Long): String? {
        val maxRead = minOf(32_768L, (file.length() - offset).coerceAtLeast(0L)).toInt()
        if (maxRead <= 0) return null
        val slice = readFileSlice(file, offset, maxRead)
        val text = String(slice, StandardCharsets.ISO_8859_1)
        val headerMatch = Regex("""^\s*\d+\s+\d+\s+obj\b""").find(text) ?: return null
        val afterObj = headerMatch.range.last + 1
        val endIdx = text.indexOf("endobj", afterObj)
        return if (endIdx >= afterObj) {
            text.substring(afterObj, endIdx)
        } else {
            text.substring(afterObj)
        }
    }

    private fun parseTrailer(tail: String): TrailerScanResult {
        val trailerMatch = Regex("""trailer\s*<<""").findAll(tail).lastOrNull()
        val trailerInfo = if (trailerMatch != null) {
            extractBalancedDict(tail, trailerMatch.range.last - 1)?.first
        } else {
            null
        }
        val startXref = Regex("""startxref\s+(\d+)""").findAll(tail).lastOrNull()
            ?.groupValues?.get(1)?.toLongOrNull()
        val rootFromTrailer = trailerInfo?.let {
            Regex("""/Root\s+(\d+)\s+\d+\s+R""").find(it)?.groupValues?.get(1)?.toIntOrNull()
        }
        val trailerSize = trailerInfo?.let {
            Regex("""/Size\s+(\d+)""").find(it)?.groupValues?.get(1)?.toIntOrNull()
        }
        val infoRef = trailerInfo?.let {
            Regex("""/Info\s+(\d+\s+\d+\s+R)""").find(it)?.groupValues?.get(1)
        }
        return TrailerScanResult(rootFromTrailer, trailerSize, infoRef, startXref)
    }

    private fun findCatalogObjNumInText(headText: String): Int? {
        val catMatch = Regex("""(\d+)\s+0\s+obj\b""").findAll(headText).firstOrNull { m ->
            val slice = headText.substring(m.range.first, minOf(headText.length, m.range.first + 2048))
            slice.contains("/OCProperties") && slice.contains("/Pages")
        }
        return catMatch?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun parseCatalogOcpInterim(
        catalogObjNum: Int,
        catalogBody: String,
        trailer: TrailerScanResult,
        resolveArrayFromFile: (Int) -> String?
    ): OcpParseResult? {
        val catalogDictStart = catalogBody.indexOf("<<")
        if (catalogDictStart < 0) return null
        val (catalogDictContent, _) = extractBalancedDict(catalogBody, catalogDictStart) ?: return null

        val ocpKeyMatch = Regex("""/OCProperties\s*<<""").find(catalogDictContent) ?: return null
        val ocpDictStart = ocpKeyMatch.range.last - 1
        val (ocpDictContent, ocpDictEndExclusive) = extractBalancedDict(catalogDictContent, ocpDictStart)
            ?: return null

        val catalogDictWithoutOcp = (
            catalogDictContent.substring(0, ocpKeyMatch.range.first) +
                catalogDictContent.substring(ocpDictEndExclusive)
            ).trim()

        val ocgsArrayBody = extractArrayForKeyWithResolver(ocpDictContent, "OCGs", resolveArrayFromFile)
            ?: return null
        val ocgObjNumbers = Regex("""(\d+)\s+0\s+R""").findAll(ocgsArrayBody)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .distinct()
            .toList()
        if (ocgObjNumbers.isEmpty()) return null

        val dMatch = Regex("""/D\s*<<""").find(ocpDictContent)
        val dDictContent = dMatch?.let {
            extractBalancedDict(ocpDictContent, it.range.last - 1)?.first
        }

        val baseStateOff = dDictContent != null && Regex("""/BaseState\s*/OFF\b""").containsMatchIn(dDictContent)
        val onIds = dDictContent?.let {
            extractArrayForKeyWithResolver(it, "ON", resolveArrayFromFile)?.let(::extractObjRefs)
        } ?: emptySet()
        val offIds = dDictContent?.let {
            extractArrayForKeyWithResolver(it, "OFF", resolveArrayFromFile)?.let(::extractObjRefs)
        } ?: emptySet()

        val orderEntry = dDictContent?.let { d ->
            val orderRef = Regex("""/Order\s+(\d+\s+\d+\s+R)""").find(d)?.groupValues?.get(1)
            if (orderRef != null) {
                orderRef
            } else {
                val orderArr = Regex("""/Order\s*\[""").find(d)
                orderArr?.let { m -> extractBalancedBrackets(d, m.range.last)?.let { "[$it]" } }
            }
        }

        val ocgSet = ocgObjNumbers.toSet()
        val orderedIdsFromOrder = mutableListOf<Int>()
        val hierarchyByObjNum = HashMap<Int, OcgHierarchyMeta>()

        dDictContent?.let { d ->
            extractArrayForKeyWithResolver(d, "Order", resolveArrayFromFile)?.let { body ->
                parseOrderArrayTree(
                    arrayBody = body,
                    ocgSet = ocgSet,
                    parentObjNum = null,
                    groupPath = emptyList(),
                    depth = 0,
                    visitedRefs = HashSet(),
                    resolveObjBody = resolveArrayFromFile,
                    outOrder = orderedIdsFromOrder,
                    outHierarchy = hierarchyByObjNum
                )
            }
        }

        val sortedOcgObjNumbers = if (orderedIdsFromOrder.isNotEmpty()) {
            (orderedIdsFromOrder.filter { it in ocgSet } + ocgObjNumbers.filterNot { it in orderedIdsFromOrder }).distinct()
        } else {
            ocgObjNumbers
        }

        val patchInfo = if (trailer.trailerSize != null && trailer.startXref != null) {
            AiOcpPatchInfo(
                catalogObjectNumber = catalogObjNum,
                catalogDictWithoutOcp = catalogDictWithoutOcp,
                ocgsArrayBody = ocgsArrayBody,
                orderEntry = orderEntry,
                trailerSize = trailer.trailerSize,
                trailerInfoRef = trailer.infoRef,
                prevStartXref = trailer.startXref
            )
        } else {
            null
        }

        return OcpParseResult(
            layers = emptyList(),
            patchInfo = patchInfo,
            ocgObjNumbers = sortedOcgObjNumbers,
            baseStateOff = baseStateOff,
            onIds = onIds,
            offIds = offIds,
            hierarchyByObjNum = hierarchyByObjNum
        )
    }

    /**
     * Recursively parses a PDF `/Order` array (PDF 1.7 §8.11.4.3) preserving nested sublayers:
     * - `[ 10 0 R [ 11 0 R 12 0 R ] ]` -> OCGs 11 and 12 have `parentObjectNumber = 10`
     * - `[ [ (Buildings) 11 0 R 12 0 R ] ]` -> OCGs 11 and 12 have `groupPath = ["Buildings"]`
     * - Indirect array references `99 0 R` where 99 is not an OCG -> resolved and recursed
     */
    private fun parseOrderArrayTree(
        arrayBody: String,
        ocgSet: Set<Int>,
        parentObjNum: Int?,
        groupPath: List<String>,
        depth: Int,
        visitedRefs: MutableSet<Int>,
        resolveObjBody: (Int) -> String?,
        outOrder: MutableList<Int>,
        outHierarchy: MutableMap<Int, OcgHierarchyMeta>
    ) {
        var pos = 0
        val len = arrayBody.length
        var activeGroupPath = groupPath
        var lastOcgObj: Int? = null
        var pendingLabelForNextArray: String? = null
        var seenAnyEntry = false

        while (pos < len) {
            while (pos < len && arrayBody[pos].isWhitespace()) pos++
            if (pos >= len) break

            when (val ch = arrayBody[pos]) {
                '[' -> {
                    val nestedBody = extractBalancedBrackets(arrayBody, pos)
                    if (nestedBody == null) {
                        pos++
                        continue
                    }
                    val nextParent = if (pendingLabelForNextArray == null && lastOcgObj != null) {
                        lastOcgObj
                    } else {
                        parentObjNum
                    }
                    val nextPath = if (pendingLabelForNextArray != null) {
                        activeGroupPath + pendingLabelForNextArray
                    } else {
                        activeGroupPath
                    }
                    pendingLabelForNextArray = null
                    lastOcgObj = null
                    parseOrderArrayTree(
                        arrayBody = nestedBody,
                        ocgSet = ocgSet,
                        parentObjNum = nextParent,
                        groupPath = nextPath,
                        depth = depth + 1,
                        visitedRefs = visitedRefs,
                        resolveObjBody = resolveObjBody,
                        outOrder = outOrder,
                        outHierarchy = outHierarchy
                    )
                    pos += nestedBody.length + 2
                    seenAnyEntry = true
                }
                '(' -> {
                    val rawLit = extractPdfLiteral(arrayBody, pos)
                    if (rawLit == null) {
                        pos++
                        continue
                    }
                    val decoded = decodePdfString(rawLit).trim()
                    pos += rawLit.length
                    var peek = pos
                    while (peek < len && arrayBody[peek].isWhitespace()) peek++
                    if (decoded.isNotEmpty()) {
                        if (peek < len && arrayBody[peek] == '[') {
                            pendingLabelForNextArray = decoded
                        } else if (!seenAnyEntry && depth > 0) {
                            // PDF spec: leading string inside a nested array labels that group
                            activeGroupPath = activeGroupPath + decoded
                        } else {
                            pendingLabelForNextArray = decoded
                        }
                    }
                    lastOcgObj = null
                    seenAnyEntry = true
                }
                '<' -> {
                    if (pos + 1 < len && arrayBody[pos + 1] == '<') {
                        pos += 2
                        continue
                    }
                    val endHex = arrayBody.indexOf('>', pos + 1)
                    if (endHex < 0) {
                        pos++
                        continue
                    }
                    val decoded = decodePdfHexString(arrayBody.substring(pos + 1, endHex)).trim()
                    pos = endHex + 1
                    var peek = pos
                    while (peek < len && arrayBody[peek].isWhitespace()) peek++
                    if (decoded.isNotEmpty()) {
                        if (peek < len && arrayBody[peek] == '[') {
                            pendingLabelForNextArray = decoded
                        } else if (!seenAnyEntry && depth > 0) {
                            activeGroupPath = activeGroupPath + decoded
                        } else {
                            pendingLabelForNextArray = decoded
                        }
                    }
                    lastOcgObj = null
                    seenAnyEntry = true
                }
                else -> {
                    if (ch.isDigit()) {
                        val refMatch = Regex("""^(\d+)\s+(\d+)\s+R\b""").find(arrayBody.substring(pos))
                        if (refMatch != null) {
                            val objNum = refMatch.groupValues[1].toIntOrNull()
                            pos += refMatch.value.length
                            if (objNum != null) {
                                if (objNum in ocgSet) {
                                    val effectivePath = if (pendingLabelForNextArray != null) {
                                        activeGroupPath + pendingLabelForNextArray
                                    } else {
                                        activeGroupPath
                                    }
                                    val effectiveDepth = maxOf(depth, effectivePath.size + if (parentObjNum != null) 1 else 0)
                                    if (!outHierarchy.containsKey(objNum)) {
                                        outOrder.add(objNum)
                                        outHierarchy[objNum] = OcgHierarchyMeta(
                                            parentObjectNumber = parentObjNum,
                                            groupPath = effectivePath,
                                            depth = effectiveDepth
                                        )
                                    }
                                    lastOcgObj = objNum
                                } else if (visitedRefs.add(objNum)) {
                                    // Indirect sub-array reference inside /Order
                                    val resolved = resolveObjBody(objNum)
                                    val openIdx = resolved?.indexOf('[') ?: -1
                                    if (resolved != null && openIdx >= 0) {
                                        val indirectBody = extractBalancedBrackets(resolved, openIdx)
                                        if (indirectBody != null) {
                                            val nextParent = if (pendingLabelForNextArray == null && lastOcgObj != null) {
                                                lastOcgObj
                                            } else {
                                                parentObjNum
                                            }
                                            val nextPath = if (pendingLabelForNextArray != null) {
                                                activeGroupPath + pendingLabelForNextArray
                                            } else {
                                                activeGroupPath
                                            }
                                            pendingLabelForNextArray = null
                                            lastOcgObj = null
                                            parseOrderArrayTree(
                                                arrayBody = indirectBody,
                                                ocgSet = ocgSet,
                                                parentObjNum = nextParent,
                                                groupPath = nextPath,
                                                depth = depth + 1,
                                                visitedRefs = visitedRefs,
                                                resolveObjBody = resolveObjBody,
                                                outOrder = outOrder,
                                                outHierarchy = outHierarchy
                                            )
                                        }
                                    }
                                }
                                seenAnyEntry = true
                            }
                            continue
                        }
                    }
                    pos++
                }
            }
        }
    }

    private fun parseOptionalContentLayers(
        pdfBytes: ByteArray,
        pdfText: String
    ): Pair<List<AiLayer>, AiOcpPatchInfo?> {
        val tailStart = (pdfText.length - 16384).coerceAtLeast(0)
        val tail = pdfText.substring(tailStart)
        val trailer = parseTrailer(tail)

        val catalogObjNum = trailer.catalogObjNum
            ?: findCatalogObjNumInText(pdfText.substring(0, minOf(pdfText.length, 131_072)))
            ?: return Pair(emptyList(), null)

        val catalogObjBody = findObjectBodyInText(pdfBytes, pdfText, catalogObjNum)
            ?: return Pair(emptyList(), null)

        val interim = parseCatalogOcpInterim(
            catalogObjNum = catalogObjNum,
            catalogBody = catalogObjBody,
            trailer = trailer,
            resolveArrayFromFile = { refNum -> findObjectBodyInText(pdfBytes, pdfText, refNum) }
        ) ?: return Pair(emptyList(), null)

        val layers = interim.ocgObjNumbers.mapIndexed { index, objNum ->
            val body = findObjectBodyInText(pdfBytes, pdfText, objNum)
            val name = body?.let(::extractOcgName) ?: "Layer ${index + 1}"
            val initiallyVisible = if (interim.baseStateOff) {
                objNum in interim.onIds
            } else {
                objNum !in interim.offIds
            }
            val meta = interim.hierarchyByObjNum[objNum]
            AiLayer(
                objectNumber = objNum,
                name = name,
                initiallyVisible = initiallyVisible,
                parentObjectNumber = meta?.parentObjectNumber,
                groupPath = meta?.groupPath ?: emptyList(),
                depth = meta?.depth ?: 0
            )
        }

        return Pair(layers, interim.patchInfo)
    }

    private fun extractObjRefs(arrayBody: String): Set<Int> {
        return Regex("""(\d+)\s+0\s+R""").findAll(arrayBody)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .toSet()
    }

    private fun extractArrayForKeyWithResolver(
        dictContent: String,
        key: String,
        resolveObjBody: (Int) -> String?
    ): String? {
        val inlineMatch = Regex("""/$key\s*\[""").find(dictContent)
        if (inlineMatch != null) {
            return extractBalancedBrackets(dictContent, inlineMatch.range.last)
        }
        val refMatch = Regex("""/$key\s+(\d+)\s+0\s+R""").find(dictContent) ?: return null
        val refObjNum = refMatch.groupValues[1].toIntOrNull() ?: return null
        val body = resolveObjBody(refObjNum) ?: return null
        val openIdx = body.indexOf('[')
        if (openIdx < 0) return null
        return extractBalancedBrackets(body, openIdx)
    }

    private fun extractOcgName(objBody: String): String? {
        val nameMatch = Regex("""/Name\s*(\(|<)""").find(objBody) ?: return null
        val start = nameMatch.range.last
        return if (objBody[start] == '(') {
            val raw = extractPdfLiteral(objBody, start) ?: return null
            decodePdfString(raw)
        } else {
            val end = objBody.indexOf('>', start + 1)
            if (end < 0) return null
            decodePdfHexString(objBody.substring(start + 1, end))
        }
    }

    private fun findObjectBodyInText(pdfBytes: ByteArray, pdfText: String, objNum: Int): String? {
        val marker = "$objNum 0 obj".toByteArray(StandardCharsets.US_ASCII)
        var searchFrom = 0
        while (searchFrom < pdfBytes.size) {
            val idx = indexOfBytes(pdfBytes, marker, searchFrom)
            if (idx < 0) return null
            val validStart = idx == 0 || isPdfWhitespace(pdfBytes[idx - 1])
            val after = idx + marker.size
            val validEnd = after < pdfBytes.size && isPdfDelimiterOrWhitespace(pdfBytes[after])
            if (validStart && validEnd) {
                val endObjIdx = indexOfBytes(pdfBytes, END_OBJ, after)
                val end = if (endObjIdx > after) endObjIdx else minOf(pdfBytes.size, after + 8192)
                return pdfText.substring(after, end)
            }
            searchFrom = idx + 1
        }
        return null
    }

    private fun findObjectBodyInFile(file: File, objNum: Int): String? {
        val len = file.length()
        val step = STREAM_WINDOW_BYTES - STREAM_OVERLAP_BYTES
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(STREAM_WINDOW_BYTES)
            var offset = 0L
            while (offset < len) {
                raf.seek(offset)
                val readLen = readFullyUpTo(raf, buf, STREAM_WINDOW_BYTES)
                if (readLen <= 0) break
                val afterInChunk = findObjectMarkerOffset(buf, readLen, readLen, objNum)
                if (afterInChunk >= 0) {
                    return readObjectUntilEndObj(file, offset + afterInChunk)
                }
                if (offset + readLen >= len) break
                offset += step
            }
        }
        return null
    }

    private fun findObjectMarkerOffset(
        buf: ByteArray,
        bufLen: Int,
        maxStartOffset: Int,
        objNum: Int
    ): Int {
        val marker = "$objNum 0 obj".toByteArray(StandardCharsets.US_ASCII)
        val maxIdx = minOf(maxStartOffset - 1, bufLen - marker.size)
        for (i in 0..maxIdx) {
            var matched = true
            for (j in marker.indices) {
                if (buf[i + j] != marker[j]) {
                    matched = false
                    break
                }
            }
            if (!matched) continue
            val validStart = i == 0 || isPdfWhitespace(buf[i - 1])
            val after = i + marker.size
            val validEnd = after < bufLen && isPdfDelimiterOrWhitespace(buf[after])
            if (validStart && validEnd) {
                return after
            }
        }
        return -1
    }

    private fun readObjectUntilEndObj(file: File, startOffset: Long): String? {
        val maxRead = minOf(32_768L, (file.length() - startOffset).coerceAtLeast(0L)).toInt()
        if (maxRead <= 0) return null
        val slice = readFileSlice(file, startOffset, maxRead)
        val endIdx = indexOfBytes(slice, END_OBJ, 0)
        val count = if (endIdx >= 0) endIdx else slice.size
        return String(slice, 0, count, StandardCharsets.ISO_8859_1)
    }

    private fun findPatternInFile(file: File, pattern: ByteArray, fromOffset: Long): Long {
        val len = file.length()
        val step = STREAM_WINDOW_BYTES - pattern.size
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(STREAM_WINDOW_BYTES)
            var offset = fromOffset
            while (offset < len) {
                raf.seek(offset)
                val readLen = readFullyUpTo(raf, buf, STREAM_WINDOW_BYTES)
                if (readLen < pattern.size) break
                val idx = indexOfBytesInSlice(buf, readLen, pattern, 0)
                if (idx >= 0) return offset + idx
                if (offset + readLen >= len) break
                offset += step
            }
        }
        return -1L
    }

    private fun findLastEofInFile(file: File, minOffset: Long): Long {
        val len = file.length()
        val tailStart = maxOf(minOffset, len - 16_384L)
        val tailLen = (len - tailStart).toInt()
        if (tailLen <= 0) return -1L
        val tail = readFileSlice(file, tailStart, tailLen)
        val idx = lastIndexOfBytes(tail, PDF_EOF)
        return if (idx >= 0) tailStart + idx else -1L
    }

    private fun computePdfEndAfterEof(file: File, afterEofOffset: Long, totalLen: Long): Long {
        val avail = minOf(16L, (totalLen - afterEofOffset).coerceAtLeast(0L)).toInt()
        if (avail <= 0) return totalLen
        val tail = readFileSlice(file, afterEofOffset, avail)
        var extra = 0
        while (extra < tail.size && (tail[extra] == '\r'.code.toByte() || tail[extra] == '\n'.code.toByte())) {
            extra++
        }
        return afterEofOffset + extra
    }

    private fun copyFileRange(src: File, dst: File, startOffset: Long, endOffset: Long) {
        RandomAccessFile(src, "r").use { raf ->
            raf.seek(startOffset)
            FileOutputStream(dst).use { out ->
                val buf = ByteArray(65_536)
                var remaining = endOffset - startOffset
                while (remaining > 0) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val read = raf.read(buf, 0, toRead)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    remaining -= read
                }
            }
        }
    }

    private fun readFileSlice(file: File, offset: Long, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        RandomAccessFile(file, "r").use { raf ->
            raf.seek(offset)
            val buf = ByteArray(length)
            val read = readFullyUpTo(raf, buf, length)
            return if (read == length) buf else buf.copyOf(read.coerceAtLeast(0))
        }
    }

    private fun readFullyUpTo(raf: RandomAccessFile, buf: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val r = raf.read(buf, total, length - total)
            if (r < 0) break
            total += r
        }
        return total
    }

    private fun isPdfWhitespace(b: Byte): Boolean {
        return b == ' '.code.toByte() || b == '\n'.code.toByte() || b == '\r'.code.toByte() || b == '\t'.code.toByte()
    }

    private fun isPdfDelimiterOrWhitespace(b: Byte): Boolean {
        return isPdfWhitespace(b) || b == '<'.code.toByte() || b == '['.code.toByte() || b == '/'.code.toByte()
    }

    /**
     * Extracts content inside a balanced `<< ... >>` starting at [openIndex] (`<<`).
     * Returns `(innerContent, indexAfterClosingDoubleAngle)`.
     */
    internal fun extractBalancedDict(text: String, openIndex: Int): Pair<String, Int>? {
        if (openIndex < 0 || openIndex + 1 >= text.length || text[openIndex] != '<' || text[openIndex + 1] != '<') {
            return null
        }
        var depth = 0
        var i = openIndex
        while (i < text.length) {
            val ch = text[i]
            if (ch == '(') {
                i = skipPdfLiteral(text, i)
                continue
            }
            if (ch == '<' && i + 1 < text.length && text[i + 1] == '<') {
                depth++
                i += 2
                continue
            }
            if (ch == '>' && i + 1 < text.length && text[i + 1] == '>') {
                depth--
                if (depth == 0) {
                    return Pair(text.substring(openIndex + 2, i), i + 2)
                }
                i += 2
                continue
            }
            i++
        }
        return null
    }

    private fun extractBalancedBrackets(text: String, openIndex: Int): String? {
        if (openIndex < 0 || openIndex >= text.length || text[openIndex] != '[') return null
        var depth = 0
        var i = openIndex
        while (i < text.length) {
            val ch = text[i]
            if (ch == '(') {
                i = skipPdfLiteral(text, i)
                continue
            }
            if (ch == '[') depth++
            else if (ch == ']') {
                depth--
                if (depth == 0) {
                    return text.substring(openIndex + 1, i)
                }
            }
            i++
        }
        return null
    }

    private fun skipPdfLiteral(text: String, openParenIndex: Int): Int {
        var depth = 0
        var i = openParenIndex
        while (i < text.length) {
            val ch = text[i]
            if (ch == '\\') {
                i += 2
                continue
            }
            if (ch == '(') depth++
            else if (ch == ')') {
                depth--
                if (depth == 0) return i + 1
            }
            i++
        }
        return text.length
    }

    private fun extractPdfLiteral(text: String, openParenIndex: Int): String? {
        if (openParenIndex < 0 || openParenIndex >= text.length || text[openParenIndex] != '(') return null
        val end = skipPdfLiteral(text, openParenIndex)
        if (end <= openParenIndex + 1 || text[end - 1] != ')') return null
        return text.substring(openParenIndex, end)
    }

    private fun extractPdfInfoField(pdfText: String, key: String): String? {
        val m = Regex("""/$key\s*(\(|<)""").find(pdfText) ?: return null
        val start = m.range.last
        val decoded = if (pdfText[start] == '(') {
            extractPdfLiteral(pdfText, start)?.let(::decodePdfString)
        } else {
            val end = pdfText.indexOf('>', start + 1)
            if (end > start) decodePdfHexString(pdfText.substring(start + 1, end)) else null
        }
        return decoded?.trim()?.ifEmpty { null }
    }

    /**
     * Decodes a PDF literal string `(...)` (with `\(` `\)` `\\` escapes, octal `\ddd`, and Latin-1 bytes)
     * or hex string `<...>`.
     */
    internal fun decodePdfString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<") && trimmed.endsWith(">")) {
            return decodePdfHexString(trimmed.substring(1, trimmed.length - 1))
        }
        val inner = if (trimmed.startsWith("(") && trimmed.endsWith(")") && trimmed.length >= 2) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }

        val sb = StringBuilder(inner.length)
        var i = 0
        while (i < inner.length) {
            val ch = inner[i]
            if (ch != '\\') {
                sb.append(ch)
                i++
                continue
            }
            if (i + 1 >= inner.length) break
            val next = inner[i + 1]
            when (next) {
                'n' -> { sb.append('\n'); i += 2 }
                'r' -> { sb.append('\r'); i += 2 }
                't' -> { sb.append('\t'); i += 2 }
                'b' -> { sb.append('\b'); i += 2 }
                'f' -> { sb.append('\u000C'); i += 2 }
                '(', ')', '\\' -> { sb.append(next); i += 2 }
                '\r' -> {
                    i += if (i + 2 < inner.length && inner[i + 2] == '\n') 3 else 2
                }
                '\n' -> { i += 2 }
                in '0'..'7' -> {
                    var oct = 0
                    var digits = 0
                    while (digits < 3 && i + 1 + digits < inner.length) {
                        val d = inner[i + 1 + digits]
                        if (d !in '0'..'7') break
                        oct = (oct shl 3) or (d - '0')
                        digits++
                    }
                    sb.append(oct.toChar())
                    i += 1 + digits
                }
                else -> { sb.append(next); i += 2 }
            }
        }
        return sb.toString()
    }

    private fun decodePdfHexString(hexRaw: String): String {
        val clean = hexRaw.replace(Regex("""\s+"""), "")
        if (clean.isEmpty()) return ""
        val padded = if (clean.length % 2 != 0) "${clean}0" else clean
        val bytes = ByteArray(padded.length / 2) { idx ->
            padded.substring(idx * 2, idx * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        } else {
            String(bytes, StandardCharsets.ISO_8859_1)
        }
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        return indexOfBytesInSlice(haystack, haystack.size, needle, fromIndex)
    }

    private fun indexOfBytesInSlice(
        haystack: ByteArray,
        haystackLen: Int,
        needle: ByteArray,
        fromIndex: Int
    ): Int {
        if (needle.isEmpty()) return fromIndex
        val max = haystackLen - needle.size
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

    private fun lastIndexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty()) return haystack.size
        val max = haystack.size - needle.size
        for (i in max downTo 0) {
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
