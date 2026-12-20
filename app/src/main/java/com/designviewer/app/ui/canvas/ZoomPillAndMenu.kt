package com.designviewer.app.ui.canvas

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvFloatingSurface
import com.designviewer.app.ui.components.DvMenuContainer
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvSwitch
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvSpacing
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion
import com.designviewer.app.ui.theme.toColor
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compact Bottom-Left ZoomPill & ZoomMenu:
 * Clean pill with clickable zoom percentage + `˄` (opens presets, Grid, Rulers, 4 backdrops, Presentation)
 * plus a single compact `Fit` button (pinch-to-zoom handles +/- naturally).
 */
@Composable
fun ZoomPillAndMenu(
    zoomScale: Float,
    showGrid: Boolean,
    showRulers: Boolean,
    backdrop: CanvasBackdrop,
    backdropFollowsTheme: Boolean,
    isMenuOpen: Boolean,
    onSetMenuOpen: (Boolean) -> Unit,
    onResetZoom: () -> Unit,
    onSelectZoomScale: (Float) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleRulers: () -> Unit,
    onSelectBackdrop: (CanvasBackdrop) -> Unit,
    onToggleBackdropFollowsTheme: (Boolean) -> Unit,
    onEnterPresentation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val motion = LocalDvMotion.current
    val strings = LocalStrings.current

    val chevronAngle by animateFloatAsState(
        targetValue = if (isMenuOpen) 180f else 0f,
        animationSpec = motion.crispSpring(),
        label = "zoomChevron"
    )
    val pillBtnBg by animateColorAsState(
        targetValue = if (isMenuOpen) colors.accentTint else Color.Transparent,
        animationSpec = motion.fastTween(),
        label = "zoomPillBtnBg"
    )
    val pillBtnFg by animateColorAsState(
        targetValue = if (isMenuOpen) colors.accent else colors.text,
        animationSpec = motion.fastTween(),
        label = "zoomPillBtnFg"
    )

    Box(modifier = modifier) {
        if (isMenuOpen) {
            Popup(
                alignment = Alignment.BottomStart,
                onDismissRequest = { onSetMenuOpen(false) },
                properties = PopupProperties(focusable = true)
            ) {
                Box(modifier = Modifier.padding(bottom = 64.dp)) {
                    DvMenuContainer(
                        transformOrigin = TransformOrigin(0.15f, 1f),
                        modifier = Modifier.widthIn(min = 276.dp, max = 300.dp)
                    ) {
                        // Zoom presets (50 / 100 / 200 / 400%)
                        val presets = listOf(0.5f to "50%", 1f to "100%", 2f to "200%", 4f to "400%")
                        val closestPreset = presets.minByOrNull { abs(it.first - zoomScale) }
                            ?.takeIf { abs(it.first - zoomScale) < 0.08f }?.first ?: -1f

                        DvSegmented(
                            options = presets,
                            selected = closestPreset,
                            onSelect = { target -> onSelectZoomScale(target) },
                            equalWidth = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Grid & Rulers switches
                        MenuSwitchRow(
                            label = strings.gridLabel,
                            checked = showGrid,
                            onCheckedChange = { onToggleGrid() }
                        )
                        MenuSwitchRow(
                            label = strings.rulersLabel,
                            checked = showRulers,
                            onCheckedChange = { onToggleRulers() }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Canvas backdrop swatches + "Follows theme"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = strings.backdropLabel,
                                color = colors.text2,
                                style = DvType.hintMedium
                            )
                            DvChip(
                                label = strings.followsThemeLabel,
                                selected = backdropFollowsTheme,
                                onClick = { onToggleBackdropFollowsTheme(!backdropFollowsTheme) }
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            val backdropItems = listOf(
                                CanvasBackdrop.DARK to strings.backdropDark,
                                CanvasBackdrop.MID_GRAY to strings.backdropGray,
                                CanvasBackdrop.LIGHT to strings.backdropLight,
                                CanvasBackdrop.WHITE to strings.backdropWhite
                            )
                            val effectiveBackdrop = if (backdropFollowsTheme) {
                                if (colors.isDark) CanvasBackdrop.DARK else CanvasBackdrop.LIGHT
                            } else {
                                backdrop
                            }
                            backdropItems.forEach { (bgOption, bgLabel) ->
                                BackdropSwatchOption(
                                    color = bgOption.toColor(),
                                    label = bgLabel,
                                    selected = effectiveBackdrop == bgOption,
                                    onClick = { onSelectBackdrop(bgOption) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Presentation mode
                        DvTextButton(
                            text = strings.presentationMode,
                            leadingIcon = Icons.Default.Fullscreen,
                            fillWidth = true,
                            onClick = {
                                onSetMenuOpen(false)
                                onEnterPresentation()
                            }
                        )
                    }
                }
            }
        }

        DvFloatingSurface(
            shape = DvShapes.pill,
            modifier = Modifier
                .height(52.dp)
                .testTag(DvTestTags.ZOOM_PILL)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                // Clickable Zoom % + chevron opens the quick menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .clip(DvShapes.button)
                        .background(pillBtnBg)
                        .clickable(role = Role.Button) { onSetMenuOpen(!isMenuOpen) }
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = "${(zoomScale * 100).roundToInt()}%",
                        color = pillBtnFg,
                        style = DvType.valueSmall
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandLess,
                        contentDescription = strings.moreMenuTooltip,
                        tint = if (isMenuOpen) colors.accent else colors.text2,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronAngle)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(22.dp)
                        .background(colors.hairlineBorder)
                )

                DvTextButton(
                    text = strings.fitToScreen,
                    height = DvSpacing.compactButton,
                    onClick = onResetZoom,
                    modifier = Modifier.testTag(DvTestTags.ZOOM_FIT_BTN)
                )
            }
        }
    }
}

@Composable
private fun MenuSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(DvShapes.button)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text = label,
            color = colors.text,
            style = DvType.body
        )
        DvSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun BackdropSwatchOption(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalDvColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(DvShapes.control)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(32.dp)
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.accentTint)
                )
            }
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(color)
                    .drawBehind {
                        val contrastRing = if (colors.isDark) Color(0x52FFFFFF) else Color(0x4714181F)
                        drawCircle(
                            color = if (selected) colors.accent else contrastRing,
                            radius = size.minDimension / 2f - 0.75.dp.toPx(),
                            style = Stroke(width = if (selected) 2.dp.toPx() else 1.dp.toPx())
                        )
                    }
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = if (selected) colors.accent else colors.text2,
            style = DvType.hint
        )
    }
}
