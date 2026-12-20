package com.designviewer.app.ui.canvas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Straighten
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.model.CanvasToolMode
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.rejectPalmTouches
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Left vertical ToolRail — 6 icon-only 48dp tools with a physically sliding active indicator,
 * vertical scroll safety in short split-screen panes, and crisp side tooltip bubbles on S Pen hover OR long-press.
 */
@Composable
fun ToolRail(
    activeTool: CanvasToolMode,
    onSelectTool: (CanvasToolMode) -> Unit,
    modifier: Modifier = Modifier,
    onRightSide: Boolean = false
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val items: List<Triple<CanvasToolMode, ImageVector?, String>> = listOf(
        Triple(CanvasToolMode.PAN_ZOOM, Icons.Default.PanTool, strings.toolPanHint),
        Triple(CanvasToolMode.ANNOTATE, Icons.Default.Edit, strings.toolSketchHint),
        Triple(CanvasToolMode.MEASURE, Icons.Default.Straighten, strings.toolMeasureHint),
        Triple(CanvasToolMode.EYEDROPPER, Icons.Default.Colorize, strings.toolPipetteHint),
        Triple(CanvasToolMode.COMPARE, null, strings.toolCompareHint),
        Triple(CanvasToolMode.REVIEW_PINS, Icons.Default.AddLocationAlt, strings.reviewPinsNav)
    )

    val itemGap = 4.dp
    val activeIndex = items.indexOfFirst { it.first == activeTool }.coerceAtLeast(0)
    val indicatorOffsetY by animateDpAsState(
        targetValue = (DvSpacing.railButton + itemGap) * activeIndex,
        animationSpec = motion.snappySpring(),
        label = "toolRailIndicatorY"
    )

    DvFloatingSurface(
        shape = DvShapes.panel,
        modifier = modifier.rejectPalmTouches(enabled = true)
    ) {
        Box(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(8.dp)
        ) {
            // Sliding active pill indicator behind the 5 tool buttons
            Box(
                modifier = Modifier
                    .offset(y = indicatorOffsetY)
                    .size(DvSpacing.railButton)
                    .clip(DvShapes.button)
                    .background(colors.accentTint)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(itemGap)
            ) {
                items.forEach { (mode, icon, hintLabel) ->
                    ToolRailItem(
                        icon = icon,
                        isCompareSplit = mode == CanvasToolMode.COMPARE,
                        hintLabel = hintLabel,
                        selected = activeTool == mode,
                        onRightSide = onRightSide,
                        onClick = { onSelectTool(mode) },
                        modifier = Modifier.testTag(DvTestTags.toolRailItem(mode.name))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolRailItem(
    icon: ImageVector?,
    isCompareSplit: Boolean,
    hintLabel: String,
    selected: Boolean,
    onRightSide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    var longPressHintVisible by remember { mutableStateOf(false) }
    LaunchedEffect(longPressHintVisible) {
        if (longPressHintVisible) {
            delay(2000L)
            longPressHintVisible = false
        }
    }

    val showTooltip = isHovered || longPressHintVisible

    val targetBg = when {
        selected -> Color.Transparent // Sliding indicator provides active accentTint
        isPressed -> colors.pressed
        isHovered -> colors.hover
        else -> Color.Transparent
    }
    val targetTint = when {
        selected -> colors.accent
        isHovered || isPressed -> colors.text
        else -> colors.text2
    }
    val bg by animateColorAsState(targetBg, tween(motion.fastMs), label = "railBg")
    val tint by animateColorAsState(targetTint, tween(motion.fastMs), label = "railTint")

    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(DvSpacing.railButton)
                .clip(DvShapes.button)
                .background(bg)
                .hoverable(interactionSource)
                .combinedClickable(
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        longPressHintVisible = false
                        onClick()
                    },
                    onLongClick = { longPressHintVisible = true }
                )
                .semantics { this.selected = selected }
        ) {
            if (isCompareSplit || icon == null) {
                CompareSplitIcon(tint = tint, modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = hintLabel,
                    tint = tint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Crisp floating tooltip bubble beside the rail on S Pen hover or long-press
        if (showTooltip) {
            val offsetX = with(density) { (if (onRightSide) -64.dp else 64.dp).toPx().roundToInt() }
            Popup(
                alignment = if (onRightSide) Alignment.CenterEnd else Alignment.CenterStart,
                offset = IntOffset(offsetX, 0),
                properties = PopupProperties(focusable = false)
            ) {
                val tipAlpha = remember { Animatable(if (motion.reduced) 1f else 0f) }
                val startSlide = with(density) { (if (onRightSide) 6.dp else -6.dp).toPx() }
                val tipSlidePx = remember { Animatable(if (motion.reduced) 0f else startSlide) }
                LaunchedEffect(Unit) {
                    if (!motion.reduced) {
                        launch { tipAlpha.animateTo(1f, motion.fastTween()) }
                        launch { tipSlidePx.animateTo(0f, motion.snappySpring()) }
                    }
                }
                DvFloatingSurface(
                    shape = DvShapes.control,
                    tint = colors.solid,
                    elevation = DvElevation.floatPrimary,
                    modifier = Modifier.graphicsLayer {
                        alpha = tipAlpha.value
                        translationX = tipSlidePx.value
                    }
                ) {
                    Text(
                        text = hintLabel,
                        color = colors.text,
                        style = DvType.label,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

/**
 * Custom split-rectangle [ | ] icon so Compare A/B is visually unmistakable at a glance.
 */
@Composable
private fun CompareSplitIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 1.8.dp.toPx()
        // Outer rounded rectangle
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.10f, h * 0.16f),
            size = Size(w * 0.80f, h * 0.68f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = strokeW)
        )
        // Left shaded half A
        drawRoundRect(
            color = tint.copy(alpha = 0.24f),
            topLeft = Offset(w * 0.14f, h * 0.20f),
            size = Size(w * 0.36f, h * 0.60f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
        // Center vertical split line
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.08f),
            end = Offset(w * 0.50f, h * 0.92f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        // Small left & right handle ticks
        drawLine(
            color = tint,
            start = Offset(w * 0.34f, h * 0.50f),
            end = Offset(w * 0.43f, h * 0.50f),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.57f, h * 0.50f),
            end = Offset(w * 0.66f, h * 0.50f),
            strokeWidth = strokeW * 0.85f,
            cap = StrokeCap.Round
        )
    }
}
