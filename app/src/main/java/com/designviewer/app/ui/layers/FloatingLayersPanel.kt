package com.designviewer.app.ui.layers

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import com.designviewer.app.android.LayerPreset
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvSearchField
import com.designviewer.app.ui.components.DvSlider
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

enum class LayerEyeState {
    ON,
    PARTIAL,
    DIMMED,
    OFF
}

data class PanelLayerItem(
    val key: String,
    val name: String,
    val depth: Int,
    val isFolder: Boolean,
    val isExpanded: Boolean = false,
    val memberIds: Set<Int>,
    val leafId: Int? = null,
    val eyeState: LayerEyeState,
    val isEffectivelyVisible: Boolean,
    val isSoloed: Boolean = false,
    val folderHint: String? = null,
    val opacityPercent: Int? = null,
    val visibleChildCount: Int? = null,
    val totalChildCount: Int? = null,
    val moveUpTargetIds: Set<Int>? = null,
    val moveDownTargetIds: Set<Int>? = null
)

data class PanelFolderDestination(
    val key: String,
    val label: String,
    val depth: Int,
    val groupPath: List<String>,
    val parentObjNum: Int? = null,
    val folderIds: Set<Int> = emptySet()
)

internal data class VisibleLayerSlot(
    val key: String,
    val topPx: Float,
    val bottomPx: Float
)

internal data class LayerDropTarget(
    val targetKey: String,
    val placeAfter: Boolean
)

/**
 * Pure, list-local drop target calculation for layer drag-and-drop.
 * Operates on `LazyListState.layoutInfo.visibleItemsInfo` coordinates (zero window-bounds drift),
 * skips self and own descendants to prevent folder cycles, and snaps cleanly at top/bottom edges.
 */
internal fun computeLayerDropTarget(
    draggedKey: String,
    draggedMemberIds: Set<Int>,
    draggedCenterY: Float,
    itemsByKey: Map<String, PanelLayerItem>,
    visibleSlots: List<VisibleLayerSlot>
): LayerDropTarget? {
    val ownSlot = visibleSlots.firstOrNull { it.key == draggedKey }
    if (ownSlot != null && draggedCenterY in ownSlot.topPx..ownSlot.bottomPx) {
        return null
    }

    val validSlots = visibleSlots.filter { slot ->
        if (slot.key == draggedKey) return@filter false
        val cand = itemsByKey[slot.key] ?: return@filter false
        cand.memberIds.none { it in draggedMemberIds }
    }
    if (validSlots.isEmpty()) return null

    // Direct hit inside a valid slot
    for (slot in validSlots) {
        if (draggedCenterY in slot.topPx..slot.bottomPx) {
            val mid = (slot.topPx + slot.bottomPx) * 0.5f
            return LayerDropTarget(targetKey = slot.key, placeAfter = draggedCenterY >= mid)
        }
    }

    // Snap cleanly above first valid row or below last valid row
    val first = validSlots.first()
    if (draggedCenterY < first.topPx) {
        return LayerDropTarget(targetKey = first.key, placeAfter = false)
    }
    val last = validSlots.last()
    if (draggedCenterY > last.bottomPx) {
        return LayerDropTarget(targetKey = last.key, placeAfter = true)
    }

    // Pointer is over skipped descendants (e.g., dragging an expanded folder past its children)
    var nearest: LayerDropTarget? = null
    var bestDist = Float.POSITIVE_INFINITY
    for (slot in validSlots) {
        val distTop = abs(draggedCenterY - slot.topPx)
        if (distTop < bestDist) {
            bestDist = distTop
            nearest = LayerDropTarget(targetKey = slot.key, placeAfter = false)
        }
        val distBottom = abs(draggedCenterY - slot.bottomPx)
        if (distBottom < bestDist) {
            bestDist = distBottom
            nearest = LayerDropTarget(targetKey = slot.key, placeAfter = true)
        }
    }
    return nearest
}

private fun layerIndentDp(depth: Int, isSearching: Boolean): Float =
    if (isSearching) 6f else (6f + 16f * depth.coerceAtMost(5))

