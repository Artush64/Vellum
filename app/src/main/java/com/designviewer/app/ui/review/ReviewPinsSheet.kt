package com.designviewer.app.ui.review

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.designviewer.app.model.ReviewIssueCategory
import com.designviewer.app.model.ReviewIssuePin
import com.designviewer.app.model.ReviewIssueStatus
import com.designviewer.app.ui.components.DvAnimatedDialogSurface
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvSegmented
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.theme.MeasureAmber
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewPinsSheet(
    pins: List<ReviewIssuePin>,
    selectedPinId: String?,
    onSelectPin: (ReviewIssuePin?) -> Unit,
    onSavePin: (ReviewIssuePin) -> Unit,
    onDeletePin: (String) -> Unit,
    onAttachPhoto: (String) -> Unit,
    onCaptureGps: (String) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    val editingPin = remember(pins, selectedPinId) { pins.firstOrNull { it.id == selectedPinId } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DvAnimatedDialogSurface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(min = 380.dp, max = 640.dp)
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
                    Text(
                        text = if (editingPin != null) "${strings.reviewPinsNav} #${editingPin.number}" else "${strings.reviewPinsNav} (${pins.size})",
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

                Spacer(modifier = Modifier.height(14.dp))

                if (editingPin != null) {
                    var title by remember(editingPin.id) { mutableStateOf(editingPin.title) }
                    var desc by remember(editingPin.id) { mutableStateOf(editingPin.description) }
                    var cat by remember(editingPin.id) { mutableStateOf(editingPin.category) }
                    var status by remember(editingPin.id) { mutableStateOf(editingPin.status) }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        StyledInputBox(
                            value = title,
                            placeholder = strings.catQuestion,
                            onValueChange = { title = it }
                        )
                        StyledInputBox(
                            value = desc,
                            placeholder = strings.hintAnnotate,
                            singleLine = false,
                            onValueChange = { desc = it }
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ReviewIssueCategory.QUESTION to strings.catQuestion,
                                ReviewIssueCategory.CHANGE to strings.catChange,
                                ReviewIssueCategory.SITE_VERIFY to strings.catSiteVerify,
                                ReviewIssueCategory.CONFLICT to strings.catConflict
                            ).forEach { (c, label) ->
                                DvChip(label = label, selected = cat == c, onClick = { cat = c })
                            }
                        }

                        DvSegmented(
                            options = listOf(
                                ReviewIssueStatus.OPEN to strings.issueOpen,
                                ReviewIssueStatus.IN_PROGRESS to strings.issueInProgress,
                                ReviewIssueStatus.RESOLVED to strings.issueResolved
                            ),
                            selected = status,
                            onSelect = { status = it },
                            equalWidth = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DvTextButton(
                                text = "${strings.attachPhoto} (${editingPin.photoUris.size})",
                                leadingIcon = Icons.Default.AddAPhoto,
                                height = 40.dp,
                                onClick = { onAttachPhoto(editingPin.id) }
                            )
                            DvTextButton(
                                text = if (editingPin.lat != null && editingPin.lon != null) {
                                    String.format(Locale.US, "%.4f, %.4f", editingPin.lat, editingPin.lon)
                                } else {
                                    strings.recordGps
                                },
                                leadingIcon = Icons.Default.MyLocation,
                                height = 40.dp,
                                onClick = { onCaptureGps(editingPin.id) }
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DvTextButton(
                                text = strings.remove,
                                leadingIcon = Icons.Default.DeleteOutline,
                                destructive = true,
                                onClick = {
                                    onDeletePin(editingPin.id)
                                    onSelectPin(null)
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (pins.size > 1) {
                                    DvTextButton(
                                        text = strings.reviewPinsNav,
                                        onClick = { onSelectPin(null) }
                                    )
                                }
                                DvTextButton(
                                    text = strings.save,
                                    primary = true,
                                    onClick = {
                                        onSavePin(
                                            editingPin.copy(
                                                title = title.ifBlank { "#${editingPin.number}" },
                                                description = desc,
                                                category = cat,
                                                status = status
                                            )
                                        )
                                        onDismiss()
                                    }
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                    ) {
                        if (pins.isEmpty()) {
                            item {
                                Text(
                                    text = strings.addIssuePin,
                                    color = colors.text3,
                                    style = DvType.body,
                                    modifier = Modifier.padding(vertical = 20.dp)
                                )
                            }
                        }
                        items(pins, key = { it.id }) { pin ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.card)
                                    .background(colors.soft)
                                    .clickable(role = Role.Button) {
                                        onJumpToPage(pin.pageIndex)
                                        onSelectPin(pin)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(MeasureAmber)
                                ) {
                                    Text(
                                        text = pin.number.toString(),
                                        color = Color(0xFF14161A),
                                        style = DvType.label
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val catText = when (pin.category) {
                                        ReviewIssueCategory.QUESTION -> strings.catQuestion
                                        ReviewIssueCategory.CHANGE -> strings.catChange
                                        ReviewIssueCategory.SITE_VERIFY -> strings.catSiteVerify
                                        ReviewIssueCategory.CONFLICT -> strings.catConflict
                                    }
                                    val statusText = when (pin.status) {
                                        ReviewIssueStatus.OPEN -> strings.issueOpen
                                        ReviewIssueStatus.IN_PROGRESS -> strings.issueInProgress
                                        ReviewIssueStatus.RESOLVED -> strings.issueResolved
                                    }
                                    Text(text = pin.title, color = colors.text, style = DvType.bodyMedium, maxLines = 1)
                                    Text(
                                        text = "${strings.pageWord} ${pin.pageIndex + 1} · $catText · $statusText",
                                        color = colors.text3,
                                        style = DvType.hint
                                    )
                                }
                                DvIconButton(
                                    icon = Icons.Default.DeleteOutline,
                                    contentDescription = strings.remove,
                                    size = DvIconButtonSize.COMPACT,
                                    onClick = { onDeletePin(pin.id) }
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
private fun StyledInputBox(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = true
) {
    val colors = LocalDvColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DvShapes.control)
            .background(colors.soft)
            .border(1.dp, colors.hairlineBorder, DvShapes.control)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = colors.text3, style = DvType.body)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = DvType.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
