package com.designviewer.app

import com.designviewer.app.model.ScaleDetector
import com.designviewer.app.model.ToolMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class JpegScaleAndLoupeRegressionTest {

    private fun makeWhiteCanvas(w: Int, h: Int): IntArray = IntArray(w * h) { 0xFFFFFFFF.toInt() }

    private fun fillRect(px: IntArray, w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int, color: Int) {
        val sx = x0.coerceIn(0, w)
        val ex = x1.coerceIn(0, w)
        val sy = y0.coerceIn(0, h)
        val ey = y1.coerceIn(0, h)
        for (y in sy until ey) {
            val off = y * w
            for (x in sx until ex) {
                px[off + x] = color
            }
        }
    }

    @Test
    fun steppedTwoSegmentBarInBottomRightIsDetectedOverInteriorColumns() {
        val w = 1582
        val h = 642
        val px = makeWhiteCanvas(w, h)
        val black = 0xFF000000.toInt()

        // Interior colonnade distractor (repeating dark/light vertical bars)
        for (i in 0 until 8) {
            val cx = 420 + i * 24
            fillRect(px, w, h, cx, 360, cx + 10, 400, black)
        }

        // Stepped 2-segment architectural scale bar (0 — 5 ■■ 10) at bottom-right
        fillRect(px, w, h, 1360, 572, 1406, 573, black) // thin 1px left half
        fillRect(px, w, h, 1406, 569, 1454, 572, black) // 3px filled right half

        val detected = ScaleDetector.detectVisualScaleBar(px, w, h)
        assertNotNull("Expected stepped 2-segment scale bar to be detected", detected)
        val bar = detected!!
        assertEquals("stepped", bar.kind)
        assertEquals(2, bar.segmentCount)
        assertEquals(1360f / w, bar.startNorm.first, 0.01f)
        assertEquals(1454f / w, bar.endNorm.first, 0.01f)
        assertEquals(570.5f / h, bar.startNorm.second, 0.015f)
    }

    @Test
    fun reversedSteppedTwoSegmentBarInBottomLeftIsDetected() {
        val w = 1600
        val h = 900
        val px = makeWhiteCanvas(w, h)
        val black = 0xFF000000.toInt()

        // Reversed: filled left half, thin right half
        fillRect(px, w, h, 120, 790, 180, 794, black)
        fillRect(px, w, h, 180, 793, 240, 794, black)

        val detected = ScaleDetector.detectVisualScaleBar(px, w, h)
        assertNotNull("Expected reversed stepped bar to be detected", detected)
        val bar = detected!!
        assertEquals("stepped", bar.kind)
        assertEquals(120f / w, bar.startNorm.first, 0.01f)
        assertEquals(240f / w, bar.endNorm.first, 0.01f)
    }

    @Test
    fun realOodiLongSectionImageDetectsActualScaleBar() {
        val oodiFile = File(
            """C:\Users\artus\Desktop\OneDrive - Universiteit Antwerpen\Bachelor Architectuur\Tweede bachelor\1ste semester\Beeldvaardigheden\CAD\Oefeningen & opdrachten\Opdracht 2\Onderzoeksmateriaal\Oodi_long_section_1_no_text_1-200.jpg"""
        )
        if (!oodiFile.exists()) return

        // Android's compile classpath hides javax.imageio; invoke JDK ImageIO reflectively at test runtime
        val imageIo = runCatching { Class.forName("javax.imageio.ImageIO") }.getOrNull() ?: return
        val readMethod = imageIo.getMethod("read", File::class.java)
        val img = readMethod.invoke(null, oodiFile)
        assertNotNull("ImageIO should decode Oodi JPEG", img)
        val imgClass = img!!.javaClass
        val w = imgClass.getMethod("getWidth").invoke(img) as Int
        val h = imgClass.getMethod("getHeight").invoke(img) as Int
        val pixels = IntArray(w * h)
        val getRgb = imgClass.getMethod(
            "getRGB",
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            IntArray::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        )
        getRgb.invoke(img, 0, 0, w, h, pixels, 0, w)

        val detected = ScaleDetector.detectVisualScaleBar(pixels, w, h)
        assertNotNull("Expected Oodi scale bar to be detected", detected)
        val bar = detected!!
        // Actual Oodi 0-5-10 scale bar sits around x=1360..1453, y=569..572
        assertEquals("stepped", bar.kind)
        assertEquals(1360f / w, bar.startNorm.first, 0.012f)
        assertEquals(1454f / w, bar.endNorm.first, 0.012f)
        assertTrue("Expected bar near y=570/642 (~0.888), got ${bar.startNorm.second}",
            abs(bar.startNorm.second - (570.5f / h)) < 0.015f)
    }

    @Test
    fun existingAlternatingAndTickedBarsRemainDetected() {
        val w = 1000
        val h = 700
        val black = 0xFF101010.toInt()

        // Alternating segmented bar
        val altPx = makeWhiteCanvas(w, h)
        for (s in 0 until 4) {
            if (s % 2 == 0) {
                fillRect(altPx, w, h, 700 + s * 40, 620, 740 + s * 40, 630, black)
            }
        }
        fillRect(altPx, w, h, 700, 620, 860, 621, black)
        fillRect(altPx, w, h, 700, 629, 860, 630, black)
        val altBar = ScaleDetector.detectVisualScaleBar(altPx, w, h)
        assertNotNull("Alternating bar should still be detected", altBar)
        assertEquals("alternating", altBar!!.kind)

        // Ticked baseline bar
        val tickPx = makeWhiteCanvas(w, h)
        fillRect(tickPx, w, h, 100, 620, 261, 622, black)
        for (t in 0..4) {
            val tx = 100 + t * 40
            fillRect(tickPx, w, h, tx, 610, tx + 2, 622, black)
        }
        val tickBar = ScaleDetector.detectVisualScaleBar(tickPx, w, h)
        assertNotNull("Ticked bar should still be detected", tickBar)
        assertEquals("ticked", tickBar!!.kind)
    }

    @Test
    fun loupeMappingIsIsotropicAndTracksPointerEvenNearEdges() {
        val bmpW = 1582
        val bmpH = 642
        val artW = 1200f
        val artH = artW * (bmpH.toFloat() / bmpW.toFloat())
        val loupeR = 116f
        val cx = 500f
        val cy = 300f

        // Center: crop is square (isotropic) and 2.5x magnified relative to screen artSize
        val mid = ToolMath.computeLoupeMapping(
            normX = 0.5f, normY = 0.5f,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            artWidthPx = artW, artHeightPx = artH,
            zoomScale = 1f,
            loupeCenterX = cx, loupeCenterY = cy,
            loupeRadiusPx = loupeR,
            magnification = 2.5f
        )
        assertNotNull(mid)
        assertTrue("Expected square crop, got ${mid!!.srcWidth}x${mid.srcHeight}",
            abs(mid.srcWidth - mid.srcHeight) <= 1)
        // Expected cropPx = (232 / 2.5) * (1582 / 1200) = ~122 px (NOT 40% of 1582 = 633 px!)
        assertEquals(122, mid.srcWidth.coerceIn(120, 124))

        // Near right edge (normX = 0.98 -> old code froze at x=0.80!): crosshair must still map to normX*bmpW
        val edgeA = ToolMath.computeLoupeMapping(
            normX = 0.95f, normY = 0.5f,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            artWidthPx = artW, artHeightPx = artH,
            zoomScale = 1f,
            loupeCenterX = cx, loupeCenterY = cy,
            loupeRadiusPx = loupeR,
            magnification = 2.5f
        )!!
        val edgeB = ToolMath.computeLoupeMapping(
            normX = 0.98f, normY = 0.5f,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            artWidthPx = artW, artHeightPx = artH,
            zoomScale = 1f,
            loupeCenterX = cx, loupeCenterY = cy,
            loupeRadiusPx = loupeR,
            magnification = 2.5f
        )!!
        assertTrue("Loupe preview must keep moving near right edge",
            edgeB.srcLeft > edgeA.srcLeft || edgeB.dstWidth < edgeA.dstWidth)

        // Check image pixel under crosshair (cx) for edgeB
        val mappedSrcXAtCrosshair = edgeB.srcLeft + ((cx - edgeB.dstLeft) / edgeB.dstWidth.toFloat()) * edgeB.srcWidth
        assertEquals(0.98f * bmpW, mappedSrcXAtCrosshair, 2.0f)

        // Zoomed (scale = 3.0) shrinks source crop by ~3x
        val zoomed = ToolMath.computeLoupeMapping(
            normX = 0.5f, normY = 0.5f,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            artWidthPx = artW, artHeightPx = artH,
            zoomScale = 3.0f,
            loupeCenterX = cx, loupeCenterY = cy,
            loupeRadiusPx = loupeR,
            magnification = 2.5f
        )!!
        assertTrue("Zoomed crop (${zoomed.srcWidth}) should be ~1/3 of unzoomed (${mid.srcWidth})",
            zoomed.srcWidth in 38..44)
    }

    @Test
    fun loupeMappingWorksForPortraitPdfAspectRatio() {
        val bmpW = 1000
        val bmpH = 1414
        val artW = 800f
        val artH = artW * (bmpH.toFloat() / bmpW.toFloat())
        val m = ToolMath.computeLoupeMapping(
            normX = 0.02f, normY = 0.01f,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            artWidthPx = artW, artHeightPx = artH,
            zoomScale = 1.5f,
            loupeCenterX = 400f, loupeCenterY = 400f,
            loupeRadiusPx = 116f,
            magnification = 2.5f
        )
        assertNotNull(m)
        val mVal = m!!
        assertTrue("Out-of-bounds top-left should shift dstLeft right of loupe left edge", mVal.dstLeft > 400 - 116)
        assertTrue("Out-of-bounds top-left should shift dstTop below loupe top edge", mVal.dstTop > 400 - 116)
    }

    @Test
    fun negativeArchitecturalPatternsDoNotFalsePositiveInSteppedPass() {
        val w = 1200
        val h = 700
        val black = 0xFF101010.toInt()

        // 1. Blank white canvas
        assertNull("Blank canvas should return null", ScaleDetector.detectVisualScaleBar(makeWhiteCanvas(w, h), w, h))

        // 2. Interior colonnade without any scale bar
        val colonnade = makeWhiteCanvas(w, h)
        for (i in 0 until 8) {
            val cx = 200 + i * 28
            fillRect(colonnade, w, h, cx, 300, cx + 10, 380, black)
        }
        assertNull("Interior colonnade should not trigger false positive", ScaleDetector.detectVisualScaleBar(colonnade, w, h))

        // 3. Concrete-like horizontal hatching band in bottom margin
        val hatch = makeWhiteCanvas(w, h)
        for (row in 560..610 step 4) {
            fillRect(hatch, w, h, 400, row, 700, row + 1, black)
        }
        assertNull("Hatched band should not trigger false positive", ScaleDetector.detectVisualScaleBar(hatch, w, h))
    }

    @Test
    fun loupeMappingTracksAllFourEdgesAndPanZoom() {
        // Simulate EXIF orientation 6 upright-swapped dimensions (642x1582) at 2.5x zoom
        val bmpW = 642
        val bmpH = 1582
        val artW = 480f
        val artH = artW * (bmpH.toFloat() / bmpW.toFloat())
        val cx = 400f
        val cy = 350f
        val loupeR = 116f

        val cases = listOf(0.02f to 0.5f, 0.98f to 0.5f, 0.5f to 0.02f, 0.5f to 0.98f)
        for ((nx, ny) in cases) {
            val m = ToolMath.computeLoupeMapping(
                normX = nx, normY = ny,
                bitmapWidth = bmpW, bitmapHeight = bmpH,
                artWidthPx = artW, artHeightPx = artH,
                zoomScale = 2.5f,
                loupeCenterX = cx, loupeCenterY = cy,
                loupeRadiusPx = loupeR,
                magnification = 2.5f
            )!!
            val mappedX = m.srcLeft + ((cx - m.dstLeft) / m.dstWidth.toFloat()) * m.srcWidth
            val mappedY = m.srcTop + ((cy - m.dstTop) / m.dstHeight.toFloat()) * m.srcHeight
            assertEquals("Crosshair X mismatch at ($nx, $ny)", nx * bmpW, mappedX, 2.0f)
            assertEquals("Crosshair Y mismatch at ($nx, $ny)", ny * bmpH, mappedY, 2.0f)
        }
    }

    @Test
    fun clampLoupeCenterYPreventsClippingInShortViewports() {
        // Standard short split-screen viewport: 250px high, 58px radius, 12px margin -> [70, 180]
        val clamped = ToolMath.clampLoupeCenterY(
            pointerY = 150f,
            viewportHeight = 250f,
            loupeRadiusPx = 58f,
            flipThresholdPx = 160f,
            offsetDistPx = 96f,
            marginPx = 12f
        )
        assertEquals(180f, clamped, 0.01f)

        // Ultra-short viewport shorter than loupe diameter + 2*margin -> centered fallback
        val fallback = ToolMath.clampLoupeCenterY(
            pointerY = 50f,
            viewportHeight = 100f,
            loupeRadiusPx = 58f,
            flipThresholdPx = 160f,
            offsetDistPx = 96f,
            marginPx = 12f
        )
        assertEquals(50f, fallback, 0.01f)
    }
}
