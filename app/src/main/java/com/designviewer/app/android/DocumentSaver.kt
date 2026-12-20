package com.designviewer.app.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.parser.AiPdfLayerPatcher
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * Persists edited layer visibility / stacking order and S Pen annotations back to a document file
 * (in-place when writable SAF .pdf, or via CreateDocument copy so edits show up cleanly on desktop/laptop).
 */
object DocumentSaver {

    /**
     * Builds valid patched PDF bytes for [aiDoc] preserving customized layer visibility & Z-order.
     * Returns null if base PDF bytes/file are unavailable.
     */
    fun buildPatchedPdfBytes(
        aiDoc: AiDocument,
        basePdfFile: File?,
        basePdfLength: Long? = null,
        visibleObjectNumbers: Set<Int>,
        orderedLayersTopToBottom: List<com.designviewer.app.model.AiLayer>,
        activePageIndex: Int?
    ): ByteArray? {
        val patchInfo = aiDoc.ocpPatchInfo ?: return null
        val desiredOrder = if (orderedLayersTopToBottom.isNotEmpty() &&
            orderedLayersTopToBottom.map { it.objectNumber } != aiDoc.layers.map { it.objectNumber }
        ) {
            orderedLayersTopToBottom.map { it.objectNumber }
        } else {
            null
        }
        val activeLayers = orderedLayersTopToBottom.ifEmpty { aiDoc.layers }

        val srcFile = basePdfFile?.takeIf { it.exists() && it.length() > 0L }
        val baseLen = if (srcFile != null) {
            (basePdfLength ?: srcFile.length()).coerceAtMost(srcFile.length())
        } else {
            aiDoc.pdfBytes.size.toLong()
        }
        if (baseLen <= 0L) return null

        val updateBytes = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = baseLen,
            patchInfo = patchInfo,
            visibleObjectNumbers = visibleObjectNumbers,
            allLayers = activeLayers,
            basePdfFile = srcFile,
            basePdfBytes = if (srcFile != null) null else aiDoc.pdfBytes,
            activePageIndex = activePageIndex,
            desiredOrderTopToBottom = desiredOrder
        )

        val out = ByteArrayOutputStream((baseLen + updateBytes.size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        if (srcFile != null) {
            FileInputStream(srcFile).use { fis ->
                val buf = ByteArray(16_384)
                var remaining = baseLen
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val n = fis.read(buf, 0, toRead)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    remaining -= n
                }
            }
        } else {
            out.write(aiDoc.pdfBytes)
        }
        out.write(updateBytes)
        return out.toByteArray()
    }

