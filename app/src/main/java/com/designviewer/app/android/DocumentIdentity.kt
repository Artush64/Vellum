package com.designviewer.app.android

import android.content.Context
import android.net.Uri
import com.designviewer.app.model.DocumentIdentity as ModelDocumentIdentity

/**
 * Android wrapper for DocumentIdentity that provides URI-based fingerprinting.
 * The core hashing logic is in `com.designviewer.app.model.DocumentIdentity`.
 */
object DocumentIdentity {

    /**
     * Computes a stable 32-character hex fingerprint from an Android SAF [Uri].
     * Uses seekable [ParcelFileDescriptor] when available so multi-100 MB plans hash in <15 ms.
     */
    fun computeFingerprint(context: Context, uri: Uri): String {
        val resolver = context.contentResolver
        runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val len = pfd.statSize
                if (len > ModelDocumentIdentity.FULL_HASH_THRESHOLD_BYTES) {
                    val md = java.security.MessageDigest.getInstance("SHA-256")
                    java.io.FileInputStream(pfd.fileDescriptor).use { fis ->
                        val head = ByteArray(ModelDocumentIdentity.CHUNK_BYTES)
                        val hRead = fis.read(head).coerceAtLeast(0)
                        if (hRead > 0) md.update(head, 0, hRead)
                        val channel = fis.channel
                        val tailPos = (len - ModelDocumentIdentity.CHUNK_BYTES).coerceAtLeast(0L)
                        channel.position(tailPos)
                        val tail = ByteArray(ModelDocumentIdentity.CHUNK_BYTES)
                        val tRead = fis.read(tail).coerceAtLeast(0)
                        if (tRead > 0) md.update(tail, 0, tRead)
                    }
                    ModelDocumentIdentity.updateLengthBytes(md, len)
                    return ModelDocumentIdentity.toHex32(md.digest())
                }
            }
        }
        return resolver.openInputStream(uri)?.use { stream ->
            ModelDocumentIdentity.streamHash(stream, knownLength = null)
        } ?: ModelDocumentIdentity.fallbackUriHash(uri.toString())
    }

    /**
     * Computes a stable 32-character hex fingerprint from raw bytes.
     * Delegates to the model class for pure Kotlin implementation.
     */
    fun computeFingerprint(bytes: ByteArray): String = ModelDocumentIdentity.computeFingerprint(bytes)
}
