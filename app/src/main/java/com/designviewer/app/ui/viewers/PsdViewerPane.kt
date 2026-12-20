package com.designviewer.app.ui.viewers

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.designviewer.app.android.LayerPreset
import com.designviewer.app.model.AnnotationStroke
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.PsdDocument
import com.designviewer.app.model.PsdLayer
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.ui.components.CanvasReviewOverlay
import com.designviewer.app.ui.components.DvSwitch
import com.designviewer.app.ui.components.ZoomableCanvas
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.layers.FloatingLayersPanel
import com.designviewer.app.ui.layers.LayerEyeState
import com.designviewer.app.ui.layers.PanelFolderDestination
import com.designviewer.app.ui.layers.PanelLayerItem
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlin.math.roundToInt

internal sealed interface PsdLayerTreeNode {
    val key: String
    val depth: Int
    val allLayerIds: Set<Int>

    data class Leaf(
        override val key: String,
        val layer: PsdLayer,
        override val depth: Int
    ) : PsdLayerTreeNode {
        override val allLayerIds: Set<Int> = setOf(layer.id)
    }

    data class Folder(
        override val key: String,
        val name: String,
        val folderPath: List<String>,
        override val depth: Int,
        val children: List<PsdLayerTreeNode>
    ) : PsdLayerTreeNode {
        override val allLayerIds: Set<Int> = children.flatMap { it.allLayerIds }.toSet()
    }
}

internal fun buildPsdLayerTree(layersTopToBottom: List<PsdLayer>): List<PsdLayerTreeNode> {
    class TrieNode(val name: String, val pathSegments: List<String>, val pathKey: String) {
        val ordered = mutableListOf<Any>()
        val folders = LinkedHashMap<String, TrieNode>()
    }

    val root = TrieNode("", emptyList(), "psd_root")
    for (layer in layersTopToBottom) {
        var cur = root
        for (seg in layer.groupPath) {
            val existing = cur.folders[seg]
            if (existing != null) {
                cur = existing
            } else {
                val nextSegs = cur.pathSegments + seg
                val created = TrieNode(seg, nextSegs, "${cur.pathKey}/$seg")
                cur.folders[seg] = created
                cur.ordered.add(created)
                cur = created
            }
        }
        cur.ordered.add(layer)
    }

    fun materialize(trie: TrieNode, depth: Int): List<PsdLayerTreeNode> {
        val out = mutableListOf<PsdLayerTreeNode>()
        for (item in trie.ordered) {
            when (item) {
                is TrieNode -> {
                    val children = materialize(item, depth + 1)
                    if (children.isNotEmpty()) {
                        out.add(
                            PsdLayerTreeNode.Folder(
                                key = "psd_grp_${item.pathKey}",
                                name = item.name,
                                folderPath = item.pathSegments,
                                depth = depth,
                                children = children
                            )
                        )
                    }
                }
                is PsdLayer -> {
                    out.add(
                        PsdLayerTreeNode.Leaf(
                            key = "psd_leaf_${item.id}",
                            layer = item,
                            depth = depth
                        )
                    )
                }
            }
        }
        return out
    }
    return materialize(root, 0)
}

private fun collectPsdFolderKeys(nodes: List<PsdLayerTreeNode>): Set<String> {
    val keys = LinkedHashSet<String>()
    fun walk(list: List<PsdLayerTreeNode>) {
        for (n in list) {
            if (n is PsdLayerTreeNode.Folder) {
                keys.add(n.key)
                walk(n.children)
            }
        }
    }
    walk(nodes)
    return keys
}

