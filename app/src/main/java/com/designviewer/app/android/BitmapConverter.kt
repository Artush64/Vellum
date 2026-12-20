package com.designviewer.app.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.designviewer.app.model.IdmlDocument
import com.designviewer.app.model.IdmlTextFrame
import com.designviewer.app.parser.RawImage

object BitmapConverter {

    fun toBitmap(rawImage: RawImage): Bitmap {
        val bitmap = Bitmap.createBitmap(rawImage.width, rawImage.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(rawImage.argbPixels, 0, rawImage.width, 0, 0, rawImage.width, rawImage.height)
        return bitmap
    }

    /**
     * Renders an IDML text summary card bitmap so "Export PNG" also supports .idml views cleanly.
     */
    fun renderIdmlSummaryBitmap(
        fileName: String,
        document: IdmlDocument,
        frames: List<IdmlTextFrame>
    ): Bitmap {
        val width = 1600
        val padding = 64
        val contentWidth = width - padding * 2

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F2F5FA")
            textSize = 44f
            isFakeBoldText = true
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9AA4B5")
            textSize = 26f
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4F8CFF")
            textSize = 26f
            isFakeBoldText = true
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3E8F0")
            textSize = 28f
        }

        val frameLayouts = frames.map { frame ->
            val header = "${frame.spreadLabel} · ${frame.pageLabel} · Story ${frame.storyId}"
            val bodyLayout = StaticLayout.Builder
                .obtain(frame.text, 0, frame.text.length, bodyPaint, contentWidth - 48)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(6f, 1.15f)
                .build()
            Pair(header, bodyLayout)
        }

        val estimatedHeight = (240 + frameLayouts.sumOf { it.second.height + 110 }).coerceIn(900, 4800)
        val bitmap = Bitmap.createBitmap(width, estimatedHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#121418"))

        var y = 80f
        canvas.drawText(document.metadata.title ?: fileName, padding.toFloat(), y, titlePaint)
        y += 46f
        val metaLine = "${document.metadata.spreadCount} Spreads · ${document.metadata.pageCount} Pages · ${document.textFrames.size} Text Frames"
        canvas.drawText(metaLine, padding.toFloat(), y, metaPaint)
        y += 56f

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1B1F26") }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B3240")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        for ((header, bodyLayout) in frameLayouts) {
            val cardHeight = 76f + bodyLayout.height + 24f
            if (y + cardHeight > estimatedHeight - 40f) break
            canvas.drawRoundRect(
                padding.toFloat(),
                y,
                (width - padding).toFloat(),
                y + cardHeight,
                16f,
                16f,
                cardPaint
            )
            canvas.drawRoundRect(
                padding.toFloat(),
                y,
                (width - padding).toFloat(),
                y + cardHeight,
                16f,
                16f,
                borderPaint
            )
            canvas.drawText(header, (padding + 24).toFloat(), y + 42f, headerPaint)
            canvas.save()
            canvas.translate((padding + 24).toFloat(), y + 64f)
            bodyLayout.draw(canvas)
            canvas.restore()
            y += cardHeight + 24f
        }

        return bitmap
    }
}
