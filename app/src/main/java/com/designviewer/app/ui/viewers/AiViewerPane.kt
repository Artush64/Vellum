package com.designviewer.app.ui.viewers

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.designviewer.app.android.LayerPreset
import com.designviewer.app.model.AiDocument
import com.designviewer.app.model.AiLayer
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
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.ui.components.CanvasReviewOverlay
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.HighResRegion
import com.designviewer.app.ui.components.ViewportBounds
import com.designviewer.app.ui.components.ZoomableCanvas
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.motion.blurredPageSlide
import com.designviewer.app.ui.layers.FloatingLayersPanel
import com.designviewer.app.ui.layers.LayerEyeState
import com.designviewer.app.ui.layers.PanelFolderDestination
import com.designviewer.app.ui.layers.PanelLayerItem
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion

/**
 * Recursive hierarchical layer tree supporting:
 * 1. PDF `/Order` parent OCG -> nested child sublayers (`parentObjectNumber`)
 * 2. PDF `/Order` named folder headers (`groupPath`)
 * 3. Multi-level slash-delimited names (`"Parent / Sublayer / Leaf"`)
 */
internal sealed interface AiLayerTreeNode {
    val key: String
    val depth: Int
    val allObjectNumbers: Set<Int>

    data class Leaf(
        override val key: String,
        val layer: AiLayer,
        val displayName: String,
        override val depth: Int
    ) : AiLayerTreeNode {
        override val allObjectNumbers: Set<Int> = setOf(layer.objectNumber)
    }

    data class Folder(
        override val key: String,
        val name: String,
        override val depth: Int,
        val parentLayer: AiLayer?,
        val folderPath: List<String>,
        val children: List<AiLayerTreeNode>
    ) : AiLayerTreeNode {
        override val allObjectNumbers: Set<Int> = buildSet {
            parentLayer?.let { add(it.objectNumber) }
            children.forEach { addAll(it.allObjectNumbers) }
        }
    }
}

internal fun buildAiLayerTree(layers: List<AiLayer>): List<AiLayerTreeNode> {
    if (layers.isEmpty()) return emptyList()

    val byObjNum = layers.associateBy { it.objectNumber }
    val childrenByParent = LinkedHashMap<Int, MutableList<AiLayer>>()
    val topLevel = mutableListOf<AiLayer>()

    for (layer in layers) {
        val parentObj = layer.parentObjectNumber
        if (parentObj != null && parentObj != layer.objectNumber && byObjNum.containsKey(parentObj)) {
            childrenByParent.getOrPut(parentObj) { mutableListOf() }.add(layer)
        } else {
            topLevel.add(layer)
        }
    }

    fun buildNodeForOcg(
        layer: AiLayer,
        displayName: String,
        currentPath: List<String>,
        depth: Int,
        visited: MutableSet<Int>
    ): AiLayerTreeNode {
        val directChildren = childrenByParent[layer.objectNumber].orEmpty()
            .filter { it.objectNumber !in visited }
        if (directChildren.isEmpty()) {
            return AiLayerTreeNode.Leaf(
                key = "leaf_${layer.objectNumber}",
                layer = layer,
                displayName = displayName,
                depth = depth
            )
        }
        visited.add(layer.objectNumber)
        val childNodes = directChildren.map { child ->
            val childLabel = child.name.substringAfterLast(" / ").trim().ifEmpty { child.name }
            buildNodeForOcg(child, childLabel, currentPath, depth + 1, visited)
        }
        return AiLayerTreeNode.Folder(
            key = "ocg_folder_${layer.objectNumber}",
            name = displayName,
            depth = depth,
            parentLayer = layer,
            folderPath = currentPath,
            children = childNodes
        )
    }

    class TrieNode(val name: String, val pathSegments: List<String>, val pathKey: String) {
        val orderedItems = mutableListOf<Any>()
        val subFolders = LinkedHashMap<String, TrieNode>()
    }

    val root = TrieNode("", emptyList(), "root")
    for (layer in topLevel) {
        val nameSegments = layer.name.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
        val folderSegments = if (layer.groupPath.isNotEmpty()) {
            if (nameSegments.size > 1) layer.groupPath + nameSegments.dropLast(1) else layer.groupPath
        } else if (nameSegments.size > 1) {
            nameSegments.dropLast(1)
        } else {
            emptyList()
        }
        val leafName = nameSegments.lastOrNull() ?: layer.name

        var cur = root
        for (seg in folderSegments) {
            val existing = cur.subFolders[seg]
            if (existing != null) {
                cur = existing
            } else {
                val nextSegs = cur.pathSegments + seg
                val created = TrieNode(seg, nextSegs, "${cur.pathKey}/$seg")
                cur.subFolders[seg] = created
                cur.orderedItems.add(created)
                cur = created
            }
        }
        cur.orderedItems.add(Triple(layer, leafName, cur.pathSegments))
    }

    val visited = HashSet<Int>()
    fun materialize(trie: TrieNode, depth: Int): List<AiLayerTreeNode> {
        val out = mutableListOf<AiLayerTreeNode>()
        for (item in trie.orderedItems) {
            when (item) {
                is TrieNode -> {
                    val children = materialize(item, depth + 1)
                    if (children.isNotEmpty()) {
                        out.add(
                            AiLayerTreeNode.Folder(
                                key = "grp_${item.pathKey}",
                                name = item.name,
                                depth = depth,
                                parentLayer = null,
                                folderPath = item.pathSegments,
                                children = children
                            )
                        )
                    }
                }
                is Triple<*, *, *> -> {
                    val layer = item.first as AiLayer
                    val label = item.second as String
                    @Suppress("UNCHECKED_CAST")
                    val pathSegs = item.third as List<String>
                    if (visited.add(layer.objectNumber)) {
                        out.add(buildNodeForOcg(layer, label, pathSegs, depth, visited))
                    }
                }
            }
        }
        return out
    }

    return materialize(root, 0)
}

