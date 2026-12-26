package com.designviewer.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.computeMenuOriginOffsetSign
import com.designviewer.app.model.computeToggleSquashScale
import com.designviewer.app.model.snapSliderToMagneticDetent
import com.designviewer.app.ui.motion.VellumDotMatrixLoader
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import kotlin.math.roundToInt

/**
 * 3.1 DvFloatingSurface — borderless glass plane with dual-layer soft shadow (`elevFloat`).
 */
@Composable
fun DvFloatingSurface(
    shape: Shape = DvShapes.pill,
    elevation: Dp = DvElevation.floatPrimary,
    tint: Color = LocalDvColors.current.glass,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDvColors.current
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = colors.shadowAmbient,
                spotColor = colors.shadowSpot,
                clip = false
            )
            .clip(shape)
            .background(tint)
            .border(BorderStroke(1.dp, colors.hairlineBorder), shape),
        content = content
    )
}

/**
 * Focus ring modifier matching spec 3.2 & 7: 2dp accent contour with 2dp offset (keyboard/stylus focus only).
 */
private fun Modifier.dvFocusRing(focused: Boolean, accentColor: Color, cornerRadiusDp: Dp): Modifier {
    if (!focused) return this
    return this.drawBehind {
        val offsetPx = 2.dp.toPx()
        val strokePx = 2.dp.toPx()
        val radiusPx = cornerRadiusDp.toPx() + offsetPx
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(-offsetPx, -offsetPx),
            size = Size(size.width + offsetPx * 2f, size.height + offsetPx * 2f),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = strokePx)
        )
    }
}

enum class DvIconButtonSize(val dp: Dp, val iconDp: Dp) {
    COMPACT(DvSpacing.compactButton, 20.dp),
    STANDARD(DvSpacing.iconButton, 22.dp),
    LARGE(DvSpacing.railButton, 24.dp)
}

/**
 * 3.2 DvIconButton — 40/44/48dp borderless icon button with S Pen hover, pressed, selected & tooltip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DvIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DvIconButtonSize = DvIconButtonSize.STANDARD,
    selected: Boolean = false,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    backgroundOverride: Color? = null,
    tooltipText: String? = contentDescription
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val targetBg = when {
        backgroundOverride != null -> backgroundOverride
        !enabled -> Color.Transparent
        selected -> colors.accentTint
        isPressed -> colors.pressed
        isHovered -> colors.hover
        else -> Color.Transparent
    }
    val targetTint = when {
        !enabled -> colors.text3
        tintOverride != null -> tintOverride
        selected -> colors.accent
        isPressed || isHovered -> colors.text
        else -> colors.text2
    }
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.96f else 1f,
        animationSpec = tween(motion.fastMs),
        label = "dvIconScale"
    )

    val bg by animateColorAsState(targetBg, tween(motion.fastMs), label = "dvIconBg")
    val iconTint by animateColorAsState(targetTint, tween(motion.fastMs), label = "dvIconTint")

    val buttonContent: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size.dp)
                .scale(pressScale)
                .dvFocusRing(isFocused && enabled, colors.accent, 14.dp)
                .clip(DvShapes.button)
                .background(bg)
                .hoverable(interactionSource = interactionSource, enabled = enabled)
                .focusable(enabled = enabled, interactionSource = interactionSource)
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .semantics { this.selected = selected }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(size.iconDp)
            )
        }
    }

    if (!tooltipText.isNullOrBlank()) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = {
                PlainTooltip(
                    containerColor = colors.solid,
                    contentColor = colors.text,
                    shape = DvShapes.control
                ) {
                    Text(text = tooltipText, style = DvType.hintMedium)
                }
            },
            state = rememberTooltipState()
        ) {
            buttonContent()
        }
    } else {
        buttonContent()
    }
}

/**
 * 3.3 DvTextButton — 44dp height borderless text button with optional leading icon.
 */
