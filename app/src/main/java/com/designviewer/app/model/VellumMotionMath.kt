package com.designviewer.app.model

/**
 * Pure-Kotlin math helpers for Vellum Phase 1 motion primitives.
 * Kept free of Android/Compose imports for deterministic JVM unit testing.
 */
data class BendingTilt(
    val rotationX: Float,
    val rotationY: Float
)

data class BendingRevealState(
    val scale: Float,
    val rotationX: Float,
    val alpha: Float
)

data class BlurredSlideState(
    val translationX: Float,
    val alpha: Float,
    val blurDp: Float
)

/**
 * Maps normalized pointer/press fractions ([0f, 1f]) relative to card bounds
 * to a restrained perspective tilt clamped to [-maxDegrees, maxDegrees].
 */
fun computeBendingTilt(
    fractionX: Float,
    fractionY: Float,
    maxDegrees: Float = 3.5f
): BendingTilt {
    if (maxDegrees <= 0f) return BendingTilt(0f, 0f)
    val nx = (fractionX.coerceIn(0f, 1f) - 0.5f) * 2f
    val ny = (fractionY.coerceIn(0f, 1f) - 0.5f) * 2f
    val rotY = (nx * maxDegrees).coerceIn(-maxDegrees, maxDegrees)
    val rotX = (-ny * maxDegrees).coerceIn(-maxDegrees, maxDegrees)
    return BendingTilt(rotationX = rotX, rotationY = rotY)
}

/**
 * Computes the bending photo zoom settle transform for RevealOverlay.
 * Returns identity values when [reducedMotion] is true or [progress] >= 1f
 * so steady-state 120 Hz canvas interactions carry zero transform overhead.
 */
fun computeBendingRevealTransform(
    progress: Float,
    reducedMotion: Boolean
): BendingRevealState {
    if (reducedMotion || progress >= 1f) {
        return BendingRevealState(scale = 1f, rotationX = 0f, alpha = 1f)
    }
    val p = progress.coerceIn(0f, 1f)
    return BendingRevealState(
        scale = 0.94f + 0.06f * p,
        rotationX = 3.2f * (1f - p),
        alpha = 0.85f + 0.15f * p
    )
}

/**
 * Returns +1 when advancing forward, -1 when going backward, 0 if unchanged.
 */
fun pageSlideDirection(previousPage: Int, currentPage: Int): Int = when {
    currentPage > previousPage -> 1
    currentPage < previousPage -> -1
    else -> 0
}

/**
 * Computes slide, fade, and blur radius for page-change transitions.
 * Returns identity values when settled, unchanged, or reduced motion is enabled.
 */
fun computeBlurredSlideValues(
    progress: Float,
    direction: Int,
    maxOffsetPx: Float,
    maxBlurDp: Float,
    reducedMotion: Boolean
): BlurredSlideState {
    if (reducedMotion || direction == 0 || progress >= 1f) {
        return BlurredSlideState(translationX = 0f, alpha = 1f, blurDp = 0f)
    }
    val p = progress.coerceIn(0f, 1f)
    val rem = 1f - p
    return BlurredSlideState(
        translationX = direction * maxOffsetPx * rem,
        alpha = 0.65f + 0.35f * p,
        blurDp = (maxBlurDp * rem).coerceAtLeast(0f)
    )
}

/**
 * Sign for origin-aware menu entrance offset:
 * -1f when anchored near the top (slides gently downward into place),
 * +1f when anchored near the bottom (slides gently upward into place).
 */
fun computeMenuOriginOffsetSign(pivotFractionY: Float): Float =
    if (pivotFractionY < 0.5f) -1f else 1f

/**
 * Snaps a slider value to the nearest magnetic detent when within [threshold].
 * Returns [value] unchanged if [threshold] <= 0f or [detents] is empty.
 */
fun snapSliderToMagneticDetent(
    value: Float,
    detents: List<Float>,
    threshold: Float
): Float {
    if (threshold <= 0f || detents.isEmpty()) return value
    val nearest = detents.minByOrNull { kotlin.math.abs(value - it) } ?: return value
    return if (kotlin.math.abs(value - nearest) <= threshold) nearest else value
}

data class ToggleSquashScale(
    val scaleX: Float,
    val scaleY: Float
)

/**
 * Subtle tactile squash applied to a toggle switch thumb while pressed.
 * Respects reduced-motion settings by returning identity scale (1f, 1f).
 */
fun computeToggleSquashScale(
    isPressed: Boolean,
    reducedMotion: Boolean
): ToggleSquashScale =
    if (isPressed && !reducedMotion) ToggleSquashScale(scaleX = 1.16f, scaleY = 0.88f)
    else ToggleSquashScale(scaleX = 1f, scaleY = 1f)

/**
 * Computes calm wave alpha in [0.22f, 1.0f] for a dot in VellumDotMatrixLoader.
 * Returns constant 0.65f when [reducedMotion] is enabled.
 */
fun computeDotMatrixAlpha(
    dotIndex: Int,
    totalDots: Int,
    phase: Float,
    reducedMotion: Boolean
): Float {
    if (reducedMotion || totalDots <= 0) return 0.65f
    val wrappedPhase = ((phase % 1f) + 1f) % 1f
    val dotOffset = (dotIndex.toFloat() / totalDots.toFloat())
    val wave = 0.5f + 0.5f * kotlin.math.cos(2.0 * kotlin.math.PI * (wrappedPhase - dotOffset)).toFloat()
    return (0.22f + 0.78f * wave).coerceIn(0.22f, 1f)
}
