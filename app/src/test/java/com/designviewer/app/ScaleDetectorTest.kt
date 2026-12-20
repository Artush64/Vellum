package com.designviewer.app

import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ScaleDetector
import com.designviewer.app.model.ToolMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ScaleDetectorTest {

    @Test
    fun isotropicLengthMatchesIdenticalPhysicalLengthsHorizontallyAndVertically() {
        // 2:1 landscape map (e.g. 2000x1000 px)
        val aspect = 2.0f
        // Horizontal 500 px = 0.25 of width
        val hLine = MeasureLine(0.1f to 0.5f, 0.35f to 0.5f)
        // Vertical 500 px = 0.50 of height
        val vLine = MeasureLine(0.5f to 0.1f, 0.5f to 0.6f)

        assertEquals(0.25f, hLine.isotropicLength(aspect), 1e-4f)
        assertEquals(0.25f, vLine.isotropicLength(aspect), 1e-4f)
    }

    @Test
    fun calibrationFromRatioComputesExactMetersOnA3Landscape() {
        // A3 landscape = 420 mm x 297 mm -> widthPt = 420 * 72 / 25.4 = 1190.5512 pt
        val a3WidthPt = 420f * 72f / 25.4f
        val a3Aspect = 420f / 297f
        val cal = ToolMath.calibrationFromRatio(a3WidthPt, 500)
        assertNotNull(cal)
        assertEquals(500, cal!!.scaleRatio)

        // Full sheet width at 1:500 is 420 mm * 500 = 210 m -> half width is 105 m
        val halfWidth = MeasureLine(0.25f to 0.5f, 0.75f to 0.5f)
        assertEquals("105 m", ToolMath.formatDistance(halfWidth, cal, MeasureUnit.M, AppLanguage.NL, a3Aspect))

        // Vertical 100 mm on A3 (100/297 of height) at 1:500 = 50 m
        val vert100mm = MeasureLine(0.5f to 0.1f, 0.5f to (0.1f + 100f / 297f))
        assertEquals("50 m", ToolMath.formatDistance(vert100mm, cal, MeasureUnit.M, AppLanguage.NL, a3Aspect))
    }

    @Test
    fun extractsScaleRatiosAndIgnoresTimestampsOrAspectRatios() {
        assertEquals(500, ScaleDetector.extractScaleRatioFromTexts(listOf("Kader", "Schaal 1:500")))
        assertEquals(1000, ScaleDetector.extractScaleRatioFromTexts(listOf("Scale: 1 : 1.000")))
        assertEquals(2500, ScaleDetector.extractScaleRatioFromTexts(listOf("Masterplan 1:2500")))
        assertNull(ScaleDetector.extractScaleRatioFromTexts(listOf("Exported at 12:30 on 16:9 display")))

        val seqMeters = ScaleDetector.extractScaleBarValueFromTexts(listOf("0  25  50  100 m"))
        assertNotNull(seqMeters)
        assertEquals(100f, seqMeters!!.first, 0.01f)
        assertEquals(MeasureUnit.M, seqMeters.second)

        val seqKm = ScaleDetector.extractScaleBarValueFromTexts(listOf("0 1 2 km"))
        assertNotNull(seqKm)
        assertEquals(2000f, seqKm!!.first, 0.01f)
        assertEquals(MeasureUnit.M, seqKm.second)
    }

    @Test
    fun detectsAlternatingBlackWhiteScaleBarInBottomLeftCorner() {
        val w = 1000
        val h = 700
        val pixels = IntArray(w * h) { 0xFFF2F3F5.toInt() } // light map background

        // Add some random colored map features (roads, water, parks) so image isn't blank
        fillRect(pixels, w, h, 200, 100, 700, 480, 0xFFBFD7EA.toInt())
        fillRect(pixels, w, h, 350, 160, 520, 390, 0xFFD9C5B2.toInt())

        // Draw classic 4-segment alternating scale bar in bottom-left: x = 80..280, y = 620..632 (4 x 50px)
        val barLeft = 80
        val barTop = 620
        val barH = 12
        val segW = 50
        // Thin dark outer border
        fillRect(pixels, w, h, barLeft - 1, barTop - 1, barLeft + segW * 4 + 1, barTop + barH + 1, 0xFF111111.toInt())
        for (s in 0 until 4) {
            val color = if (s % 2 == 0) 0xFF141414.toInt() else 0xFFFFFFFF.toInt()
            fillRect(pixels, w, h, barLeft + s * segW, barTop, barLeft + (s + 1) * segW, barTop + barH, color)
        }

        val detected = ScaleDetector.detectVisualScaleBar(pixels, w, h)
        assertNotNull("Expected alternating scale bar to be detected", detected)
        assertEquals("alternating", detected!!.kind)
        val detectedLeft = detected.startNorm.first * w
        val detectedRight = detected.endNorm.first * w
        assertTrue("Left X $detectedLeft should be near $barLeft", abs(detectedLeft - barLeft) <= 4f)
        assertTrue("Right X $detectedRight should be near ${barLeft + segW * 4}", abs(detectedRight - (barLeft + segW * 4)) <= 4f)
    }

    @Test
    fun detectsSubdividedGisScaleBarInBottomRightCorner() {
        val w = 1000
        val h = 700
        val pixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }

        // GIS scale bar: [25px dark][25px light][50px dark][50px light][50px dark] -> total 200px
        val barLeft = 720
        val barTop = 630
        val barH = 10
        val segWidths = listOf(25, 25, 50, 50, 50)
        var cx = barLeft
        fillRect(pixels, w, h, barLeft - 1, barTop - 1, barLeft + 201, barTop + barH + 1, 0xFF181818.toInt())
        segWidths.forEachIndexed { idx, sw ->
            val col = if (idx % 2 == 0) 0xFF181818.toInt() else 0xFFFFFFFF.toInt()
            fillRect(pixels, w, h, cx, barTop, cx + sw, barTop + barH, col)
            cx += sw
        }

        val detected = ScaleDetector.detectVisualScaleBar(pixels, w, h)
        assertNotNull("Expected subdivided GIS scale bar to be detected", detected)
        val detectedLeft = detected!!.startNorm.first * w
        val detectedRight = detected.endNorm.first * w
        assertTrue("Left X $detectedLeft near $barLeft", abs(detectedLeft - barLeft) <= 4f)
        assertTrue("Right X $detectedRight near ${barLeft + 200}", abs(detectedRight - (barLeft + 200)) <= 4f)
    }

    @Test
    fun detectsTickedBaselineScaleBar() {
        val w = 1000
        val h = 700
        val pixels = IntArray(w * h) { 0xFFFFFFFF.toInt() }

        // Horizontal baseline x = 100..300 at y = 640 with 5 vertical ticks rising 10px
        val barLeft = 100
        val barRight = 300
        val baseY = 640
        fillRect(pixels, w, h, barLeft, baseY, barRight + 1, baseY + 2, 0xFF111111.toInt())
        for (i in 0..4) {
            val tx = barLeft + i * 50
            fillRect(pixels, w, h, tx, baseY - 10, tx + 2, baseY + 1, 0xFF111111.toInt())
        }

        val detected = ScaleDetector.detectVisualScaleBar(pixels, w, h)
        assertNotNull("Expected ticked scale bar to be detected", detected)
        assertEquals("ticked", detected!!.kind)
        val detectedLeft = detected.startNorm.first * w
        val detectedRight = detected.endNorm.first * w
        assertTrue("Left X $detectedLeft near $barLeft", abs(detectedLeft - barLeft) <= 4f)
        assertTrue("Right X $detectedRight near $barRight", abs(detectedRight - barRight) <= 4f)
    }

    private fun fillRect(pixels: IntArray, w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int, argb: Int) {
        val lx = x0.coerceIn(0, w)
        val rx = x1.coerceIn(0, w)
        val ty = y0.coerceIn(0, h)
        val by = y1.coerceIn(0, h)
        for (y in ty until by) {
            val row = y * w
            for (x in lx until rx) {
                pixels[row + x] = argb
            }
        }
    }
}
