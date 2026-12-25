package com.designviewer.app.model

import android.content.Context
import android.graphics.Bitmap
import com.designviewer.app.android.AiPdfRenderer
import com.designviewer.app.android.BitmapConverter
import com.designviewer.app.android.JpegImageDecoder
import com.designviewer.app.android.SvgAndroidRenderer
import java.io.File

/**
 * Manages compare/revision operations: mode, split, overlay, diff bitmap, Revision B loading.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
class CompareManager {

    // State tracking
    private var _compareMode: CompareMode = CompareMode.SPLIT
    private var _compareSplit: Float = 0.5f
    private var _compareBeforeBitmap: Bitmap? = null
    private var _revisionBBitmap: Bitmap? = null
    private var _compareDiffBitmap: Bitmap? = null
    private var _compareOffsetNormX: Float = 0f
    private var _compareOffsetNormY: Float = 0f
    private var _compareOverlayAlpha: Float = 0.5f

    val compareMode: CompareMode get() = _compareMode
    val compareSplit: Float get() = _compareSplit
    val compareBeforeBitmap: Bitmap? get() = _compareBeforeBitmap
    val revisionBBitmap: Bitmap? get() = _revisionBBitmap
    val compareDiffBitmap: Bitmap? get() = _compareDiffBitmap
    val compareOffsetNormX: Float get() = _compareOffsetNormX
    val compareOffsetNormY: Float get() = _compareOffsetNormY
    val compareOverlayAlpha: Float get() = _compareOverlayAlpha

    // Job tracking (ViewModel responsibility for lifecycle management)
    var revisionBJob: Any? = null
    var diffJob: Any? = null

    // ---- Compare Mode Management ----

    fun setCompareMode(mode: CompareMode) {
        _compareMode = mode
        // Trigger diff bitmap recomputation if needed
    }

    fun setCompareSplit(split: Float) {
        _compareSplit = split.coerceIn(0.05f, 0.95f)
    }

    fun setCompareOverlayAlpha(alpha: Float) {
        _compareOverlayAlpha = alpha.coerceIn(0f, 1f)
    }

    fun nudgeCompareOffset(dxNorm: Float, dyNorm: Float) {
        _compareOffsetNormX = (_compareOffsetNormX + dxNorm).coerceIn(-0.25f, 0.25f)
        _compareOffsetNormY = (_compareOffsetNormY + dyNorm).coerceIn(-0.25f, 0.25f)
    }

    fun resetCompareAlign() {
        _compareOffsetNormX = 0f
        _compareOffsetNormY = 0f
    }

    fun snapshotCompareBefore(bitmap: Bitmap) {
        _compareBeforeBitmap = bitmap
    }

    // ---- Revision B Management ----

    fun setRevisionBBitmap(bitmap: Bitmap?) {
        _revisionBBitmap = bitmap
    }

    fun setDiffBitmap(bitmap: Bitmap?) {
        _compareDiffBitmap = bitmap
    }

    fun clearCompareState() {
        _compareBeforeBitmap = null
        _revisionBBitmap = null
        _compareDiffBitmap = null
    }

    // ---- Diff Bitmap Computation ----

    /**
     * Computes the pixel-wise difference between two pixel arrays.
     * Uses RevisionDiffMath for the actual computation.
     */
    fun computeDiffPixels(a: IntArray, b: IntArray): IntArray {
        return RevisionDiffMath.computeDiffPixels(a, b)
    }
}
