package com.designviewer.app.model

/**
 * Pure-Kotlin domain, geometry, and layer-graph helpers extracted from DesignViewerViewModel
 * so they can be unit-tested directly on the JVM without Android framework dependencies.
 */
object CanvasDomainOps {

    fun strokeHitsPoint(
        points: List<Pair<Float, Float>>,
        px: Float,
        py: Float,
        radiusSq: Float
    ): Boolean {
        if (points.isEmpty()) return false
        if (points.size == 1) {
            val dx = px - points[0].first
            val dy = py - points[0].second
            return dx * dx + dy * dy <= radiusSq
        }
        for (i in 0 until points.size - 1) {
            val ax = points[i].first
            val ay = points[i].second
            val bx = points[i + 1].first
            val by = points[i + 1].second
            val abx = bx - ax
            val aby = by - ay
            val abLenSq = abx * abx + aby * aby
            val t = if (abLenSq <= 1e-9f) 0f else (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
            val cx = ax + t * abx
            val cy = ay + t * aby
            val dx = px - cx
            val dy = py - cy
            if (dx * dx + dy * dy <= radiusSq) return true
        }
        return false
    }

    fun orderSignatureFor(doc: AiDocument, orderedLayers: List<AiLayer>): Int {
        val custom = orderedLayers.map { it.objectNumber }
        val original = doc.layers.map { it.objectNumber }
        return if (custom == original) 0 else custom.hashCode()
    }

    fun collectAncestorOcgIds(layers: List<AiLayer>, targetIds: Set<Int>): Set<Int> {
        val byObj = layers.associateBy { it.objectNumber }
        val result = LinkedHashSet<Int>()
        for (id in targetIds) {
            var cur = byObj[id]?.parentObjectNumber
            val guard = HashSet<Int>()
            while (cur != null && guard.add(cur)) {
                result.add(cur)
                cur = byObj[cur]?.parentObjectNumber
            }
        }
        return result
    }

    /**
     * Cycles a PSD layer through the 3-state visibility model:
     * Visible (100%) -> Dimmed (32%) -> Hidden (0%) -> Visible (100%).
     */
    fun cyclePsdLayerVisibility(
        layerId: Int,
        visibleIds: Set<Int>,
        dimmedIds: Set<Int>
    ): Pair<Set<Int>, Set<Int>> {
        val isVisible = layerId in visibleIds
        val isDimmed = layerId in dimmedIds
        return when {
            isVisible && !isDimmed -> (visibleIds + layerId) to (dimmedIds + layerId)
            isVisible && isDimmed -> (visibleIds - layerId) to (dimmedIds - layerId)
            else -> (visibleIds + layerId) to (dimmedIds - layerId)
        }
    }

    fun estimateLoadedFileSize(loaded: LoadedDesignDocument): Long = when (loaded) {
        is LoadedDesignDocument.Ai -> loaded.document.pdfByteLength
        is LoadedDesignDocument.Indd -> loaded.document.fileSizeBytes
        is LoadedDesignDocument.Tiff -> loaded.document.rawBytes.size.toLong()
        is LoadedDesignDocument.Jpeg -> loaded.document.fileSizeBytes
        is LoadedDesignDocument.Svg -> loaded.document.rawSvgXml.length.toLong()
        is LoadedDesignDocument.Model3D -> loaded.document.fileSizeBytes
        else -> 0L
    }

    fun buildExportBaseName(
        fileName: String,
        isMultiPageAi: Boolean,
        totalPages: Int,
        currentPageIndex: Int
    ): String {
        return if (isMultiPageAi && totalPages > 1) {
            "${fileName.substringBeforeLast('.')}_artboard_${currentPageIndex + 1}"
        } else {
            fileName
        }
    }
}
