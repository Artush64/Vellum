package com.designviewer.app

import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.designviewer.app.android.AiPdfRenderer
import com.designviewer.app.ui.components.PointerInputUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class Wave4AndroidReliabilityTest {

    @Test
    fun stylusPointerAtIndex1_isNotRejectedWhenPalmAtIndex0() {
        val now = SystemClock.uptimeMillis()
        val p0Props = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
        val p1Props = MotionEvent.PointerProperties().apply {
            id = 1
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val p0Coords = MotionEvent.PointerCoords().apply {
            x = 200f
            y = 400f
            touchMajor = 180f // large palm contact (> 112px on 320dpi)
        }
        val p1Coords = MotionEvent.PointerCoords().apply {
            x = 500f
            y = 300f
            touchMajor = 4f
        }

        val palmOnly = MotionEvent.obtain(
            now, now, MotionEvent.ACTION_DOWN, 1,
            arrayOf(p0Props), arrayOf(p0Coords),
            0, 0, 1f, 1f, 0, 0, 0, 0
        )
        try {
            assertTrue(
                "Large finger contact without stylus must be rejected as palm",
                PointerInputUtils.isHardwarePalmEvent(palmOnly, palmMajorPx = 112f)
            )
        } finally {
            palmOnly.recycle()
        }

        val palmThenStylus = MotionEvent.obtain(
            now, now, MotionEvent.ACTION_POINTER_DOWN, 2,
            arrayOf(p0Props, p1Props), arrayOf(p0Coords, p1Coords),
            0, 0, 1f, 1f, 0, 0, 0, 0
        )
        try {
            assertFalse(
                "Event with stylus at index 1 must NOT be rejected even when palm is at index 0",
                PointerInputUtils.isHardwarePalmEvent(palmThenStylus, palmMajorPx = 112f)
            )
        } finally {
            palmThenStylus.recycle()
        }
    }

    @Test
    fun multiPagePdfRenderer_switchesPagesAndRecyclesCleanly() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val tmpPdf = File.createTempFile("wave4_multipage_", ".pdf", ctx.cacheDir)
        try {
            val doc = PdfDocument()
            for (p in 1..3) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(612, 792, p).create())
                page.canvas.drawColor(if (p % 2 == 0) Color.LTGRAY else Color.WHITE)
                doc.finishPage(page)
            }
            FileOutputStream(tmpPdf).use { doc.writeTo(it) }
            doc.close()

            AiPdfRenderer(tmpPdf, deleteFileOnClose = false).use { renderer ->
                assertEquals(3, renderer.pageCount)
                for (i in 0 until renderer.pageCount) {
                    val bmp = renderer.renderPage(i, targetMaxDimPx = 1024)
                    assertTrue(bmp.width > 0 && bmp.height > 0)
                    bmp.recycle()
                }
            }
        } finally {
            tmpPdf.delete()
        }
    }
}
