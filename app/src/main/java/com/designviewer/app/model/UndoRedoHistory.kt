package com.designviewer.app.model

/**
 * Pure-Kotlin bounded undo/redo stack with automatic deduplication of consecutive
 * identical snapshots and automatic redo-stack clearing on new edits.
 */
class UndoRedoHistory<T>(private val maxDepth: Int) {

    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun push(snapshot: T) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.addLast(snapshot)
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(currentSnapshot: T): T? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(currentSnapshot)
        return previous
    }

    fun redo(currentSnapshot: T): T? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(currentSnapshot)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
