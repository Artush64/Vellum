package com.designviewer.app.model

import com.designviewer.app.android.AnnotationStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Manages annotation operations: strokes, undo/redo, persistence.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
class AnnotationManager(
    private val annotationStore: AnnotationStore?,
    private val viewModelScope: CoroutineScope,
) {

    private val history = UndoRedoHistory<List<AnnotationStroke>>(maxDepth = 40)

    /** Current annotations (not exposed publicly - managed through callbacks) */
    private var _currentAnnotations: List<AnnotationStroke> = emptyList()

    val canUndo: Boolean get() = history.canUndo
    val canRedo: Boolean get() = history.canRedo

    fun getCurrentAnnotations(): List<AnnotationStroke> = _currentAnnotations

    fun clearAnnotations() {
        _currentAnnotations = emptyList()
        history.clear()
    }

    fun pushAnnotationUndo(current: List<AnnotationStroke>) {
        history.push(current)
    }

    fun addAnnotationStroke(stroke: AnnotationStroke) {
        val next = _currentAnnotations + stroke
        pushAnnotationUndo(_currentAnnotations)
        _currentAnnotations = next
    }

    fun undoAnnotation(): List<AnnotationStroke>? {
        val prev = history.undo(_currentAnnotations) ?: return null
        _currentAnnotations = prev
        return prev
    }

    fun redoAnnotation(): List<AnnotationStroke>? {
        val next = history.redo(_currentAnnotations) ?: return null
        _currentAnnotations = next
        return next
    }

    fun eraseAnnotationsNear(normX: Float, normY: Float, radiusNorm: Float): List<AnnotationStroke> {
        val rSq = radiusNorm * radiusNorm
        val remaining = _currentAnnotations.filterNot { stroke ->
            CanvasDomainOps.strokeHitsPoint(stroke.points, normX, normY, rSq)
        }
        if (remaining.size == _currentAnnotations.size) {
            return _currentAnnotations
        }
        pushAnnotationUndo(_currentAnnotations)
        _currentAnnotations = remaining
        return remaining
    }

    fun persistAnnotationsAsync(fileName: String?, pageIndex: Int, strokes: List<AnnotationStroke>) {
        val store = annotationStore ?: return
        val docId = fileName?.ifBlank { null }
        if (docId == null) return
        viewModelScope.launch(Dispatchers.IO) {
            store.saveForDocument(docId, pageIndex, strokes)
        }
    }
}
