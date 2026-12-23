package com.designviewer.app.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.os.Build
import com.designviewer.app.model.ImageTransformMath
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android JPEG metadata inspection, EXIF-upright sampled base decoding,
 * and thread-safe [BitmapRegionDecoder] tile session management.
 *
 * Strict bitmap ownership rules:
 * - Only private intermediate bitmaps created inside this file (before returning to callers)
 *   are recycled on failure or when replaced by an EXIF-transformed copy.
 * - Callers MUST NOT call `Bitmap.recycle()` on any bitmap emitted to Compose UI state.
 * - `OutOfMemoryError` is never swallowed inside `runCatching`.
 */
object JpegImageDecoder {

    const val MAX_BASE_DIM_PX = 2560
    const val FALLBACK_OOM_BASE_DIM_PX = 1280
    const val MAX_TILE_DIM_PX = 1800
    const val ORPHAN_TEMP_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    /**
     * Deletes orphaned `jpeg_doc_*.jpg` cache files older than [maxAgeMs], never touching
     * files in [activeFilePaths] or non-matching entries. Safe for `Dispatchers.IO`.
     * Reports only the bare filename to [onDeleteFailed] to avoid logging full paths.
     */
    fun cleanupOrphanTempFiles(
        cacheDir: File,
        activeFilePaths: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
        maxAgeMs: Long = ORPHAN_TEMP_MAX_AGE_MS,
        deleteFile: (File) -> Boolean = { it.delete() },
        onDeleteFailed: (String) -> Unit = {}
    ): Int {
        val entries = cacheDir.listFiles() ?: return 0
        val safeMaxAge = maxAgeMs.coerceAtLeast(0L)
        var deleted = 0
        for (file in entries) {
            val name = file.name
            if (!file.isFile || !name.startsWith("jpeg_doc_") || !name.endsWith(".jpg")) continue
            if (file.absolutePath in activeFilePaths) continue
            if (nowMs - file.lastModified() < safeMaxAge) continue
            val ok = try {
                deleteFile(file)
            } catch (_: SecurityException) {
                false
            }
            if (ok) {
                deleted++
            } else {
                onDeleteFailed(name)
            }
        }
        return deleted
    }

    data class JpegMetadata(
        val rawWidth: Int,
        val rawHeight: Int,
        val uprightWidth: Int,
        val uprightHeight: Int,
        val exifOrientation: Int
    )

    data class DecodedJpegTile(
        val bitmap: Bitmap,
        val normLeft: Float,
        val normTop: Float,
        val normRight: Float,
        val normBottom: Float
    )

    sealed interface TileDecodeResult {
        data class Success(val tile: DecodedJpegTile) : TileDecodeResult
        data object Cancelled : TileDecodeResult
        data object RegionUnsupported : TileDecodeResult
        data object OutOfMemory : TileDecodeResult
    }

    /**
     * Reads JPEG bounds (`inJustDecodeBounds = true`) and EXIF orientation (`1..8`) without
     * decoding pixel data into memory.
     */
    fun inspectMetadata(file: File): JpegMetadata {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        require(rawW > 0 && rawH > 0) {
            "Unable to decode JPEG bounds for '${file.name}'"
        }
        val rawOrientation = try {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: IOException) {
            ExifInterface.ORIENTATION_NORMAL
        } catch (_: RuntimeException) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val orientation = ImageTransformMath.normalizeExifOrientation(rawOrientation)
        val upright = ImageTransformMath.uprightDimensions(rawW, rawH, orientation)
        return JpegMetadata(
            rawWidth = rawW,
            rawHeight = rawH,
            uprightWidth = upright.width,
            uprightHeight = upright.height,
            exifOrientation = orientation
        )
    }

