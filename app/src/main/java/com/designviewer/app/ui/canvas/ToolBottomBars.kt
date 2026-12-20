package com.designviewer.app.ui.canvas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.model.AnnotationToolType
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.model.ColorSample
import com.designviewer.app.model.CompareMode
import com.designviewer.app.model.DetectedScaleBar
import com.designviewer.app.model.MeasureLine
import com.designviewer.app.model.MeasureMode
import com.designviewer.app.model.MeasureShape
import com.designviewer.app.model.MeasureUnit
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.TakeoffCategory
import com.designviewer.app.model.ToolMath
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvColorDot
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvSlider
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.components.rejectPalmTouches
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSketchColors
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * 4.2 Per-tool floating bottom bar (`bar` 32dp, height 64dp, centered 20dp from bottom).
 */
@Composable
fun StilleToolBottomBar(
    toolMode: CanvasToolMode,
    language: AppLanguage,
    // Sketch
    activeColorArgb: Int,
    activeStrokeNorm: Float,
    activeAnnotationTool: AnnotationToolType = AnnotationToolType.PEN,
    isEraser: Boolean,
    showAnnotations: Boolean,
    hasAnnotations: Boolean,
    canUndoAnnotations: Boolean = hasAnnotations,
    canRedoAnnotations: Boolean = false,
    onSelectColor: (Int) -> Unit,
    onSelectStrokeNorm: (Float) -> Unit,
    onSelectAnnotationTool: (AnnotationToolType) -> Unit = {},
    onToggleEraser: () -> Unit,
    onUndoAnnotation: () -> Unit,
    onRedoAnnotation: () -> Unit = {},
    onClearAnnotations: () -> Unit,
    onToggleShowAnnotations: () -> Unit,
    // Measure
    measureMode: MeasureMode = MeasureMode.LINE,
    measureLine: MeasureLine?,
    measurePoints: List<Pair<Float, Float>> = emptyList(),
    measureUnit: MeasureUnit,
    calibration: ScaleCalibration?,
    detectedScaleBar: DetectedScaleBar? = null,
    isDetectingScale: Boolean = false,
    pageWidthPt: Float? = null,
    canvasAspectRatio: Float = 1f,
    onSelectMeasureMode: (MeasureMode) -> Unit = {},
    onSelectMeasureUnit: (MeasureUnit) -> Unit,
    onSetCalibration: (ScaleCalibration) -> Unit,
    onApplyScaleRatio: (Int) -> Unit = {},
    onDetectScaleBar: () -> Unit = {},
    onUndoMeasurePoint: () -> Unit = {},
    onClearMeasure: () -> Unit,
    onSaveMeasurement: () -> Unit = {},
    onOpenRegister: () -> Unit = {},
    takeoffCategories: List<TakeoffCategory> = emptyList(),
    activeTakeoffCategoryId: String = "trees",
    onSelectTakeoffCategory: (String) -> Unit = {},
    onUndoTakeoffMarker: () -> Unit = {},
    // Pipette
    sampledColor: ColorSample?,
    onCopyValue: (String) -> Unit,
    // Compare (A/B + 2-File Revisions)
    compareSplit: Float,
    compareMode: CompareMode = CompareMode.SPLIT,
    hasRevisionB: Boolean = false,
    compareOverlayAlpha: Float = 0.5f,
    onCompareSplitChanged: (Float) -> Unit,
    onSnapshotCompareBefore: () -> Unit,
    onSelectCompareMode: (CompareMode) -> Unit = {},
    onCompareOverlayAlphaChanged: (Float) -> Unit = {},
    onNudgeCompareOffset: (Float, Float) -> Unit = { _, _ -> },
    onResetCompareAlign: () -> Unit = {},
    onOpenRevisionB: () -> Unit = {},
    // Review Pins
    pinsCount: Int = 0,
    onOpenPinsList: () -> Unit = {},
    // Common
    onExitTool: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalDvMotion.current

    DvFloatingSurface(
        shape = DvShapes.bar,
        modifier = modifier
            .height(DvSpacing.barHeight)
            .rejectPalmTouches(enabled = true)
            .animateContentSize(animationSpec = motion.crispSpring())
    ) {
        AnimatedContent(
            targetState = toolMode,
            transitionSpec = {
                (fadeIn(motion.enterTween()) + scaleIn(motion.crispSpring(), initialScale = 0.97f)) togetherWith
                    fadeOut(motion.fastTween())
            },
            label = "toolBottomBarMode"
        ) { targetMode ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
            ) {
                when (targetMode) {
                    CanvasToolMode.ANNOTATE -> SketchBarContent(
                        activeColorArgb = activeColorArgb,
                        activeStrokeNorm = activeStrokeNorm,
                        activeAnnotationTool = activeAnnotationTool,
                        isEraser = isEraser,
                        showAnnotations = showAnnotations,
                        hasAnnotations = hasAnnotations,
                        canUndoAnnotations = canUndoAnnotations,
                        canRedoAnnotations = canRedoAnnotations,
                        onSelectColor = onSelectColor,
                        onSelectStrokeNorm = onSelectStrokeNorm,
                        onSelectAnnotationTool = onSelectAnnotationTool,
                        onToggleEraser = onToggleEraser,
                        onUndoAnnotation = onUndoAnnotation,
                        onRedoAnnotation = onRedoAnnotation,
                        onClearAnnotations = onClearAnnotations,
                        onToggleShowAnnotations = onToggleShowAnnotations,
                        onExitTool = onExitTool
                    )

                    CanvasToolMode.MEASURE -> MeasureBarContent(
                        language = language,
                        measureMode = measureMode,
                        measureLine = measureLine,
                        measurePoints = measurePoints,
                        measureUnit = measureUnit,
                        calibration = calibration,
                        detectedScaleBar = detectedScaleBar,
                        isDetectingScale = isDetectingScale,
                        pageWidthPt = pageWidthPt,
                        canvasAspectRatio = canvasAspectRatio,
                        onSelectMeasureMode = onSelectMeasureMode,
                        onSelectMeasureUnit = onSelectMeasureUnit,
                        onSetCalibration = onSetCalibration,
                        onApplyScaleRatio = onApplyScaleRatio,
                        onDetectScaleBar = onDetectScaleBar,
                        onUndoMeasurePoint = onUndoMeasurePoint,
                        onClearMeasure = onClearMeasure,
                        onSaveMeasurement = onSaveMeasurement,
                        onOpenRegister = onOpenRegister,
                        takeoffCategories = takeoffCategories,
                        activeTakeoffCategoryId = activeTakeoffCategoryId,
                        onSelectTakeoffCategory = onSelectTakeoffCategory,
                        onUndoTakeoffMarker = onUndoTakeoffMarker,
                        onExitTool = onExitTool
                    )

                    CanvasToolMode.EYEDROPPER -> PipetteBarContent(
                        sampledColor = sampledColor,
                        onCopyValue = onCopyValue,
                        onExitTool = onExitTool
                    )

                    CanvasToolMode.COMPARE -> CompareBarContent(
                        compareSplit = compareSplit,
                        compareMode = compareMode,
                        hasRevisionB = hasRevisionB,
                        compareOverlayAlpha = compareOverlayAlpha,
                        onCompareSplitChanged = onCompareSplitChanged,
                        onSnapshotCompareBefore = onSnapshotCompareBefore,
                        onSelectCompareMode = onSelectCompareMode,
                        onCompareOverlayAlphaChanged = onCompareOverlayAlphaChanged,
                        onNudgeCompareOffset = onNudgeCompareOffset,
                        onResetCompareAlign = onResetCompareAlign,
                        onOpenRevisionB = onOpenRevisionB,
                        onExitTool = onExitTool
                    )

                    CanvasToolMode.REVIEW_PINS -> ReviewPinsBarContent(
                        pinsCount = pinsCount,
                        onOpenPinsList = onOpenPinsList,
                        onExitTool = onExitTool
                    )

                    CanvasToolMode.PAN_ZOOM -> Unit
                }
            }
        }
    }
}

