package com.designviewer.app.model

import android.graphics.Bitmap
import com.designviewer.app.android.AppPreferences

/**
 * Manages measurement operations: modes, points, lines, calibration, scale detection.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
class MeasureManager(
    private val appPreferences: AppPreferences?,
) {

    // State tracking
    private var _measureMode: MeasureMode = MeasureMode.LINE
    private var _measureLine: MeasureLine? = null
    private var _measurePoints: List<Pair<Float, Float>> = emptyList()
    private var _measureUnit: MeasureUnit = MeasureUnit.M
    private var _calibration: ScaleCalibration? = null
    private var _detectedScaleBar: DetectedScaleBar? = null
    private var _isDetectingScale: Boolean = false

    val measureMode: MeasureMode get() = _measureMode
    val measureLine: MeasureLine? get() = _measureLine
    val measurePoints: List<Pair<Float, Float>> get() = _measurePoints
    val measureUnit: MeasureUnit get() = _measureUnit
    val calibration: ScaleCalibration? get() = _calibration
    val detectedScaleBar: DetectedScaleBar? get() = _detectedScaleBar
    val isDetectingScale: Boolean get() = _isDetectingScale

    // ---- Measurement State Management ----

    fun setMeasureMode(mode: MeasureMode) {
        _measureMode = mode
        _measureLine = null
        _measurePoints = emptyList()
        _detectedScaleBar = null
    }

    fun updateMeasureLine(line: MeasureLine) {
        _measureLine = line
        _measurePoints = listOf(line.start, line.end)
        _detectedScaleBar = null
    }

    fun addMeasurePoint(point: Pair<Float, Float>) {
        if (_measureMode == MeasureMode.LINE) {
            val updated = (_measurePoints + point).takeLast(2)
            _measureLine = if (updated.size == 2) MeasureLine(updated[0], updated[1]) else null
        } else {
            _measurePoints = _measurePoints + point
        }
        _detectedScaleBar = null
    }

    fun moveMeasurePoint(index: Int, point: Pair<Float, Float>) {
        val line = _measureLine
        val currentPts = if (_measureMode == MeasureMode.LINE && line != null && _measurePoints.size < 2) {
            listOf(line.start, line.end)
        } else {
            _measurePoints
        }
        if (index !in currentPts.indices) return
        
        val mutable = currentPts.toMutableList()
        mutable[index] = point
        _measureLine = if (_measureMode == MeasureMode.LINE && mutable.size >= 2) {
            MeasureLine(mutable[0], mutable[1])
        } else {
            _measureLine
        }
        _measurePoints = mutable
        _detectedScaleBar = null
    }

    fun undoMeasurePoint() {
        if (_measureMode == MeasureMode.LINE) {
            _measureLine = null
            _measurePoints = emptyList()
        } else if (_measurePoints.isNotEmpty()) {
            _measurePoints = _measurePoints.dropLast(1)
        }
        _detectedScaleBar = null
    }

    fun clearMeasure() {
        _measureLine = null
        _measurePoints = emptyList()
        _detectedScaleBar = null
    }

    fun clearDetectedScaleBar() {
        _detectedScaleBar = null
    }

    // ---- Calibration ----

    fun setCalibration(calibration: ScaleCalibration, fileName: String?) {
        _calibration = calibration
        _detectedScaleBar = null
        
        // Note: MeasureManager uses fileName for backward compatibility
        // New code should pass docId directly to appPreferences?.saveCalibrationForDocId(docId, calibration)
        if (fileName != null) {
            appPreferences?.saveCalibrationForFile(fileName, calibration)
        }
    }

    // ---- Scale Detection ----

    fun setIsDetectingScale(isDetecting: Boolean) {
        _isDetectingScale = isDetecting
    }
    
    fun clearIsDetectingScale() {
        _isDetectingScale = false
    }
}
