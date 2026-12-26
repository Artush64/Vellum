package com.designviewer.app.android

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.designviewer.app.model.LoadedDesignDocument
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class BatchExportMode {
    COMBINED_PDF,
    INDIVIDUAL_PDFS,
    INDIVIDUAL_PNGS
}

data class BatchExportResult(
    val exportedFiles: Int,
    val exportedPages: Int,
    val skippedCount: Int,
    val shareableFile: File?
)

/**
 * Batch exports multiple documents (e.g. multiple InDesign layouts -> PDF, AI/PDF, PSD, SVG, TIFF)
 * cleanly off the main thread using streaming 1-page-at-a-time bitmap disposal.
 */
object BatchExporter {

    fun exportDocuments(
        context: Context,
        entries: List<RecentFileEntry>,
        mode: BatchExportMode,
        onProgress: (done: Int, total: Int, currentName: String) -> Unit
    ): BatchExportResult {
        val total = entries.size
        var exportedFiles = 0
        var exportedPages = 0
        var skipped = 0
        var shareableFile: File? = null

        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val shareDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }

        when (mode) {
            BatchExportMode.COMBINED_PDF -> {
                val pdfDoc = PdfDocument()
                var pageNum = 1
                try {
                    entries.forEachIndexed { idx, entry ->
                        onProgress(idx + 1, total, entry.fileName)
                        val count = forEachRenderedPage(context, entry) { _, bmp ->
                            appendBitmapPage(pdfDoc, bmp, pageNum++)
                            exportedPages++
                        }
                        if (count <= 0) skipped++ else exportedFiles++
                    }
                    if (exportedPages > 0) {
                        val outName = "Vellum_Batch_${stamp}.pdf"
                        val shareTmp = File(shareDir, outName)
                        FileOutputStream(shareTmp).use { pdfDoc.writeTo(it) }
                        savePdfToPublicDocuments(context, outName, shareTmp)
                        shareableFile = shareTmp
                    }
                } finally {
                    pdfDoc.close()
                }
            }

            BatchExportMode.INDIVIDUAL_PDFS -> {
                val produced = mutableListOf<File>()
                entries.forEachIndexed { idx, entry ->
                    onProgress(idx + 1, total, entry.fileName)
                    val pdfDoc = PdfDocument()
                    var docPages = 0
                    try {
                        forEachRenderedPage(context, entry) { _, bmp ->
                            docPages++
                            appendBitmapPage(pdfDoc, bmp, docPages)
                            exportedPages++
                        }
                        if (docPages > 0) {
                            val base = entry.fileName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_")
                            val outName = "${base}_${stamp}.pdf"
                            val shareTmp = File(shareDir, outName)
                            FileOutputStream(shareTmp).use { pdfDoc.writeTo(it) }
                            savePdfToPublicDocuments(context, outName, shareTmp)
                            produced.add(shareTmp)
                            exportedFiles++
                        } else {
                            skipped++
                        }
                    } finally {
                        pdfDoc.close()
                    }
                }
                shareableFile = when {
                    produced.size == 1 -> produced.first()
                    produced.size > 1 -> {
                        val zipOut = File(shareDir, "Vellum_Batch_PDFs_${stamp}.zip")
                        packFilesToZip(produced, zipOut)
                        produced.forEach { runCatching { it.delete() } }
                        zipOut
                    }
                    else -> null
                }
            }

            BatchExportMode.INDIVIDUAL_PNGS -> {
                val tempPngs = mutableListOf<File>()
                entries.forEachIndexed { idx, entry ->
                    onProgress(idx + 1, total, entry.fileName)
                    val base = entry.fileName.substringBeforeLast('.')
                    val safeBase = base.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val ext = entry.fileName.substringAfterLast('.', "").lowercase(Locale.US)
                    var docPages = 0
                    val totalRendered = forEachRenderedPage(context, entry) { pIdx, bmp ->
                        docPages++
                        val suffix = if (pIdx > 0 || ext == "ai" || ext == "pdf" || ext == "indd") {
                            "_p${pIdx + 1}"
                        } else ""
                        val label = "$base$suffix.png"
                        val res = PngExporter.exportImage(context, bmp, label, ExportFormat.PNG)
                        if (res.success) {
                            exportedPages++
                            val sharePng = File(shareDir, "${safeBase}${suffix}_${stamp}.png")
                            runCatching {
                                FileOutputStream(sharePng).use { out ->
                                    bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
                                }
                                tempPngs.add(sharePng)
                            }
                        }
                    }
                    if (totalRendered <= 0) skipped++ else exportedFiles++
                }
                shareableFile = when {
                    tempPngs.size == 1 -> tempPngs.first()
                    tempPngs.size > 1 -> {
                        val zipOut = File(shareDir, "Vellum_Batch_PNGs_${stamp}.zip")
                        packFilesToZip(tempPngs, zipOut)
                        tempPngs.forEach { runCatching { it.delete() } }
                        zipOut
                    }
                    else -> null
                }
            }
        }

