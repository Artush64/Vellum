package com.designviewer.app.model

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Pure Kotlin, zero-Android-dependency coordinate and EXIF orientation math for JPEG documents.
 *
 * Coordinate conventions:
 * - Normalized image-boundary coordinates `(rx, ry)` (raw) and `(u, v)` (EXIF-upright) live in `[0, 1] x [0, 1]`.
 *   `(0, 0)` is the top-left boundary of pixel `(0, 0)`; `(1, 1)` is the bottom-right boundary of pixel `(W - 1, H - 1)`.
 * - Discrete pixel `(x, y)` has normalized center `((x + 0.5) / W, (y + 0.5) / H)`.
 *   Under boundary reflection `r' = 1 - r`, pixel center maps to `((W - 1 - x) + 0.5) / W`,
 *   matching the discrete reflection `W - 1 - x` with zero half-pixel drift.
 *
 * All 8 EXIF orientations (`1..8`) are supported explicitly; out-of-range values normalize to `1` (`NORMAL`).
 */
object ImageTransformMath {

    data class IntSize2D(val width: Int, val height: Int)

    data class IntPoint2D(val x: Int, val y: Int)

    data class NormPoint(val u: Float, val v: Float)

    data class NormRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    data class PixelRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int
    ) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
    }

    /** Normalizes any EXIF orientation value into `1..8`, defaulting invalid values to `1` (NORMAL). */
    fun normalizeExifOrientation(orientation: Int): Int =
        if (orientation in 1..8) orientation else 1

    /** Returns `true` for EXIF orientations `5, 6, 7, 8` which swap width and height. */
    fun swapsAxes(orientation: Int): Boolean =
        normalizeExifOrientation(orientation) in 5..8

    /** Returns the upright image dimensions after applying EXIF orientation. */
    fun uprightDimensions(rawW: Int, rawH: Int, orientation: Int): IntSize2D =
        if (swapsAxes(orientation)) IntSize2D(rawH, rawW) else IntSize2D(rawW, rawH)

    /**
     * Forward normalized boundary transform: raw `(rx, ry)` → EXIF-upright `(u, v)`.
     */
    fun rawNormToUprightNorm(rx: Float, ry: Float, orientation: Int): NormPoint =
        when (normalizeExifOrientation(orientation)) {
            1 -> NormPoint(rx, ry)               // NORMAL
            2 -> NormPoint(1f - rx, ry)          // FLIP_HORIZONTAL
            3 -> NormPoint(1f - rx, 1f - ry)     // ROTATE_180
            4 -> NormPoint(rx, 1f - ry)          // FLIP_VERTICAL
            5 -> NormPoint(ry, rx)               // TRANSPOSE
            6 -> NormPoint(1f - ry, rx)          // ROTATE_90
            7 -> NormPoint(1f - ry, 1f - rx)     // TRANSVERSE
            8 -> NormPoint(ry, 1f - rx)          // ROTATE_270
            else -> NormPoint(rx, ry)
        }

    /**
     * Inverse normalized boundary transform: EXIF-upright `(u, v)` → raw `(rx, ry)`.
     * Note: `NormPoint.u` holds `rx` and `NormPoint.v` holds `ry`.
     */
    fun uprightNormToRawNorm(u: Float, v: Float, orientation: Int): NormPoint =
        when (normalizeExifOrientation(orientation)) {
            1 -> NormPoint(u, v)                 // NORMAL
            2 -> NormPoint(1f - u, v)            // FLIP_HORIZONTAL
            3 -> NormPoint(1f - u, 1f - v)       // ROTATE_180
            4 -> NormPoint(u, 1f - v)            // FLIP_VERTICAL
            5 -> NormPoint(v, u)                 // TRANSPOSE
            6 -> NormPoint(v, 1f - u)            // ROTATE_90
            7 -> NormPoint(1f - v, 1f - u)       // TRANSVERSE
            8 -> NormPoint(1f - v, u)            // ROTATE_270
            else -> NormPoint(u, v)
        }

    /**
     * Forward discrete pixel transform: raw `(x, y)` → EXIF-upright `(ux, uy)`.
     * Assumes `0 <= x < rawW` and `0 <= y < rawH`.
     */
    fun rawPxToUprightPx(x: Int, y: Int, rawW: Int, rawH: Int, orientation: Int): IntPoint2D =
        when (normalizeExifOrientation(orientation)) {
            1 -> IntPoint2D(x, y)
            2 -> IntPoint2D(rawW - 1 - x, y)
            3 -> IntPoint2D(rawW - 1 - x, rawH - 1 - y)
            4 -> IntPoint2D(x, rawH - 1 - y)
            5 -> IntPoint2D(y, x)
            6 -> IntPoint2D(rawH - 1 - y, x)
            7 -> IntPoint2D(rawH - 1 - y, rawW - 1 - x)
            8 -> IntPoint2D(y, rawW - 1 - x)
            else -> IntPoint2D(x, y)
        }

    /**
     * Inverse discrete pixel transform: EXIF-upright `(ux, uy)` → raw `(x, y)`.
     * Assumes `(ux, uy)` is within `uprightDimensions(rawW, rawH, orientation)`.
     */
    fun uprightPxToRawPx(ux: Int, uy: Int, rawW: Int, rawH: Int, orientation: Int): IntPoint2D =
        when (normalizeExifOrientation(orientation)) {
            1 -> IntPoint2D(ux, uy)
            2 -> IntPoint2D(rawW - 1 - ux, uy)
            3 -> IntPoint2D(rawW - 1 - ux, rawH - 1 - uy)
            4 -> IntPoint2D(ux, rawH - 1 - uy)
            5 -> IntPoint2D(uy, ux)
            6 -> IntPoint2D(uy, rawH - 1 - ux)
            7 -> IntPoint2D(rawW - 1 - uy, rawH - 1 - ux)
            8 -> IntPoint2D(rawW - 1 - uy, ux)
            else -> IntPoint2D(ux, uy)
        }

    /**
     * Converts an upright normalized rectangle into a clamped integer raw pixel crop rectangle
     * suitable for `BitmapRegionDecoder.decodeRegion`.
     *
     * Transforms all 4 boundary corners into raw space, uses `floor`/`ceil`, clamps into `[0..rawW] x [0..rawH]`,
     * and guarantees a non-empty rect (`width >= 1 && height >= 1`) whenever `rawW >= 1 && rawH >= 1`.
     */
    fun uprightNormRectToRawCropRect(
        uLeft: Float,
        uTop: Float,
        uRight: Float,
        uBottom: Float,
        rawW: Int,
        rawH: Int,
        orientation: Int
    ): PixelRect {
        if (rawW <= 0 || rawH <= 0) return PixelRect(0, 0, 0, 0)
        val cL = uLeft.coerceIn(0f, 1f)
        val cT = uTop.coerceIn(0f, 1f)
        val cR = uRight.coerceIn(0f, 1f)
        val cB = uBottom.coerceIn(0f, 1f)
        val uL = minOf(cL, cR)
        val uR = maxOf(cL, cR)
        val uT = minOf(cT, cB)
        val uB = maxOf(cT, cB)

        val p0 = uprightNormToRawNorm(uL, uT, orientation)
        val p1 = uprightNormToRawNorm(uR, uT, orientation)
        val p2 = uprightNormToRawNorm(uR, uB, orientation)
        val p3 = uprightNormToRawNorm(uL, uB, orientation)

        val minRx = minOf(p0.u, p1.u, p2.u, p3.u)
        val maxRx = maxOf(p0.u, p1.u, p2.u, p3.u)
        val minRy = minOf(p0.v, p1.v, p2.v, p3.v)
        val maxRy = maxOf(p0.v, p1.v, p2.v, p3.v)

        val rawL = floor(minRx * rawW).toInt().coerceIn(0, (rawW - 1).coerceAtLeast(0))
        val rawT = floor(minRy * rawH).toInt().coerceIn(0, (rawH - 1).coerceAtLeast(0))
        val rawR = ceil(maxRx * rawW).toInt().coerceIn((rawL + 1).coerceAtMost(rawW), rawW)
        val rawB = ceil(maxRy * rawH).toInt().coerceIn((rawT + 1).coerceAtMost(rawH), rawH)
        return PixelRect(rawL, rawT, rawR, rawB)
    }

    /**
     * Re-projects an actual clamped integer raw crop rectangle back to upright normalized coordinates
     * `[actualUL, actualUT, actualUR, actualUB]` to prevent sub-pixel seam drift between tile and base image.
     */
    fun rawCropRectToUprightNormRect(
        rawRect: PixelRect,
        rawW: Int,
        rawH: Int,
        orientation: Int
    ): NormRect {
        if (rawW <= 0 || rawH <= 0) return NormRect(0f, 0f, 0f, 0f)
        val fw = rawW.toFloat()
        val fh = rawH.toFloat()
        val rL = rawRect.left.toFloat() / fw
        val rT = rawRect.top.toFloat() / fh
        val rR = rawRect.right.toFloat() / fw
        val rB = rawRect.bottom.toFloat() / fh

        val p0 = rawNormToUprightNorm(rL, rT, orientation)
        val p1 = rawNormToUprightNorm(rR, rT, orientation)
        val p2 = rawNormToUprightNorm(rR, rB, orientation)
        val p3 = rawNormToUprightNorm(rL, rB, orientation)

        return NormRect(
            left = minOf(p0.u, p1.u, p2.u, p3.u).coerceIn(0f, 1f),
            top = minOf(p0.v, p1.v, p2.v, p3.v).coerceIn(0f, 1f),
            right = maxOf(p0.u, p1.u, p2.u, p3.u).coerceIn(0f, 1f),
            bottom = maxOf(p0.v, p1.v, p2.v, p3.v).coerceIn(0f, 1f)
        )
    }

    /** Normalizes any integer quarter-turn count into `{0, 1, 2, 3}` (0°, 90°, 180°, 270° CW). */
    fun normalizeQuarterTurns(quarterTurns: Int): Int =
        Math.floorMod(quarterTurns, 4)

    /** Returns the effective view aspect ratio after applying user rotation (`quarterTurns` CW). */
    fun rotatedAspectRatio(docAspectRatio: Float, quarterTurns: Int): Float {
        if (docAspectRatio <= 0f) return 1f
        return when (normalizeQuarterTurns(quarterTurns)) {
            1, 3 -> 1f / docAspectRatio
            else -> docAspectRatio
        }
    }

    /** Maps canonical upright document coordinates `(u, v)` into user-rotated view coordinates `(ru, rv)`. */
    fun docToRotated(u: Float, v: Float, quarterTurns: Int): NormPoint =
        when (normalizeQuarterTurns(quarterTurns)) {
            0 -> NormPoint(u, v)
            1 -> NormPoint(1f - v, u)
            2 -> NormPoint(1f - u, 1f - v)
            3 -> NormPoint(v, 1f - u)
            else -> NormPoint(u, v)
        }

    /** Maps user-rotated view coordinates `(ru, rv)` back into canonical upright document coordinates `(u, v)`. */
    fun rotatedToDoc(ru: Float, rv: Float, quarterTurns: Int): NormPoint =
        when (normalizeQuarterTurns(quarterTurns)) {
            0 -> NormPoint(ru, rv)
            1 -> NormPoint(rv, 1f - ru)
            2 -> NormPoint(1f - ru, 1f - rv)
            3 -> NormPoint(1f - rv, ru)
            else -> NormPoint(ru, rv)
        }
}
