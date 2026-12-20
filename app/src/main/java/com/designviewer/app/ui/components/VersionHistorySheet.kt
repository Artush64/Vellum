package com.designviewer.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.android.DocumentVersionSnapshot
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import java.text.DateFormat
import java.util.Date

@Composable
fun VersionHistorySheet(
    documentName: String,
    snapshots: List<DocumentVersionSnapshot>,
    onSaveSnapshot: (String) -> Unit,
    onRestoreSnapshot: (DocumentVersionSnapshot) -> Unit,
    onDeleteSnapshot: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    var labelInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 360.dp, max = 600.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .padding(22.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = strings.versionHistoryTitle,
                                color = colors.text,
                                style = DvType.title
                            )
                            Text(
                                text = documentName,
                                color = colors.text2,
                                style = DvType.hint
                            )
                        }
                    }
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                // Save Snapshot bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = colors.soft,
                        shape = DvShapes.control,
                        border = BorderStroke(1.dp, colors.hairlineBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            if (labelInput.isEmpty()) {
                                Text(
                                    text = strings.snapshotLabelHint,
                                    color = colors.text3,
                                    style = DvType.hint,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = labelInput,
                                onValueChange = { labelInput = it },
                                singleLine = true,
                                textStyle = DvType.body.copy(color = colors.text),
                                cursorBrush = SolidColor(colors.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    DvTextButton(
                        text = strings.saveSnapshotBtn,
                        leadingIcon = Icons.Default.Add,
                        primary = true,
                        onClick = {
                            onSaveSnapshot(labelInput)
                            labelInput = ""
                        }
                    )
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (snapshots.isEmpty()) {
                        Text(
                            text = strings.noSnapshotsYet,
                            color = colors.text2,
                            style = DvType.body,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
                        snapshots.forEach { snap ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.card)
                                    .padding(12.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = snap.label,
                                            color = colors.text,
                                            style = DvType.bodySemiBold
                                        )
                                        if (snap.isAutoSave) {
                                            Text(
                                                text = strings.autoBadge,
                                                color = colors.accent,
                                                style = DvType.cardMeta,
                                                modifier = Modifier
                                                    .clip(DvShapes.pill)
                                                    .background(colors.accentTint)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${fmt.format(Date(snap.timestampMs))} · ${String.format(strings.snapshotMetaFormat, snap.annotations.size, snap.pageIndex + 1)}",
                                        color = colors.text2,
                                        style = DvType.hint
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DvTextButton(
                                        text = strings.restoreBtn,
                                        leadingIcon = Icons.Default.Restore,
                                        height = 36.dp,
                                        onClick = {
                                            onRestoreSnapshot(snap)
                                            onDismiss()
                                        }
                                    )
                                    DvIconButton(
                                        icon = Icons.Default.Delete,
                                        contentDescription = strings.deleteBtn,
                                        size = DvIconButtonSize.COMPACT,
                                        onClick = { onDeleteSnapshot(snap.id) }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}