internal fun collectAllAiFolderKeys(nodes: List<AiLayerTreeNode>): Set<String> {
    val keys = LinkedHashSet<String>()
    fun walk(list: List<AiLayerTreeNode>) {
        for (n in list) {
            if (n is AiLayerTreeNode.Folder) {
                keys.add(n.key)
                walk(n.children)
            }
        }
    }
    walk(nodes)
    return keys
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiViewerPane(
    document: AiDocument,
    orderedLayers: List<AiLayer>,
    currentBitmap: Bitmap?,
    currentPageIndex: Int,
    visibleLayerIds: Set<Int>,
    isRendering: Boolean,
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
    highResRegion: HighResRegion?,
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
    onViewportSettled: (ViewportBounds) -> Unit,
    onSelectArtboard: (Int) -> Unit,
    onToggleLayer: (Int) -> Unit,
    onSetAllLayers: (Boolean) -> Unit,
    onToggleLayerGroup: (Set<Int>) -> Unit,
    onSoloLayers: (Set<Int>) -> Unit,
    onExitSolo: () -> Unit = {},
    onMoveLayerBlock: (Set<Int>, Set<Int>, Boolean) -> Unit,
    onMoveLayerIntoGroup: (Set<Int>, List<String>, Int?) -> Unit,
    onInvertLayers: () -> Unit,
    onResetLayers: () -> Unit,
    onUndoLayers: () -> Unit,
    onRedoLayers: () -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (LayerPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val imageBitmap = remember(currentBitmap) { currentBitmap?.asImageBitmap() }
    val beforeImageBitmap = remember(compareBeforeBitmap) { compareBeforeBitmap?.asImageBitmap() }

    val activeLayers = remember(orderedLayers, document.layers) {
        orderedLayers.ifEmpty { document.layers }
    }
    val layerTree = remember(activeLayers) { buildAiLayerTree(activeLayers) }
    val allFolderKeys = remember(layerTree) { collectAllAiFolderKeys(layerTree) }

    var searchQuery by remember(document) { mutableStateOf("") }
    var visibleOnlyFilter by remember(document) { mutableStateOf(false) }
    // Spec 4.3: Folders collapsed by default so panel stays calm (~500dp)
    var expandedFolders by remember(document) { mutableStateOf(emptySet<String>()) }

    val isSearching = searchQuery.trim().isNotEmpty()

    // Count leaf layers with effective visibility > 0 (Spec 5.3)
    val (visibleLeafCount, totalLeafCount) = remember(layerTree, visibleLayerIds) {
        var visibleCount = 0
        var totalCount = 0
        fun walk(nodes: List<AiLayerTreeNode>, ancestorVisible: Boolean) {
            for (n in nodes) {
                when (n) {
                    is AiLayerTreeNode.Leaf -> {
                        totalCount++
                        if (ancestorVisible && n.layer.objectNumber in visibleLayerIds) visibleCount++
                    }
                    is AiLayerTreeNode.Folder -> {
                        val selfVis = n.parentLayer?.let { it.objectNumber in visibleLayerIds } ?: true
                        walk(n.children, ancestorVisible && selfVis)
                    }
                }
            }
        }
        walk(layerTree, true)
        visibleCount to totalCount
    }

    // Build destinations for "Naar map…" popover (Hoofdniveau first, Spec 4.3 & 5.6)
    val folderDestinations = remember(layerTree, strings.topLevelLabel) {
        val list = mutableListOf(
            PanelFolderDestination(
                key = "ai_root",
                label = strings.topLevelLabel,
                depth = 0,
                groupPath = emptyList(),
                parentObjNum = null,
                folderIds = emptySet()
            )
        )
        fun walk(nodes: List<AiLayerTreeNode>, depth: Int) {
            for (n in nodes) {
                if (n is AiLayerTreeNode.Folder) {
                    list.add(
                        PanelFolderDestination(
                            key = n.key,
                            label = n.name,
                            depth = depth,
                            groupPath = n.folderPath,
                            parentObjNum = n.parentLayer?.objectNumber,
                            folderIds = n.allObjectNumbers
                        )
                    )
                    walk(n.children, depth + 1)
                }
            }
        }
        walk(layerTree, 0)
        list
    }

    // Map tree into PanelLayerItems (flat results with folder hint during search, nested otherwise)
    val panelItems = remember(layerTree, visibleLayerIds, expandedFolders, searchQuery, visibleOnlyFilter) {
        val q = searchQuery.trim()
        val out = mutableListOf<PanelLayerItem>()

        if (q.isNotEmpty()) {
            // Spec 5.9: Flat search results with folder path as hint
            fun collectMatches(nodes: List<AiLayerTreeNode>, path: List<String>, ancestorVisible: Boolean) {
                for (n in nodes) {
                    when (n) {
                        is AiLayerTreeNode.Leaf -> {
                            val isVis = n.layer.objectNumber in visibleLayerIds
                            val effVis = ancestorVisible && isVis
                            if (visibleOnlyFilter && !effVis) continue
                            if (n.displayName.contains(q, ignoreCase = true) ||
                                n.layer.name.contains(q, ignoreCase = true)
                            ) {
                                out.add(
                                    PanelLayerItem(
                                        key = n.key,
                                        name = n.displayName,
                                        depth = 0,
                                        isFolder = false,
                                        memberIds = n.allObjectNumbers,
                                        leafId = n.layer.objectNumber,
                                        eyeState = if (isVis) LayerEyeState.ON else LayerEyeState.OFF,
                                        isEffectivelyVisible = effVis,
                                        isSoloed = visibleLayerIds.size == 1 && isVis,
                                        folderHint = path.joinToString(" / ").ifBlank { null }
                                    )
                                )
                            }
                        }
                        is AiLayerTreeNode.Folder -> {
                            val selfVis = n.parentLayer?.let { it.objectNumber in visibleLayerIds } ?: true
                            collectMatches(n.children, path + n.name, ancestorVisible && selfVis)
                        }
                    }
                }
            }
            collectMatches(layerTree, emptyList(), true)
        } else {
            fun walkSiblings(siblings: List<AiLayerTreeNode>, ancestorVisible: Boolean) {
                val filteredSiblings = if (!visibleOnlyFilter) {
                    siblings
                } else {
                    siblings.filter { node ->
                        when (node) {
                            is AiLayerTreeNode.Leaf -> ancestorVisible && node.layer.objectNumber in visibleLayerIds
                            is AiLayerTreeNode.Folder -> node.allObjectNumbers.any { it in visibleLayerIds }
                        }
                    }
                }

                filteredSiblings.forEachIndexed { idx, node ->
                    val prevSiblingIds = filteredSiblings.getOrNull(idx - 1)?.allObjectNumbers
                    val nextSiblingIds = filteredSiblings.getOrNull(idx + 1)?.allObjectNumbers
                    when (node) {
                        is AiLayerTreeNode.Leaf -> {
                            val isVis = node.layer.objectNumber in visibleLayerIds
                            val effVis = ancestorVisible && isVis
                            out.add(
                                PanelLayerItem(
                                    key = node.key,
                                    name = node.displayName,
                                    depth = node.depth,
                                    isFolder = false,
                                    memberIds = node.allObjectNumbers,
                                    leafId = node.layer.objectNumber,
                                    eyeState = if (isVis) LayerEyeState.ON else LayerEyeState.OFF,
                                    isEffectivelyVisible = effVis,
                                    isSoloed = visibleLayerIds == node.allObjectNumbers,
                                    moveUpTargetIds = prevSiblingIds,
                                    moveDownTargetIds = nextSiblingIds
                                )
                            )
                        }
                        is AiLayerTreeNode.Folder -> {
                            val leafIds = buildList {
                                fun collectLeaves(list: List<AiLayerTreeNode>) {
                                    for (c in list) {
                                        when (c) {
                                            is AiLayerTreeNode.Leaf -> add(c.layer.objectNumber)
                                            is AiLayerTreeNode.Folder -> collectLeaves(c.children)
                                        }
                                    }
                                }
                                collectLeaves(node.children)
                            }
                            val visLeaves = leafIds.count { it in visibleLayerIds }
                            val anyVis = node.allObjectNumbers.any { it in visibleLayerIds }
                            val selfVis = node.parentLayer?.let { it.objectNumber in visibleLayerIds } ?: anyVis
                            val effVis = ancestorVisible && selfVis && anyVis
                            val isExpanded = node.key in expandedFolders
                            out.add(
                                PanelLayerItem(
                                    key = node.key,
                                    name = node.name,
                                    depth = node.depth,
                                    isFolder = true,
                                    isExpanded = isExpanded,
                                    memberIds = node.allObjectNumbers,
                                    eyeState = when {
                                        !selfVis || visLeaves == 0 -> LayerEyeState.OFF
                                        visLeaves < leafIds.size -> LayerEyeState.PARTIAL
                                        else -> LayerEyeState.ON
                                    },
                                    isEffectivelyVisible = effVis,
                                    isSoloed = visibleLayerIds == node.allObjectNumbers,
                                    visibleChildCount = if (selfVis) visLeaves else 0,
                                    totalChildCount = leafIds.size,
                                    moveUpTargetIds = prevSiblingIds,
                                    moveDownTargetIds = nextSiblingIds
                                )
                            )
                            if (isExpanded) {
                                walkSiblings(node.children, ancestorVisible && selfVis)
                            }
                        }
                    }
                }
            }
            walkSiblings(layerTree, true)
        }
        out
    }

    // ---- Full-Bleed Canvas + Floating Right Layers Panel ----
    Box(modifier = modifier.fillMaxSize()) {
        if (!document.isPdfCompatible) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
            ) {
                DvFloatingSurface(
                    shape = DvShapes.panel,
                    elevation = DvElevation.floatMenu
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Text(
                            text = strings.unableToOpen,
                            color = colors.text,
                            style = DvType.title
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = strings.aiNonPdfHint,
                            color = colors.text2,
                            style = DvType.body,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            ZoomableCanvas(
                imageBitmap = imageBitmap,
                contentDescription = "Illustrator Artboard ${currentPageIndex + 1}",
                zoomScale = zoomScale,
                zoomResetCounter = zoomResetCounter,
                showCheckerboard = false,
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
                highResRegion = highResRegion,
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
                onViewportSettled = onViewportSettled,
                modifier = Modifier
                    .fillMaxSize()
                    .blurredPageSlide(pageKey = currentPageIndex)
            )
        }

        // Floating Right Layers Panel (Spec 4.3: 324dp wide, max 660dp high, 20dp from right, 86dp from top)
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
                isRendering = isRendering,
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
                    onMoveLayerIntoGroup(sourceIds, dest.groupPath, dest.parentObjNum)
                    if (dest.key != "ai_root") {
                        expandedFolders = expandedFolders + dest.key
                    }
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
                footerContent = if (document.artboards.size > 1) {
                    {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.artboards,
                                color = colors.text3,
                                style = DvType.hintMedium
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                document.artboards.forEach { ab ->
                                    DvChip(
                                        label = ab.title.ifBlank { "${ab.index + 1}" },
                                        selected = ab.index == currentPageIndex,
                                        onClick = { onSelectArtboard(ab.index) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    null
                }
            )
        }
    }
}