    /**
     * Computes a power-of-two `inSampleSize` so that `max(width, height) / inSampleSize <= maxDimPx`.
     */
    fun computeSampleSize(width: Int, height: Int, maxDimPx: Int): Int {
        val safeMax = maxDimPx.coerceAtLeast(1)
        val maxSide = maxOf(width, height).coerceAtLeast(1)
        var sampleSize = 1
        while (maxSide / sampleSize > safeMax) {
            sampleSize *= 2
        }
        return sampleSize
    }

    /**
     * Builds the exact Android [Matrix] matching `ImageTransformMath` for `Bitmap.createBitmap`.
     *
     * Android's `post*` left-multiplies (`B · (A · p)`), and `Bitmap.createBitmap` automatically
     * shifts the transformed bounding box so its top-left corner sits at `(0, 0)`.
     */
    fun buildExifMatrix(orientation: Int): Matrix = Matrix().apply {
        when (ImageTransformMath.normalizeExifOrientation(orientation)) {
            1 -> Unit
            2 -> setScale(-1f, 1f)
            3 -> setRotate(180f)
            4 -> setScale(1f, -1f)
            5 -> {
                setRotate(90f)
                postScale(-1f, 1f)
            }
            6 -> setRotate(90f)
            7 -> {
                setRotate(270f)
                postScale(-1f, 1f)
            }
            8 -> setRotate(270f)
        }
    }