@Composable
fun DvTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    selected: Boolean = false,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    fillWidth: Boolean = false,
    height: Dp = DvSpacing.iconButton
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val effectiveEnabled = enabled && !isLoading

    val targetBg = when {
        !effectiveEnabled -> if (primary) colors.accent.copy(alpha = 0.38f) else Color.Transparent
        destructive -> colors.warnTint
        primary && isPressed -> colors.accent.copy(alpha = 0.85f)
        primary -> colors.accent
        selected -> colors.accentTint
        isPressed -> colors.pressed
        isHovered -> colors.hover
        else -> Color.Transparent
    }
    val targetContent = when {
        destructive -> colors.warnText
        primary -> colors.onAccent
        selected -> colors.accent
        isPressed || isHovered -> colors.text
        else -> colors.text
    }

    val bg by animateColorAsState(targetBg, tween(motion.fastMs), label = "dvTextBtnBg")
    val fg by animateColorAsState(targetContent, tween(motion.fastMs), label = "dvTextBtnFg")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (fillWidth) Arrangement.Start else Arrangement.Center,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            .dvFocusRing(isFocused && effectiveEnabled, colors.accent, 14.dp)
            .clip(DvShapes.button)
            .background(bg)
            .hoverable(interactionSource = interactionSource, enabled = effectiveEnabled)
            .focusable(enabled = effectiveEnabled, interactionSource = interactionSource)
            .clickable(
                enabled = effectiveEnabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp)
            .alpha(if (effectiveEnabled || primary || isLoading) 1f else 0.38f)
    ) {
        if (isLoading) {
            VellumDotMatrixLoader(compact = true, color = fg)
            Spacer(modifier = Modifier.width(10.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
            text = text,
            color = fg,
            style = DvType.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (fillWidth) Modifier.weight(1f) else Modifier
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = fg.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 3.4 DvChip — 36dp height, `control` 12dp shape, `soft` -> `accentTint`.
 */
@Composable
fun DvChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetBg = when {
        selected -> colors.accentTint
        isPressed -> colors.pressed
        isHovered -> colors.hover
        else -> colors.soft
    }
    val targetFg = when {
        selected -> colors.accent
        isHovered || isPressed -> colors.text
        else -> colors.text2
    }

    val bg by animateColorAsState(targetBg, tween(motion.fastMs), label = "dvChipBg")
    val fg by animateColorAsState(targetFg, tween(motion.fastMs), label = "dvChipFg")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(DvSpacing.chipHeight)
            .clip(DvShapes.control)
            .background(bg)
            .hoverable(interactionSource)
            .clickable(
                role = Role.Tab,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = fg,
            style = DvType.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 3.5 DvSegmented — `soft` container with 3dp padding and 2dp gap; active item in `solid` with soft shadow.
 */
@Composable
fun <T> DvSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    equalWidth: Boolean = false,
    enabled: Boolean = true,
    optionTag: ((T) -> String)? = null
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current

    Row(
        horizontalArrangement = Arrangement.spacedBy(DvSpacing.clusterGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(DvShapes.button)
            .background(colors.soft)
            .padding(3.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()

            val bg by animateColorAsState(
                targetValue = when {
                    isSelected && enabled -> colors.solid
                    isSelected -> colors.solid.copy(alpha = 0.72f)
                    isHovered && enabled -> colors.hover
                    else -> Color.Transparent
                },
                animationSpec = tween(motion.baseMs),
                label = "dvSegBg"
            )
            val fg by animateColorAsState(
                targetValue = if (isSelected && enabled) colors.text else colors.text2,
                animationSpec = tween(motion.baseMs),
                label = "dvSegFg"
            )

            val tag = optionTag?.invoke(value)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                    .then(if (equalWidth) Modifier.weight(1f) else Modifier.defaultMinSize(minWidth = DvSpacing.segmentMinWidth))
                    .height(DvSpacing.segmentHeight)
                    .then(
                        if (isSelected && enabled) {
                            Modifier.shadow(
                                elevation = DvElevation.segmentSelected,
                                shape = DvShapes.control,
                                ambientColor = Color(0x2E000000),
                                spotColor = Color(0x2E000000)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(DvShapes.control)
                    .background(bg)
                    .then(
                        if (isSelected && enabled) {
                            Modifier.border(
                                BorderStroke(1.dp, colors.accent.copy(alpha = 0.45f)),
                                DvShapes.control
                            )
                        } else {
                            Modifier
                        }
                    )
                    .hoverable(interactionSource, enabled = enabled)
                    .clickable(
                        enabled = enabled,
                        role = Role.Tab,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(value) }
                    )
                    .semantics { this.selected = isSelected }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = label,
                    color = fg,
                    style = DvType.label,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 3.6 DvColorDot — 44dp touch target, 24dp visual dot with subtle inset ring, scales to 120% + 5dp accentTint ring.
 */
@Composable
fun DvColorDot(
    color: Color,
    selected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.2f else 1f,
        animationSpec = tween(motion.fastMs),
        label = "dvDotScale"
    )
    val ringAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(motion.fastMs),
        label = "dvDotRing"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(DvSpacing.colorDotTouch)
            .clip(CircleShape)
            .clickable(
                role = Role.RadioButton,
                onClick = onClick
            )
            .semantics { this.selected = selected }
    ) {
        if (ringAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .size(DvSpacing.colorDotVisual * 1.2f + 10.dp)
                    .alpha(ringAlpha)
                    .clip(CircleShape)
                    .background(colors.accentTint)
            )
        }
        Box(
            modifier = Modifier
                .size(DvSpacing.colorDotVisual)
                .scale(scale)
                .clip(CircleShape)
                .background(color)
                .drawBehind {
                    // Theme-aware 1dp contrast outline so black dots stay crisp in Dark Studio
                    // and white dots stay crisp in Light Studio.
                    val contrastStroke = if (colors.isDark) Color(0x5CFFFFFF) else Color(0x4A14181F)
                    drawCircle(
                        color = contrastStroke,
                        radius = size.minDimension / 2f - 0.5.dp.toPx(),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
        )
    }
}

/**
 * 3.7 DvSwitch — 42 × 26 dp custom borderless toggle switch.
 */
@Composable
fun DvSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val squash = computeToggleSquashScale(isPressed = isPressed, reducedMotion = motion.reduced)
    val thumbScaleX by animateFloatAsState(
        targetValue = squash.scaleX,
        animationSpec = motion.snappySpring(),
        label = "dvSwitchScaleX"
    )
    val thumbScaleY by animateFloatAsState(
        targetValue = squash.scaleY,
        animationSpec = motion.snappySpring(),
        label = "dvSwitchScaleY"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.hover,
        animationSpec = tween(motion.baseMs),
        label = "dvSwitchTrack"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.onAccent else colors.text2,
        animationSpec = tween(motion.baseMs),
        label = "dvSwitchThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        animationSpec = tween(motion.baseMs),
        label = "dvSwitchOffset"
    )

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onClick = { onCheckedChange(!checked) }
            )
            .alpha(if (enabled) 1f else 0.38f)
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .size(width = 42.dp, height = 26.dp)
                .clip(CircleShape)
                .background(trackColor)
                .padding(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = thumbScaleX
                        scaleY = thumbScaleY
                    }
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * 3.8 DvSlider — 4dp track, 22dp accent thumb, >= 40dp touch target, right-aligned mono value label.
 * Includes optional magnetic detents with subtle haptic confirmation.
 */
@Composable
fun DvSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..100f,
    valueLabel: String? = "${value.roundToInt()}%",
    magneticDetents: List<Float>? = null,
    magneticThreshold: Float = 2.5f,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val haptic = LocalHapticFeedback.current
    val validDetents = remember(magneticDetents, valueRange) {
        val rawDetents = magneticDetents ?: if (valueRange == 0f..100f) {
            listOf(0f, 25f, 50f, 75f, 100f)
        } else {
            emptyList()
        }
        rawDetents.filter { it in valueRange }
    }
    var lastDetent by remember { mutableStateOf<Float?>(null) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Slider(
            value = value,
            onValueChange = { raw ->
                val snapped = snapSliderToMagneticDetent(raw, validDetents, magneticThreshold)
                    .coerceIn(valueRange.start, valueRange.endInclusive)
                val hitDetent = validDetents.firstOrNull { kotlin.math.abs(snapped - it) < 0.001f }
                if (hitDetent != null && hitDetent != lastDetent) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                lastDetent = hitDetent
                onValueChange(snapped)
            },
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.hover
            ),
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
        )
        if (valueLabel != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = valueLabel,
                color = colors.text2,
                style = DvType.valueSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 44.dp)
            )
        }
    }
}

/**
 * 3.9 DvMenu — borderless `menu` (22dp) popover container with smooth entrance scale + fade.
 */
@Composable
fun DvMenuContainer(
    modifier: Modifier = Modifier,
    transformOrigin: TransformOrigin = TransformOrigin(0.85f, 0f),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val density = LocalDensity.current
    val startOffsetPx = remember(transformOrigin, density) {
        with(density) { computeMenuOriginOffsetSign(transformOrigin.pivotFractionY) * 6.dp.toPx() }
    }
    val alphaAnim = remember { Animatable(if (motion.reduced) 1f else 0f) }
    val scaleAnim = remember { Animatable(if (motion.reduced) 1f else 0.94f) }
    val offsetYAnim = remember { Animatable(if (motion.reduced) 0f else startOffsetPx) }

    LaunchedEffect(Unit) {
        if (!motion.reduced) {
            launch { alphaAnim.animateTo(1f, tween(motion.fastMs, easing = FastOutSlowInEasing)) }
            launch { scaleAnim.animateTo(1f, motion.crispSpring()) }
            launch { offsetYAnim.animateTo(0f, motion.crispSpring()) }
        }
    }

    DvFloatingSurface(
        shape = DvShapes.menu,
        elevation = DvElevation.floatMenu,
        tint = colors.solid,
        modifier = modifier
            .widthIn(min = 210.dp, max = 300.dp)
            .graphicsLayer {
                alpha = alphaAnim.value
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                translationY = offsetYAnim.value
                this.transformOrigin = transformOrigin
            }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(8.dp),
            content = content
        )
    }
}

/**
 * Filename display that preserves the file extension (e.g. `.pdf`, `.glb`) when truncating long names.
 */
@Composable
fun DvFilenameText(
    fileName: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val dotIdx = fileName.lastIndexOf('.')
    val hasShortExt = dotIdx > 0 && dotIdx < fileName.length - 1 && (fileName.length - dotIdx) <= 6
    if (!hasShortExt) {
        Text(
            text = fileName,
            color = color,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier
        )
    } else {
        val base = fileName.substring(0, dotIdx)
        val ext = fileName.substring(dotIdx)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
        ) {
            Text(
                text = base,
                color = color,
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(
                text = ext,
                color = color,
                style = style,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Smooth studio dialog container with subtle scale (0.95f -> 1f) + fade entrance.
 */
@Composable
fun DvAnimatedDialogSurface(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val alphaAnim = remember { Animatable(if (motion.reduced) 1f else 0f) }
    val scaleAnim = remember { Animatable(if (motion.reduced) 1f else 0.95f) }

    LaunchedEffect(Unit) {
        if (!motion.reduced) {
            launch { alphaAnim.animateTo(1f, tween(motion.enterMs, easing = FastOutSlowInEasing)) }
            launch { scaleAnim.animateTo(1f, motion.crispSpring()) }
        }
    }

    DvFloatingSurface(
        shape = DvShapes.panel,
        elevation = DvElevation.floatMenu,
        tint = colors.solid,
        modifier = modifier.graphicsLayer {
            alpha = alphaAnim.value
            scaleX = scaleAnim.value
            scaleY = scaleAnim.value
        },
        content = content
    )
}

/**
 * Dialog wrapper with smooth studio entrance and a crisp 110ms fast-exit animation
 * before invoking [onDismissRequest]. Respects reduced-motion settings.
 */
@Composable
fun DvFastExitDialog(
    onDismissRequest: () -> Unit,
    canDismiss: Boolean = true,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    surfaceModifier: Modifier = Modifier,
    content: @Composable (requestDismiss: () -> Unit) -> Unit
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val scope = rememberCoroutineScope()
    val latestOnDismiss by rememberUpdatedState(onDismissRequest)
    val latestCanDismiss by rememberUpdatedState(canDismiss)
    val alphaAnim = remember { Animatable(if (motion.reduced) 1f else 0f) }
    val scaleAnim = remember { Animatable(if (motion.reduced) 1f else 0.95f) }
    var isExiting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!motion.reduced) {
            launch { alphaAnim.animateTo(1f, tween(motion.enterMs, easing = FastOutSlowInEasing)) }
            launch { scaleAnim.animateTo(1f, motion.crispSpring()) }
        }
    }

    val requestDismiss: () -> Unit = {
        if (latestCanDismiss && !isExiting) {
            if (motion.reduced) {
                isExiting = true
                latestOnDismiss()
            } else {
                isExiting = true
                scope.launch {
                    val a = launch { alphaAnim.animateTo(0f, tween(110, easing = FastOutSlowInEasing)) }
                    val s = launch { scaleAnim.animateTo(0.96f, tween(110, easing = FastOutSlowInEasing)) }
                    a.join()
                    s.join()
                    latestOnDismiss()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = requestDismiss,
        properties = DialogProperties(
            dismissOnBackPress = canDismiss && properties.dismissOnBackPress,
            dismissOnClickOutside = canDismiss && properties.dismissOnClickOutside,
            usePlatformDefaultWidth = properties.usePlatformDefaultWidth
        )
    ) {
        DvFloatingSurface(
            shape = DvShapes.panel,
            elevation = DvElevation.floatMenu,
            tint = colors.solid,
            modifier = surfaceModifier.graphicsLayer {
                alpha = alphaAnim.value
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            }
        ) {
            content(requestDismiss)
        }
    }
}

/**
 * 3.10 DvToast — `solid` pill, full round, 12×20dp padding, 14sp/500, optional inline action (e.g. Undo).
 */
@Composable
fun DvToast(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val pulseScale = remember { Animatable(if (motion.reduced) 1f else 0.96f) }
    LaunchedEffect(message) {
        if (!motion.reduced) {
            pulseScale.snapTo(0.96f)
            pulseScale.animateTo(1.02f, tween(110, easing = FastOutSlowInEasing))
            pulseScale.animateTo(1f, tween(120, easing = FastOutSlowInEasing))
        } else {
            pulseScale.snapTo(1f)
        }
    }
    DvFloatingSurface(
        shape = DvShapes.full,
        tint = colors.solid,
        elevation = DvElevation.floatPrimary,
        modifier = modifier.graphicsLayer {
            scaleX = pulseScale.value
            scaleY = pulseScale.value
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(
                start = 20.dp,
                end = if (actionLabel != null && onAction != null) 12.dp else 20.dp,
                top = 10.dp,
                bottom = 10.dp
            )
        ) {
            Text(
                text = message,
                color = colors.text,
                style = DvType.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (actionLabel != null && onAction != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(DvShapes.full)
                        .background(colors.accentTint)
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = actionLabel,
                        color = colors.accent,
                        style = DvType.label
                    )
                }
            }
        }
    }
}

/**
 * Borderless search field (`soft` background, `control` 12dp shape, 40–44dp height) matching Stille Studio.
 */
@Composable
fun DvSearchField(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    inputTag: String? = null
) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(height)
            .clip(DvShapes.control)
            .background(colors.soft)
            .padding(horizontal = 12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = colors.text3,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.weight(1f)
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = colors.text3,
                    style = DvType.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = DvType.body.copy(color = colors.text),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (inputTag != null) Modifier.testTag(inputTag) else Modifier)
            )
        }
        if (query.isNotEmpty()) {
            Spacer(modifier = Modifier.width(4.dp))
            DvIconButton(
                icon = Icons.Default.Close,
                contentDescription = com.designviewer.app.ui.i18n.LocalStrings.current.clearSearch,
                tooltipText = null,
                size = DvIconButtonSize.COMPACT,
                onClick = { onQueryChange("") }
            )
        }
    }
}
