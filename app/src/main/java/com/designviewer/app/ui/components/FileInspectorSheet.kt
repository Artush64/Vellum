package com.designviewer.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.FileInspectorReport
import com.designviewer.app.model.InspectorBreakdownRow
import com.designviewer.app.model.InspectorEntry
import com.designviewer.app.model.InspectorMetric
import com.designviewer.app.model.InspectorSection
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.LocalDvMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileInspectorSheet(
    report: FileInspectorReport,
    formatColor: Color,
    onCopyReport: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val motion = LocalDvMotion.current

    var expandedIds by remember(report.fileName) {
        mutableStateOf(report.sections.filter { it.defaultExpanded }.map { it.id }.toSet())
    }
    val allExpanded = report.sections.isNotEmpty() && expandedIds.size == report.sections.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            DvAnimatedDialogSurface(
                modifier = Modifier
                    .widthIn(min = 340.dp, max = 660.dp)
                    .heightIn(max = 680.dp)
                    .testTag(DvTestTags.INSPECTOR_SHEET)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(DvShapes.control)
                                .background(formatColor.copy(alpha = 0.18f))
                                .border(1.dp, formatColor.copy(alpha = 0.45f), DvShapes.control)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = report.formatBadge,
                                color = formatColor,
                                style = DvType.label
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            DvFilenameText(
                                fileName = report.fileName,
                                color = colors.text,
                                style = DvType.title
                            )
                            Text(
                                text = report.subtitle,
                                color = colors.text2,
                                style = DvType.hint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DvIconButton(
                            icon = if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                            contentDescription = if (allExpanded) strings.collapseAllBtn else strings.expandAllBtn,
                            size = DvIconButtonSize.COMPACT,
                            tintOverride = colors.text2,
                            backgroundOverride = colors.soft,
                            onClick = {
                                expandedIds = if (allExpanded) emptySet() else report.sections.map { it.id }.toSet()
                            }
                        )
                        DvIconButton(
                            icon = Icons.Default.Close,
                            contentDescription = strings.close,
                            size = DvIconButtonSize.COMPACT,
                            onClick = onDismiss
                        )
                    }

                    // Compact KPI strip
                    if (report.kpis.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            report.kpis.forEach { metric ->
                                InspectorKpiTile(
                                    metric = metric,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Scrollable Accordion Sections
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        report.sections.forEach { section ->
                            val isExpanded = section.id in expandedIds
                            InspectorAccordionCard(
                                section = section,
                                isExpanded = isExpanded,
                                onToggle = {
                                    expandedIds = if (isExpanded) expandedIds - section.id else expandedIds + section.id
                                },
                                motionEnter = motion.enterTween(),
                                motionExit = motion.exitTween()
                            )
                        }
                    }

                    // Footer Actions
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DvTextButton(
                            text = strings.fileInfoCopyReport,
                            leadingIcon = Icons.Default.ContentCopy,
                            onClick = { onCopyReport(report.plainTextExport) },
                            modifier = Modifier.testTag(DvTestTags.INSPECTOR_COPY_BTN)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        DvTextButton(
                            text = strings.close,
                            primary = true,
                            onClick = onDismiss,
                            modifier = Modifier.testTag(DvTestTags.INSPECTOR_CLOSE_BTN)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorKpiTile(
    metric: InspectorMetric,
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .clip(DvShapes.control)
            .background(if (metric.accent) colors.accentTint else colors.cardSurface)
            .border(
                width = 1.dp,
                color = if (metric.accent) colors.accent.copy(alpha = 0.45f) else colors.hairlineBorder,
                shape = DvShapes.control
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = metric.label,
            color = colors.text2,
            style = DvType.hint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = metric.value,
            color = if (metric.accent) colors.accent else colors.text,
            style = DvType.valueSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InspectorAccordionCard(
    section: InspectorSection,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    motionEnter: androidx.compose.animation.core.FiniteAnimationSpec<Float>,
    motionExit: androidx.compose.animation.core.FiniteAnimationSpec<Float>
) {
    val colors = LocalDvColors.current
    val arrowRot by animateFloatAsState(
        targetValue = if (isExpanded) 90f else 0f,
        label = "inspectorChevron"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.card)
            .background(colors.cardSurface)
            .border(1.dp, colors.hairlineBorder, DvShapes.card)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.text2,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(arrowRot)
            )
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = section.title,
                color = colors.text,
                style = DvType.bodySemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(DvShapes.control)
                    .background(colors.solid)
                    .border(1.dp, colors.hairlineBorder, DvShapes.control)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = section.summaryBadge,
                    color = colors.text2,
                    style = DvType.valueSmall
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically() + fadeIn(motionEnter),
            exit = shrinkVertically() + fadeOut(motionExit)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.homeBg.copy(alpha = 0.45f))
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp)
            ) {
                if (section.breakdown.isNotEmpty()) {
                    section.breakdown.forEach { row ->
                        InspectorBreakdownItem(row)
                    }
                }
                if (section.entries.isNotEmpty()) {
                    section.entries.forEach { entry ->
                        InspectorEntryRow(entry)
                    }
                }
                if (section.chips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        section.chips.forEach { tag ->
                            Box(
                                modifier = Modifier
                                    .clip(DvShapes.control)
                                    .background(colors.solid)
                                    .border(1.dp, colors.hairlineBorder, DvShapes.control)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = tag,
                                    color = colors.text2,
                                    style = DvType.hint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorEntryRow(entry: InspectorEntry) {
    val colors = LocalDvColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = entry.key,
            color = colors.text2,
            style = DvType.hint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = entry.value,
            color = colors.text,
            style = DvType.valueSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun InspectorBreakdownItem(row: InspectorBreakdownRow) {
    val colors = LocalDvColors.current
    val swatch = row.colorArgb?.let { Color(it) } ?: colors.accent
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(0.8.dp, colors.hairlineBorder, CircleShape)
            )
            Text(
                text = row.label,
                color = colors.text,
                style = DvType.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = row.secondary,
                color = colors.text2,
                style = DvType.valueSmall
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(DvShapes.full)
                .background(colors.solid)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = row.fraction.coerceIn(0.03f, 1f))
                    .height(4.dp)
                    .clip(DvShapes.full)
                    .background(swatch)
            )
        }
    }
}
