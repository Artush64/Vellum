package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.min

/**
 * Lightweight 16:10 (480x300) thumbnail cache for the Home Screen gallery.
 * Stored in `context.cacheDir/thumbnails/` so it integrates cleanly with "Clear Cache" in Settings,
 * paired with a small thread-safe in-memory LRU cache (max 32 thumbnails) for silky-smooth scrolling.
 */
class ThumbnailStore(private val thumbDir: File) {

    constructor(context: Context) : this(File(context.cacheDir, "thumbnails").apply { mkdirs() })

    private val memoryCacheLock = Any()
    private val memoryCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            return size > MAX_MEMORY_ENTRIES
        }
    }

    init {
        if (!thumbDir.exists()) thumbDir.mkdirs()
    }

    fun fileForUri(uriString: String): File = File(thumbDir, "v2_${keyForUri(uriString)}.png")

    fun hasThumbnail(uriString: String): Boolean {
        val f = fileForUri(uriString)
        return f.exists() && f.length() > 0L
    }

    fun loadThumbnail(uriString: String): Bitmap? {
        val key = keyForUri(uriString)
        synchronized(memoryCacheLock) {
            val cached = memoryCache[key]
            if (cached != null && !cached.isRecycled) return cached
        }
        val file = fileForUri(uriString)
        if (!file.exists() || file.length() <= 0L) return null
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
        synchronized(memoryCacheLock) {
            memoryCache[key] = decoded
        }
        return decoded
    }

    fun saveThumbnail(uriString: String, source: Bitmap): Boolean {
        if (source.width <= 0 || source.height <= 0 || source.isRecycled) return false
        return runCatching {
            val scaled = createSixteenByTenThumbnail(source)
            val key = keyForUri(uriString)
            val target = fileForUri(uriString)
            val tmp = File.createTempFile("th_", ".tmp", thumbDir)
            val ok = try {
                FileOutputStream(tmp).use { out ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            } finally {
                tmp.delete()
            }
            if (ok) {
                synchronized(memoryCacheLock) {
                    memoryCache[key] = scaled
                }
            } else if (scaled !== source) {
                scaled.recycle()
            }
            ok
        }.getOrDefault(false)
    }

    fun deleteThumbnail(uriString: String) {
        val key = keyForUri(uriString)
        synchronized(memoryCacheLock) { memoryCache.remove(key) }
        runCatching {
            val f = fileForUri(uriString)
            if (f.exists()) f.delete()
        }
    }

    fun retainOnly(uriStrings: Set<String>) {
        val keepKeys = uriStrings.mapTo(HashSet()) { keyForUri(it) }
        val keepNames = keepKeys.mapTo(HashSet()) { "v2_$it.png" }
        synchronized(memoryCacheLock) {
            memoryCache.keys.retainAll(keepKeys)
        }
        runCatching {
            thumbDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name !in keepNames) {
                    file.delete()
                }
            }
        }
    }

    fun getCacheSizeBytes(): Long {
        val files = thumbDir.listFiles { f -> f.isFile } ?: return 0L
        return files.sumOf { it.length() }
    }

    fun evictMemoryCache() {
        synchronized(memoryCacheLock) { memoryCache.clear() }
    }

    fun clearAll() {
        evictMemoryCache()
        runCatching {
            thumbDir.listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
        }
    }

    private fun createSixteenByTenThumbnail(source: Bitmap): Bitmap {
        val targetW = THUMB_WIDTH
        val targetH = THUMB_HEIGHT
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.TRANSPARENT)

        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()
        val scale = min(targetW / srcW, targetH / srcH)
        val drawW = srcW * scale
        val drawH = srcH * scale
        val left = (targetW - drawW) * 0.5f
        val top = (targetH - drawH) * 0.5f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
        return out
    }

    companion object {
        const val THUMB_WIDTH = 480
        const val THUMB_HEIGHT = 300
        private const val MAX_MEMORY_ENTRIES = 32

        fun keyForUri(uriString: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(uriString.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(24)
        }
    }
}