    /**
     * Streams patched PDF bytes directly to [destFile] in 64 KB chunks without holding
     * a second full copy in RAM. Returns true if [destFile] was written and is non-empty.
     */
    fun writePatchedPdfToFile(
        aiDoc: AiDocument,
        basePdfFile: File?,
        basePdfLength: Long? = null,
        visibleObjectNumbers: Set<Int>,
        orderedLayersTopToBottom: List<com.designviewer.app.model.AiLayer>,
        activePageIndex: Int?,
        destFile: File
    ): Boolean {
        val patchInfo = aiDoc.ocpPatchInfo ?: return false
        val desiredOrder = if (orderedLayersTopToBottom.isNotEmpty() &&
            orderedLayersTopToBottom.map { it.objectNumber } != aiDoc.layers.map { it.objectNumber }
        ) {
            orderedLayersTopToBottom.map { it.objectNumber }
        } else {
            null
        }
        val activeLayers = orderedLayersTopToBottom.ifEmpty { aiDoc.layers }

        val srcFile = basePdfFile?.takeIf { it.exists() && it.length() > 0L }
        val baseLen = if (srcFile != null) {
            (basePdfLength ?: srcFile.length()).coerceAtMost(srcFile.length())
        } else {
            aiDoc.pdfBytes.size.toLong()
        }
        if (baseLen <= 0L) return false

        val updateBytes = AiPdfLayerPatcher.buildIncrementalUpdate(
            basePdfLength = baseLen,
            patchInfo = patchInfo,
            visibleObjectNumbers = visibleObjectNumbers,
            allLayers = activeLayers,
            basePdfFile = srcFile,
            basePdfBytes = if (srcFile != null) null else aiDoc.pdfBytes,
            activePageIndex = activePageIndex,
            desiredOrderTopToBottom = desiredOrder
        )

        FileOutputStream(destFile).use { fos ->
            if (srcFile != null) {
                FileInputStream(srcFile).use { fis ->
                    val buf = ByteArray(65_536)
                    var remaining = baseLen
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val n = fis.read(buf, 0, toRead)
                        if (n <= 0) break
                        fos.write(buf, 0, n)
                        remaining -= n
                    }
                }
            } else {
                fos.write(aiDoc.pdfBytes)
            }
            fos.write(updateBytes)
            fos.flush()
        }
        return destFile.isFile && destFile.length() > 8L
    }

    fun writePdfBitmapWithAnnotationsToFile(
        bitmap: Bitmap,
        annotations: List<AnnotationStroke>,
        includeAnnotations: Boolean,
        destFile: File
    ): Boolean {
        FileOutputStream(destFile).use { fos ->
            writePdfBitmapWithAnnotations(
                bitmap = bitmap,
                annotations = annotations,
                includeAnnotations = includeAnnotations,
                outStream = fos
            )
            fos.flush()
        }
        return destFile.isFile && destFile.length() > 8L
    }

    /**
     * Validates [sourceFile] (including `%PDF-` header when [requirePdfHeader] is true)
     * BEFORE opening [targetUri] with `"wt"`, preventing truncation of the user's original
     * document if staging or rendering fails.
     */
    fun copyFileToUriSafely(
        context: Context,
        sourceFile: File,
        targetUri: Uri,
        requirePdfHeader: Boolean = true
    ): Result<Unit> = runCatching {
        require(sourceFile.isFile && sourceFile.length() > 8L) { "Staged output is empty" }
        if (requirePdfHeader) {
            val header = ByteArray(5)
            FileInputStream(sourceFile).use { fis ->
                val read = fis.read(header)
                require(read == 5 && String(header, StandardCharsets.US_ASCII) == "%PDF-") {
                    "Staged PDF failed header validation"
                }
            }
        }
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { stream ->
            FileInputStream(sourceFile).use { fis ->
                val buf = ByteArray(65_536)
                while (true) {
                    val n = fis.read(buf)
                    if (n <= 0) break
                    stream.write(buf, 0, n)
                }
            }
            stream.flush()
        } ?: error("Output stream unavailable for $targetUri")
    }

    /**
     * Streams a layered PDF (when basePdf + patchInfo exist and no pixel baking is needed) OR a flattened
     * high-res PDF with current layers & S Pen annotations baked in, directly to [outStream].
     */
    fun writePdfBitmapWithAnnotations(
        bitmap: Bitmap,
        annotations: List<AnnotationStroke>,
        includeAnnotations: Boolean,
        outStream: OutputStream
    ) {
        val composed = PngExporter.prepareExportBitmap(
            source = bitmap,
            scale = ExportScale.PRINT_2X,
            annotations = if (includeAnnotations) annotations else emptyList(),
            format = ExportFormat.JPEG,
            maxDimensionPx = 4000
        )
        val pdf = PdfDocument()
        try {
            val pageW = composed.width.coerceIn(1, 4800)
            val pageH = composed.height.coerceIn(1, 4800)
            val info = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val page = pdf.startPage(info)
            val c: Canvas = page.canvas
            c.drawColor(Color.WHITE)
            c.drawBitmap(composed, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)
            pdf.writeTo(outStream)
        } finally {
            pdf.close()
            if (composed !== bitmap) {
                composed.recycle()
            }
        }
    }

    /**
     * Attempts to overwrite [targetUri] using Android SAF ("wt"). Fails gracefully if read-only.
     */
    fun writeBytesToUri(context: Context, targetUri: Uri, bytes: ByteArray): Result<Unit> = runCatching {
        require(bytes.isNotEmpty()) { "Refusing to write empty payload" }
        context.contentResolver.openOutputStream(targetUri, "wt")?.use { stream ->
            stream.write(bytes)
            stream.flush()
        } ?: error("Output stream unavailable for $targetUri")
    }

    fun suggestedPdfCopyName(fileName: String): String {
        val base = fileName.substringBeforeLast('.').ifBlank { "vellum_document" }
        return if (fileName.endsWith(".pdf", ignoreCase = true)) {
            "${base}_edited.pdf"
        } else {
            "${base}_vellum.pdf"
        }
    }
}
