package com.designviewer.app.model

/**
 * Pure-Kotlin immutable operations for reordering and reparenting hierarchical
 * layers and sublayers in both AI/PDF and PSD documents.
 */
object LayerHierarchyOps {

    /**
     * Extracts the clean leaf label of an [AiLayer] stripping any `" / "` path prefix.
     */
    fun leafLabelOf(layer: AiLayer): String {
        return layer.name.substringAfterLast(" / ").trim().ifEmpty { layer.name }
    }

    /**
     * Rewrites an [AiLayer]'s folder/parent placement cleanly so tree builders place it
     * in [newGroupPath] and under [newParentObjNum] without stale `" / "` prefixes.
     */
    private fun reparentAiLayer(
        layer: AiLayer,
        newGroupPath: List<String>,
        newParentObjNum: Int?
    ): AiLayer {
        val cleanLeaf = leafLabelOf(layer)
        val hasSlashPrefix = layer.name.contains(" / ")
        val updatedName = if (hasSlashPrefix && newGroupPath.isEmpty() && newParentObjNum == null) {
            cleanLeaf
        } else if (hasSlashPrefix) {
            cleanLeaf
        } else {
            layer.name
        }
        val depth = newGroupPath.size + if (newParentObjNum != null) 1 else 0
        return layer.copy(
            name = updatedName,
            parentObjectNumber = newParentObjNum,
            groupPath = newGroupPath,
            depth = depth
        )
    }

    /**
     * Moves [sourceObjNums] (a single layer, sublayer, or an entire folder subtree)
     * either above or below [targetObjNums] in top-to-bottom panel order.
     *
     * When [adoptTargetPlacement] is true and a single non-folder layer is moved onto a
     * target inside a different folder/parent, it adopts the target's group & parent
     * (so dragging 'Wegen' below 'Gebouwen' inside 'Map 1' places it right under 'Gebouwen').
     */
    fun moveAiBlock(
        layers: List<AiLayer>,
        sourceObjNums: Set<Int>,
        targetObjNums: Set<Int>,
        placeAfterTarget: Boolean,
        adoptTargetPlacement: Boolean = true
    ): List<AiLayer> {
        if (sourceObjNums.isEmpty() || targetObjNums.isEmpty()) return layers
        if (sourceObjNums.any { it in targetObjNums }) return layers

        val sourceItems = layers.filter { it.objectNumber in sourceObjNums }
        if (sourceItems.isEmpty()) return layers

        val remaining = layers.filterNot { it.objectNumber in sourceObjNums }
        val targetIndices = remaining.indices.filter { remaining[it].objectNumber in targetObjNums }
        if (targetIndices.isEmpty()) return layers

        val anchorIdx = if (placeAfterTarget) targetIndices.last() else targetIndices.first()
        val anchorLayer = remaining[anchorIdx]
        val insertIdx = if (placeAfterTarget) anchorIdx + 1 else anchorIdx

        val movedItems = if (adoptTargetPlacement && sourceItems.size == 1) {
            val single = sourceItems.first()
            val targetPath = effectiveGroupPath(anchorLayer)
            val targetParent = anchorLayer.parentObjectNumber?.takeIf { it != single.objectNumber }
            listOf(reparentAiLayer(single, targetPath, targetParent))
        } else if (adoptTargetPlacement && sourceItems.size > 1) {
            // Preserve internal parent-child relations inside a moved folder subtree,
            // while rebasing its root items to the anchor's sibling level if needed.
            val sourceRoots = sourceItems.filter { it.parentObjectNumber == null || it.parentObjectNumber !in sourceObjNums }
            val commonSourcePrefix = commonPrefix(sourceRoots.map(::effectiveGroupPath))
            val targetPath = effectiveGroupPath(anchorLayer)
            val targetParent = anchorLayer.parentObjectNumber?.takeIf { it !in sourceObjNums }

            sourceItems.map { item ->
                val isRootOfSubtree = item.parentObjectNumber == null || item.parentObjectNumber !in sourceObjNums
                if (isRootOfSubtree && commonSourcePrefix.isEmpty() && targetPath.isEmpty() && targetParent == null) {
                    item
                } else if (isRootOfSubtree) {
                    val ownPath = effectiveGroupPath(item)
                    val suffix = if (commonSourcePrefix.isNotEmpty() && ownPath.size >= commonSourcePrefix.size) {
                        ownPath.drop(commonSourcePrefix.size)
                    } else {
                        ownPath
                    }
                    // Keep the moved folder's own top name when reordering two sibling folders
                    val rebased = if (commonSourcePrefix.isNotEmpty() && targetPath.size == commonSourcePrefix.size) {
                        targetPath.dropLast(1) + commonSourcePrefix.last() + suffix
                    } else if (commonSourcePrefix.isNotEmpty()) {
                        targetPath + commonSourcePrefix.last() + suffix
                    } else {
                        targetPath + suffix
                    }
                    reparentAiLayer(item, rebased, targetParent)
                } else {
                    item
                }
            }
        } else {
            sourceItems
        }

        val result = ArrayList<AiLayer>(layers.size)
        result.addAll(remaining.subList(0, insertIdx))
        result.addAll(movedItems)
        result.addAll(remaining.subList(insertIdx, remaining.size))
        return result
    }

