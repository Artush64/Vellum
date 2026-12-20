package com.designviewer.app.parser

import com.designviewer.app.model.TiffDocument
import java.io.File
import java.io.InputStream

/**
 * Pure-Kotlin baseline TIFF parser (supports little-endian II and big-endian MM,
 * uncompressed and PackBits RGB/Grayscale/RGBA strips, while keeping rawBytes for
 * Android BitmapFactory fallback on JPEG/LZW/Deflate TIFFs).
 */
object TiffParser {

    fun parse(file: File): TiffDocument = parse(file.readBytes())

    fun parse(stream: InputStream): TiffDocument = parse(stream.readBytes())

    fun parse(bytes: ByteArray): TiffDocument {
        require(bytes.size >= 8) { "File too small to be a valid TIFF" }
        val littleEndian = when {
            bytes[0] == 0x49.toByte() && bytes[1] == 0x49.toByte() -> true
            bytes[0] == 0x4D.toByte() && bytes[1] == 0x4D.toByte() -> false
            else -> throw IllegalArgumentException("Invalid TIFF byte-order header")
        }

        fun u16(off: Int): Int {
            if (off + 2 > bytes.size) return 0
            val b0 = bytes[off].toInt() and 0xFF
            val b1 = bytes[off + 1].toInt() and 0xFF
            return if (littleEndian) (b1 shl 8) or b0 else (b0 shl 8) or b1
        }

        fun u32(off: Int): Int {
            if (off + 4 > bytes.size) return 0
            val b0 = bytes[off].toInt() and 0xFF
            val b1 = bytes[off + 1].toInt() and 0xFF
            val b2 = bytes[off + 2].toInt() and 0xFF
            val b3 = bytes[off + 3].toInt() and 0xFF
            return if (littleEndian) {
                (b3 shl 24) or (b2 shl 16) or (b1 shl 8) or b0
            } else {
                (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
            }
        }

        fun readTagValues(entryOff: Int): IntArray {
            val type = u16(entryOff + 2)
            val count = u32(entryOff + 4).coerceIn(0, 100_000)
            val elemSize = when (type) {
                1, 2, 6, 7 -> 1
                3, 8 -> 2
                4, 9 -> 4
                else -> 1
            }
            val totalBytes = count * elemSize
            val dataOff = if (totalBytes <= 4) entryOff + 8 else u32(entryOff + 8)
            if (dataOff < 0 || dataOff + totalBytes > bytes.size) return IntArray(0)
            return IntArray(count) { i ->
                when (elemSize) {
                    1 -> bytes[dataOff + i].toInt() and 0xFF
                    2 -> u16(dataOff + i * 2)
                    else -> u32(dataOff + i * 4)
                }
            }
        }

        val magic = u16(2)
        require(magic == 42) { "Invalid TIFF magic number: $magic" }

        val ifdOffset = u32(4)
        require(ifdOffset in 8 until bytes.size - 2) { "Invalid TIFF IFD offset: $ifdOffset" }

        val entryCount = u16(ifdOffset)
        var width = 0
        var height = 0
        var bitsPerSample = 8
        var compression = 1
        var photometric = 2
        var samplesPerPixel = 3
        var rowsPerStrip = Int.MAX_VALUE
        var stripOffsets = IntArray(0)
        var stripByteCounts = IntArray(0)

        for (i in 0 until entryCount) {
            val entryOff = ifdOffset + 2 + i * 12
            if (entryOff + 12 > bytes.size) break
            val tag = u16(entryOff)
            val vals = readTagValues(entryOff)
            if (vals.isEmpty()) continue
            when (tag) {
                256 -> width = vals[0]
                257 -> height = vals[0]
                258 -> bitsPerSample = vals[0]
                259 -> compression = vals[0]
                262 -> photometric = vals[0]
                273 -> stripOffsets = vals
                277 -> samplesPerPixel = vals[0]
                278 -> rowsPerStrip = vals[0].coerceAtLeast(1)
                279 -> stripByteCounts = vals
            }
        }

        val decodedImage = if (width > 0 && height > 0 && bitsPerSample == 8 && (compression == 1 || compression == 32773) && stripOffsets.isNotEmpty()) {
            decodeStrips(
                bytes = bytes,
                width = width,
                height = height,
                samplesPerPixel = samplesPerPixel,
                photometric = photometric,
                compression = compression,
                rowsPerStrip = rowsPerStrip,
                stripOffsets = stripOffsets,
                stripByteCounts = stripByteCounts
            )
        } else {
            null
        }

        return TiffDocument(
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            bitsPerSample = bitsPerSample,
            samplesPerPixel = samplesPerPixel,
            compression = compression,
            image = decodedImage,
            rawBytes = if (decodedImage != null) ByteArray(0) else bytes
        )
    }

    private fun decodeStrips(
        bytes: ByteArray,
        width: Int,
        height: Int,
        samplesPerPixel: Int,
        photometric: Int,
        compression: Int,
        rowsPerStrip: Int,
        stripOffsets: IntArray,
        stripByteCounts: IntArray
    ): RawImage? {
        val pixels = IntArray(width * height)
        val rowStride = width * samplesPerPixel
        var currentRow = 0

        for (s in stripOffsets.indices) {
            if (currentRow >= height) break
            val off = stripOffsets[s]
            if (off < 0 || off >= bytes.size) return null
            val rowsInThisStrip = minOf(rowsPerStrip, height - currentRow)
            val expectedStripBytes = rowsInThisStrip * rowStride
            val avail = bytes.size - off
            val byteCount = if (s < stripByteCounts.size && stripByteCounts[s] > 0) {
                minOf(stripByteCounts[s], avail)
            } else {
                minOf(expectedStripBytes, avail)
            }
            val rawStrip = if (compression == 32773) {
                PsdParser.decodePackBits(bytes.copyOfRange(off, off + byteCount), expectedStripBytes)
            } else {
                bytes.copyOfRange(off, off + byteCount)
            }

            for (r in 0 until rowsInThisStrip) {
                val y = currentRow + r
                val srcRowStart = r * rowStride
                val dstRowStart = y * width
                for (x in 0 until width) {
                    val pxOff = srcRowStart + x * samplesPerPixel
                    if (pxOff + samplesPerPixel > rawStrip.size) break
                    val argb = when {
                        samplesPerPixel == 1 -> {
                            val rawG = rawStrip[pxOff].toInt() and 0xFF
                            val g = if (photometric == 0) 255 - rawG else rawG
                            (0xFF shl 24) or (g shl 16) or (g shl 8) or g
                        }
                        samplesPerPixel == 2 -> {
                            val rawG = rawStrip[pxOff].toInt() and 0xFF
                            val g = if (photometric == 0) 255 - rawG else rawG
                            val a = rawStrip[pxOff + 1].toInt() and 0xFF
                            (a shl 24) or (g shl 16) or (g shl 8) or g
                        }
                        samplesPerPixel >= 4 -> {
                            val rVal = rawStrip[pxOff].toInt() and 0xFF
                            val gVal = rawStrip[pxOff + 1].toInt() and 0xFF
                            val bVal = rawStrip[pxOff + 2].toInt() and 0xFF
                            val aVal = rawStrip[pxOff + 3].toInt() and 0xFF
                            (aVal shl 24) or (rVal shl 16) or (gVal shl 8) or bVal
                        }
                        else -> {
                            val rVal = rawStrip[pxOff].toInt() and 0xFF
                            val gVal = rawStrip[pxOff + 1].toInt() and 0xFF
                            val bVal = rawStrip[pxOff + 2].toInt() and 0xFF
                            (0xFF shl 24) or (rVal shl 16) or (gVal shl 8) or bVal
                        }
                    }
                    pixels[dstRowStart + x] = argb
                }
            }
            currentRow += rowsInThisStrip
        }
        return RawImage(width, height, pixels)
    }
}
