package com.designviewer.app.parser

import com.designviewer.app.model.PsdColorMode
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdHeader
import com.designviewer.app.model.PsdLayer
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * Pure-Kotlin Adobe Photoshop (.psd) binary parser supporting header, color mode data,
 * layer records, raw & PackBits-compressed channels, and merged composite image data.
 */
object PsdParser {

    private data class ChannelSpec(val channelId: Int, val dataLength: Int)

    private data class ParsedLayerRecord(
        val top: Int,
        val left: Int,
        val bottom: Int,
        val right: Int,
        val channels: List<ChannelSpec>,
        val blendMode: String,
        val opacity: Int,
        val initiallyVisible: Boolean,
        val name: String,
        val sectionDividerType: Int = 0 // 0=normal, 1=open folder, 2=closed folder, 3=bounding divider
    )

    fun parse(file: File): PsdDocument = parse(file.readBytes())

    fun parse(stream: InputStream): PsdDocument = parse(stream.readBytes())

    fun parse(bytes: ByteArray): PsdDocument {
        val reader = ByteReader(bytes)

        // Section 1: File Header (26 bytes)
        require(reader.remaining >= 26) { "File too small to be a valid PSD (${bytes.size} bytes)" }
        val signature = reader.readAscii(4)
        require(signature == "8BPS") { "Invalid PSD signature: '$signature' (expected '8BPS')" }

        val version = reader.readUInt16()
        require(version == 1) { "Unsupported PSD version: $version (only PSD v1 is supported)" }

        reader.skip(6) // Reserved 6 bytes
        val channels = reader.readUInt16()
        val height = reader.readInt32()
        val width = reader.readInt32()
        val depth = reader.readUInt16()
        val colorModeCode = reader.readUInt16()
        val colorMode = PsdColorMode.fromCode(colorModeCode)

        val totalPixels = width.toLong() * height.toLong()
        require(width > 0 && height > 0 && totalPixels <= 64_000_000L) {
            "Invalid or oversized PSD dimensions: ${width}x$height"
        }

        val header = PsdHeader(
            width = width,
            height = height,
            channels = channels,
            depth = depth,
            colorMode = colorMode
        )

        // Section 2: Color Mode Data
        val colorModeDataLen = reader.readUInt32().toInt()
        val indexedPalette: ByteArray? = if (colorModeDataLen > 0 && reader.remaining >= colorModeDataLen) {
            val rawColorData = reader.readBytes(colorModeDataLen)
            if (colorMode == PsdColorMode.INDEXED && rawColorData.size >= 768) rawColorData else null
        } else {
            if (colorModeDataLen > 0) reader.skip(colorModeDataLen.coerceAtMost(reader.remaining))
            null
        }

        // Section 3: Image Resources
        val imageResourcesLen = reader.readUInt32().toInt()
        if (imageResourcesLen > 0) {
            reader.skip(imageResourcesLen.coerceAtMost(reader.remaining))
        }

        // Section 4: Layer and Mask Information
        val layers = mutableListOf<PsdLayer>()
        if (reader.remaining >= 4) {
            val layerAndMaskLen = reader.readUInt32().toInt()
            val layerAndMaskEnd = (reader.position + layerAndMaskLen).coerceAtMost(reader.size)

            if (layerAndMaskLen > 4 && reader.remaining >= 4) {
                val layerInfoLen = reader.readUInt32().toInt()
                val layerInfoEnd = (reader.position + layerInfoLen).coerceAtMost(layerAndMaskEnd)

                if (layerInfoLen > 2 && reader.position + 2 <= layerInfoEnd) {
                    val rawLayerCount = reader.readInt16()
                    val layerCount = abs(rawLayerCount)
                    val records = ArrayList<ParsedLayerRecord>(layerCount)

                    for (i in 0 until layerCount) {
                        if (reader.position + 18 > layerInfoEnd) break
                        records.add(readLayerRecord(reader, layerInfoEnd, i))
                    }

                    // Reconstruct folder hierarchy from Photoshop top-to-bottom order (reverse of PSD binary order)
                    val groupPathByRecordIdx = Array<List<String>>(records.size) { emptyList() }
                    val ancestorVisibleByRecordIdx = BooleanArray(records.size) { true }
                    val folderStack = ArrayDeque<Pair<String, Boolean>>()
                    for (idx in records.indices.reversed()) {
                        val rec = records[idx]
                        when (rec.sectionDividerType) {
                            1, 2 -> {
                                // Open/closed folder header (appears at top of its children in Photoshop)
                                folderStack.addLast(rec.name to rec.initiallyVisible)
                            }
                            3 -> {
                                // Bounding section divider (</Layer group>) closes the active folder
                                if (folderStack.isNotEmpty()) folderStack.removeLast()
                            }
                            else -> {
                                groupPathByRecordIdx[idx] = folderStack.map { it.first }
                                ancestorVisibleByRecordIdx[idx] = folderStack.all { it.second }
                            }
                        }
                    }

                    var nextLayerId = 0
                    for ((index, record) in records.withIndex()) {
                        val layerWidth = (record.right - record.left).coerceAtLeast(0)
                        val layerHeight = (record.bottom - record.top).coerceAtLeast(0)
                        val decodedChannels = HashMap<Int, ByteArray>(record.channels.size)

                        for (spec in record.channels) {
                            val chanStart = reader.position
                            val chanEnd = (chanStart + spec.dataLength).coerceAtMost(layerAndMaskEnd)
                            if (spec.dataLength >= 2 && layerWidth > 0 && layerHeight > 0 && chanStart + 2 <= chanEnd) {
                                val compression = reader.readUInt16()
                                val decoded = decodeChannelPlane(
                                    reader = reader,
                                    compression = compression,
                                    width = layerWidth,
                                    height = layerHeight,
                                    depth = depth,
                                    dataEnd = chanEnd
                                )
                                if (decoded != null) {
                                    decodedChannels[spec.channelId] = decoded
                                }
                            }
                            reader.seek(chanEnd)
                        }

                        // Skip Photoshop internal folder/group divider markers after advancing past their channels
                        if (record.sectionDividerType in 1..3) continue

                        val layerImage = if (layerWidth > 0 && layerHeight > 0 && decodedChannels.isNotEmpty()) {
                            assembleLayerImage(
                                width = layerWidth,
                                height = layerHeight,
                                colorMode = colorMode,
                                channels = decodedChannels,
                                palette = indexedPalette
                            )
                        } else {
                            null
                        }

                        layers.add(
                            PsdLayer(
                                id = nextLayerId++,
                                name = record.name,
                                top = record.top,
                                left = record.left,
                                bottom = record.bottom,
                                right = record.right,
                                opacity = record.opacity,
                                blendMode = record.blendMode,
                                initiallyVisible = record.initiallyVisible && ancestorVisibleByRecordIdx[index],
                                image = layerImage,
                                groupPath = groupPathByRecordIdx[index],
                                isGroupDivider = false
                            )
                        )
                    }
                }
            }
            reader.seek(layerAndMaskEnd)
        }

        // Section 5: Merged Composite Image Data
        val compositeImage = if (reader.remaining >= 2) {
            parseCompositeImage(reader, header, indexedPalette)
        } else {
            null
        }

        return PsdDocument(
            header = header,
            layers = layers,
            compositeImage = compositeImage
        )
    }

