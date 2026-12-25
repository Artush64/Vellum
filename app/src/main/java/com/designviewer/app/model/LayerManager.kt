package com.designviewer.app.model

import com.designviewer.app.ui.ViewerUiState
import kotlinx.coroutines.*

/**
 * Manages layer visibility, ordering, solo mode, and undo/redo for AI/PDF and PSD documents.
 * This is a feature-scoped manager extracted from DesignViewerViewModel.
 *
 * Returns new ViewerUiState instances with updated layer state.
 * Does NOT perform rendering - only updates state for the ViewModel to render.
 */
class LayerManager(
    private val layerHistory: UndoRedoHistory<LayerManager.LayerHistorySnapshot>,
) {

    data class LayerHistorySnapshot(
        val visibleIds: Set<Int>,
        val dimmedIds: Set<Int> = emptySet(),
        val aiLayers: List<AiLayer>? = null,
        val psdLayers: List<PsdLayer>? = null,
    )

    data class SoloStateSnapshot(
        val aiVisibleLayerIds: Set<Int>? = null,
        val psdVisibleLayerIds: Set<Int>? = null,
        val target: Set<Int>,
    )

    // ---- AI Layer Management ----

    fun toggleAiLayer(
        objectNumber: Int,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): ViewerUiState {
        val updated = if (objectNumber in state.aiVisibleLayerIds) {
            state.aiVisibleLayerIds - objectNumber
        } else {
            val ancestors = CanvasDomainOps.collectAncestorOcgIds(currentLayers, setOf(objectNumber))
            state.aiVisibleLayerIds + objectNumber + ancestors
        }
                this.pushAiUndoSnapshot(state, doc)
        return applyAiLayerState(doc, updated, currentLayers, state)
    }

    fun setAllAiLayers(
        visible: Boolean,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): ViewerUiState {
        val updated = if (visible) {
            currentLayers.map { it.objectNumber }.toSet()
        } else {
            emptySet()
        }
        if (updated == state.aiVisibleLayerIds) return state
                this.pushAiUndoSnapshot(state, doc)
        return applyAiLayerState(doc, updated, currentLayers, state)
    }

    fun toggleAiLayerGroup(
        objectNumbers: Set<Int>,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): ViewerUiState {
        if (objectNumbers.isEmpty()) return state
        val currentVisible = state.aiVisibleLayerIds
        val allVisible = objectNumbers.all { it in currentVisible }
        val updated = if (allVisible) {
            currentVisible - objectNumbers
        } else {
            val ancestors = CanvasDomainOps.collectAncestorOcgIds(currentLayers, objectNumbers)
            currentVisible + objectNumbers + ancestors
        }
                this.pushAiUndoSnapshot(state, doc)
        return applyAiLayerState(doc, updated, currentLayers, state)
    }

    fun exitSolo(
        state: ViewerUiState,
        doc: LoadedDesignDocument,
    ): ViewerUiState {
        val snapshot = state.soloLayersSnapshot ?: return state
        return when (doc) {
            is LoadedDesignDocument.Ai -> {
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                state.copy(
                    aiVisibleLayerIds = snapshot.aiVisibleLayerIds ?: state.aiVisibleLayerIds,
                    isSoloActive = false,
                    soloLayersSnapshot = null
                )
            }
            is LoadedDesignDocument.Psd -> {
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                state.copy(
                    psdVisibleLayerIds = snapshot.psdVisibleLayerIds ?: state.psdVisibleLayerIds,
                    isSoloActive = false,
                    soloLayersSnapshot = null
                )
            }
            else -> state
        }
    }

    fun soloAiLayers(
        targetIds: Set<Int>,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): Pair<ViewerUiState, SoloStateSnapshot?> {
        val effectiveTarget = targetIds + CanvasDomainOps.collectAncestorOcgIds(currentLayers, targetIds)
        val prevSolo = state.soloLayersSnapshot
        if (state.aiVisibleLayerIds == effectiveTarget && prevSolo != null) {
            return exitSolo(state, LoadedDesignDocument.Ai("ai", doc)) to null
        }
        val newSolo = SoloStateSnapshot(aiVisibleLayerIds = state.aiVisibleLayerIds, target = effectiveTarget)
        this.pushAiUndoSnapshot(state, doc)
        val newState = applyAiLayerState(doc, effectiveTarget, currentLayers, state)
        return newState to newSolo
    }

    fun moveAiLayerBlock(
        sourceObjNums: Set<Int>,
        targetObjNums: Set<Int>,
        placeAfterTarget: Boolean,
        adoptTargetPlacement: Boolean,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): ViewerUiState {
        val reordered = LayerHierarchyOps.moveAiBlock(
            layers = currentLayers,
            sourceObjNums = sourceObjNums,
            targetObjNums = targetObjNums,
            placeAfterTarget = placeAfterTarget,
            adoptTargetPlacement = adoptTargetPlacement,
        )
        if (reordered == currentLayers) return state
        this.pushAiUndoSnapshot(state, doc)
        return applyAiLayerState(doc, state.aiVisibleLayerIds, reordered, state)
    }

    fun moveAiLayerIntoGroup(
        sourceObjNums: Set<Int>,
        targetGroupPath: List<String>,
        targetParentObjNum: Int?,
        state: ViewerUiState,
        doc: AiDocument,
        currentLayers: List<AiLayer>,
    ): ViewerUiState {
        val reordered = LayerHierarchyOps.moveAiIntoGroup(
            layers = currentLayers,
            sourceObjNums = sourceObjNums,
            targetGroupPath = targetGroupPath,
            targetParentObjNum = targetParentObjNum,
        )
        if (reordered == currentLayers) return state
        this.pushAiUndoSnapshot(state, doc)
        return applyAiLayerState(doc, state.aiVisibleLayerIds, reordered, state)
    }

    fun invertVisibleLayers(
        state: ViewerUiState,
        doc: LoadedDesignDocument,
    ): ViewerUiState {
        return when (doc) {
            is LoadedDesignDocument.Ai -> {
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                val allIds = currentLayers.map { it.objectNumber }.toSet()
                val inverted = allIds - state.aiVisibleLayerIds
                val withAncestors = inverted + CanvasDomainOps.collectAncestorOcgIds(currentLayers, inverted)
                this.pushAiUndoSnapshot(state, doc.document)
                applyAiLayerState(doc.document, withAncestors, currentLayers, state)
            }
            is LoadedDesignDocument.Psd -> {
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                val allIds = currentLayers.map { it.id }.toSet()
                val fullOn = state.psdVisibleLayerIds - state.psdDimmedLayerIds
                val inverted = (allIds - state.psdVisibleLayerIds) + state.psdDimmedLayerIds
                this.pushPsdUndoSnapshot(state, doc.document)
                applyPsdLayerState(doc.document, inverted, emptySet(), emptyMap(), currentLayers, state)
            }
            else -> state
        }
    }

    fun resetLayersToDefault(
        state: ViewerUiState,
        doc: LoadedDesignDocument,
    ): ViewerUiState {
        return when (doc) {
            is LoadedDesignDocument.Ai -> {
                val defaults = doc.document.layers.filter { it.initiallyVisible }.map { it.objectNumber }.toSet()
                val currentLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers }
                if (defaults != state.aiVisibleLayerIds || currentLayers != doc.document.layers) {
                    this.pushAiUndoSnapshot(state, doc.document)
                    applyAiLayerState(doc.document, defaults, doc.document.layers, state)
                } else {
                    state
                }
            }
            is LoadedDesignDocument.Psd -> {
                val defaults = doc.document.layers.filter { it.initiallyVisible }.map { it.id }.toSet()
                val currentLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers }
                if (defaults != state.psdVisibleLayerIds ||
                    state.psdDimmedLayerIds.isNotEmpty() ||
                    state.psdLayerOpacities.isNotEmpty() ||
                    currentLayers != doc.document.layers
                ) {
                    this.pushPsdUndoSnapshot(state, doc.document)
                    applyPsdLayerState(
                        doc = doc.document,
                        visibleIds = defaults,
                        dimmedIds = emptySet(),
                        opacityOverrides = emptyMap(),
                        orderedLayers = doc.document.layers,
                        state = state
                    )
                } else {
                    state
                }
            }
            else -> state
        }
    }

    fun undoLayerChange(
        state: ViewerUiState,
    ): ViewerUiState? {
        if (!layerHistory.canUndo) return null
        val currentSnap = when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> LayerHistorySnapshot(
                visibleIds = state.aiVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers },
                psdLayers = null,
            )
            is LoadedDesignDocument.Psd -> LayerHistorySnapshot(
                visibleIds = state.psdVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = null,
                psdLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers },
            )
            else -> return null
        }
        val previous = layerHistory.undo(currentSnap) ?: return null
        return when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> {
                applyAiLayerState(doc.document, previous.visibleIds, previous.aiLayers ?: doc.document.layers, state)
            }
            is LoadedDesignDocument.Psd -> {
                applyPsdLayerState(
                    doc = doc.document,
                    visibleIds = previous.visibleIds,
                    dimmedIds = previous.dimmedIds,
                    opacityOverrides = state.psdLayerOpacities,
                    orderedLayers = previous.psdLayers ?: doc.document.layers,
                    state = state
                )
            }
            else -> null
        }
    }

    fun redoLayerChange(
        state: ViewerUiState,
    ): ViewerUiState? {
        if (!layerHistory.canRedo) return null
        val currentSnap = when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> LayerHistorySnapshot(
                visibleIds = state.aiVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = state.aiOrderedLayers.ifEmpty { doc.document.layers },
                psdLayers = null,
            )
            is LoadedDesignDocument.Psd -> LayerHistorySnapshot(
                visibleIds = state.psdVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = null,
                psdLayers = state.psdOrderedLayers.ifEmpty { doc.document.layers },
            )
            else -> return null
        }
        val next = layerHistory.redo(currentSnap) ?: return null
        return when (val doc = state.document) {
            is LoadedDesignDocument.Ai -> {
                applyAiLayerState(doc.document, next.visibleIds, next.aiLayers ?: doc.document.layers, state)
            }
            is LoadedDesignDocument.Psd -> {
                applyPsdLayerState(
                    doc = doc.document,
                    visibleIds = next.visibleIds,
                    dimmedIds = next.dimmedIds,
                    opacityOverrides = state.psdLayerOpacities,
                    orderedLayers = next.psdLayers ?: doc.document.layers,
                    state = state
                )
            }
            else -> null
        }
    }

    // ---- PSD Layer Management ----

    fun togglePsdLayer(
        layerId: Int,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        val (nextVisible, nextDimmed) = CanvasDomainOps.cyclePsdLayerVisibility(
            layerId = layerId,
            visibleIds = state.psdVisibleLayerIds,
            dimmedIds = state.psdDimmedLayerIds
        )
        this.pushPsdUndoSnapshot(state, doc)
        return applyPsdLayerState(doc, nextVisible, nextDimmed, state.psdLayerOpacities, currentLayers, state)
    }

    fun togglePsdLayerGroup(
        layerIds: Set<Int>,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        if (layerIds.isEmpty()) return state
        val allFullOn = layerIds.all { it in state.psdVisibleLayerIds && it !in state.psdDimmedLayerIds }
        val anyVisible = layerIds.any { it in state.psdVisibleLayerIds }
        val (nextVisible, nextDimmed) = when {
            allFullOn -> (state.psdVisibleLayerIds + layerIds) to (state.psdDimmedLayerIds + layerIds)
            anyVisible -> (state.psdVisibleLayerIds - layerIds) to (state.psdDimmedLayerIds - layerIds)
            else -> (state.psdVisibleLayerIds + layerIds) to (state.psdDimmedLayerIds - layerIds)
        }
        this.pushPsdUndoSnapshot(state, doc)
        return applyPsdLayerState(doc, nextVisible, nextDimmed, state.psdLayerOpacities, currentLayers, state)
    }

    fun setAllPsdLayers(
        visible: Boolean,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        val updated = if (visible) currentLayers.map { it.id }.toSet() else emptySet()
        if (updated == state.psdVisibleLayerIds && state.psdDimmedLayerIds.isEmpty()) return state
        this.pushPsdUndoSnapshot(state, doc)
        return applyPsdLayerState(doc, updated, emptySet(), emptyMap(), currentLayers, state)
    }

    fun soloPsdLayer(
        layerId: Int,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): Pair<ViewerUiState, SoloStateSnapshot?> = soloPsdLayers(setOf(layerId), state, doc, currentLayers)

    fun soloPsdLayers(
        target: Set<Int>,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): Pair<ViewerUiState, SoloStateSnapshot?> {
        val prevSolo = state.soloLayersSnapshot
        if (state.psdVisibleLayerIds == target && prevSolo != null) {
            return exitSolo(state, LoadedDesignDocument.Psd("psd", doc)) to null
        }
        val newSolo = SoloStateSnapshot(psdVisibleLayerIds = state.psdVisibleLayerIds, target = target)
        this.pushPsdUndoSnapshot(state, doc)
        // Spec 5.4: Solo forces target layers full-on (not dimmed) and is outside undo stack
        val newState = applyPsdLayerState(doc, target, state.psdDimmedLayerIds - target, state.psdLayerOpacities, currentLayers, state.copy(soloLayersSnapshot = newSolo))
        return newState to newSolo
    }

    fun movePsdLayerBlock(
        sourceIds: Set<Int>,
        targetIds: Set<Int>,
        placeAfterInPanel: Boolean,
        adoptTargetGroup: Boolean,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        val reordered = LayerHierarchyOps.movePsdBlock(
            layersBottomToTop = currentLayers,
            sourceIds = sourceIds,
            targetIds = targetIds,
            placeAfterInPanel = placeAfterInPanel,
            adoptTargetGroup = adoptTargetGroup,
        )
        if (reordered == currentLayers) return state
        this.pushPsdUndoSnapshot(state, doc)
        return applyPsdLayerState(doc, state.psdVisibleLayerIds, emptySet(), emptyMap(), reordered, state)
    }

    fun movePsdLayerIntoGroup(
        sourceIds: Set<Int>,
        targetGroupPath: List<String>,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        val reordered = LayerHierarchyOps.movePsdIntoGroup(
            layersBottomToTop = currentLayers,
            sourceIds = sourceIds,
            targetGroupPath = targetGroupPath,
        )
        if (reordered == currentLayers) return state
        this.pushPsdUndoSnapshot(state, doc)
        return applyPsdLayerState(doc, state.psdVisibleLayerIds, emptySet(), emptyMap(), reordered, state)
    }

    fun setPsdLayerOpacity(
        layerId: Int,
        opacity: Int,
        state: ViewerUiState,
        doc: PsdDocument,
        currentLayers: List<PsdLayer>,
    ): ViewerUiState {
        val clamped = opacity.coerceIn(0, 255)
        val updatedOpacities = state.psdLayerOpacities + (layerId to clamped)
        val visibleIds = state.psdVisibleLayerIds + layerId
        return applyPsdLayerState(doc, visibleIds, state.psdDimmedLayerIds, updatedOpacities, currentLayers, state)
    }

    // ---- Internal Helpers ----

    fun pushAiUndoSnapshot(state: ViewerUiState, doc: AiDocument) {
        layerHistory.push(
            LayerHistorySnapshot(
                visibleIds = state.aiVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = state.aiOrderedLayers.ifEmpty { doc.layers },
                psdLayers = null,
            ),
        )
    }

    fun pushPsdUndoSnapshot(state: ViewerUiState, doc: PsdDocument) {
        layerHistory.push(
            LayerHistorySnapshot(
                visibleIds = state.psdVisibleLayerIds,
                dimmedIds = state.psdDimmedLayerIds,
                aiLayers = null,
                psdLayers = state.psdOrderedLayers.ifEmpty { doc.layers },
            ),
        )
    }

    private fun applyAiLayerState(
        doc: AiDocument,
        visibleLayerIds: Set<Int>,
        orderedLayers: List<AiLayer>,
        state: ViewerUiState,
    ): ViewerUiState {
        return state.copy(
            aiOrderedLayers = orderedLayers,
            aiVisibleLayerIds = visibleLayerIds,
            canUndoLayers = layerHistory.canUndo,
            canRedoLayers = layerHistory.canRedo,
            isSoloActive = state.soloLayersSnapshot != null
        )
    }

    private fun applyPsdLayerState(
        doc: PsdDocument,
        visibleIds: Set<Int>,
        dimmedIds: Set<Int>,
        opacityOverrides: Map<Int, Int>,
        orderedLayers: List<PsdLayer>,
        state: ViewerUiState,
    ): ViewerUiState {
        val validDimmed = dimmedIds.intersect(visibleIds)
        return state.copy(
            psdOrderedLayers = orderedLayers,
            psdVisibleLayerIds = visibleIds,
            psdDimmedLayerIds = validDimmed,
            psdLayerOpacities = opacityOverrides,
            psdUseMergedPreview = false,
            canUndoLayers = layerHistory.canUndo,
            canRedoLayers = layerHistory.canRedo,
            isSoloActive = state.soloLayersSnapshot != null
        )
    }
}