/**
 * 4.3 FloatingLayersPanel — Borderless right-floating Stille Studio glass panel.
 * Width 324dp, max height 660dp, `panel` (26dp) radius.
 * Supports nested folders, 3-state eye (PSD) / 2-state eye (AI/PDF), DvLayerDetail (Solo, ↑/↓,
 * Move to folder…, PSD live opacity), instant grip-handle drag-and-drop + long-press fallback
 * with edge auto-scroll, haptic feedback, accent insertion line, and smooth `animateItem()` glides.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingLayersPanel(
    items: List<PanelLayerItem>,
    visibleLeafCount: Int,
    totalLeafCount: Int,
    hasFolders: Boolean,
    isSearching: Boolean,
    searchQuery: String,
    visibleOnlyFilter: Boolean,
    isRendering: Boolean = false,
    canUndo: Boolean,
    canRedo: Boolean,
    isSoloActive: Boolean = false,
    presets: List<LayerPreset>,
    folderDestinations: List<PanelFolderDestination>,
    onSearchQueryChange: (String) -> Unit,
    onToggleVisibleOnly: () -> Unit,
    onToggleExpandFolder: (String) -> Unit,
    onExpandAllFolders: () -> Unit,
    onCollapseAllFolders: () -> Unit,
    onToggleEye: (PanelLayerItem) -> Unit,
    onSoloItem: (PanelLayerItem) -> Unit,
    onExitSolo: () -> Unit = {},
    onMoveBlock: (sourceIds: Set<Int>, targetIds: Set<Int>, placeAfter: Boolean) -> Unit,
    onMoveIntoFolder: (sourceIds: Set<Int>, destination: PanelFolderDestination) -> Unit,
    onSetOpacityPercent: ((leafId: Int, percent: Int) -> Unit)? = null,
    onShowAll: () -> Unit,
    onHideAll: () -> Unit,
    onInvertLayers: () -> Unit,
    onResetLayers: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSavePreset: (String) -> Unit,
    onApplyPreset: (LayerPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    footerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var showViews by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var selectedKey by remember { mutableStateOf<String?>(null) }

    // Container-level drag-and-drop state (immune to stale closures & LazyColumn recycling)
    val listState = rememberLazyListState()
    val latestItems by rememberUpdatedState(items)
    val latestIsSearching by rememberUpdatedState(isSearching)
    val latestOnMoveBlock by rememberUpdatedState(onMoveBlock)

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var draggingItemSnapshot by remember { mutableStateOf<PanelLayerItem?>(null) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var dragTouchOffsetY by remember { mutableFloatStateOf(0f) }
    var dragRowHeightPx by remember { mutableFloatStateOf(with(density) { DvSpacing.layerRowHeight.toPx() }) }
    var dropTarget by remember { mutableStateOf<LayerDropTarget?>(null) }

    fun visibleSlotsInBox(): List<VisibleLayerSlot> {
        val layoutInfo = listState.layoutInfo
        val startOffset = layoutInfo.viewportStartOffset
        return layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val keyStr = info.key as? String ?: return@mapNotNull null
            val top = (info.offset - startOffset).toFloat()
            VisibleLayerSlot(key = keyStr, topPx = top, bottomPx = top + info.size.toFloat())
        }
    }

    fun recomputeDropTarget() {
        val activeKey = draggingKey ?: return
        val currentItems = latestItems
        val itemsByKey = currentItems.associateBy { it.key }
        val source = itemsByKey[activeKey] ?: draggingItemSnapshot ?: return
        val centerY = (dragPointerY - dragTouchOffsetY) + dragRowHeightPx * 0.5f
        val next = computeLayerDropTarget(
            draggedKey = source.key,
            draggedMemberIds = source.memberIds,
            draggedCenterY = centerY,
            itemsByKey = itemsByKey,
            visibleSlots = visibleSlotsInBox()
        )
        if (next != dropTarget) {
            if (next != null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dropTarget = next
        }
    }

    fun beginDrag(hitItem: PanelLayerItem, hitSlot: VisibleLayerSlot, pointerY: Float) {
        selectedKey = null
        draggingKey = hitItem.key
        draggingItemSnapshot = hitItem
        dragPointerY = pointerY
        dragRowHeightPx = (hitSlot.bottomPx - hitSlot.topPx).coerceAtLeast(with(density) { DvSpacing.layerRowHeight.toPx() })
        dragTouchOffsetY = (pointerY - hitSlot.topPx).coerceIn(0f, dragRowHeightPx)
        dropTarget = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        recomputeDropTarget()
    }

    fun finishDrag(commit: Boolean) {
        val activeKey = draggingKey
        val target = dropTarget
        val source = activeKey?.let { key ->
            latestItems.firstOrNull { it.key == key } ?: draggingItemSnapshot
        }
        draggingKey = null
        draggingItemSnapshot = null
        dropTarget = null

        if (commit && source != null && target != null && !latestIsSearching) {
            val targetItem = latestItems.firstOrNull { it.key == target.targetKey }
            if (targetItem != null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                latestOnMoveBlock(source.memberIds, targetItem.memberIds, target.placeAfter)
            }
        }
    }

    // Smooth edge auto-scroll when dragging near the top or bottom of a long layer list
    LaunchedEffect(draggingKey) {
        if (draggingKey == null) return@LaunchedEffect
        val edgeZonePx = with(density) { 46.dp.toPx() }
        val maxStepPx = with(density) { 10.dp.toPx() }
        while (draggingKey != null) {
            val viewportH = listState.layoutInfo.viewportSize.height.toFloat()
            if (viewportH > edgeZonePx * 2f) {
                val step = when {
                    dragPointerY < edgeZonePx -> {
                        val ratio = ((edgeZonePx - dragPointerY) / edgeZonePx).coerceIn(0f, 1f)
                        -maxStepPx * (0.25f + 0.75f * ratio)
                    }
                    dragPointerY > viewportH - edgeZonePx -> {
                        val ratio = ((dragPointerY - (viewportH - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                        maxStepPx * (0.25f + 0.75f * ratio)
                    }
                    else -> 0f
                }
                if (step != 0f) {
                    val consumed = listState.scrollBy(step)
                    if (consumed != 0f) {
                        recomputeDropTarget()
                    }
                }
            }
            delay(16L)
        }
    }

    val config = LocalConfiguration.current
    val isCompactSheet = config.screenWidthDp < 720
    var showQuickHintStrip by remember { mutableStateOf(true) }

    DvFloatingSurface(
        shape = DvShapes.panel,
        elevation = DvElevation.floatPrimary,
        modifier = modifier
            .testTag(DvTestTags.LAYERS_PANEL)
            .then(
            if (isCompactSheet) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = (config.screenHeightDp * 0.48f).dp)
            } else {
                Modifier
                    .width(DvSpacing.panelWidth)
                    .heightIn(max = DvSpacing.panelMaxHeight)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // ---- 1. Kop: Title + "N van M zichtbaar" + Undo / Redo / Views ----
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.layers,
                            color = colors.text,
                            style = DvType.title
                        )
                        if (isRendering) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.layersVisibleFormat.format(visibleLeafCount, totalLeafCount),
                        color = colors.text3,
                        style = DvType.hint
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DvIconButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = strings.undo,
                        size = DvIconButtonSize.COMPACT,
                        enabled = canUndo,
                        tintOverride = if (canUndo) colors.text else null,
                        backgroundOverride = if (canUndo) colors.soft else Color.Transparent,
                        onClick = onUndo,
                        modifier = Modifier.testTag(DvTestTags.LAYERS_UNDO)
                    )
                    DvIconButton(
                        icon = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = strings.redo,
                        size = DvIconButtonSize.COMPACT,
                        enabled = canRedo,
                        tintOverride = if (canRedo) colors.text else null,
                        backgroundOverride = if (canRedo) colors.soft else Color.Transparent,
                        onClick = onRedo,
                        modifier = Modifier.testTag(DvTestTags.LAYERS_REDO)
                    )
                    DvIconButton(
                        icon = Icons.Default.Bookmarks,
                        contentDescription = strings.viewsLabel,
                        size = DvIconButtonSize.COMPACT,
                        selected = showViews,
                        onClick = { showViews = !showViews }
                    )
                }
            }

            // Visible Solo status badge at top of panel with 1-tap exit
            AnimatedVisibility(
                visible = isSoloActive,
                enter = expandVertically(motion.crispSpring()) + fadeIn(motion.fastTween()),
                exit = shrinkVertically(motion.crispSpring()) + fadeOut(motion.fastTween())
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(DvShapes.control)
                        .background(colors.accentTint)
                        .clickable(role = Role.Button, onClick = onExitSolo)
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = strings.soloActiveBadge,
                        color = colors.accent,
                        style = DvType.label
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.close,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // ---- 2. Weergaven (collapsible presets) ----
            AnimatedVisibility(
                visible = showViews,
                enter = expandVertically(motion.crispSpring()) + fadeIn(motion.enterTween()),
                exit = shrinkVertically(motion.crispSpring()) + fadeOut(motion.exitTween())
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(DvShapes.card)
                        .background(colors.soft)
                        .padding(8.dp)
                ) {
                    if (presets.isNotEmpty()) {
                        presets.forEach { preset ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(DvShapes.button)
                                    .clickable(role = Role.Button) {
                                        onApplyPreset(preset)
                                    }
                                    .padding(start = 10.dp, end = 2.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    color = colors.text,
                                    style = DvType.body,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                DvIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = strings.remove,
                                    size = DvIconButtonSize.COMPACT,
                                    tooltipText = null,
                                    onClick = { onDeletePreset(preset.id) }
                                )
                            }
                        }
                    }
                    DvTextButton(
                        text = strings.saveCurrentView,
                        fillWidth = true,
                        selected = true,
                        height = 40.dp,
                        onClick = { showSavePresetDialog = true }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---- 3. Zoeken + Filterknop ----
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DvSearchField(
                    query = searchQuery,
                    placeholder = strings.searchLayers,
                    onQueryChange = onSearchQueryChange,
                    height = 40.dp,
                    inputTag = DvTestTags.LAYERS_SEARCH_INPUT,
                    modifier = Modifier.weight(1f)
                )
                DvIconButton(
                    icon = Icons.Default.Tune,
                    contentDescription = strings.quickFilters,
                    size = DvIconButtonSize.COMPACT,
                    selected = showFilters || visibleOnlyFilter,
                    onClick = { showFilters = !showFilters }
                )
            }

            // ---- 4. Snelle filters (collapsible FlowRow chips) ----
            AnimatedVisibility(
                visible = showFilters,
                enter = expandVertically(motion.crispSpring()) + fadeIn(motion.enterTween()),
                exit = shrinkVertically(motion.crispSpring()) + fadeOut(motion.exitTween())
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    DvChip(
                        label = strings.showAll,
                        selected = false,
                        onClick = onShowAll,
                        modifier = Modifier.testTag(DvTestTags.LAYERS_SHOW_ALL)
                    )
                    DvChip(
                        label = strings.hideAll,
                        selected = false,
                        onClick = onHideAll,
                        modifier = Modifier.testTag(DvTestTags.LAYERS_HIDE_ALL)
                    )
                    DvChip(label = strings.invertLayers, selected = false, onClick = onInvertLayers)
                    DvChip(label = strings.resetLayers, selected = false, onClick = onResetLayers)
                    DvChip(
                        label = strings.visibleOnly,
                        selected = visibleOnlyFilter,
                        onClick = onToggleVisibleOnly
                    )
                    if (hasFolders) {
                        DvChip(label = strings.expandAll, selected = false, onClick = onExpandAllFolders)
                        DvChip(label = strings.collapseAll, selected = false, onClick = onCollapseAllFolders)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // ---- 5. Geneste lagenlijst (LazyColumn met directe grip-drag & long-press fallback) ----
            if (items.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isSearching || visibleOnlyFilter) strings.noLayersMatch else strings.layers,
                            color = colors.text3,
                            style = DvType.body
                        )
                        if (isSearching || visibleOnlyFilter) {
                            Spacer(modifier = Modifier.height(10.dp))
                            DvTextButton(
                                text = strings.clearSearch,
                                selected = true,
                                height = 38.dp,
                                onClick = {
                                    onSearchQueryChange("")
                                    if (visibleOnlyFilter) onToggleVisibleOnly()
                                }
                            )
                        }
                    }
                }
            } else {
                val gripZoneWidthPx = with(density) { 36.dp.toPx() }
                val eyeZoneWidthPx = with(density) { 46.dp.toPx() }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        // Handler 1: Instant vertical drag on right-side 36dp grip handle (separated from left chevrons)
                        .pointerInput(Unit) {
                            val gripSlop = (viewConfiguration.touchSlop * 0.45f).coerceAtLeast(4f)
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                if (latestIsSearching || draggingKey != null) return@awaitEachGesture

                                val slots = visibleSlotsInBox()
                                val hitSlot = slots.firstOrNull { down.position.y in it.topPx..it.bottomPx }
                                    ?: return@awaitEachGesture
                                val hitItem = latestItems.firstOrNull { it.key == hitSlot.key }
                                    ?: return@awaitEachGesture
                                val gripStartX = size.width - eyeZoneWidthPx - gripZoneWidthPx
                                val gripEndX = size.width - eyeZoneWidthPx
                                if (down.position.x !in gripStartX..gripEndX) {
                                    return@awaitEachGesture
                                }

                                // Wait for small vertical drag past slop before engaging (preserves taps)
                                var started = false
                                var activePointerId = down.id
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == activePointerId }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    activePointerId = change.id

                                    if (!change.pressed) {
                                        if (started) {
                                            change.consume()
                                            finishDrag(commit = true)
                                        }
                                        break
                                    }

                                    if (!started) {
                                        val dx = change.position.x - down.position.x
                                        val dy = change.position.y - down.position.y
                                        if (abs(dy) >= gripSlop && abs(dy) >= abs(dx) * 0.75f) {
                                            started = true
                                            change.consume()
                                            beginDrag(hitItem, hitSlot, change.position.y)
                                        } else if (abs(dx) > viewConfiguration.touchSlop * 1.2f) {
                                            break
                                        }
                                    } else {
                                        change.consume()
                                        dragPointerY = change.position.y
                                        recomputeDropTarget()
                                    }
                                }
                                if (started && draggingKey != null) {
                                    finishDrag(commit = false)
                                }
                            }
                        }
                        // Handler 2: Long-press anywhere on a row (outside eye button) as drag fallback
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    if (latestIsSearching || draggingKey != null) return@detectDragGesturesAfterLongPress
                                    if (startOffset.x > size.width - eyeZoneWidthPx) return@detectDragGesturesAfterLongPress
                                    val slots = visibleSlotsInBox()
                                    val hitSlot = slots.firstOrNull { startOffset.y in it.topPx..it.bottomPx }
                                        ?: return@detectDragGesturesAfterLongPress
                                    val hitItem = latestItems.firstOrNull { it.key == hitSlot.key }
                                        ?: return@detectDragGesturesAfterLongPress
                                    beginDrag(hitItem, hitSlot, startOffset.y)
                                },
                                onDrag = { change, _ ->
                                    if (draggingKey != null) {
                                        change.consume()
                                        dragPointerY = change.position.y
                                        recomputeDropTarget()
                                    }
                                },
                                onDragEnd = {
                                    if (draggingKey != null) finishDrag(commit = true)
                                },
                                onDragCancel = {
                                    if (draggingKey != null) finishDrag(commit = false)
                                }
                            )
                        }
                ) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = draggingKey == null,
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(items, key = { _, it -> it.key }) { itemIndex, item ->
                            val isSelected = selectedKey == item.key
                            val isDragging = draggingKey == item.key
                            val showTopLine = dropTarget?.targetKey == item.key && dropTarget?.placeAfter == false
                            val showBottomLine = dropTarget?.targetKey == item.key && dropTarget?.placeAfter == true
                            val gapAbove by animateDpAsState(
                                targetValue = if (showTopLine && !motion.reduced) 8.dp else 0.dp,
                                animationSpec = motion.snappySpring(),
                                label = "layerGapAbove"
                            )
                            val gapBelow by animateDpAsState(
                                targetValue = if (showBottomLine && !motion.reduced) 8.dp else 0.dp,
                                animationSpec = motion.snappySpring(),
                                label = "layerGapBelow"
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = motion.enterTween(),
                                        placementSpec = motion.crispSpring(),
                                        fadeOutSpec = motion.exitTween()
                                    )
                            ) {
                                // Clean 8dp top breathing space between top-level folder groups (no noisy dividers)
                                if (itemIndex > 0 && item.isFolder && item.depth == 0 && !showTopLine) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                // Crisp accent drag insertion line + gap opening (top)
                                if (showTopLine) {
                                    DragInsertionLine(accentColor = colors.accent)
                                }
                                if (gapAbove > 0.dp) {
                                    Spacer(modifier = Modifier.height(gapAbove))
                                }

                                DvLayerRow(
                                    item = item,
                                    isSearching = isSearching,
                                    isSelected = isSelected,
                                    isGhostPlaceholder = isDragging,
                                    isFloatingOverlay = false,
                                    onToggleSelect = {
                                        if (draggingKey == null) {
                                            selectedKey = if (selectedKey == item.key) null else item.key
                                        }
                                    },
                                    onToggleExpand = {
                                        if (draggingKey == null) onToggleExpandFolder(item.key)
                                    },
                                    onToggleEye = {
                                        if (draggingKey == null) onToggleEye(item)
                                    }
                                )

                                // 3.12 DvLayerDetail directly below selected row
                                AnimatedVisibility(
                                    visible = isSelected && draggingKey == null,
                                    enter = expandVertically(motion.crispSpring()) + fadeIn(motion.enterTween()),
                                    exit = shrinkVertically(motion.crispSpring()) + fadeOut(motion.exitTween())
                                ) {
                                    DvLayerDetail(
                                        item = item,
                                        folderDestinations = folderDestinations,
                                        onSolo = { onSoloItem(item) },
                                        onMoveUp = {
                                            item.moveUpTargetIds?.let { targetIds ->
                                                onMoveBlock(item.memberIds, targetIds, false)
                                            }
                                        },
                                        onMoveDown = {
                                            item.moveDownTargetIds?.let { targetIds ->
                                                onMoveBlock(item.memberIds, targetIds, true)
                                            }
                                        },
                                        onMoveIntoFolder = { dest ->
                                            onMoveIntoFolder(item.memberIds, dest)
                                        },
                                        onSetOpacityPercent = if (item.leafId != null && item.opacityPercent != null && onSetOpacityPercent != null) {
                                            { pct -> onSetOpacityPercent(item.leafId, pct) }
                                        } else {
                                            null
                                        }
                                    )
                                }

                                // Crisp accent drag insertion line + gap opening (bottom)
                                if (gapBelow > 0.dp) {
                                    Spacer(modifier = Modifier.height(gapBelow))
                                }
                                if (showBottomLine) {
                                    DragInsertionLine(accentColor = colors.accent)
                                }
                            }
                        }
                    }

                    // Floating lifted drag overlay tracking the finger / S Pen smoothly at 120Hz
                    val liftedItem = draggingKey?.let { key ->
                        items.firstOrNull { it.key == key } ?: draggingItemSnapshot
                    }
                    if (liftedItem != null) {
                        val maxY = (listState.layoutInfo.viewportSize.height.toFloat() - dragRowHeightPx)
                            .coerceAtLeast(0f)
                        val overlayY = (dragPointerY - dragTouchOffsetY).coerceIn(0f, maxY)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .zIndex(30f)
                                .graphicsLayer {
                                    translationY = overlayY
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                                .shadow(
                                    elevation = 14.dp,
                                    shape = DvShapes.button,
                                    ambientColor = colors.shadowAmbient,
                                    spotColor = colors.shadowSpot
                                )
                                .clip(DvShapes.button)
                                .background(colors.solid)
                                .border(1.dp, colors.accent.copy(alpha = 0.55f), DvShapes.button)
                        ) {
                            DvLayerRow(
                                item = liftedItem,
                                isSearching = false,
                                isSelected = false,
                                isGhostPlaceholder = false,
                                isFloatingOverlay = true,
                                onToggleSelect = {},
                                onToggleExpand = {},
                                onToggleEye = {}
                            )
                        }
                    }
                }
            }

            // ---- Inline 1-time quick tip strip + optional footer ----
            if (showQuickHintStrip) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(DvShapes.control)
                        .background(colors.soft)
                        .clickable(role = Role.Button) { showQuickHintStrip = false }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = strings.layerQuickHint,
                        color = colors.text3,
                        style = DvType.cardMeta,
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.close,
                        tint = colors.text3,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (footerContent != null) {
                Spacer(modifier = Modifier.height(10.dp))
                footerContent()
            }
        }
    }

    if (showSavePresetDialog) {
        SaveViewPresetDialog(
            onDismiss = { showSavePresetDialog = false },
            onSave = { name ->
                onSavePreset(name)
                showSavePresetDialog = false
            }
        )
    }
}

@Composable
private fun DragInsertionLine(accentColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 1.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(2.5.dp)
                .clip(DvShapes.full)
                .background(accentColor)
        )
    }
}

/**
 * 3.11 DvLayerRow — 44dp height, `button` (14dp) shape, indent `6 + 16*depth` dp.
 * Left: generous 32dp drag grip handle + 24dp chevron & folder icon (for folders).
 * Center: name (`body`, folders 600), 1-line ellipsis, `text3` if effectively invisible.
 * Right: folder count badge + 40dp animated eye button.
 */