    private fun readLayerRecord(reader: ByteReader, limit: Int, fallbackIndex: Int): ParsedLayerRecord {
        val top = reader.readInt32()
        val left = reader.readInt32()
        val bottom = reader.readInt32()
        val right = reader.readInt32()
        val channelCount = reader.readUInt16()

        val channels = ArrayList<ChannelSpec>(channelCount)
        for (c in 0 until channelCount) {
            if (reader.position + 6 > limit) break
            val channelId = reader.readInt16()
            val channelDataLen = reader.readUInt32().toInt()
            channels.add(ChannelSpec(channelId, channelDataLen))
        }

        val blendSig = if (reader.position + 4 <= limit) reader.readAscii(4) else "8BIM"
        val blendKey = if (blendSig == "8BIM" && reader.position + 4 <= limit) {
            reader.readAscii(4).trim()
        } else {
            "norm"
        }

        val opacity = if (reader.position < limit) reader.readUInt8() else 255
        if (reader.position < limit) reader.skip(1) // clipping
        val flags = if (reader.position < limit) reader.readUInt8() else 0
        if (reader.position < limit) reader.skip(1) // filler

        val extraLen = if (reader.position + 4 <= limit) reader.readUInt32().toInt() else 0
        val extraEnd = (reader.position + extraLen).coerceAtMost(limit)

        var layerName = "Layer ${fallbackIndex + 1}"
        var sectionDividerType = 0

        // Mask data
        if (reader.position + 4 <= extraEnd) {
            val maskLen = reader.readUInt32().toInt()
            val skipMask = maskLen.coerceAtMost(extraEnd - reader.position)
            if (skipMask > 0) reader.skip(skipMask)
        }

        // Blending ranges
        if (reader.position + 4 <= extraEnd) {
            val rangesLen = reader.readUInt32().toInt()
            val skipRanges = rangesLen.coerceAtMost(extraEnd - reader.position)
            if (skipRanges > 0) reader.skip(skipRanges)
        }

        // Layer name (Pascal string padded to multiple of 4 bytes)
        if (reader.position < extraEnd) {
            val parsedName = reader.readPascalString(padToMultiple = 4).trimEnd('\u0000')
            if (parsedName.isNotEmpty()) {
                layerName = parsedName
            }
        }

        // Additional Layer Information blocks (look for 'luni' Unicode name & 'lsct'/'lsdk' folder dividers)
        while (reader.position + 12 <= extraEnd) {
            val sig = reader.readAscii(4)
            if (sig != "8BIM" && sig != "8B64") break
            val key = reader.readAscii(4)
            val blockLen = reader.readUInt32().toInt()
            val paddedBlockLen = if (blockLen % 2 != 0) blockLen + 1 else blockLen
            val blockEnd = (reader.position + paddedBlockLen).coerceAtMost(extraEnd)
            when (key) {
                "luni" -> if (reader.position + 4 <= blockEnd) {
                    val charCount = reader.readInt32()
                    if (charCount > 0 && reader.position + charCount * 2 <= blockEnd) {
                        val utf16Bytes = reader.readBytes(charCount * 2)
                        val unicodeName = String(utf16Bytes, StandardCharsets.UTF_16BE).trimEnd('\u0000')
                        if (unicodeName.isNotEmpty()) {
                            layerName = unicodeName
                        }
                    }
                }
                "lsct", "lsdk" -> if (reader.position + 4 <= blockEnd) {
                    sectionDividerType = reader.readInt32()
                }
            }
            reader.seek(blockEnd)
        }

        reader.seek(extraEnd)

        val initiallyVisible = (flags and 0x02) == 0
        return ParsedLayerRecord(
            top = top,
            left = left,
            bottom = bottom,
            right = right,
            channels = channels,
            blendMode = blendKey.ifEmpty { "norm" },
            opacity = opacity,
            initiallyVisible = initiallyVisible,
            name = layerName,
            sectionDividerType = sectionDividerType
        )
    }

