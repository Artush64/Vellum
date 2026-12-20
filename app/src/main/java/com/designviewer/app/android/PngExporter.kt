package com.designviewer.app.android

import android.app.ActivityManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class ExportFormat(val ext: String, val mime: String, val compressFormat: Bitmap.CompressFormat) {
    PNG("png", "image/png", Bitmap.CompressFormat.PNG),
    JPEG("jpg", "image/jpeg", Bitmap.CompressFormat.JPEG)
}

enum class ExportScale(val multiplier: Int, val label: String) {
    STANDARD_1X(1, "1× Standard"),
    PRINT_2X(2, "2× High-Res")
}

data class ExportResult(
    val success: Boolean,
    val displayPath: String,
    val errorMessage: String? = null
)

object PngExporter {

    fun maxExportDimension(context: Context?): Int {
        if (context == null) return 4800
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 4800
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalGb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
        return when {
            am.isLowRamDevice || totalGb < 4.5 -> 3200
            totalGb < 7.5 -> 4000
            else -> 4800
        }
    }

    fun prepareExportBitmap(
        source: Bitmap,
        scale: ExportScale,
        annotations: List<AnnotationStroke>,
        format: ExportFormat,
        maxDimensionPx: Int = 4800
    ): Bitmap {
        val cap = maxDimensionPx.coerceIn(1024, 4800)
        val targetW = (source.width * scale.multiplier).coerceIn(1, cap)
        val targetH = (source.height * scale.multiplier).coerceIn(1, cap)
        val result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        if (format == ExportFormat.JPEG) {
            canvas.drawColor(Color.WHITE)
        }
        val destRect = android.graphics.Rect(0, 0, targetW, targetH)
        canvas.drawBitmap(source, null, destRect, Paint(Paint.FILTER_BITMAP_FLAG))

        if (annotations.isNotEmpty()) {
            val layerCount = canvas.saveLayer(0f, 0f, targetW.toFloat(), targetH.toFloat(), null)
            val minDim = minOf(targetW, targetH).toFloat()
            val highlighters = annotations.filter { !it.isEraser && it.toolType == AnnotationToolType.HIGHLIGHTER }
            val foreground = annotations.filter { it.isEraser || it.toolType != AnnotationToolType.HIGHLIGHTER }

            fun drawStroke(stroke: AnnotationStroke) {
                if (stroke.points.isEmpty()) return
                val isHighlighter = !stroke.isEraser && stroke.toolType == AnnotationToolType.HIGHLIGHTER
                val baseSw = (stroke.strokeWidthNorm * minDim).coerceAtLeast(2f)
                val sw = if (isHighlighter) baseSw * 2.8f else baseSw
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = sw
                    if (stroke.isEraser) {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    } else {
                        color = stroke.colorArgb
                        if (isHighlighter) {
                            alpha = 87
                        }
                    }
                }

                val pts = stroke.points
                if (pts.size == 1) {
                    val p0 = pts[0]
                    canvas.drawPoint(p0.first * targetW, p0.second * targetH, paint)
                    return
                }

                when (if (stroke.isEraser) AnnotationToolType.PEN else stroke.toolType) {
                    AnnotationToolType.LINE -> {
                        val p0 = pts.first()
                        val p1 = pts.last()
                        canvas.drawLine(p0.first * targetW, p0.second * targetH, p1.first * targetW, p1.second * targetH, paint)
                    }
                    AnnotationToolType.ARROW -> {
                        val sx = pts.first().first * targetW
                        val sy = pts.first().second * targetH
                        val ex = pts.last().first * targetW
                        val ey = pts.last().second * targetH
                        canvas.drawLine(sx, sy, ex, ey, paint)
                        val segLen = hypot((ex - sx).toDouble(), (ey - sy).toDouble()).toFloat()
                        if (segLen > 4f) {
                            val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                            val headLen = minOf(segLen * 0.42f, maxOf(sw * 4.2f, minDim * 0.015f))
                            val wingRad = Math.toRadians(28.0)
                            val x1 = ex - headLen * cos(angle - wingRad).toFloat()
                            val y1 = ey - headLen * sin(angle - wingRad).toFloat()
                            val x2 = ex - headLen * cos(angle + wingRad).toFloat()
                            val y2 = ey - headLen * sin(angle + wingRad).toFloat()
                            val headPath = Path().apply {
                                moveTo(x1, y1)
                                lineTo(ex, ey)
                                lineTo(x2, y2)
                            }
                            canvas.drawPath(headPath, paint)
                        }
                    }
                    AnnotationToolType.PEN, AnnotationToolType.HIGHLIGHTER -> {
                        val path = Path().apply {
                            val p0 = pts[0]
                            moveTo(p0.first * targetW, p0.second * targetH)
                            if (pts.size == 2) {
                                lineTo(pts[1].first * targetW, pts[1].second * targetH)
                            } else {
                                for (i in 1 until pts.size - 1) {
                                    val x1 = pts[i].first * targetW
                                    val y1 = pts[i].second * targetH
                                    val x2 = pts[i + 1].first * targetW
                                    val y2 = pts[i + 1].second * targetH
                                    quadTo(x1, y1, (x1 + x2) * 0.5f, (y1 + y2) * 0.5f)
                                }
                                val last = pts.last()
                                lineTo(last.first * targetW, last.second * targetH)
                            }
                        }
                        canvas.drawPath(path, paint)
                    }
                }
            }

            for (stroke in highlighters) drawStroke(stroke)
            for (stroke in foreground) drawStroke(stroke)
            canvas.restoreToCount(layerCount)
        }
        return result
    }

    fun exportImage(
        context: Context,
        bitmap: Bitmap,
        baseFileName: String,
        format: ExportFormat = ExportFormat.PNG
    ): ExportResult {
        val cleanBase = sanitizeBaseName(baseFileName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputName = "${cleanBase}_$stamp.${format.ext}"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStore(context, bitmap, outputName, format)
        } else {
            exportLegacy(context, bitmap, outputName, format)
        }
    }

    fun exportPdf(
        context: Context,
        bitmap: Bitmap,
        baseFileName: String
    ): ExportResult {
        val cleanBase = sanitizeBaseName(baseFileName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outputName = "${cleanBase}_$stamp.pdf"

        val pdf = PdfDocument()
        return try {
            val pageW = bitmap.width.coerceIn(1, 4800)
            val pageH = bitmap.height.coerceIn(1, 4800)
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val page = pdf.startPage(pageInfo)
            page.canvas.drawColor(Color.WHITE)
            page.canvas.drawBitmap(bitmap, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
            pdf.finishPage(page)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relativeDir = "${Environment.DIRECTORY_DOCUMENTS}/DesignViewer"
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Files.FileColumns.DISPLAY_NAME, outputName)
                    put(MediaStore.Files.FileColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.Files.FileColumns.RELATIVE_PATH, relativeDir)
                    put(MediaStore.Files.FileColumns.IS_PENDING, 1)
                }
                val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val uri = resolver.insert(collection, values)
                    ?: return ExportResult(false, "", "Failed to create PDF MediaStore entry")
                try {
                    resolver.openOutputStream(uri)?.use { stream ->
                        pdf.writeTo(stream)
                    } ?: throw IllegalStateException("Unable to open PDF output stream")
                    val update = ContentValues().apply { put(MediaStore.Files.FileColumns.IS_PENDING, 0) }
                    resolver.update(uri, update, null, null)
                    ExportResult(true, "Documents/DesignViewer/$outputName")
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    ExportResult(false, "", e.message ?: "PDF export failed")
                }
            } else {
                @Suppress("DEPRECATION")
                val publicDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                    "DesignViewer"
                )
                val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                    publicDir
                } else {
                    File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "DesignViewer").apply { mkdirs() }
                }
                val outFile = File(targetDir, outputName)
                FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("application/pdf"), null)
                ExportResult(true, outFile.absolutePath)
            }
        } catch (e: Exception) {
            ExportResult(false, "", e.message ?: "PDF export failed")
        } finally {
            pdf.close()
        }
    }

    fun exportForShare(
        context: Context,
        bitmap: Bitmap,
        baseFileName: String,
        format: ExportFormat = ExportFormat.PNG
    ): Uri {
        val cleanBase = sanitizeBaseName(baseFileName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val shareDir = File(context.cacheDir, "shared_exports").apply { mkdirs() }
        // Clean old share files
        shareDir.listFiles()?.forEach { it.delete() }
        val outFile = File(shareDir, "${cleanBase}_$stamp.${format.ext}")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(format.compressFormat, 95, fos)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    private fun sanitizeBaseName(baseFileName: String): String {
        return baseFileName
            .substringBeforeLast('.')
            .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            .ifBlank { "design_export" }
    }

    private fun exportViaMediaStore(
        context: Context,
        bitmap: Bitmap,
        outputName: String,
        format: ExportFormat
    ): ExportResult {
        val relativeDir = "${Environment.DIRECTORY_PICTURES}/DesignViewer"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, outputName)
            put(MediaStore.Images.Media.MIME_TYPE, format.mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, relativeDir)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return ExportResult(false, "", "Failed to create MediaStore entry")

        return try {
            resolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(format.compressFormat, 95, stream)) {
                    throw IllegalStateException("Bitmap compression returned false")
                }
            } ?: throw IllegalStateException("Unable to open output stream for $uri")

            val update = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, update, null, null)
            ExportResult(true, "Pictures/DesignViewer/$outputName")
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            ExportResult(false, "", e.message ?: "Export failed")
        }
    }

    @Suppress("DEPRECATION")
    private fun exportLegacy(
        context: Context,
        bitmap: Bitmap,
        outputName: String,
        format: ExportFormat
    ): ExportResult {
        return try {
            val publicDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "DesignViewer"
            )
            val targetDir = if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "DesignViewer").apply {
                    mkdirs()
                }
            }
            val outFile = File(targetDir, outputName)
            FileOutputStream(outFile).use { fos ->
                if (!bitmap.compress(format.compressFormat, 95, fos)) {
                    throw IllegalStateException("Bitmap compression returned false")
                }
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf(format.mime), null)
            ExportResult(true, outFile.absolutePath)
        } catch (e: Exception) {
            ExportResult(false, "", e.message ?: "Export failed")
        }
    }
}