@Composable
private fun SketchBarContent(
    activeColorArgb: Int,
    activeStrokeNorm: Float,
    activeAnnotationTool: AnnotationToolType,
    isEraser: Boolean,
    showAnnotations: Boolean,
    hasAnnotations: Boolean,
    canUndoAnnotations: Boolean,
    canRedoAnnotations: Boolean,
    onSelectColor: (Int) -> Unit,
    onSelectStrokeNorm: (Float) -> Unit,
    onSelectAnnotationTool: (AnnotationToolType) -> Unit,
    onToggleEraser: () -> Unit,
    onUndoAnnotation: () -> Unit,
    onRedoAnnotation: () -> Unit,
    onClearAnnotations: () -> Unit,
    onToggleShowAnnotations: () -> Unit,
    onExitTool: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current
    var confirmingClear by remember { mutableStateOf(false) }

    // 3s confirmation window for "Clear all" -> "Zeker?"
    LaunchedEffect(confirmingClear) {
        if (confirmingClear) {
            delay(3000L)
            confirmingClear = false
        }
    }

    // Cluster 1: Pen / Highlighter / Straight Line / Arrow + Eraser
    val toolOptions = listOf(
        Triple(AnnotationToolType.PEN, Icons.Default.Edit, strings.sketchToolPen),
        Triple(AnnotationToolType.HIGHLIGHTER, Icons.Default.Brush, strings.sketchToolHighlighter),
        Triple(AnnotationToolType.LINE, Icons.Default.HorizontalRule, strings.sketchToolLine),
        Triple(AnnotationToolType.ARROW, Icons.Default.NorthEast, strings.sketchToolArrow)
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(DvShapes.button)
            .background(colors.soft)
            .padding(3.dp)
    ) {
        toolOptions.forEach { (toolType, toolIcon, label) ->
            val isToolSelected = !isEraser && activeAnnotationTool == toolType
            val toolInteraction = remember { MutableInteractionSource() }
            val isHovered by toolInteraction.collectIsHoveredAsState()
            val bg by animateColorAsState(
                targetValue = when {
                    isToolSelected -> colors.solid
                    isHovered -> colors.hover
                    else -> Color.Transparent
                },
                animationSpec = motion.fastTween(),
                label = "sketchToolBg"
            )
            val tint by animateColorAsState(
                targetValue = if (isToolSelected) colors.accent else colors.text2,
                animationSpec = motion.fastTween(),
                label = "sketchToolTint"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(DvShapes.control)
                    .background(bg)
                    .hoverable(toolInteraction)
                    .clickable(
                        role = Role.RadioButton,
                        interactionSource = toolInteraction,
                        indication = null,
                        onClick = { onSelectAnnotationTool(toolType) }
                    )
                    .semantics { selected = isToolSelected }
            ) {
                Icon(
                    imageVector = toolIcon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.width(4.dp))

    EraserToolButton(
        selected = isEraser,
        contentDescription = strings.eraser,
        onClick = onToggleEraser
    )

    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .width(1.dp)
            .height(26.dp)
            .background(colors.hairlineBorder)
    )

    // Cluster 2: 6 Color dots + 3 ink-colored thickness dots
    Row(verticalAlignment = Alignment.CenterVertically) {
        val colorNames = listOf("Red", "Blue", "Orange", "Green", "White", "Black")
        DvSketchColors.forEachIndexed { idx, color ->
            val argb = color.toArgb()
            DvColorDot(
                color = color,
                selected = !isEraser && activeColorArgb == argb,
                contentDescription = colorNames.getOrElse(idx) { "Color" },
                onClick = { onSelectColor(argb) }
            )
        }
    }

    Spacer(modifier = Modifier.width(6.dp))

    val sizes = listOf(
        Triple(0.0025f, 6.dp, strings.strokeThin),
        Triple(0.0045f, 10.dp, strings.strokeMedium),
        Triple(0.0080f, 15.dp, strings.strokeThick)
    )
    val selectedSize = sizes.minByOrNull { abs(it.first - activeStrokeNorm) }?.first ?: 0.0045f
    val inkColor = Color(activeColorArgb)
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(DvShapes.button)
            .background(colors.soft)
            .padding(3.dp)
    ) {
        sizes.forEach { (normVal, dotDp, _) ->
            val isSelected = selectedSize == normVal
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            val cellBg by animateColorAsState(
                targetValue = when {
                    isSelected -> colors.solid
                    isHovered -> colors.hover
                    else -> Color.Transparent
                },
                animationSpec = motion.fastTween(),
                label = "strokeCellBg"
            )
            val dotColor by animateColorAsState(
                targetValue = if (isSelected) inkColor else colors.text2.copy(alpha = 0.72f),
                animationSpec = motion.fastTween(),
                label = "strokeDotColor"
            )
            val dotScale by animateFloatAsState(
                targetValue = if (isSelected) 1.08f else 1f,
                animationSpec = motion.snappySpring(),
                label = "strokeDotScale"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(DvShapes.control)
                    .background(cellBg)
                    .hoverable(interactionSource)
                    .clickable(
                        role = Role.RadioButton,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelectStrokeNorm(normVal) }
                    )
                    .semantics { selected = isSelected }
            ) {
                val contrastStroke = if (colors.isDark) Color(0x5CFFFFFF) else Color(0x4A14181F)
                Box(
                    modifier = Modifier
                        .size(dotDp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .background(dotColor)
                        .drawBehind {
                            if (isSelected) {
                                drawCircle(
                                    color = contrastStroke,
                                    radius = size.minDimension / 2f - 0.5.dp.toPx(),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                        }
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .width(1.dp)
            .height(26.dp)
            .background(colors.hairlineBorder)
    )

    // Cluster 3: Undo, Redo, Toggle visibility, Safe Clear All
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DvSpacing.clusterGap)
    ) {
        DvIconButton(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = strings.undo,
            enabled = canUndoAnnotations,
            onClick = onUndoAnnotation
        )
        DvIconButton(
            icon = Icons.AutoMirrored.Filled.Redo,
            contentDescription = strings.redo,
            enabled = canRedoAnnotations,
            onClick = onRedoAnnotation
        )
        DvIconButton(
            icon = if (showAnnotations) Icons.Default.Visibility else Icons.Default.VisibilityOff,
            contentDescription = if (showAnnotations) strings.hideSketches else strings.showSketches,
            selected = !showAnnotations,
            onClick = onToggleShowAnnotations
        )
        AnimatedContent(
            targetState = confirmingClear,
            transitionSpec = {
                (fadeIn(motion.fastTween()) + scaleIn(motion.snappySpring(), initialScale = 0.92f)) togetherWith
                    fadeOut(motion.fastTween())
            },
            label = "clearConfirmSwap"
        ) { confirming ->
            if (confirming) {
                DvTextButton(
                    text = strings.clearAllConfirm,
                    destructive = true,
                    onClick = {
                        confirmingClear = false
                        onClearAnnotations()
                    }
                )
            } else {
                DvIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = strings.clear,
                    enabled = hasAnnotations,
                    onClick = { confirmingClear = true }
                )
            }
        }
    }

    // Clear vertical hairline separator between drawing actions and Close (X)
    Box(
        modifier = Modifier
            .padding(horizontal = 10.dp)
            .width(1.dp)
            .height(28.dp)
            .background(colors.hairlineBorder)
    )

    // Close button
    DvIconButton(
        icon = Icons.Default.Close,
        contentDescription = strings.close,
        onClick = onExitTool
    )
}

/**
 * Custom recognizable slanted block eraser icon (replaces generic magic wand).
 */
@Composable
private fun EraserToolButton(
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg by animateColorAsState(
        targetValue = when {
            selected -> colors.accentTint
            isHovered -> colors.hover
            else -> Color.Transparent
        },
        animationSpec = tween(motion.fastMs),
        label = "eraserBtnBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected -> colors.accent
            isHovered -> colors.text
            else -> colors.text2
        },
        animationSpec = tween(motion.fastMs),
        label = "eraserBtnFg"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(DvSpacing.iconButton)
            .clip(DvShapes.button)
            .background(bg)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.selected = selected }
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            val sw = 1.8.dp.toPx()
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

            // Slanted eraser block body
            val body = Path().apply {
                moveTo(w * 0.56f, h * 0.16f)
                lineTo(w * 0.88f, h * 0.48f)
                lineTo(w * 0.48f, h * 0.86f)
                lineTo(w * 0.24f, h * 0.86f)
                lineTo(w * 0.12f, h * 0.74f)
                lineTo(w * 0.12f, h * 0.60f)
                close()
            }
            // Shaded top half of the eraser sleeve
            val sleeve = Path().apply {
                moveTo(w * 0.56f, h * 0.16f)
                lineTo(w * 0.88f, h * 0.48f)
                lineTo(w * 0.66f, h * 0.69f)
                lineTo(w * 0.34f, h * 0.37f)
                close()
            }
            drawPath(sleeve, color = fg.copy(alpha = 0.26f))
            drawPath(body, color = fg, style = stroke)
            // Diagonal divider line between rubber tip and sleeve
            drawLine(
                color = fg,
                start = Offset(w * 0.34f, h * 0.37f),
                end = Offset(w * 0.66f, h * 0.69f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            // Ground erase line at bottom-right
            drawLine(
                color = fg,
                start = Offset(w * 0.48f, h * 0.86f),
                end = Offset(w * 0.88f, h * 0.86f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeasureBarContent(
    language: AppLanguage,
    measureMode: MeasureMode,
    measureLine: MeasureLine?,
    measurePoints: List<Pair<Float, Float>>,
    measureUnit: MeasureUnit,
    calibration: ScaleCalibration?,
    detectedScaleBar: DetectedScaleBar?,
    isDetectingScale: Boolean,
    pageWidthPt: Float?,
    canvasAspectRatio: Float,
    onSelectMeasureMode: (MeasureMode) -> Unit,
    onSelectMeasureUnit: (MeasureUnit) -> Unit,
    onSetCalibration: (ScaleCalibration) -> Unit,
    onApplyScaleRatio: (Int) -> Unit,
    onDetectScaleBar: () -> Unit,
    onUndoMeasurePoint: () -> Unit,
    onClearMeasure: () -> Unit,
    onSaveMeasurement: () -> Unit,
    onOpenRegister: () -> Unit,
    takeoffCategories: List<TakeoffCategory>,
    activeTakeoffCategoryId: String,
    onSelectTakeoffCategory: (String) -> Unit,
    onUndoTakeoffMarker: () -> Unit,
    onExitTool: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    var showCalibratePopover by remember { mutableStateOf(false) }
    var knownInput by remember { mutableStateOf("100") }

    // Automatically open quick length confirmation popover when a visual scale bar is detected
    LaunchedEffect(detectedScaleBar) {
        if (detectedScaleBar != null) {
            detectedScaleBar.suggestedRealValue?.let { v ->
                knownInput = if (v % 1f == 0f) v.toInt().toString() else v.toString()
            }
            showCalibratePopover = true
        }
    }

    val isoLen = measureLine?.isotropicLength(canvasAspectRatio) ?: 0f
    val hasValidLine = measureLine != null && isoLen > 0.002f

    fun applyLineLength(knownValue: Float) {
        if (knownValue > 0f && hasValidLine) {
            onSetCalibration(
                ScaleCalibration(
                    normDistancePerUnit = isoLen / knownValue,
                    unitLabel = measureUnit.label,
                    sourceLabel = if (detectedScaleBar != null) strings.scaleBarLengthTitle else null
                )
            )
            showCalibratePopover = false
        }
    }

    // Mode segmented control: Line / Path / Area / Count Takeoff
    DvSegmented(
        options = listOf(
            MeasureMode.LINE to strings.measureModeLine,
            MeasureMode.PATH to strings.measureModePath,
            MeasureMode.AREA to strings.measureModeArea,
            MeasureMode.COUNT to strings.takeoffCountMode
        ),
        selected = measureMode,
        onSelect = onSelectMeasureMode
    )

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    if (measureMode == MeasureMode.COUNT) {
        val cats = takeoffCategories.ifEmpty {
            listOf(
                TakeoffCategory("trees", strings.takeoffTrees, 0xFF2FB67C.toInt()),
                TakeoffCategory("benches", strings.takeoffBenches, 0xFFF5A524.toInt()),
                TakeoffCategory("parking", strings.takeoffParking, 0xFF3E7BFA.toInt()),
                TakeoffCategory("lights", strings.takeoffLights, 0xFF9C7AFF.toInt())
            )
        }
        cats.forEach { cat ->
            val localized = when (cat.id) {
                "trees" -> strings.takeoffTrees
                "benches" -> strings.takeoffBenches
                "parking" -> strings.takeoffParking
                "lights" -> strings.takeoffLights
                else -> cat.label
            }
            DvChip(
                label = localized,
                selected = activeTakeoffCategoryId == cat.id,
                onClick = { onSelectTakeoffCategory(cat.id) }
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        DvIconButton(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = strings.undoPoint,
            onClick = onUndoTakeoffMarker
        )
        DvTextButton(
            text = strings.registerBtn,
            leadingIcon = Icons.AutoMirrored.Filled.ListAlt,
            onClick = onOpenRegister
        )
        Spacer(modifier = Modifier.width(4.dp))
        DvIconButton(
            icon = Icons.Default.Close,
            contentDescription = strings.close,
            onClick = {
                showCalibratePopover = false
                onExitTool()
            }
        )
        return
    }

    // Units segmented control: m / cm / mm
    DvSegmented(
        options = listOf(
            MeasureUnit.M to MeasureUnit.M.label,
            MeasureUnit.CM to MeasureUnit.CM.label,
            MeasureUnit.MM to MeasureUnit.MM.label
        ),
        selected = measureUnit,
        onSelect = onSelectMeasureUnit
    )

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    // Compact neutral scale indicator pill (1:N when calibrated, muted "Niet geijkt" otherwise)
    val scaleBadgeText = when {
        calibration?.scaleRatio != null -> "1:${calibration.scaleRatio}"
        calibration != null -> strings.calibratedLabel
        else -> strings.uncalibratedLabel
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(34.dp)
            .clip(DvShapes.control)
            .background(if (calibration != null) colors.accentTint else colors.soft)
            .clickable(enabled = hasValidLine || pageWidthPt != null, role = Role.Button) {
                showCalibratePopover = !showCalibratePopover
            }
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = scaleBadgeText,
            color = if (calibration != null) colors.accent else colors.text3,
            style = DvType.valueSmall,
            maxLines = 1
        )
    }

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    // Auto-detect scale bar / scale ratio button
    if (isDetectingScale) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            CircularProgressIndicator(
                color = colors.accent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = strings.detectingScale,
                color = colors.text2,
                style = DvType.label
            )
        }
    } else {
        DvTextButton(
            text = strings.detectScaleBtn,
            leadingIcon = Icons.Default.CenterFocusStrong,
            selected = detectedScaleBar != null,
            onClick = onDetectScaleBar
        )
    }

    Spacer(modifier = Modifier.width(DvSpacing.clusterGap))

    // Calibrate button + floating calibration popover (quick scale-bar lengths + 1:N ratios)
    Box {
        DvTextButton(
            text = strings.calibrateScale,
            selected = showCalibratePopover || calibration != null,
            enabled = hasValidLine || pageWidthPt != null,
            onClick = { showCalibratePopover = !showCalibratePopover }
        )

        if (showCalibratePopover) {
            Popup(
                alignment = Alignment.BottomCenter,
                onDismissRequest = { showCalibratePopover = false },
                properties = PopupProperties(focusable = true)
            ) {
                Box(modifier = Modifier.padding(bottom = 72.dp)) {
                    DvMenuContainer(
                        transformOrigin = TransformOrigin(0.5f, 1f),
                        modifier = Modifier.widthIn(min = 320.dp, max = 420.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            // Section 1: Scale bar / drawn line known length
                            if (hasValidLine) {
                                Text(
                                    text = if (detectedScaleBar != null) strings.scaleBarLengthTitle else strings.knownDistance,
                                    color = colors.text2,
                                    style = DvType.hintMedium
                                )

                                // Quick 1-tap standard lengths in active unit
                                val quickValues = when (measureUnit) {
                                    MeasureUnit.M -> listOf(5f, 10f, 20f, 50f, 100f, 200f, 500f, 1000f)
                                    MeasureUnit.CM -> listOf(10f, 25f, 50f, 100f, 200f, 500f)
                                    MeasureUnit.MM -> listOf(10f, 50f, 100f, 500f, 1000f)
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    quickValues.forEach { qv ->
                                        val label = "${qv.toInt()} ${measureUnit.label}"
                                        DvChip(
                                            label = label,
                                            selected = false,
                                            onClick = { applyLineLength(qv) }
                                        )
                                    }
                                }

                                // Custom length input + Apply
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(DvShapes.control)
                                            .background(colors.soft)
                                            .padding(horizontal = 12.dp)
                                    ) {
                                        if (knownInput.isEmpty()) {
                                            Text(
                                                text = strings.knownDistance,
                                                color = colors.text3,
                                                style = DvType.body,
                                                maxLines = 1
                                            )
                                        }
                                        BasicTextField(
                                            value = knownInput,
                                            onValueChange = { knownInput = it },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            textStyle = DvType.valueSmall.copy(color = colors.text),
                                            cursorBrush = SolidColor(colors.accent),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    Text(
                                        text = measureUnit.label,
                                        color = colors.text2,
                                        style = DvType.bodyMedium
                                    )
                                    DvTextButton(
                                        text = strings.apply,
                                        primary = true,
                                        leadingIcon = Icons.Default.Check,
                                        onClick = {
                                            val parsed = knownInput.trim().replace(',', '.').toFloatOrNull()
                                            if (parsed != null && parsed > 0f) {
                                                applyLineLength(parsed)
                                            }
                                        }
                                    )
                                }
                            }

                            // Section 2: Direct Drawing Scale 1:N picker (exact for PDF/AI with physical paper size)
                            if (pageWidthPt != null) {
                                Text(
                                    text = strings.drawingScaleTitle,
                                    color = colors.text2,
                                    style = DvType.hintMedium
                                )
                                val commonRatios = listOf(50, 100, 200, 250, 500, 1000, 2500, 5000, 10000)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    commonRatios.forEach { denom ->
                                        DvChip(
                                            label = "1:$denom",
                                            selected = calibration?.scaleRatio == denom,
                                            onClick = {
                                                onApplyScaleRatio(denom)
                                                showCalibratePopover = false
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
    }

    if (measureMode != MeasureMode.LINE && measurePoints.isNotEmpty()) {
        Spacer(modifier = Modifier.width(DvSpacing.clusterGap))
        DvIconButton(
            icon = Icons.AutoMirrored.Filled.Undo,
            contentDescription = strings.undoPoint,
            onClick = {
                showCalibratePopover = false
                onUndoMeasurePoint()
            }
        )
    }

    if (measureLine != null || measurePoints.isNotEmpty()) {
        Spacer(modifier = Modifier.width(DvSpacing.clusterGap))
        DvIconButton(
            icon = Icons.Default.BookmarkAdd,
            contentDescription = strings.save,
            onClick = onSaveMeasurement
        )
        DvIconButton(
            icon = Icons.Default.DeleteOutline,
            contentDescription = strings.clear,
            onClick = {
                showCalibratePopover = false
                onClearMeasure()
            }
        )
    }

    DvTextButton(
        text = strings.registerBtn,
        leadingIcon = Icons.AutoMirrored.Filled.ListAlt,
        onClick = onOpenRegister
    )

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    DvIconButton(
        icon = Icons.Default.Close,
        contentDescription = strings.close,
        onClick = {
            showCalibratePopover = false
            onExitTool()
        }
    )
}

@Composable
private fun PipetteBarContent(
    sampledColor: ColorSample?,
    onCopyValue: (String) -> Unit,
    onExitTool: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    var copiedSlot by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(copiedSlot) {
        if (copiedSlot != null) {
            delay(1600L)
            copiedSlot = null
        }
    }

    // 36dp color swatch
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(DvShapes.control)
            .background(sampledColor?.let { Color(it.argb) } ?: colors.soft)
            .drawBehind {
                drawRoundRect(
                    color = Color(0x4014181F),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
    ) {
        if (sampledColor == null) {
            Icon(
                imageVector = Icons.Default.Colorize,
                contentDescription = null,
                tint = colors.text3,
                modifier = Modifier.size(18.dp)
            )
        }
    }

    Spacer(modifier = Modifier.width(12.dp))

    if (sampledColor == null) {
        Text(
            text = strings.tapArtworkToPick,
            color = colors.text2,
            style = DvType.body,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    } else {
        val hexVal = sampledColor.hex
        val rgbVal = "${sampledColor.r}, ${sampledColor.g}, ${sampledColor.b}"
        val cmykVal = "${sampledColor.c} · ${sampledColor.m} · ${sampledColor.y} · ${sampledColor.k}"

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PipetteValueButton(
                label = if (copiedSlot == "HEX") strings.copiedLabel else "HEX",
                value = hexVal,
                isCopied = copiedSlot == "HEX",
                onClick = {
                    copiedSlot = "HEX"
                    onCopyValue(hexVal)
                }
            )
            PipetteValueButton(
                label = if (copiedSlot == "RGB") strings.copiedLabel else "RGB",
                value = rgbVal,
                isCopied = copiedSlot == "RGB",
                onClick = {
                    copiedSlot = "RGB"
                    onCopyValue("rgb($rgbVal)")
                }
            )
            PipetteValueButton(
                label = if (copiedSlot == "CMYK") strings.copiedLabel else "CMYK",
                value = cmykVal,
                isCopied = copiedSlot == "CMYK",
                onClick = {
                    copiedSlot = "CMYK"
                    onCopyValue("cmyk(${sampledColor.c}%, ${sampledColor.m}%, ${sampledColor.y}%, ${sampledColor.k}%)")
                }
            )
        }
    }

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    DvIconButton(
        icon = Icons.Default.Close,
        contentDescription = strings.close,
        onClick = onExitTool
    )
}

@Composable
private fun PipetteValueButton(
    label: String,
    value: String,
    isCopied: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg by animateColorAsState(
        targetValue = when {
            isCopied -> colors.accentTint
            isHovered -> colors.hover
            else -> colors.soft
        },
        animationSpec = tween(motion.fastMs),
        label = "pipetteBtnBg"
    )

    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .height(48.dp)
            .defaultMinSize(minWidth = 86.dp)
            .clip(DvShapes.control)
            .background(bg)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp)
    ) {
        Text(
            text = label,
            color = if (isCopied) colors.accent else colors.text3,
            style = DvType.hintMedium,
            maxLines = 1
        )
        Text(
            text = value,
            color = colors.text,
            style = DvType.valueSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompareBarContent(
    compareSplit: Float,
    compareMode: CompareMode,
    hasRevisionB: Boolean,
    compareOverlayAlpha: Float,
    onCompareSplitChanged: (Float) -> Unit,
    onSnapshotCompareBefore: () -> Unit,
    onSelectCompareMode: (CompareMode) -> Unit,
    onCompareOverlayAlphaChanged: (Float) -> Unit,
    onNudgeCompareOffset: (Float, Float) -> Unit,
    onResetCompareAlign: () -> Unit,
    onOpenRevisionB: () -> Unit,
    onExitTool: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    DvTextButton(
        text = strings.openRevisionB,
        leadingIcon = Icons.Default.FolderOpen,
        selected = hasRevisionB,
        height = 40.dp,
        onClick = onOpenRevisionB
    )

    Spacer(modifier = Modifier.width(6.dp))

    DvSegmented(
        options = listOf(
            CompareMode.SPLIT to strings.compareModeSplit,
            CompareMode.OVERLAY to strings.compareModeOverlay,
            CompareMode.BLINK to strings.compareModeBlink,
            CompareMode.DIFF to strings.compareModeDiff
        ),
        selected = compareMode,
        onSelect = onSelectCompareMode
    )

    Spacer(modifier = Modifier.width(8.dp))

    when (compareMode) {
        CompareMode.SPLIT -> {
            Text(text = strings.aCurrentLabel, color = colors.text, style = DvType.label, maxLines = 1)
            Spacer(modifier = Modifier.width(6.dp))
            DvSlider(
                value = compareSplit * 100f,
                onValueChange = { pct -> onCompareSplitChanged((pct / 100f).coerceIn(0.05f, 0.95f)) },
                valueRange = 5f..95f,
                valueLabel = null,
                modifier = Modifier.width(130.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = strings.bSolutionLabel, color = colors.text2, style = DvType.label, maxLines = 1)
        }
        CompareMode.OVERLAY -> {
            DvSlider(
                value = compareOverlayAlpha * 100f,
                onValueChange = { pct -> onCompareOverlayAlphaChanged((pct / 100f).coerceIn(0f, 1f)) },
                valueRange = 0f..100f,
                modifier = Modifier.width(170.dp)
            )
        }
        else -> Unit
    }

    if (hasRevisionB) {
        Spacer(modifier = Modifier.width(6.dp))
        val step = 0.005f
        DvIconButton(icon = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.alignManual, onClick = { onNudgeCompareOffset(-step, 0f) })
        DvIconButton(icon = Icons.AutoMirrored.Filled.ArrowForward, contentDescription = strings.alignManual, onClick = { onNudgeCompareOffset(step, 0f) })
        DvIconButton(icon = Icons.Default.ArrowUpward, contentDescription = strings.alignManual, onClick = { onNudgeCompareOffset(0f, -step) })
        DvIconButton(icon = Icons.Default.ArrowDownward, contentDescription = strings.alignManual, onClick = { onNudgeCompareOffset(0f, step) })
        DvIconButton(icon = Icons.Default.Refresh, contentDescription = strings.resetLayers, onClick = onResetCompareAlign)
    }

    Spacer(modifier = Modifier.width(DvSpacing.clusterGap))

    DvIconButton(
        icon = Icons.Default.CameraAlt,
        contentDescription = strings.updateBeforeSnapshot,
        onClick = onSnapshotCompareBefore
    )

    DvIconButton(
        icon = Icons.Default.Close,
        contentDescription = strings.close,
        onClick = onExitTool
    )
}

@Composable
private fun ReviewPinsBarContent(
    pinsCount: Int,
    onOpenPinsList: () -> Unit,
    onExitTool: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    Text(
        text = strings.addIssuePin,
        color = colors.text2,
        style = DvType.body,
        modifier = Modifier.padding(horizontal = 8.dp)
    )

    Spacer(modifier = Modifier.width(6.dp))

    DvTextButton(
        text = "${strings.reviewPinsNav} ($pinsCount)",
        leadingIcon = Icons.Default.PushPin,
        selected = pinsCount > 0,
        height = 40.dp,
        onClick = onOpenPinsList
    )

    Spacer(modifier = Modifier.width(DvSpacing.betweenClusterGap))

    DvIconButton(
        icon = Icons.Default.Close,
        contentDescription = strings.close,
        onClick = onExitTool
    )
}
