package com.designviewer.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.designviewer.app.android.ExportFormat
import com.designviewer.app.android.ExportScale
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.testing.DvTestTags
import com.designviewer.app.ui.theme.DvElevation
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors

@Composable
fun ExportDialog(
    hasAnnotations: Boolean,
    onDismiss: () -> Unit,
    onSaveToPictures: (ExportFormat, ExportScale, Boolean) -> Unit,
    onShare: (ExportFormat, ExportScale, Boolean) -> Unit
) {
    val strings = LocalStrings.current
    val colors = LocalDvColors.current
    var format by remember { mutableStateOf(ExportFormat.PNG) }
    var scale by remember { mutableStateOf(ExportScale.PRINT_2X) }
    var includeAnnotations by remember { mutableStateOf(hasAnnotations) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .widthIn(min = 340.dp, max = 440.dp)
                .testTag(com.designviewer.app.ui.testing.DvTestTags.EXPORT_DIALOG)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.exportTitle,
                        color = colors.text,
                        style = DvType.title
                    )
                    DvIconButton(
                        icon = Icons.Default.Close,
                        contentDescription = strings.close,
                        size = DvIconButtonSize.COMPACT,
                        onClick = onDismiss
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.exportFormat,
                        color = colors.text2,
                        style = DvType.hintMedium
                    )
                    DvSegmented(
                        options = ExportFormat.entries.map { it to it.name },
                        selected = format,
                        onSelect = { format = it },
                        equalWidth = true,
                        optionTag = { DvTestTags.exportFormat(it.name) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.exportResolution,
                        color = colors.text2,
                        style = DvType.hintMedium
                    )
                    DvSegmented(
                        options = ExportScale.entries.map { it to it.label },
                        selected = scale,
                        onSelect = { scale = it },
                        equalWidth = true,
                        optionTag = { DvTestTags.exportScale(it.name) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (hasAnnotations) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(DvShapes.button)
                            .clickable(role = Role.Switch) { includeAnnotations = !includeAnnotations }
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = strings.includeAnnotations,
                            color = colors.text,
                            style = DvType.body
                        )
                        DvSwitch(
                            checked = includeAnnotations,
                            onCheckedChange = { includeAnnotations = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    DvTextButton(
                        text = strings.exportShare,
                        leadingIcon = Icons.Default.Share,
                        selected = true,
                        onClick = {
                            onShare(format, scale, includeAnnotations)
                            onDismiss()
                        }
                    )
                    DvTextButton(
                        text = strings.exportSave,
                        leadingIcon = Icons.Default.Download,
                        primary = true,
                        onClick = {
                            onSaveToPictures(format, scale, includeAnnotations)
                            onDismiss()
                        },
                        modifier = Modifier.testTag(DvTestTags.EXPORT_SAVE_BTN)
                    )
                }
            }
        }
    }
}