    /**
     * Applies EXIF orientation to a **private intermediate** bitmap.
     * Recycles [decoded] immediately if a new transformed bitmap is created OR if transformation
     * throws any error (including `OutOfMemoryError`).
     */
    fun applyExifTransform(decoded: Bitmap, orientation: Int): Bitmap {
        val normalized = ImageTransformMath.normalizeExifOrientation(orientation)
        if (normalized == 1) return decoded
        val matrix = buildExifMatrix(normalized)
        val transformed = try {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        } catch (t: Throwable) {
            if (!decoded.isRecycled) decoded.recycle()
            throw t
        }
        if (transformed !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return transformed
    }

    /**
     * Decodes a sampled, EXIF-upright `ARGB_8888` base bitmap capped at [maxDimPx].
     * Explicitly allows `OutOfMemoryError` to propagate so callers can evict caches and retry.
     */
    fun decodeBaseBitmap(
        filePath: String,
        rawWidth: Int,
        rawHeight: Int,
        exifOrientation: Int,
        maxDimPx: Int = MAX_BASE_DIM_PX
    ): Bitmap? {
        val sampleSize = computeSampleSize(rawWidth, rawHeight, maxDimPx)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(filePath, opts) ?: return null
        return applyExifTransform(raw, exifOrientation)
    }

    /**
     * Thread-safe wrapper around a JPEG temp file and its lazy [BitmapRegionDecoder].
     *
     * Split close lifecycle:
     * - [markClosing] is non-blocking and safe on the main thread; atomically prevents new decodes.
     * - [releaseResourcesAndDelete] waits on [decoderLock] on `Dispatchers.IO`, recycles the native
     *   decoder, and deletes [tempFile] strictly after the decoder is released. Idempotent.
     */
    class JpegSession(
        val tempFile: File,
        val rawWidth: Int,
        val rawHeight: Int,
        val exifOrientation: Int,
        private val deleteFileOnClose: Boolean = true
    ) : Closeable {

        private val decoderLock = Any()
        private var regionDecoder: BitmapRegionDecoder? = null
        private val closing = AtomicBoolean(false)
        private val released = AtomicBoolean(false)

        @Volatile
        var regionDecodeDisabled: Boolean = false
            private set

        val isClosed: Boolean
            get() = closing.get()

        /** Non-blocking; safe to call from the main thread. Blocks any new decode from starting. */
        fun markClosing() {
            closing.set(true)
        }

        /**
         * Thread-safe and idempotent. Must be called off the main thread (`Dispatchers.IO`).
         * Waits for any in-flight `decodeRegion()` holding [decoderLock], recycles the native
         * decoder, and deletes [tempFile] only after the decoder is released.
         */
        fun releaseResourcesAndDelete() {
            markClosing()
            synchronized(decoderLock) {
                if (!released.compareAndSet(false, true)) return
                runCatching { regionDecoder?.recycle() }
                regionDecoder = null
                if (deleteFileOnClose) {
                    runCatching {
                        if (tempFile.exists() && !tempFile.delete()) {
                            android.util.Log.w("VellumJpeg", "Failed to delete JPEG session temp file: ${tempFile.name}")
                        }
                    }
                }
            }
        }

        override fun close() {
            markClosing()
            releaseResourcesAndDelete()
        }

        private fun openRegionDecoderLocked(): BitmapRegionDecoder? {
            regionDecoder?.let { return it }
            val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(tempFile.absolutePath)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(tempFile.absolutePath, false)
            }
            regionDecoder = created
            return created
        }

        /**
         * Decodes a region specified in canonical EXIF-upright normalized coordinates `[0, 1]^2`.
         * Returns the tile together with its exact re-projected upright bounds to prevent seam drift.
         */
        fun decodeRegionTile(
            normLeft: Float,
            normTop: Float,
            normRight: Float,
            normBottom: Float,
            maxDimPx: Int = MAX_TILE_DIM_PX,
            isStillActive: () -> Boolean = { true }
        ): TileDecodeResult {
            if (isClosed || !isStillActive()) return TileDecodeResult.Cancelled
            if (regionDecodeDisabled) return TileDecodeResult.RegionUnsupported

            val rawRect = ImageTransformMath.uprightNormRectToRawCropRect(
                uLeft = normLeft,
                uTop = normTop,
                uRight = normRight,
                uBottom = normBottom,
                rawW = rawWidth,
                rawH = rawHeight,
                orientation = exifOrientation
            )
            if (rawRect.width <= 0 || rawRect.height <= 0) {
                return TileDecodeResult.RegionUnsupported
            }
            val actualNorm = ImageTransformMath.rawCropRectToUprightNormRect(
                rawRect = rawRect,
                rawW = rawWidth,
                rawH = rawHeight,
                orientation = exifOrientation
            )
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(rawRect.width, rawRect.height, maxDimPx)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val androidRect = Rect(rawRect.left, rawRect.top, rawRect.right, rawRect.bottom)

            return try {
                val rawBmp = synchronized(decoderLock) {
                    if (isClosed || !isStillActive()) return TileDecodeResult.Cancelled
                    if (regionDecodeDisabled) return TileDecodeResult.RegionUnsupported
                    val decoder = openRegionDecoderLocked() ?: run {
                        regionDecodeDisabled = true
                        return TileDecodeResult.RegionUnsupported
                    }
                    decoder.decodeRegion(androidRect, opts) ?: run {
                        regionDecodeDisabled = true
                        return TileDecodeResult.RegionUnsupported
                    }
                }
                if (isClosed || !isStillActive()) {
                    if (!rawBmp.isRecycled) rawBmp.recycle()
                    return TileDecodeResult.Cancelled
                }
                val uprightBmp = applyExifTransform(rawBmp, exifOrientation)
                if (isClosed || !isStillActive()) {
                    if (!uprightBmp.isRecycled) uprightBmp.recycle()
                    return TileDecodeResult.Cancelled
                }
                TileDecodeResult.Success(
                    DecodedJpegTile(
                        bitmap = uprightBmp,
                        normLeft = actualNorm.left,
                        normTop = actualNorm.top,
                        normRight = actualNorm.right,
                        normBottom = actualNorm.bottom
                    )
                )
            } catch (_: OutOfMemoryError) {
                regionDecodeDisabled = true
                TileDecodeResult.OutOfMemory
            } catch (_: IOException) {
                regionDecodeDisabled = true
                TileDecodeResult.RegionUnsupported
            } catch (_: IllegalArgumentException) {
                regionDecodeDisabled = true
                TileDecodeResult.RegionUnsupported
            } catch (_: IllegalStateException) {
                regionDecodeDisabled = true
                TileDecodeResult.RegionUnsupported
            }
        }
    }
}