@Composable
fun PsdViewerPane(
    document: PsdDocument,
    orderedLayers: List<PsdLayer>,
    renderedBitmap: Bitmap?,
    visibleLayerIds: Set<Int>,
    dimmedLayerIds: Set<Int> = emptySet(),
    layerOpacities: Map<Int, Int>,
    useMergedPreview: Boolean,
    canUndoLayers: Boolean,
    canRedoLayers: Boolean,
    isSoloActive: Boolean = false,
    presets: List<LayerPreset>,
    zoomScale: Float,
    zoomResetCounter: Int,
    isSidePanelOpen: Boolean,
    toolRailOnRight: Boolean = false,
    backdrop: CanvasBackdrop,
    showGrid: Boolean,
    showRulers: Boolean = false,
    toolMode: CanvasToolMode,
    palmRejection: Boolean,
    annotations: List<AnnotationStroke>,
    showAnnotations: Boolean,
    activeColorArgb: Int,
    activeStrokeNorm: Float,
    activeAnnotationTool: AnnotationToolType = AnnotationToolType.PEN,
    isEraser: Boolean,
    measureMode: MeasureMode = MeasureMode.LINE,
    measureLine: MeasureLine?,
    measurePoints: List<Pair<Float, Float>> = emptyList(),
    measureUnit: MeasureUnit = MeasureUnit.M,
    language: AppLanguage = AppLanguage.NL,
    calibration: ScaleCalibration?,
    detectedScaleBar: DetectedScaleBar? = null,
    compareBeforeBitmap: Bitmap?,
    compareSplit: Float = 0.5f,
    reviewOverlay: CanvasReviewOverlay = CanvasReviewOverlay(),
    sampledColor: ColorSample? = null,
    sampledPointNorm: Pair<Float, Float>? = null,
    onZoomScaleChanged: (Float) -> Unit,
    onAddAnnotationStroke: (AnnotationStroke) -> Unit,
    onEraseAt: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onUpdateMeasureLine: (MeasureLine) -> Unit,
    onAddMeasurePoint: (Pair<Float, Float>) -> Unit = {},
    onMoveMeasurePoint: (Int, Pair<Float, Float>) -> Unit = { _, _ -> },
    onAddTakeoffMarker: (Float, Float) -> Unit = { _, _ -> },
    onTapOrPlacePin: (Float, Float, ReviewIssuePin?) -> Unit = { _, _, _ -> },
    onEyedropperSample: (Float, Float) -> Unit,
    onCompareSplitChanged: (Float) -> Unit = {},
    onSingleTapCanvas: () -> Unit = {},
    onToggleLayer: (Int) -> Unit,
    onToggleLayerGroup: (Set<Int>) -> Unit,
    onSetAllLayers: (Boolean) -> Unit,
    onSoloLayers: (Set<Int>) -> Unit,
    onExitSolo: () -> Unit = {},
    onMoveLayerBlock: (Set<Int>, Set<Int>, Boolean) -> Unit,
    onMoveLayerIntoGroup: (Set<Int>, List<String>) -> Unit,
    onSetLayerOpacity: (Int, Int) -> Unit,
    onInvertLayers: () -> Unit,
    onResetLayers: () -> Unit,
    onUndoLayers: () -> Unit,
    onRedoLayers: () -> Unit,
    onToggleMergedPreview: (Boolean) -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (LayerPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val imageBitmap = remember(renderedBitmap) { renderedBitmap?.asImageBitmap() }
    val beforeImageBitmap = remember(compareBeforeBitmap) { compareBeforeBitmap?.asImageBitmap() }

    val activeLayers = remember(orderedLayers, document.layers) {
        orderedLayers.ifEmpty { document.layers }.filterNot { it.isGroupDivider }
    }
    val topToBottom = remember(activeLayers) { activeLayers.reversed() }
    val layerTree = remember(topToBottom) { buildPsdLayerTree(topToBottom) }
    val allFolderKeys = remember(layerTree) { collectPsdFolderKeys(layerTree) }

    var searchQuery by remember(document) { mutableStateOf("") }
    var visibleOnlyFilter by remember(document) { mutableStateOf(false) }
    // Spec 4.3: Folders collapsed by default
    var expandedFolders by remember(document) { mutableStateOf(emptySet<String>()) }

    val isSearching = searchQuery.trim().isNotEmpty()
    val visibleLeafCount = remember(activeLayers, visibleLayerIds) {
        activeLayers.count { it.id in visibleLayerIds }
    }
    val totalLeafCount = activeLayers.size

    fun eyeStateForLeaf(id: Int): LayerEyeState = when {
        id !in visibleLayerIds -> LayerEyeState.OFF
        id in dimmedLayerIds -> LayerEyeState.DIMMED
        else -> LayerEyeState.ON
    }

    fun eyeStateForFolder(ids: Set<Int>): LayerEyeState {
        val visibleInFolder = ids.filter { it in visibleLayerIds }
        return when {
            visibleInFolder.isEmpty() -> LayerEyeState.OFF
            visibleInFolder.size < ids.size -> LayerEyeState.PARTIAL
            visibleInFolder.all { it in dimmedLayerIds } -> LayerEyeState.DIMMED
            else -> LayerEyeState.ON
        }
    }

    val folderDestinations = remember(layerTree, strings.topLevelLabel) {
        val list = mutableListOf(
            PanelFolderDestination(
                key = "psd_root",
                label = strings.topLevelLabel,
                depth = 0,
                groupPath = emptyList(),
                folderIds = emptySet()
            )
        )
        fun walk(nodes: List<PsdLayerTreeNode>, depth: Int) {
            for (n in nodes) {
                if (n is PsdLayerTreeNode.Folder) {
                    list.add(
                        PanelFolderDestination(
                            key = n.key,
                            label = n.name,
                            depth = depth,
                            groupPath = n.folderPath,
                            folderIds = n.allLayerIds
                        )
                    )
                    walk(n.children, depth + 1)
                }
            }
        }
        walk(layerTree, 0)
        list
    }

    val panelItems = remember(layerTree, visibleLayerIds, dimmedLayerIds, layerOpacities, expandedFolders, searchQuery, visibleOnlyFilter) {
        val q = searchQuery.trim()
        val out = mutableListOf<PanelLayerItem>()

        if (q.isNotEmpty()) {
            // Spec 5.9: Flat search results with folder path hint
            for (layer in topToBottom) {
                val isVis = layer.id in visibleLayerIds
                if (visibleOnlyFilter && !isVis) continue
                if (layer.name.contains(q, ignoreCase = true)) {
                    val opRaw = (layerOpacities[layer.id] ?: layer.opacity).coerceIn(0, 255)
                    val opPct = (opRaw * 100f / 255f).roundToInt()
                    out.add(
                        PanelLayerItem(
                            key = "psd_leaf_${layer.id}",
                            name = layer.name,
                            depth = 0,
                            isFolder = false,
                            memberIds = setOf(layer.id),
                            leafId = layer.id,
                            eyeState = eyeStateForLeaf(layer.id),
                            isEffectivelyVisible = isVis,
                            isSoloed = visibleLayerIds == setOf(layer.id),
                            folderHint = layer.groupPath.joinToString(" / ").ifBlank { null },
                            opacityPercent = opPct
                        )
                    )
                }
            }
        } else {
            fun walkSiblings(siblings: List<PsdLayerTreeNode>) {
                val filteredSiblings = if (!visibleOnlyFilter) {
                    siblings
                } else {
                    siblings.filter { n -> n.allLayerIds.any { it in visibleLayerIds } }
                }

                filteredSiblings.forEachIndexed { idx, node ->
                    val prevIds = filteredSiblings.getOrNull(idx - 1)?.allLayerIds
                    val nextIds = filteredSiblings.getOrNull(idx + 1)?.allLayerIds
                    when (node) {
                        is PsdLayerTreeNode.Leaf -> {
                            val isVis = node.layer.id in visibleLayerIds
                            val opRaw = (layerOpacities[node.layer.id] ?: node.layer.opacity).coerceIn(0, 255)
                            val opPct = (opRaw * 100f / 255f).roundToInt()
                            out.add(
                                PanelLayerItem(
                                    key = node.key,
                                    name = node.layer.name,
                                    depth = node.depth,
                                    isFolder = false,
                                    memberIds = node.allLayerIds,
                                    leafId = node.layer.id,
                                    eyeState = eyeStateForLeaf(node.layer.id),
                                    isEffectivelyVisible = isVis,
                                    isSoloed = visibleLayerIds == node.allLayerIds,
                                    opacityPercent = opPct,
                                    moveUpTargetIds = prevIds,
                                    moveDownTargetIds = nextIds
                                )
                            )
                        }
                        is PsdLayerTreeNode.Folder -> {
                            val eye = eyeStateForFolder(node.allLayerIds)
                            val isExpanded = node.key in expandedFolders
                            val visCount = node.allLayerIds.count { it in visibleLayerIds }
                            out.add(
                                PanelLayerItem(
                                    key = node.key,
                                    name = node.name,
                                    depth = node.depth,
                                    isFolder = true,
                                    isExpanded = isExpanded,
                                    memberIds = node.allLayerIds,
                                    eyeState = eye,
                                    isEffectivelyVisible = eye != LayerEyeState.OFF,
                                    isSoloed = visibleLayerIds == node.allLayerIds,
                                    visibleChildCount = visCount,
                                    totalChildCount = node.allLayerIds.size,
                                    moveUpTargetIds = prevIds,
                                    moveDownTargetIds = nextIds
                                )
                            )
                            if (isExpanded) {
                                walkSiblings(node.children)
                            }
                        }
                    }
                }
            }
            walkSiblings(layerTree)
        }
        out
    }

    // ---- Full-Bleed Canvas + Floating Right Layers Panel ----
    Box(modifier = modifier.fillMaxSize()) {
        ZoomableCanvas(
            imageBitmap = imageBitmap,
            contentDescription = "PSD Canvas",
            zoomScale = zoomScale,
            zoomResetCounter = zoomResetCounter,
            showCheckerboard = true,
            backdrop = backdrop,
            showGrid = showGrid,
            showRulers = showRulers,
            toolMode = toolMode,
            palmRejection = palmRejection,
            annotations = annotations,
            showAnnotations = showAnnotations,
            activeColorArgb = activeColorArgb,
            activeStrokeNorm = activeStrokeNorm,
            activeAnnotationTool = activeAnnotationTool,
            isEraser = isEraser,
            measureMode = measureMode,
            measureLine = measureLine,
            measurePoints = measurePoints,
            measureUnit = measureUnit,
            language = language,
            calibration = calibration,
            detectedScaleBar = detectedScaleBar,
            compareBeforeBitmap = beforeImageBitmap,
            compareSplit = compareSplit,
            reviewOverlay = reviewOverlay,
            sampledColor = sampledColor,
            sampledPointNorm = sampledPointNorm,
            onZoomScaleChanged = onZoomScaleChanged,
            onAddAnnotationStroke = onAddAnnotationStroke,
            onEraseAt = onEraseAt,
            onUpdateMeasureLine = onUpdateMeasureLine,
            onAddMeasurePoint = onAddMeasurePoint,
            onMoveMeasurePoint = onMoveMeasurePoint,
            onAddTakeoffMarker = onAddTakeoffMarker,
            onTapOrPlacePin = onTapOrPlacePin,
            onEyedropperSample = onEyedropperSample,
            onCompareSplitChanged = onCompareSplitChanged,
            onSingleTapCanvas = onSingleTapCanvas,
            modifier = Modifier.fillMaxSize()
        )

        val config = androidx.compose.ui.platform.LocalConfiguration.current
        val isCompactPanel = config.screenWidthDp < 720
        AnimatedVisibility(
            visible = isSidePanelOpen,
            enter = fadeIn(motion.enterTween()) + slideInHorizontally(motion.crispSpring()) { if (toolRailOnRight) -it / 6 else it / 6 },
            exit = fadeOut(motion.exitTween()) + slideOutHorizontally(motion.exitTween()) { if (toolRailOnRight) -it / 6 else it / 6 },
            modifier = Modifier
                .align(
                    when {
                        isCompactPanel -> Alignment.BottomCenter
                        toolRailOnRight -> Alignment.TopStart
                        else -> Alignment.TopEnd
                    }
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(
                    top = if (isCompactPanel) 12.dp else 84.dp,
                    start = if (isCompactPanel) 12.dp else if (toolRailOnRight) DvSpacing.edgeMargin else 0.dp,
                    end = if (isCompactPanel) 12.dp else if (toolRailOnRight) 0.dp else DvSpacing.edgeMargin,
                    bottom = DvSpacing.edgeMargin
                )
        ) {
            FloatingLayersPanel(
                items = panelItems,
                visibleLeafCount = visibleLeafCount,
                totalLeafCount = totalLeafCount,
                hasFolders = allFolderKeys.isNotEmpty(),
                isSearching = isSearching,
                searchQuery = searchQuery,
                visibleOnlyFilter = visibleOnlyFilter,
                canUndo = canUndoLayers,
                canRedo = canRedoLayers,
                isSoloActive = isSoloActive,
                presets = presets,
                folderDestinations = folderDestinations,
                onSearchQueryChange = { searchQuery = it },
                onToggleVisibleOnly = { visibleOnlyFilter = !visibleOnlyFilter },
                onToggleExpandFolder = { key ->
                    expandedFolders = if (key in expandedFolders) expandedFolders - key else expandedFolders + key
                },
                onExpandAllFolders = { expandedFolders = allFolderKeys },
                onCollapseAllFolders = { expandedFolders = emptySet() },
                onToggleEye = { item ->
                    if (item.isFolder) {
                        onToggleLayerGroup(item.memberIds)
                    } else if (item.leafId != null) {
                        onToggleLayer(item.leafId)
                    }
                },
                onSoloItem = { item -> onSoloLayers(item.memberIds) },
                onExitSolo = onExitSolo,
                onMoveBlock = onMoveLayerBlock,
                onMoveIntoFolder = { sourceIds, dest ->
                    onMoveLayerIntoGroup(sourceIds, dest.groupPath)
                    if (dest.key != "psd_root") {
                        expandedFolders = expandedFolders + dest.key
                    }
                },
                onSetOpacityPercent = { leafId, pct ->
                    onSetLayerOpacity(leafId, (pct * 255f / 100f).roundToInt().coerceIn(0, 255))
                },
                onShowAll = { onSetAllLayers(true) },
                onHideAll = { onSetAllLayers(false) },
                onInvertLayers = onInvertLayers,
                onResetLayers = onResetLayers,
                onUndo = onUndoLayers,
                onRedo = onRedoLayers,
                onSavePreset = onSavePreset,
                onApplyPreset = onApplyPreset,
                onDeletePreset = onDeletePreset,
                footerContent = if (document.compositeImage != null) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(DvShapes.button)
                                .clickable(role = Role.Switch) { onToggleMergedPreview(!useMergedPreview) }
                                .padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = strings.previewPictureLabel,
                                color = colors.text2,
                                style = DvType.label
                            )
                            DvSwitch(
                                checked = useMergedPreview,
                                onCheckedChange = onToggleMergedPreview
                            )
                        }
                    }
                } else {
                    null
                }
            )
        }
    }
}
