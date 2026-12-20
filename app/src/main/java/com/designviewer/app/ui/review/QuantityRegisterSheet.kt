package com.designviewer.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.DocumentReviewBundle
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.MeasureAmber

@Composable
fun QuantityRegisterSheet(
    documentName: String,
    bundle: DocumentReviewBundle,
    onDeleteMeasurement: (String) -> Unit,
    onDeleteTakeoffMarker: (String) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onExportCsv: () -> Unit,
    onExportPdfReport: () -> Unit,
    onExportGeoJson: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 380.dp, max = 660.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.registerBtn} — $documentName",
                            color = colors.text,
                            style = DvType.title,
                            maxLines = 1
                        )
                        Text(
                            text = strings.registerSummaryFormat.format(
                                bundle.measurements.size,
                                bundle.takeoffMarkers.size,
                                bundle.issuePins.size
                            ),
                            color = colors.text3,
                            style = DvType.hint
                        )
                    }
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    if (bundle.takeoffMarkers.isNotEmpty()) {
                        item(key = "hdr_takeoffs") {
                            Text(
                                text = strings.takeoffCountMode,
                                color = colors.text2,
                                style = DvType.hintMedium
                            )
                        }
                        val grouped = bundle.takeoffMarkers.groupBy { it.categoryId }
                        items(grouped.entries.toList(), key = { "cat_${it.key}" }) { (catId, markers) ->
                            val cat = bundle.takeoffCategories.firstOrNull { it.id == catId }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(cat?.colorArgb ?: 0xFF2FB67C.toInt()))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = cat?.label ?: catId,
                                    color = colors.text,
                                    style = DvType.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${markers.size}×",
                                    color = MeasureAmber,
                                    style = DvType.valueSmall
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                DvIconButton(
                                    icon = Icons.Default.DeleteOutline,
                                    contentDescription = strings.remove,
                                    size = DvIconButtonSize.COMPACT,
                                    onClick = {
                                        markers.lastOrNull()?.let { onDeleteTakeoffMarker(it.id) }
                                    }
                                )
                            }
                        }
                    }

                    if (bundle.measurements.isNotEmpty()) {
                        item(key = "hdr_meas") {
                            Text(
                                text = strings.distanceLabel,
                                color = colors.text2,
                                style = DvType.hintMedium,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(bundle.measurements, key = { it.id }) { m ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${m.name} · ${m.category}",
                                        color = colors.text,
                                        style = DvType.bodyMedium
                                    )
                                    Text(
                                        text = buildString {
                                            append("${strings.pageWord} ${m.pageIndex + 1} · ${m.valueText}")
                                            if (!m.perimeterText.isNullOrBlank()) append(" (${m.perimeterText})")
                                            m.calibrationRatio?.let { append(" · 1:$it") }
                                        },
                                        color = colors.text2,
                                        style = DvType.hint
                                    )
                                }
                                DvTextButton(
                                    text = "P${m.pageIndex + 1}",
                                    height = 36.dp,
                                    onClick = {
                                        onJumpToPage(m.pageIndex)
                                        onDismiss()
                                    }
                                )
                                DvIconButton(
                                    icon = Icons.Default.DeleteOutline,
                                    contentDescription = strings.remove,
                                    size = DvIconButtonSize.COMPACT,
                                    onClick = { onDeleteMeasurement(m.id) }
                                )
                            }
                        }
                    }

                    if (bundle.measurements.isEmpty() && bundle.takeoffMarkers.isEmpty()) {
                        item(key = "empty_reg") {
                            Text(
                                text = strings.tapPointsHint,
                                color = colors.text3,
                                style = DvType.body,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(
                        text = strings.exportGeoJson,
                        height = 42.dp,
                        onClick = onExportGeoJson
                    )
                    DvTextButton(
                        text = strings.exportCsv,
                        leadingIcon = Icons.Default.Description,
                        height = 42.dp,
                        onClick = onExportCsv
                    )
                    DvTextButton(
                        text = strings.exportPdfReport,
                        leadingIcon = Icons.Default.PictureAsPdf,
                        primary = true,
                        height = 42.dp,
                        onClick = onExportPdfReport
                    )
                }
            }
        }
    }
}
