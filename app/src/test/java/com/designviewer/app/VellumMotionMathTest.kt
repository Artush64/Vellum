package com.designviewer.app

import com.designviewer.app.model.computeBendingRevealTransform
import com.designviewer.app.model.computeBendingTilt
import com.designviewer.app.model.computeBlurredSlideValues
import com.designviewer.app.model.computeDotMatrixAlpha
import com.designviewer.app.model.computeMenuOriginOffsetSign
import com.designviewer.app.model.computeToggleSquashScale
import com.designviewer.app.model.pageSlideDirection
import com.designviewer.app.model.snapSliderToMagneticDetent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VellumMotionMathTest {

    @Test
    fun bendingTiltCenterIsZero() {
        val tilt = computeBendingTilt(0.5f, 0.5f, maxDegrees = 3.5f)
        assertEquals(0f, tilt.rotationX, 0.0001f)
        assertEquals(0f, tilt.rotationY, 0.0001f)
    }

    @Test
    fun bendingTiltCornersClampedAndSignedCorrectly() {
        val topLeft = computeBendingTilt(0f, 0f, maxDegrees = 3.5f)
        assertEquals(3.5f, topLeft.rotationX, 0.0001f)
        assertEquals(-3.5f, topLeft.rotationY, 0.0001f)

        val bottomRight = computeBendingTilt(1f, 1f, maxDegrees = 3.5f)
        assertEquals(-3.5f, bottomRight.rotationX, 0.0001f)
        assertEquals(3.5f, bottomRight.rotationY, 0.0001f)

        val outOfRange = computeBendingTilt(5f, -3f, maxDegrees = 2.5f)
        assertEquals(2.5f, outOfRange.rotationX, 0.0001f)
        assertEquals(2.5f, outOfRange.rotationY, 0.0001f)
    }

    @Test
    fun bendingTiltZeroMaxDegreesReturnsZero() {
        val tilt = computeBendingTilt(0f, 1f, maxDegrees = 0f)
        assertEquals(0f, tilt.rotationX, 0.0001f)
        assertEquals(0f, tilt.rotationY, 0.0001f)
    }

    @Test
    fun bendingRevealTransformInterpolatesAndSettlesToIdentity() {
        val start = computeBendingRevealTransform(0f, reducedMotion = false)
        assertEquals(0.94f, start.scale, 0.0001f)
        assertEquals(3.2f, start.rotationX, 0.0001f)
        assertEquals(0.85f, start.alpha, 0.0001f)

        val mid = computeBendingRevealTransform(0.5f, reducedMotion = false)
        assertEquals(0.97f, mid.scale, 0.0001f)
        assertEquals(1.6f, mid.rotationX, 0.0001f)
        assertEquals(0.925f, mid.alpha, 0.0001f)

        val settled = computeBendingRevealTransform(1f, reducedMotion = false)
        assertEquals(1f, settled.scale, 0.0001f)
        assertEquals(0f, settled.rotationX, 0.0001f)
        assertEquals(1f, settled.alpha, 0.0001f)
    }

    @Test
    fun bendingRevealTransformRespectsReducedMotion() {
        val reduced = computeBendingRevealTransform(0f, reducedMotion = true)
        assertEquals(1f, reduced.scale, 0.0001f)
        assertEquals(0f, reduced.rotationX, 0.0001f)
        assertEquals(1f, reduced.alpha, 0.0001f)
    }

    @Test
    fun pageSlideDirectionDetectsForwardBackwardAndSame() {
        assertEquals(1, pageSlideDirection(0, 1))
        assertEquals(-1, pageSlideDirection(3, 1))
        assertEquals(0, pageSlideDirection(2, 2))
    }

    @Test
    fun blurredSlideValuesInterpolateAndRespectReducedMotionAndZeroDirection() {
        val start = computeBlurredSlideValues(0f, direction = 1, maxOffsetPx = 40f, maxBlurDp = 6f, reducedMotion = false)
        assertEquals(40f, start.translationX, 0.0001f)
        assertEquals(0.65f, start.alpha, 0.0001f)
        assertEquals(6f, start.blurDp, 0.0001f)

        val mid = computeBlurredSlideValues(0.5f, direction = -1, maxOffsetPx = 40f, maxBlurDp = 6f, reducedMotion = false)
        assertEquals(-20f, mid.translationX, 0.0001f)
        assertEquals(0.825f, mid.alpha, 0.0001f)
        assertEquals(3f, mid.blurDp, 0.0001f)

        val settled = computeBlurredSlideValues(1f, direction = 1, maxOffsetPx = 40f, maxBlurDp = 6f, reducedMotion = false)
        assertEquals(0f, settled.translationX, 0.0001f)
        assertEquals(1f, settled.alpha, 0.0001f)
        assertEquals(0f, settled.blurDp, 0.0001f)

        val reduced = computeBlurredSlideValues(0f, direction = 1, maxOffsetPx = 40f, maxBlurDp = 6f, reducedMotion = true)
        assertEquals(0f, reduced.translationX, 0.0001f)
        assertEquals(1f, reduced.alpha, 0.0001f)
        assertEquals(0f, reduced.blurDp, 0.0001f)

        val stationary = computeBlurredSlideValues(0f, direction = 0, maxOffsetPx = 40f, maxBlurDp = 6f, reducedMotion = false)
        assertEquals(0f, stationary.translationX, 0.0001f)
        assertEquals(1f, stationary.alpha, 0.0001f)
        assertEquals(0f, stationary.blurDp, 0.0001f)
    }

    @Test
    fun menuOriginOffsetSignMatchesTopOrBottomAnchor() {
        assertEquals(-1f, computeMenuOriginOffsetSign(0f), 0.0001f)
        assertEquals(-1f, computeMenuOriginOffsetSign(0.2f), 0.0001f)
        assertEquals(1f, computeMenuOriginOffsetSign(0.5f), 0.0001f)
        assertEquals(1f, computeMenuOriginOffsetSign(1f), 0.0001f)
    }

    @Test
    fun magneticSliderSnapsWithinThresholdAndLeavesOutsideUnchanged() {
        val detents = listOf(0f, 25f, 50f, 75f, 100f)
        assertEquals(50f, snapSliderToMagneticDetent(48.2f, detents, 2.5f), 0.0001f)
        assertEquals(50f, snapSliderToMagneticDetent(52.5f, detents, 2.5f), 0.0001f)
        assertEquals(53.1f, snapSliderToMagneticDetent(53.1f, detents, 2.5f), 0.0001f)
        assertEquals(0f, snapSliderToMagneticDetent(1.0f, detents, 2.5f), 0.0001f)
        assertEquals(48.2f, snapSliderToMagneticDetent(48.2f, emptyList(), 2.5f), 0.0001f)
        assertEquals(48.2f, snapSliderToMagneticDetent(48.2f, detents, 0f), 0.0001f)
    }

    @Test
    fun toggleSquashScaleRespondsToPressAndReducedMotion() {
        val pressed = computeToggleSquashScale(isPressed = true, reducedMotion = false)
        assertEquals(1.16f, pressed.scaleX, 0.0001f)
        assertEquals(0.88f, pressed.scaleY, 0.0001f)

        val idle = computeToggleSquashScale(isPressed = false, reducedMotion = false)
        assertEquals(1f, idle.scaleX, 0.0001f)
        assertEquals(1f, idle.scaleY, 0.0001f)

        val reduced = computeToggleSquashScale(isPressed = true, reducedMotion = true)
        assertEquals(1f, reduced.scaleX, 0.0001f)
        assertEquals(1f, reduced.scaleY, 0.0001f)
    }

    @Test
    fun dotMatrixAlphaStaysInBoundsAndRespectsReducedMotion() {
        assertEquals(0.65f, computeDotMatrixAlpha(0, 9, 0.3f, reducedMotion = true), 0.0001f)
        assertEquals(0.65f, computeDotMatrixAlpha(4, 9, 0.8f, reducedMotion = true), 0.0001f)
        for (i in 0 until 9) {
            for (step in 0..10) {
                val a = computeDotMatrixAlpha(i, 9, step / 10f, reducedMotion = false)
                assertTrue("alpha $a out of [0.22, 1.0]", a in 0.22f..1f)
            }
        }
    }
}
