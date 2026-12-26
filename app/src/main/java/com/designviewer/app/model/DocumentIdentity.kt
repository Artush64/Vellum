package com.designviewer.app.model

import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest

/**
 * Pure Kotlin document identity computation (SHA-256 fingerprint).
 * 
 * This class handles the core hashing logic. Android-specific URI handling
 * remains in `com.designviewer.app.android.DocumentIdentity`.
 * 
 * Uses a fast streaming approach:
 * - Files <= 1MB: full SHA-256 hash
 * - Files > 1MB: head (256KB) + tail (256KB) + length prefix
 */
object DocumentIdentity {

    /** Maximum file size for full hash (1 MB) */
    const val FULL_HASH_THRESHOLD_BYTES = 1024L * 1024L

    /** Chunk size for streaming (256 KB) */
    const val CHUNK_BYTES = 256 * 1024

    /**
     * Computes a stable 32-character hex fingerprint from a local [File].
     */
    fun computeFingerprint(file: File): String {
        val len = file.length().coerceAtLeast(0L)
        if (len <= FULL_HASH_THRESHOLD_BYTES) {
            return FileInputStream(file).use { streamHash(it, len) }
        }
        val md = MessageDigest.getInstance("SHA-256")
        val head = ByteArray(CHUNK_BYTES)
        val tail = ByteArray(CHUNK_BYTES)
        java.io.RandomAccessFile(file, "r").use { raf ->
            val hRead = raf.read(head).coerceAtLeast(0)
            if (hRead > 0) md.update(head, 0, hRead)
            val tailPos = (len - CHUNK_BYTES).coerceAtLeast(0L)
            raf.seek(tailPos)
            val tRead = raf.read(tail).coerceAtLeast(0)
            if (tRead > 0) md.update(tail, 0, tRead)
        }
        updateLengthBytes(md, len)
        return toHex32(md.digest())
    }

    /**
     * Computes a stable 32-character hex fingerprint from raw bytes.
     * Handy in pure JVM tests.
     */
    fun computeFingerprint(bytes: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        if (bytes.size <= FULL_HASH_THRESHOLD_BYTES) {
            md.update(bytes)
        } else {
            md.update(bytes, 0, CHUNK_BYTES)
            md.update(bytes, bytes.size - CHUNK_BYTES, CHUNK_BYTES)
        }
        updateLengthBytes(md, bytes.size.toLong())
        return toHex32(md.digest())
    }

    /** Computes SHA-256 hash from InputStream. Used by android wrapper. */
    internal fun streamHash(input: InputStream, knownLength: Long?): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            md.update(buf, 0, read)
            total += read
        }
        updateLengthBytes(md, knownLength ?: total)
        return toHex32(md.digest())
    }

    /** Computes SHA-256 hash with length prefix. Used by android wrapper. */
    internal fun updateLengthBytes(md: MessageDigest, length: Long) {
        for (shift in 56 downTo 0 step 8) {
            md.update(((length ushr shift) and 0xFF).toByte())
        }
    }

    /** Converts digest to 32-char hex string. Used by android wrapper. */
    internal fun toHex32(digest: ByteArray): String =
        digest.joinToString("") { "%02x".format(it) }.take(32)

    /** Fallback hash for URIs when stream access fails. */
    internal fun fallbackUriHash(raw: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(raw.toByteArray(Charsets.UTF_8))
        return toHex32(md.digest())
    }
}