    /**
     * Moves [sourceObjNums] directly into a target folder ([targetGroupPath] / [targetParentObjNum]).
     * Pass `emptyList(), null` to unnest a sublayer back to top-level.
     */
    fun moveAiIntoGroup(
        layers: List<AiLayer>,
        sourceObjNums: Set<Int>,
        targetGroupPath: List<String>,
        targetParentObjNum: Int?
    ): List<AiLayer> {
        if (sourceObjNums.isEmpty()) return layers
        if (targetParentObjNum != null && targetParentObjNum in sourceObjNums) return layers

        val sourceItems = layers.filter { it.objectNumber in sourceObjNums }
        if (sourceItems.isEmpty()) return layers
        val remaining = layers.filterNot { it.objectNumber in sourceObjNums }

        val updated = sourceItems.map { item ->
            val keepInternalParent = item.parentObjectNumber != null && item.parentObjectNumber in sourceObjNums
            if (keepInternalParent) {
                item
            } else {
                reparentAiLayer(item, targetGroupPath, targetParentObjNum)
            }
        }

        // Insert right after the last existing member of the target group/parent, or at top
        val insertIdx = if (targetParentObjNum != null) {
            val idx = remaining.indexOfLast {
                it.objectNumber == targetParentObjNum || it.parentObjectNumber == targetParentObjNum
            }
            if (idx >= 0) idx + 1 else remaining.size
        } else if (targetGroupPath.isNotEmpty()) {
            val idx = remaining.indexOfLast { effectiveGroupPath(it).startsWith(targetGroupPath) }
            if (idx >= 0) idx + 1 else remaining.size
        } else {
            0
        }

        val result = ArrayList<AiLayer>(layers.size)
        result.addAll(remaining.subList(0, insertIdx))
        result.addAll(updated)
        result.addAll(remaining.subList(insertIdx, remaining.size))
        return result
    }

    /**
     * Reorders PSD layers (stored bottom-to-top internally) based on a panel top-to-bottom move.
     */
    fun movePsdBlock(
        layersBottomToTop: List<PsdLayer>,
        sourceIds: Set<Int>,
        targetIds: Set<Int>,
        placeAfterInPanel: Boolean,
        adoptTargetGroup: Boolean = true
    ): List<PsdLayer> {
        if (sourceIds.isEmpty() || targetIds.isEmpty()) return layersBottomToTop
        if (sourceIds.any { it in targetIds }) return layersBottomToTop

        // Work in top-to-bottom panel order, then reverse back to bottom-to-top compositing order
        val topToBottom = layersBottomToTop.asReversed()
        val sourceItems = topToBottom.filter { it.id in sourceIds }
        if (sourceItems.isEmpty()) return layersBottomToTop

        val remaining = topToBottom.filterNot { it.id in sourceIds }
        val targetIndices = remaining.indices.filter { remaining[it].id in targetIds }
        if (targetIndices.isEmpty()) return layersBottomToTop

        val anchorIdx = if (placeAfterInPanel) targetIndices.last() else targetIndices.first()
        val anchorLayer = remaining[anchorIdx]
        val insertIdx = if (placeAfterInPanel) anchorIdx + 1 else anchorIdx

        val movedItems = if (adoptTargetGroup && sourceItems.size == 1) {
            listOf(sourceItems.first().copy(groupPath = anchorLayer.groupPath))
        } else {
            sourceItems
        }

        val updatedTopToBottom = ArrayList<PsdLayer>(topToBottom.size)
        updatedTopToBottom.addAll(remaining.subList(0, insertIdx))
        updatedTopToBottom.addAll(movedItems)
        updatedTopToBottom.addAll(remaining.subList(insertIdx, remaining.size))
        return updatedTopToBottom.asReversed()
    }

    /**
     * Moves PSD layers into a target folder path (or emptyList() for top-level).
     */
    fun movePsdIntoGroup(
        layersBottomToTop: List<PsdLayer>,
        sourceIds: Set<Int>,
        targetGroupPath: List<String>
    ): List<PsdLayer> {
        if (sourceIds.isEmpty()) return layersBottomToTop
        val topToBottom = layersBottomToTop.asReversed()
        val sourceItems = topToBottom.filter { it.id in sourceIds }.map { it.copy(groupPath = targetGroupPath) }
        if (sourceItems.isEmpty()) return layersBottomToTop
        val remaining = topToBottom.filterNot { it.id in sourceIds }

        val insertIdx = if (targetGroupPath.isNotEmpty()) {
            val idx = remaining.indexOfLast { it.groupPath.startsWith(targetGroupPath) }
            if (idx >= 0) idx + 1 else remaining.size
        } else {
            0
        }

        val updated = ArrayList<PsdLayer>(topToBottom.size)
        updated.addAll(remaining.subList(0, insertIdx))
        updated.addAll(sourceItems)
        updated.addAll(remaining.subList(insertIdx, remaining.size))
        return updated.asReversed()
    }

    private fun effectiveGroupPath(layer: AiLayer): List<String> {
        val segs = layer.name.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
        return if (layer.groupPath.isNotEmpty()) {
            if (segs.size > 1) layer.groupPath + segs.dropLast(1) else layer.groupPath
        } else if (segs.size > 1) {
            segs.dropLast(1)
        } else {
            emptyList()
        }
    }

    private fun commonPrefix(paths: List<List<String>>): List<String> {
        if (paths.isEmpty()) return emptyList()
        var prefix = paths.first()
        for (p in paths.drop(1)) {
            val limit = minOf(prefix.size, p.size)
            var matched = 0
            while (matched < limit && prefix[matched] == p[matched]) matched++
            prefix = prefix.take(matched)
            if (prefix.isEmpty()) break
        }
        return prefix
    }

    private fun List<String>.startsWith(prefix: List<String>): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i]) return false
        }
        return true
    }
}