@Composable
private fun DvLayerRow(
    item: PanelLayerItem,
    isSearching: Boolean,
    isSelected: Boolean,
    isGhostPlaceholder: Boolean,
    isFloatingOverlay: Boolean,
    onToggleSelect: () -> Unit,
    onToggleExpand: () -> Unit,
    onToggleEye: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val chevronAngle by animateFloatAsState(
        targetValue = if (item.isExpanded) 90f else 0f,
        animationSpec = motion.crispSpring(),
        label = "layerChevron"
    )

    val rowBg by animateColorAsState(
        targetValue = when {
            isFloatingOverlay -> colors.solid
            isSelected -> colors.accentTint
            isHovered -> colors.hover
            else -> Color.Transparent
        },
        animationSpec = motion.fastTween(),
        label = "layerRowBg"
    )

    val nameColor by animateColorAsState(
        targetValue = when {
            isSelected || isFloatingOverlay -> colors.text
            item.isEffectivelyVisible -> colors.text
            else -> colors.text3
        },
        animationSpec = motion.fastTween(),
        label = "layerNameColor"
    )

    val indentDp = layerIndentDp(item.depth, isSearching).dp

    val rowTagId = item.leafId ?: item.memberIds.firstOrNull() ?: item.key.hashCode()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .testTag(DvTestTags.layerRow(rowTagId))
            .fillMaxWidth()
            .defaultMinSize(minHeight = DvSpacing.layerRowHeight)
            .alpha(if (isGhostPlaceholder) 0.28f else 1f)
            .clip(DvShapes.button)
            .background(rowBg)
            .hoverable(interactionSource)
            .then(
                if (isFloatingOverlay) {
                    Modifier
                } else {
                    Modifier.clickable(
                        role = Role.Button,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onToggleSelect
                    )
                }
            )
            .semantics { this.selected = isSelected }
            .padding(start = indentDp, end = 2.dp, top = 2.dp, bottom = 2.dp)
    ) {
        if (item.isFolder && !isSearching) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(DvShapes.control)
                    .clickable(role = Role.Button, onClick = onToggleExpand)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.text2,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronAngle)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
        } else {
            Spacer(modifier = Modifier.width(10.dp))
        }

        // Layer / Folder Name (up to 2 lines cleanly) + optional flat-search folder hint
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = nameColor,
                style = if (item.isFolder) {
                    DvType.body.copy(fontWeight = FontWeight.SemiBold)
                } else {
                    DvType.body
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.folderHint.isNullOrBlank()) {
                Text(
                    text = item.folderHint,
                    color = colors.text3,
                    style = DvType.hint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Compact visible/total sublayer counter on folders (accented when partially visible)
        if (item.isFolder && item.visibleChildCount != null && item.totalChildCount != null && item.totalChildCount > 0) {
            val isPartial = item.visibleChildCount in 1 until item.totalChildCount
            val badgeBg by animateColorAsState(
                targetValue = if (isPartial) colors.accentTint else Color.Transparent,
                animationSpec = motion.fastTween(),
                label = "folderCountBg"
            )
            val badgeFg by animateColorAsState(
                targetValue = when {
                    isPartial -> colors.accent
                    item.visibleChildCount == 0 -> colors.text3.copy(alpha = 0.6f)
                    else -> colors.text3
                },
                animationSpec = motion.fastTween(),
                label = "folderCountFg"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(end = 2.dp)
                    .clip(DvShapes.control)
                    .background(badgeBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${item.visibleChildCount}/${item.totalChildCount}",
                    color = badgeFg,
                    style = DvType.cardMeta,
                    maxLines = 1
                )
            }
        }

        // Separated right-side drag grip next to Eye toggle (zero interference with folder chevron)
        if (!isSearching) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(width = 30.dp, height = 44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DragIndicator,
                    contentDescription = null,
                    tint = when {
                        isFloatingOverlay -> colors.accent
                        isHovered || isSelected -> colors.text2.copy(alpha = 0.85f)
                        else -> colors.text3.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Eye icon (40dp) — ON, PARTIAL, DIMMED, OFF
        LayerEyeButton(
            state = item.eyeState,
            contentDescription = "${item.name} ${item.eyeState.name}",
            onClick = onToggleEye
        )
    }
}

/**
 * Spec 5.3: 3-state eye icon with smooth crossfade + subtle scale transition.
 */
@Composable
private fun LayerEyeButton(
    state: LayerEyeState,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(DvSpacing.compactButton)
            .clip(DvShapes.button)
            .background(if (isHovered) colors.hover else Color.Transparent)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        AnimatedContent(
            targetState = state,
            transitionSpec = {
                (fadeIn(motion.fastTween()) + scaleIn(motion.snappySpring(), initialScale = 0.84f)) togetherWith
                    fadeOut(motion.fastTween())
            },
            label = "layerEyeTransition"
        ) { targetState ->
            when (targetState) {
                LayerEyeState.ON -> {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = contentDescription,
                        tint = colors.text2,
                        modifier = Modifier.size(19.dp)
                    )
                }

                LayerEyeState.PARTIAL -> {
                    val accentCol = colors.accent
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        val sw = 1.8.dp.toPx()
                        val arcPath = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.08f, h * 0.50f)
                            quadraticTo(w * 0.50f, h * 0.14f, w * 0.92f, h * 0.50f)
                            quadraticTo(w * 0.50f, h * 0.86f, w * 0.08f, h * 0.50f)
                            close()
                        }
                        drawPath(arcPath, color = accentCol.copy(alpha = 0.88f), style = Stroke(width = sw))
                        drawLine(
                            color = accentCol,
                            start = Offset(w * 0.34f, h * 0.50f),
                            end = Offset(w * 0.66f, h * 0.50f),
                            strokeWidth = 2.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                LayerEyeState.DIMMED -> {
                    // Custom crisp half-pupil eye icon @ 68% alpha (Spec 5.3 & 7)
                    Canvas(
                        modifier = Modifier
                            .size(20.dp)
                            .alpha(0.68f)
                    ) {
                        val w = size.width
                        val h = size.height
                        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
                        val eyeColor = colors.accent
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.10f, h * 0.50f)
                            quadraticTo(w * 0.50f, h * 0.12f, w * 0.90f, h * 0.50f)
                            quadraticTo(w * 0.50f, h * 0.88f, w * 0.10f, h * 0.50f)
                            close()
                        }
                        drawPath(path = path, color = eyeColor, style = stroke)
                        val r = w * 0.16f
                        drawCircle(color = eyeColor, radius = r, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                        drawArc(
                            color = eyeColor,
                            startAngle = 90f,
                            sweepAngle = 180f,
                            useCenter = true,
                            topLeft = Offset(w * 0.5f - r, h * 0.5f - r),
                            size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f)
                        )
                    }
                }

                LayerEyeState.OFF -> {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = contentDescription,
                        tint = colors.text3.copy(alpha = 0.55f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

/**
 * 3.12 DvLayerDetail — Indented 22dp, `card` (18dp) shape, `soft` background, 10dp padding.
 * Row 1: Solo chip, ↑ / ↓ (40dp) precision reorder, "Naar map…" move popover.
 * Row 2 (PSD): Dekking label + DvSlider (0..100%) + mono %.
 * Row 3: calm hint ("Sleep de rij om te herordenen, of gebruik de pijlen.").
 */
@Composable
private fun DvLayerDetail(
    item: PanelLayerItem,
    folderDestinations: List<PanelFolderDestination>,
    onSolo: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveIntoFolder: (PanelFolderDestination) -> Unit,
    onSetOpacityPercent: ((Int) -> Unit)?
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    var showMoveMenu by remember { mutableStateOf(false) }

    // Filter out self and own descendants to prevent cycles (Spec 5.6)
    val validDestinations = remember(folderDestinations, item.memberIds) {
        folderDestinations.filter { dest ->
            dest.folderIds.isEmpty() || dest.folderIds.none { it in item.memberIds }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 22.dp, top = 4.dp, bottom = 6.dp)
            .clip(DvShapes.card)
            .background(colors.soft)
            .padding(10.dp)
    ) {
        // Row 1: Solo + Up/Down + Move to folder…
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            DvChip(
                label = strings.solo,
                selected = item.isSoloed,
                onClick = onSolo
            )
            DvIconButton(
                icon = Icons.Default.ArrowUpward,
                contentDescription = strings.moveUp,
                size = DvIconButtonSize.COMPACT,
                enabled = item.moveUpTargetIds != null,
                onClick = onMoveUp
            )
            DvIconButton(
                icon = Icons.Default.ArrowDownward,
                contentDescription = strings.moveDown,
                size = DvIconButtonSize.COMPACT,
                enabled = item.moveDownTargetIds != null,
                onClick = onMoveDown
            )

            Spacer(modifier = Modifier.weight(1f))

            if (validDestinations.isNotEmpty()) {
                Box {
                    DvChip(
                        label = "${strings.moveToLabel}…",
                        leadingIcon = Icons.AutoMirrored.Filled.DriveFileMove,
                        selected = showMoveMenu,
                        onClick = { showMoveMenu = !showMoveMenu }
                    )

                    if (showMoveMenu) {
                        Popup(
                            alignment = Alignment.BottomEnd,
                            onDismissRequest = { showMoveMenu = false },
                            properties = PopupProperties(focusable = true)
                        ) {
                            Box(modifier = Modifier.padding(bottom = 42.dp)) {
                                DvMenuContainer(
                                    transformOrigin = TransformOrigin(0.9f, 1f),
                                    modifier = Modifier.widthIn(min = 210.dp, max = 270.dp)
                                ) {
                                    validDestinations.forEach { dest ->
                                        val isTop = dest.groupPath.isEmpty() && dest.parentObjNum == null
                                        DvTextButton(
                                            text = dest.label,
                                            leadingIcon = if (isTop) Icons.Default.Home else Icons.Default.Folder,
                                            fillWidth = true,
                                            height = 42.dp,
                                            modifier = Modifier.padding(start = (dest.depth * 10).dp),
                                            onClick = {
                                                showMoveMenu = false
                                                onMoveIntoFolder(dest)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Row 2: Live PSD Opacity Slider
        if (item.opacityPercent != null && onSetOpacityPercent != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.opacityLabel,
                    color = colors.text2,
                    style = DvType.hintMedium,
                    modifier = Modifier.padding(end = 8.dp)
                )
                DvSlider(
                    value = item.opacityPercent.toFloat(),
                    onValueChange = { onSetOpacityPercent(it.roundToInt().coerceIn(0, 100)) },
                    valueRange = 0f..100f,
                    valueLabel = "${item.opacityPercent}%",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Row 3: Calm reorder hint
        Text(
            text = strings.layerReorderDragHint,
            color = colors.text3,
            style = DvType.hint
        )
    }
}

@Composable
private fun SaveViewPresetDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier.widthIn(min = 300.dp, max = 400.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = strings.saveView,
                    color = colors.text,
                    style = DvType.title
                )
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(DvShapes.control)
                        .background(colors.soft)
                        .padding(horizontal = 14.dp)
                ) {
                    if (name.isEmpty()) {
                        Text(
                            text = strings.presetNamePlaceholder,
                            color = colors.text3,
                            style = DvType.body
                        )
                    }
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        textStyle = DvType.body.copy(color = colors.text),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(text = strings.cancel, onClick = onDismiss)
                    DvTextButton(
                        text = strings.save,
                        primary = true,
                        enabled = name.trim().isNotEmpty(),
                        onClick = { onSave(name.trim()) }
                    )
                }
            }
        }
    }
}