    private fun parseCompositeImage(
        reader: ByteReader,
        header: PsdHeader,
        indexedPalette: ByteArray?
    ): RawImage? {
        if (reader.remaining < 2) return null
        val compression = reader.readUInt16()
        val width = header.width
        val height = header.height
        val channelCount = header.channels.coerceAtLeast(1)
        val bytesPerSample = if (header.depth == 16) 2 else 1
        val rowBytes = width * bytesPerSample
        val planes = arrayOfNulls<ByteArray>(channelCount)

        when (compression) {
            0 -> {
                // Raw uncompressed planar data
                for (c in 0 until channelCount) {
                    val needed = width * height * bytesPerSample
                    if (reader.remaining < needed) return null
                    val raw = reader.readBytes(needed)
                    planes[c] = downsampleTo8Bit(raw, width * height, bytesPerSample)
                }
            }
            1 -> {
                // PackBits RLE: row byte counts for all channels * height first
                val totalRows = channelCount * height
                if (reader.remaining < totalRows * 2) return null
                val rowLengths = IntArray(totalRows) { reader.readUInt16() }
                for (c in 0 until channelCount) {
                    val channelOut = ByteArray(width * height)
                    for (y in 0 until height) {
                        val compressedLen = rowLengths[c * height + y]
                        val compressed = if (compressedLen > 0 && reader.remaining >= compressedLen) {
                            reader.readBytes(compressedLen)
                        } else {
                            ByteArray(0)
                        }
                        val decodedRow = decodePackBits(compressed, rowBytes)
                        if (bytesPerSample == 1) {
                            decodedRow.copyInto(channelOut, destinationOffset = y * width, startIndex = 0, endIndex = width)
                        } else {
                            for (x in 0 until width) {
                                channelOut[y * width + x] = decodedRow[x * 2]
                            }
                        }
                    }
                    planes[c] = channelOut
                }
            }
            2, 3 -> {
                // ZIP (Deflate) across all channels * height
                val expectedTotalBytes = channelCount * width * height * bytesPerSample
                val compressed = reader.readBytes(reader.remaining)
                val inflated = inflateZip(compressed, expectedTotalBytes) ?: return null
                val planeSize = width * height * bytesPerSample
                for (c in 0 until channelCount) {
                    val start = c * planeSize
                    val end = (start + planeSize).coerceAtMost(inflated.size)
                    if (end <= start) return null
                    val rawPlane = inflated.copyOfRange(start, end)
                    if (compression == 3) {
                        undoHorizontalPrediction(rawPlane, width, height, bytesPerSample)
                    }
                    planes[c] = downsampleTo8Bit(rawPlane, width * height, bytesPerSample)
                }
            }
            else -> return null
        }

        val channelMap = HashMap<Int, ByteArray>(channelCount)
        when (header.colorMode) {
            PsdColorMode.GRAYSCALE, PsdColorMode.BITMAP, PsdColorMode.INDEXED -> {
                channelMap[0] = planes[0] ?: return null
                if (channelCount > 1) planes[1]?.let { channelMap[-1] = it }
            }
            PsdColorMode.CMYK -> {
                for (i in 0 until minOf(4, channelCount)) {
                    channelMap[i] = planes[i] ?: return null
                }
                if (channelCount > 4) planes[4]?.let { channelMap[-1] = it }
            }
            else -> {
                for (i in 0 until minOf(3, channelCount)) {
                    channelMap[i] = planes[i] ?: return null
                }
                if (channelCount > 3) planes[3]?.let { channelMap[-1] = it }
            }
        }
        return assembleLayerImage(width, height, header.colorMode, channelMap, indexedPalette)
    }

