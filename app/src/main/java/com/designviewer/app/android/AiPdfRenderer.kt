package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.roundToInt

/**
 * Renders PDF-compatible .ai and .pdf streams via Android's native [PdfRenderer].
 * Supports both file-backed PDFs (for multi-megabyte `.ai` maps) and in-memory byte arrays,
 * in-place incremental PDF updates to toggle `/OCG` layers, and crisp viewport tile/region rendering.
 */
class AiPdfRenderer(
    private val tempFile: File,
    private val deleteFileOnClose: Boolean = true
) : Closeable {

    private val basePdfLength: Long = tempFile.length()
    private var pfd: ParcelFileDescriptor
    private var renderer: PdfRenderer
    private val renderLock = Any()
    @Volatile
    private var isClosed = false

    val pageCount: Int
        get() = synchronized(renderLock) {
            if (isClosed) 0 else renderer.pageCount
        }

    /**
     * Provides safe read-only access to the underlying PDF file and its unmodified base length
     * without loading the whole file into memory.
     */
    fun <T> withBasePdfFile(block: (file: File, baseLength: Long) -> T): T {
        if (isClosed) throw IllegalStateException("Renderer closed")
        synchronized(renderLock) {
            if (isClosed) throw IllegalStateException("Renderer closed")
            return block(tempFile, basePdfLength)
        }
    }

    constructor(context: Context, pdfBytes: ByteArray) : this(
        tempFile = File.createTempFile("ai_preview_", ".pdf", context.cacheDir).apply {
            writeBytes(pdfBytes)
        },
        deleteFileOnClose = true
    )

    init {
        pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
    }

    fun applyLayerPatch(incrementalUpdate: ByteArray?) {
        if (isClosed) throw IllegalStateException("Renderer closed")
        synchronized(renderLock) {
            if (isClosed) throw IllegalStateException("Renderer closed")
            runCatching { renderer.close() }
            runCatching { pfd.close() }
            try {
                RandomAccessFile(tempFile, "rw").use { raf ->
                    raf.setLength(basePdfLength)
                    if (incrementalUpdate != null && incrementalUpdate.isNotEmpty()) {
                        raf.seek(basePdfLength)
                        raf.write(incrementalUpdate)
                    }
                }
                pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
            } catch (t: Throwable) {
                // Roll back to unmodified base PDF so the renderer stays usable
                runCatching { renderer.close() }
                runCatching { pfd.close() }
                RandomAccessFile(tempFile, "rw").use { raf ->
                    raf.setLength(basePdfLength)
                }
                pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                throw t
            }
        }
    }

    fun renderPage(
        pageIndex: Int,
        targetMaxDimPx: Int = 2200,
        @Suppress("UNUSED_PARAMETER") preferRgb565: Boolean = false
    ): Bitmap {
        if (isClosed) throw IllegalStateException("Renderer closed")
        synchronized(renderLock) {
            if (isClosed) throw IllegalStateException("Renderer closed")
            val safeIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            renderer.openPage(safeIndex).use { page ->
                val pageW = page.width.coerceAtLeast(1)
                val pageH = page.height.coerceAtLeast(1)
                val scale = (targetMaxDimPx.toFloat() / maxOf(pageW, pageH)).coerceIn(1f, 4f)
                val bmpW = (pageW * scale).roundToInt().coerceAtLeast(1)
                val bmpH = (pageH * scale).roundToInt().coerceAtLeast(1)

                // Android's PdfRenderer.Page.render strictly requires Bitmap.Config.ARGB_8888;
                // passing RGB_565 throws IllegalArgumentException("Unsupported pixel format").
                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bitmap
            }
        }
    }

    /**
     * Renders a cropped normalized region `[normLeft..normRight, normTop..normBottom]` at high DPI
     * so deep zoom into large vector plans stays razor-sharp.
     */
    fun renderViewportRegion(
        pageIndex: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        maxDimPx: Int = 1800
    ): Bitmap {
        if (isClosed) throw IllegalStateException("Renderer closed")
        synchronized(renderLock) {
            if (isClosed) throw IllegalStateException("Renderer closed")
            val safeIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
            val l = normLeft.coerceIn(0f, 0.95f)
            val t = normTop.coerceIn(0f, 0.95f)
            val r = normRight.coerceIn(l + 0.05f, 1f)
            val b = normBottom.coerceIn(t + 0.05f, 1f)

            renderer.openPage(safeIndex).use { page ->
                val pageW = page.width.coerceAtLeast(1).toFloat()
                val pageH = page.height.coerceAtLeast(1).toFloat()
                val cropW = (r - l) * pageW
                val cropH = (b - t) * pageH
                val scale = (maxDimPx / maxOf(cropW, cropH)).coerceIn(1f, 16f)

                val bmpW = (cropW * scale).roundToInt().coerceIn(64, maxDimPx)
                val bmpH = (cropH * scale).roundToInt().coerceIn(64, maxDimPx)

                val matrix = Matrix().apply {
                    postTranslate(-l * pageW, -t * pageH)
                    postScale(scale, scale)
                }

                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bitmap
            }
        }
    }

    override fun close() {
        if (isClosed) return
        isClosed = true
        synchronized(renderLock) {
            runCatching { renderer.close() }
            runCatching { pfd.close() }
            if (deleteFileOnClose) {
                runCatching { tempFile.delete() }
            }
        }
    }
}
