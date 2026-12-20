package com.designviewer.app.android

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.designviewer.app.model.DocumentReviewBundle
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates offline CSV quantity schedules and multi-page printable PDF review reports
 * combining saved measurements, takeoff counts, review issue pins, and optional drawing sheet snapshot.
 */
object ReviewReportExporter {

    fun formatCsvSchedule(documentName: String, bundle: DocumentReviewBundle): String {
        val sb = StringBuilder()
        sb.appendLine("Section,Index/Page,Category,Name/Title,Primary Value,Perimeter/Extra,Scale/Status,Coordinates/Notes")

        for (m in bundle.measurements) {
            val scale = m.calibrationRatio?.let { "1:$it (${m.calibrationUnit})" } ?: m.calibrationUnit
            sb.appendLine(
                listOf(
                    "Measurement",
                    "P${m.pageIndex + 1}",
                    m.category,
                    m.name,
                    m.valueText,
                    m.perimeterText ?: "",
                    scale,
                    "${m.points.size} pts"
                ).joinToString(",") { csvCell(it) }
            )
        }

        val countByCategory = bundle.takeoffMarkers.groupingBy { it.categoryId }.eachCount()
        for ((catId, count) in countByCategory) {
            val catLabel = bundle.takeoffCategories.firstOrNull { it.id == catId }?.label ?: catId
            sb.appendLine(
                listOf(
                    "Takeoff Total",
                    "All",
                    catLabel,
                    "$catLabel count",
                    count.toString(),
                    "items",
                    "",
                    documentName
                ).joinToString(",") { csvCell(it) }
            )
        }

        for (pin in bundle.issuePins) {
            val gps = if (pin.lat != null && pin.lon != null) {
                String.format(Locale.US, "%.5f, %.5f", pin.lat, pin.lon)
            } else {
                String.format(Locale.US, "sheet (%.2f, %.2f)", pin.xNorm, pin.yNorm)
            }
            sb.appendLine(
                listOf(
                    "Review Pin",
                    "P${pin.pageIndex + 1} #${pin.number}",
                    pin.category.name,
                    pin.title,
                    pin.status.name,
                    pin.priority.name,
                    gps,
                    pin.description
                ).joinToString(",") { csvCell(it) }
            )
        }

        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val clean = raw.replace("\r", " ").replace("\n", " ")
        return if (clean.any { it == ',' || it == '"' }) {
            "\"" + clean.replace("\"", "\"\"") + "\""
        } else {
            clean
        }
    }