    private fun decodeChannelPlane(
        reader: ByteReader,
        compression: Int,
        width: Int,
        height: Int,
        depth: Int,
        dataEnd: Int
    ): ByteArray? {
        val bytesPerSample = if (depth == 16) 2 else 1
        val pixelCount = width * height
        val rowBytes = width * bytesPerSample

        return when (compression) {
            0 -> {
                val needed = pixelCount * bytesPerSample
                val avail = (dataEnd - reader.position).coerceAtLeast(0)
                if (avail < needed) return null
                val raw = reader.readBytes(needed)
                downsampleTo8Bit(raw, pixelCount, bytesPerSample)
            }
            1 -> {
                if (reader.position + height * 2 > dataEnd) return null
                val rowCounts = IntArray(height) { reader.readUInt16() }
                val out = ByteArray(pixelCount)
                for (y in 0 until height) {
                    val len = rowCounts[y]
                    val avail = (dataEnd - reader.position).coerceAtLeast(0)
                    val compressed = if (len > 0 && avail >= len) {
                        reader.readBytes(len)
                    } else {
                        ByteArray(0)
                    }
                    val row = decodePackBits(compressed, rowBytes)
                    if (bytesPerSample == 1) {
                        row.copyInto(out, destinationOffset = y * width, startIndex = 0, endIndex = width)
                    } else {
                        for (x in 0 until width) {
                            out[y * width + x] = row[x * 2]
                        }
                    }
                }
                out
            }
            2, 3 -> {
                val avail = (dataEnd - reader.position).coerceAtLeast(0)
                if (avail <= 0) return null
                val compressed = reader.readBytes(avail)
                val expectedBytes = pixelCount * bytesPerSample
                val inflated = inflateZip(compressed, expectedBytes) ?: return null
                if (compression == 3) {
                    undoHorizontalPrediction(inflated, width, height, bytesPerSample)
                }
                downsampleTo8Bit(inflated, pixelCount, bytesPerSample)
            }
            else -> null
        }
    }

