package com.designviewer.app

import com.designviewer.app.model.ImageTransformMath
import com.designviewer.app.model.ImageTransformMath.IntPoint2D
import com.designviewer.app.model.ImageTransformMath.IntSize2D
import com.designviewer.app.model.ImageTransformMath.NormPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageTransformMathTest {

    private val rawW = 1200
    private val rawH = 800
    private val eps = 1e-5f

    private fun assertNormEquals(expected: NormPoint, actual: NormPoint, msg: String = "") {
        assertEquals("$msg (u)", expected.u, actual.u, eps)
        assertEquals("$msg (v)", expected.v, actual.v, eps)
    }

    @Test
    fun normalizeExifOrientationDefaultsInvalidValuesToOne() {
        for (o in 1..8) {
            assertEquals(o, ImageTransformMath.normalizeExifOrientation(o))
        }
        for (invalid in listOf(-5, -1, 0, 9, 99)) {
            assertEquals(1, ImageTransformMath.normalizeExifOrientation(invalid))
        }
    }

    @Test
    fun uprightDimensionsSwapAxesOnlyForOrientationsFiveThroughEight() {
        for (o in 1..4) {
            assertFalse("o=$o", ImageTransformMath.swapsAxes(o))
            assertEquals(IntSize2D(rawW, rawH), ImageTransformMath.uprightDimensions(rawW, rawH, o))
        }
        for (o in 5..8) {
            assertTrue("o=$o", ImageTransformMath.swapsAxes(o))
            assertEquals(IntSize2D(rawH, rawW), ImageTransformMath.uprightDimensions(rawW, rawH, o))
        }
    }

    @Test
    fun normalizedCornerMappingsMatchExactExifTable() {
        val rawCorners = listOf(
            NormPoint(0f, 0f), // raw TL
            NormPoint(1f, 0f), // raw TR
            NormPoint(1f, 1f), // raw BR
            NormPoint(0f, 1f)  // raw BL
        )
        val expectedByOrientation = mapOf(
            1 to listOf(NormPoint(0f, 0f), NormPoint(1f, 0f), NormPoint(1f, 1f), NormPoint(0f, 1f)),
            2 to listOf(NormPoint(1f, 0f), NormPoint(0f, 0f), NormPoint(0f, 1f), NormPoint(1f, 1f)),
            3 to listOf(NormPoint(1f, 1f), NormPoint(0f, 1f), NormPoint(0f, 0f), NormPoint(1f, 0f)),
            4 to listOf(NormPoint(0f, 1f), NormPoint(1f, 1f), NormPoint(1f, 0f), NormPoint(0f, 0f)),
            5 to listOf(NormPoint(0f, 0f), NormPoint(0f, 1f), NormPoint(1f, 1f), NormPoint(1f, 0f)),
            6 to listOf(NormPoint(1f, 0f), NormPoint(1f, 1f), NormPoint(0f, 1f), NormPoint(0f, 0f)),
            7 to listOf(NormPoint(1f, 1f), NormPoint(1f, 0f), NormPoint(0f, 0f), NormPoint(0f, 1f)),
            8 to listOf(NormPoint(0f, 1f), NormPoint(0f, 0f), NormPoint(1f, 0f), NormPoint(1f, 1f))
        )
        for ((o, expectedList) in expectedByOrientation) {
            for (i in rawCorners.indices) {
                val raw = rawCorners[i]
                val upright = ImageTransformMath.rawNormToUprightNorm(raw.u, raw.v, o)
                assertNormEquals(expectedList[i], upright, "raw->upright o=$o corner=$i")
                val back = ImageTransformMath.uprightNormToRawNorm(upright.u, upright.v, o)
                assertNormEquals(raw, back, "upright->raw o=$o corner=$i")
            }
        }
    }

    @Test
    fun discretePixelCornerMappingsAndRoundTripsHoldForAllEightOrientations() {
        val rawCorners = listOf(
            IntPoint2D(0, 0),
            IntPoint2D(rawW - 1, 0),
            IntPoint2D(rawW - 1, rawH - 1),
            IntPoint2D(0, rawH - 1),
            IntPoint2D(137, 241),
            IntPoint2D(999, 612)
        )
        for (o in 1..8) {
            val upSize = ImageTransformMath.uprightDimensions(rawW, rawH, o)
            for (p in rawCorners) {
                val up = ImageTransformMath.rawPxToUprightPx(p.x, p.y, rawW, rawH, o)
                assertTrue("o=$o ux=${up.x} in 0..${upSize.width - 1}", up.x in 0 until upSize.width)
                assertTrue("o=$o uy=${up.y} in 0..${upSize.height - 1}", up.y in 0 until upSize.height)
                val back = ImageTransformMath.uprightPxToRawPx(up.x, up.y, rawW, rawH, o)
                assertEquals("o=$o roundtrip x", p.x, back.x)
                assertEquals("o=$o roundtrip y", p.y, back.y)
            }

            // Explicit forward corner check for mirrored/rotated orientations
            val rawTL = ImageTransformMath.rawPxToUprightPx(0, 0, rawW, rawH, o)
            val expectedTL = when (o) {
                1 -> IntPoint2D(0, 0)
                2 -> IntPoint2D(rawW - 1, 0)
                3 -> IntPoint2D(rawW - 1, rawH - 1)
                4 -> IntPoint2D(0, rawH - 1)
                5 -> IntPoint2D(0, 0)
                6 -> IntPoint2D(rawH - 1, 0)
                7 -> IntPoint2D(rawH - 1, rawW - 1)
                8 -> IntPoint2D(0, rawW - 1)
                else -> IntPoint2D(0, 0)
            }
            assertEquals("o=$o raw(0,0)", expectedTL, rawTL)
        }
    }

    @Test
    fun normalizedRoundTripsHoldForArbitraryNonSquarePoints() {
        val samplePoints = listOf(
            NormPoint(0.123f, 0.456f),
            NormPoint(0.875f, 0.25f),
            NormPoint(0.5f, 0.5f),
            NormPoint(0.01f, 0.99f)
        )
        for (o in 1..8) {
            for (p in samplePoints) {
                val u = ImageTransformMath.rawNormToUprightNorm(p.u, p.v, o)
                val back = ImageTransformMath.uprightNormToRawNorm(u.u, u.v, o)
                assertNormEquals(p, back, "raw->up->raw o=$o")

                val r = ImageTransformMath.uprightNormToRawNorm(p.u, p.v, o)
                val back2 = ImageTransformMath.rawNormToUprightNorm(r.u, r.v, o)
                assertNormEquals(p, back2, "up->raw->up o=$o")
            }
        }
    }

    @Test
    fun cropRectProjectionAndSeamReProjectionAreNonEmptyAndAccurate() {
        for (o in 1..8) {
            val reqL = 0.133f
            val reqT = 0.217f
            val reqR = 0.489f
            val reqB = 0.673f

            val rawRect = ImageTransformMath.uprightNormRectToRawCropRect(
                reqL, reqT, reqR, reqB, rawW, rawH, o
            )
            assertTrue("o=$o rawRect.left >= 0", rawRect.left >= 0)
            assertTrue("o=$o rawRect.top >= 0", rawRect.top >= 0)
            assertTrue("o=$o rawRect.right <= rawW", rawRect.right <= rawW)
            assertTrue("o=$o rawRect.bottom <= rawH", rawRect.bottom <= rawH)
            assertTrue("o=$o rawRect.width > 0", rawRect.width > 0)
            assertTrue("o=$o rawRect.height > 0", rawRect.height > 0)

            val actual = ImageTransformMath.rawCropRectToUprightNormRect(rawRect, rawW, rawH, o)
            assertTrue("o=$o actual.left <= reqL", actual.left <= reqL + eps)
            assertTrue("o=$o actual.top <= reqT", actual.top <= reqT + eps)
            assertTrue("o=$o actual.right >= reqR", actual.right >= reqR - eps)
            assertTrue("o=$o actual.bottom >= reqB", actual.bottom >= reqB - eps)

            // Re-projected seam differs by at most 1 pixel on the respective upright axis
            val upSize = ImageTransformMath.uprightDimensions(rawW, rawH, o)
            assertTrue("o=$o left drift", (reqL - actual.left) <= (1f / upSize.width) + eps)
            assertTrue("o=$o top drift", (reqT - actual.top) <= (1f / upSize.height) + eps)
            assertTrue("o=$o right drift", (actual.right - reqR) <= (1f / upSize.width) + eps)
            assertTrue("o=$o bottom drift", (actual.bottom - reqB) <= (1f / upSize.height) + eps)
        }
    }

    @Test
    fun tinyOrOutOfBoundsCropRectIsClampedAndNonEmpty() {
        val tiny = ImageTransformMath.uprightNormRectToRawCropRect(
            0.9999f, 0.9999f, 1.5f, 1.5f, rawW, rawH, 6
        )
        assertTrue(tiny.width >= 1)
        assertTrue(tiny.height >= 1)
        assertTrue(tiny.left in 0 until rawW)
        assertTrue(tiny.top in 0 until rawH)
        assertTrue(tiny.right in 1..rawW)
        assertTrue(tiny.bottom in 1..rawH)
    }

    @Test
    fun userRotationNormalizesWrapsSwapsAspectAndRoundTrips() {
        val aspect = 1200f / 800f
        assertEquals(3, ImageTransformMath.normalizeQuarterTurns(-1))
        assertEquals(0, ImageTransformMath.normalizeQuarterTurns(0))
        assertEquals(1, ImageTransformMath.normalizeQuarterTurns(1))
        assertEquals(2, ImageTransformMath.normalizeQuarterTurns(2))
        assertEquals(3, ImageTransformMath.normalizeQuarterTurns(3))
        assertEquals(0, ImageTransformMath.normalizeQuarterTurns(4))
        assertEquals(1, ImageTransformMath.normalizeQuarterTurns(5))

        for (t in listOf(-1, 0, 1, 2, 3, 4, 5)) {
            val nt = ImageTransformMath.normalizeQuarterTurns(t)
            val expectedAspect = if (nt == 1 || nt == 3) 1f / aspect else aspect
            assertEquals("t=$t", expectedAspect, ImageTransformMath.rotatedAspectRatio(aspect, t), eps)

            val docPt = NormPoint(0.22f, 0.71f)
            val rotPt = ImageTransformMath.docToRotated(docPt.u, docPt.v, t)
            val backPt = ImageTransformMath.rotatedToDoc(rotPt.u, rotPt.v, t)
            assertNormEquals(docPt, backPt, "doc->rot->doc t=$t")
        }
    }
}
