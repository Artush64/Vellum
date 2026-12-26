package com.designviewer.app.android

import com.designviewer.app.model.AnnotationStroke

/**
 * Manages document version snapshots: save, restore, delete, list.
 * 
 * Extracted from DesignViewerViewModel to reduce god class complexity.
 */
object VersionHistoryManager {

    // ---- Snapshot Operations ----

    fun listSnapshots(store: VersionHistoryStore, docKey: String): List<DocumentVersionSnapshot> {
        return store.listSnapshots(docKey)
    }

    fun saveSnapshot(
        store: VersionHistoryStore,
        docKey: String,
        label: String,
        isAutoSave: Boolean,
        pageIndex: Int,
        annotations: List<AnnotationStroke>,
        visibleLayerIds: Set<Int>,
        layerOrder: List<Int>
    ): List<DocumentVersionSnapshot> {
        return store.saveSnapshot(
            docKey = docKey,
            label = label,
            isAutoSave = isAutoSave,
            pageIndex = pageIndex,
            annotations = annotations,
            visibleLayerIds = visibleLayerIds,
            layerOrder = layerOrder
        )
    }

    fun deleteSnapshot(store: VersionHistoryStore, docKey: String, snapshotId: String): List<DocumentVersionSnapshot> {
        return store.deleteSnapshot(docKey, snapshotId)
    }

}
