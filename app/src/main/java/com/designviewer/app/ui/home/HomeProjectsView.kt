package com.designviewer.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Unarchive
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.designviewer.app.android.ProjectWorkspace
import com.designviewer.app.android.RecentFileEntry
import com.designviewer.app.android.WorkspaceDocumentRef
import com.designviewer.app.ui.components.DvChip
import com.designviewer.app.ui.components.DvIconButton
import com.designviewer.app.ui.components.DvIconButtonSize
import com.designviewer.app.ui.components.DvTextButton
import com.designviewer.app.ui.i18n.LocalStrings
import com.designviewer.app.ui.motion.revealAnchor
import com.designviewer.app.ui.theme.DvShapes
import com.designviewer.app.ui.theme.DvType
import com.designviewer.app.ui.theme.LocalDvColors
import com.designviewer.app.ui.testing.DvTestTags

@Composable
fun HomeProjectsView(
    workspaces: List<ProjectWorkspace>,
    recentFiles: List<RecentFileEntry>,
    onCreateWorkspace: (String) -> Unit,
    onDeleteWorkspace: (String) -> Unit,
    onAttachRecentToWorkspace: (workspaceId: String, entry: RecentFileEntry) -> Unit,
    onOpenWorkspaceDoc: (WorkspaceDocumentRef) -> Unit,
    onExportWorkspaceZip: (ProjectWorkspace) -> Unit,
    onImportWorkspaceZip: () -> Unit,
    onRelinkDocument: (workspaceId: String, docRef: WorkspaceDocumentRef) -> Unit,
    onRevealOrigin: (Offset) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalDvColors.current
    val strings = LocalStrings.current
    var newName by remember { mutableStateOf("") }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag(DvTestTags.HOME_PROJECTS_VIEW)
    ) {
        // Header bar: create offline project + import portable .zip Review Pack
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(DvShapes.control)
                    .background(colors.cardSurface)
                    .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.control)
                    .padding(horizontal = 14.dp)
            ) {
                if (newName.isEmpty()) {
                    Text(text = strings.newProjectBtn, color = colors.text3, style = DvType.body)
                }
                BasicTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    textStyle = DvType.body.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(DvTestTags.HOME_PROJECT_NAME_INPUT)
                )
            }
            DvTextButton(
                text = strings.newProjectBtn,
                leadingIcon = Icons.Default.Add,
                primary = true,
                enabled = newName.trim().isNotEmpty(),
                height = 48.dp,
                onClick = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreateWorkspace(trimmed)
                        newName = ""
                    }
                },
                modifier = Modifier.testTag(DvTestTags.HOME_PROJECT_CREATE_BTN)
            )
            DvTextButton(
                text = strings.importReviewPackZip,
                leadingIcon = Icons.Default.Unarchive,
                height = 48.dp,
                onClick = onImportWorkspaceZip
            )
        }

        if (workspaces.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Text(
                    text = strings.projectEmptyTitle,
                    color = colors.text2,
                    style = DvType.title
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(workspaces, key = { it.id }) { ws ->
                    var showAttachPicker by remember(ws.id) { mutableStateOf(false) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(DvShapes.galleryCard)
                            .background(colors.cardSurface)
                            .border(BorderStroke(1.dp, colors.hairlineBorder), DvShapes.galleryCard)
                            .padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = ws.name, color = colors.text, style = DvType.title)
                                Text(
                                    text = "${ws.documents.size} ${strings.allFilesNav.lowercase()}",
                                    color = colors.text3,
                                    style = DvType.hint
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                DvChip(
                                    label = "+ ${strings.openFile}",
                                    selected = showAttachPicker,
                                    onClick = { showAttachPicker = !showAttachPicker }
                                )
                                DvTextButton(
                                    text = strings.exportReviewPackZip,
                                    leadingIcon = Icons.Default.Archive,
                                    height = 38.dp,
                                    onClick = { onExportWorkspaceZip(ws) }
                                )
                                DvIconButton(
                                    icon = Icons.Default.DeleteOutline,
                                    contentDescription = strings.remove,
                                    size = DvIconButtonSize.COMPACT,
                                    onClick = { onDeleteWorkspace(ws.id) }
                                )
                            }
                        }

                        if (showAttachPicker && recentFiles.isNotEmpty()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(DvShapes.control)
                                    .background(colors.soft)
                                    .padding(10.dp)
                            ) {
                                recentFiles.take(6).forEach { recent ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(DvShapes.control)
                                            .clickable(role = Role.Button) {
                                                onAttachRecentToWorkspace(ws.id, recent)
                                                showAttachPicker = false
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(text = recent.fileName, color = colors.text, style = DvType.body)
                                    }
                                }
                            }
                        }

                        ws.documents.forEach { docRef ->
                            val hasLocalUri = docRef.uriString.isNotBlank()
                            val docAnchorCenter = remember { object { var value = Offset.Unspecified } }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .revealAnchor { docAnchorCenter.value = it }
                                    .clip(DvShapes.control)
                                    .background(colors.soft)
                                    .clickable(role = Role.Button) {
                                        if (hasLocalUri) {
                                            onRevealOrigin(docAnchorCenter.value)
                                            onOpenWorkspaceDoc(docRef)
                                        } else {
                                            onRelinkDocument(ws.id, docRef)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasLocalUri) Icons.Default.FolderOpen else Icons.Default.Link,
                                    contentDescription = null,
                                    tint = if (hasLocalUri) colors.accent else colors.warnText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = docRef.fileName,
                                    color = colors.text,
                                    style = DvType.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!hasLocalUri) {
                                    Text(
                                        text = strings.relinkMissingFile,
                                        color = colors.warnText,
                                        style = DvType.label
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