    fun exportCsv(
        context: Context,
        baseFileName: String,
        bundle: DocumentReviewBundle
    ): ExportResult {
        val cleanBase = sanitizeBase(baseFileName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${cleanBase}_schedule_$stamp.csv"
        val csvBytes = formatCsvSchedule(baseFileName, bundle).toByteArray(Charsets.UTF_8)

        return writeBytesToDocuments(context, fileName, "text/csv", csvBytes)
    }

    fun buildPdfBytes(
        documentName: String,
        bundle: DocumentReviewBundle,
        previewBitmap: Bitmap? = null
    ): ByteArray {
        val pdf = PdfDocument()
        val pageW = 595 // A4 @ 72 dpi
        val pageH = 842
        val margin = 36f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 27, 32)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(47, 98, 214)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 44, 52)
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 108, 120)
            textSize = 9f
        }
        val rulePaint = Paint().apply {
            color = Color.rgb(220, 224, 230)
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas
        var y = margin + 12f

        fun newPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            canvas = page.canvas
            y = margin + 12f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageH - margin) newPage()
        }

        canvas.drawText("DesignViewer Review Report", margin, y, titlePaint)
        y += 18f
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        canvas.drawText("$documentName  ·  $dateStr  ·  ID: ${bundle.docId.take(12)}", margin, y, mutedPaint)
        y += 12f
        canvas.drawLine(margin, y, pageW - margin, y, rulePaint)
        y += 20f

        if (previewBitmap != null && !previewBitmap.isRecycled) {
            val maxImgW = pageW - margin * 2f
            val maxImgH = 220f
            val scale = minOf(maxImgW / previewBitmap.width, maxImgH / previewBitmap.height)
            val dw = (previewBitmap.width * scale).toInt()
            val dh = (previewBitmap.height * scale).toInt()
            canvas.drawBitmap(
                previewBitmap,
                null,
                Rect(margin.toInt(), y.toInt(), margin.toInt() + dw, y.toInt() + dh),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            y += dh + 18f
        }

        // Measurements Table
        ensureSpace(48f)
        canvas.drawText("Saved Measurements (${bundle.measurements.size})", margin, y, headerPaint)
        y += 16f
        if (bundle.measurements.isEmpty()) {
            canvas.drawText("No saved measurements recorded.", margin, y, mutedPaint)
            y += 16f
        } else {
            for (m in bundle.measurements) {
                ensureSpace(22f)
                val line = "P${m.pageIndex + 1} · [${m.category}] ${m.name} — ${m.valueText}" +
                    (m.perimeterText?.let { " ($it)" } ?: "")
                canvas.drawText(line.take(92), margin, y, bodyPaint)
                y += 14f
            }
            y += 8f
        }

        // Takeoff Counts
        ensureSpace(44f)
        canvas.drawText("Symbol Takeoffs (${bundle.takeoffMarkers.size} markers)", margin, y, headerPaint)
        y += 16f
        val counts = bundle.takeoffMarkers.groupingBy { it.categoryId }.eachCount()
        if (counts.isEmpty()) {
            canvas.drawText("No takeoff counts placed.", margin, y, mutedPaint)
            y += 16f
        } else {
            counts.forEach { (catId, cnt) ->
                ensureSpace(18f)
                val catName = bundle.takeoffCategories.firstOrNull { it.id == catId }?.label ?: catId
                canvas.drawText("$catName: $cnt", margin, y, bodyPaint)
                y += 14f
            }
            y += 8f
        }

        // Review Issue Pins
        ensureSpace(48f)
        canvas.drawText("Review Pins (${bundle.issuePins.size})", margin, y, headerPaint)
        y += 16f
        if (bundle.issuePins.isEmpty()) {
            canvas.drawText("No review pins placed.", margin, y, mutedPaint)
        } else {
            for (pin in bundle.issuePins) {
                ensureSpace(36f)
                canvas.drawText(
                    "#${pin.number} [P${pin.pageIndex + 1}] ${pin.title} · ${pin.category.name} · ${pin.status.name}",
                    margin,
                    y,
                    bodyPaint
                )
                y += 13f
                if (pin.description.isNotBlank()) {
                    canvas.drawText(pin.description.take(96), margin + 12f, y, mutedPaint)
                    y += 13f
                }
                if (pin.lat != null && pin.lon != null) {
                    canvas.drawText(
                        String.format(Locale.US, "GPS: %.5f, %.5f", pin.lat, pin.lon),
                        margin + 12f,
                        y,
                        mutedPaint
                    )
                    y += 13f
                }
                y += 4f
            }
        }

        pdf.finishPage(page)
        val baos = java.io.ByteArrayOutputStream()
        pdf.writeTo(baos)
        pdf.close()
        return baos.toByteArray()
    }

    fun exportPdfReport(
        context: Context,
        baseFileName: String,
        bundle: DocumentReviewBundle,
        previewBitmap: Bitmap? = null
    ): ExportResult {
        val cleanBase = sanitizeBase(baseFileName)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${cleanBase}_report_$stamp.pdf"
        val pdfBytes = buildPdfBytes(baseFileName, bundle, previewBitmap)
        return writeBytesToDocuments(context, fileName, "application/pdf", pdfBytes)
    }

    private fun writeBytesToDocuments(
        context: Context,
        outputName: String,
        mime: String,
        bytes: ByteArray
    ): ExportResult {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relativeDir = "${Environment.DIRECTORY_DOCUMENTS}/DesignViewer"
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, outputName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri("external")
                val itemUri = resolver.insert(collection, values)
                    ?: return ExportResult(false, "", "MediaStore insert failed")
                resolver.openOutputStream(itemUri)?.use { it.write(bytes) }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                ExportResult(true, "$relativeDir/$outputName")
            } else {
                @Suppress("DEPRECATION")
                val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                val dir = File(docs, "DesignViewer").apply { mkdirs() }
                val out = File(dir, outputName)
                FileOutputStream(out).use { it.write(bytes) }
                ExportResult(true, out.absolutePath)
            }
        } catch (t: Throwable) {
            ExportResult(false, "", t.message ?: "Export failed")
        }
    }

    private fun sanitizeBase(raw: String): String {
        val noExt = raw.substringBeforeLast('.')
        return noExt.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "DesignViewer" }
    }
}