        return BatchExportResult(
            exportedFiles = exportedFiles,
            exportedPages = exportedPages,
            skippedCount = skipped,
            shareableFile = shareableFile
        )
    }

    /**
     * Deletes temporary files from the batch export cache directory.
     * Should be called after batch export completes to clean up temporary files
     * in context.cacheDir/shared_exports.
     */
    fun cleanupTempFiles(context: Context) {
        cleanupTempFiles(File(context.cacheDir, "shared_exports"))
    }

    /**
     * Internal cleanup function that deletes files from the given directory.
     * Exposed for testing purposes.
     */
    internal fun cleanupTempFiles(shareDir: File) {
        if (shareDir.exists()) {
            runCatching {
                shareDir.listFiles()?.forEach { file ->
                    runCatching {
                        if (file.isFile && !file.delete()) {
                            android.util.Log.w("VellumBatch", "Failed to delete batch export temp file: ${file.name}")
                        }
                    }
                }
            }
        }
    }

    /**
     * Packs [files] into a ZIP archive at [destZip], deduplicating collisions and skipping missing files.
     * Pure JVM API so it is directly unit-testable.
     */
    fun packFilesToZip(files: List<File>, destZip: File): Int {
        var count = 0
        val seenNames = HashSet<String>()
        val buffer = ByteArray(16_384)
        destZip.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(destZip)).use { zos ->
            for (file in files) {
                if (!file.isFile) continue
                var entryName = file.name
                var suffix = 2
                while (!seenNames.add(entryName)) {
                    val stem = file.nameWithoutExtension
                    val ext = file.extension
                    entryName = if (ext.isNotEmpty()) "${stem}_$suffix.$ext" else "${stem}_$suffix"
                    suffix++
                }
                zos.putNextEntry(ZipEntry(entryName))
                FileInputStream(file).use { fis ->
                    while (true) {
                        val n = fis.read(buffer)
                        if (n <= 0) break
                        zos.write(buffer, 0, n)
                    }
                }
                zos.closeEntry()
                count++
            }
        }
        return count
    }

    private inline fun forEachRenderedPage(
        context: Context,
        entry: RecentFileEntry,
        onPage: (pageIndex: Int, bmp: Bitmap) -> Unit
    ): Int {
        val uri = Uri.parse(entry.uriString)
        val loaded = runCatching { DocumentLoader.loadFromUri(context, uri) }.getOrNull() ?: return 0
        var rendered = 0
        when (loaded) {
            is LoadedDesignDocument.Ai -> {
                val path = loaded.document.pdfFilePath
                val renderer = if (path != null) {
                    AiPdfRenderer(File(path), deleteFileOnClose = true)
                } else {
                    AiPdfRenderer(context, loaded.document.pdfBytes)
                }
                try {
                    for (page in 0 until loaded.document.pageCount) {
                        val bmp = runCatching { renderer.renderPage(page, targetMaxDimPx = 1800) }.getOrNull()
                        if (bmp != null) {
                            try {
                                onPage(page, bmp)
                                rendered++
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    }
                } finally {
                    runCatching { renderer.close() }
                }
            }
            is LoadedDesignDocument.Indd -> {
                val previews = loaded.document.pagePreviews
                if (previews.isNotEmpty()) {
                    previews.forEachIndexed { pageIdx, p ->
                        val bmp = BitmapFactory.decodeByteArray(p.jpegBytes, 0, p.jpegBytes.size)
                        if (bmp != null) {
                            try {
                                onPage(pageIdx, bmp)
                                rendered++
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    }
                } else {
                    loaded.document.jpegPreviewBytes?.let { bytes ->
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            try {
                                onPage(0, bmp)
                                rendered++
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                    }
                }
            }
            is LoadedDesignDocument.Psd -> {
                val raw = loaded.document.compositeImage ?: loaded.document.renderComposite(
                    loaded.document.layers.filter { it.initiallyVisible }.map { it.id }.toSet()
                )
                val bmp = BitmapConverter.toBitmap(raw)
                try {
                    onPage(0, bmp)
                    rendered++
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            is LoadedDesignDocument.Svg -> {
                val bmp = SvgAndroidRenderer.render(loaded.document, 1800)
                try {
                    onPage(0, bmp)
                    rendered++
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            is LoadedDesignDocument.Tiff -> {
                val raw = loaded.document.image
                val bmp = if (raw != null) {
                    BitmapConverter.toBitmap(raw)
                } else {
                    BitmapFactory.decodeByteArray(loaded.document.rawBytes, 0, loaded.document.rawBytes.size)
                }
                if (bmp != null) {
                    try {
                        onPage(0, bmp)
                        rendered++
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }
            is LoadedDesignDocument.Jpeg -> {
                val jpg = loaded.document
                try {
                    val bmp = JpegImageDecoder.decodeBaseBitmap(
                        filePath = jpg.filePath,
                        rawWidth = jpg.rawWidth,
                        rawHeight = jpg.rawHeight,
                        exifOrientation = jpg.exifOrientation,
                        maxDimPx = JpegImageDecoder.MAX_BASE_DIM_PX
                    )
                    if (bmp != null) {
                        try {
                            onPage(0, bmp)
                            rendered++
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                } finally {
                    runCatching { File(jpg.filePath).delete() }
                }
            }
            is LoadedDesignDocument.Model3D -> {
                loaded.document.embeddedPreviewBytes?.let { bytes ->
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        try {
                            onPage(0, bmp)
                            rendered++
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                        }
                    }
                }
            }
            is LoadedDesignDocument.Idml -> {
                val bmp = BitmapConverter.renderIdmlSummaryBitmap(
                    fileName = loaded.fileName,
                    document = loaded.document,
                    frames = loaded.document.textFrames
                )
                try {
                    onPage(0, bmp)
                    rendered++
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        return rendered
    }

    private fun appendBitmapPage(pdfDoc: PdfDocument, bmp: Bitmap, pageNumber: Int) {
        val scale = minOf(1f, 2400f / maxOf(bmp.width, bmp.height).coerceAtLeast(1))
        val w = (bmp.width * scale).toInt().coerceAtLeast(1)
        val h = (bmp.height * scale).toInt().coerceAtLeast(1)
        val info = PdfDocument.PageInfo.Builder(w, h, pageNumber).create()
        val page = pdfDoc.startPage(info)
        val canvas: Canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bmp, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        pdfDoc.finishPage(page)
    }

    private fun savePdfToPublicDocuments(context: Context, displayName: String, sourceFile: File) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/VellumExports")
                }
                val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { it.copyTo(out) }
                    }
                }
            } else {
                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                sourceFile.copyTo(File(outDir, displayName), overwrite = true)
            }
        }
    }
}
