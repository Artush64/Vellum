package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Persistent LRU disk cache for rendered AI/PDF bitmaps.
 * Uses high-quality JPEG (92) instead of slow PNG for 4-5x faster writes and
 * 5-10x smaller storage footprint, capped strictly at 100 MB.
 */
class DiskRenderCache(context: Context) {

    private val cacheDir = File(context.cacheDir, "render_cache").apply { mkdirs() }
    private val maxCacheBytes = 100L * 1024L * 1024L // 100 MB cap
    private val cacheLock = Any()

    fun buildKey(
        fileName: String,
        fileByteLength: Long,
        pageIndex: Int,
        visibleLayerIds: Set<Int>
    ): String {
        val sortedIds = visibleLayerIds.sorted().joinToString(",")
        val raw = "$fileName|$fileByteLength|$pageIndex|$sortedIds"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun get(key: String): Bitmap? {
        val file = File(cacheDir, "$key.jpg")
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            file.setLastModified(System.currentTimeMillis())
            BitmapFactory.decodeFile(file.absolutePath)
        }.getOrNull()
    }

    fun getSampled(key: String, maxDimPx: Int): Bitmap? {
        val file = File(cacheDir, "$key.jpg")
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w <= 0 || h <= 0) return null
            var sampleSize = 1
            val target = maxDimPx.coerceAtLeast(64)
            while (maxOf(w / sampleSize, h / sampleSize) > target * 2) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }.getOrNull()
    }

    fun put(key: String, bitmap: Bitmap) {
        synchronized(cacheLock) {
            runCatching {
                val file = File(cacheDir, "$key.jpg")
                val tmp = File.createTempFile("rc_", ".tmp", cacheDir)
                try {
                    FileOutputStream(tmp).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    if (file.exists()) file.delete()
                    if (!tmp.renameTo(file)) {
                        tmp.copyTo(file, overwrite = true)
                    }
                } finally {
                    tmp.delete()
                }
                trimIfNeeded()
            }
        }
    }

    fun getCacheSizeBytes(): Long {
        val files = cacheDir.listFiles { f -> f.isFile } ?: return 0L
        return files.sumOf { it.length() }
    }

    fun clearAll() {
        synchronized(cacheLock) {
            runCatching {
                cacheDir.listFiles()?.forEach { f ->
                    if (f.isFile) f.delete()
                }
            }
        }
    }

    private fun trimIfNeeded() {
        val files = cacheDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".jpg") || f.name.endsWith(".png"))
        } ?: return

        // Clean up any legacy .png entries from previous versions
        var total = 0L
        val active = ArrayList<File>(files.size)
        for (f in files) {
            if (f.name.endsWith(".png")) {
                f.delete()
            } else {
                total += f.length()
                active.add(f)
            }
        }
        if (total <= maxCacheBytes) return

        val sortedOldestFirst = active.sortedBy { it.lastModified() }
        for (f in sortedOldestFirst) {
            if (total <= maxCacheBytes * 8 / 10) break
            val len = f.length()
            if (f.delete()) {
                total -= len
            }
        }
    }
}
