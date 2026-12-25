package com.designviewer.app.parser

import java.nio.charset.StandardCharsets

/**
 * Bounds-checked big-endian binary reader over an in-memory [ByteArray].
 */
class ByteReader(private val data: ByteArray) {
    var position: Int = 0
        private set

    val size: Int get() = data.size
    val remaining: Int get() = (data.size - position).coerceAtLeast(0)

    fun seek(pos: Int) {
        require(pos in 0..data.size) { "Seek out of bounds: $pos (size=${data.size})" }
        position = pos
    }

    fun skip(count: Int) {
        require(count >= 0 && position + count <= data.size) {
            "Skip out of bounds: pos=$position, count=$count, size=${data.size}"
        }
        position += count
    }

    fun readUInt8(): Int {
        require(remaining >= 1) { "Unexpected EOF reading uint8 at $position" }
        return data[position++].toInt() and 0xFF
    }

    fun readInt8(): Int {
        require(remaining >= 1) { "Unexpected EOF reading int8 at $position" }
        return data[position++].toInt()
    }

    fun readUInt16(): Int {
        require(remaining >= 2) { "Unexpected EOF reading uint16 at $position" }
        val b0 = data[position++].toInt() and 0xFF
        val b1 = data[position++].toInt() and 0xFF
        return (b0 shl 8) or b1
    }

    fun readInt16(): Int {
        return readUInt16().toShort().toInt()
    }

    fun readInt32(): Int {
        require(remaining >= 4) { "Unexpected EOF reading int32 at $position" }
        val b0 = data[position++].toInt() and 0xFF
        val b1 = data[position++].toInt() and 0xFF
        val b2 = data[position++].toInt() and 0xFF
        val b3 = data[position++].toInt() and 0xFF
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    fun readUInt32(): Long {
        return readInt32().toLong() and 0xFFFFFFFFL
    }

    fun readBytes(length: Int): ByteArray {
        require(length >= 0 && remaining >= length) {
            "Unexpected EOF reading $length bytes at $position (remaining=$remaining)"
        }
        val slice = data.copyOfRange(position, position + length)
        position += length
        return slice
    }

    /** Copies [length] bytes into [dst] at [offset] and advances the position. */
    fun readInto(dst: ByteArray, offset: Int, length: Int) {
        require(offset >= 0 && length >= 0 && offset <= dst.size - length && remaining >= length) {
            "Invalid readInto(offset=$offset, length=$length) at $position (remaining=$remaining, size=$size)"
        }
        System.arraycopy(data, position, dst, offset, length)
        position += length
    }

    fun readAscii(length: Int): String {
        return String(readBytes(length), StandardCharsets.US_ASCII)
    }

    fun readPascalString(padToMultiple: Int): String {
        val len = readUInt8()
        val raw = if (len > 0) readBytes(len) else ByteArray(0)
        val total = 1 + len
        if (padToMultiple > 1) {
            val rem = total % padToMultiple
            if (rem != 0) {
                val pad = (padToMultiple - rem).coerceAtMost(remaining)
                skip(pad)
            }
        }
        return String(raw, StandardCharsets.ISO_8859_1)
    }
}