    internal fun inflateZip(compressed: ByteArray, expectedLength: Int): ByteArray? {
        if (compressed.isEmpty() || expectedLength <= 0) return null
        val out = ByteArray(expectedLength)
        val inflater = Inflater()
        return try {
            inflater.setInput(compressed)
            var total = 0
            while (total < expectedLength && !inflater.finished()) {
                val n = inflater.inflate(out, total, expectedLength - total)
                if (n <= 0) break
                total += n
            }
            if (total > 0) out else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    internal fun undoHorizontalPrediction(
        data: ByteArray,
        width: Int,
        height: Int,
        bytesPerSample: Int
    ) {
        if (bytesPerSample == 1) {
            for (y in 0 until height) {
                val rowStart = y * width
                var acc = 0
                for (x in 0 until width) {
                    val idx = rowStart + x
                    if (idx >= data.size) break
                    acc = (acc + (data[idx].toInt() and 0xFF)) and 0xFF
                    data[idx] = acc.toByte()
                }
            }
        } else {
            // 16-bit big-endian horizontal prediction
            val rowBytes = width * 2
            for (y in 0 until height) {
                val rowStart = y * rowBytes
                var acc = 0
                for (x in 0 until width) {
                    val idx = rowStart + x * 2
                    if (idx + 1 >= data.size) break
                    val delta = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
                    acc = (acc + delta) and 0xFFFF
                    data[idx] = (acc ushr 8).toByte()
                    data[idx + 1] = (acc and 0xFF).toByte()
                }
            }
        }
    }

    private fun downsampleTo8Bit(raw: ByteArray, pixelCount: Int, bytesPerSample: Int): ByteArray {
        if (bytesPerSample == 1) return raw
        val out = ByteArray(pixelCount)
        for (i in 0 until pixelCount) {
            out[i] = raw[i * bytesPerSample]
        }
        return out
    }

    internal fun decodePackBits(src: ByteArray, expectedLength: Int): ByteArray {
        val out = ByteArray(expectedLength)
        var srcIdx = 0
        var dstIdx = 0

        while (srcIdx < src.size && dstIdx < expectedLength) {
            val header = src[srcIdx++].toInt() // signed -128..127
            when {
                header in 0..127 -> {
                    val count = header + 1
                    val toCopy = minOf(count, src.size - srcIdx, expectedLength - dstIdx)
                    for (k in 0 until toCopy) {
                        out[dstIdx++] = src[srcIdx++]
                    }
                }
                header in -127..-1 -> {
                    if (srcIdx >= src.size) break
                    val value = src[srcIdx++]
                    val count = 1 - header
                    val toFill = minOf(count, expectedLength - dstIdx)
                    for (k in 0 until toFill) {
                        out[dstIdx++] = value
                    }
                }
                else -> {
                    // -128 is a no-op in PackBits
                }
            }
        }
        return out
    }

    private fun assembleLayerImage(
        width: Int,
        height: Int,
        colorMode: PsdColorMode,
        channels: Map<Int, ByteArray>,
        palette: ByteArray?
    ): RawImage {
        val count = width * height
        val pixels = IntArray(count)
        val alphaPlane = channels[-1]

        when (colorMode) {
            PsdColorMode.GRAYSCALE, PsdColorMode.BITMAP -> {
                val grayPlane = channels[0]
                for (i in 0 until count) {
                    val g = grayPlane?.get(i)?.toInt()?.and(0xFF) ?: 0
                    val a = alphaPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = (a shl 24) or (g shl 16) or (g shl 8) or g
                }
            }
            PsdColorMode.INDEXED -> {
                val idxPlane = channels[0]
                for (i in 0 until count) {
                    val idx = idxPlane?.get(i)?.toInt()?.and(0xFF) ?: 0
                    val r = palette?.getOrNull(idx)?.toInt()?.and(0xFF) ?: idx
                    val g = palette?.getOrNull(256 + idx)?.toInt()?.and(0xFF) ?: idx
                    val b = palette?.getOrNull(512 + idx)?.toInt()?.and(0xFF) ?: idx
                    val a = alphaPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            PsdColorMode.CMYK -> {
                val cPlane = channels[0]
                val mPlane = channels[1]
                val yPlane = channels[2]
                val kPlane = channels[3]
                for (i in 0 until count) {
                    val c = (cPlane?.get(i)?.toInt()?.and(0xFF) ?: 255) / 255f
                    val m = (mPlane?.get(i)?.toInt()?.and(0xFF) ?: 255) / 255f
                    val y = (yPlane?.get(i)?.toInt()?.and(0xFF) ?: 255) / 255f
                    val k = (kPlane?.get(i)?.toInt()?.and(0xFF) ?: 255) / 255f
                    // In Adobe PSD CMYK, 255 = 0% ink, 0 = 100% ink
                    val r = (c * k * 255f).toInt().coerceIn(0, 255)
                    val g = (m * k * 255f).toInt().coerceIn(0, 255)
                    val b = (y * k * 255f).toInt().coerceIn(0, 255)
                    val a = alphaPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            else -> {
                val rPlane = channels[0]
                val gPlane = channels[1]
                val bPlane = channels[2]
                for (i in 0 until count) {
                    val r = rPlane?.get(i)?.toInt()?.and(0xFF) ?: 0
                    val g = gPlane?.get(i)?.toInt()?.and(0xFF) ?: r
                    val b = bPlane?.get(i)?.toInt()?.and(0xFF) ?: r
                    val a = alphaPlane?.get(i)?.toInt()?.and(0xFF) ?: 255
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        return RawImage(width, height, pixels)
    }
}
